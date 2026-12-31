package com.github.damontecres.wholphin.wakeonlan

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.RestoredSession
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.HttpClientOptions
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Fork: wakes the PC that hosts the server with a Wake-on-LAN magic packet, then waits until the
 * server answers. See FORK_NOTES.md
 *
 * The MAC address comes only from the on-device preferences and is never logged.
 */
@Singleton
class WakeOnLanService
    @Inject
    constructor(
        private val preferences: DataStore<AppPreferences>,
        private val jellyfin: Jellyfin,
        private val serverRepository: ServerRepository,
        private val navigationManager: NavigationManager,
    ) {
        sealed interface State {
            data object Idle : State

            data class Waking(
                val serverName: String,
            ) : State

            data class Failed(
                val serverName: String,
            ) : State
        }

        enum class Result { ALREADY_UP, WOKE_UP, GAVE_UP }

        private enum class Action { CANCEL, RETRY }

        private val _state = MutableStateFlow<State>(State.Idle)
        val state: StateFlow<State> = _state

        private val actions = Channel<Action>(Channel.CONFLATED)
        private val mutex = Mutex()

        /** Whether a valid MAC address is set */
        val enabled: Flow<Boolean> = preferences.data.map { it.wakeOnLanConfig() != null }

        /** Stop waiting (while waking) or give up (after it failed) */
        fun cancel() {
            actions.trySend(Action.CANCEL)
        }

        /** Try again after it failed */
        fun retry() {
            actions.trySend(Action.RETRY)
        }

        /**
         * Called every time the app comes to the foreground, before the session is restored: sends
         * the magic packet and, if the most recent server doesn't answer, waits for it.
         */
        suspend fun wakeOnAppStart() {
            if (preferences.data.first().wakeOnLanConfig() == null) return
            val current = serverRepository.current.value
            val server =
                current?.server
                    ?: (serverRepository.getMostRecentServer() as? RestoredSession.ServerOnly)?.server
            if (server == null) {
                send()
                return
            }
            val result = wakeAndWait(server)
            if (result == Result.WOKE_UP && current != null) {
                // The pages that were open failed while the server was down
                withContext(WholphinDispatchers.Main) { navigationManager.reloadHome() }
            }
        }

        /**
         * Send the magic packet and wait until [server] answers, showing the waking screen
         *
         * Only one wait runs at a time: a second call waits for the first one to finish.
         */
        suspend fun wakeAndWait(server: JellyfinServer): Result =
            mutex.withLock {
                while (actions.tryReceive().isSuccess) {
                    // Drop stale actions
                }
                try {
                    wakeLoop(server, server.name ?: server.url)
                } finally {
                    _state.value = State.Idle
                }
            }

        private suspend fun wakeLoop(
            server: JellyfinServer,
            name: String,
        ): Result {
            while (true) {
                send()
                if (isUp(server)) return Result.ALREADY_UP
                _state.value = State.Waking(name)
                Timber.i("Wake-on-LAN: waiting for %s", server.url)
                when (raceWithCancel { pollUntilUp(server) }) {
                    true -> {
                        Timber.i("Wake-on-LAN: %s is up", server.url)
                        return Result.WOKE_UP
                    }

                    false -> {
                        return Result.GAVE_UP
                    }

                    null -> {
                        Timber.w("Wake-on-LAN: %s did not answer", server.url)
                        _state.value = State.Failed(name)
                        if (actions.receive() == Action.CANCEL) return Result.GAVE_UP
                    }
                }
            }
        }

        /**
         * @return true if [block] finished first, false if the user cancelled, null if it timed out
         */
        private suspend fun raceWithCancel(block: suspend () -> Unit): Boolean? =
            coroutineScope {
                val work = async { withTimeoutOrNull(WAIT_TIMEOUT) { block() } != null }
                val action =
                    async {
                        while (actions.receive() != Action.CANCEL) {
                            // Only cancelling means something while waking
                        }
                    }
                val result =
                    select {
                        work.onAwait { if (it) true else null }
                        action.onAwait { false }
                    }
                work.cancel()
                action.cancel()
                result
            }

        private suspend fun pollUntilUp(server: JellyfinServer) {
            var polls = 0
            while (!isUp(server)) {
                delay(POLL_INTERVAL)
                polls++
                // In case the first packet got lost
                if (polls % RESEND_EVERY_POLLS == 0) send()
            }
        }

        /**
         * Whether the server's Jellyfin is ready. While it starts, Jellyfin already answers
         * `/System/Info/Public`, but with `StartupWizardCompleted = false`, and everything else fails.
         * The Id confirms it's the right server.
         */
        private suspend fun isUp(server: JellyfinServer): Boolean =
            withContext(WholphinDispatchers.IO) {
                try {
                    val api =
                        jellyfin.createApi(
                            server.url,
                            httpClientOptions =
                                HttpClientOptions(
                                    requestTimeout = CHECK_TIMEOUT,
                                    connectTimeout = CHECK_TIMEOUT,
                                    socketTimeout = CHECK_TIMEOUT,
                                ),
                        )
                    val info by api.systemApi.getPublicSystemInfo()
                    val id = info.id?.toUUIDOrNull()
                    if (id != null && id != server.id) {
                        Timber.w("Wake-on-LAN: %s answered as another server", server.url)
                        false
                    } else if (info.startupWizardCompleted == false) {
                        Timber.i("Wake-on-LAN: %s is still starting", server.url)
                        false
                    } else {
                        true
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (_: Exception) {
                    false
                }
            }

        /** Send the magic packet, if configured */
        suspend fun send() {
            val config = preferences.data.first().wakeOnLanConfig() ?: return
            withContext(WholphinDispatchers.IO) {
                try {
                    val packet = MagicPacket.build(config.mac)
                    val address = InetAddress.getByName(config.target.host)
                    DatagramSocket().use { socket ->
                        socket.broadcast = true
                        repeat(PACKETS_PER_SEND) {
                            socket.send(DatagramPacket(packet, packet.size, address, config.target.port))
                        }
                    }
                    Timber.i("Wake-on-LAN: sent magic packet to %s", config.target)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Wake-on-LAN: could not send to %s", config.target)
                }
            }
        }

        private class Config(
            val mac: ByteArray,
            val target: MagicPacket.Target,
        )

        private fun AppPreferences.wakeOnLanConfig(): Config? {
            val prefs = wakeOnLanPreferences
            val mac = MagicPacket.parseMac(prefs.macAddress) ?: return null
            val target = MagicPacket.parseTarget(prefs.broadcastAddress) ?: return null
            return Config(mac, target)
        }

        companion object {
            private val CHECK_TIMEOUT = 3.seconds
            private val POLL_INTERVAL = 3.seconds
            private val WAIT_TIMEOUT = 3.minutes
            private const val RESEND_EVERY_POLLS = 5
            private const val PACKETS_PER_SEND = 3
        }
    }

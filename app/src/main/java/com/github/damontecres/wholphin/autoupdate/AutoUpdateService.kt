package com.github.damontecres.wholphin.autoupdate

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NowPlayingStatus
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.services.hilt.IoCoroutineScope
import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.Version
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/**
 * Fork: downloads new releases in the background and installs them. See FORK_NOTES.md
 *
 * On Android 12+ the update is installed without asking once the app is left. If Android doesn't
 * allow that, [askToInstall] has the version to ask about the next time the app is open.
 *
 * Android itself rejects an APK that isn't signed with the key of the installed app.
 */
@Singleton
class AutoUpdateService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:StandardOkHttpClient private val okHttpClient: OkHttpClient,
        @param:IoCoroutineScope private val scope: CoroutineScope,
        private val preferences: DataStore<AppPreferences>,
        private val updateChecker: UpdateChecker,
        private val musicService: MusicService,
    ) {
        private class Update(
            val version: Version,
            val file: File,
        )

        private val directory get() = File(context.filesDir, "updates")
        private val checkMutex = Mutex()

        @Volatile
        private var ready: Update? = null

        /** A version that failed: not tried again until the app is restarted */
        @Volatile
        private var failed: Version? = null

        /** A version the user said no to: not asked about again until the app is restarted */
        @Volatile
        private var dismissed: Version? = null

        /** Android refused to install without asking */
        @Volatile
        private var mustAsk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

        @Volatile
        private var inForeground = false
        private var installJob: Job? = null

        private val _askToInstall = MutableStateFlow<Version?>(null)
        val askToInstall: StateFlow<Version?> = _askToInstall

        fun onAppStart() {
            inForeground = true
            installJob?.cancel()
            scope.launch {
                try {
                    fixSavedUrl()
                    if (UpdateChecker.ACTIVE && preferences.data.first().autoCheckForUpdates) checkWithRetries()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Auto update: check failed")
                }
                refreshAsk()
            }
        }

        /** @param stillInUse the app is out of view but working, such as with an external player */
        fun onAppStop(stillInUse: Boolean) {
            inForeground = false
            val update = ready
            if (stillInUse || update == null || mustAsk) return
            installJob?.cancel()
            installJob =
                scope.launch {
                    // The user may come right back, and playback has to report where it stopped
                    delay(INSTALL_DELAY)
                    val autoUpdate = preferences.data.first().autoCheckForUpdates
                    if (inForeground || !autoUpdate || isPlayingMusic()) return@launch
                    if (!context.packageManager.canRequestPackageInstalls()) {
                        mustAsk = true
                        return@launch
                    }
                    install(update)
                }
        }

        /** The user accepted [askToInstall] */
        fun installNow() {
            _askToInstall.value = null
            val update = ready ?: return
            scope.launch { install(update) }
        }

        /** The user doesn't want [askToInstall] now */
        fun later() {
            _askToInstall.value = null
            dismissed = ready?.version
        }

        private fun isPlayingMusic() = musicService.state.value.status == NowPlayingStatus.PLAYING

        private suspend fun fixSavedUrl() {
            val saved = preferences.data.first().updateUrl
            if (UpdateRules.fixUpdateUrl(saved) != saved) {
                preferences.updateData {
                    it.update { updateUrl = UpdateRules.fixUpdateUrl(updateUrl) }
                }
            }
        }

        /** A TV that just woke up may not have a network yet */
        private suspend fun checkWithRetries() {
            repeat(CHECK_RETRIES) {
                try {
                    return check()
                } catch (ex: IOException) {
                    Timber.i("Auto update: check failed, trying again: %s", ex.message)
                    delay(RETRY_DELAY)
                }
            }
            check()
        }

        private suspend fun check() =
            checkMutex.withLock {
                val installed = updateChecker.getInstalledVersion()
                val release = updateChecker.getLatestRelease(preferences.data.first().updateUrl)
                val url = release?.downloadUrl
                val wanted =
                    release?.version?.takeIf {
                        url != null && it.isGreaterThan(installed) && it != failed
                    }
                // Only once GitHub answered: without a network, a downloaded update is still good
                if (release != null) {
                    if (ready?.version != wanted) ready = null
                    directory
                        .listFiles()
                        ?.filter { UpdateRules.isObsolete(it.name, wanted) }
                        ?.forEach { it.delete() }
                }
                if (wanted == null || url == null || ready != null) return@withLock
                val file = File(directory, UpdateRules.fileName(wanted))
                if (!file.exists()) download(url, file)
                if (isExpected(file, wanted)) {
                    Timber.i("Auto update: %s is ready", wanted)
                    ready = Update(wanted, file)
                } else {
                    Timber.w("Auto update: the APK of %s isn't what it says", wanted)
                    file.delete()
                    failed = wanted
                }
            }

        private fun download(
            url: String,
            file: File,
        ) {
            directory.mkdirs()
            val partial = File(directory, file.name + ".part")
            try {
                okHttpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    partial.outputStream().use { response.body.byteStream().copyTo(it) }
                }
                if (!partial.renameTo(file)) throw IOException("Couldn't rename ${partial.name}")
            } finally {
                partial.delete()
            }
        }

        private fun isExpected(
            file: File,
            version: Version,
        ): Boolean {
            val info = context.packageManager.getPackageArchiveInfo(file.path, 0) ?: return false
            return info.packageName == context.packageName &&
                Version.tryFromString(info.versionName) == version
        }

        /** Android closes the app when this succeeds. [AutoUpdateReceiver] gets anything else. */
        @SuppressLint("RequestInstallPackagesPolicy")
        private fun install(update: Update) {
            val installer = context.packageManager.packageInstaller
            var sessionId = -1
            try {
                val params =
                    PackageInstaller
                        .SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                        .apply {
                            setAppPackageName(context.packageName)
                            setSize(update.file.length())
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                            }
                        }
                sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    session.openWrite("wholphin", 0, update.file.length()).use { out ->
                        update.file.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    Timber.i("Auto update: installing %s", update.version)
                    session.commit(resultIntent(sessionId).intentSender)
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Auto update: couldn't install %s", update.version)
                if (sessionId != -1) runCatching { installer.abandonSession(sessionId) }
                discard(update)
            }
        }

        private fun resultIntent(sessionId: Int): PendingIntent {
            // Android adds the result to the intent, so it has to be mutable
            val mutable =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            return PendingIntent.getBroadcast(
                context,
                sessionId,
                Intent(context, AutoUpdateReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
        }

        internal fun onInstallResult(intent: Intent) {
            val status =
                intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
            when (status) {
                PackageInstaller.STATUS_SUCCESS -> {}

                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    val confirm =
                        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    if (inForeground && confirm != null) {
                        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } else {
                        // Can't show it from the background: ask the next time the app is open
                        Timber.i("Auto update: Android wants the user to confirm")
                        mustAsk = true
                        runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
                    }
                }

                PackageInstaller.STATUS_FAILURE_ABORTED -> {
                    // The user said no, or it's the session abandoned above
                    if (inForeground) dismissed = ready?.version
                }

                else -> {
                    Timber.w(
                        "Auto update: install failed, status=%s, %s",
                        status,
                        intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
                    )
                    ready?.let(::discard)
                }
            }
        }

        private fun discard(update: Update) {
            failed = update.version
            ready = null
            update.file.delete()
        }

        private fun refreshAsk() {
            _askToInstall.value = ready?.version?.takeIf { mustAsk && it != dismissed }
        }

        companion object {
            // Android may freeze the app about 10 s after it's left
            private val INSTALL_DELAY = 5.seconds
            private const val CHECK_RETRIES = 3
            private val RETRY_DELAY = 20.seconds
        }
    }

@AndroidEntryPoint
class AutoUpdateReceiver : BroadcastReceiver() {
    @Inject
    lateinit var service: AutoUpdateService

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        service.onInstallResult(intent)
    }
}

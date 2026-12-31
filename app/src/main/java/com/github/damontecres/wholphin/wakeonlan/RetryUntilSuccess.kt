package com.github.damontecres.wholphin.wakeonlan

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import timber.log.Timber
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Fork: runs [block] until it doesn't throw, for what the app only loads once and would stay missing
 * if the server was still off at that moment. See FORK_NOTES.md
 *
 * Waits [initialDelay] after the first failure, and twice as long after each one up to [maxDelay].
 */
suspend fun retryUntilSuccess(
    initialDelay: Duration = 2.seconds,
    maxDelay: Duration = 15.seconds,
    block: suspend () -> Unit,
) {
    var wait = initialDelay
    while (true) {
        try {
            block()
            return
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w(ex, "Failed, trying again in %s", wait)
        }
        delay(wait)
        wait = (wait * 2).coerceAtMost(maxDelay)
    }
}

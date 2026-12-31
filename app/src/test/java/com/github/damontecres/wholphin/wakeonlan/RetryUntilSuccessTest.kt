package com.github.damontecres.wholphin.wakeonlan

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RetryUntilSuccessTest {
    @Test
    fun `success runs once without waiting`() =
        runTest {
            var calls = 0
            retryUntilSuccess { calls++ }
            assertEquals(1, calls)
            assertEquals(0L, currentTime)
        }

    @Test
    fun `retries with growing waits until it works`() =
        runTest {
            var calls = 0
            retryUntilSuccess { if (++calls < 6) throw IOException("server off") }
            assertEquals(6, calls)
            assertEquals((2 + 4 + 8 + 15 + 15) * 1000L, currentTime)
        }

    @Test
    fun `cancellation is not retried`() =
        runTest {
            var calls = 0
            val result =
                runCatching {
                    retryUntilSuccess {
                        calls++
                        throw CancellationException()
                    }
                }
            assertTrue(result.exceptionOrNull() is CancellationException)
            assertEquals(1, calls)
        }
}

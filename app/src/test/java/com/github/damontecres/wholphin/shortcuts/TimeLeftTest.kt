package com.github.damontecres.wholphin.shortcuts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class TimeLeftTest {
    @Test
    fun `time left, and the real time at another speed`() {
        val time = TimeLeft.of(positionMs = 60 * 60_000, durationMs = 120 * 60_000, speed = 2f)!!
        assertEquals(60.minutes, time.left)
        assertEquals(30.minutes, time.untilEnd)
        assertEquals(.5f, time.progress, .001f)
    }

    @Test
    fun `seconds only in the last minute`() {
        assertEquals(1.minutes, TimeLeft.of(0, 119_000, 1f)!!.shown)
        assertEquals(59.seconds, TimeLeft.of(0, 59_500, 1f)!!.shown)
    }

    @Test
    fun `past the end, or without a duration`() {
        assertEquals(Duration.ZERO, TimeLeft.of(200, 100, 1f)!!.left)
        assertNull(TimeLeft.of(0, Long.MIN_VALUE + 1, 1f))
    }
}

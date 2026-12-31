package com.github.damontecres.wholphin.shortcuts

import com.github.damontecres.wholphin.shortcuts.PlayerNumberKeys.Companion.chapterToGoTo
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class ChapterKeysTest {
    private val chapters = listOf(0.seconds, 100.seconds, 200.seconds)

    @Test
    fun `next chapter`() {
        assertEquals(1, chapterToGoTo(chapters, 50.seconds, next = true))
        assertEquals(2, chapterToGoTo(chapters, 100.seconds, next = true))
        assertEquals(null, chapterToGoTo(chapters, 250.seconds, next = true))
    }

    @Test
    fun `back restarts the chapter, or goes to the previous one if it just started`() {
        assertEquals(1, chapterToGoTo(chapters, 150.seconds, next = false))
        assertEquals(0, chapterToGoTo(chapters, 102.seconds, next = false))
        assertEquals(0, chapterToGoTo(chapters, 1.seconds, next = false))
    }
}

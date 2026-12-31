package com.github.damontecres.wholphin.shortcuts

import com.github.damontecres.wholphin.shortcuts.SubtitleCycle.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleCycleTest {
    private val off = -1

    /** The tracks that pressing 9 goes through, starting with subtitles off, until they are off again */
    private fun press(tracks: List<Track>): List<Int> = generateSequence(SubtitleCycle.next(tracks, off)) { SubtitleCycle.next(tracks, it) }.take(10).toList()

    @Test
    fun `spanish, english, off, whatever the order in the file`() {
        assertEquals(listOf(3, 2), press(listOf(Track(2, "eng"), Track(3, "spa"))))
    }

    @Test
    fun `only one language is on and off`() {
        assertEquals(listOf(2), press(listOf(Track(2, "eng"))))
        assertEquals(listOf(2), press(listOf(Track(2, "es-419"))))
    }

    @Test
    fun `one track per language, the full one`() {
        val tracks =
            listOf(
                Track(2, "spa", forced = true),
                Track(3, "spa"),
                Track(4, "eng", hearingImpaired = true),
                Track(5, "eng"),
                Track(6, "fre"),
            )
        assertEquals(listOf(3, 5), press(tracks))
        // From the forced track, to the full one
        assertEquals(3, SubtitleCycle.next(tracks, 2))
    }

    @Test
    fun `tracks without a language can be reached`() {
        assertEquals(listOf(3, 2, 4), press(listOf(Track(2, null), Track(3, "eng"), Track(4, "und"))))
    }

    @Test
    fun `other languages only when there is nothing else`() {
        assertEquals(listOf(2), press(listOf(Track(2, "fre"), Track(3, "ger"))))
    }

    @Test
    fun `no tracks`() {
        assertEquals(emptyList<Int>(), press(emptyList()))
    }
}

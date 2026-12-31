package com.github.damontecres.wholphin.shortcuts

/**
 * Fork: the order in which the 9 key goes through the subtitles, see FORK_NOTES.md
 *
 * One Spanish track, one English track, those without a language, off.
 */
object SubtitleCycle {
    data class Track(
        val index: Int,
        val language: String?,
        val forced: Boolean = false,
        val hearingImpaired: Boolean = false,
    )

    private val SPANISH = setOf("spa", "es", "esp")
    private val ENGLISH = setOf("eng", "en")
    private val UNKNOWN = setOf("", "und", "unk")

    /**
     * @param current index of the active track, or anything else if subtitles are off
     * @return index of the track to change to, or null to turn subtitles off
     */
    fun next(
        tracks: List<Track>,
        current: Int,
    ): Int? {
        val cycle = cycle(tracks)
        // When off, or on a track outside of the cycle, this is the first one
        return cycle.getOrNull(cycle.indexOf(current) + 1)
    }

    private fun cycle(tracks: List<Track>): List<Int> {
        val byLanguage = tracks.groupBy { it.languageCode }
        val spanish = byLanguage.filterKeys { it in SPANISH }.values.flatten()
        val english = byLanguage.filterKeys { it in ENGLISH }.values.flatten()
        val unknown = byLanguage.filterKeys { it in UNKNOWN }.values.flatten()
        return (listOfNotNull(spanish.best(), english.best()) + unknown)
            .ifEmpty { listOfNotNull(tracks.best()) }
            .map { it.index }
    }

    /** The full subtitles if there are any, instead of forced/signs only or for the hearing impaired */
    private fun List<Track>.best(): Track? = minWithOrNull(compareBy({ it.forced }, { it.hearingImpaired }, { it.index }))

    /** Without the region: `es-419` is `es` */
    private val Track.languageCode: String
        get() =
            language
                .orEmpty()
                .trim()
                .lowercase()
                .substringBefore('-')
                .substringBefore('_')
}

package com.github.damontecres.wholphin.shortcuts

import androidx.compose.runtime.compositionLocalOf

/** Fork: which track buttons the player shows, only those with something to choose. See FORK_NOTES.md */
data class TrackButtons(
    val subtitles: Boolean = true,
    val audio: Boolean = true,
)

val LocalTrackButtons = compositionLocalOf { TrackButtons() }

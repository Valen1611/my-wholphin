package com.github.damontecres.wholphin.shortcuts

import android.content.Context
import android.widget.Toast
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.ui.playback.CurrentPlayback
import com.github.damontecres.wholphin.ui.playback.SimpleMediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import timber.log.Timber

/**
 * Fork: number key shortcuts in the player, see FORK_NOTES.md
 *
 * - 9: subtitles on/off
 */
class PlayerNumberKeys(
    private val context: Context,
    private val getCurrentPlayback: () -> CurrentPlayback?,
    private val getSubtitleStreams: () -> List<SimpleMediaStream>,
    private val changeSubtitleStream: (Int) -> Unit,
) {
    // Last subtitle track turned off with 9, per item & source, to turn the same one back on
    private val lastSubtitle = mutableMapOf<String, Int>()

    /**
     * @return true if the key was handled. Both key down and up of a handled key are consumed.
     */
    fun onKeyEvent(event: KeyEvent): Boolean {
        val action =
            when (event.key) {
                Key.Nine, Key.NumPad9 -> ::toggleSubtitles
                else -> return false
            }
        if (event.type == KeyEventType.KeyUp) action.invoke()
        return true
    }

    private fun toggleSubtitles() {
        val playback = getCurrentPlayback() ?: return
        val key = "${playback.itemId}:${playback.mediaSourceInfo.id}"
        if (playback.subtitleIndexEnabled) {
            lastSubtitle[key] = playback.subtitleIndex
            changeSubtitleStream(TrackIndex.DISABLED)
            toast(context.getString(R.string.keys_subtitles_off))
            return
        }
        val streams = getSubtitleStreams()
        val choice =
            lastSubtitle[key]?.let { last -> streams.firstOrNull { it.index == last } }
                ?: firstFullSubtitle(playback, streams)
        if (choice == null) {
            toast(context.getString(R.string.keys_no_subtitles))
            return
        }
        Timber.d("Number keys: subtitles on, track %s", choice.index)
        changeSubtitleStream(choice.index)
        toast(context.getString(R.string.keys_subtitles_on, choice.displayTitle))
    }

    /**
     * The first subtitle track that isn't forced/signs only. [streams] already lists the user's
     * subtitle language first.
     */
    private fun firstFullSubtitle(
        playback: CurrentPlayback,
        streams: List<SimpleMediaStream>,
    ): SimpleMediaStream? {
        val forced =
            playback.mediaSourceInfo.mediaStreams
                .orEmpty()
                .filter { it.type == MediaStreamType.SUBTITLE && it.isForced }
                .map { it.index }
                .toSet()
        return streams.firstOrNull { it.index !in forced } ?: streams.firstOrNull()
    }

    private fun toast(text: String) {
        currentToast?.cancel()
        currentToast = Toast.makeText(context, text, Toast.LENGTH_SHORT).also { it.show() }
    }

    private var currentToast: Toast? = null
}

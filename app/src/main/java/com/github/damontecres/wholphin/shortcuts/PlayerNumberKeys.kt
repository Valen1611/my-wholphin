package com.github.damontecres.wholphin.shortcuts

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.media3.common.Player
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.CurrentMediaInfo
import com.github.damontecres.wholphin.ui.playback.CurrentPlayback
import com.github.damontecres.wholphin.ui.playback.isBackKey
import com.github.damontecres.wholphin.ui.playback.isEnterKey
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaStreamType
import timber.log.Timber
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/**
 * Fork: number key shortcuts in the player, see FORK_NOTES.md
 *
 * [Shortcut] has what each key does.
 */
class PlayerNumberKeys(
    private val context: Context,
    private val player: Player,
    private val getCurrentPlayback: () -> CurrentPlayback?,
    private val getMediaInfo: () -> CurrentMediaInfo,
    private val changeSubtitleStream: (Int) -> Unit,
    private val changeAudioStream: (Int) -> Unit,
    private val changeSubtitleDelay: (Duration) -> Unit,
    private val controls: ControllerViewState,
    private val hasNext: () -> Boolean,
) {
    enum class Shortcut(
        val number: Int,
        @param:StringRes val label: Int,
    ) {
        QUEUE(1, R.string.keys_guide_queue),
        PREVIOUS_CHAPTER(2, R.string.keys_guide_previous_chapter),
        NEXT_CHAPTER(3, R.string.keys_guide_next_chapter),
        SUBTITLES_RESET(4, R.string.keys_guide_subtitles_reset),
        SUBTITLES_EARLIER(5, R.string.keys_guide_subtitles_earlier),
        SUBTITLES_LATER(6, R.string.keys_guide_subtitles_later),
        TIME_LEFT(7, R.string.keys_guide_time_left),
        AUDIO(8, R.string.keys_guide_audio),
        SUBTITLES(9, R.string.keys_guide_subtitles),
        GUIDE(0, R.string.keys_guide_guide),
    }

    /** Whether [ShortcutGuide] is on screen */
    var guideVisible by mutableStateOf(false)
        private set

    private val isShow get() = getCurrentPlayback()?.item?.type == BaseItemKind.EPISODE

    /** Those that do something in what is playing: there is no queue in a movie */
    val available: List<Shortcut>
        get() = Shortcut.entries.filter { it != Shortcut.QUEUE || isShow }

    /** Whether [TimeLeftBanner] is on screen */
    var timeLeftVisible by mutableStateOf(false)
        private set

    /**
     * @return true if the key was handled. Both key down and up of a handled key are consumed.
     */
    fun onKeyEvent(event: KeyEvent): Boolean {
        val up = event.type == KeyEventType.KeyUp
        if (guideVisible && (isBackKey(event) || isEnterKey(event))) {
            if (up) showGuide(false)
            return true
        }
        val number = event.number ?: return false
        val shortcut = Shortcut.entries.firstOrNull { it.number == number } ?: return false
        if (up) {
            showGuide(shortcut == Shortcut.GUIDE && !guideVisible)
            run(shortcut)
        }
        return true
    }

    /** The video is paused while the guide is on screen */
    private fun showGuide(show: Boolean) {
        if (show == guideVisible) return
        guideVisible = show
        if (show) {
            resumeAfterGuide = player.playWhenReady
            player.pause()
        } else if (resumeAfterGuide) {
            player.play()
        }
    }

    private var resumeAfterGuide = false

    private fun run(shortcut: Shortcut) {
        when (shortcut) {
            Shortcut.QUEUE -> showQueue()
            Shortcut.TIME_LEFT -> showTimeLeft()
            Shortcut.PREVIOUS_CHAPTER -> changeChapter(next = false)
            Shortcut.NEXT_CHAPTER -> changeChapter(next = true)
            Shortcut.SUBTITLES_RESET -> moveSubtitles { Duration.ZERO }
            Shortcut.SUBTITLES_EARLIER -> moveSubtitles { it - SUBTITLE_STEP }
            Shortcut.SUBTITLES_LATER -> moveSubtitles { it + SUBTITLE_STEP }
            Shortcut.AUDIO -> nextAudio()
            Shortcut.SUBTITLES -> nextSubtitles()
            Shortcut.GUIDE -> {}
        }
    }

    /** The next episodes, the same row as going down in the controls */
    private fun showQueue() {
        when {
            !isShow -> {}
            !hasNext() -> toast(context.getString(R.string.keys_queue_empty))
            controls.controlsVisible && controls.queueRequest > 0 -> controls.hideControls()
            else -> controls.showQueue()
        }
    }

    private fun showTimeLeft() {
        if (player.duration <= 0) {
            toast(context.getString(R.string.keys_time_left_unknown))
        } else {
            timeLeftVisible = !timeLeftVisible
        }
    }

    fun hideTimeLeft() {
        timeLeftVisible = false
    }

    private fun changeChapter(next: Boolean) {
        val chapters = getMediaInfo().chapters
        if (chapters.isEmpty()) {
            toast(context.getString(R.string.keys_no_chapters))
            return
        }
        val target = chapterToGoTo(chapters.map { it.position }, player.currentPosition.milliseconds, next)
        if (target == null) {
            toast(context.getString(R.string.keys_last_chapter))
            return
        }
        val chapter = chapters[target]
        player.seekTo(chapter.position.inWholeMilliseconds)
        toast(chapter.name?.takeIf { it.isNotBlank() } ?: context.getString(R.string.keys_chapter, target + 1))
    }

    /** @param newDelay from the current delay to the new one */
    private fun moveSubtitles(newDelay: (Duration) -> Duration) {
        val playback = getCurrentPlayback() ?: return
        if (getMediaInfo().subtitleStreams.isEmpty()) {
            toast(context.getString(R.string.keys_no_subtitles))
            return
        }
        if (!playback.subtitleIndexEnabled) {
            toast(context.getString(R.string.keys_subtitles_off))
            return
        }
        val delay = newDelay(playback.subtitleDelay)
        changeSubtitleDelay(delay - playback.subtitleDelay)
        val seconds = String.format(Locale.getDefault(), "%.2f", delay.absoluteValue.toDouble(DurationUnit.SECONDS))
        toast(
            when {
                delay > Duration.ZERO -> context.getString(R.string.keys_subtitles_later, seconds)
                delay < Duration.ZERO -> context.getString(R.string.keys_subtitles_earlier, seconds)
                else -> context.getString(R.string.keys_subtitles_in_time)
            },
        )
    }

    private fun nextAudio() {
        val playback = getCurrentPlayback() ?: return
        val streams = getMediaInfo().audioStreams
        if (streams.size < 2) {
            toast(context.getString(R.string.keys_no_other_audio))
            return
        }
        // If it isn't known which one is playing, it's the first one
        val current = streams.indexOfFirst { it.index == playback.audioIndex }.coerceAtLeast(0)
        val next = streams[(current + 1) % streams.size]
        Timber.d("Number keys: audio, track %s", next.index)
        changeAudioStream(next.index)
        toast(context.getString(R.string.keys_audio, next.displayTitle))
    }

    private fun nextSubtitles() {
        val playback = getCurrentPlayback() ?: return
        val available = getMediaInfo().subtitleStreams.associateBy { it.index }
        val tracks =
            playback.mediaSourceInfo.mediaStreams
                .orEmpty()
                .filter { it.type == MediaStreamType.SUBTITLE && it.index in available }
                .map { SubtitleCycle.Track(it.index, it.language, it.isForced, it.isHearingImpaired) }
        if (tracks.isEmpty()) {
            toast(context.getString(R.string.keys_no_subtitles))
            return
        }
        val next = SubtitleCycle.next(tracks, playback.subtitleIndex)?.let { available[it] }
        Timber.d("Number keys: subtitles, track %s", next?.index)
        changeSubtitleStream(next?.index ?: TrackIndex.DISABLED)
        toast(
            if (next != null) {
                context.getString(R.string.keys_subtitles_on, next.displayTitle)
            } else {
                context.getString(R.string.keys_subtitles_off)
            },
        )
    }

    private fun toast(text: String) {
        currentToast?.cancel()
        currentToast = Toast.makeText(context, text, Toast.LENGTH_SHORT).also { it.show() }
    }

    private var currentToast: Toast? = null

    companion object {
        private val SUBTITLE_STEP = 250.milliseconds
        private val RESTART_CHAPTER_AFTER = 5.seconds

        private val NUMBER_KEYS =
            listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
        private val NUM_PAD_KEYS =
            listOf(
                Key.NumPad0,
                Key.NumPad1,
                Key.NumPad2,
                Key.NumPad3,
                Key.NumPad4,
                Key.NumPad5,
                Key.NumPad6,
                Key.NumPad7,
                Key.NumPad8,
                Key.NumPad9,
            )

        private val KeyEvent.number: Int?
            get() =
                NUMBER_KEYS.indexOf(key).takeIf { it >= 0 }
                    ?: NUM_PAD_KEYS.indexOf(key).takeIf { it >= 0 }

        /**
         * @param chapters where each one starts, in order
         * @return the chapter to go to, or null if there is no next one. Going back restarts the current one,
         * unless it has only just started.
         */
        fun chapterToGoTo(
            chapters: List<Duration>,
            position: Duration,
            next: Boolean,
        ): Int? =
            if (next) {
                chapters.indexOfFirst { it > position }.takeIf { it >= 0 }
            } else {
                chapters.indexOfLast { it <= position - RESTART_CHAPTER_AFTER }.coerceAtLeast(0)
            }
    }
}

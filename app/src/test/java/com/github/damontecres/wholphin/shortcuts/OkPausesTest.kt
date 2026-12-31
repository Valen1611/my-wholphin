package com.github.damontecres.wholphin.shortcuts

import androidx.compose.ui.input.key.KeyEvent
import androidx.media3.common.Player
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.PlaybackKeyHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** Fork: OK in the player pauses and shows the controls, see FORK_NOTES.md */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OkPausesTest {
    private var playing = true
    private val player =
        mockk<Player>(relaxed = true) {
            every { playWhenReady } answers { playing }
            every { isPlaying } answers { playing }
            every { playbackState } returns Player.STATE_READY
            every { playbackSuppressionReason } returns Player.PLAYBACK_SUPPRESSION_REASON_NONE
            every { isCommandAvailable(any()) } returns true
            every { play() } answers { playing = true }
            every { pause() } answers { playing = false }
        }
    private val controls = ControllerViewState(5000, true)
    private val handler =
        PlaybackKeyHandler(
            player = player,
            controlsEnabled = true,
            skipWithLeftRight = true,
            seekBack = 10.seconds,
            seekForward = 30.seconds,
            getDurationMs = { 60_000L },
            controllerViewState = controls,
            updateSkipIndicator = {},
            clearSkipIndicator = {},
            skipBackOnResume = null,
            oneClickPause = true,
            onInteraction = {},
            onStop = {},
            onPlaybackDialogTypeClick = {},
            dpadSeekMode = DpadSeekMode.SEEKBAR_TRICKPLAY,
            onSeekToNext = {},
            onPSeekToPrevious = {},
            showControlsOnPause = true,
        )

    private fun pressOk() {
        listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP).forEach {
            handler.onKeyEvent(KeyEvent(android.view.KeyEvent(it, android.view.KeyEvent.KEYCODE_DPAD_CENTER)))
        }
    }

    @Test
    fun `pauses and shows the controls`() {
        pressOk()
        verify(exactly = 1) { player.pause() }
        assertTrue(controls.controlsVisible)
    }

    @Test
    fun `resumes without the controls if paused and they are hidden`() {
        playing = false
        pressOk()
        verify(exactly = 1) { player.play() }
        assertFalse(controls.controlsVisible)
    }
}

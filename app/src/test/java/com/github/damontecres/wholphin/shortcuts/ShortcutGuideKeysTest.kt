package com.github.damontecres.wholphin.shortcuts

import androidx.compose.ui.input.key.KeyEvent
import androidx.media3.common.Player
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.CurrentMediaInfo
import io.mockk.every
import io.mockk.mockk
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import android.view.KeyEvent as AndroidKeyEvent

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShortcutGuideKeysTest {
    private var playing = true
    private val player =
        mockk<Player>(relaxed = true) {
            every { playWhenReady } answers { playing }
            every { play() } answers { playing = true }
            every { pause() } answers { playing = false }
        }
    private val controls = ControllerViewState(5000, true)
    private var itemType = BaseItemKind.EPISODE
    private var hasNext = true
    private val keys =
        PlayerNumberKeys(
            context = RuntimeEnvironment.getApplication(),
            player = player,
            getCurrentPlayback = { mockk { every { item.type } returns itemType } },
            getMediaInfo = { CurrentMediaInfo.EMPTY },
            changeSubtitleStream = {},
            changeAudioStream = {},
            changeSubtitleDelay = {},
            controls = controls,
            hasNext = { hasNext },
        )

    private fun press(keyCode: Int): Boolean =
        listOf(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.ACTION_UP)
            .map { keys.onKeyEvent(KeyEvent(AndroidKeyEvent(it, keyCode))) }
            .all { it }

    @Test
    fun `pauses while open, and goes on when closed`() {
        listOf(AndroidKeyEvent.KEYCODE_0, AndroidKeyEvent.KEYCODE_BACK, AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_2)
            .forEach { close ->
                assertTrue(press(AndroidKeyEvent.KEYCODE_0))
                assertTrue(keys.guideVisible)
                assertFalse(playing)
                assertTrue(press(close))
                assertFalse(keys.guideVisible)
                assertTrue(playing)
            }
    }

    @Test
    fun `stays paused if it already was`() {
        playing = false
        press(AndroidKeyEvent.KEYCODE_0)
        press(AndroidKeyEvent.KEYCODE_BACK)
        assertFalse(playing)
    }

    @Test
    fun `1 opens the queue and closes it`() {
        press(AndroidKeyEvent.KEYCODE_1)
        assertTrue(controls.controlsVisible && controls.queueRequest > 0)
        press(AndroidKeyEvent.KEYCODE_1)
        assertFalse(controls.controlsVisible || controls.queueRequest > 0)
    }

    @Test
    fun `1 does nothing in a movie or the last episode`() {
        assertTrue(PlayerNumberKeys.Shortcut.QUEUE in keys.available)
        itemType = BaseItemKind.MOVIE
        press(AndroidKeyEvent.KEYCODE_1)
        assertFalse(controls.controlsVisible)
        assertFalse(PlayerNumberKeys.Shortcut.QUEUE in keys.available)
        itemType = BaseItemKind.EPISODE
        hasNext = false
        press(AndroidKeyEvent.KEYCODE_1)
        assertFalse(controls.controlsVisible)
    }

    @Test
    fun `back and OK are left alone without the guide`() {
        assertFalse(press(AndroidKeyEvent.KEYCODE_BACK))
        assertFalse(press(AndroidKeyEvent.KEYCODE_DPAD_CENTER))
    }
}

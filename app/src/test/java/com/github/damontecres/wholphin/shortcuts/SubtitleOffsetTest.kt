package com.github.damontecres.wholphin.shortcuts

import androidx.media3.common.C
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class SubtitleOffsetTest {
    private val video = mockk<Renderer>(relaxed = true) { every { trackType } returns C.TRACK_TYPE_VIDEO }
    private val text = mockk<Renderer>(relaxed = true) { every { trackType } returns C.TRACK_TYPE_TEXT }
    private val inner = RenderersFactory { _, _, _, _, _ -> arrayOf(video, text) }
    private val renderers =
        SubtitleOffsetRenderersFactory(inner)
            .createRenderers(mockk(), mockk(), mockk(), mockk(), mockk())

    @After
    fun reset() {
        SubtitleOffset.delay = Duration.ZERO
    }

    @Test
    fun `only subtitles are moved`() {
        assertSame(video, renderers[0])
        SubtitleOffset.delay = 250.milliseconds
        renderers[1].render(1_000_000, 7)
        verify { text.render(750_000, 7) }
        SubtitleOffset.delay = (-250).milliseconds
        renderers[1].render(1_000_000, 7)
        verify { text.render(1_250_000, 7) }
    }
}

package com.github.damontecres.wholphin.shortcuts

import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import io.github.peerless2012.ass.media.render.AssRenderer
import kotlin.time.Duration

/**
 * Fork: subtitle delay for ExoPlayer, which has none (upstream only supports it with MPV). The subtitle renderers
 * are told that the video is at another position. See FORK_NOTES.md
 */
object SubtitleOffset {
    /** Positive: subtitles show later. There is only one video player at a time. */
    @Volatile
    var delay: Duration = Duration.ZERO
}

@OptIn(UnstableApi::class)
class SubtitleOffsetRenderersFactory(
    private val factory: RenderersFactory,
) : RenderersFactory {
    override fun createRenderers(
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput,
    ): Array<Renderer> =
        factory
            .createRenderers(
                eventHandler,
                videoRendererEventListener,
                audioRendererEventListener,
                textRendererOutput,
                metadataRendererOutput,
            ).map { if (it.trackType == C.TRACK_TYPE_TEXT || it is AssRenderer) SubtitleOffsetRenderer(it) else it }
            .toTypedArray()
}

@OptIn(UnstableApi::class)
class SubtitleOffsetRenderer(
    renderer: Renderer,
) : ForwardingRenderer(renderer) {
    override fun render(
        positionUs: Long,
        elapsedRealtimeUs: Long,
    ) = super.render(positionUs - SubtitleOffset.delay.inWholeMicroseconds, elapsedRealtimeUs)
}

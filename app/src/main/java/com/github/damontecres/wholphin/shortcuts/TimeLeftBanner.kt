package com.github.damontecres.wholphin.shortcuts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.formatDuration
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

data class TimeLeft(
    /** Of the video */
    val left: Duration,
    /** Until it ends, which depends on the playback speed */
    val untilEnd: Duration,
    /** How much has been watched, 0 to 1 */
    val progress: Float,
) {
    /** Without seconds, which only matter in the last minute */
    val shown: Duration
        get() = if (left >= 1.minutes) left.inWholeMinutes.minutes else left.inWholeSeconds.seconds

    companion object {
        /** @return null if the duration isn't known */
        fun of(
            positionMs: Long,
            durationMs: Long,
            speed: Float,
        ): TimeLeft? {
            if (durationMs <= 0) return null
            val left = (durationMs - positionMs).coerceIn(0, durationMs)
            return TimeLeft(
                left = left.milliseconds,
                untilEnd = left.milliseconds / speed.toDouble(),
                progress = 1f - left.toFloat() / durationMs,
            )
        }
    }
}

/**
 * Fork: time left and when the video ends, at the top of the screen for a few seconds. See FORK_NOTES.md
 */
@Composable
fun TimeLeftBanner(
    visible: Boolean,
    player: Player,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var time by remember { mutableStateOf<TimeLeft?>(null) }
    LaunchedEffect(visible, player) {
        if (visible) {
            repeat(SECONDS_VISIBLE) {
                time = TimeLeft.of(player.currentPosition, player.duration, player.playbackParameters.speed)
                delay(1.seconds)
            }
            onHide()
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier,
    ) {
        time?.let { TimeLeftContent(it) }
    }
}

@Composable
private fun TimeLeftContent(time: TimeLeft) {
    val context = LocalContext.current
    val end = formatTime(context, LocalTime.now().plusSeconds(time.untilEnd.inWholeSeconds))
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier
                .padding(top = 28.dp)
                .width(380.dp)
                .background(Color(0xE6141416), RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(R.string.keys_time_left, LocalResources.current.formatDuration(time.shown)),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
            Text(
                text = stringResource(R.string.ends_at, end),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = .75f),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = .2f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(time.progress)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.border),
            )
        }
    }
}

private const val SECONDS_VISIBLE = 5

@PreviewTvSpec
@Composable
private fun TimeLeftPreview() {
    WholphinTheme {
        TimeLeftContent(TimeLeft(42.minutes, 42.minutes, .6f))
    }
}

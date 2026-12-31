package com.github.damontecres.wholphin.shortcuts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.shortcuts.PlayerNumberKeys.Shortcut
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.theme.WholphinTheme

private val KEYPAD =
    listOf(
        listOf(1, 2, 3),
        listOf(4, 5, 6),
        listOf(7, 8, 9),
        listOf(null, 0, null),
    )

/**
 * Fork: what each number key does in the player, laid out like the remote. See FORK_NOTES.md
 */
@Composable
fun ShortcutGuide(
    visible: Boolean,
    shortcuts: List<Shortcut>,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier
                    .background(Color(0xF0141416), RoundedCornerShape(36.dp))
                    .padding(horizontal = 28.dp, vertical = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.keys_guide_title),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            KEYPAD.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { number -> RemoteKey(number, shortcuts.firstOrNull { it.number == number }) }
                }
            }
            Text(
                text = stringResource(R.string.keys_guide_close),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = .6f),
            )
        }
    }
}

@Composable
private fun RemoteKey(
    number: Int?,
    shortcut: Shortcut?,
) {
    val size = Modifier.size(width = 132.dp, height = 76.dp)
    if (number == null) {
        Spacer(size)
        return
    }
    // Keys that do nothing are there, but dimmed
    val color = Color.White.copy(alpha = if (shortcut != null) 1f else .25f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = size.background(Color.White.copy(alpha = if (shortcut != null) .14f else .05f), RoundedCornerShape(20.dp)),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = color,
            )
            shortcut?.let {
                Text(
                    text = stringResource(it.label),
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun ShortcutGuidePreview() {
    WholphinTheme {
        ShortcutGuide(visible = true, shortcuts = Shortcut.entries)
    }
}

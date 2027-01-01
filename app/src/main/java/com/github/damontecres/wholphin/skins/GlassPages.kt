package com.github.damontecres.wholphin.skins

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.components.QuickDetails
import com.github.damontecres.wholphin.ui.nav.ApplicationContentViewModel
import kotlin.math.roundToInt
import org.jellyfin.sdk.model.api.BaseItemKind

/*
 * Fork: the pages of the glass skin, see FORK_NOTES.md. The glass itself is in GlassStage.kt
 */

/** Home and the recommended pages: a small pane over the picture, and the rows on the sheet below */
@Composable
fun GlassHeader(item: BaseItem?) {
    Box(
        contentAlignment = Alignment.BottomStart,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(HOME_PICTURE)
                .glassSheetTop(HOME_PICTURE - 10.dp)
                .padding(bottom = 22.dp),
    ) {
        if (item == null) return@Box
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier =
                Modifier
                    .widthIn(min = 320.dp, max = 480.dp)
                    .frosted(PANE_RADIUS)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            GlassTitle(item, min = 24.sp, max = 32.sp, maxLines = 2)
            secondLine(item)?.let { GlassSmallText(it) }
            // A genre has none
            if (item.ui.quickDetails.basic.isNotBlank()) {
                // Without when it would end, which doesn't fit
                QuickDetails(item.ui.quickDetails, null)
            }
        }
    }
}

/** The page of a movie, show or episode: the poster stands on the edge of the sheet, with everything else beside it */
@Composable
fun GlassDetails(
    item: BaseItem,
    chosenStreams: ChosenStreams?,
    overviewOnClick: () -> Unit,
    onOverviewFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val credits = credits(item)
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .glassSheetTop(DETAILS_PICTURE)
                .padding(start = 8.dp, end = 16.dp, bottom = 8.dp),
    ) {
        ShinyPoster(item, Modifier.padding(top = DETAILS_PICTURE - 58.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).padding(top = DETAILS_PICTURE + 8.dp),
        ) {
            val text = Modifier.padding(start = 8.dp)
            GlassTitle(item, min = 28.sp, max = 44.sp, maxLines = 1, text)
            secondLine(item)?.let { GlassSmallText(it, text) }
            QuickDetails(item.ui.quickDetails, item.timeRemainingOrRuntime.takeIf { item.type != BaseItemKind.SERIES }, text)
            StreamDetails(item, chosenStreams, text)
            Overview(item, 3, overviewOnClick, onOverviewFocus)
            listOfNotNull(credits.director, credits.cast ?: genres(item))
                .joinToString(" · ")
                .takeIf { it.isNotBlank() }
                ?.let { GlassSmallText(it, text) }
        }
    }
}

/** With its reflection below, which is a small bitmap made once */
@Composable
private fun ShinyPoster(
    item: BaseItem,
    modifier: Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.width(POSTER_WIDTH),
    ) {
        PosterImage(
            item = item,
            modifier =
                Modifier
                    .size(POSTER_WIDTH, POSTER_HEIGHT)
                    .clip(RoundedCornerShape(CARD_RADIUS))
                    .glassCover(CARD_RADIUS),
        )
        val context = LocalContext.current
        val url = posterUrl(item)
        val density = LocalDensity.current
        val reflection =
            remember(url, density) {
                // Half the size of the poster is enough for a reflection
                val width = with(density) { (POSTER_WIDTH / 2).toPx() }.roundToInt()
                ImageRequest
                    .Builder(context)
                    .data(url)
                    .size(width, width * 3 / 2)
                    .allowHardware(false)
                    .transformations(ReflectionTransformation())
                    .build()
            }
        AsyncImage(
            model = reflection,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.size(POSTER_WIDTH, POSTER_HEIGHT * REFLECTION),
        )
    }
}

/** A show and its focused episode. The page has no room for the picture above, so it is seen through a window in the glass */
@Composable
fun GlassEpisode(
    series: BaseItem,
    episode: BaseItem?,
    chosenStreams: ChosenStreams?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier.fillMaxWidth().height(148.dp).padding(end = 16.dp, top = 4.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f).padding(start = 8.dp).align(Alignment.Bottom),
        ) {
            GlassTitle(series, min = 28.sp, max = 44.sp, maxLines = 1)
            GlassSmallText(episode?.let { secondLine(it) }.orEmpty())
            QuickDetails(episode?.ui?.quickDetails, episode?.timeRemainingOrRuntime)
            if (episode != null) StreamDetails(episode, chosenStreams)
        }
        Spacer(Modifier.size(256.dp, 144.dp).clearWindow(PANE_RADIUS))
    }
}

/** Libraries: the picture fills the left of the screen, with what is focused in a pane at its foot */
@Composable
fun BoxScope.GlassLibrarySide(
    item: BaseItem?,
    viewModel: ApplicationContentViewModel = hiltViewModel(),
) {
    GlassSheetSide(PAGE_START + LIBRARY_SIDE)
    LaunchedEffect(item) {
        // Upstream only does it with an option that is off by default, and it does nothing the second time
        if (item != null) viewModel.backdropService.submit(item)
    }
    if (item != null) GlassLibraryPane(item, Modifier.align(Alignment.BottomStart))
}

@Composable
fun GlassLibraryPane(
    item: BaseItem,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            modifier
                .padding(bottom = 20.dp)
                .width(LIBRARY_SIDE - 16.dp)
                .frosted(PANE_RADIUS)
                .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        GlassTitle(item, min = 20.sp, max = 28.sp, maxLines = 2)
        Details(item, Glass.text, TextAlign.Start)
        secondLine(item)?.let { GlassSmallText(it) }
        item.data.overview?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                color = Glass.text,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Each tab is a pane of its own: they can be over the picture */
@Composable
fun GlassTab(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
) {
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .padding(end = 8.dp)
                .height(30.dp)
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .frosted(4.dp)
                .glassTile(focused, selected)
                .padding(horizontal = 14.dp),
    ) {
        Text(
            text = title,
            color = if (focused) Glass.dark else Glass.text,
            fontSize = 14.sp,
            maxLines = 1,
        )
    }
}

/** Thin, like the menus of the PlayStation 3 */
@Composable
private fun GlassTitle(
    item: BaseItem,
    min: TextUnit,
    max: TextUnit,
    maxLines: Int,
    modifier: Modifier = Modifier,
) = SkinTitle(
    item = item,
    style = TextStyle(color = Glass.text, fontWeight = FontWeight.Light, lineHeight = 1.12.em),
    min = min,
    max = max,
    maxLines = maxLines,
    modifier = modifier,
    uppercase = false,
)

@Composable
private fun GlassSmallText(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text = text,
    color = Glass.dimText,
    style = MaterialTheme.typography.bodyMedium,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** Under the menu. The rows of home start right below, with a bit of the sheet above, and the page of a movie fits its buttons */
private val HOME_PICTURE = 200.dp
private val DETAILS_PICTURE = 154.dp

private val POSTER_WIDTH = 154.dp
private val POSTER_HEIGHT = 231.dp

/** From the margin of the page to the sheet */
private val LIBRARY_SIDE = 272.dp
val GLASS_LIBRARY_PADDING = LIBRARY_SIDE + 16.dp

private val PANE_RADIUS = 8.dp
private val CARD_RADIUS = 5.dp

/** [orb]: the round blue button that starts the menu, which stretches to show its name while it is focused */
fun Modifier.glassMenuItem(
    focused: Boolean,
    selected: Boolean,
    orb: Boolean,
): Modifier = if (orb && !focused) glassOrb() else glassTile(focused, selected)

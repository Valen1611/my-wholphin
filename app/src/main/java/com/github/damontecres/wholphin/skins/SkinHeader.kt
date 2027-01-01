package com.github.damontecres.wholphin.skins

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.AppSkin
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.QuickDetails
import com.github.damontecres.wholphin.ui.nav.ApplicationContentViewModel
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/** Fork: what is focused, at the top of home and of the recommended pages, see FORK_NOTES.md */
@Composable
fun SkinHeader(
    item: BaseItem?,
    skin: AppSkin,
) {
    when (skin) {
        AppSkin.SKIN_MARQUEE -> MarqueeHeader(item)
        AppSkin.SKIN_GLASS -> GlassHeader(item)
        else -> PosterHeader(item)
    }
}

/** The backdrop between two strips of bulbs, with the title on a cinema sign */
@Composable
private fun MarqueeHeader(item: BaseItem?) =
    MarqueeStage(height = 208.dp, pictureWidth = 540.dp) {
        if (item != null) {
            MarqueeSign(item, item, listOfNotNull(secondLine(item)), showEnd = false, width = 450.dp, height = 158.dp)
        }
    }

/** [corner] goes over the picture */
@Composable
fun MarqueeStage(
    height: Dp,
    pictureWidth: Dp,
    corner: @Composable () -> Unit = {},
    viewModel: ApplicationContentViewModel = hiltViewModel(),
    sign: @Composable () -> Unit,
) {
    val backdrop by viewModel.backdropService.backdropFlow.collectAsStateWithLifecycle()
    Box(
        Modifier
            .bleedToEdges()
            .fillMaxWidth()
            .height(height)
            .bulbs(),
    ) {
        AsyncImage(
            model = backdrop.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // Almost from the top, where the heads are
            alignment = BiasAlignment(0f, -.85f),
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(vertical = STRIP_HEIGHT)
                    .width(pictureWidth)
                    .fillMaxHeight(),
        )
        Box(Modifier.align(Alignment.CenterStart).padding(start = 36.dp)) { sign() }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = STRIP_HEIGHT + 8.dp)) { corner() }
    }
}

/** The title of one item with the details of another, like a show and its episode */
@Composable
fun MarqueeSign(
    titled: BaseItem,
    detailed: BaseItem?,
    lines: List<String>,
    showEnd: Boolean,
    width: Dp,
    height: Dp,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier =
            Modifier
                .size(width, height)
                .background(Marquee.sign)
                .border(6.dp, Marquee.signEdge)
                .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.weight(1f).fillMaxWidth()) {
            SkinTitle(
                item = titled,
                style = TextStyle(fontFamily = Marquee.font, color = Marquee.letters, lineHeight = 1.em),
                min = 28.sp,
                max = 84.sp,
                maxLines = 2,
                modifier = Modifier,
            )
        }
        for (line in lines) {
            SignLine()
            Text(
                text = line,
                color = Marquee.letters,
                fontFamily = Marquee.font,
                fontSize = 24.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val details = detailed?.ui?.quickDetails
        // A genre has none
        if (details != null && details.basic.isNotBlank()) {
            SignLine()
            // It takes its color from the theme, and the sign is light
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(onSurface = Marquee.letters)) {
                CompositionLocalProvider(LocalContentColor provides Marquee.letters) {
                    QuickDetails(
                        details = details,
                        timeRemaining = detailed.timeRemainingOrRuntime.takeIf { showEnd },
                        textStyle = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                    )
                }
            }
        }
    }
}

@Composable
fun SignLine() =
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(Marquee.signLine),
    )

/** A huge title, straight on the color of the page */
@Composable
private fun PosterHeader(item: BaseItem?) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(204.dp)
                .padding(start = 8.dp, top = 4.dp),
    ) {
        if (item == null) return@Column
        SkinTitle(
            item = item,
            style = TextStyle(fontFamily = Poster.font, color = Poster.paper, lineHeight = 1.12.em),
            min = 26.sp,
            max = 92.sp,
            maxLines = 2,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        QuickDetails(item.ui.quickDetails, item.timeRemainingOrRuntime, endsAt = item.data.endDate)
        val text = listOfNotNull(secondLine(item), item.data.overview?.takeIf { it.isNotBlank() }).joinToString(". ")
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Poster.paper,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The poster skin shows the real poster along the right side. The rows leave room for it with [skinSidePadding] */
@Composable
fun BoxScope.SkinSide(item: BaseItem?) {
    if (LocalPageSkin.current != AppSkin.SKIN_POSTER) return
    var shown by remember { mutableStateOf(item) }
    LaunchedEffect(item) {
        // Not one per card when going quickly through a row
        if (shown != null) delay(300)
        shown = item
    }
    PosterImage(
        item = shown,
        modifier =
            Modifier
                .align(Alignment.TopEnd)
                .width(SIDE_WIDTH)
                .fillMaxHeight(),
    )
}

/** Always asked for at the same size, so going from a library to a movie doesn't load it again */
@Composable
fun PosterImage(
    item: BaseItem?,
    modifier: Modifier,
) {
    AsyncImage(
        model = posterUrl(item),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
fun posterUrl(item: BaseItem?): String? {
    val images = LocalImageUrlService.current
    val heightPx = with(LocalDensity.current) { 480.dp.roundToPx() }
    return remember(item) {
        item?.let {
            it.imageUrlOverride
                ?: images.getItemImageUrl(it, ImageType.PRIMARY, fillHeight = heightPx, useSeriesForPrimary = true)
        }
    }
}

@Composable
fun Modifier.skinSidePadding(): Modifier =
    if (LocalPageSkin.current == AppSkin.SKIN_POSTER) padding(end = SIDE_WIDTH + 20.dp) else this

/** As big as fits */
@Composable
fun SkinTitle(
    item: BaseItem,
    style: TextStyle,
    min: TextUnit,
    max: TextUnit,
    maxLines: Int,
    modifier: Modifier,
    uppercase: Boolean = true,
) {
    val title =
        when (item.type) {
            BaseItemKind.EPISODE, BaseItemKind.SEASON -> item.data.seriesName
            else -> item.title
        }
    BasicText(
        text = title.orEmpty().let { if (uppercase) it.uppercase() else it },
        style = style,
        maxLines = maxLines,
        // With an ellipsis, a single line too high for its place counts as fitting
        overflow = TextOverflow.Clip,
        // Big steps: fewer sizes to try
        autoSize = remember(min, max) { TextAutoSize.StepBased(min, max, 4.sp) },
        modifier = modifier,
    )
}

/** The name of the episode, whose number is in the details, and where it was left */
@Composable
fun secondLine(item: BaseItem): String? {
    val minute = resumeMinute(item.data.userData?.playbackPositionTicks)
    return listOfNotNull(
        item.name.takeIf { item.type == BaseItemKind.EPISODE || item.type == BaseItemKind.SEASON },
        minute?.let { stringResource(R.string.skin_continue_at, it) },
    ).joinToString(" · ").ifBlank { null }
}

/** Null if it wasn't started, or was left within the first minute */
fun resumeMinute(ticks: Long?): Int? = ticks?.let { (it / TICKS_PER_MINUTE).toInt() }?.takeIf { it > 0 }

private const val TICKS_PER_MINUTE = 600_000_000L

val STRIP_HEIGHT = 14.dp
val SIDE_WIDTH = 300.dp

/** Out to the sides of the screen, over the page's margins */
private fun Modifier.bleedToEdges(): Modifier =
    layout { measurable, constraints ->
        val start = PAGE_START.roundToPx()
        val width = constraints.maxWidth + start + PAGE_END.roundToPx()
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(constraints.maxWidth, placeable.height) { placeable.place(-start, 0) }
    }

/** A strip of bulbs above and below. The points are only worked out when the size changes, and drawn in two calls */
private fun Modifier.bulbs(): Modifier =
    drawWithCache {
        val strip = STRIP_HEIGHT.toPx()
        val gap = 24.dp.toPx()
        val on = mutableListOf<Offset>()
        val dim = mutableListOf<Offset>()
        for (y in listOf(strip / 2, size.height - strip / 2)) {
            var i = 0
            while (gap / 2 + i * gap < size.width) {
                (if (i % 2 == 0) dim else on) += Offset(gap / 2 + i * gap, y)
                i++
            }
        }
        val stripSize = Size(size.width, strip)
        onDrawBehind {
            drawRect(Marquee.dark, size = stripSize)
            drawRect(Marquee.dark, topLeft = Offset(0f, size.height - strip), size = stripSize)

            fun bulbs(
                points: List<Offset>,
                color: Color,
            ) = drawPoints(points, PointMode.Points, color, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
            bulbs(on, Marquee.bulbOn)
            bulbs(dim, Marquee.bulbDim)
        }
    }

/** Bulbs along the four sides */
fun Modifier.bulbFrame(): Modifier =
    drawWithCache {
        val strip = STRIP_HEIGHT.toPx()
        val gap = 24.dp.toPx()
        val across = ((size.width - strip) / gap).toInt().coerceAtLeast(1)
        val down = ((size.height - strip) / gap).toInt().coerceAtLeast(1)
        val points = mutableListOf<Offset>()
        // Around, so they alternate at the corners too
        for (i in 0 until across) points += Offset(strip / 2 + i * (size.width - strip) / across, strip / 2)
        for (i in 0 until down) points += Offset(size.width - strip / 2, strip / 2 + i * (size.height - strip) / down)
        for (i in across downTo 1) points += Offset(strip / 2 + i * (size.width - strip) / across, size.height - strip / 2)
        for (i in down downTo 1) points += Offset(strip / 2, strip / 2 + i * (size.height - strip) / down)
        val on = points.filterIndexed { i, _ -> i % 2 == 0 }
        val dim = points.filterIndexed { i, _ -> i % 2 == 1 }
        onDrawBehind {
            drawRect(Marquee.dark)
            drawPoints(on, PointMode.Points, Marquee.bulbOn, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
            drawPoints(dim, PointMode.Points, Marquee.bulbDim, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
        }
    }

package com.github.damontecres.wholphin.skins

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.AppSkin
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.ViewOptions
import com.github.damontecres.wholphin.ui.components.ViewOptionsType
import com.github.damontecres.wholphin.ui.components.rememberQuickDetailsContentMap
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/*
 * Fork: libraries with a skin, see FORK_NOTES.md. What is focused goes in a column beside the posters, which are bigger
 */

/** Only beside posters: the lists, and the option to show the details above, already have a place for them */
@Composable
private fun hasSide(options: ViewOptions): Boolean =
    !LocalPageSkin.current.isOriginal && options.type == ViewOptionsType.GRID && !options.showDetails

/** Room for [SkinLibrarySide] */
@Composable
fun Modifier.skinLibraryPadding(options: ViewOptions): Modifier =
    when {
        !hasSide(options) -> this
        LocalPageSkin.current == AppSkin.SKIN_MARQUEE -> padding(start = SIGN_WIDTH + 12.dp)
        LocalPageSkin.current == AppSkin.SKIN_GLASS -> padding(start = GLASS_LIBRARY_PADDING)
        else -> padding(end = SIDE_WIDTH + 12.dp)
    }

/** Fewer columns than chosen, since the posters have less room */
@Composable
fun skinColumns(options: ViewOptions): Int =
    if (hasSide(options)) columnsFor(LocalPageSkin.current, options.columns) else options.columns

fun columnsFor(
    skin: AppSkin,
    columns: Int,
): Int =
    when (skin) {
        AppSkin.SKIN_MARQUEE -> columns - 1
        AppSkin.SKIN_POSTER, AppSkin.SKIN_GLASS -> columns * 2 / 3
        else -> columns
    }.coerceIn(1, columns.coerceAtLeast(1))

/** Whether the name goes below the card. Not when the poster already has it, and it is beside too */
@Composable
fun skinShowsTitle(
    item: BaseItem?,
    options: ViewOptions,
): Boolean = !hasSide(options) || item == null || item.type !in withPoster

private val withPoster = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.BOX_SET)

@Composable
fun BoxScope.SkinLibrarySide(
    item: BaseItem?,
    options: ViewOptions,
) {
    if (!hasSide(options)) return
    var shown by remember { mutableStateOf(item) }
    LaunchedEffect(item) {
        // Not one per poster when going quickly through them
        if (shown != null) delay(250)
        shown = item
    }
    when (LocalPageSkin.current) {
        AppSkin.SKIN_MARQUEE -> TallSign(shown, Modifier.align(Alignment.TopStart))
        AppSkin.SKIN_GLASS -> GlassLibrarySide(shown)
        else -> PosterSide(shown, Modifier.align(Alignment.TopEnd))
    }
}

/** The kind of sign that hangs from the front of a cinema, with bulbs all around */
@Composable
private fun TallSign(
    item: BaseItem?,
    modifier: Modifier,
) {
    val images = LocalImageUrlService.current
    val widthPx = with(LocalDensity.current) { SIGN_WIDTH.roundToPx() }
    Box(
        modifier
            .padding(top = 4.dp, bottom = 16.dp)
            .width(SIGN_WIDTH)
            .fillMaxHeight()
            .bulbFrame()
            .padding(STRIP_HEIGHT),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Marquee.sign)
                    .border(5.dp, Marquee.signEdge)
                    .padding(14.dp),
        ) {
            if (item == null) return@Column
            val still =
                remember(item) {
                    item.data.backdropImageTags
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { images.getItemImageUrl(item, ImageType.BACKDROP, fillWidth = widthPx) }
                }
            if (still != null) {
                AsyncImage(
                    model = still,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9),
                )
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                SkinTitle(
                    item = item,
                    style =
                        TextStyle(
                            fontFamily = Marquee.font,
                            color = Marquee.letters,
                            lineHeight = 1.em,
                            textAlign = TextAlign.Center,
                        ),
                    min = 24.sp,
                    max = 60.sp,
                    maxLines = 4,
                    modifier = Modifier,
                )
            }
            SignLine()
            Details(item, Marquee.letters, TextAlign.Center)
            secondLine(item)?.let {
                SignLine()
                Text(
                    text = it,
                    color = Marquee.signEdge,
                    fontFamily = Marquee.font,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The real poster, with its name below like in a shop window */
@Composable
private fun PosterSide(
    item: BaseItem?,
    modifier: Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            modifier
                .width(SIDE_WIDTH)
                .fillMaxHeight()
                .padding(bottom = 14.dp),
    ) {
        PosterImage(item, Modifier.weight(1f).fillMaxWidth())
        if (item == null) return@Column
        // Always as high, so the poster doesn't change size
        Box(contentAlignment = Alignment.BottomStart, modifier = Modifier.height(76.dp).fillMaxWidth()) {
            SkinTitle(
                item = item,
                style = TextStyle(fontFamily = Poster.font, color = Poster.paper, lineHeight = 1.12.em),
                min = 22.sp,
                max = 46.sp,
                maxLines = 2,
                modifier = Modifier,
            )
        }
        Details(item, Poster.paper, TextAlign.Start)
    }
}

/** The year, how long it is and the ratings, in as many lines as needed */
@Composable
fun Details(
    item: BaseItem,
    color: Color,
    align: TextAlign,
) {
    val details = item.ui.quickDetails
    val text: AnnotatedString =
        remember(details) {
            buildAnnotatedString {
                append(details.basic)
                details.officialRating?.let(::append)
                details.communityRating?.let(::append)
                details.criticRating?.let(::append)
            }
        }
    val style = MaterialTheme.typography.titleSmall
    Text(
        text = text,
        color = color,
        style = style,
        textAlign = align,
        inlineContent = rememberQuickDetailsContentMap(style),
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

private val SIGN_WIDTH = 236.dp

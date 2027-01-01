package com.github.damontecres.wholphin.skins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.AppSkin
import com.github.damontecres.wholphin.ui.components.OverviewText
import com.github.damontecres.wholphin.ui.components.QuickDetails
import com.github.damontecres.wholphin.ui.components.VideoStreamDetails
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.BaseItemPerson
import org.jellyfin.sdk.model.api.PersonKind

/** Fork: the top of the page of a movie, show or episode, in place of upstream's header. See FORK_NOTES.md */
@Composable
fun SkinDetailsHeader(
    item: BaseItem,
    chosenStreams: ChosenStreams?,
    overviewOnClick: () -> Unit,
    onOverviewFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalPageSkin.current == AppSkin.SKIN_GLASS) {
        GlassDetails(item, chosenStreams, overviewOnClick, onOverviewFocus, modifier)
        return
    }
    val credits = credits(item)
    if (LocalPageSkin.current == AppSkin.SKIN_MARQUEE) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier.padding(bottom = 12.dp),
        ) {
            MarqueeDetails(item, item, credits.cast ?: genres(item), chosenStreams, height = 244.dp)
            Overview(item, 3, overviewOnClick, onOverviewFocus, Modifier.widthIn(max = 780.dp))
            credits.director?.let {
                Text(
                    text = it,
                    color = Marquee.light,
                    fontFamily = Marquee.font,
                    fontSize = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = TEXT_START),
                )
            }
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = modifier.padding(top = 8.dp, bottom = 12.dp),
        ) {
            val text = Modifier.padding(start = TEXT_START)
            (item.data.taglines?.firstOrNull { it.isNotBlank() } ?: secondLine(item))?.let {
                PosterLetters(it, text)
            }
            PosterTitle(item, max = 104, maxLines = 2, text.height(136.dp).fillMaxWidth())
            QuickDetails(item.ui.quickDetails, item.timeRemainingOrRuntime.takeIf { item.type != BaseItemKind.SERIES }, text)
            StreamDetails(item, chosenStreams, text)
            Overview(item, 3, overviewOnClick, onOverviewFocus)
            // The block of credits at the foot of a movie poster
            listOfNotNull(credits.director, credits.cast, genres(item))
                .joinToString("  ·  ")
                .takeIf { it.isNotBlank() }
                ?.let { PosterLetters(it, text, maxLines = 2) }
        }
    }
}

/** Fork: the show and its focused episode, above the row of episodes. Lower than the others, so the row and its buttons fit */
@Composable
fun SkinEpisodeHeader(
    series: BaseItem,
    episode: BaseItem?,
    chosenStreams: ChosenStreams?,
    overviewOnClick: () -> Unit,
    onOverviewFocus: () -> Unit,
) {
    if (LocalPageSkin.current == AppSkin.SKIN_MARQUEE) {
        MarqueeDetails(series, episode, null, chosenStreams, height = 164.dp)
    } else if (LocalPageSkin.current == AppSkin.SKIN_GLASS) {
        GlassEpisode(series, episode, chosenStreams)
    } else {
        val text = Modifier.padding(start = TEXT_START)
        PosterTitle(series, max = 72, maxLines = 1, text.height(88.dp).fillMaxWidth())
        PosterLetters(episode?.let { secondLine(it) }.orEmpty(), text)
        QuickDetails(episode?.ui?.quickDetails, episode?.timeRemainingOrRuntime, text)
        if (episode != null) StreamDetails(episode, chosenStreams, text)
    }
    // Of a fixed height, so the row doesn't move when going from one episode to another
    OverviewText(
        overview = episode?.data?.overview.orEmpty(),
        maxLines = 2,
        onClick = overviewOnClick,
        modifier = Modifier.widthIn(max = 780.dp).onFocusChanged { if (it.isFocused) onOverviewFocus() },
    )
}

@Composable
private fun MarqueeDetails(
    titled: BaseItem,
    detailed: BaseItem?,
    extra: String?,
    chosenStreams: ChosenStreams?,
    height: Dp,
) = MarqueeStage(
    height = height,
    pictureWidth = 540.dp,
    corner = { if (detailed != null) StreamDetails(detailed, chosenStreams) },
) {
    MarqueeSign(
        titled = titled,
        detailed = detailed,
        lines = listOfNotNull(detailed?.let { secondLine(it) }, extra),
        // Without it in a show: it would be when an episode started now ends
        showEnd = detailed?.type != BaseItemKind.SERIES,
        width = 560.dp,
        height = height - 44.dp,
    )
}

@Composable
private fun PosterTitle(
    item: BaseItem,
    max: Int,
    maxLines: Int,
    modifier: Modifier,
) = SkinTitle(
    item = item,
    style = TextStyle(fontFamily = Poster.font, color = Poster.paper, lineHeight = 1.12.em),
    min = 26.sp,
    max = max.sp,
    maxLines = maxLines,
    modifier = modifier,
)

/** The narrow capitals of the small print in movie posters */
@Composable
private fun PosterLetters(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) = Text(
    text = text.uppercase(),
    color = Poster.paper.copy(alpha = .85f),
    fontFamily = Marquee.font,
    fontSize = 20.sp,
    letterSpacing = .06.em,
    lineHeight = 1.15.em,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

@Composable
fun StreamDetails(
    item: BaseItem,
    chosenStreams: ChosenStreams?,
    modifier: Modifier = Modifier,
) {
    if (item.type != BaseItemKind.SERIES) {
        VideoStreamDetails(chosenStreams, item.data.mediaSourceCount ?: 0, modifier)
    }
}

@Composable
fun Overview(
    item: BaseItem,
    maxLines: Int,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val overview = item.data.overview?.takeIf { it.isNotBlank() } ?: return
    OverviewText(
        overview = overview,
        maxLines = maxLines,
        onClick = onClick,
        textBoxHeight = Dp.Unspecified,
        modifier = modifier.onFocusChanged { if (it.isFocused) onFocus() },
    )
}

class Credits(
    val director: String?,
    val cast: String?,
)

@Composable
fun credits(item: BaseItem): Credits {
    val people = item.data.people
    val directors = remember(people) { people.names(PersonKind.DIRECTOR, 2) }
    val cast = remember(people) { people.names(PersonKind.ACTOR, 3) }
    return Credits(
        director = directors?.let { stringResource(R.string.directed_by, it) },
        cast = cast?.let { stringResource(R.string.skin_with, it) },
    )
}

/** The first ones, which are the main ones. Null if there are none */
fun List<BaseItemPerson>?.names(
    kind: PersonKind,
    max: Int,
): String? =
    orEmpty()
        .filter { it.type == kind }
        .mapNotNull { it.name?.takeIf(String::isNotBlank) }
        .distinct()
        .take(max)
        .joinToString(", ")
        .ifBlank { null }

fun genres(item: BaseItem): String? =
    item.data.genres
        .orEmpty()
        .take(3)
        .joinToString(", ")
        .ifBlank { null }

private val TEXT_START = 8.dp

package com.github.damontecres.wholphin.recommendations.rows

import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.HomeGetItemsFilter
import com.github.damontecres.wholphin.recommendations.RecommendationTuning
import com.github.damontecres.wholphin.recommendations.cache.LibraryItem
import com.github.damontecres.wholphin.recommendations.profile.Dimension
import com.github.damontecres.wholphin.recommendations.profile.decade
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

private val BOTH_KINDS = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES)

/** Max IDs put in a "view more" query */
private const val VIEW_MORE_MAX_IDS = 100

private fun RowContext.string(
    movieRes: Int,
    seriesRes: Int,
    kind: BaseItemKind,
    vararg args: Any,
) = context.getString(if (kind == BaseItemKind.MOVIE) movieRes else seriesRes, *args)

private fun idsFilter(items: List<LibraryItem>) = HomeGetItemsFilter(ids = items.take(VIEW_MORE_MAX_IDS).map { it.id })

/** Top-K values of a metadata dimension present in the user's items of a kind */
private fun RowContext.topValues(
    dimension: Dimension,
    kind: BaseItemKind,
    present: (LibraryItem, String) -> Boolean,
) = profile
    .top(dimension)
    .filter { (key, _) -> ofKind(kind).any { present(it, key) } }
    .take(RecommendationTuning.TOP_K)

/** "{Genre} movies" / "{Genre} series" */
object GenreTemplate : RowTemplate {
    override val type = TemplateType.GENRE

    override fun candidates(ctx: RowContext) =
        BOTH_KINDS.flatMap { kind ->
            ctx.topValues(Dimension.GENRE, kind) { item, key -> item.genres.any { it.id.toString() == key } }.map { (key, affinity) ->
                RowCandidate(
                    type = type,
                    key = key,
                    kind = kind,
                    title = ctx.string(R.string.rec_genre_movies, R.string.rec_genre_series, kind, affinity.name),
                    affinity = affinity.weight,
                    items = ctx.ofKind(kind).filter { item -> item.genres.any { it.id.toString() == key } },
                    viewMore = HomeGetItemsFilter(genreIds = listOf(UUID.fromString(key))),
                )
            }
        }
}

/** "Movies from the {decade}" */
object DecadeTemplate : RowTemplate {
    override val type = TemplateType.DECADE

    override fun candidates(ctx: RowContext) =
        ctx.topValues(Dimension.DECADE, BaseItemKind.MOVIE) { item, key -> item.decade.toString() == key }.map { (key, affinity) ->
            val decade = key.toInt()
            // "90s" for the 1900s, "2000s" after
            val label = if (decade in 1900..1999) (decade % 100).toString().padStart(2, '0') else decade.toString()
            RowCandidate(
                type = type,
                key = key,
                kind = BaseItemKind.MOVIE,
                title = ctx.context.getString(R.string.rec_decade_movies, label),
                affinity = affinity.weight,
                items = ctx.ofKind(BaseItemKind.MOVIE).filter { it.decade == decade },
                viewMore = HomeGetItemsFilter(years = (decade..decade + 9).toList()),
            )
        }
}

/** "Movies from {studio}" / "Series from {studio}" */
object StudioTemplate : RowTemplate {
    override val type = TemplateType.STUDIO

    override fun candidates(ctx: RowContext) =
        BOTH_KINDS.flatMap { kind ->
            ctx.topValues(Dimension.STUDIO, kind) { item, key -> item.studios.any { it.id.toString() == key } }.map { (key, affinity) ->
                RowCandidate(
                    type = type,
                    key = key,
                    kind = kind,
                    title = ctx.string(R.string.rec_studio_movies, R.string.rec_studio_series, kind, affinity.name),
                    affinity = affinity.weight,
                    items = ctx.ofKind(kind).filter { item -> item.studios.any { it.id.toString() == key } },
                    viewMore = HomeGetItemsFilter(studioIds = listOf(UUID.fromString(key))),
                )
            }
        }
}

/** "Movies starring {actor}" or "Movies directed by {director}", from the item IDs stored in the profile */
class PersonTemplate(
    private val dimension: Dimension,
) : RowTemplate {
    override val type = if (dimension == Dimension.ACTOR) TemplateType.ACTOR else TemplateType.DIRECTOR

    override fun candidates(ctx: RowContext) =
        ctx.profile.people.filter { it.dimension == dimension }.flatMap { person ->
            val personItems = person.itemIds.mapNotNull { ctx.byId[it] }
            BOTH_KINDS.map { kind ->
                RowCandidate(
                    type = type,
                    key = person.personId,
                    kind = kind,
                    title =
                        if (dimension == Dimension.ACTOR) {
                            ctx.string(R.string.rec_starring_movies, R.string.rec_starring_series, kind, person.name)
                        } else {
                            ctx.string(R.string.rec_directed_movies, R.string.rec_directed_series, kind, person.name)
                        },
                    affinity = person.affinity,
                    items = personItems.filter { it.type == kind },
                    viewMore = HomeGetItemsFilter(personIds = listOf(UUID.fromString(person.personId))),
                )
            }
        }
}

/** "Because you watched {title}", from the server's similar items stored in the profile */
object BecauseYouWatchedTemplate : RowTemplate {
    override val type = TemplateType.BECAUSE_YOU_WATCHED

    override fun candidates(ctx: RowContext) =
        ctx.profile.seeds.mapIndexed { index, seed ->
            val similar = seed.similarIds.mapNotNull { ctx.byId[it] }.filter { it.type == seed.kind }
            RowCandidate(
                type = type,
                key = seed.itemId,
                kind = seed.kind,
                title = ctx.context.getString(R.string.rec_because_you_watched, seed.name),
                // The most recently watched seeds first
                affinity = RecommendationTuning.TEMPLATE_BASE_AFFINITY.getValue(type) * (1 - 0.15 * index),
                items = similar,
                viewMore = idsFilter(similar),
                order = RowOrder.KEEP,
            )
        }
}

/** "Highly rated movies you haven't seen" */
object HighlyRatedTemplate : RowTemplate {
    override val type = TemplateType.HIGHLY_RATED

    override fun candidates(ctx: RowContext) =
        BOTH_KINDS.map { kind ->
            RowCandidate(
                type = type,
                key = "",
                kind = kind,
                title = ctx.string(R.string.rec_highly_rated_movies, R.string.rec_highly_rated_series, kind),
                affinity = RecommendationTuning.TEMPLATE_BASE_AFFINITY.getValue(type),
                items =
                    ctx
                        .ofKind(kind)
                        .filter { !it.played && (it.communityRating ?: 0f) >= RecommendationTuning.HIGH_RATING },
                viewMore =
                    HomeGetItemsFilter(
                        minCommunityRating = RecommendationTuning.HIGH_RATING.toDouble(),
                        isPlayed = false,
                    ),
            )
        }
}

/** "Something short": movies under [RecommendationTuning.SHORT_MAX_RUNTIME] */
object SomethingShortTemplate : RowTemplate {
    override val type = TemplateType.SOMETHING_SHORT

    override fun candidates(ctx: RowContext): List<RowCandidate> {
        // Runtime ticks are 100ns
        val maxTicks = RecommendationTuning.SHORT_MAX_RUNTIME.inWholeMicroseconds * 10
        val minTicks = 20.minutes.inWholeMicroseconds * 10
        val short = ctx.ofKind(BaseItemKind.MOVIE).filter { (it.runTimeTicks ?: 0) in minTicks..maxTicks }
        return listOf(
            RowCandidate(
                type = type,
                key = "",
                kind = BaseItemKind.MOVIE,
                title = ctx.context.getString(R.string.rec_something_short),
                affinity = RecommendationTuning.TEMPLATE_BASE_AFFINITY.getValue(type),
                items = short,
                viewMore = idsFilter(short.filterNot { it.played }),
            ),
        )
    }
}

/** "Rediscover": watched long ago, in random order */
object RediscoverTemplate : RowTemplate {
    override val type = TemplateType.REDISCOVER

    override fun candidates(ctx: RowContext): List<RowCandidate> {
        val before = ctx.nowMs - RecommendationTuning.REDISCOVER_MIN_AGE.inWholeMilliseconds
        return BOTH_KINDS.map { kind ->
            val old = ctx.ofKind(kind).filter { it.played && (it.lastPlayedMs ?: 0L) in 1..before }
            RowCandidate(
                type = type,
                key = "",
                kind = kind,
                title = ctx.string(R.string.rec_rediscover_movies, R.string.rec_rediscover_series, kind),
                affinity = RecommendationTuning.TEMPLATE_BASE_AFFINITY.getValue(type),
                items = old,
                viewMore = idsFilter(old),
                order = RowOrder.RANDOM,
                countWatched = true,
            )
        }
    }
}

/** All templates used for the dynamic rows (exploration is handled by [RowSelector]) */
val ALL_TEMPLATES: List<RowTemplate> =
    listOf(
        GenreTemplate,
        DecadeTemplate,
        StudioTemplate,
        PersonTemplate(Dimension.ACTOR),
        PersonTemplate(Dimension.DIRECTOR),
        BecauseYouWatchedTemplate,
        HighlyRatedTemplate,
        SomethingShortTemplate,
        RediscoverTemplate,
    )

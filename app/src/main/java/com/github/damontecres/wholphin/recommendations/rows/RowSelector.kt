package com.github.damontecres.wholphin.recommendations.rows

import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.HomeGetItemsFilter
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.recommendations.RecommendationTuning
import com.github.damontecres.wholphin.recommendations.cache.LibraryItem
import com.github.damontecres.wholphin.recommendations.profile.Dimension
import com.github.damontecres.wholphin.recommendations.profile.decade
import com.github.damontecres.wholphin.services.HomeRowConfigDisplay
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.util.UUID
import kotlin.math.ln
import kotlin.random.Random

/**
 * Turns candidates into the final dynamic rows:
 * 1. Candidates from every template, dropping those with too few unwatched items
 * 2. Score = affinity × f(unwatched count) × daily noise
 * 3. Greedy MMR-style selection: a cap per template, and candidates repeating items of already
 *    selected rows are penalized (not dropped, eg an actor's movies are often all in a genre row)
 * 4. One exploration row of a genre the profile rarely watches
 * 5. Ordering within each row
 */
object RowSelector {
    fun select(
        ctx: RowContext,
        templates: List<RowTemplate> = ALL_TEMPLATES,
    ): List<CachedRow> {
        val candidates =
            templates
                .flatMap { it.candidates(ctx) }
                .filter { it.count >= RecommendationTuning.MIN_UNWATCHED_ITEMS }
                // Sorted by ID so ties don't depend on the cache's order
                .sortedBy { it.id }
                .map { Scored(it, score(it, ctx.seed), order(it, ctx)) }
                .toMutableList()

        val selected = mutableListOf<Pair<RowCandidate, List<LibraryItem>>>()
        val perTemplate = HashMap<TemplateType, Int>()
        val shown = HashSet<UUID>()
        while (selected.size < RecommendationTuning.MAX_DYNAMIC_ROWS) {
            candidates.removeAll {
                (perTemplate[it.candidate.type] ?: 0) >= (RecommendationTuning.TEMPLATE_CAPS[it.candidate.type] ?: 1)
            }
            val best =
                candidates.maxByOrNull { scored ->
                    val first = scored.ordered.take(RecommendationTuning.OVERLAP_ITEMS)
                    val overlap = first.count { it.id in shown }.toDouble() / first.size
                    scored.score * (1 - RecommendationTuning.OVERLAP_PENALTY * overlap)
                } ?: break
            candidates.remove(best)
            selected.add(best.candidate to best.ordered)
            perTemplate.merge(best.candidate.type, 1, Int::plus)
            shown.addAll(best.ordered.take(RecommendationTuning.OVERLAP_ITEMS).map { it.id })
        }

        exploration(ctx, selected.map { it.first })?.let { candidate ->
            val position = RecommendationTuning.EXPLORATION_POSITION.coerceAtMost(selected.size)
            selected.add(position, candidate to order(candidate, ctx))
        }
        Timber.d(
            "Selected %s rows: %s",
            selected.size,
            selected.joinToString { it.first.id },
        )
        return selected.map { (candidate, items) -> candidate.toCachedRow(items) }
    }

    /**
     * A single list of recommended unwatched items of one [kind], eg for a TV home screen channel:
     * the candidates' items interleaved, best scoring candidates first.
     */
    fun forYou(
        ctx: RowContext,
        kind: BaseItemKind,
        limit: Int,
    ): List<LibraryItem> {
        val rows =
            if (ctx.profile.hasHistory) {
                ALL_TEMPLATES
                    .flatMap { it.candidates(ctx) }
                    .filter { it.kind == kind && !it.countWatched && it.count > 0 }
                    .sortedBy { it.id }
                    .sortedByDescending { score(it, ctx.seed) }
                    .map { order(it, ctx) }
            } else {
                fallback(ctx).map { it.items }.filter { row -> row.firstOrNull()?.type == kind }
            }.map { row -> row.filterNot { it.played } }

        val result = LinkedHashSet<LibraryItem>()
        var index = 0
        while (result.size < limit && rows.any { index < it.size }) {
            rows.forEach { row -> row.getOrNull(index)?.let { if (result.size < limit) result.add(it) } }
            index++
        }
        return result.toList()
    }

    /**
     * Rows for profiles without history: the genres with the most content & highly rated items
     */
    fun fallback(ctx: RowContext): List<CachedRow> {
        val highlyRated =
            HighlyRatedTemplate
                .candidates(ctx)
                .filter { it.count >= RecommendationTuning.MIN_UNWATCHED_ITEMS }
                .map { it.toCachedRow(order(it, ctx)) }
        return FixedGenreRows.build(ctx.context, ctx.items) + highlyRated
    }

    private class Scored(
        val candidate: RowCandidate,
        val score: Double,
        val ordered: List<LibraryItem>,
    )

    fun score(
        candidate: RowCandidate,
        seed: Long,
    ): Double {
        val countFactor =
            (ln(1.0 + candidate.count) / ln(1.0 + RecommendationTuning.COUNT_SATURATION)).coerceAtMost(1.0)
        val noise = 1 + RecommendationTuning.SCORE_NOISE * (Random(seed.derive(candidate.id)).nextDouble() * 2 - 1)
        return candidate.affinity * countFactor * noise
    }

    /**
     * A genre the profile rarely or never watches that still has enough unwatched items
     */
    private fun exploration(
        ctx: RowContext,
        selected: List<RowCandidate>,
    ): RowCandidate? {
        if (!ctx.profile.hasHistory) return null
        val usedGenres = selected.filter { it.type == TemplateType.GENRE }.map { it.key }.toSet()
        val options =
            listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES).flatMap { kind ->
                val ofKind = ctx.ofKind(kind)
                ofKind
                    .flatMap { it.genres }
                    .distinctBy { it.id }
                    .filter { genre ->
                        val key = genre.id.toString()
                        key !in usedGenres &&
                            ctx.profile.affinity(Dimension.GENRE, key) <= RecommendationTuning.EXPLORATION_MAX_AFFINITY
                    }.map { genre ->
                        RowCandidate(
                            type = TemplateType.EXPLORATION,
                            key = genre.id.toString(),
                            kind = kind,
                            title =
                                ctx.context.getString(
                                    if (kind == BaseItemKind.MOVIE) R.string.rec_explore_movies else R.string.rec_explore_series,
                                    genre.name.orEmpty(),
                                ),
                            affinity = 0.0,
                            items = ofKind.filter { item -> item.genres.any { it.id == genre.id } },
                            viewMore = HomeGetItemsFilter(genreIds = listOf(genre.id)),
                        )
                    }.filter { it.count >= RecommendationTuning.MIN_UNWATCHED_ITEMS }
            }
        // Sort first so the pick only depends on the seed, not on the cache's order
        return options.sortedBy { it.id }.randomOrNull(Random(ctx.seed.derive("exploration")))
    }

    /**
     * Order items within a row. Unwatched items always come first.
     */
    fun order(
        candidate: RowCandidate,
        ctx: RowContext,
    ): List<LibraryItem> {
        val seed = ctx.seed.derive(candidate.id)
        return when (candidate.order) {
            RowOrder.KEEP -> {
                candidate.items.sortedBy { it.played }
            }

            RowOrder.RANDOM -> {
                candidate.items.sortedBy { it.id }.shuffled(Random(seed))
            }

            RowOrder.PROFILE -> {
                val scores =
                    candidate.items.associate { item ->
                        item.id to
                            RecommendationTuning.ORDER_SIMILARITY_WEIGHT * similarity(item, ctx) +
                            RecommendationTuning.ORDER_RATING_WEIGHT * (item.communityRating ?: 0f) / 10.0 +
                            RecommendationTuning.ORDER_NOISE_WEIGHT * Random(seed.derive(item.id.toString())).nextDouble()
                    }
                candidate.items.sortedWith(
                    compareBy<LibraryItem> { it.played }.thenByDescending { scores[it.id] },
                )
            }
        }
    }

    /**
     * How close an item is to the profile, 0 to 1: the mean over the item's metadata dimensions of
     * the average affinity of its values. People are not used since they're only known for watched items.
     */
    private fun similarity(
        item: LibraryItem,
        ctx: RowContext,
    ): Double {
        val p = ctx.profile
        val parts =
            listOfNotNull(
                item.genres.takeIf { it.isNotEmpty() }?.map { p.affinity(Dimension.GENRE, it.id.toString()) }?.average(),
                item.studios.takeIf { it.isNotEmpty() }?.map { p.affinity(Dimension.STUDIO, it.id.toString()) }?.average(),
                item.tags.takeIf { it.isNotEmpty() }?.map { p.affinity(Dimension.TAG, it) }?.average(),
                item.decade?.let { p.affinity(Dimension.DECADE, it.toString()) },
            )
        return if (parts.isEmpty()) 0.0 else parts.average()
    }

    private fun RowCandidate.toCachedRow(ordered: List<LibraryItem>): CachedRow =
        CachedRow(
            display =
                HomeRowConfigDisplay(
                    id = 0,
                    title = StringStringProvider(title),
                    config =
                        HomeRowConfig.GetItems(
                            title = title,
                            filter =
                                viewMore.copy(
                                    includeItemTypes = listOf(kind),
                                    recursive = true,
                                ),
                        ),
                ),
            items = ordered,
        )
}

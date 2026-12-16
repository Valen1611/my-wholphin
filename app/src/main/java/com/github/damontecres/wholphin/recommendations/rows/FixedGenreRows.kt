package com.github.damontecres.wholphin.recommendations.rows

import android.content.Context
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.HomeGetItemsFilter
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.recommendations.RecommendationTuning
import com.github.damontecres.wholphin.recommendations.cache.LibraryItem
import com.github.damontecres.wholphin.services.HomeRowConfigDisplay
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.NameGuidPair
import org.jellyfin.sdk.model.api.SortOrder

/**
 * Phase 2: rows for the genres with the most unwatched content, separately for movies and series.
 * No personalization yet; also serves as the fallback for profiles without history.
 */
object FixedGenreRows {
    fun build(
        context: Context,
        items: List<LibraryItem>,
    ): List<CachedRow> =
        genreRows(context, items, BaseItemKind.MOVIE, RecommendationTuning.GENRE_ROWS_MOVIES) +
            genreRows(context, items, BaseItemKind.SERIES, RecommendationTuning.GENRE_ROWS_SERIES)

    private fun genreRows(
        context: Context,
        items: List<LibraryItem>,
        kind: BaseItemKind,
        count: Int,
    ): List<CachedRow> {
        val ofKind = items.filter { it.type == kind }
        val unwatchedPerGenre =
            ofKind
                .filterNot { it.played }
                .flatMap { it.genres }
                .groupingBy { it.id }
                .eachCount()
        return ofKind
            .flatMap { it.genres }
            .distinctBy { it.id }
            .filter { (unwatchedPerGenre[it.id] ?: 0) >= RecommendationTuning.MIN_UNWATCHED_ITEMS }
            .sortedByDescending { unwatchedPerGenre[it.id] }
            .take(count)
            .map { genre -> genreRow(context, ofKind, kind, genre) }
    }

    private fun genreRow(
        context: Context,
        ofKind: List<LibraryItem>,
        kind: BaseItemKind,
        genre: NameGuidPair,
    ): CachedRow {
        val title =
            context.getString(
                if (kind == BaseItemKind.MOVIE) R.string.rec_genre_movies else R.string.rec_genre_series,
                genre.name.orEmpty(),
            )
        val rowItems =
            ofKind
                .filter { item -> item.genres.any { it.id == genre.id } }
                // Unwatched first, then best rated
                .sortedWith(compareBy<LibraryItem> { it.played }.thenByDescending { it.communityRating ?: 0f })
        return CachedRow(
            display =
                HomeRowConfigDisplay(
                    id = 0,
                    title = StringStringProvider(title),
                    config =
                        HomeRowConfig.GetItems(
                            title = title,
                            filter =
                                HomeGetItemsFilter(
                                    includeItemTypes = listOf(kind),
                                    recursive = true,
                                    genreIds = listOf(genre.id),
                                    sortBy = listOf(ItemSortBy.COMMUNITY_RATING),
                                    sortOrder = listOf(SortOrder.DESCENDING),
                                ),
                        ),
                ),
            items = rowItems,
        )
    }
}

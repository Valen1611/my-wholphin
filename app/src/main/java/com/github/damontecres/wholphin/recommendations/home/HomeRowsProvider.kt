package com.github.damontecres.wholphin.recommendations.home

import android.content.Context
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.HomeGetItemsFilter
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.recommendations.cache.LibraryCache
import com.github.damontecres.wholphin.recommendations.profile.UserProfileBuilder
import com.github.damontecres.wholphin.recommendations.rows.CachedRow
import com.github.damontecres.wholphin.recommendations.rows.RowContext
import com.github.damontecres.wholphin.recommendations.rows.RowSelector
import com.github.damontecres.wholphin.recommendations.rows.dailySeed
import com.github.damontecres.wholphin.services.HomePageResolvedSettings
import com.github.damontecres.wholphin.services.HomeRowConfigDisplay
import com.github.damontecres.wholphin.ui.util.ResStringProvider
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import dagger.hilt.android.qualifiers.ApplicationContext
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides the rows for the dynamic home page.
 *
 * Rows are expressed as regular [HomeRowConfig]s so that upstream's loading, rendering and
 * "view more" handling keep working unchanged. Every row holds a single item type (movies or
 * series), except the pinned "Continue watching + Next up" row which intentionally stays mixed.
 *
 * Rows built from the [LibraryCache] are served by [cachedRow] without requests.
 */
@Singleton
class HomeRowsProvider
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val libraryCache: LibraryCache,
        private val profileBuilder: UserProfileBuilder,
    ) {
        /** Items of the cache-backed rows of the last [resolve], by their config */
        @Volatile
        private var cachedRows: Map<HomeRowConfig, CachedRow> = emptyMap()

        fun isEnabled(prefs: AppPreferences): Boolean = !prefs.homePagePreferences.disableDynamicHome

        /**
         * Returns the dynamic home rows if enabled in [prefs], otherwise returns [configured] unchanged.
         *
         * Syncs the [LibraryCache] and rebuilds the user's profile as needed, then selects the
         * dynamic rows locally. The selection only depends on the user's data & the date, so it is
         * stable for the day and the same on every device.
         */
        suspend fun resolve(
            configured: HomePageResolvedSettings,
            prefs: AppPreferences,
        ): HomePageResolvedSettings {
            if (!isEnabled(prefs)) {
                cachedRows = emptyMap()
                return configured
            }
            val userId = configured.userId
            libraryCache.sync(userId)
            val items = libraryCache.getItems(userId)
            val profile = profileBuilder.getProfile(userId, items)
            val ctx =
                RowContext(
                    context = context,
                    items = items,
                    profile = profile,
                    seed = dailySeed(userId),
                    nowMs = System.currentTimeMillis(),
                )
            val dynamicRows =
                if (profile.hasHistory) RowSelector.select(ctx) else RowSelector.fallback(ctx)
            cachedRows = dynamicRows.associateBy { it.display.config }

            val rows = pinnedRows() + dynamicRows.map { it.display }
            Timber.d(
                "Using dynamic home with %s rows (%s cached items, history=%s)",
                rows.size,
                items.size,
                profile.hasHistory,
            )
            return configured.copy(
                rows = rows.mapIndexed { index, row -> row.copy(id = index) },
            )
        }

        /**
         * Returns the data for [config] if it is a cache-backed row, otherwise null so the caller
         * fetches it from the server as usual.
         */
        fun cachedRow(
            config: HomeRowConfig,
            limit: Int,
        ): HomeRowLoadingState? {
            val row = cachedRows[config] ?: return null
            return HomeRowLoadingState.Success(
                title = row.display.title,
                items = row.items.take(limit).map { it.toBaseItem() },
                viewOptions = config.viewOptions,
                rowType = config,
                showViewMore = row.items.size > limit,
            )
        }

        /**
         * Rows always shown at the top of the home page
         */
        private fun pinnedRows(): List<HomeRowConfigDisplay> =
            listOf(
                HomeRowConfigDisplay(
                    id = 0,
                    title = ResStringProvider(R.string.combine_continue_next),
                    config = HomeRowConfig.ContinueWatchingCombined(),
                ),
                getItemsRow(
                    name = context.getString(R.string.rec_recently_added_movies),
                    kind = BaseItemKind.MOVIE,
                    sortBy = ItemSortBy.DATE_CREATED,
                ),
                getItemsRow(
                    name = context.getString(R.string.rec_recently_added_series),
                    kind = BaseItemKind.SERIES,
                    // Series with recently added episodes first, not recently created series
                    sortBy = ItemSortBy.DATE_LAST_CONTENT_ADDED,
                ),
            )

        private fun getItemsRow(
            name: String,
            kind: BaseItemKind,
            sortBy: ItemSortBy,
        ) = HomeRowConfigDisplay(
            id = 0,
            title = StringStringProvider(name),
            config =
                HomeRowConfig.GetItems(
                    title = name,
                    filter =
                        HomeGetItemsFilter(
                            includeItemTypes = listOf(kind),
                            recursive = true,
                            sortBy = listOf(sortBy),
                            sortOrder = listOf(SortOrder.DESCENDING),
                        ),
                ),
        )
    }

package com.github.damontecres.wholphin.recommendations.home

import android.content.Context
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.HomeGetItemsFilter
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.HomePageResolvedSettings
import com.github.damontecres.wholphin.services.HomeRowConfigDisplay
import com.github.damontecres.wholphin.ui.util.ResStringProvider
import com.github.damontecres.wholphin.ui.util.StringStringProvider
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
 * Phase 1: only pinned rows. Later phases append cache-backed & per-profile rows.
 */
@Singleton
class HomeRowsProvider
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        fun isEnabled(prefs: AppPreferences): Boolean = !prefs.homePagePreferences.disableDynamicHome

        /**
         * Returns the dynamic home rows if enabled in [prefs], otherwise returns [configured] unchanged.
         */
        fun resolve(
            configured: HomePageResolvedSettings,
            prefs: AppPreferences,
        ): HomePageResolvedSettings {
            if (!isEnabled(prefs)) return configured
            val rows = pinnedRows()
            Timber.d("Using dynamic home with %s rows", rows.size)
            return configured.copy(
                rows = rows.mapIndexed { index, row -> row.copy(id = index) },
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
                    name = name,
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

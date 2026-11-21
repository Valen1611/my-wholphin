package com.github.damontecres.wholphin.recommendations

import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/**
 * Every tunable parameter of the dynamic home in one place
 */
object RecommendationTuning {
    // ---- LibraryCache sync ----

    /** Minimum time between incremental metadata syncs (new/changed items) */
    val METADATA_SYNC_INTERVAL = 6.hours

    /** Minimum time between watched/favorite state syncs. Cheap, so done often */
    val USER_DATA_SYNC_INTERVAL = 2.minutes

    /** Minimum time between checks for items deleted on the server (fetches IDs only) */
    val RECONCILE_INTERVAL = 24.hours

    /**
     * Incremental syncs ask for changes since the last sync minus this margin, to tolerate clock
     * differences between the TV and the server. Re-fetching a few items is harmless.
     */
    val SYNC_OVERLAP = 1.hours

    /** Page size when fetching items from the server */
    const val SYNC_PAGE_SIZE = 200

    // ---- Rows ----

    /** Rows with fewer unwatched items than this are not shown */
    const val MIN_UNWATCHED_ITEMS = 5

    /** Number of fixed genre rows for movies (Phase 2) */
    const val GENRE_ROWS_MOVIES = 3

    /** Number of fixed genre rows for series (Phase 2) */
    const val GENRE_ROWS_SERIES = 2
}

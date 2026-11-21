package com.github.damontecres.wholphin.recommendations

import com.github.damontecres.wholphin.recommendations.rows.TemplateType
import kotlin.time.Duration.Companion.days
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

    // ---- TV channels ----

    /** Items per "recommended" home screen channel */
    const val CHANNEL_ITEMS = 20

    // ---- UserProfileBuilder ----

    /** The profile is recomputed at most this often, unless the user finished something */
    val PROFILE_MAX_AGE = 24.hours

    /** Views lose half their weight after this long */
    const val RECENCY_HALF_LIFE_DAYS = 90.0

    /** Recency factor for watched items without a last played date */
    const val UNKNOWN_DATE_RECENCY = 0.5

    /** Favorites weigh (1 + this) as much */
    const val FAVORITE_BONUS = 1.0

    /** Weight multiplier is 1 + this * ln(playCount) */
    const val PLAY_COUNT_BONUS = 0.3

    /** Weight of a favorite that was never watched */
    const val FAVORITE_ONLY_WEIGHT = 0.5

    /** Movies watched at least this % (but not finished) count with [IN_PROGRESS_FACTOR] */
    const val IN_PROGRESS_MIN_PERCENT = 20.0
    const val IN_PROGRESS_FACTOR = 0.5

    /** Each watched episode adds this much to its series, up to [SERIES_MAX_WEIGHT] */
    const val EPISODE_WEIGHT = 0.25
    const val SERIES_MAX_WEIGHT = 3.0

    /** Actors taken from each watched item (in billing order) */
    const val ACTORS_PER_ITEM = 8

    /** People need to appear in at least this many watched items to get a row */
    const val MIN_PERSON_WATCHED_ITEMS = 2

    /** Number of actors/directors whose items are fetched for rows */
    const val TOP_ACTORS = 4
    const val TOP_DIRECTORS = 2

    /** Number of recently watched items to fetch similar items for ("Because you watched") */
    const val SIMILAR_SEEDS = 3
    const val SIMILAR_LIMIT = 30

    /**
     * "Because you watched": the server's /Similar has no minimum (sharing a single genre is enough),
     * so its results are re-scored locally with these points and filtered by [SIMILAR_MIN_SCORE]
     */
    const val SIMILAR_POINTS_GENRE = 1
    const val SIMILAR_POINTS_TAG = 1
    const val SIMILAR_MAX_TAG_POINTS = 2
    const val SIMILAR_POINTS_STUDIO = 2
    const val SIMILAR_POINTS_ACTOR = 3
    const val SIMILAR_POINTS_DIRECTOR = 5
    const val SIMILAR_POINTS_DECADE = 1
    const val SIMILAR_MIN_SCORE = 4

    /** Max items fetched per person */
    const val PERSON_ITEMS_LIMIT = 100

    // ---- Row generation & selection ----

    /** Number of top values of a dimension turned into candidate rows */
    const val TOP_K = 4

    /** Max dynamic rows (excluding pinned & exploration) */
    const val MAX_DYNAMIC_ROWS = 8

    /** Max rows per template */
    val TEMPLATE_CAPS =
        mapOf(
            TemplateType.GENRE to 2,
            TemplateType.DECADE to 1,
            TemplateType.STUDIO to 1,
            TemplateType.ACTOR to 1,
            TemplateType.DIRECTOR to 1,
            TemplateType.BECAUSE_YOU_WATCHED to 2,
            TemplateType.HIGHLY_RATED to 1,
            TemplateType.SOMETHING_SHORT to 1,
            TemplateType.REDISCOVER to 1,
        )

    /** Affinity of rows without a parameter, comparable to the 0-1 affinities of the profile */
    val TEMPLATE_BASE_AFFINITY =
        mapOf(
            TemplateType.BECAUSE_YOU_WATCHED to 0.9,
            TemplateType.HIGHLY_RATED to 0.5,
            TemplateType.SOMETHING_SHORT to 0.35,
            TemplateType.REDISCOVER to 0.3,
        )

    /** Unwatched-count factor saturates at this many items: f(n) = ln(1+n) / ln(1+this) capped at 1 */
    const val COUNT_SATURATION = 20

    /** Daily noise: score multiplied by 1 ± this */
    const val SCORE_NOISE = 0.25

    /**
     * Diversity (MMR-style): a candidate's score is multiplied by (1 - this × overlap), where overlap
     * is the fraction of its first [OVERLAP_ITEMS] items already shown in selected rows
     */
    const val OVERLAP_PENALTY = 0.5
    const val OVERLAP_ITEMS = 10

    /** "Highly rated": minimum community rating */
    const val HIGH_RATING = 7.0f

    /** "Something short": max movie runtime */
    val SHORT_MAX_RUNTIME = 100.minutes

    /** "Rediscover": watched at least this long ago */
    val REDISCOVER_MIN_AGE = 180.days

    /** Exploration row: genres with at most this affinity */
    const val EXPLORATION_MAX_AFFINITY = 0.2

    /** Exploration row position among the dynamic rows */
    const val EXPLORATION_POSITION = 3

    /** Ordering within rows: weights of profile similarity, rating & noise (unwatched always first) */
    const val ORDER_SIMILARITY_WEIGHT = 0.6
    const val ORDER_RATING_WEIGHT = 0.3
    const val ORDER_NOISE_WEIGHT = 0.1
}

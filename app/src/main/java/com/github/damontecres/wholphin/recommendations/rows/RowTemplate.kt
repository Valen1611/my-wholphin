package com.github.damontecres.wholphin.recommendations.rows

import android.content.Context
import com.github.damontecres.wholphin.data.model.HomeGetItemsFilter
import com.github.damontecres.wholphin.recommendations.cache.LibraryItem
import com.github.damontecres.wholphin.recommendations.profile.TasteProfile
import org.jellyfin.sdk.model.api.BaseItemKind
import java.time.LocalDate
import java.util.UUID

/**
 * Kinds of dynamic rows. Caps & base affinities are in [com.github.damontecres.wholphin.recommendations.RecommendationTuning].
 */
enum class TemplateType {
    GENRE,
    DECADE,
    STUDIO,
    ACTOR,
    DIRECTOR,
    BECAUSE_YOU_WATCHED,
    HIGHLY_RATED,
    SOMETHING_SHORT,
    REDISCOVER,
    EXPLORATION,
}

/**
 * A type of row (eg "{Genre} movies") that turns the profile into candidate rows
 */
interface RowTemplate {
    val type: TemplateType

    fun candidates(ctx: RowContext): List<RowCandidate>
}

/**
 * Everything templates need, all local: no requests
 */
class RowContext(
    val context: Context,
    val items: List<LibraryItem>,
    val profile: TasteProfile,
    val seed: Long,
    val nowMs: Long,
) {
    val byId: Map<String, LibraryItem> = items.associateBy { it.id.toString() }

    private val byKind = items.groupBy { it.type }

    fun ofKind(kind: BaseItemKind): List<LibraryItem> = byKind[kind].orEmpty()
}

enum class RowOrder {
    /** Unwatched first, then by similarity to the profile & rating, with some daily variation */
    PROFILE,

    /** Unwatched first, otherwise keep the given order (eg the server's similarity order) */
    KEEP,

    /** Random, stable for the day */
    RANDOM,
}

/**
 * A possible row, before scoring & selection. Always a single [kind].
 *
 * @param key identifies the parameter, eg the genre ID; with [type] & [kind] it seeds the daily noise
 * @param affinity the profile's affinity for the parameter, 0 to 1
 * @param viewMore server query equivalent to the row, used by "view more"
 * @param countWatched whether watched items count for the minimum & scoring (eg "Rediscover")
 */
data class RowCandidate(
    val type: TemplateType,
    val key: String,
    val kind: BaseItemKind,
    val title: String,
    val affinity: Double,
    val items: List<LibraryItem>,
    val viewMore: HomeGetItemsFilter,
    val order: RowOrder = RowOrder.PROFILE,
    val countWatched: Boolean = false,
) {
    val id: String get() = "$type:$kind:$key"

    /** Number of items that count for the minimum & the score */
    val count: Int = if (countWatched) items.size else items.count { !it.played }
}

/**
 * Seed that changes every day but is the same on every device for a user
 */
fun dailySeed(
    userId: UUID,
    date: LocalDate = LocalDate.now(),
): Long = "$userId:$date".hashCode().toLong()

/** Derive a seed for a specific use from the daily seed, deterministic across devices */
fun Long.derive(key: String): Long = this * 31 + key.hashCode()

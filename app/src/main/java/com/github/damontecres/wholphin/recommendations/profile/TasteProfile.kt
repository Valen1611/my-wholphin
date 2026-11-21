package com.github.damontecres.wholphin.recommendations.profile

import kotlinx.serialization.Serializable
import org.jellyfin.sdk.model.api.BaseItemKind

/**
 * Dimensions of a user's taste
 */
@Serializable
enum class Dimension {
    GENRE,
    DECADE,
    STUDIO,
    TAG,
    ACTOR,
    DIRECTOR,
}

/**
 * A value of a [Dimension] (eg a genre) with the user's normalized affinity for it, from 0 to 1
 */
@Serializable
data class Affinity(
    val name: String,
    val weight: Double,
)

/**
 * A person the user likes, with the IDs of all of the user's items featuring them (watched or not)
 */
@Serializable
data class PersonItems(
    val personId: String,
    val name: String,
    val dimension: Dimension,
    val affinity: Double,
    val itemIds: List<String>,
)

/**
 * A recently watched item used for "Because you watched", with the IDs of the server's similar items
 * that passed the local similarity score, most similar first
 */
@Serializable
data class SimilarSeed(
    val itemId: String,
    val name: String,
    val kind: BaseItemKind,
    val similarIds: List<String>,
)

/**
 * A user's taste, computed by [UserProfileBuilder] from their watch history on the server
 */
@Serializable
data class TasteProfile(
    /** Keys are IDs for genres, studios & people, the decade's first year for decades, the tag itself for tags */
    val dimensions: Map<Dimension, Map<String, Affinity>> = emptyMap(),
    val people: List<PersonItems> = emptyList(),
    val seeds: List<SimilarSeed> = emptyList(),
    /** Number of watched/favorite movies & series the profile was built from */
    val itemCount: Int = 0,
    /** Stored profiles with another version are rebuilt */
    val version: Int = 0,
) {
    val hasHistory: Boolean get() = itemCount > 0

    fun affinity(
        dimension: Dimension,
        key: String,
    ): Double = dimensions[dimension]?.get(key)?.weight ?: 0.0

    /** Values of a dimension sorted by affinity, highest first */
    fun top(dimension: Dimension): List<Pair<String, Affinity>> =
        dimensions[dimension]
            .orEmpty()
            .toList()
            .sortedByDescending { it.second.weight }

    companion object {
        /** Bump when the way profiles are computed changes, to rebuild stored ones */
        const val CURRENT_VERSION = 2

        val EMPTY = TasteProfile(version = CURRENT_VERSION)
    }
}

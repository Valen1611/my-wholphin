package com.github.damontecres.wholphin.recommendations.cache

import com.github.damontecres.wholphin.data.model.BaseItem
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.NameGuidPair
import java.util.UUID

/**
 * A movie or series from the [LibraryCache]
 */
data class LibraryItem(
    val id: UUID,
    val type: BaseItemKind,
    val name: String,
    val genres: List<NameGuidPair>,
    val studios: List<NameGuidPair>,
    val tags: List<String>,
    val productionYear: Int?,
    val communityRating: Float?,
    val runTimeTicks: Long?,
    val dateCreatedMs: Long?,
    val played: Boolean,
    val playCount: Int,
    val lastPlayedMs: Long?,
    val isFavorite: Boolean,
    private val dtoJson: String,
) {
    /** Lean [BaseItemDto] as fetched from the server, for displaying a card without requests */
    val dto: BaseItemDto by lazy { CacheJson.decodeFromString(dtoJson) }

    fun toBaseItem(): BaseItem = BaseItem(dto, useSeriesForPrimary = true)
}

internal val CacheJson =
    Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

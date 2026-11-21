package com.github.damontecres.wholphin.recommendations.cache

import androidx.room.Entity
import androidx.room.Index

/**
 * A movie or series of a user's libraries, cached on the device
 *
 * Filterable fields are columns; [dtoJson] holds a lean [org.jellyfin.sdk.model.api.BaseItemDto]
 * so cards can be displayed without requests. Lists are stored as JSON.
 */
@Entity(
    tableName = "cached_item",
    primaryKeys = ["userId", "itemId"],
    indices = [Index("userId", "type")],
)
data class CachedItemEntity(
    val userId: String,
    val itemId: String,
    /** [org.jellyfin.sdk.model.api.BaseItemKind.serialName], eg Movie or Series */
    val type: String,
    val name: String,
    /** JSON list of [org.jellyfin.sdk.model.api.NameGuidPair] */
    val genres: String,
    /** JSON list of [org.jellyfin.sdk.model.api.NameGuidPair] */
    val studios: String,
    /** JSON list of strings */
    val tags: String,
    val productionYear: Int?,
    val communityRating: Float?,
    val runTimeTicks: Long?,
    val dateCreatedMs: Long?,
    val played: Boolean,
    val playCount: Int,
    val lastPlayedMs: Long?,
    val isFavorite: Boolean,
    val dtoJson: String,
)

/**
 * Sync bookkeeping per user, times are device epoch millis
 */
@Entity(tableName = "sync_state", primaryKeys = ["userId"])
data class SyncStateEntity(
    val userId: String,
    val lastFullSyncMs: Long = 0,
    val lastMetadataSyncMs: Long = 0,
    val lastUserDataSyncMs: Long = 0,
    val lastReconcileMs: Long = 0,
)

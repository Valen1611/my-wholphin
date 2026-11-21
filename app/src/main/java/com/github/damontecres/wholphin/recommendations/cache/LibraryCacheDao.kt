package com.github.damontecres.wholphin.recommendations.cache

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
interface LibraryCacheDao {
    @Query("SELECT * FROM cached_item WHERE userId = :userId")
    suspend fun getItems(userId: String): List<CachedItemEntity>

    @Query("SELECT itemId FROM cached_item WHERE userId = :userId")
    suspend fun getItemIds(userId: String): List<String>

    @Upsert
    suspend fun upsertItems(items: List<CachedItemEntity>)

    @Query("DELETE FROM cached_item WHERE userId = :userId AND itemId IN (:itemIds)")
    suspend fun deleteItems(
        userId: String,
        itemIds: List<String>,
    )

    @Transaction
    suspend fun deleteItemsChunked(
        userId: String,
        itemIds: List<String>,
    ) {
        // Stay below SQLite's bound variable limit
        itemIds.chunked(500).forEach { deleteItems(userId, it) }
    }

    @Query("SELECT * FROM sync_state WHERE userId = :userId")
    suspend fun getSyncState(userId: String): SyncStateEntity?

    @Upsert
    suspend fun upsertSyncState(state: SyncStateEntity)
}

package com.github.damontecres.wholphin.recommendations.cache

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Database for the fork's recommendations, separate from upstream's AppDatabase so upstream
 * schema migrations never conflict with it.
 *
 * Everything in it is a cache that can be re-fetched from the server, so schema changes
 * just use a destructive migration.
 */
@Database(
    entities = [CachedItemEntity::class, SyncStateEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class RecommendationsDatabase : RoomDatabase() {
    abstract fun libraryCacheDao(): LibraryCacheDao
}

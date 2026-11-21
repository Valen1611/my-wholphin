package com.github.damontecres.wholphin.recommendations.cache

import androidx.room.Database
import androidx.room.RoomDatabase
import com.github.damontecres.wholphin.recommendations.profile.ItemPeopleEntity
import com.github.damontecres.wholphin.recommendations.profile.ProfileDao
import com.github.damontecres.wholphin.recommendations.profile.TasteProfileEntity

/**
 * Database for the fork's recommendations, separate from upstream's AppDatabase so upstream
 * schema migrations never conflict with it.
 *
 * Everything in it is a cache that can be re-fetched from the server, so schema changes
 * just use a destructive migration.
 */
@Database(
    entities = [
        CachedItemEntity::class,
        SyncStateEntity::class,
        TasteProfileEntity::class,
        ItemPeopleEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class RecommendationsDatabase : RoomDatabase() {
    abstract fun libraryCacheDao(): LibraryCacheDao

    abstract fun profileDao(): ProfileDao
}

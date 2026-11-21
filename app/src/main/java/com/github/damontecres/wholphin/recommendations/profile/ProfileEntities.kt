package com.github.damontecres.wholphin.recommendations.profile

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert

/**
 * A user's computed [TasteProfile], stored as JSON
 *
 * @param markerMs the last played date of the most recently finished item when it was computed,
 * used to detect that the user finished something since
 */
@Entity(tableName = "taste_profile", primaryKeys = ["userId"])
data class TasteProfileEntity(
    val userId: String,
    val json: String,
    val computedAtMs: Long,
    val markerMs: Long,
)

/**
 * Actors & directors of a watched item, stored as a JSON list of [PersonRef]. Only fetched for
 * watched items, never for the whole library.
 */
@Entity(tableName = "item_people", primaryKeys = ["userId", "itemId"])
data class ItemPeopleEntity(
    val userId: String,
    val itemId: String,
    val json: String,
)

@kotlinx.serialization.Serializable
data class PersonRef(
    val id: String,
    val name: String,
    val dimension: Dimension,
)

@Dao
interface ProfileDao {
    @Query("SELECT * FROM taste_profile WHERE userId = :userId")
    suspend fun getProfile(userId: String): TasteProfileEntity?

    @Upsert
    suspend fun upsertProfile(profile: TasteProfileEntity)

    @Query("SELECT * FROM item_people WHERE userId = :userId AND itemId IN (:itemIds)")
    suspend fun getPeople(
        userId: String,
        itemIds: List<String>,
    ): List<ItemPeopleEntity>

    @Upsert
    suspend fun upsertPeople(people: List<ItemPeopleEntity>)
}

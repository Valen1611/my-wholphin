package com.github.damontecres.wholphin.recommendations.profile

import com.github.damontecres.wholphin.recommendations.RecommendationTuning
import com.github.damontecres.wholphin.recommendations.cache.CacheJson
import com.github.damontecres.wholphin.recommendations.cache.LibraryItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import timber.log.Timber
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln
import kotlin.math.pow

/**
 * Builds a user's [TasteProfile] from their watch history on the server.
 *
 * Movies use the watched state in the [com.github.damontecres.wholphin.recommendations.cache.LibraryCache];
 * watched episodes are fetched (IDs & user data only) and aggregated into their series. Actors &
 * directors are only fetched for watched items. The profile also stores the item IDs needed by
 * person & "because you watched" rows, so rows never need requests when the home page opens.
 *
 * The result is stored and only recomputed once a day, or when the user finished something.
 */
@Singleton
class UserProfileBuilder
    @Inject
    constructor(
        private val api: ApiClient,
        private val dao: ProfileDao,
    ) {
        private val mutex = Mutex()
        private val lastMarkerCheckMs = ConcurrentHashMap<UUID, Long>()

        /**
         * Get the user's profile, recomputing it if needed
         *
         * @param items the user's cached movies & series
         */
        suspend fun getProfile(
            userId: UUID,
            items: List<LibraryItem>,
        ): TasteProfile =
            mutex.withLock {
                val stored = dao.getProfile(userId.toString())
                val storedProfile = stored?.let { CacheJson.decodeFromString(TasteProfile.serializer(), it.json) }
                try {
                    val now = System.currentTimeMillis()
                    val fresh =
                        stored != null &&
                            storedProfile?.version == TasteProfile.CURRENT_VERSION &&
                            now - stored.computedAtMs < RecommendationTuning.PROFILE_MAX_AGE.inWholeMilliseconds
                    val markerCheckDue =
                        now - (lastMarkerCheckMs[userId] ?: 0L) >= RecommendationTuning.USER_DATA_SYNC_INTERVAL.inWholeMilliseconds
                    if (fresh && !markerCheckDue) return@withLock storedProfile!!

                    val marker = fetchLastPlayedMarker(userId)
                    lastMarkerCheckMs[userId] = now
                    if (fresh && marker == stored!!.markerMs) return@withLock storedProfile!!

                    val profile = build(userId, items, now)
                    dao.upsertProfile(
                        TasteProfileEntity(
                            userId = userId.toString(),
                            json = CacheJson.encodeToString(TasteProfile.serializer(), profile),
                            computedAtMs = now,
                            markerMs = marker,
                        ),
                    )
                    Timber.i(
                        "Built taste profile for %s from %s items, %s people, %s seeds",
                        userId,
                        profile.itemCount,
                        profile.people.size,
                        profile.seeds.size,
                    )
                    profile
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Error building taste profile for %s", userId)
                    storedProfile ?: TasteProfile.EMPTY
                }
            }

        private suspend fun build(
            userId: UUID,
            items: List<LibraryItem>,
            now: Long,
        ): TasteProfile {
            // ---- Weight of each watched item ----
            val episodeWeights = fetchSeriesWeightsFromEpisodes(userId, now)
            val weighted =
                items.mapNotNull { item ->
                    val base =
                        when (item.type) {
                            BaseItemKind.MOVIE -> movieBaseWeight(item, now)
                            BaseItemKind.SERIES -> episodeWeights[item.id] ?: 0.0
                            else -> 0.0
                        }.takeIf { it > 0 } ?: if (item.isFavorite) RecommendationTuning.FAVORITE_ONLY_WEIGHT else 0.0
                    val weight = base * if (item.isFavorite) 1 + RecommendationTuning.FAVORITE_BONUS else 1.0
                    if (weight > 0) item to weight else null
                }
            if (weighted.isEmpty()) return TasteProfile.EMPTY

            // ---- Metadata dimensions ----
            val dims = DimensionAccumulator()
            weighted.forEach { (item, w) ->
                item.genres.forEach { dims.add(Dimension.GENRE, it.id.toString(), it.name.orEmpty(), w) }
                item.studios.forEach { dims.add(Dimension.STUDIO, it.id.toString(), it.name.orEmpty(), w) }
                item.tags.forEach { dims.add(Dimension.TAG, it, it, w) }
                item.decade?.let { dims.add(Dimension.DECADE, it.toString(), it.toString(), w) }
            }

            // ---- People, only for watched items ----
            val people = getPeople(userId, weighted.map { it.first.id })
            val personItemCount = HashMap<String, Int>()
            weighted.forEach { (item, w) ->
                people[item.id].orEmpty().forEach { person ->
                    dims.add(person.dimension, person.id, person.name, w)
                    personItemCount.merge(person.id, 1, Int::plus)
                }
            }
            val dimensions = dims.normalized()

            val topPeople =
                listOf(
                    Dimension.ACTOR to RecommendationTuning.TOP_ACTORS,
                    Dimension.DIRECTOR to RecommendationTuning.TOP_DIRECTORS,
                ).flatMap { (dimension, count) ->
                    dimensions[dimension]
                        .orEmpty()
                        .filterKeys { (personItemCount[it] ?: 0) >= RecommendationTuning.MIN_PERSON_WATCHED_ITEMS }
                        .toList()
                        .sortedByDescending { it.second.weight }
                        .take(count)
                        .map { (personId, affinity) ->
                            PersonItems(
                                personId = personId,
                                name = affinity.name,
                                dimension = dimension,
                                affinity = affinity.weight,
                                itemIds = fetchPersonItemIds(userId, UUID.fromString(personId)),
                            )
                        }
                }

            // ---- "Because you watched": the most recently watched items ----
            val byId = items.associateBy { it.id }
            val seeds =
                weighted
                    .sortedByDescending { (item, _) -> item.lastPlayedMs ?: 0L }
                    .take(RecommendationTuning.SIMILAR_SEEDS)
                    .map { (item, _) ->
                        SimilarSeed(
                            itemId = item.id.toString(),
                            name = item.name,
                            kind = item.type,
                            similarIds = similarTo(userId, item, people[item.id].orEmpty(), byId),
                        )
                    }

            return TasteProfile(
                dimensions = dimensions,
                people = topPeople,
                seeds = seeds,
                itemCount = weighted.size,
                version = TasteProfile.CURRENT_VERSION,
            )
        }

        /**
         * The server's similar items re-scored locally (see [similarityScore]) since /Similar has no
         * minimum, most similar first. Fetches the people of the similar items (stored per item).
         */
        private suspend fun similarTo(
            userId: UUID,
            seed: LibraryItem,
            seedPeople: List<PersonRef>,
            byId: Map<UUID, LibraryItem>,
        ): List<String> {
            val similar = fetchSimilarIds(userId, seed.id).mapNotNull { byId[UUID.fromString(it)] }
            val similarPeople = getPeople(userId, similar.map { it.id })
            return similar
                .map { it to similarityScore(seed, seedPeople, it, similarPeople[it.id].orEmpty()) }
                .filter { it.second >= RecommendationTuning.SIMILAR_MIN_SCORE }
                .sortedByDescending { it.second }
                .map { it.first.id.toString() }
                .also { Timber.d("Similar to %s: %s of %s pass", seed.name, it.size, similar.size) }
        }

        private fun movieBaseWeight(
            item: LibraryItem,
            now: Long,
        ): Double {
            val percent = item.dto.userData?.playedPercentage ?: 0.0
            val base =
                when {
                    item.played -> 1.0
                    percent >= RecommendationTuning.IN_PROGRESS_MIN_PERCENT -> RecommendationTuning.IN_PROGRESS_FACTOR
                    else -> return 0.0
                }
            return base * recency(item.lastPlayedMs, now) * playCountFactor(item.playCount)
        }

        /**
         * Fetch the user's watched episodes (no images or extra fields) and sum them into their series
         */
        private suspend fun fetchSeriesWeightsFromEpisodes(
            userId: UUID,
            now: Long,
        ): Map<UUID, Double> {
            val weights = HashMap<UUID, Double>()
            fetchAll(
                GetItemsRequest(
                    userId = userId,
                    recursive = true,
                    includeItemTypes = listOf(BaseItemKind.EPISODE),
                    isPlayed = true,
                    fields = emptyList(),
                    enableImages = false,
                    enableUserData = true,
                    sortBy = listOf(ItemSortBy.SORT_NAME),
                    enableTotalRecordCount = false,
                ),
            ).forEach { episode ->
                val seriesId = episode.seriesId ?: return@forEach
                val ud = episode.userData
                val w =
                    RecommendationTuning.EPISODE_WEIGHT *
                        recency(ud?.lastPlayedDate?.toEpochMs(), now) *
                        playCountFactor(ud?.playCount ?: 1)
                weights.merge(seriesId, w, Double::plus)
            }
            return weights.mapValues { it.value.coerceAtMost(RecommendationTuning.SERIES_MAX_WEIGHT) }
        }

        /**
         * Get actors & directors of the given items, fetching only those not stored yet
         */
        private suspend fun getPeople(
            userId: UUID,
            itemIds: List<UUID>,
        ): Map<UUID, List<PersonRef>> {
            val key = userId.toString()
            val ids = itemIds.map { it.toString() }
            val stored =
                ids
                    .chunked(500)
                    .flatMap { dao.getPeople(key, it) }
                    .associate { it.itemId to CacheJson.decodeFromString(PersonListSerializer, it.json) }
                    .toMutableMap()
            val missing = ids.filterNot { it in stored }
            missing.chunked(50).forEach { chunk ->
                val fetched =
                    api.libraryApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                ids = chunk.map(UUID::fromString),
                                fields = listOf(ItemFields.PEOPLE),
                                enableImages = false,
                                enableUserData = false,
                                enableTotalRecordCount = false,
                            ),
                        ).content.items
                val entities =
                    fetched.map { dto ->
                        val refs = dto.toPersonRefs()
                        stored[dto.id.toString()] = refs
                        ItemPeopleEntity(key, dto.id.toString(), CacheJson.encodeToString(PersonListSerializer, refs))
                    }
                dao.upsertPeople(entities)
            }
            return stored.mapKeys { UUID.fromString(it.key) }
        }

        private fun BaseItemDto.toPersonRefs(): List<PersonRef> {
            val all = people.orEmpty()
            val actors =
                all
                    .filter { it.type == PersonKind.ACTOR || it.type == PersonKind.GUEST_STAR }
                    .take(RecommendationTuning.ACTORS_PER_ITEM)
                    .map { PersonRef(it.id.toString(), it.name.orEmpty(), Dimension.ACTOR) }
            val directors =
                all
                    .filter { it.type == PersonKind.DIRECTOR }
                    .map { PersonRef(it.id.toString(), it.name.orEmpty(), Dimension.DIRECTOR) }
            return (actors + directors).distinctBy { it.id to it.dimension }
        }

        private suspend fun fetchPersonItemIds(
            userId: UUID,
            personId: UUID,
        ): List<String> =
            api.libraryApi
                .getItems(
                    GetItemsRequest(
                        userId = userId,
                        personIds = listOf(personId),
                        recursive = true,
                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                        fields = emptyList(),
                        enableImages = false,
                        enableUserData = false,
                        limit = RecommendationTuning.PERSON_ITEMS_LIMIT,
                        enableTotalRecordCount = false,
                    ),
                ).content.items
                .map { it.id.toString() }

        private suspend fun fetchSimilarIds(
            userId: UUID,
            itemId: UUID,
        ): List<String> =
            try {
                api.libraryApi
                    .getSimilarItems(
                        GetSimilarItemsRequest(
                            itemId = itemId,
                            userId = userId,
                            limit = RecommendationTuning.SIMILAR_LIMIT,
                            fields = emptyList(),
                        ),
                    ).content.items
                    .map { it.id.toString() }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Error fetching similar items for %s", itemId)
                emptyList()
            }

        /**
         * Last played date of the most recently finished movie or episode, to detect new views
         */
        private suspend fun fetchLastPlayedMarker(userId: UUID): Long =
            api.libraryApi
                .getItems(
                    GetItemsRequest(
                        userId = userId,
                        recursive = true,
                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                        isPlayed = true,
                        sortBy = listOf(ItemSortBy.DATE_PLAYED),
                        sortOrder = listOf(SortOrder.DESCENDING),
                        limit = 1,
                        fields = emptyList(),
                        enableImages = false,
                        enableTotalRecordCount = false,
                    ),
                ).content.items
                .firstOrNull()
                ?.userData
                ?.lastPlayedDate
                ?.toEpochMs() ?: 0L

        private suspend fun fetchAll(request: GetItemsRequest): List<BaseItemDto> {
            val result = mutableListOf<BaseItemDto>()
            while (true) {
                val page =
                    api.libraryApi
                        .getItems(
                            request.copy(startIndex = result.size, limit = RecommendationTuning.SYNC_PAGE_SIZE),
                        ).content.items
                result.addAll(page)
                if (page.size < RecommendationTuning.SYNC_PAGE_SIZE) break
            }
            return result
        }

        companion object {
            private val PersonListSerializer = ListSerializer(PersonRef.serializer())

            /** Half the weight every [RecommendationTuning.RECENCY_HALF_LIFE_DAYS] */
            fun recency(
                lastPlayedMs: Long?,
                now: Long,
            ): Double {
                if (lastPlayedMs == null || lastPlayedMs <= 0) return RecommendationTuning.UNKNOWN_DATE_RECENCY
                val days = (now - lastPlayedMs).coerceAtLeast(0) / 86_400_000.0
                return 0.5.pow(days / RecommendationTuning.RECENCY_HALF_LIFE_DAYS)
            }

            /**
             * Points for what [other] shares with [seed]: genres, tags (capped), studios, actors,
             * directors & decade. Weights are in [RecommendationTuning].
             */
            fun similarityScore(
                seed: LibraryItem,
                seedPeople: List<PersonRef>,
                other: LibraryItem,
                otherPeople: List<PersonRef>,
            ): Int {
                fun <T> shared(
                    a: Collection<T>,
                    b: Collection<T>,
                ) = a.toSet().intersect(b.toSet()).size

                fun peopleIds(
                    people: List<PersonRef>,
                    dimension: Dimension,
                ) = people.filter { it.dimension == dimension }.map { it.id }

                val t = RecommendationTuning
                return t.SIMILAR_POINTS_GENRE * shared(seed.genres.map { it.id }, other.genres.map { it.id }) +
                    (t.SIMILAR_POINTS_TAG * shared(seed.tags, other.tags)).coerceAtMost(t.SIMILAR_MAX_TAG_POINTS) +
                    t.SIMILAR_POINTS_STUDIO * shared(seed.studios.map { it.id }, other.studios.map { it.id }) +
                    t.SIMILAR_POINTS_ACTOR * shared(peopleIds(seedPeople, Dimension.ACTOR), peopleIds(otherPeople, Dimension.ACTOR)) +
                    t.SIMILAR_POINTS_DIRECTOR *
                    shared(peopleIds(seedPeople, Dimension.DIRECTOR), peopleIds(otherPeople, Dimension.DIRECTOR)) +
                    if (seed.decade != null && seed.decade == other.decade) t.SIMILAR_POINTS_DECADE else 0
            }

            fun playCountFactor(playCount: Int): Double = 1 + RecommendationTuning.PLAY_COUNT_BONUS * ln(playCount.coerceAtLeast(1).toDouble())
        }
    }

/** First year of the item's decade, eg 1990 */
val LibraryItem.decade: Int? get() = productionYear?.takeIf { it > 0 }?.let { it / 10 * 10 }

private fun LocalDateTime.toEpochMs() = toInstant(ZoneOffset.UTC).toEpochMilli()

/**
 * Sums weights per dimension value, then normalizes each dimension so its top value is 1
 */
private class DimensionAccumulator {
    private val sums = HashMap<Dimension, HashMap<String, Affinity>>()

    fun add(
        dimension: Dimension,
        key: String,
        name: String,
        weight: Double,
    ) {
        val values = sums.getOrPut(dimension) { HashMap() }
        val current = values[key]
        values[key] = Affinity(name, (current?.weight ?: 0.0) + weight)
    }

    fun normalized(): Map<Dimension, Map<String, Affinity>> =
        sums.mapValues { (_, values) ->
            val max = values.values.maxOf { it.weight }
            values.mapValues { it.value.copy(weight = it.value.weight / max) }
        }
}

package com.github.damontecres.wholphin.recommendations.cache

import com.github.damontecres.wholphin.recommendations.RecommendationTuning
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.NameGuidPair
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.serializer.toUUID
import timber.log.Timber
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration

/**
 * Device-side cache of the metadata of a user's movies and series.
 *
 * The first sync loads everything (paged, lean fields, never `People`). Later syncs are
 * incremental: changed metadata via `MinDateLastSaved`, changed watched/favorite state via
 * `MinDateLastSavedForUser`, and once a day the IDs are compared to drop deleted items.
 *
 * Each user has their own rows since users can have different libraries or parental ratings;
 * all requests are made as the user so the server applies those restrictions.
 */
@Singleton
class LibraryCache
    @Inject
    constructor(
        private val api: ApiClient,
        private val dao: LibraryCacheDao,
    ) {
        private val mutex = Mutex()

        suspend fun getItems(userId: UUID): List<LibraryItem> = dao.getItems(userId.key).map { it.toModel() }

        /** Whether the initial full sync has completed for the user */
        suspend fun isLoaded(userId: UUID): Boolean = (dao.getSyncState(userId.key)?.lastFullSyncMs ?: 0L) > 0L

        /**
         * Sync with the server as needed based on the intervals in [RecommendationTuning]
         *
         * @return true if the cache was changed
         */
        suspend fun sync(userId: UUID): Boolean =
            mutex.withLock {
                try {
                    doSync(userId)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "LibraryCache sync failed for %s", userId)
                    false
                }
            }

        private suspend fun doSync(userId: UUID): Boolean {
            val now = System.currentTimeMillis()
            var state = dao.getSyncState(userId.key) ?: SyncStateEntity(userId.key)
            if (state.lastFullSyncMs == 0L) {
                val items = fetchAll(userId, baseRequest(userId))
                dao.upsertItems(items.mapNotNull { it.toEntity(userId) })
                dao.upsertSyncState(
                    SyncStateEntity(
                        userId = userId.key,
                        lastFullSyncMs = now,
                        lastMetadataSyncMs = now,
                        lastUserDataSyncMs = now,
                        lastReconcileMs = now,
                    ),
                )
                Timber.i("LibraryCache full sync for %s: %s items", userId, items.size)
                return true
            }

            var changed = false
            if (now.isDue(state.lastMetadataSyncMs, RecommendationTuning.METADATA_SYNC_INTERVAL)) {
                val items =
                    fetchAll(
                        userId,
                        baseRequest(userId).copy(minDateLastSaved = state.lastMetadataSyncMs.since()),
                    )
                dao.upsertItems(items.mapNotNull { it.toEntity(userId) })
                state = state.copy(lastMetadataSyncMs = now)
                changed = changed || items.isNotEmpty()
                Timber.d("LibraryCache metadata sync for %s: %s items", userId, items.size)
            }
            if (now.isDue(state.lastUserDataSyncMs, RecommendationTuning.USER_DATA_SYNC_INTERVAL)) {
                val items =
                    fetchAll(
                        userId,
                        baseRequest(userId).copy(minDateLastSavedForUser = state.lastUserDataSyncMs.since()),
                    )
                dao.upsertItems(items.mapNotNull { it.toEntity(userId) })
                state = state.copy(lastUserDataSyncMs = now)
                changed = changed || items.isNotEmpty()
                Timber.d("LibraryCache user data sync for %s: %s items", userId, items.size)
            }
            if (now.isDue(state.lastReconcileMs, RecommendationTuning.RECONCILE_INTERVAL)) {
                val serverIds = fetchAllIds(userId)
                val removed = dao.getItemIds(userId.key) - serverIds
                if (removed.isNotEmpty()) {
                    dao.deleteItemsChunked(userId.key, removed)
                    changed = true
                }
                state = state.copy(lastReconcileMs = now)
                Timber.d("LibraryCache reconcile for %s: removed %s items", userId, removed.size)
            }
            dao.upsertSyncState(state)
            return changed
        }

        private fun baseRequest(userId: UUID) =
            GetItemsRequest(
                userId = userId,
                recursive = true,
                includeItemTypes = CACHED_TYPES,
                fields = SYNC_FIELDS,
                enableImageTypes = IMAGE_TYPES,
                imageTypeLimit = 1,
                enableUserData = true,
                sortBy = listOf(ItemSortBy.SORT_NAME, ItemSortBy.DATE_CREATED),
                enableTotalRecordCount = false,
            )

        private suspend fun fetchAll(
            userId: UUID,
            request: GetItemsRequest,
        ): List<BaseItemDto> {
            val result = mutableListOf<BaseItemDto>()
            while (true) {
                val page =
                    api.libraryApi
                        .getItems(
                            request.copy(
                                startIndex = result.size,
                                limit = RecommendationTuning.SYNC_PAGE_SIZE,
                            ),
                        ).content.items
                result.addAll(page)
                if (page.size < RecommendationTuning.SYNC_PAGE_SIZE) break
            }
            return result
        }

        /** Fetch only the IDs of the user's items, as light as possible */
        private suspend fun fetchAllIds(userId: UUID): Set<String> =
            fetchAll(
                userId,
                GetItemsRequest(
                    userId = userId,
                    recursive = true,
                    includeItemTypes = CACHED_TYPES,
                    fields = emptyList(),
                    enableImages = false,
                    enableUserData = false,
                    sortBy = listOf(ItemSortBy.SORT_NAME, ItemSortBy.DATE_CREATED),
                    enableTotalRecordCount = false,
                ),
            ).mapTo(HashSet()) { it.id.key }

        private fun BaseItemDto.toEntity(userId: UUID): CachedItemEntity? {
            if (type !in CACHED_TYPES) return null
            val ud = userData
            return CachedItemEntity(
                userId = userId.key,
                itemId = id.key,
                type = type.serialName,
                name = name.orEmpty(),
                genres = CacheJson.encodeToString(PairListSerializer, genreItems.orEmpty()),
                studios = CacheJson.encodeToString(PairListSerializer, studios.orEmpty()),
                tags = CacheJson.encodeToString(StringListSerializer, tags.orEmpty()),
                productionYear = productionYear,
                communityRating = communityRating,
                runTimeTicks = runTimeTicks,
                dateCreatedMs = dateCreated?.toEpochMs(),
                played = ud?.played ?: false,
                playCount = ud?.playCount ?: 0,
                lastPlayedMs = ud?.lastPlayedDate?.toEpochMs(),
                isFavorite = ud?.isFavorite ?: false,
                // Lists are stored in their own columns, no need to duplicate them
                dtoJson = CacheJson.encodeToString(BaseItemDto.serializer(), copy(genreItems = null, studios = null, tags = null)),
            )
        }

        private fun CachedItemEntity.toModel() =
            LibraryItem(
                id = itemId.toUUID(),
                type = BaseItemKind.fromName(type),
                name = name,
                genres = CacheJson.decodeFromString(PairListSerializer, genres),
                studios = CacheJson.decodeFromString(PairListSerializer, studios),
                tags = CacheJson.decodeFromString(StringListSerializer, tags),
                productionYear = productionYear,
                communityRating = communityRating,
                runTimeTicks = runTimeTicks,
                dateCreatedMs = dateCreatedMs,
                played = played,
                playCount = playCount,
                lastPlayedMs = lastPlayedMs,
                isFavorite = isFavorite,
                dtoJson = dtoJson,
            )

        companion object {
            val CACHED_TYPES = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES)

            private val SYNC_FIELDS =
                listOf(
                    ItemFields.GENRES,
                    ItemFields.STUDIOS,
                    ItemFields.TAGS,
                    ItemFields.DATE_CREATED,
                    // Shown in the home page header for the focused item
                    ItemFields.OVERVIEW,
                )

            private val IMAGE_TYPES = listOf(ImageType.PRIMARY, ImageType.BACKDROP, ImageType.THUMB, ImageType.LOGO)

            private val PairListSerializer = ListSerializer(NameGuidPair.serializer())
            private val StringListSerializer = ListSerializer(String.serializer())
        }
    }

private val UUID.key get() = toString()

private fun Long.isDue(
    lastMs: Long,
    interval: Duration,
) = this - lastMs >= interval.inWholeMilliseconds

/** UTC time of the last sync minus the overlap margin. The server treats zone-less dates as UTC */
private fun Long.since(): LocalDateTime =
    LocalDateTime.ofEpochSecond(
        (this - RecommendationTuning.SYNC_OVERLAP.inWholeMilliseconds) / 1000,
        0,
        ZoneOffset.UTC,
    )

private fun LocalDateTime.toEpochMs() = toInstant(ZoneOffset.UTC).toEpochMilli()

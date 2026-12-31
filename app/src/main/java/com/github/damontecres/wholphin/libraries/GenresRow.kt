package com.github.damontecres.wholphin.libraries

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.createGenreDestination
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.ui.components.getGenreImageMap
import com.github.damontecres.wholphin.util.GetGenresRequestHandler
import kotlinx.coroutines.CoroutineScope
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.request.GetGenresRequest
import javax.inject.Inject

/**
 * Fork: all the genres of a library as a row of its recommended page, instead of upstream's genres tab.
 * See FORK_NOTES.md
 */
class GenresRow
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val imageUrlService: ImageUrlService,
        private val navDrawerService: NavDrawerService,
    ) {
        suspend fun load(
            request: GetGenresRequest,
            scope: CoroutineScope,
        ): List<BaseItem> {
            val parentId = requireNotNull(request.parentId)
            val userId = serverRepository.currentUser?.id
            val genres =
                GetGenresRequestHandler
                    .execute(api, request.copy(userId = userId))
                    .content.items
            val images =
                getGenreImageMap(
                    api = api,
                    userId = userId,
                    scope = scope,
                    imageUrlService = imageUrlService,
                    genres = genres.map { it.id },
                    parentId = parentId,
                    includeItemTypes = request.includeItemTypes?.toList(),
                    cardWidthPx = CARD_WIDTH_PX,
                )
            val library =
                navDrawerService.state.value.allLibraries
                    .firstOrNull { it.itemId == parentId }
            return genres.map {
                BaseItem(
                    it,
                    false,
                    images[it.id],
                    createGenreDestination(
                        genreId = it.id,
                        genreName = it.name.orEmpty(),
                        parentId = parentId,
                        parentName = library?.name,
                        includeItemTypes = request.includeItemTypes?.toList(),
                        collectionType = library?.collectionType ?: CollectionType.UNKNOWN,
                    ),
                )
            }
        }

        private companion object {
            const val CARD_WIDTH_PX = 440
        }
    }

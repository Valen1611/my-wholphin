package com.github.damontecres.wholphin.recommendations.rows

import com.github.damontecres.wholphin.recommendations.cache.LibraryItem
import com.github.damontecres.wholphin.services.HomeRowConfigDisplay

/**
 * A home row whose items come from the [com.github.damontecres.wholphin.recommendations.cache.LibraryCache],
 * so displaying it makes no requests.
 *
 * [display] holds an equivalent server query (usually [com.github.damontecres.wholphin.data.model.HomeRowConfig.GetItems])
 * used by upstream's "view more" grid.
 */
data class CachedRow(
    val display: HomeRowConfigDisplay,
    val items: List<LibraryItem>,
)

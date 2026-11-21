package com.github.damontecres.wholphin.recommendations.channels

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.TvContractCompat.Channels
import androidx.tvprovider.media.tv.TvContractCompat.WatchNextPrograms
import com.github.damontecres.wholphin.MainActivity
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.recommendations.RecommendationTuning
import com.github.damontecres.wholphin.recommendations.cache.LibraryCache
import com.github.damontecres.wholphin.recommendations.profile.UserProfileBuilder
import com.github.damontecres.wholphin.recommendations.rows.RowContext
import com.github.damontecres.wholphin.recommendations.rows.RowSelector
import com.github.damontecres.wholphin.recommendations.rows.dailySeed
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.IntentService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.extensions.ticks
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android TV home screen channels with the user's recommendations: one for movies, one for series.
 *
 * Built from the [LibraryCache] & the stored profile with the same scoring as the dynamic home, so
 * no extra requests are made. Updated by upstream's TvProviderWorker right after its own channels,
 * since it deletes all of the app's preview programs on every run.
 */
@Singleton
class ForYouChannels
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val preferences: DataStore<AppPreferences>,
        private val libraryCache: LibraryCache,
        private val profileBuilder: UserProfileBuilder,
        private val imageUrlService: ImageUrlService,
    ) {
        private val channelPrefs get() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        suspend fun update(userId: UUID) {
            val prefs = preferences.data.firstOrNull() ?: AppPreferences.getDefaultInstance()
            if (prefs.homePagePreferences.disableDynamicHome) {
                removeChannels()
                return
            }
            libraryCache.sync(userId)
            val items = libraryCache.getItems(userId)
            if (items.isEmpty()) return
            val profile = profileBuilder.getProfile(userId, items)
            val ctx =
                RowContext(
                    context = context,
                    items = items,
                    profile = profile,
                    seed = dailySeed(userId),
                    nowMs = System.currentTimeMillis(),
                )
            CHANNELS.forEach { (kind, nameRes) ->
                val forYou = RowSelector.forYou(ctx, kind, RecommendationTuning.CHANNEL_ITEMS)
                updateChannel(key = kind.serialName, name = context.getString(nameRes), items = forYou.map { it.toBaseItem() })
                Timber.d("Updated %s channel with %s items", kind, forYou.size)
            }
        }

        private fun updateChannel(
            key: String,
            name: String,
            items: List<BaseItem>,
        ) {
            val channelUri =
                channelPrefs.getString(key, null)?.toUri()?.takeIf { channelExists(it) }
                    ?: createChannel(key, name)
                    ?: return
            val channelId = ContentUris.parseId(channelUri)
            // Only our own programs: upstream's channels are left alone
            context.contentResolver.delete(TvContractCompat.buildPreviewProgramsUriForChannel(channelId), null, null)
            context.contentResolver.bulkInsert(
                TvContractCompat.PreviewPrograms.CONTENT_URI,
                items.mapNotNull { program(channelId, it)?.toContentValues() }.toTypedArray(),
            )
        }

        private fun channelExists(uri: Uri): Boolean =
            context.contentResolver
                .query(uri, arrayOf(Channels._ID), null, null, null)
                ?.use { it.moveToFirst() } ?: false

        private fun createChannel(
            key: String,
            name: String,
        ): Uri? {
            val channel =
                Channel
                    .Builder()
                    .setDisplayName(name)
                    .setType(Channels.TYPE_PREVIEW)
                    .setInternalProviderId(INTERNAL_ID_PREFIX + key)
                    .setAppLinkIntent(Intent(context, MainActivity::class.java))
                    .build()
            val uri = context.contentResolver.insert(Channels.CONTENT_URI, channel.toContentValues())
            if (uri == null) {
                Timber.w("Could not create channel %s", key)
                return null
            }
            channelPrefs.edit(true) { putString(key, uri.toString()) }
            TvContractCompat.requestChannelBrowsable(context, ContentUris.parseId(uri))
            return uri
        }

        private fun removeChannels() {
            val all = channelPrefs.all
            if (all.isEmpty()) return
            all.values.filterIsInstance<String>().forEach {
                context.contentResolver.delete(it.toUri(), null, null)
            }
            channelPrefs.edit(true) { clear() }
            Timber.d("Removed recommendation channels")
        }

        private fun program(
            channelId: Long,
            item: BaseItem,
        ): PreviewProgram? {
            val dto = item.data
            val poster = imageUrlService.getItemImageUrl(item, ImageType.THUMB) ?: return null
            return PreviewProgram
                .Builder()
                .setChannelId(channelId)
                .setInternalProviderId(item.id.toString())
                .setType(
                    if (item.type == BaseItemKind.SERIES) WatchNextPrograms.TYPE_TV_SERIES else WatchNextPrograms.TYPE_MOVIE,
                ).setTitle(item.name)
                .setDescription(dto.overview)
                .apply {
                    dto.runTimeTicks
                        ?.ticks
                        ?.inWholeMilliseconds
                        ?.toInt()
                        ?.let(::setDurationMillis)
                }.setPosterArtAspectRatio(TvContractCompat.PreviewProgramColumns.ASPECT_RATIO_16_9)
                .setPosterArtUri(poster.toUri())
                .setIntent(
                    Intent(context, MainActivity::class.java)
                        .putExtra(IntentService.INTENT_ITEM_ID, item.id.toString())
                        .putExtra(IntentService.INTENT_ITEM_TYPE, item.type.serialName),
                ).build() as PreviewProgram
        }

        companion object {
            private const val PREFS_NAME = "recommendation_channels"
            private const val INTERNAL_ID_PREFIX = "recommendations_"

            private val CHANNELS =
                listOf(
                    BaseItemKind.MOVIE to R.string.rec_channel_movies,
                    BaseItemKind.SERIES to R.string.rec_channel_series,
                )
        }
    }

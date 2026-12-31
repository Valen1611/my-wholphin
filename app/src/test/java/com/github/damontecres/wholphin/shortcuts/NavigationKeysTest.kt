package com.github.damontecres.wholphin.shortcuts

import androidx.compose.ui.input.key.KeyEvent
import com.github.damontecres.wholphin.services.NavDrawerItemState
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.shortcuts.NavigationKeys.Section
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID
import android.view.KeyEvent as AndroidKeyEvent

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationKeysTest {
    private fun library(
        name: String,
        type: CollectionType,
    ) = UUID.randomUUID().let {
        ServerNavDrawerItem(it, name, Destination.MediaItem(it, BaseItemKind.COLLECTION_FOLDER, type), type)
    }

    private val documentaries = library("Documentales", CollectionType.MOVIES)
    private val movies = library("Películas", CollectionType.MOVIES)
    private val shows = library("Series", CollectionType.TVSHOWS)
    private val videos = library("Videos", CollectionType.HOMEVIDEOS)
    private val photos = library("Fotos familiares", CollectionType.HOMEVIDEOS)
    private val state = MutableStateFlow(NavDrawerItemState(items = listOf(documentaries, movies, shows), moreItems = listOf(videos, photos)))
    private val navigation = NavigationManager().apply { backStack = mutableListOf(Destination.Home()) }
    private val keys =
        NavigationKeys(
            RuntimeEnvironment.getApplication(),
            mockk<NavDrawerService> { every { this@mockk.state } returns this@NavigationKeysTest.state },
            navigation,
        )

    private fun event(
        action: Int,
        keyCode: Int,
    ) = KeyEvent(AndroidKeyEvent(action, keyCode))

    private fun press(keyCode: Int) {
        listOf(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.ACTION_UP).forEach {
            val event = event(it, keyCode)
            keys.onPreviewKeyEvent(event) || keys.onKeyEvent(event)
        }
    }

    @Test
    fun `each key goes to its section, with home behind it`() {
        mapOf(
            AndroidKeyEvent.KEYCODE_2 to movies,
            AndroidKeyEvent.KEYCODE_3 to shows,
            AndroidKeyEvent.KEYCODE_4 to documentaries,
            AndroidKeyEvent.KEYCODE_5 to photos,
        ).forEach { (key, library) ->
            press(key)
            assertEquals(listOf(Destination.Home(), library.destination), navigation.backStack.toList())
        }
        press(AndroidKeyEvent.KEYCODE_1)
        assertEquals(listOf<Destination>(Destination.Home()), navigation.backStack.toList())
    }

    @Test
    fun `without a library for it, stays where it is`() {
        state.value = NavDrawerItemState(items = listOf(movies))
        press(AndroidKeyEvent.KEYCODE_3)
        assertEquals(1, navigation.backStack.size)
        assertEquals(setOf(1, 2, 0), keys.guide.keys)
        assertEquals(null, NavigationKeys.findLibrary(Section.DOCUMENTARIES, listOf(movies)))
    }

    @Test
    fun `nothing in full screen pages, nor if a text field used the key`() {
        assertTrue(keys.onKeyEvent(event(AndroidKeyEvent.ACTION_UP, AndroidKeyEvent.KEYCODE_2)))
        assertEquals(1, navigation.backStack.size)
        navigation.backStack.add(Destination.License)
        press(AndroidKeyEvent.KEYCODE_2)
        assertEquals(Destination.License, navigation.backStack.last())
    }

    @Test
    fun `0 opens the guide, and 0 or back close it`() {
        listOf(AndroidKeyEvent.KEYCODE_0, AndroidKeyEvent.KEYCODE_BACK).forEach {
            press(AndroidKeyEvent.KEYCODE_0)
            assertTrue(keys.guideVisible)
            press(it)
            assertFalse(keys.guideVisible)
        }
    }
}

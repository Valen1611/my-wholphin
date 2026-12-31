package com.github.damontecres.wholphin.shortcuts

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.lifecycle.ViewModel
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import com.github.damontecres.wholphin.ui.playback.isBackKey
import com.github.damontecres.wholphin.ui.playback.isEnterKey
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import org.jellyfin.sdk.model.api.CollectionType
import javax.inject.Inject

/**
 * Fork: number keys to go to the main sections from every page with the side menu. See FORK_NOTES.md
 *
 * The libraries are found by their type and name, whatever they are called exactly.
 */
@HiltViewModel
class NavigationKeys
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val navDrawerService: NavDrawerService,
        private val navigationManager: NavigationManager,
    ) : ViewModel() {
        enum class Section(
            val number: Int,
            @param:StringRes val label: Int,
        ) {
            HOME(1, R.string.keys_nav_home),
            MOVIES(2, R.string.keys_nav_movies),
            SHOWS(3, R.string.keys_nav_shows),
            DOCUMENTARIES(4, R.string.keys_nav_documentaries),
            PHOTOS(5, R.string.keys_nav_photos),
        }

        /** Whether [ShortcutGuide] is on screen */
        var guideVisible by mutableStateOf(false)
            private set

        private val libraries: List<ServerNavDrawerItem>
            get() = navDrawerService.state.value.run { items + moreItems }.filterIsInstance<ServerNavDrawerItem>()

        /** For [ShortcutGuide]: the sections that exist, with the libraries' own names */
        val guide: Map<Int, String>
            get() =
                buildMap {
                    put(Section.HOME.number, context.getString(Section.HOME.label))
                    Section.entries.forEach { section -> findLibrary(section, libraries)?.let { put(section.number, it.name) } }
                    put(GUIDE_NUMBER, context.getString(R.string.keys_guide_guide))
                }

        // Set while a number key is down, if nothing on the page used it, such as a text field
        private var pressed: Int? = null

        /** Before the page: only to close the guide */
        fun onPreviewKeyEvent(event: KeyEvent): Boolean {
            if (!guideVisible || !(isBackKey(event) || isEnterKey(event))) return false
            if (event.type == KeyEventType.KeyUp) guideVisible = false
            return true
        }

        /** After the page, if it didn't use the key */
        fun onKeyEvent(event: KeyEvent): Boolean {
            val number = event.number ?: return false
            // The player has its own, and settings and such none
            if (navigationManager.backStack.lastOrNull()?.fullScreen != false) return false
            val section = Section.entries.firstOrNull { it.number == number }
            if (section == null && number != GUIDE_NUMBER) return false
            if (event.type == KeyEventType.KeyDown) {
                pressed = number
            } else if (event.type == KeyEventType.KeyUp && pressed == number) {
                pressed = null
                guideVisible = section == null && !guideVisible
                section?.let { goTo(it) }
            }
            return true
        }

        private fun goTo(section: Section) {
            if (section == Section.HOME) {
                navigationManager.goToHome()
                return
            }
            val destination = findLibrary(section, libraries)?.destination
            if (destination == null) {
                currentToast?.cancel()
                currentToast =
                    Toast
                        .makeText(
                            context,
                            context.getString(R.string.keys_nav_not_found, context.getString(section.label)),
                            Toast.LENGTH_SHORT,
                        ).also { it.show() }
            } else if (navigationManager.backStack.lastOrNull() != destination) {
                navigationManager.navigateToFromDrawer(destination)
            }
        }

        private var currentToast: Toast? = null

        companion object {
            const val GUIDE_NUMBER = 0

            private val ServerNavDrawerItem.isDocumentaries get() = name.contains("documenta", ignoreCase = true)
            private val ServerNavDrawerItem.isPhotos
                get() = name.contains("foto", ignoreCase = true) || name.contains("photo", ignoreCase = true)

            fun findLibrary(
                section: Section,
                libraries: List<ServerNavDrawerItem>,
            ): ServerNavDrawerItem? {
                // A documentaries library is a movies or shows one for the server
                val others = libraries.filterNot { it.isDocumentaries }
                return when (section) {
                    Section.HOME -> null
                    Section.MOVIES -> others.firstOrNull { it.type == CollectionType.MOVIES }
                    Section.SHOWS -> others.firstOrNull { it.type == CollectionType.TVSHOWS }
                    Section.DOCUMENTARIES -> libraries.firstOrNull { it.isDocumentaries }
                    Section.PHOTOS ->
                        others.firstOrNull { it.isPhotos }
                            ?: others.firstOrNull { it.type == CollectionType.HOMEVIDEOS || it.type == CollectionType.PHOTOS }
                }
            }
        }
    }

fun Modifier.navigationKeys(keys: NavigationKeys): Modifier =
    onPreviewKeyEvent { keys.onPreviewKeyEvent(it) }
        .onKeyEvent { keys.onKeyEvent(it) }

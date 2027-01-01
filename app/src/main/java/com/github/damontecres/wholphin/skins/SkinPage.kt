package com.github.damontecres.wholphin.skins

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.poweroff.PowerOffDialog
import com.github.damontecres.wholphin.poweroff.PowerOffViewModel
import com.github.damontecres.wholphin.preferences.AppSkin
import com.github.damontecres.wholphin.preferences.BackdropStyle
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BackdropResult
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.nav.ApplicationContentViewModel
import com.github.damontecres.wholphin.ui.nav.Backdrop
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.DestinationContent
import com.github.damontecres.wholphin.ui.nav.HOME_INDEX
import com.github.damontecres.wholphin.ui.nav.NOW_PLAYING_INDEX
import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import com.github.damontecres.wholphin.ui.nav.NavDrawerViewModel
import com.github.damontecres.wholphin.ui.nav.SEARCH_INDEX
import com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LocalClock

/** The margins of a page under the top menu */
val PAGE_START = 28.dp
val PAGE_END = 16.dp

private val MENU_HEIGHT = 46.dp

/** Fork: what is behind every page with a skin, in place of upstream's gradients. See FORK_NOTES.md */
@Composable
fun SkinBackdrop(
    skin: AppSkin,
    destination: Destination?,
    viewModel: ApplicationContentViewModel,
) {
    // Settings and the player have their own background
    if (destination == null || destination.fullScreen) return
    if (skin == AppSkin.SKIN_GLASS) {
        GlassBackdrop(destination, viewModel)
        return
    }
    val backdrop by viewModel.backdropService.backdropFlow.collectAsStateWithLifecycle()
    if (skin == AppSkin.SKIN_POSTER) {
        val default = MaterialTheme.colorScheme.background
        var target by remember { mutableStateOf(default) }
        LaunchedEffect(backdrop) {
            // Keeps the last one while there isn't another
            posterGround(backdrop)?.let { target = it }
        }
        val color by animateColorAsState(target, tween(300), label = "poster_ground")
        Box(Modifier.fillMaxSize().drawBehind { drawRect(color) })
    } else {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
    }
    if (destination.keepsLayout) {
        Backdrop(
            backdrop = remember(backdrop) { BackdropResult(backdrop.itemId, backdrop.imageUrl) },
            drawerIsOpen = false,
            backdropStyle = BackdropStyle.BACKDROP_IMAGE_ONLY,
        )
    }
}

/** Fork: a page with the menu along the top, in place of upstream's side menu. See FORK_NOTES.md */
@Composable
fun SkinPage(
    destination: Destination,
    preferences: UserPreferences,
    user: JellyfinUser,
    server: JellyfinServer,
    onClearBackdrop: () -> Unit,
    viewModel: NavDrawerViewModel,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { viewModel.updateSelectedIndex() }
    val selected = remember { FocusRequester() }
    var menuFocused by remember { mutableStateOf(false) }
    // Like the side menu: back on home goes to the menu, and back again closes the app
    BackHandler(enabled = destination is Destination.Home && !menuFocused) { selected.tryRequestFocus() }

    Column(modifier) {
        TopMenu(
            destination = destination,
            showClock = preferences.appPreferences.interfacePreferences.showClock,
            user = user,
            server = server,
            onClearBackdrop = onClearBackdrop,
            viewModel = viewModel,
            selected = selected,
            modifier =
                Modifier
                    .onFocusChanged { menuFocused = it.hasFocus }
                    .focusProperties { onEnter = { selected.tryRequestFocus() } }
                    .focusGroup(),
        )
        CompositionLocalProvider(
            LocalPageSkin provides if (destination.keepsLayout) AppSkin.SKIN_ORIGINAL else LocalSkin.current,
            LocalGlassSheet provides rememberGlassSheet(destination),
        ) {
            DestinationContent(
                destination = destination,
                preferences = preferences,
                onClearBackdrop = onClearBackdrop,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(start = PAGE_START, end = PAGE_END),
            )
        }
    }
}

@Composable
private fun TopMenu(
    destination: Destination,
    showClock: Boolean,
    user: JellyfinUser,
    server: JellyfinServer,
    onClearBackdrop: () -> Unit,
    viewModel: NavDrawerViewModel,
    selected: FocusRequester,
    modifier: Modifier = Modifier,
    powerOff: PowerOffViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val service by viewModel.serviceState.collectAsState()
    val state by viewModel.state.collectAsState()
    val canPowerOff by powerOff.enabled.collectAsState(false)
    // "More" isn't needed: everything fits in the row, which scrolls
    val items = remember(service) { (service.items + service.moreItems).filter { it != NavDrawerItem.More } }
    // The indexes of upstream's menu count the same items, in this order
    val index = state.selectedIndex.takeIf { it in items.indices || it == SEARCH_INDEX } ?: HOME_INDEX

    fun Modifier.selectedIf(value: Boolean) = if (value) focusRequester(selected) else this

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .height(MENU_HEIGHT)
                .then(if (LocalSkin.current == AppSkin.SKIN_GLASS) Modifier.frosted() else Modifier)
                .padding(start = PAGE_START, end = 24.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        ) {
            MenuItem(
                text = stringResource(R.string.search),
                icon = Icons.Default.Search,
                selected = index == SEARCH_INDEX,
                onClick = {
                    viewModel.setIndex(SEARCH_INDEX)
                    viewModel.navigationManager.navigateToFromDrawer(Destination.Search())
                },
                modifier = Modifier.selectedIf(index == SEARCH_INDEX),
            )
            MenuItem(
                text = stringResource(R.string.home),
                selected = index == HOME_INDEX,
                onClick = {
                    viewModel.setIndex(HOME_INDEX)
                    if (destination is Destination.Home) {
                        viewModel.navigationManager.reloadHome()
                        onClearBackdrop.invoke()
                    } else {
                        viewModel.navigationManager.goToHome()
                    }
                },
                modifier = Modifier.selectedIf(index == HOME_INDEX),
            )
            items.forEachIndexed { i, item ->
                MenuItem(
                    text = item.name(context),
                    selected = index == i,
                    onClick = { viewModel.onClickDrawerItem(i, item) },
                    modifier = Modifier.selectedIf(index == i),
                )
            }
        }
        if (service.nowPlayingEnabled) {
            MenuItem(
                text = stringResource(R.string.now_playing),
                icon = Icons.Default.PlayArrow,
                selected = false,
                onClick = {
                    viewModel.setIndex(NOW_PLAYING_INDEX)
                    viewModel.navigationManager.navigateTo(Destination.NowPlaying)
                },
            )
        }
        if (canPowerOff) {
            MenuItem(
                text = stringResource(R.string.off_turn_off_pc),
                icon = Icons.Default.Close,
                selected = false,
                onClick = powerOff::open,
            )
            PowerOffDialog(powerOff)
        }
        MenuItem(
            text = stringResource(R.string.settings),
            icon = Icons.Default.Settings,
            selected = false,
            onClick = {
                viewModel.navigationManager.navigateTo(Destination.Settings(PreferenceScreenOption.BASIC))
            },
        )
        MenuItem(
            text = (user.name ?: "?").take(1).uppercase(),
            selected = false,
            onClick = { viewModel.navigateToSetup(SetupDestination.UserList(server)) },
        )
        if (showClock) {
            val time by LocalClock.current.timeString
            Text(
                text = time,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

/** Icons show their name only while focused, so the row stays short */
@Composable
private fun MenuItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val accent = MaterialTheme.colorScheme.primary
    val glass = LocalSkin.current == AppSkin.SKIN_GLASS
    val color =
        when {
            focused -> MaterialTheme.colorScheme.onPrimary
            selected -> if (glass) Glass.text else accent
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                .then(if (glass) Modifier.glassMenuItem(focused, selected, orb = icon == Icons.Default.Search) else Modifier)
                .drawBehind {
                    if (glass) return@drawBehind
                    if (focused) {
                        drawRect(accent)
                    } else if (selected) {
                        val y = size.height - 1.dp.toPx()
                        val inset = 8.dp.toPx()
                        drawLine(accent, Offset(inset, y), Offset(size.width - inset, y), 2.dp.toPx())
                    }
                }.padding(horizontal = 8.dp, vertical = if (glass) 6.dp else 4.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = text, tint = color, modifier = Modifier.size(18.dp))
        }
        if (icon == null || focused) {
            Text(text = text, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

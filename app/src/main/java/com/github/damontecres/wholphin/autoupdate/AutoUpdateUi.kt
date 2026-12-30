package com.github.damontecres.wholphin.autoupdate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.wakeonlan.WakeOnLanService
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AutoUpdateViewModel
    @Inject
    constructor(
        val service: AutoUpdateService,
        val wakeOnLan: WakeOnLanService,
    ) : ViewModel()

/**
 * Fork: "Update ready", for when Android doesn't let the app update by itself. Never over a video.
 */
@Composable
fun AutoUpdateOverlay(
    navigationManager: NavigationManager,
    viewModel: AutoUpdateViewModel = hiltViewModel(),
) {
    val version by viewModel.service.askToInstall.collectAsState()
    val waking by viewModel.wakeOnLan.state.collectAsState()
    val current = version ?: return
    if (waking != WakeOnLanService.State.Idle) return
    when (navigationManager.backStack.lastOrNull()) {
        is Destination.Playback, is Destination.PlaybackList, is Destination.Slideshow -> return
        else -> {}
    }
    ConfirmDialog(
        title = stringResource(R.string.upd_ready_title),
        body = stringResource(R.string.upd_ready_message, current.toString()),
        onCancel = viewModel.service::later,
        onConfirm = viewModel.service::installNow,
        confirmStringRes = R.string.upd_install,
    )
}

package com.github.damontecres.wholphin.wakeonlan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.ui.components.CircularProgress
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.tryRequestFocus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Fork: Wake-on-LAN UI, see FORK_NOTES.md
 */
@HiltViewModel
class WakeOnLanViewModel
    @Inject
    constructor(
        val service: WakeOnLanService,
    ) : ViewModel()

/**
 * Full screen "Waking up your PC…" dialog, shown while [WakeOnLanService] waits for the server
 */
@Composable
fun WakeOnLanOverlay(viewModel: WakeOnLanViewModel = hiltViewModel()) {
    val state by viewModel.service.state.collectAsState()
    val current = state
    if (current == WakeOnLanService.State.Idle) return
    Dialog(
        onDismissRequest = { viewModel.service.cancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            colors =
                SurfaceDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth(.6f),
                ) {
                    when (current) {
                        is WakeOnLanService.State.Waking -> {
                            CircularProgress(Modifier.size(48.dp))
                            Title(stringResource(R.string.wol_waking_title))
                            Body(stringResource(R.string.wol_waking_message, current.serverName))
                            Buttons(
                                first = R.string.cancel to { viewModel.service.cancel() },
                                second = null,
                            )
                        }

                        is WakeOnLanService.State.Failed -> {
                            Title(stringResource(R.string.wol_failed_title))
                            Body(stringResource(R.string.wol_failed_message, current.serverName))
                            Buttons(
                                first = R.string.wol_try_again to { viewModel.service.retry() },
                                second = R.string.wol_continue_anyway to { viewModel.service.cancel() },
                            )
                        }

                        WakeOnLanService.State.Idle -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Body(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Buttons(
    first: Pair<Int, () -> Unit>,
    second: Pair<Int, () -> Unit>?,
) {
    val focusRequester = remember(first.first) { FocusRequester() }
    LaunchedEffect(focusRequester) { focusRequester.tryRequestFocus() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.padding(top = 8.dp),
    ) {
        TextButton(
            stringRes = first.first,
            onClick = first.second,
            modifier = Modifier.focusRequester(focusRequester),
        )
        second?.let { (text, onClick) -> TextButton(stringRes = text, onClick = onClick) }
    }
}

/**
 * "Wake PC" button, only shown when a MAC address is set. Calls [onAwake] once the server answers
 * (right away if it already did)
 */
@Composable
fun WakePcButton(
    server: JellyfinServer,
    onAwake: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WakeOnLanViewModel = hiltViewModel(),
) {
    val enabled by viewModel.service.enabled.collectAsState(false)
    if (!enabled) return
    val scope = rememberCoroutineScope()
    TextButton(
        stringRes = R.string.wol_wake_pc,
        onClick = {
            scope.launch {
                val state = viewModel.service.state.value
                if (state != WakeOnLanService.State.Idle) return@launch
                val result = viewModel.service.wakeAndWait(server)
                if (result != WakeOnLanService.Result.GAVE_UP) onAwake()
            }
        },
        modifier = modifier,
    )
}

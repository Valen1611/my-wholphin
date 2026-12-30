package com.github.damontecres.wholphin.poweroff

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawerScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.findActivity
import com.github.damontecres.wholphin.ui.nav.IconNavItem
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.wakeonlan.WakeOnLanService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Fork: "Turn off PC" in the side menu, see FORK_NOTES.md
 */
@HiltViewModel
class PowerOffViewModel
    @Inject
    constructor(
        private val service: PowerOffService,
        wakeOnLan: WakeOnLanService,
    ) : ViewModel() {
        sealed interface State {
            data object Closed : State

            data object Confirm : State

            data object Asking : State

            data class Answered(
                val result: PowerOffService.Result,
            ) : State
        }

        /** Without Wake-on-LAN the PC couldn't be turned back on from here */
        val enabled = wakeOnLan.enabled

        private val _state = MutableStateFlow<State>(State.Closed)
        val state: StateFlow<State> = _state

        fun open() {
            if (_state.value == State.Closed) _state.value = State.Confirm
        }

        fun close() {
            _state.value = State.Closed
        }

        fun turnOff() {
            if (_state.value != State.Confirm) return
            _state.value = State.Asking
            viewModelScope.launch { _state.value = State.Answered(service.turnOff()) }
        }
    }

/** The menu item. Only shown when Wake-on-LAN is set up. */
@Composable
fun NavigationDrawerScope.PowerOffNavItem(
    drawerOpen: Boolean,
    viewModel: PowerOffViewModel = hiltViewModel(),
) {
    val enabled by viewModel.enabled.collectAsState(false)
    if (!enabled) return
    IconNavItem(
        text = stringResource(R.string.off_turn_off_pc),
        icon = Icons.Default.Close,
        selected = false,
        drawerOpen = drawerOpen,
        onClick = viewModel::open,
    )
    PowerOffDialog(viewModel)
}

@Composable
private fun PowerOffDialog(viewModel: PowerOffViewModel) {
    val state by viewModel.state.collectAsState()
    when (val current = state) {
        PowerOffViewModel.State.Closed -> {}

        PowerOffViewModel.State.Confirm -> {
            ConfirmDialog(
                title = stringResource(R.string.off_confirm_title),
                body = stringResource(R.string.off_confirm_message),
                onCancel = viewModel::close,
                onConfirm = viewModel::turnOff,
                confirmStringRes = R.string.off_confirm,
            )
        }

        PowerOffViewModel.State.Asking -> {
            // Can't be dismissed: the request has already gone out
            BasicDialog(onDismissRequest = {}) {
                Text(
                    text = stringResource(R.string.off_asking),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }

        is PowerOffViewModel.State.Answered -> {
            when (val result = current.result) {
                PowerOffService.Result.TurningOff -> {
                    val context = LocalContext.current
                    LaunchedEffect(Unit) {
                        Toast.makeText(context, R.string.off_turning_off, Toast.LENGTH_LONG).show()
                        viewModel.close()
                        // Nothing works without the server. Opening the app again wakes the PC.
                        context.findActivity()?.finish()
                    }
                }

                is PowerOffService.Result.Refused -> {
                    Message(
                        title = stringResource(R.string.off_refused_title),
                        body = result.reasons.joinToString("\n"),
                        onClose = viewModel::close,
                    )
                }

                PowerOffService.Result.Unreachable -> {
                    Message(
                        title = stringResource(R.string.off_failed_title),
                        body = stringResource(R.string.off_failed_message),
                        onClose = viewModel::close,
                    )
                }
            }
        }
    }
}

@Composable
private fun Message(
    title: String,
    body: String,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    BasicDialog(onDismissRequest = onClose) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(text = body, color = MaterialTheme.colorScheme.onSurface)
            TextButton(
                stringRes = R.string.off_ok,
                onClick = onClose,
                modifier = Modifier.focusRequester(focusRequester),
            )
        }
    }
}

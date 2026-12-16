package dev.jdtech.jellyfin

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.core.remote.RemoteNavigationEvent
import dev.jdtech.jellyfin.player.core.remote.RemoteUiEvent
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.viewmodels.MainViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.GeneralCommandType

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var jellyfinRemoteReceiver: JellyfinRemoteReceiver

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                jellyfinRemoteReceiver.navigationEvents.collect { event ->
                    if (event is RemoteNavigationEvent.TvNavigation) {
                        val keyCode =
                            when (event.command) {
                                GeneralCommandType.MOVE_UP -> KeyEvent.KEYCODE_DPAD_UP
                                GeneralCommandType.MOVE_DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
                                GeneralCommandType.MOVE_LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
                                GeneralCommandType.MOVE_RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
                                GeneralCommandType.SELECT -> KeyEvent.KEYCODE_DPAD_CENTER
                                GeneralCommandType.BACK -> KeyEvent.KEYCODE_BACK
                                else -> null
                            }
                        if (keyCode != null) {
                            window.decorView.dispatchKeyEvent(
                                KeyEvent(KeyEvent.ACTION_DOWN, keyCode),
                            )
                            window.decorView.dispatchKeyEvent(
                                KeyEvent(KeyEvent.ACTION_UP, keyCode),
                            )
                        }
                    }
                }
            }
        }

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }
            val lifecycleOwner = LocalLifecycleOwner.current

            LaunchedEffect(jellyfinRemoteReceiver, lifecycleOwner) {
                lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    jellyfinRemoteReceiver.uiEvents.collect { event ->
                        when (event) {
                            is RemoteUiEvent.DisplayMessage -> {
                                val formatted =
                                    if (!event.header.isNullOrBlank() && event.text.isNotBlank()) {
                                        getString(
                                            CoreR.string.remote_message_with_header,
                                            event.header,
                                            event.text,
                                        )
                                    } else {
                                        event.text.ifBlank { event.header.orEmpty() }
                                    }
                                if (formatted.isNotBlank()) {
                                    val duration =
                                        if ((event.timeoutMs ?: 0L) > 3500L) {
                                            SnackbarDuration.Long
                                        } else {
                                            SnackbarDuration.Short
                                        }
                                    launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(
                                            message = formatted,
                                            duration = duration,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FindroidTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!state.isLoading) {
                        NavigationRoot(
                            hasServers = state.hasServers,
                            hasCurrentServer = state.hasCurrentServer,
                            hasCurrentUser = state.hasCurrentUser,
                            showProfilePicker = state.showProfilePicker,
                            lockedActiveUser = state.lockedActiveUser,
                            canSwitchProfileFromLock = state.canSwitchProfileFromLock,
                            onActiveUserUnlocked = viewModel::unlockActiveUser,
                            onDismissProfilePicker = { viewModel.dismissProfilePicker() },
                            onRequestProfilePicker = { viewModel.requestProfilePicker() },
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize().background(Color.Black),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(id = CoreR.drawable.ic_logo),
                                contentDescription = null,
                                modifier = Modifier.size(128.dp),
                            )
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier =
                            Modifier.align(Alignment.BottomCenter)
                                .padding(horizontal = 48.dp, vertical = 32.dp),
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(16.dp),
                        )
                    }
                }
            }
        }
    }
}

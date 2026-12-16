package dev.jdtech.jellyfin.player.core.presentation.remote

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.core.remote.RemoteNavigationEvent
import dev.jdtech.jellyfin.player.core.remote.RemoteUiEvent
import javax.inject.Inject
import kotlinx.coroutines.flow.SharedFlow

/**
 * Activity-shared ViewModel exposing [JellyfinRemoteReceiver] navigation and UI events to Compose
 * UI hosts without coupling `:core` to `:player:core`.
 */
@HiltViewModel
class RemoteControlViewModel
@Inject
constructor(
    val receiver: JellyfinRemoteReceiver,
) : ViewModel() {
    val navigationEvents: SharedFlow<RemoteNavigationEvent> = receiver.navigationEvents
    val uiEvents: SharedFlow<RemoteUiEvent> = receiver.uiEvents
}

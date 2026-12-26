package dev.jdtech.jellyfin.player.core.presentation.remote

import androidx.lifecycle.ViewModel
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.core.remote.RemoteNavigationEvent
import dev.jdtech.jellyfin.player.core.remote.RemoteUiEvent
import kotlinx.coroutines.flow.SharedFlow

/**
 * Activity-shared ViewModel exposing [JellyfinRemoteReceiver] navigation and UI events to Compose
 * UI hosts without coupling `:core` to `:player:core`.
 */
class RemoteControlViewModel
constructor(
    val receiver: JellyfinRemoteReceiver,
) : ViewModel() {
    val navigationEvents: SharedFlow<RemoteNavigationEvent> = receiver.navigationEvents
    val uiEvents: SharedFlow<RemoteUiEvent> = receiver.uiEvents
}

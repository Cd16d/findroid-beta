package dev.jdtech.jellyfin.player.core.presentation.syncplay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.player.core.syncplay.SYNCPLAY_TICKS_PER_MS
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNavigationEvent
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Activity-shared ViewModel exposing [SyncPlayManager] state, group discovery, room lifecycle
 * actions, and auto-launch events across Phone and TV UI screens.
 */
@HiltViewModel
class SyncPlayViewModel
@Inject
constructor(
    private val syncPlayManager: SyncPlayManager,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    val state: StateFlow<SyncPlayState> = syncPlayManager.state
    val navigationEvents: SharedFlow<SyncPlayNavigationEvent> = syncPlayManager.navigationEvents

    val currentUsername: StateFlow<String?> =
        state
            .map { it.currentUsername }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = syncPlayManager.state.value.currentUsername,
            )

    fun refreshAccess() {
        appScope.launch { syncPlayManager.refreshUserAccess() }
    }

    fun refreshGroups() {
        appScope.launch {
            syncPlayManager.refreshUserAccess()
            syncPlayManager.refreshAvailableGroups()
            if (syncPlayManager.state.value.isActive) {
                syncPlayManager.refreshActiveGroup()
            }
        }
    }

    fun createGroup(groupName: String) {
        if (groupName.isBlank()) return
        appScope.launch { syncPlayManager.createGroup(groupName) }
    }

    fun joinGroup(groupId: UUID) {
        appScope.launch { syncPlayManager.joinGroup(groupId) }
    }

    fun leaveGroup() {
        appScope.launch { syncPlayManager.leaveGroup() }
    }

    fun rejoinActiveStream() {
        syncPlayManager.rejoinActiveGroupStream()
    }

    fun startPlayback(
        itemId: UUID,
        startPositionMs: Long = 0L,
        preloadedEpisodeIds: List<UUID>? = null,
    ) {
        syncPlayManager.markQueueStartInFlight(itemId)
        appScope.launch {
            syncPlayManager.startPlaybackForItem(
                itemId = itemId,
                startPositionMs = startPositionMs,
                preloadedEpisodeIds = preloadedEpisodeIds,
            )
        }
    }

    fun startPlaybackFromTicks(
        itemId: UUID,
        playbackPositionTicks: Long = 0L,
        startFromBeginning: Boolean = false,
        preloadedEpisodeIds: List<UUID>? = null,
    ) {
        if (!state.value.isActive) return
        val startPosMs =
            if (startFromBeginning) 0L
            else (playbackPositionTicks / SYNCPLAY_TICKS_PER_MS).coerceAtLeast(0L)
        startPlayback(
            itemId = itemId,
            startPositionMs = startPosMs,
            preloadedEpisodeIds = preloadedEpisodeIds,
        )
    }

    fun onBeforeCastConnected() {
        appScope.launch { syncPlayManager.onBeforeUserOrServerSwitch() }
    }

    fun onAppForegrounded() {
        syncPlayManager.onAppForegrounded()
    }

    fun reconnectNow() {
        syncPlayManager.reconnectNow()
    }

    fun clearError() {
        syncPlayManager.clearError()
    }
}

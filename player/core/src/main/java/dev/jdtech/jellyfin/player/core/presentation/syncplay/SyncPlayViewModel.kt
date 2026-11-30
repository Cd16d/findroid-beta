package dev.jdtech.jellyfin.player.core.presentation.syncplay

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNavigationEvent
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val jellyfinApi: JellyfinApi,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {
    val state: StateFlow<SyncPlayState> = syncPlayManager.state
    val navigationEvents: SharedFlow<SyncPlayNavigationEvent> = syncPlayManager.navigationEvents

    private val _currentUsername = MutableStateFlow<String?>(null)
    val currentUsername: StateFlow<String?> = _currentUsername.asStateFlow()

    fun refreshAccess() {
        appScope.launch {
            syncPlayManager.refreshUserAccess()
            refreshCurrentUsername()
        }
    }

    fun refreshGroups() {
        appScope.launch {
            syncPlayManager.refreshUserAccess()
            refreshCurrentUsername()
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
        appScope.launch {
            syncPlayManager.startPlaybackForItem(
                itemId = itemId,
                startPositionMs = startPositionMs,
                preloadedEpisodeIds = preloadedEpisodeIds,
            )
        }
    }

    fun onBeforeUserSwitch() {
        appScope.launch { syncPlayManager.onBeforeUserOrServerSwitch() }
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

    private suspend fun refreshCurrentUsername() {
        val currentUserId = jellyfinApi.userId
        if (currentUserId == null) {
            _currentUsername.value = null
            return
        }
        val name =
            try {
                jellyfinApi.userApi.getCurrentUser().content.name
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        if (name != null) {
            _currentUsername.value = name
        }
    }
}

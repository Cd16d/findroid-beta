package dev.jdtech.jellyfin.desktop.syncplay

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.platform.Logger
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.JoinGroupRequestDto
import org.jellyfin.sdk.model.api.NewGroupRequestDto

data class DesktopSyncPlayGroup(
    val id: Uuid,
    val name: String,
    val participants: List<String>,
    val stateLabel: String,
)

data class DesktopSyncPlayState(
    val isLoading: Boolean = false,
    val availableGroups: List<DesktopSyncPlayGroup> = emptyList(),
    val activeGroup: DesktopSyncPlayGroup? = null,
    val error: String? = null,
) {
    val isActive: Boolean
        get() = activeGroup != null

    val participantCount: Int
        get() = activeGroup?.participants?.size ?: 0
}

/**
 * Lightweight desktop SyncPlay lobby controller backed by [JellyfinApi.syncPlayApi]. Manages
 * listing, creating, joining, and leaving synchronized Jellyfin watch groups.
 */
class DesktopSyncPlayController(
    private val jellyfinApi: JellyfinApi,
    private val connectionMonitor: ServerConnectionMonitor,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(DesktopSyncPlayState())
    val state: StateFlow<DesktopSyncPlayState> = _state.asStateFlow()

    fun refreshGroups() {
        if (connectionMonitor.state.value.isOffline) {
            Logger.d(TAG, "Skipping SyncPlay group refresh while offline")
            return
        }
        scope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val groups =
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.map { it.toDesktopGroup() }
                Logger.d(TAG, "Refreshed SyncPlay groups (count=${groups.size})")
                _state.update { current ->
                    val updatedActive =
                        current.activeGroup?.let { active ->
                            groups.firstOrNull { it.id == active.id }
                        }
                    current.copy(
                        isLoading = false,
                        availableGroups = groups,
                        activeGroup = updatedActive,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "Failed to refresh SyncPlay groups", e)
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: e::class.simpleName,
                    )
                }
            }
        }
    }

    fun createGroup(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || connectionMonitor.state.value.isOffline) return
        scope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val created =
                    jellyfinApi.syncPlayApi
                        .syncPlayCreateGroup(NewGroupRequestDto(groupName = trimmed))
                        .content
                        .toDesktopGroup()
                Logger.i(TAG, "Created SyncPlay group '${created.name}' (${created.id})")
                val groups = runCatching {
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.map {
                        it.toDesktopGroup()
                    }
                }
                    .onFailure {
                        Logger.w(TAG, "Failed to reload groups after creating ${created.id}", it)
                    }
                    .getOrDefault(listOf(created))
                val resolvedActive = groups.firstOrNull { it.id == created.id } ?: created
                _state.update {
                    it.copy(
                        isLoading = false,
                        availableGroups = groups,
                        activeGroup = resolvedActive,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to create SyncPlay group '$trimmed'", e)
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: e::class.simpleName,
                    )
                }
            }
        }
    }

    fun joinGroup(groupId: Uuid) {
        if (connectionMonitor.state.value.isOffline) return
        scope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                jellyfinApi.syncPlayApi.syncPlayJoinGroup(
                    JoinGroupRequestDto(groupId = groupId.toJavaUuid()),
                )
                Logger.i(TAG, "Joined SyncPlay group $groupId")
                val groups = runCatching {
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.map {
                        it.toDesktopGroup()
                    }
                }
                    .onFailure {
                        Logger.w(TAG, "Failed to reload groups after joining $groupId", it)
                    }
                    .getOrDefault(_state.value.availableGroups)
                val joined =
                    groups.firstOrNull { it.id == groupId }
                        ?: _state.value.availableGroups.firstOrNull { it.id == groupId }
                _state.update {
                    it.copy(
                        isLoading = false,
                        availableGroups = groups,
                        activeGroup = joined,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to join SyncPlay group $groupId", e)
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: e::class.simpleName,
                    )
                }
            }
        }
    }

    fun leaveGroup() {
        if (connectionMonitor.state.value.isOffline) return
        scope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val activeId = _state.value.activeGroup?.id
                jellyfinApi.syncPlayApi.syncPlayLeaveGroup()
                Logger.i(TAG, "Left SyncPlay group ${activeId ?: "unknown"}")
                val groups = runCatching {
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.map {
                        it.toDesktopGroup()
                    }
                }
                    .onFailure {
                        Logger.w(TAG, "Failed to reload groups after leaving", it)
                    }
                    .getOrDefault(emptyList())
                _state.update {
                    it.copy(
                        isLoading = false,
                        availableGroups = groups,
                        activeGroup = null,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to leave SyncPlay group", e)
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = e.message ?: e::class.simpleName,
                    )
                }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private fun GroupInfoDto.toDesktopGroup(): DesktopSyncPlayGroup =
        DesktopSyncPlayGroup(
            id = groupId.toKotlinUuid(),
            name = groupName,
            participants = participants,
            stateLabel = state.name,
        )

    private companion object {
        const val TAG = "DesktopSyncPlay"
    }
}

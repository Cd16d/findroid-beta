package dev.jdtech.jellyfin.desktop.syncplay

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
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
        if (connectionMonitor.state.value.isOffline) return
        scope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val groups =
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.map { it.toDesktopGroup() }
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
                val groups = runCatching {
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.map {
                        it.toDesktopGroup()
                    }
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
                val groups = runCatching {
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.map {
                        it.toDesktopGroup()
                    }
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
                jellyfinApi.syncPlayApi.syncPlayLeaveGroup()
                val groups = runCatching {
                    jellyfinApi.syncPlayApi.syncPlayGetGroups().content.map {
                        it.toDesktopGroup()
                    }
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
}

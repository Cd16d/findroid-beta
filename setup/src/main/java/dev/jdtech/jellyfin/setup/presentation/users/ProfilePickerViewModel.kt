package dev.jdtech.jellyfin.setup.presentation.users

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageModel
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ProfilePickerUser(
    val user: User,
    val avatarModel: Any?,
    val isLocked: Boolean = false,
    val isCurrentUser: Boolean = false,
)

data class ProfilePickerServer(
    val id: String,
    val name: String,
    val userCount: Int,
    val isCurrent: Boolean,
)

data class ProfilePickerState(
    val serverId: String = "",
    val serverName: String = "",
    val users: List<ProfilePickerUser> = emptyList(),
    val servers: List<ProfilePickerServer> = emptyList(),
    val isLoading: Boolean = true,
) {
    val hasMultipleServers: Boolean
        get() = servers.size > 1
}

sealed interface ProfilePickerEvent {
    data class NavigateToHome(val selectedUserId: UUID) : ProfilePickerEvent

    data class NavigateToLogin(val serverId: String) : ProfilePickerEvent

    data class RequireUnlock(val user: User) : ProfilePickerEvent

    data object DismissUnlock : ProfilePickerEvent
}

@HiltViewModel
class ProfilePickerViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: ServerDatabaseDao,
    private val setupRepository: SetupRepository,
    private val appPreferences: AppPreferences,
    private val userAvatarStore: UserAvatarStore,
    private val accountSecurityManager: AccountSecurityManager,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfilePickerState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<ProfilePickerEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private val switchMutex = Mutex()
    @Volatile private var latestRequestedServerId: String? = null

    fun load() {
        viewModelScope.launch { loadInternal() }
    }

    private suspend fun loadInternal() {
        val serverId = appPreferences.getValue(appPreferences.currentServer)
        val server = serverId?.let { database.getServer(it) }
        if (server == null) {
            _state.value = ProfilePickerState(isLoading = false)
            return
        }

        val savedUsers = database.getUsers(server.id)
        val baseUrl =
            setupRepository.getBaseUrl().ifBlank {
                database.getServerCurrentAddress(server.id)?.address ?: ""
            }

        val users = savedUsers.map { user ->
            val avatarModel =
                userAvatarStore.getLocalAvatarFile(user.id, user.primaryImageTag)
                    ?: if (baseUrl.isNotBlank()) user.getProfileImageModel(context, baseUrl)
                    else null
            ProfilePickerUser(
                user = user,
                avatarModel = avatarModel,
                isLocked = user.isLocked,
                isCurrentUser = user.id == server.currentUserId,
            )
        }

        val servers =
            database.getServers().map { s ->
                ProfilePickerServer(
                    id = s.id,
                    name = s.name,
                    userCount = database.getUsers(s.id).size,
                    isCurrent = s.id == server.id,
                )
            }

        _state.value =
            ProfilePickerState(
                serverId = server.id,
                serverName = server.name,
                users = users,
                servers = servers,
                isLoading = false,
            )
    }

    fun selectUser(userId: UUID) {
        viewModelScope.launch {
            val user = database.getUser(userId)
            if (user != null && user.isLocked) {
                eventsChannel.send(ProfilePickerEvent.RequireUnlock(user))
                return@launch
            }
            accountSecurityManager.switchUnlockedUser(userId)
            if (setupRepository.setCurrentUser(userId)) {
                eventsChannel.send(ProfilePickerEvent.NavigateToHome(userId))
            } else {
                accountSecurityManager.clearPendingSwitch()
                loadInternal()
            }
        }
    }

    fun confirmUserUnlocked(userId: UUID) {
        viewModelScope.launch {
            accountSecurityManager.switchUnlockedUser(userId)
            if (setupRepository.setCurrentUser(userId)) {
                eventsChannel.send(ProfilePickerEvent.NavigateToHome(userId))
            } else {
                accountSecurityManager.clearPendingSwitch()
                eventsChannel.send(ProfilePickerEvent.DismissUnlock)
                loadInternal()
            }
        }
    }

    fun switchServer(serverId: String) {
        if (serverId == _state.value.serverId) return
        latestRequestedServerId = serverId
        viewModelScope.launch {
            switchMutex.withLock {
                if (serverId != latestRequestedServerId) return@withLock
                if (!setupRepository.setCurrentServer(serverId)) return@withLock
                appPreferences.setValue(appPreferences.currentServer, serverId)
                if (serverId != latestRequestedServerId) return@withLock
                val users = database.getUsers(serverId)
                when {
                    users.isEmpty() -> {
                        eventsChannel.send(ProfilePickerEvent.NavigateToLogin(serverId))
                    }
                    users.size == 1 -> {
                        val singleUser = users.first()
                        if (singleUser.isLocked) {
                            eventsChannel.send(ProfilePickerEvent.RequireUnlock(singleUser))
                        } else {
                            accountSecurityManager.switchUnlockedUser(singleUser.id)
                            if (setupRepository.setCurrentUser(singleUser.id)) {
                                eventsChannel.send(ProfilePickerEvent.NavigateToHome(singleUser.id))
                            } else {
                                accountSecurityManager.clearPendingSwitch()
                                loadInternal()
                            }
                        }
                    }
                    else -> loadInternal()
                }
            }
        }
    }
}

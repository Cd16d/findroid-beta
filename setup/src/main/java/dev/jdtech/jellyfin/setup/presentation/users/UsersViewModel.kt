package dev.jdtech.jellyfin.setup.presentation.users

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.getProfileImageModel
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

@HiltViewModel
class UsersViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val repository: SetupRepository,
    private val database: ServerDatabaseDao,
    private val userAvatarStore: UserAvatarStore,
    private val appPreferences: AppPreferences,
    private val accountSecurityManager: AccountSecurityManager,
) : ViewModel() {
    private val _state = MutableStateFlow(UsersState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<UsersEvent>()
    val events = eventsChannel.receiveAsFlow()

    private var lastIncludePublicUsers = true
    private var hasLoaded = false
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            appPreferences
                .observe(appPreferences.currentServer)
                .drop(1)
                .distinctUntilChanged()
                .collect {
                    if (hasLoaded) {
                        loadUsers(lastIncludePublicUsers)
                    }
                }
        }
    }

    fun loadUsers(includePublicUsers: Boolean = true) {
        lastIncludePublicUsers = includePublicUsers
        hasLoaded = true
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val server = repository.getCurrentServer() ?: return@launch
            val users = repository.getUsers(server.id)
            val userIds = users.map { it.id }
            val baseUrl = repository.getBaseUrl()
            val hasMultipleServers = repository.getServers().size > 1
            val avatarModels = users.associate { u ->
                u.id to
                    (userAvatarStore.getLocalAvatarFile(u.id, u.primaryImageTag)
                        ?: if (baseUrl.isNotBlank()) u.getProfileImageModel(context, baseUrl)
                        else null)
            }

            _state.emit(
                UsersState(
                    users = users,
                    serverName = server.name,
                    baseUrl = baseUrl,
                    currentUserId = server.currentUserId,
                    hasMultipleServers = hasMultipleServers,
                    avatarModels = avatarModels,
                ),
            )

            if (includePublicUsers) {
                try {
                    val publicUsers =
                        repository.getPublicUsers(server.id).filterNot { userIds.contains(it.id) }
                    val publicAvatarModels = publicUsers.associate { u ->
                        u.id to
                            (userAvatarStore.getLocalAvatarFile(u.id, u.primaryImageTag)
                                ?: if (baseUrl.isNotBlank()) {
                                    u.getProfileImageModel(context, baseUrl)
                                } else null)
                    }
                    _state.emit(
                        _state.value.copy(
                            publicUsers = publicUsers,
                            avatarModels = _state.value.avatarModels + publicAvatarModels,
                        ),
                    )
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Delete user from database
     *
     * @param userId The id of the user
     */
    private fun deleteUser(userId: UUID) {
        viewModelScope.launch {
            repository.deleteUser(userId)
            loadUsers(lastIncludePublicUsers)
        }
    }

    private fun loginAsUser(userId: UUID) {
        viewModelScope.launch {
            val user = database.getUser(userId)
            if (user != null && user.isLocked) {
                eventsChannel.send(UsersEvent.RequireUnlock(user))
                return@launch
            }
            accountSecurityManager.switchUnlockedUser(userId)
            if (repository.setCurrentUser(userId)) {
                eventsChannel.send(UsersEvent.NavigateToHome)
            } else {
                accountSecurityManager.clearPendingSwitch()
                loadUsers(lastIncludePublicUsers)
            }
        }
    }

    fun confirmUserUnlocked(userId: UUID) {
        viewModelScope.launch {
            accountSecurityManager.switchUnlockedUser(userId)
            if (repository.setCurrentUser(userId)) {
                eventsChannel.send(UsersEvent.NavigateToHome)
            } else {
                accountSecurityManager.clearPendingSwitch()
                loadUsers(lastIncludePublicUsers)
            }
        }
    }

    fun onAction(action: UsersAction) {
        when (action) {
            is UsersAction.OnUserClick -> {
                loginAsUser(action.userId)
            }
            is UsersAction.OnDeleteUser -> {
                deleteUser(action.userId)
            }
            else -> Unit
        }
    }
}

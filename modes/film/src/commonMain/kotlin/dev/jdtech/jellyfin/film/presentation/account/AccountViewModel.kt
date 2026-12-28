package dev.jdtech.jellyfin.film.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jdtech.jellyfin.cache.HomeCacheStore
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.getProfileImageUrl
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.Downloader
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AccountViewModel(
    val repository: JellyfinRepository,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
    private val downloader: Downloader,
    private val userAvatarStore: UserAvatarStore,
    private val homeCacheStore: HomeCacheStore,
    private val serverConnectionManager: ServerConnectionMonitor,
    private val accountSecurityManager: AccountSecurityManager,
) : ViewModel() {

    private val _state = MutableStateFlow(AccountState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<AccountEvent>()
    val events = eventsChannel.receiveAsFlow()

    private var loadJob: Job? = null

    fun loadData() {
        Logger.i(TAG, "Loading data")
        loadJob?.cancel()
        loadJob =
            viewModelScope.launch(Dispatchers.Default) {
                appPreferences.getValue(appPreferences.currentServer)?.let { serverId ->
                    loadUser(serverId)
                    val baseUrl = repository.getBaseUrl()
                    if (!serverConnectionManager.state.value.isOffline && baseUrl.isNotBlank()) {
                        userAvatarStore.syncAllUsersForServer(serverId, baseUrl)
                        loadUser(serverId)
                    }
                }
            }
    }

    private suspend fun loadUser(serverId: String) {
        val user = database.getServerCurrentUser(serverId)
        val otherUsers = database.getUsers(serverId).filter { it.id != user?.id }

        val baseUrl = repository.getBaseUrl()

        val imageUrl = user?.let {
            userAvatarStore.getLocalAvatarPath(it.id, it.primaryImageTag)
                ?: it.getProfileImageUrl(baseUrl)
        }

        _state.update { current ->
            val next =
                current.copy(
                    user = user,
                    userImageUrl = imageUrl,
                    otherUsers = otherUsers,
                    baseUrl = baseUrl,
                )
            if (next == current) current else next
        }
    }

    private fun authorizeQuickConnect(code: String) {
        viewModelScope.launch {
            _state.update { it.copy(isQuickConnectLoading = true, quickConnectSuccess = null) }
            val success = repository.authorizeQuickConnect(code)
            _state.update { it.copy(isQuickConnectLoading = false, quickConnectSuccess = success) }
        }
    }

    private fun switchUser(userId: Uuid) {
        viewModelScope.launch {
            loadJob?.cancel()
            val serverId = appPreferences.getValue(appPreferences.currentServer)
            serverId?.let { homeCacheStore.setActiveKey(it, userId) }
            accountSecurityManager.switchUnlockedUser(userId)
            repository.setCurrentUser(userId)
            serverId?.let { loadUser(it) }
            eventsChannel.send(AccountEvent.UserSwitched)

            // Refresh metadata/avatar after firing the navigation event so switching closes the
            // menu without waiting for network I/O.
            val baseUrl = repository.getBaseUrl()
            val imageTag = runCatching { repository.refreshUser(userId) }.getOrNull()
            val updatedUser = database.getUser(userId)
            if (baseUrl.isNotBlank()) {
                runCatching {
                    userAvatarStore.ensureUserAvatarPath(
                        userId = userId,
                        baseUrl = baseUrl,
                        serverTag = imageTag ?: updatedUser?.primaryImageTag,
                        accessToken = updatedUser?.accessToken,
                    )
                }
            } else {
                downloader.downloadUserImage(userId, imageTag)
            }
            serverId?.let { loadUser(it) }
        }
    }

    fun onAction(action: AccountAction) {
        when (action) {
            is AccountAction.OnQuickConnectSubmit -> authorizeQuickConnect(action.code)
            AccountAction.ClearQuickConnectStatus ->
                _state.update { it.copy(quickConnectSuccess = null) }
            is AccountAction.SwitchUser -> switchUser(action.userId)
            AccountAction.ToggleAccountList ->
                _state.update { it.copy(isAccountListExpanded = !it.isAccountListExpanded) }
        }
    }

    private companion object {
        const val TAG = "AccountViewModel"
    }
}

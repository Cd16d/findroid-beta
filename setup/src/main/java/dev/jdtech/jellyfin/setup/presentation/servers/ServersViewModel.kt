package dev.jdtech.jellyfin.setup.presentation.servers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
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

@HiltViewModel
class ServersViewModel
@Inject
constructor(private val repository: SetupRepository, private val appPreferences: AppPreferences) :
    ViewModel() {
    private val _state = MutableStateFlow(ServersState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<ServersEvent>()
    val events = eventsChannel.receiveAsFlow()

    private val switchMutex = Mutex()
    @Volatile private var latestRequestedServerId: String? = null

    fun loadServers() {
        viewModelScope.launch {
            val servers = repository.getServers()
            _state.emit(ServersState(servers = servers))
        }
    }

    private fun setCurrentServer(serverId: String) {
        latestRequestedServerId = serverId
        viewModelScope.launch {
            switchMutex.withLock {
                if (serverId != latestRequestedServerId) return@withLock
                if (!repository.setCurrentServer(serverId)) return@withLock
                appPreferences.setValue(appPreferences.currentServer, serverId)
                if (serverId != latestRequestedServerId) return@withLock
                val server = repository.getCurrentServer()
                val users = repository.getUsers(serverId)
                when {
                    users.size == 1 -> {
                        if (server?.currentUserId != users.first().id) {
                            repository.setCurrentUser(users.first().id)
                        }
                        eventsChannel.send(ServersEvent.ServerActivated)
                    }
                    users.size > 1 &&
                        !appPreferences.getValue(appPreferences.showProfilePickerOnStartup) &&
                        server?.currentUserId != null -> {
                        eventsChannel.send(ServersEvent.ServerActivated)
                    }
                    else -> {
                        eventsChannel.send(ServersEvent.ServerChanged)
                    }
                }
            }
        }
    }

    private fun setCurrentAddress(addressId: UUID) {
        viewModelScope.launch {
            repository.setCurrentAddress(addressId)

            eventsChannel.send(ServersEvent.AddressChanged)
        }
    }

    private fun deleteServer(serverId: String) {
        viewModelScope.launch {
            repository.deleteServer(serverId)
            loadServers()
        }
    }

    fun onAction(action: ServersAction) {
        when (action) {
            is ServersAction.OnServerClick -> {
                setCurrentServer(action.serverId)
            }
            is ServersAction.OnAddressClick -> {
                setCurrentAddress(action.addressId)
            }
            is ServersAction.DeleteServer -> {
                deleteServer(action.serverId)
            }
            else -> Unit
        }
    }
}

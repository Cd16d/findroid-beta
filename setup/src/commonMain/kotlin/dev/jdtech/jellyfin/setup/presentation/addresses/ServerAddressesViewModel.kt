package dev.jdtech.jellyfin.setup.presentation.addresses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.ServerAddress
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ServerAddressesViewModel(
    private val database: ServerDatabaseDao,
    private val setupRepository: SetupRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ServerAddressesState())
    val state = _state.asStateFlow()

    private var currentServerId: String = ""

    fun loadAddresses(serverId: String) {
        currentServerId = serverId
        viewModelScope.launch {
            try {
                val serverWithAddresses = database.getServerWithAddresses(serverId)
                _state.emit(ServerAddressesState(addresses = serverWithAddresses.addresses))
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to load server addresses", e)
            }
        }
    }

    fun deleteAddress(addressId: Uuid) {
        viewModelScope.launch(Dispatchers.Default) {
            val currentAddress = database.getServerCurrentAddress(currentServerId)
            if (addressId == currentAddress?.id) {
                Logger.e(TAG, "You cannot delete the current address")
                return@launch
            }
            database.deleteServerAddress(addressId)
            loadAddresses(currentServerId)
        }
    }

    fun addAddress(address: String) {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val serverId = setupRepository.verifyServerId(address)
                if (serverId != currentServerId) {
                    return@launch
                }
                val serverAddress = ServerAddress(Uuid.random(), currentServerId, address)
                database.insertServerAddress(serverAddress)
                loadAddresses(currentServerId)
            } catch (e: Exception) {
                Logger.e(TAG, "Failed to add server address", e)
            }
        }
    }

    fun onAction(action: ServerAddressesAction) {
        when (action) {
            is ServerAddressesAction.AddAddress -> addAddress(action.address)
            is ServerAddressesAction.DeleteAddress -> deleteAddress(action.addressId)
            else -> Unit
        }
    }

    private companion object {
        const val TAG = "ServerAddressesVM"
    }
}

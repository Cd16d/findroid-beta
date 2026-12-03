package dev.jdtech.jellyfin.presentation.account

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.jellyfin.account.InvalidCurrentPasswordException
import dev.jdtech.jellyfin.account.UserAccountRepository
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.models.AccountLockType
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageModel
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.presentation.account.security.BiometricAvailability
import dev.jdtech.jellyfin.presentation.account.security.BiometricHelper
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountManagementState(
    val user: User? = null,
    val serverName: String = "",
    val avatarModel: Any? = null,
    val hasProfilePhoto: Boolean = false,
    val isOffline: Boolean = false,
    val isBusyPhoto: Boolean = false,
    val passwordStep: Int = 1,
    val isUpdatingPassword: Boolean = false,
    val passwordError: Int? = null,
    val biometricAvailability: BiometricAvailability = BiometricAvailability.UNAVAILABLE,
)

sealed interface AccountManagementEvent {
    data class ShowMessage(val messageResId: Int) : AccountManagementEvent

    data object PasswordUpdated : AccountManagementEvent

    data object SignedOutBack : AccountManagementEvent
}

@HiltViewModel
class AccountManagementViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: ServerDatabaseDao,
    private val userAccountRepository: UserAccountRepository,
    private val accountSecurityManager: AccountSecurityManager,
    private val setupRepository: SetupRepository,
    private val userAvatarStore: UserAvatarStore,
    private val appPreferences: AppPreferences,
    private val serverConnectionManager: ServerConnectionManager,
) : ViewModel() {
    private val _state = MutableStateFlow(AccountManagementState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<AccountManagementEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private var observeJob: Job? = null
    private var loadedUserId: UUID? = null
    private var verifiedCurrentPassword: String? = null

    init {
        viewModelScope.launch {
            serverConnectionManager.state.collect { connState ->
                _state.update { it.copy(isOffline = connState.isOffline) }
            }
        }
    }

    fun load(userId: UUID) {
        if (loadedUserId == userId && observeJob?.isActive == true) return
        loadedUserId = userId

        val biometricAvailability = BiometricHelper.checkAvailability(context)
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            database.observeUser(userId).collect { user ->
                if (user == null) {
                    _state.update { it.copy(user = null) }
                    return@collect
                }
                val server = database.getServer(user.serverId)
                val activeServerId = appPreferences.getValue(appPreferences.currentServer)
                val baseUrl =
                    if (user.serverId == activeServerId) {
                        setupRepository.getBaseUrl().ifBlank {
                            database.getServerCurrentAddress(user.serverId)?.address.orEmpty()
                        }
                    } else {
                        database.getServerCurrentAddress(user.serverId)?.address
                            ?: database
                                .getServerAddressesOrdered(user.serverId)
                                .firstOrNull()
                                ?.address
                            ?: ""
                    }
                val localFile = userAvatarStore.getLocalAvatarFile(user.id, user.primaryImageTag)
                val avatarModel =
                    localFile
                        ?: if (baseUrl.isNotBlank()) user.getProfileImageModel(context, baseUrl)
                        else null

                _state.update { current ->
                    current.copy(
                        user = user,
                        serverName = server?.name.orEmpty(),
                        avatarModel = avatarModel,
                        hasProfilePhoto =
                            !user.primaryImageTag.isNullOrBlank() || localFile != null,
                        isOffline = serverConnectionManager.state.value.isOffline,
                        biometricAvailability = biometricAvailability,
                    )
                }
            }
        }
    }

    fun suppressNextBackgroundLock() {
        accountSecurityManager.suppressNextBackgroundLock()
    }

    fun uploadAvatar(jpegBytes: ByteArray) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            _state.update { it.copy(isBusyPhoto = true) }
            userAccountRepository
                .uploadUserAvatar(userId, jpegBytes)
                .onSuccess {
                    _state.update { it.copy(isBusyPhoto = false) }
                    eventsChannel.send(
                        AccountManagementEvent.ShowMessage(CoreR.string.photo_updated),
                    )
                }
                .onFailure {
                    _state.update { it.copy(isBusyPhoto = false) }
                    eventsChannel.send(
                        AccountManagementEvent.ShowMessage(CoreR.string.photo_update_failed),
                    )
                }
        }
    }

    fun deleteAvatar() {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            _state.update { it.copy(isBusyPhoto = true) }
            userAccountRepository
                .deleteUserAvatar(userId)
                .onSuccess {
                    _state.update { it.copy(isBusyPhoto = false) }
                    eventsChannel.send(
                        AccountManagementEvent.ShowMessage(CoreR.string.photo_removed),
                    )
                }
                .onFailure {
                    _state.update { it.copy(isBusyPhoto = false) }
                    eventsChannel.send(
                        AccountManagementEvent.ShowMessage(CoreR.string.photo_update_failed),
                    )
                }
        }
    }

    fun setPin(pin: String) {
        val user = _state.value.user ?: return
        viewModelScope.launch {
            accountSecurityManager.setLock(
                userId = user.id,
                lockType = AccountLockType.PIN,
                rawSecret = pin,
                biometricEnabled = user.biometricEnabled,
            )
        }
    }

    fun disablePin() {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch { accountSecurityManager.clearLock(userId) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch { accountSecurityManager.setBiometricEnabled(userId, enabled) }
    }

    fun setLockTimeout(timeout: AccountLockTimeout) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch { accountSecurityManager.setLockTimeout(userId, timeout) }
    }

    fun clearPasswordError() {
        _state.update { it.copy(passwordError = null) }
    }

    fun resetPasswordFlow() {
        verifiedCurrentPassword = null
        _state.update {
            it.copy(passwordStep = 1, isUpdatingPassword = false, passwordError = null)
        }
    }

    fun verifyCurrentPassword(currentPassword: String) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            _state.update { it.copy(isUpdatingPassword = true, passwordError = null) }
            userAccountRepository
                .verifyJellyfinPassword(userId, currentPassword)
                .onSuccess { valid ->
                    if (valid) {
                        verifiedCurrentPassword = currentPassword
                        _state.update {
                            it.copy(
                                passwordStep = 2,
                                isUpdatingPassword = false,
                                passwordError = null,
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                isUpdatingPassword = false,
                                passwordError = CoreR.string.password_incorrect_current_error,
                            )
                        }
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(
                            isUpdatingPassword = false,
                            passwordError = CoreR.string.password_verification_failed,
                        )
                    }
                }
        }
    }

    fun changePassword(newPassword: String, confirmPassword: String) {
        val userId = _state.value.user?.id ?: return
        val currentPassword = verifiedCurrentPassword
        if (currentPassword == null) {
            resetPasswordFlow()
            return
        }
        if (newPassword.isBlank()) {
            _state.update { it.copy(passwordError = CoreR.string.password_empty_error) }
            return
        }
        if (newPassword != confirmPassword) {
            _state.update { it.copy(passwordError = CoreR.string.password_mismatch_error) }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isUpdatingPassword = true, passwordError = null) }
            userAccountRepository
                .updateUserPassword(userId, currentPassword, newPassword)
                .onSuccess {
                    verifiedCurrentPassword = null
                    _state.update {
                        it.copy(
                            passwordStep = 1,
                            isUpdatingPassword = false,
                            passwordError = null,
                        )
                    }
                    eventsChannel.send(AccountManagementEvent.PasswordUpdated)
                    eventsChannel.send(
                        AccountManagementEvent.ShowMessage(CoreR.string.password_updated),
                    )
                }
                .onFailure { error ->
                    val errRes =
                        if (error is InvalidCurrentPasswordException) {
                            verifiedCurrentPassword = null
                            _state.update { it.copy(passwordStep = 1) }
                            CoreR.string.password_incorrect_current_error
                        } else {
                            CoreR.string.password_update_failed
                        }
                    _state.update { it.copy(isUpdatingPassword = false, passwordError = errRes) }
                }
        }
    }

    fun signOutFromDevice() {
        val user = _state.value.user ?: return
        viewModelScope.launch {
            val activeServerId = appPreferences.getValue(appPreferences.currentServer)
            val activeUserId = activeServerId?.let { database.getServer(it)?.currentUserId }
            setupRepository.deleteUser(user.id)
            if (accountSecurityManager.isUserUnlocked(user.id)) {
                accountSecurityManager.lockSession()
            }
            if (user.id != activeUserId) {
                eventsChannel.send(AccountManagementEvent.SignedOutBack)
            }
        }
    }
}

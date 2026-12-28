package dev.jdtech.jellyfin.desktop.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jdtech.jellyfin.account.InvalidCurrentPasswordException
import dev.jdtech.jellyfin.account.UserAccountRepository
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.models.AccountLockType
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageUrl
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.security.UnlockVerifyResult
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import kotlin.uuid.Uuid
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class UnlockPasswordError {
    WRONG_PASSWORD,
    NETWORK_ERROR,
}

data class DesktopAccountUnlockState(
    val user: User? = null,
    val avatarModel: Any? = null,
    val enteredPin: String = "",
    val attemptsRemaining: Int? = null,
    val lockoutRemainingSeconds: Int = 0,
    val showForgotPin: Boolean = false,
    val errorTrigger: Int = 0,
    val isOffline: Boolean = false,
    val isForgotDialogOpen: Boolean = false,
    val isVerifyingPassword: Boolean = false,
    val passwordError: UnlockPasswordError? = null,
    val isBiometricAvailable: Boolean = false,
    val isBiometricInProgress: Boolean = false,
    val biometricError: Boolean = false,
)

sealed interface DesktopAccountUnlockEvent {
    data class Unlocked(val userId: Uuid) : DesktopAccountUnlockEvent

    data class AccountRemoved(val userId: Uuid) : DesktopAccountUnlockEvent
}

/**
 * Desktop counterpart of Android's `AccountUnlockViewModel` without Android `Context` dependencies.
 * Drives PIN challenge entry, progressive 5-attempt lockout countdowns, forgotten-PIN recovery via
 * Jellyfin password verification, and account removal.
 */
class DesktopAccountUnlockViewModel(
    private val database: ServerDatabaseDao,
    private val accountSecurityManager: AccountSecurityManager,
    private val userAccountRepository: UserAccountRepository,
    private val setupRepository: SetupRepository,
    private val userAvatarStore: UserAvatarStore,
    private val serverConnectionManager: ServerConnectionMonitor,
    private val biometricAvailabilityProvider: suspend () -> Boolean = {
        DesktopBiometricAuthenticator.isAvailable()
    },
    private val biometricAuthenticator: suspend (String) -> BiometricVerifyResult = {
        DesktopBiometricAuthenticator.authenticate(it)
    },
) : ViewModel() {
    internal var clock: () -> Long = { System.currentTimeMillis() }

    private val _state = MutableStateFlow(DesktopAccountUnlockState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<DesktopAccountUnlockEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private var userJob: Job? = null
    private var countdownJob: Job? = null
    private var biometricCheckJob: Job? = null
    private var biometricJob: Job? = null
    private var initializedUserId: Uuid? = null

    init {
        viewModelScope.launch {
            serverConnectionManager.state.collect { connState ->
                _state.update { it.copy(isOffline = connState.isOffline) }
            }
        }
    }

    fun reset() {
        userJob?.cancel()
        userJob = null
        countdownJob?.cancel()
        countdownJob = null
        biometricCheckJob?.cancel()
        biometricCheckJob = null
        biometricJob?.cancel()
        biometricJob = null
        initializedUserId = null
        _state.value =
            DesktopAccountUnlockState(isOffline = serverConnectionManager.state.value.isOffline)
    }

    fun initialize(user: User) {
        if (initializedUserId == user.id && _state.value.user != null) return
        initializedUserId = user.id

        val now = clock()
        val isLockedOut = user.lockoutUntilEpochMs > now
        val baseUrl = setupRepository.getBaseUrl()
        val avatar =
            userAvatarStore.getLocalAvatarPath(user.id, user.primaryImageTag)
                ?: if (baseUrl.isNotBlank()) user.getProfileImageUrl(baseUrl, sizePx = 224)
                else null

        _state.value =
            DesktopAccountUnlockState(
                user = user,
                avatarModel = avatar,
                enteredPin = "",
                attemptsRemaining = null,
                lockoutRemainingSeconds =
                    if (isLockedOut) ((user.lockoutUntilEpochMs - now + 999L) / 1000L).toInt()
                    else 0,
                showForgotPin = user.failedUnlockAttempts >= 1,
                isOffline = serverConnectionManager.state.value.isOffline,
            )

        if (isLockedOut) {
            startCountdown(user.lockoutUntilEpochMs)
        }

        biometricCheckJob?.cancel()
        biometricCheckJob =
            if (user.biometricEnabled) {
                viewModelScope.launch {
                    val available = biometricAvailabilityProvider()
                    if (initializedUserId == user.id) {
                        _state.update { it.copy(isBiometricAvailable = available) }
                    }
                }
            } else {
                null
            }

        userJob?.cancel()
        userJob = viewModelScope.launch {
            database.observeUser(user.id).collect { latest ->
                if (latest != null) {
                    _state.update {
                        it.copy(
                            user = latest,
                            showForgotPin = latest.failedUnlockAttempts >= 1,
                        )
                    }
                    if (latest.lockoutUntilEpochMs > clock()) {
                        startCountdown(latest.lockoutUntilEpochMs)
                    }
                }
            }
        }
    }

    fun triggerBiometricUnlock(reason: String) {
        val current = _state.value
        val user = current.user ?: return
        if (current.isBiometricInProgress || current.lockoutRemainingSeconds > 0) return
        if (!user.biometricEnabled) return
        val userId = user.id

        biometricJob?.cancel()
        biometricJob = viewModelScope.launch {
            _state.update { it.copy(isBiometricInProgress = true, biometricError = false) }
            try {
                // Prevent the Windows Security dialog stealing focus from re-locking the session.
                accountSecurityManager.suppressNextBackgroundLock()
                val result = biometricAuthenticator(reason)
                if (initializedUserId != userId) return@launch
                when (result) {
                    BiometricVerifyResult.VERIFIED -> {
                        Logger.i(TAG, "Windows Hello unlock succeeded for user=$userId")
                        accountSecurityManager.onBiometricVerified(userId)
                        _state.update {
                            it.copy(
                                enteredPin = "",
                                attemptsRemaining = null,
                                lockoutRemainingSeconds = 0,
                                biometricError = false,
                            )
                        }
                        eventsChannel.send(DesktopAccountUnlockEvent.Unlocked(userId))
                    }
                    BiometricVerifyResult.CANCELED -> Unit
                    BiometricVerifyResult.NOT_AVAILABLE -> {
                        _state.update { it.copy(isBiometricAvailable = false) }
                    }
                    BiometricVerifyResult.FAILED -> {
                        _state.update { it.copy(biometricError = true) }
                    }
                }
            } finally {
                _state.update { it.copy(isBiometricInProgress = false) }
            }
        }
    }

    fun onDigitPressed(digit: Int) {
        if (digit !in 0..9) return
        val current = _state.value
        if (current.lockoutRemainingSeconds > 0 || current.enteredPin.length >= PIN_LENGTH) return
        val nextPin = current.enteredPin + digit.toString()
        _state.update { it.copy(enteredPin = nextPin, biometricError = false) }
        if (nextPin.length == PIN_LENGTH) {
            submitPin(nextPin)
        }
    }

    fun onBackspace() {
        _state.update { state ->
            if (state.enteredPin.isEmpty()) state
            else state.copy(enteredPin = state.enteredPin.dropLast(1))
        }
    }

    fun onClearPin() {
        _state.update { it.copy(enteredPin = "") }
    }

    private fun submitPin(pin: String) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            when (val result = accountSecurityManager.verifySecret(userId, pin)) {
                is UnlockVerifyResult.Success -> {
                    Logger.i(TAG, "PIN unlock succeeded for user=$userId")
                    _state.update {
                        it.copy(
                            enteredPin = "",
                            attemptsRemaining = null,
                            lockoutRemainingSeconds = 0,
                            biometricError = false,
                        )
                    }
                    eventsChannel.send(DesktopAccountUnlockEvent.Unlocked(userId))
                }
                is UnlockVerifyResult.WrongSecret -> {
                    Logger.d(
                        TAG,
                        "Incorrect PIN entered for user=$userId (remaining=${result.attemptsRemaining})",
                    )
                    _state.update {
                        it.copy(
                            enteredPin = "",
                            attemptsRemaining = result.attemptsRemaining,
                            showForgotPin = true,
                            errorTrigger = it.errorTrigger + 1,
                        )
                    }
                }
                is UnlockVerifyResult.LockedOut -> {
                    Logger.w(TAG, "Account temporarily locked out for user=$userId")
                    _state.update {
                        it.copy(
                            enteredPin = "",
                            attemptsRemaining = null,
                            showForgotPin = true,
                            errorTrigger = it.errorTrigger + 1,
                        )
                    }
                    startCountdown(result.lockoutUntilEpochMs)
                }
            }
        }
    }

    fun openForgotDialog() {
        _state.update {
            it.copy(isForgotDialogOpen = true, passwordError = null, isVerifyingPassword = false)
        }
    }

    fun closeForgotDialog() {
        _state.update {
            it.copy(isForgotDialogOpen = false, passwordError = null, isVerifyingPassword = false)
        }
    }

    fun verifyJellyfinPasswordAndUnlock(password: String) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            _state.update { it.copy(isVerifyingPassword = true, passwordError = null) }
            userAccountRepository
                .verifyJellyfinPassword(userId, password)
                .onSuccess { valid ->
                    if (valid) {
                        Logger.i(TAG, "Cleared PIN lock via password recovery for user=$userId")
                        accountSecurityManager.clearLock(userId)
                        _state.update {
                            it.copy(isVerifyingPassword = false, isForgotDialogOpen = false)
                        }
                        eventsChannel.send(DesktopAccountUnlockEvent.Unlocked(userId))
                    } else {
                        Logger.d(TAG, "Password recovery rejected for user=$userId")
                        _state.update {
                            it.copy(
                                isVerifyingPassword = false,
                                passwordError = UnlockPasswordError.WRONG_PASSWORD,
                            )
                        }
                    }
                }
                .onFailure { err ->
                    Logger.w(TAG, "Password recovery network failure for user=$userId", err)
                    _state.update {
                        it.copy(
                            isVerifyingPassword = false,
                            passwordError = UnlockPasswordError.NETWORK_ERROR,
                        )
                    }
                }
        }
    }

    fun removeAccountFromDevice() {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            Logger.i(TAG, "Removing locked account from device: user=$userId")
            setupRepository.deleteUser(userId)
            if (accountSecurityManager.isUserUnlocked(userId)) {
                accountSecurityManager.lockSession()
            }
            _state.update { it.copy(isForgotDialogOpen = false) }
            eventsChannel.send(DesktopAccountUnlockEvent.AccountRemoved(userId))
        }
    }

    private fun startCountdown(lockoutUntilEpochMs: Long) {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (true) {
                val remainingMs = lockoutUntilEpochMs - clock()
                if (remainingMs <= 0L) {
                    _state.update { it.copy(lockoutRemainingSeconds = 0) }
                    break
                }
                _state.update {
                    it.copy(lockoutRemainingSeconds = ((remainingMs + 999L) / 1000L).toInt())
                }
                delay(500L)
            }
        }
    }

    companion object {
        private const val TAG = "DesktopAccountUnlock"
        const val PIN_LENGTH = 4
    }
}

enum class AccountPasswordError {
    INCORRECT_CURRENT,
    VERIFICATION_FAILED,
    EMPTY,
    MISMATCH,
    UPDATE_FAILED,
}

enum class AccountMessageKey {
    PHOTO_UPDATED,
    PHOTO_REMOVED,
    PHOTO_UPDATE_FAILED,
    PASSWORD_UPDATED,
}

data class DesktopAccountManagementState(
    val user: User? = null,
    val serverName: String = "",
    val avatarModel: Any? = null,
    val hasProfilePhoto: Boolean = false,
    val isOffline: Boolean = false,
    val isBusyPhoto: Boolean = false,
    val passwordStep: Int = 1,
    val isUpdatingPassword: Boolean = false,
    val passwordError: AccountPasswordError? = null,
    val isBiometricAvailable: Boolean = false,
    val isVerifyingBiometric: Boolean = false,
)

sealed interface DesktopAccountManagementEvent {
    data class ShowMessage(val key: AccountMessageKey) : DesktopAccountManagementEvent

    data object PasswordUpdated : DesktopAccountManagementEvent

    data object SignedOutBack : DesktopAccountManagementEvent
}

/**
 * Desktop counterpart of Android's `AccountManagementViewModel` without Android `Context`
 * dependencies. Handles profile photo upload/deletion, Jellyfin password changes, local PIN lock
 * configuration, auto-lock timeout, and signing out from the current device.
 */
class DesktopAccountManagementViewModel(
    private val database: ServerDatabaseDao,
    private val userAccountRepository: UserAccountRepository,
    private val accountSecurityManager: AccountSecurityManager,
    private val setupRepository: SetupRepository,
    private val userAvatarStore: UserAvatarStore,
    private val appPreferences: AppPreferences,
    private val serverConnectionManager: ServerConnectionMonitor,
    private val biometricAvailabilityProvider: suspend () -> Boolean = {
        DesktopBiometricAuthenticator.isAvailable()
    },
    private val biometricAuthenticator: suspend (String) -> BiometricVerifyResult = {
        DesktopBiometricAuthenticator.authenticate(it)
    },
) : ViewModel() {
    private val _state = MutableStateFlow(DesktopAccountManagementState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<DesktopAccountManagementEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private var observeJob: Job? = null
    private var loadedUserId: Uuid? = null
    private var verifiedCurrentPassword: String? = null

    init {
        viewModelScope.launch {
            serverConnectionManager.state.collect { connState ->
                _state.update { it.copy(isOffline = connState.isOffline) }
            }
        }
    }

    fun load(userId: Uuid) {
        if (loadedUserId == userId && observeJob?.isActive == true) return
        loadedUserId = userId

        viewModelScope.launch {
            val available = biometricAvailabilityProvider()
            if (loadedUserId == userId) {
                _state.update { it.copy(isBiometricAvailable = available) }
            }
        }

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
                val localPath = userAvatarStore.getLocalAvatarPath(user.id, user.primaryImageTag)
                val avatarModel =
                    localPath
                        ?: if (baseUrl.isNotBlank()) user.getProfileImageUrl(baseUrl, sizePx = 224)
                        else null

                _state.update { current ->
                    current.copy(
                        user = user,
                        serverName = server?.name.orEmpty(),
                        avatarModel = avatarModel,
                        hasProfilePhoto =
                            !user.primaryImageTag.isNullOrBlank() || localPath != null,
                        isOffline = serverConnectionManager.state.value.isOffline,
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
                    Logger.i(TAG, "Updated profile photo for user=$userId")
                    _state.update { it.copy(isBusyPhoto = false) }
                    eventsChannel.send(
                        DesktopAccountManagementEvent.ShowMessage(AccountMessageKey.PHOTO_UPDATED),
                    )
                }
                .onFailure { err ->
                    Logger.w(TAG, "Failed to upload profile photo for user=$userId", err)
                    _state.update { it.copy(isBusyPhoto = false) }
                    eventsChannel.send(
                        DesktopAccountManagementEvent.ShowMessage(
                            AccountMessageKey.PHOTO_UPDATE_FAILED,
                        ),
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
                    Logger.i(TAG, "Removed profile photo for user=$userId")
                    _state.update { it.copy(isBusyPhoto = false) }
                    eventsChannel.send(
                        DesktopAccountManagementEvent.ShowMessage(AccountMessageKey.PHOTO_REMOVED),
                    )
                }
                .onFailure { err ->
                    Logger.w(TAG, "Failed to remove profile photo for user=$userId", err)
                    _state.update { it.copy(isBusyPhoto = false) }
                    eventsChannel.send(
                        DesktopAccountManagementEvent.ShowMessage(
                            AccountMessageKey.PHOTO_UPDATE_FAILED,
                        ),
                    )
                }
        }
    }

    fun setPin(pin: String) {
        val user = _state.value.user ?: return
        viewModelScope.launch {
            Logger.i(TAG, "Updating account PIN lock for user=${user.id}")
            accountSecurityManager.setLock(
                userId = user.id,
                lockType = AccountLockType.PIN,
                rawSecret = pin,
                biometricEnabled = false,
            )
        }
    }

    fun disablePin() {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            Logger.i(TAG, "Clearing account PIN lock for user=$userId")
            accountSecurityManager.clearLock(userId)
        }
    }

    fun setLockTimeout(timeout: AccountLockTimeout) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            Logger.d(TAG, "Setting lock timeout=${timeout.name} for user=$userId")
            accountSecurityManager.setLockTimeout(userId, timeout)
        }
    }

    fun setBiometricEnabled(enabled: Boolean, confirmPrompt: String) {
        val user = _state.value.user ?: return
        if (!enabled) {
            viewModelScope.launch {
                Logger.i(TAG, "Disabling Windows Hello unlock for user=${user.id}")
                accountSecurityManager.setBiometricEnabled(user.id, false)
            }
            return
        }
        if (!user.isLocked || _state.value.isVerifyingBiometric) return
        viewModelScope.launch {
            _state.update { it.copy(isVerifyingBiometric = true) }
            try {
                // Prevent the Windows Security dialog stealing focus from re-locking the session.
                accountSecurityManager.suppressNextBackgroundLock()
                when (biometricAuthenticator(confirmPrompt)) {
                    BiometricVerifyResult.VERIFIED -> {
                        Logger.i(TAG, "Enabled Windows Hello unlock for user=${user.id}")
                        accountSecurityManager.setBiometricEnabled(user.id, true)
                    }
                    BiometricVerifyResult.NOT_AVAILABLE -> {
                        _state.update { it.copy(isBiometricAvailable = false) }
                    }
                    BiometricVerifyResult.CANCELED,
                    BiometricVerifyResult.FAILED -> Unit
                }
            } finally {
                _state.update { it.copy(isVerifyingBiometric = false) }
            }
        }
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
                                passwordError = AccountPasswordError.INCORRECT_CURRENT,
                            )
                        }
                    }
                }
                .onFailure { err ->
                    Logger.w(TAG, "Failed to verify current password for user=$userId", err)
                    _state.update {
                        it.copy(
                            isUpdatingPassword = false,
                            passwordError = AccountPasswordError.VERIFICATION_FAILED,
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
            _state.update { it.copy(passwordError = AccountPasswordError.EMPTY) }
            return
        }
        if (newPassword != confirmPassword) {
            _state.update { it.copy(passwordError = AccountPasswordError.MISMATCH) }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isUpdatingPassword = true, passwordError = null) }
            userAccountRepository
                .updateUserPassword(userId, currentPassword, newPassword)
                .onSuccess {
                    Logger.i(TAG, "Updated Jellyfin password for user=$userId")
                    verifiedCurrentPassword = null
                    _state.update {
                        it.copy(
                            passwordStep = 1,
                            isUpdatingPassword = false,
                            passwordError = null,
                        )
                    }
                    eventsChannel.send(DesktopAccountManagementEvent.PasswordUpdated)
                    eventsChannel.send(
                        DesktopAccountManagementEvent.ShowMessage(
                            AccountMessageKey.PASSWORD_UPDATED,
                        ),
                    )
                }
                .onFailure { error ->
                    Logger.w(TAG, "Failed to update Jellyfin password for user=$userId", error)
                    val err =
                        if (error is InvalidCurrentPasswordException) {
                            verifiedCurrentPassword = null
                            _state.update { it.copy(passwordStep = 1) }
                            AccountPasswordError.INCORRECT_CURRENT
                        } else {
                            AccountPasswordError.UPDATE_FAILED
                        }
                    _state.update { it.copy(isUpdatingPassword = false, passwordError = err) }
                }
        }
    }

    fun signOutFromDevice() {
        val user = _state.value.user ?: return
        viewModelScope.launch {
            Logger.i(TAG, "Signing out account from device: user=${user.id}")
            val activeServerId = appPreferences.getValue(appPreferences.currentServer)
            val activeUserId = activeServerId?.let { database.getServer(it)?.currentUserId }
            setupRepository.deleteUser(user.id)
            if (accountSecurityManager.isUserUnlocked(user.id)) {
                accountSecurityManager.lockSession()
            }
            if (user.id != activeUserId) {
                eventsChannel.send(DesktopAccountManagementEvent.SignedOutBack)
            }
        }
    }

    private companion object {
        const val TAG = "DesktopAccountMgmt"
    }
}

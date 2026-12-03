package dev.jdtech.jellyfin.presentation.account.security

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.jellyfin.account.UserAccountRepository
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageModel
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.security.UnlockVerifyResult
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUnlockState(
    val user: User? = null,
    val avatarModel: Any? = null,
    val enteredPin: String = "",
    val showBiometricBackdrop: Boolean = false,
    val biometricAvailable: Boolean = false,
    val attemptsRemaining: Int? = null,
    val lockoutRemainingSeconds: Int = 0,
    val showForgotPin: Boolean = false,
    val errorTrigger: Int = 0,
    val isOffline: Boolean = false,
    val isForgotDialogOpen: Boolean = false,
    val isVerifyingPassword: Boolean = false,
    val passwordError: String? = null,
    val shouldPromptBiometricOnStart: Boolean = false,
)

sealed interface AccountUnlockEvent {
    data class Unlocked(val userId: UUID) : AccountUnlockEvent

    data class AccountRemoved(val userId: UUID) : AccountUnlockEvent
}

@HiltViewModel
class AccountUnlockViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: ServerDatabaseDao,
    private val accountSecurityManager: AccountSecurityManager,
    private val userAccountRepository: UserAccountRepository,
    private val setupRepository: SetupRepository,
    private val userAvatarStore: UserAvatarStore,
    private val serverConnectionManager: ServerConnectionManager,
) : ViewModel() {
    private val _state = MutableStateFlow(AccountUnlockState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<AccountUnlockEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    private var userJob: Job? = null
    private var countdownJob: Job? = null
    private var initializedUserId: UUID? = null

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
        initializedUserId = null
        _state.value = AccountUnlockState(isOffline = serverConnectionManager.state.value.isOffline)
    }

    fun initialize(
        user: User,
        biometricAvailable: Boolean,
        allowBiometricBackdrop: Boolean = true,
    ) {
        if (initializedUserId == user.id && _state.value.user != null) return
        initializedUserId = user.id

        val canUseBiometric = allowBiometricBackdrop && user.biometricEnabled && biometricAvailable
        val now = System.currentTimeMillis()
        val isLockedOut = user.lockoutUntilEpochMs > now

        val baseUrl = setupRepository.getBaseUrl()
        val avatar =
            userAvatarStore.getLocalAvatarFile(user.id, user.primaryImageTag)
                ?: if (baseUrl.isNotBlank()) user.getProfileImageModel(context, baseUrl) else null

        _state.value =
            AccountUnlockState(
                user = user,
                avatarModel = avatar,
                enteredPin = "",
                showBiometricBackdrop = canUseBiometric && !isLockedOut,
                biometricAvailable = canUseBiometric,
                attemptsRemaining = null,
                lockoutRemainingSeconds =
                    if (isLockedOut) ((user.lockoutUntilEpochMs - now + 999L) / 1000L).toInt()
                    else 0,
                showForgotPin = user.failedUnlockAttempts >= 1,
                isOffline = serverConnectionManager.state.value.isOffline,
                shouldPromptBiometricOnStart = canUseBiometric && !isLockedOut,
            )

        if (isLockedOut) {
            startCountdown(user.lockoutUntilEpochMs)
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
                    if (latest.lockoutUntilEpochMs > System.currentTimeMillis()) {
                        startCountdown(latest.lockoutUntilEpochMs)
                    }
                }
            }
        }
    }

    fun consumeBiometricAutoPrompt() {
        _state.update { it.copy(shouldPromptBiometricOnStart = false) }
    }

    fun switchToPinMode() {
        _state.update {
            it.copy(showBiometricBackdrop = false, shouldPromptBiometricOnStart = false)
        }
    }

    fun onDigitPressed(digit: Int) {
        val current = _state.value
        if (current.lockoutRemainingSeconds > 0 || current.enteredPin.length >= 4) return
        val nextPin = current.enteredPin + digit.toString()
        _state.update { it.copy(enteredPin = nextPin) }
        if (nextPin.length == 4) {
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
                    _state.update {
                        it.copy(
                            enteredPin = "",
                            attemptsRemaining = null,
                            lockoutRemainingSeconds = 0,
                        )
                    }
                    eventsChannel.send(AccountUnlockEvent.Unlocked(userId))
                }
                is UnlockVerifyResult.WrongSecret -> {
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
                    _state.update {
                        it.copy(
                            enteredPin = "",
                            attemptsRemaining = null,
                            showForgotPin = true,
                            showBiometricBackdrop = false,
                            errorTrigger = it.errorTrigger + 1,
                        )
                    }
                    startCountdown(result.lockoutUntilEpochMs)
                }
            }
        }
    }

    fun onBiometricSuccess() {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            accountSecurityManager.onBiometricVerified(userId)
            eventsChannel.send(AccountUnlockEvent.Unlocked(userId))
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

    fun verifyJellyfinPasswordAndUnlock(
        password: String,
        wrongPasswordMessage: String,
        networkErrorMessage: String,
    ) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            _state.update { it.copy(isVerifyingPassword = true, passwordError = null) }
            userAccountRepository
                .verifyJellyfinPassword(userId, password)
                .onSuccess { valid ->
                    if (valid) {
                        accountSecurityManager.clearLock(userId)
                        _state.update {
                            it.copy(isVerifyingPassword = false, isForgotDialogOpen = false)
                        }
                        eventsChannel.send(AccountUnlockEvent.Unlocked(userId))
                    } else {
                        _state.update {
                            it.copy(
                                isVerifyingPassword = false,
                                passwordError = wrongPasswordMessage,
                            )
                        }
                    }
                }
                .onFailure {
                    _state.update {
                        it.copy(
                            isVerifyingPassword = false,
                            passwordError = networkErrorMessage,
                        )
                    }
                }
        }
    }

    fun removeAccountFromDevice() {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            setupRepository.deleteUser(userId)
            if (accountSecurityManager.isUserUnlocked(userId)) {
                accountSecurityManager.lockSession()
            }
            _state.update { it.copy(isForgotDialogOpen = false) }
            eventsChannel.send(AccountUnlockEvent.AccountRemoved(userId))
        }
    }

    private fun startCountdown(lockoutUntilEpochMs: Long) {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (true) {
                val remainingMs = lockoutUntilEpochMs - System.currentTimeMillis()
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
}

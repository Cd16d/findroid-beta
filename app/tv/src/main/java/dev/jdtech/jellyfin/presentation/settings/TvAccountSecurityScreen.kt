package dev.jdtech.jellyfin.presentation.settings

import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUser
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.models.AccountLockType
import dev.jdtech.jellyfin.models.DpadDirection
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageModel
import dev.jdtech.jellyfin.models.toSecretString
import dev.jdtech.jellyfin.presentation.account.TvAccountUnlockOverlay
import dev.jdtech.jellyfin.presentation.account.TvDpadCaptureBox
import dev.jdtech.jellyfin.presentation.account.TvNumericKeypad
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TvAccountSecurityState(
    val user: User? = null,
    val avatarModel: Any? = null,
    val isLoading: Boolean = true,
)

@HiltViewModel
class TvAccountSecurityViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
    private val setupRepository: SetupRepository,
    private val userAvatarStore: UserAvatarStore,
    private val accountSecurityManager: AccountSecurityManager,
) : ViewModel() {
    private val _state = MutableStateFlow(TvAccountSecurityState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val serverId = appPreferences.getValue(appPreferences.currentServer)
            val currentUser = serverId?.let { database.getServerCurrentUser(it) }
            if (currentUser == null) {
                _state.value = TvAccountSecurityState(isLoading = false)
                return@launch
            }
            val baseUrl = setupRepository.getBaseUrl()
            database.observeUser(currentUser.id).collect { observed ->
                val target = observed ?: return@collect
                val avatar =
                    userAvatarStore.getLocalAvatarFile(target.id, target.primaryImageTag)
                        ?: if (baseUrl.isNotBlank()) target.getProfileImageModel(context, baseUrl)
                        else null
                _state.value =
                    TvAccountSecurityState(
                        user = target,
                        avatarModel = avatar,
                        isLoading = false,
                    )
            }
        }
    }

    fun setPin(pin: String) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            accountSecurityManager.setLock(
                userId = userId,
                lockType = AccountLockType.PIN,
                rawSecret = pin,
            )
        }
    }

    fun setDpadSequence(directions: List<DpadDirection>) {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch {
            accountSecurityManager.setLock(
                userId = userId,
                lockType = AccountLockType.DPAD,
                rawSecret = directions.toSecretString(),
            )
        }
    }

    fun removeLock() {
        val userId = _state.value.user?.id ?: return
        viewModelScope.launch { accountSecurityManager.clearLock(userId) }
    }

    fun cycleTimeout() {
        val user = _state.value.user ?: return
        val entries = AccountLockTimeout.entries
        val next = entries[(entries.indexOf(user.resolvedLockTimeout) + 1) % entries.size]
        viewModelScope.launch { accountSecurityManager.setLockTimeout(user.id, next) }
    }
}

private enum class TvPendingVerification {
    CHANGE_TO_PIN,
    CHANGE_TO_DPAD,
    REMOVE_LOCK,
}

private enum class TvSetupMode {
    NONE,
    PIN,
    DPAD,
}

@Composable
fun TvAccountSecurityScreen(
    onAccountRemoved: () -> Unit,
    viewModel: TvAccountSecurityViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingVerification by remember { mutableStateOf<TvPendingVerification?>(null) }
    var setupMode by remember { mutableStateOf(TvSetupMode.NONE) }

    when (setupMode) {
        TvSetupMode.PIN -> {
            TvPinSetupView(
                onCancel = { setupMode = TvSetupMode.NONE },
                onConfirmed = { pin ->
                    setupMode = TvSetupMode.NONE
                    viewModel.setPin(pin)
                },
            )
            return
        }
        TvSetupMode.DPAD -> {
            TvDpadSetupView(
                onCancel = { setupMode = TvSetupMode.NONE },
                onConfirmed = { dirs ->
                    setupMode = TvSetupMode.NONE
                    viewModel.setDpadSequence(dirs)
                },
            )
            return
        }
        TvSetupMode.NONE -> Unit
    }

    TvAccountSecurityLayout(
        state = state,
        onSetPinClick = {
            if (state.user?.isLocked == true) {
                pendingVerification = TvPendingVerification.CHANGE_TO_PIN
            } else {
                setupMode = TvSetupMode.PIN
            }
        },
        onSetDpadClick = {
            if (state.user?.isLocked == true) {
                pendingVerification = TvPendingVerification.CHANGE_TO_DPAD
            } else {
                setupMode = TvSetupMode.DPAD
            }
        },
        onRemoveLockClick = { pendingVerification = TvPendingVerification.REMOVE_LOCK },
        onCycleTimeoutClick = viewModel::cycleTimeout,
    )

    pendingVerification?.let { action ->
        val user = state.user
        if (user != null) {
            TvAccountUnlockOverlay(
                user = user,
                isDismissible = true,
                onUnlocked = {
                    pendingVerification = null
                    when (action) {
                        TvPendingVerification.CHANGE_TO_PIN -> setupMode = TvSetupMode.PIN
                        TvPendingVerification.CHANGE_TO_DPAD -> setupMode = TvSetupMode.DPAD
                        TvPendingVerification.REMOVE_LOCK -> viewModel.removeLock()
                    }
                },
                onAccountRemoved = {
                    pendingVerification = null
                    onAccountRemoved()
                },
                onDismiss = { pendingVerification = null },
            )
        }
    }
}

@Composable
private fun TvAccountSecurityLayout(
    state: TvAccountSecurityState,
    onSetPinClick: () -> Unit,
    onSetDpadClick: () -> Unit,
    onRemoveLockClick: () -> Unit,
    onCycleTimeoutClick: () -> Unit,
) {
    val user = state.user
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(user?.id) {
        if (user != null) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(
                    horizontal = MaterialTheme.spacings.default * 2,
                    vertical = MaterialTheme.spacings.large,
                ),
    ) {
        Text(
            text = stringResource(CoreR.string.tv_account_security_title),
            style = MaterialTheme.typography.displayMedium,
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacings.large))

        if (user != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(
                    name = user.name,
                    imageUrl = state.avatarModel,
                    size = 64.dp,
                    isLocked = user.isLocked,
                    lockBadgeBorderColor = MaterialTheme.colorScheme.background,
                )
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                Column {
                    Text(
                        text = user.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val timeoutText = stringResource(tvTimeoutLabelRes(user.resolvedLockTimeout))
                    val statusText =
                        when (user.resolvedLockType) {
                            AccountLockType.NONE ->
                                stringResource(CoreR.string.tv_lock_status_none, user.name)
                            AccountLockType.PIN ->
                                stringResource(CoreR.string.tv_lock_status_pin, timeoutText)
                            AccountLockType.DPAD ->
                                stringResource(CoreR.string.tv_lock_status_dpad, timeoutText)
                        }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(MaterialTheme.spacings.large))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onSetPinClick,
                    modifier = Modifier.focusRequester(focusRequester),
                ) {
                    Text(text = stringResource(CoreR.string.set_4_digit_pin))
                }

                OutlinedButton(onClick = onSetDpadClick) {
                    Text(text = stringResource(CoreR.string.set_dpad_sequence))
                }

                if (user.isLocked) {
                    OutlinedButton(onClick = onCycleTimeoutClick) {
                        val label = stringResource(tvTimeoutLabelRes(user.resolvedLockTimeout))
                        Text(
                            text =
                                "${stringResource(CoreR.string.auto_lock_timeout_title)}: $label",
                        )
                    }

                    OutlinedButton(onClick = onRemoveLockClick) {
                        Text(text = stringResource(CoreR.string.remove_lock))
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPinSetupView(
    onCancel: () -> Unit,
    onConfirmed: (String) -> Unit,
) {
    var firstPin by remember { mutableStateOf<String?>(null) }
    var currentPin by remember { mutableStateOf("") }
    var hasMismatch by remember { mutableStateOf(false) }
    val firstKeyFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { firstKeyFocusRequester.requestFocus() } }

    LaunchedEffect(currentPin) {
        if (currentPin.length == 4) {
            delay(160L)
            val first = firstPin
            if (first == null) {
                firstPin = currentPin
                currentPin = ""
            } else if (first == currentPin) {
                onConfirmed(currentPin)
            } else {
                firstPin = null
                currentPin = ""
                hasMismatch = true
            }
        }
    }

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val digit = tvKeyCodeToDigit(keyEvent.nativeKeyEvent.keyCode)
                    if (digit != null) {
                        if (currentPin.length < 4) {
                            hasMismatch = false
                            currentPin += digit.toString()
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DEL) {
                        if (currentPin.length < 4) {
                            currentPin = currentPin.dropLast(1)
                        }
                        return@onPreviewKeyEvent true
                    }
                    false
                }
                .padding(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text =
                    stringResource(
                        if (firstPin != null) CoreR.string.confirm_new_pin
                        else CoreR.string.enter_new_pin,
                    ),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { idx ->
                    val filled = idx < currentPin.length
                    Box(
                        modifier = Modifier.size(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier =
                                Modifier.size(if (filled) 16.dp else 12.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) MaterialTheme.colorScheme.primary
                                        else
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                    ),
                        )
                    }
                }
            }

            if (hasMismatch) {
                Text(
                    text = stringResource(CoreR.string.pin_mismatch_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            TvNumericKeypad(
                enabled = currentPin.length < 4,
                firstKeyFocusRequester = firstKeyFocusRequester,
                onDigitPressed = { digit ->
                    if (currentPin.length >= 4) return@TvNumericKeypad
                    hasMismatch = false
                    currentPin += digit.toString()
                },
                onClear = {
                    if (currentPin.length < 4) currentPin = ""
                },
                onBackspace = {
                    if (currentPin.length < 4) currentPin = currentPin.dropLast(1)
                },
            )

            OutlinedButton(onClick = onCancel) {
                Text(text = stringResource(CoreR.string.cancel))
            }
        }
    }
}

@Composable
private fun TvDpadSetupView(
    onCancel: () -> Unit,
    onConfirmed: (List<DpadDirection>) -> Unit,
) {
    var firstSequence by remember { mutableStateOf<List<DpadDirection>?>(null) }
    var currentSequence by remember { mutableStateOf<List<DpadDirection>>(emptyList()) }
    var hasMismatch by remember { mutableStateOf(false) }

    val captureFocusRequester = remember { FocusRequester() }
    val cancelFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { captureFocusRequester.requestFocus() } }

    LaunchedEffect(currentSequence) {
        if (currentSequence.size == 4) {
            delay(160L)
            val first = firstSequence
            if (first == null) {
                firstSequence = currentSequence
                currentSequence = emptyList()
            } else if (first == currentSequence) {
                onConfirmed(currentSequence)
            } else {
                firstSequence = null
                currentSequence = emptyList()
                hasMismatch = true
            }
        }
    }

    Box(
        modifier =
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text =
                    stringResource(
                        if (firstSequence != null) CoreR.string.confirm_dpad_sequence
                        else CoreR.string.enter_dpad_sequence,
                    ),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )

            if (hasMismatch) {
                Text(
                    text = stringResource(CoreR.string.dpad_mismatch_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            TvDpadCaptureBox(
                focusRequester = captureFocusRequester,
                enabled = currentSequence.size < 4,
                enteredCount = currentSequence.size,
                showArrows = currentSequence,
                hintText = stringResource(CoreR.string.dpad_setup_hint),
                onDirectionPressed = { dir ->
                    if (currentSequence.size >= 4) return@TvDpadCaptureBox
                    hasMismatch = false
                    currentSequence = currentSequence + dir
                },
                onToggleOptions = { runCatching { cancelFocusRequester.requestFocus() } },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedButton(
                    onClick = {
                        currentSequence = emptyList()
                        runCatching { captureFocusRequester.requestFocus() }
                    },
                    modifier = Modifier.focusRequester(cancelFocusRequester),
                ) {
                    Text(text = stringResource(CoreR.string.clear))
                }
                OutlinedButton(onClick = onCancel) {
                    Text(text = stringResource(CoreR.string.cancel))
                }
            }
        }
    }
}

private fun tvTimeoutLabelRes(timeout: AccountLockTimeout): Int =
    when (timeout) {
        AccountLockTimeout.IMMEDIATE -> CoreR.string.lock_timeout_immediate
        AccountLockTimeout.ONE_MINUTE -> CoreR.string.lock_timeout_one_minute
        AccountLockTimeout.FIVE_MINUTES -> CoreR.string.lock_timeout_five_minutes
        AccountLockTimeout.NEVER -> CoreR.string.lock_timeout_never
    }

private fun tvKeyCodeToDigit(keyCode: Int): Int? =
    when (keyCode) {
        KeyEvent.KEYCODE_0,
        KeyEvent.KEYCODE_NUMPAD_0 -> 0
        KeyEvent.KEYCODE_1,
        KeyEvent.KEYCODE_NUMPAD_1 -> 1
        KeyEvent.KEYCODE_2,
        KeyEvent.KEYCODE_NUMPAD_2 -> 2
        KeyEvent.KEYCODE_3,
        KeyEvent.KEYCODE_NUMPAD_3 -> 3
        KeyEvent.KEYCODE_4,
        KeyEvent.KEYCODE_NUMPAD_4 -> 4
        KeyEvent.KEYCODE_5,
        KeyEvent.KEYCODE_NUMPAD_5 -> 5
        KeyEvent.KEYCODE_6,
        KeyEvent.KEYCODE_NUMPAD_6 -> 6
        KeyEvent.KEYCODE_7,
        KeyEvent.KEYCODE_NUMPAD_7 -> 7
        KeyEvent.KEYCODE_8,
        KeyEvent.KEYCODE_NUMPAD_8 -> 8
        KeyEvent.KEYCODE_9,
        KeyEvent.KEYCODE_NUMPAD_9 -> 9
        else -> null
    }

@Preview(device = "id:tv_1080p")
@Composable
private fun TvAccountSecurityLayoutPreview() {
    FindroidTheme {
        TvAccountSecurityLayout(
            state =
                TvAccountSecurityState(
                    user =
                        dummyUser.copy(
                            lockType = AccountLockType.DPAD.name,
                            lockHash = "x",
                            lockSalt = "y",
                        ),
                    isLoading = false,
                ),
            onSetPinClick = {},
            onSetDpadClick = {},
            onRemoveLockClick = {},
            onCycleTimeoutClick = {},
        )
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvPinSetupPreview() {
    FindroidTheme { TvPinSetupView(onCancel = {}, onConfirmed = {}) }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvDpadSetupPreview() {
    FindroidTheme { TvDpadSetupView(onCancel = {}, onConfirmed = {}) }
}

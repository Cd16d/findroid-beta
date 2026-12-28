package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.account.DesktopAccountUnlockEvent
import dev.jdtech.jellyfin.desktop.account.DesktopAccountUnlockState
import dev.jdtech.jellyfin.desktop.account.DesktopAccountUnlockViewModel
import dev.jdtech.jellyfin.desktop.account.UnlockPasswordError
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.close
import dev.jdtech.jellyfin.desktop.resources.ic_delete_left
import dev.jdtech.jellyfin.desktop.resources.ic_eye
import dev.jdtech.jellyfin.desktop.resources.ic_eye_off
import dev.jdtech.jellyfin.desktop.resources.ic_fingerprint
import dev.jdtech.jellyfin.desktop.resources.ic_lock
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.pin_backspace
import dev.jdtech.jellyfin.desktop.resources.pin_biometric_failed
import dev.jdtech.jellyfin.desktop.resources.pin_biometric_prompt
import dev.jdtech.jellyfin.desktop.resources.pin_clear
import dev.jdtech.jellyfin.desktop.resources.pin_confirm_new
import dev.jdtech.jellyfin.desktop.resources.pin_enter_new
import dev.jdtech.jellyfin.desktop.resources.pin_enter_subtitle
import dev.jdtech.jellyfin.desktop.resources.pin_enter_title
import dev.jdtech.jellyfin.desktop.resources.pin_forgot
import dev.jdtech.jellyfin.desktop.resources.pin_forgot_desc
import dev.jdtech.jellyfin.desktop.resources.pin_forgot_offline
import dev.jdtech.jellyfin.desktop.resources.pin_forgot_title
import dev.jdtech.jellyfin.desktop.resources.pin_hide_keypad
import dev.jdtech.jellyfin.desktop.resources.pin_keyboard_hint
import dev.jdtech.jellyfin.desktop.resources.pin_locked_out_seconds
import dev.jdtech.jellyfin.desktop.resources.pin_mismatch_error
import dev.jdtech.jellyfin.desktop.resources.pin_network_error
import dev.jdtech.jellyfin.desktop.resources.pin_remove_account
import dev.jdtech.jellyfin.desktop.resources.pin_remove_account_confirm_desc
import dev.jdtech.jellyfin.desktop.resources.pin_remove_account_confirm_title
import dev.jdtech.jellyfin.desktop.resources.pin_show_keypad
import dev.jdtech.jellyfin.desktop.resources.pin_switch_profile
import dev.jdtech.jellyfin.desktop.resources.pin_unlock_biometric
import dev.jdtech.jellyfin.desktop.resources.pin_verify_password
import dev.jdtech.jellyfin.desktop.resources.pin_wrong_attempts_remaining
import dev.jdtech.jellyfin.desktop.resources.pin_wrong_password
import dev.jdtech.jellyfin.desktop.resources.setup_hide_password
import dev.jdtech.jellyfin.desktop.resources.setup_password_label
import dev.jdtech.jellyfin.desktop.resources.setup_show_password
import dev.jdtech.jellyfin.models.User
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

/**
 * Full-window PIN challenge overlay supporting both physical keyboard entry (`0–9`, NumPad,
 * `Backspace`, `Esc`) and a clickable numeric keypad, plus lockout cooldown and Jellyfin password
 * recovery when the PIN is forgotten.
 */
@Composable
fun DesktopAccountUnlockOverlay(
    user: User,
    isDismissible: Boolean,
    onUnlocked: (Uuid) -> Unit,
    onAccountRemoved: (Uuid) -> Unit,
    modifier: Modifier = Modifier,
    canSwitchProfile: Boolean = false,
    onSwitchProfile: () -> Unit = {},
    onDismiss: () -> Unit = {},
    viewModel: DesktopAccountUnlockViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val targetUser = state.user ?: user
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var biometricAutoTriggered by remember(user.id) { mutableStateOf(false) }
    val biometricPrompt = stringResource(Res.string.pin_biometric_prompt, targetUser.name)

    LaunchedEffect(user.id) { viewModel.initialize(user) }
    DisposableEffect(user.id) { onDispose { viewModel.reset() } }

    LaunchedEffect(targetUser.id, state.isBiometricAvailable) {
        if (
            !biometricAutoTriggered &&
                state.isBiometricAvailable &&
                targetUser.biometricEnabled &&
                state.lockoutRemainingSeconds == 0
        ) {
            biometricAutoTriggered = true
            viewModel.triggerBiometricUnlock(biometricPrompt)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DesktopAccountUnlockEvent.Unlocked -> onUnlocked(event.userId)
                is DesktopAccountUnlockEvent.AccountRemoved -> onAccountRemoved(event.userId)
            }
        }
    }

    DesktopAccountUnlockContent(
        state = state.copy(user = targetUser),
        isDismissible = isDismissible,
        canSwitchProfile = canSwitchProfile,
        onDigitPressed = viewModel::onDigitPressed,
        onBackspace = viewModel::onBackspace,
        onClearPin = viewModel::onClearPin,
        onForgotPin = viewModel::openForgotDialog,
        onSwitchProfile = onSwitchProfile,
        onDismiss = onDismiss,
        onTriggerBiometric = { viewModel.triggerBiometricUnlock(biometricPrompt) },
        isKeyboardCaptureEnabled = !state.isForgotDialogOpen && !showRemoveConfirm,
        modifier = modifier.zIndex(200f),
    )

    if (state.isForgotDialogOpen) {
        val targetUser = state.user ?: user
        var password by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!state.isVerifyingPassword) viewModel.closeForgotDialog() },
            title = { Text(stringResource(Res.string.pin_forgot_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text =
                            if (state.isOffline) {
                                stringResource(Res.string.pin_forgot_offline)
                            } else {
                                stringResource(Res.string.pin_forgot_desc, targetUser.name)
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!state.isOffline) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(stringResource(Res.string.setup_password_label)) },
                            singleLine = true,
                            visualTransformation =
                                if (passwordVisible) VisualTransformation.None
                                else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        painter =
                                            painterResource(
                                                if (passwordVisible) Res.drawable.ic_eye_off
                                                else Res.drawable.ic_eye,
                                            ),
                                        contentDescription =
                                            stringResource(
                                                if (passwordVisible) {
                                                    Res.string.setup_hide_password
                                                } else {
                                                    Res.string.setup_show_password
                                                },
                                            ),
                                    )
                                }
                            },
                            isError = state.passwordError != null,
                            supportingText =
                                state.passwordError?.let { err ->
                                    {
                                        Text(
                                            when (err) {
                                                UnlockPasswordError.WRONG_PASSWORD ->
                                                    stringResource(Res.string.pin_wrong_password)
                                                UnlockPasswordError.NETWORK_ERROR ->
                                                    stringResource(Res.string.pin_network_error)
                                            },
                                        )
                                    }
                                },
                            enabled = !state.isVerifyingPassword,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TextButton(
                        onClick = {
                            viewModel.closeForgotDialog()
                            showRemoveConfirm = true
                        },
                        colors =
                            ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                    ) {
                        Text(stringResource(Res.string.pin_remove_account))
                    }
                }
            },
            confirmButton = {
                if (!state.isOffline) {
                    Button(
                        onClick = { viewModel.verifyJellyfinPasswordAndUnlock(password) },
                        enabled = password.isNotBlank() && !state.isVerifyingPassword,
                        shape = CircleShape,
                    ) {
                        if (state.isVerifyingPassword) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(stringResource(Res.string.pin_verify_password))
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.closeForgotDialog() },
                    enabled = !state.isVerifyingPassword,
                ) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    if (showRemoveConfirm) {
        val targetUser = state.user ?: user
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = {
                Text(stringResource(Res.string.pin_remove_account_confirm_title, targetUser.name))
            },
            text = {
                Text(stringResource(Res.string.pin_remove_account_confirm_desc, targetUser.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRemoveConfirm = false
                        viewModel.removeAccountFromDevice()
                    },
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.pin_remove_account))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

@Composable
fun DesktopAccountUnlockContent(
    state: DesktopAccountUnlockState,
    isDismissible: Boolean,
    canSwitchProfile: Boolean,
    onDigitPressed: (Int) -> Unit,
    onBackspace: () -> Unit,
    onClearPin: () -> Unit,
    onForgotPin: () -> Unit,
    onSwitchProfile: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onTriggerBiometric: () -> Unit = {},
    isKeyboardCaptureEnabled: Boolean = !state.isForgotDialogOpen,
    initialShowKeypad: Boolean = false,
) {
    val user = state.user
    val focusRequester = remember { FocusRequester() }
    val shakeOffset = remember { Animatable(0f) }
    var showKeypad by remember { mutableStateOf(initialShowKeypad) }

    val currentOnDigitPressed by rememberUpdatedState(onDigitPressed)
    val currentOnBackspace by rememberUpdatedState(onBackspace)
    val currentOnClearPin by rememberUpdatedState(onClearPin)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentIsDismissible by rememberUpdatedState(isDismissible)
    val currentIsKeyboardCaptureEnabled by rememberUpdatedState(isKeyboardCaptureEnabled)

    DisposableEffect(Unit) {
        val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val dispatcher = KeyEventDispatcher { e ->
            if (!currentIsKeyboardCaptureEnabled) return@KeyEventDispatcher false
            if (manager.activeWindow == null) return@KeyEventDispatcher false
            if (e.isControlDown || e.isAltDown || e.isMetaDown) return@KeyEventDispatcher false
            when (e.id) {
                AwtKeyEvent.KEY_PRESSED -> {
                    val digit = awtKeyToDigit(e)
                    when {
                        digit != null -> {
                            currentOnDigitPressed(digit)
                            true
                        }
                        e.keyCode == AwtKeyEvent.VK_BACK_SPACE -> {
                            currentOnBackspace()
                            true
                        }
                        e.keyCode == AwtKeyEvent.VK_DELETE -> {
                            currentOnClearPin()
                            true
                        }
                        e.keyCode == AwtKeyEvent.VK_ESCAPE && currentIsDismissible -> {
                            currentOnDismiss()
                            true
                        }
                        else -> false
                    }
                }
                AwtKeyEvent.KEY_TYPED -> e.keyChar in '0'..'9'
                else -> false
            }
        }
        manager.addKeyEventDispatcher(dispatcher)
        onDispose { manager.removeKeyEventDispatcher(dispatcher) }
    }

    LaunchedEffect(state.errorTrigger) {
        if (state.errorTrigger > 0) {
            val offsets = listOf(-18f, 18f, -12f, 12f, -6f, 6f, 0f)
            for (target in offsets) {
                shakeOffset.animateTo(target, tween(40))
            }
        }
    }

    LaunchedEffect(isKeyboardCaptureEnabled) {
        if (isKeyboardCaptureEnabled) {
            withFrameNanos { runCatching { focusRequester.requestFocus() } }
        }
    }

    LaunchedEffect(showKeypad, state.isBiometricInProgress) {
        if (isKeyboardCaptureEnabled && !state.isBiometricInProgress) {
            withFrameNanos { runCatching { focusRequester.requestFocus() } }
        }
    }

    val isLockedOut = state.lockoutRemainingSeconds > 0
    val statusText =
        when {
            isLockedOut ->
                stringResource(Res.string.pin_locked_out_seconds, state.lockoutRemainingSeconds)
            state.attemptsRemaining != null ->
                stringResource(Res.string.pin_wrong_attempts_remaining, state.attemptsRemaining)
            state.biometricError -> stringResource(Res.string.pin_biometric_failed)
            else -> null
        }

    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { runCatching { focusRequester.requestFocus() } },
                )
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || !isKeyboardCaptureEnabled) {
                        return@onPreviewKeyEvent false
                    }
                    val digit = keyToDigit(event.key, event.utf16CodePoint)
                    when {
                        digit != null -> {
                            onDigitPressed(digit)
                            true
                        }
                        event.key == Key.Backspace -> {
                            onBackspace()
                            true
                        }
                        event.key == Key.Delete -> {
                            onClearPin()
                            true
                        }
                        event.key == Key.Escape && isDismissible -> {
                            onDismiss()
                            true
                        }
                        else -> false
                    }
                },
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            if (isDismissible) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 24.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_x),
                        contentDescription = stringResource(Res.string.close),
                    )
                }
            }

            Column(
                modifier = Modifier.align(Alignment.Center).widthIn(max = 380.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (user != null) {
                    UserAvatar(
                        name = user.name,
                        imageUrl = state.avatarModel,
                        size = 84.dp,
                        isLocked = true,
                    )
                    Text(
                        text = stringResource(Res.string.pin_enter_title, user.name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Icon(
                        painter = painterResource(Res.drawable.ic_lock),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp),
                    )
                }
                Text(
                    text = stringResource(Res.string.pin_enter_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                PinDotsRow(
                    length = DesktopAccountUnlockViewModel.PIN_LENGTH,
                    filledCount = state.enteredPin.length,
                    isError = isLockedOut || state.attemptsRemaining != null,
                    modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                )

                Text(
                    text = statusText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.heightIn(min = 20.dp),
                )

                if (!showKeypad) {
                    Text(
                        text = stringResource(Res.string.pin_keyboard_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                AnimatedVisibility(visible = showKeypad) {
                    PinNumericKeypad(
                        enabled = !isLockedOut,
                        onDigitPressed = onDigitPressed,
                        onClear = onClearPin,
                        onBackspace = onBackspace,
                    )
                }

                if (state.isBiometricAvailable && user?.biometricEnabled == true && !isLockedOut) {
                    FilledTonalButton(
                        onClick = onTriggerBiometric,
                        enabled = !state.isBiometricInProgress,
                        shape = CircleShape,
                    ) {
                        if (state.isBiometricInProgress) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                painter = painterResource(Res.drawable.ic_fingerprint),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(stringResource(Res.string.pin_unlock_biometric))
                    }
                }

                TextButton(onClick = { showKeypad = !showKeypad }) {
                    Text(
                        stringResource(
                            if (showKeypad) Res.string.pin_hide_keypad
                            else Res.string.pin_show_keypad,
                        ),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (state.showForgotPin) {
                        TextButton(onClick = onForgotPin) {
                            Text(stringResource(Res.string.pin_forgot))
                        }
                    }
                    if (canSwitchProfile) {
                        OutlinedButton(onClick = onSwitchProfile, shape = CircleShape) {
                            Text(stringResource(Res.string.pin_switch_profile))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-window two-step modal for setting or changing a 4-digit account PIN. Supports physical
 * keyboard entry (`0–9`, NumPad, `Backspace`, `Esc`) and a clickable numeric keypad.
 */
@Composable
fun DesktopPinSetupDialog(
    onDismiss: () -> Unit,
    onPinConfirmed: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    DesktopPinSetupContent(
        onDismiss = onDismiss,
        onPinConfirmed = onPinConfirmed,
        modifier = modifier.zIndex(210f),
    )
}

@Composable
private fun DesktopPinSetupContent(
    onDismiss: () -> Unit,
    onPinConfirmed: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialMismatch: Boolean = false,
    initialShowKeypad: Boolean = false,
) {
    var firstPin by remember { mutableStateOf<String?>(null) }
    var currentInput by remember { mutableStateOf("") }
    var hasMismatch by remember { mutableStateOf(initialMismatch) }
    var mismatchTrigger by remember { mutableIntStateOf(0) }
    var showKeypad by remember { mutableStateOf(initialShowKeypad) }

    val focusRequester = remember { FocusRequester() }
    val shakeOffset = remember { Animatable(0f) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    DisposableEffect(Unit) {
        val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val dispatcher = KeyEventDispatcher { e ->
            if (manager.activeWindow == null) return@KeyEventDispatcher false
            if (e.isControlDown || e.isAltDown || e.isMetaDown) return@KeyEventDispatcher false
            when (e.id) {
                AwtKeyEvent.KEY_PRESSED -> {
                    val digit = awtKeyToDigit(e)
                    when {
                        digit != null -> {
                            if (currentInput.length < DesktopAccountUnlockViewModel.PIN_LENGTH) {
                                hasMismatch = false
                                currentInput += digit.toString()
                            }
                            true
                        }
                        e.keyCode == AwtKeyEvent.VK_BACK_SPACE -> {
                            if (currentInput.isNotEmpty()) {
                                currentInput = currentInput.dropLast(1)
                            }
                            true
                        }
                        e.keyCode == AwtKeyEvent.VK_DELETE -> {
                            currentInput = ""
                            true
                        }
                        e.keyCode == AwtKeyEvent.VK_ESCAPE -> {
                            currentOnDismiss()
                            true
                        }
                        else -> false
                    }
                }
                AwtKeyEvent.KEY_TYPED -> e.keyChar in '0'..'9'
                else -> false
            }
        }
        manager.addKeyEventDispatcher(dispatcher)
        onDispose { manager.removeKeyEventDispatcher(dispatcher) }
    }

    LaunchedEffect(Unit) { withFrameNanos { runCatching { focusRequester.requestFocus() } } }

    LaunchedEffect(showKeypad) { withFrameNanos { runCatching { focusRequester.requestFocus() } } }

    LaunchedEffect(mismatchTrigger) {
        if (mismatchTrigger > 0) {
            val offsets = listOf(-18f, 18f, -12f, 12f, -6f, 6f, 0f)
            for (target in offsets) {
                shakeOffset.animateTo(target, tween(40))
            }
        }
    }

    LaunchedEffect(currentInput) {
        if (currentInput.length == DesktopAccountUnlockViewModel.PIN_LENGTH) {
            delay(140L)
            val expected = firstPin
            if (expected == null) {
                firstPin = currentInput
                currentInput = ""
                hasMismatch = false
            } else if (expected == currentInput) {
                onPinConfirmed(currentInput)
            } else {
                firstPin = null
                currentInput = ""
                hasMismatch = true
                mismatchTrigger++
            }
        }
    }

    val isConfirmStep = firstPin != null

    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { runCatching { focusRequester.requestFocus() } },
                )
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val digit = keyToDigit(event.key, event.utf16CodePoint)
                    when {
                        digit != null -> {
                            if (currentInput.length < DesktopAccountUnlockViewModel.PIN_LENGTH) {
                                hasMismatch = false
                                currentInput += digit.toString()
                            }
                            true
                        }
                        event.key == Key.Backspace -> {
                            if (currentInput.isNotEmpty()) {
                                currentInput = currentInput.dropLast(1)
                            }
                            true
                        }
                        event.key == Key.Delete -> {
                            currentInput = ""
                            true
                        }
                        event.key == Key.Escape -> {
                            onDismiss()
                            true
                        }
                        else -> false
                    }
                },
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 24.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_x),
                    contentDescription = stringResource(Res.string.close),
                )
            }

            Surface(
                shape = CentralShapes.Dialog,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                modifier = Modifier.align(Alignment.Center).widthIn(max = 380.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_lock),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text =
                            stringResource(
                                if (isConfirmStep) Res.string.pin_confirm_new
                                else Res.string.pin_enter_new,
                            ),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    PinDotsRow(
                        length = DesktopAccountUnlockViewModel.PIN_LENGTH,
                        filledCount = currentInput.length,
                        isError = hasMismatch,
                        modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                    )
                    Text(
                        text =
                            if (hasMismatch) stringResource(Res.string.pin_mismatch_error) else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.heightIn(min = 20.dp),
                    )
                    if (!showKeypad) {
                        Text(
                            text = stringResource(Res.string.pin_keyboard_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    AnimatedVisibility(visible = showKeypad) {
                        PinNumericKeypad(
                            enabled = true,
                            onDigitPressed = { digit ->
                                if (
                                    currentInput.length < DesktopAccountUnlockViewModel.PIN_LENGTH
                                ) {
                                    hasMismatch = false
                                    currentInput += digit.toString()
                                }
                            },
                            onClear = { currentInput = "" },
                            onBackspace = {
                                if (currentInput.isNotEmpty()) {
                                    currentInput = currentInput.dropLast(1)
                                }
                            },
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { showKeypad = !showKeypad }) {
                            Text(
                                stringResource(
                                    if (showKeypad) Res.string.pin_hide_keypad
                                    else Res.string.pin_show_keypad,
                                ),
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(Res.string.cancel))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinDotsRow(
    length: Int,
    filledCount: Int,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(length) { idx ->
            val filled = idx < filledCount
            val color =
                when {
                    isError -> MaterialTheme.colorScheme.error
                    filled -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            Box(
                modifier =
                    Modifier.size(16.dp)
                        .then(
                            if (filled) {
                                Modifier.background(color, CircleShape)
                            } else {
                                Modifier.border(2.dp, color, CircleShape)
                            },
                        ),
            )
        }
    }
}

@Composable
private fun PinNumericKeypad(
    enabled: Boolean,
    onDigitPressed: (Int) -> Unit,
    onClear: () -> Unit,
    onBackspace: () -> Unit,
) {
    val rows =
        listOf(
            listOf(1, 2, 3),
            listOf(4, 5, 6),
            listOf(7, 8, 9),
        )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { digit ->
                    FilledTonalIconButton(
                        onClick = { onDigitPressed(digit) },
                        enabled = enabled,
                        shape = CircleShape,
                        modifier = Modifier.size(64.dp),
                    ) {
                        Text(
                            text = digit.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onClear,
                enabled = enabled,
                shape = CircleShape,
                modifier = Modifier.size(64.dp),
            ) {
                Text(
                    text = stringResource(Res.string.pin_clear),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            FilledTonalIconButton(
                onClick = { onDigitPressed(0) },
                enabled = enabled,
                shape = CircleShape,
                modifier = Modifier.size(64.dp),
            ) {
                Text(
                    text = "0",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
            FilledTonalIconButton(
                onClick = onBackspace,
                enabled = enabled,
                shape = CircleShape,
                modifier = Modifier.size(64.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_delete_left),
                    contentDescription = stringResource(Res.string.pin_backspace),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

private fun awtKeyToDigit(event: AwtKeyEvent): Int? =
    when (event.keyCode) {
        AwtKeyEvent.VK_0,
        AwtKeyEvent.VK_NUMPAD0 -> 0
        AwtKeyEvent.VK_1,
        AwtKeyEvent.VK_NUMPAD1 -> 1
        AwtKeyEvent.VK_2,
        AwtKeyEvent.VK_NUMPAD2 -> 2
        AwtKeyEvent.VK_3,
        AwtKeyEvent.VK_NUMPAD3 -> 3
        AwtKeyEvent.VK_4,
        AwtKeyEvent.VK_NUMPAD4 -> 4
        AwtKeyEvent.VK_5,
        AwtKeyEvent.VK_NUMPAD5 -> 5
        AwtKeyEvent.VK_6,
        AwtKeyEvent.VK_NUMPAD6 -> 6
        AwtKeyEvent.VK_7,
        AwtKeyEvent.VK_NUMPAD7 -> 7
        AwtKeyEvent.VK_8,
        AwtKeyEvent.VK_NUMPAD8 -> 8
        AwtKeyEvent.VK_9,
        AwtKeyEvent.VK_NUMPAD9 -> 9
        else -> event.keyChar.takeIf { it in '0'..'9' }?.digitToInt()
    }

private fun keyToDigit(key: Key, utf16CodePoint: Int = 0): Int? =
    when (key) {
        Key.Zero,
        Key.NumPad0 -> 0
        Key.One,
        Key.NumPad1 -> 1
        Key.Two,
        Key.NumPad2 -> 2
        Key.Three,
        Key.NumPad3 -> 3
        Key.Four,
        Key.NumPad4 -> 4
        Key.Five,
        Key.NumPad5 -> 5
        Key.Six,
        Key.NumPad6 -> 6
        Key.Seven,
        Key.NumPad7 -> 7
        Key.Eight,
        Key.NumPad8 -> 8
        Key.Nine,
        Key.NumPad9 -> 9
        else -> utf16CodePoint.takeIf { it in '0'.code..'9'.code }?.let { it - '0'.code }
    }

@Preview
@Composable
private fun DesktopAccountUnlockPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(960.dp, 640.dp)) {
            DesktopAccountUnlockContent(
                state =
                    DesktopAccountUnlockState(
                        user =
                            User(
                                id = Uuid.random(),
                                name = "David",
                                serverId = "server-1",
                                lockType = "PIN",
                                lockHash = "hash",
                                lockSalt = "salt",
                                biometricEnabled = true,
                            ),
                        enteredPin = "12",
                        isBiometricAvailable = true,
                    ),
                isDismissible = true,
                canSwitchProfile = true,
                onDigitPressed = {},
                onBackspace = {},
                onClearPin = {},
                onForgotPin = {},
                onSwitchProfile = {},
                onDismiss = {},
                initialShowKeypad = false,
            )
        }
    }
}

@Preview
@Composable
private fun DesktopAccountUnlockErrorPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(960.dp, 640.dp)) {
            DesktopAccountUnlockContent(
                state =
                    DesktopAccountUnlockState(
                        user =
                            User(
                                id = Uuid.random(),
                                name = "Alice",
                                serverId = "server-1",
                                lockType = "PIN",
                                lockHash = "hash",
                                lockSalt = "salt",
                            ),
                        attemptsRemaining = 2,
                        showForgotPin = true,
                    ),
                isDismissible = false,
                canSwitchProfile = true,
                onDigitPressed = {},
                onBackspace = {},
                onClearPin = {},
                onForgotPin = {},
                onSwitchProfile = {},
                onDismiss = {},
                initialShowKeypad = true,
            )
        }
    }
}

@Preview
@Composable
private fun DesktopPinSetupPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(960.dp, 640.dp)) {
            DesktopPinSetupContent(
                onDismiss = {},
                onPinConfirmed = {},
                initialMismatch = true,
                initialShowKeypad = true,
            )
        }
    }
}

package dev.jdtech.jellyfin.desktop.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import dev.jdtech.jellyfin.desktop.resources.ic_lock
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.pin_backspace
import dev.jdtech.jellyfin.desktop.resources.pin_clear
import dev.jdtech.jellyfin.desktop.resources.pin_confirm_new
import dev.jdtech.jellyfin.desktop.resources.pin_enter_new
import dev.jdtech.jellyfin.desktop.resources.pin_enter_subtitle
import dev.jdtech.jellyfin.desktop.resources.pin_enter_title
import dev.jdtech.jellyfin.desktop.resources.pin_forgot
import dev.jdtech.jellyfin.desktop.resources.pin_forgot_desc
import dev.jdtech.jellyfin.desktop.resources.pin_forgot_offline
import dev.jdtech.jellyfin.desktop.resources.pin_forgot_title
import dev.jdtech.jellyfin.desktop.resources.pin_locked_out_seconds
import dev.jdtech.jellyfin.desktop.resources.pin_mismatch_error
import dev.jdtech.jellyfin.desktop.resources.pin_network_error
import dev.jdtech.jellyfin.desktop.resources.pin_remove_account
import dev.jdtech.jellyfin.desktop.resources.pin_remove_account_confirm_desc
import dev.jdtech.jellyfin.desktop.resources.pin_remove_account_confirm_title
import dev.jdtech.jellyfin.desktop.resources.pin_switch_profile
import dev.jdtech.jellyfin.desktop.resources.pin_verify_password
import dev.jdtech.jellyfin.desktop.resources.pin_wrong_attempts_remaining
import dev.jdtech.jellyfin.desktop.resources.pin_wrong_password
import dev.jdtech.jellyfin.desktop.resources.setup_hide_password
import dev.jdtech.jellyfin.desktop.resources.setup_password_label
import dev.jdtech.jellyfin.desktop.resources.setup_show_password
import dev.jdtech.jellyfin.models.User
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
    var showRemoveConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(user.id) { viewModel.initialize(user) }
    DisposableEffect(user.id) { onDispose { viewModel.reset() } }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DesktopAccountUnlockEvent.Unlocked -> onUnlocked(event.userId)
                is DesktopAccountUnlockEvent.AccountRemoved -> onAccountRemoved(event.userId)
            }
        }
    }

    DesktopAccountUnlockContent(
        state = state.copy(user = state.user ?: user),
        isDismissible = isDismissible,
        canSwitchProfile = canSwitchProfile,
        onDigitPressed = viewModel::onDigitPressed,
        onBackspace = viewModel::onBackspace,
        onClearPin = viewModel::onClearPin,
        onForgotPin = viewModel::openForgotDialog,
        onSwitchProfile = onSwitchProfile,
        onDismiss = onDismiss,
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
) {
    val user = state.user
    val focusRequester = remember { FocusRequester() }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(state.errorTrigger) {
        if (state.errorTrigger > 0) {
            val offsets = listOf(-18f, 18f, -12f, 12f, -6f, 6f, 0f)
            for (target in offsets) {
                shakeOffset.animateTo(target, tween(40))
            }
        }
    }

    LaunchedEffect(state.isForgotDialogOpen) {
        if (!state.isForgotDialogOpen) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val isLockedOut = state.lockoutRemainingSeconds > 0
    val statusText =
        when {
            isLockedOut ->
                stringResource(Res.string.pin_locked_out_seconds, state.lockoutRemainingSeconds)
            state.attemptsRemaining != null ->
                stringResource(Res.string.pin_wrong_attempts_remaining, state.attemptsRemaining)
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
                    if (event.type != KeyEventType.KeyDown || state.isForgotDialogOpen) {
                        return@onPreviewKeyEvent false
                    }
                    val digit = keyToDigit(event.key)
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
                    modifier = Modifier.height(20.dp),
                )

                PinNumericKeypad(
                    enabled = !isLockedOut,
                    onDigitPressed = onDigitPressed,
                    onClear = onClearPin,
                    onBackspace = onBackspace,
                )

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
) {
    var firstPin by remember { mutableStateOf<String?>(null) }
    var currentInput by remember { mutableStateOf("") }
    var hasMismatch by remember { mutableStateOf(initialMismatch) }
    var mismatchTrigger by remember { mutableIntStateOf(0) }

    val focusRequester = remember { FocusRequester() }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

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
                    val digit = keyToDigit(event.key)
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
                        modifier = Modifier.height(20.dp),
                    )
                    PinNumericKeypad(
                        enabled = true,
                        onDigitPressed = { digit ->
                            if (currentInput.length < DesktopAccountUnlockViewModel.PIN_LENGTH) {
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
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(Res.string.cancel))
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

private fun keyToDigit(key: Key): Int? =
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
        else -> null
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
                            ),
                        enteredPin = "12",
                    ),
                isDismissible = true,
                canSwitchProfile = true,
                onDigitPressed = {},
                onBackspace = {},
                onClearPin = {},
                onForgotPin = {},
                onSwitchProfile = {},
                onDismiss = {},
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
            )
        }
    }
}

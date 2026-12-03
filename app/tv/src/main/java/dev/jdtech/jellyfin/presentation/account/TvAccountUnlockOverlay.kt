package dev.jdtech.jellyfin.presentation.account

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUser
import dev.jdtech.jellyfin.models.AccountLockType
import dev.jdtech.jellyfin.models.DpadDirection
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import java.util.UUID

/**
 * Full-screen TV unlock challenge supporting both a native in-app 3×4 PIN keypad (plus hardware
 * remote 0-9 keys, never opening the system keyboard) and a 4-direction D-pad passkey capture box.
 */
@Composable
fun TvAccountUnlockOverlay(
    user: User,
    isDismissible: Boolean,
    onUnlocked: (UUID) -> Unit,
    onAccountRemoved: (UUID) -> Unit,
    onDismiss: () -> Unit = {},
    onSwitchProfile: (() -> Unit)? = null,
    viewModel: TvAccountUnlockViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showRemoveConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(user.id) { viewModel.initialize(user) }

    DisposableEffect(Unit) { onDispose { viewModel.reset() } }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is TvAccountUnlockEvent.Unlocked -> onUnlocked(event.userId)
            is TvAccountUnlockEvent.AccountRemoved -> onAccountRemoved(event.userId)
        }
    }

    val wrongPasswordMessage = stringResource(CoreR.string.wrong_jellyfin_password)
    val networkErrorMessage = stringResource(CoreR.string.password_verification_failed)

    val overlayContent: @Composable () -> Unit = {
        TvAccountUnlockContent(
            user = state.user ?: user,
            avatarModel = state.avatarModel,
            state = state,
            isDismissible = isDismissible,
            onDigitPressed = viewModel::onDigitPressed,
            onBackspacePin = viewModel::onBackspacePin,
            onClear = viewModel::onClearInput,
            onDirectionPressed = viewModel::onDirectionPressed,
            onForgotClick = viewModel::openForgotDialog,
            onDismiss = onDismiss,
            onSwitchProfile = onSwitchProfile,
        )

        if (state.isForgotDialogOpen) {
            TvForgotPinDialog(
                userName = (state.user ?: user).name,
                isOffline = state.isOffline,
                isVerifying = state.isVerifyingPassword,
                error = state.passwordError,
                onDismiss = viewModel::closeForgotDialog,
                onVerifyPassword = { password ->
                    viewModel.verifyPasswordAndRemoveLock(
                        password = password,
                        wrongPasswordMessage = wrongPasswordMessage,
                        networkErrorMessage = networkErrorMessage,
                    )
                },
                onRequestRemoveAccount = { showRemoveConfirm = true },
            )
        }

        if (showRemoveConfirm) {
            AlertDialog(
                onDismissRequest = { showRemoveConfirm = false },
                title = {
                    androidx.compose.material3.Text(
                        stringResource(CoreR.string.remove_account_confirm_title),
                    )
                },
                text = {
                    androidx.compose.material3.Text(
                        stringResource(
                            CoreR.string.remove_account_confirm_message,
                            (state.user ?: user).name,
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showRemoveConfirm = false
                            viewModel.removeAccountFromDevice()
                        },
                    ) {
                        androidx.compose.material3.Text(
                            text = stringResource(CoreR.string.remove),
                            color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRemoveConfirm = false }) {
                        androidx.compose.material3.Text(stringResource(CoreR.string.cancel))
                    }
                },
            )
        }
    }

    if (isDismissible) {
        Dialog(
            onDismissRequest = onDismiss,
            properties =
                DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = false,
                ),
        ) {
            overlayContent()
        }
    } else {
        BackHandler(enabled = true) { viewModel.onClearInput() }
        overlayContent()
    }
}

@Composable
fun TvAccountUnlockContent(
    user: User,
    avatarModel: Any?,
    state: TvAccountUnlockState,
    isDismissible: Boolean,
    onDigitPressed: (Int) -> Unit,
    onBackspacePin: () -> Unit,
    onClear: () -> Unit,
    onDirectionPressed: (DpadDirection) -> Unit,
    onForgotClick: () -> Unit,
    onDismiss: () -> Unit,
    onSwitchProfile: (() -> Unit)?,
) {
    val isPinMode = state.lockType == AccountLockType.PIN
    val primaryFocusRequester = remember { FocusRequester() }
    val actionsFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.lockType) {
        runCatching { primaryFocusRequester.requestFocus() }
    }

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .onPreviewKeyEvent { keyEvent ->
                    if (!isPinMode || keyEvent.type != KeyEventType.KeyDown)
                        return@onPreviewKeyEvent false
                    val digit = keyCodeToDigit(keyEvent.nativeKeyEvent.keyCode)
                    if (digit != null) {
                        onDigitPressed(digit)
                        return@onPreviewKeyEvent true
                    }
                    if (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DEL) {
                        onBackspacePin()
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
            UserAvatar(
                name = user.name,
                imageUrl = avatarModel,
                size = 76.dp,
                isLocked = true,
                lockBadgeBorderColor = MaterialTheme.colorScheme.background,
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = user.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text =
                        if (isPinMode) stringResource(CoreR.string.enter_pin_to_unlock)
                        else stringResource(CoreR.string.enter_dpad_sequence),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            val filledCount =
                if (isPinMode) state.enteredPin.length else state.enteredDirections.size
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { idx ->
                    val filled = idx < filledCount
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

            val errorText =
                when {
                    state.lockoutRemainingSeconds > 0 ->
                        stringResource(
                            CoreR.string.too_many_attempts_countdown,
                            formatTvDuration(state.lockoutRemainingSeconds),
                        )
                    state.attemptsRemaining != null ->
                        if (isPinMode) {
                            if (state.attemptsRemaining == 1) {
                                stringResource(CoreR.string.wrong_pin_attempt_remaining)
                            } else {
                                stringResource(
                                    CoreR.string.wrong_pin_attempts_remaining,
                                    state.attemptsRemaining,
                                )
                            }
                        } else {
                            if (state.attemptsRemaining == 1) {
                                stringResource(CoreR.string.wrong_passkey_attempt_remaining)
                            } else {
                                stringResource(
                                    CoreR.string.wrong_passkey_attempts_remaining,
                                    state.attemptsRemaining,
                                )
                            }
                        }
                    else -> ""
                }
            if (errorText.isNotEmpty()) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (isPinMode) {
                TvNumericKeypad(
                    enabled = state.lockoutRemainingSeconds == 0,
                    firstKeyFocusRequester = primaryFocusRequester,
                    onDigitPressed = onDigitPressed,
                    onClear = onClear,
                    onBackspace = onBackspacePin,
                )
            } else {
                TvDpadCaptureBox(
                    focusRequester = primaryFocusRequester,
                    enabled = state.lockoutRemainingSeconds == 0,
                    enteredCount = state.enteredDirections.size,
                    onDirectionPressed = onDirectionPressed,
                    onToggleOptions = { runCatching { actionsFocusRequester.requestFocus() } },
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isPinMode) {
                    OutlinedButton(
                        onClick = {
                            onClear()
                            runCatching { primaryFocusRequester.requestFocus() }
                        },
                        modifier = Modifier.focusRequester(actionsFocusRequester),
                    ) {
                        Text(text = stringResource(CoreR.string.clear))
                    }
                }

                if (state.showForgotPin) {
                    OutlinedButton(onClick = onForgotClick) {
                        Text(
                            text =
                                stringResource(
                                    if (isPinMode) CoreR.string.forgot_pin
                                    else CoreR.string.forgot_passkey,
                                ),
                        )
                    }
                }

                if (onSwitchProfile != null) {
                    OutlinedButton(onClick = onSwitchProfile) {
                        Text(text = stringResource(CoreR.string.switch_profile))
                    }
                }

                if (isDismissible) {
                    OutlinedButton(onClick = onDismiss) {
                        Text(text = stringResource(CoreR.string.cancel))
                    }
                }
            }
        }
    }
}

@Composable
fun TvNumericKeypad(
    enabled: Boolean,
    firstKeyFocusRequester: FocusRequester,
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

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        rows.forEachIndexed { rowIdx, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEachIndexed { colIdx, digit ->
                    val modifier =
                        if (rowIdx == 0 && colIdx == 0) {
                            Modifier.focusRequester(firstKeyFocusRequester)
                        } else {
                            Modifier
                        }
                    TvKeypadButton(
                        label = digit.toString(),
                        enabled = enabled,
                        onClick = { onDigitPressed(digit) },
                        modifier = modifier,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvKeypadButton(
                label = stringResource(CoreR.string.clear),
                enabled = enabled,
                onClick = onClear,
            )
            TvKeypadButton(
                label = "0",
                enabled = enabled,
                onClick = { onDigitPressed(0) },
            )
            TvKeypadButton(
                iconRes = CoreR.drawable.ic_delete_left,
                contentDescription = stringResource(CoreR.string.backspace),
                enabled = enabled,
                onClick = onBackspace,
            )
        }
    }
}

@Composable
private fun TvKeypadButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    iconRes: Int? = null,
    contentDescription: String? = null,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(14.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                focusedContainerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onSurface,
                focusedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        border =
            ClickableSurfaceDefaults.border(
                focusedBorder =
                    Border(BorderStroke(2.dp, Color.White), shape = RoundedCornerShape(14.dp)),
            ),
        modifier = modifier.size(width = 88.dp, height = 54.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = contentDescription,
                    modifier = Modifier.size(22.dp),
                )
            } else if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun TvDpadCaptureBox(
    focusRequester: FocusRequester,
    enabled: Boolean,
    enteredCount: Int,
    onDirectionPressed: (DpadDirection) -> Unit,
    onToggleOptions: () -> Unit,
    showArrows: List<DpadDirection>? = null,
    hintText: String? = null,
) {
    var isFocused by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier =
                Modifier.focusRequester(focusRequester)
                    .onFocusChanged { isFocused = it.isFocused }
                    .onPreviewKeyEvent { keyEvent ->
                        if (!isFocused || keyEvent.type != KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent false
                        }
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (enabled) onDirectionPressed(DpadDirection.UP)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (enabled) onDirectionPressed(DpadDirection.DOWN)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                if (enabled) onDirectionPressed(DpadDirection.LEFT)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                if (enabled) onDirectionPressed(DpadDirection.RIGHT)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                onToggleOptions()
                                true
                            }
                            else -> false
                        }
                    }
                    .focusable()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .border(
                        width = if (isFocused) 2.dp else 1.dp,
                        color =
                            if (isFocused) MaterialTheme.colorScheme.primary
                            else Color.White.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 28.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                repeat(4) { idx ->
                    val dir = showArrows?.getOrNull(idx)
                    val isEntered = idx < enteredCount
                    Box(
                        modifier =
                            Modifier.size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isEntered)
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    else Color.White.copy(alpha = 0.08f),
                                )
                                .border(
                                    width = 1.dp,
                                    color =
                                        if (isEntered) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (dir != null) {
                            Icon(
                                painter = painterResource(directionIconRes(dir)),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        } else if (isEntered) {
                            Box(
                                modifier =
                                    Modifier.size(12.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = hintText ?: stringResource(CoreR.string.dpad_unlock_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TvForgotPinDialog(
    userName: String,
    isOffline: Boolean,
    isVerifying: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onVerifyPassword: (String) -> Unit,
    onRequestRemoveAccount: () -> Unit,
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            androidx.compose.material3.Text(stringResource(CoreR.string.forgot_pin_dialog_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.Text(
                    text =
                        if (isOffline) {
                            stringResource(CoreR.string.forgot_pin_offline_desc)
                        } else {
                            stringResource(CoreR.string.forgot_pin_online_desc, userName)
                        },
                )
                if (!isOffline) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = {
                            androidx.compose.material3.Text(
                                stringResource(CoreR.string.jellyfin_password),
                            )
                        },
                        singleLine = true,
                        enabled = !isVerifying,
                        isError = error != null,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        androidx.compose.material3.Text(
                            text = error,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                        )
                    }
                }
                TextButton(onClick = onRequestRemoveAccount, enabled = !isVerifying) {
                    androidx.compose.material3.Text(
                        text = stringResource(CoreR.string.remove_account_from_device),
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (!isOffline) {
                TextButton(
                    onClick = { onVerifyPassword(password) },
                    enabled = !isVerifying,
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        androidx.compose.material3.Text(
                            stringResource(CoreR.string.verify_and_remove_lock),
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isVerifying) {
                androidx.compose.material3.Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}

fun directionIconRes(direction: DpadDirection): Int =
    when (direction) {
        DpadDirection.UP -> CoreR.drawable.ic_arrow_up
        DpadDirection.DOWN -> CoreR.drawable.ic_arrow_down
        DpadDirection.LEFT -> CoreR.drawable.ic_arrow_left
        DpadDirection.RIGHT -> CoreR.drawable.ic_arrow_right
    }

private fun keyCodeToDigit(keyCode: Int): Int? =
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

private fun formatTvDuration(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvAccountUnlockPinPreview() {
    FindroidTheme {
        TvAccountUnlockContent(
            user = dummyUser,
            avatarModel = null,
            state =
                TvAccountUnlockState(
                    user = dummyUser,
                    lockType = AccountLockType.PIN,
                    enteredPin = "12",
                    attemptsRemaining = 3,
                ),
            isDismissible = false,
            onDigitPressed = {},
            onBackspacePin = {},
            onClear = {},
            onDirectionPressed = {},
            onForgotClick = {},
            onDismiss = {},
            onSwitchProfile = {},
        )
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvAccountUnlockDpadPreview() {
    FindroidTheme {
        TvAccountUnlockContent(
            user = dummyUser,
            avatarModel = null,
            state =
                TvAccountUnlockState(
                    user = dummyUser,
                    lockType = AccountLockType.DPAD,
                    enteredDirections = listOf(DpadDirection.UP, DpadDirection.RIGHT),
                ),
            isDismissible = true,
            onDigitPressed = {},
            onBackspacePin = {},
            onClear = {},
            onDirectionPressed = {},
            onForgotClick = {},
            onDismiss = {},
            onSwitchProfile = null,
        )
    }
}

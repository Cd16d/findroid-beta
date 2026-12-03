package dev.jdtech.jellyfin.presentation.account.security

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUser
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Full-screen or modal dialog unlock challenge for a PIN/biometric-protected account. When
 * biometric unlock is enabled and enrolled, starts in a clean biometric backdrop mode and launches
 * the system [androidx.biometric.BiometricPrompt] automatically.
 */
@Composable
fun AccountUnlockOverlay(
    user: User,
    isDismissible: Boolean,
    onUnlocked: (UUID) -> Unit,
    onAccountRemoved: (UUID) -> Unit,
    modifier: Modifier = Modifier,
    allowBiometric: Boolean = true,
    onDismiss: () -> Unit = {},
    onSwitchProfile: (() -> Unit)? = null,
    viewModel: AccountUnlockViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showRemoveConfirm by remember { mutableStateOf(false) }

    val biometricAvailable =
        remember(context, user.id, allowBiometric) {
            allowBiometric &&
                BiometricHelper.checkAvailability(context) == BiometricAvailability.AVAILABLE
        }

    LaunchedEffect(user.id, biometricAvailable, allowBiometric) {
        viewModel.initialize(
            user = user,
            biometricAvailable = biometricAvailable,
            allowBiometricBackdrop = allowBiometric,
        )
    }

    DisposableEffect(Unit) { onDispose { viewModel.reset() } }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is AccountUnlockEvent.Unlocked -> onUnlocked(event.userId)
            is AccountUnlockEvent.AccountRemoved -> onAccountRemoved(event.userId)
        }
    }

    val launchBiometric: () -> Unit = {
        val activity = context.findFragmentActivity()
        if (activity != null && biometricAvailable) {
            BiometricHelper.authenticate(
                activity = activity,
                title = context.getString(CoreR.string.biometric_prompt_title, user.name),
                subtitle = context.getString(CoreR.string.biometric_prompt_subtitle),
                negativeButtonText = context.getString(CoreR.string.use_pin),
                onSuccess = { viewModel.onBiometricSuccess() },
                onUsePin = { viewModel.switchToPinMode() },
                onCancelled = {},
                onError = { viewModel.switchToPinMode() },
            )
        } else {
            viewModel.switchToPinMode()
        }
    }

    LaunchedEffect(state.shouldPromptBiometricOnStart) {
        if (state.shouldPromptBiometricOnStart) {
            viewModel.consumeBiometricAutoPrompt()
            launchBiometric()
        }
    }

    val wrongPasswordMessage = stringResource(CoreR.string.wrong_jellyfin_password)
    val networkErrorMessage = stringResource(CoreR.string.password_verification_failed)

    val overlayContent: @Composable () -> Unit = {
        AccountUnlockScreenContent(
            user = state.user ?: user,
            avatarModel = state.avatarModel,
            state = state,
            isDismissible = isDismissible,
            onDigitPressed = viewModel::onDigitPressed,
            onBackspace = viewModel::onBackspace,
            onLaunchBiometric = launchBiometric,
            onUsePinClick = viewModel::switchToPinMode,
            onForgotPinClick = viewModel::openForgotDialog,
            onDismiss = onDismiss,
            onSwitchProfile = onSwitchProfile,
            modifier = modifier,
        )

        if (state.isForgotDialogOpen) {
            ForgotPinDialog(
                userName = (state.user ?: user).name,
                isOffline = state.isOffline,
                isVerifying = state.isVerifyingPassword,
                error = state.passwordError,
                onDismiss = viewModel::closeForgotDialog,
                onVerifyPassword = { password ->
                    viewModel.verifyJellyfinPasswordAndUnlock(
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
                title = { Text(stringResource(CoreR.string.remove_account_confirm_title)) },
                text = {
                    Text(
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
                        Text(
                            text = stringResource(CoreR.string.remove),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRemoveConfirm = false }) {
                        Text(stringResource(CoreR.string.cancel))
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
                    decorFitsSystemWindows = false,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = false,
                ),
        ) {
            ConfigureFullscreenDialogWindow(
                isLightBackground = MaterialTheme.colorScheme.background.luminance() > 0.5f,
            )
            overlayContent()
        }
    } else {
        BackHandler(enabled = true) {
            if (!state.showBiometricBackdrop && state.enteredPin.isNotEmpty()) {
                viewModel.onClearPin()
            }
        }
        overlayContent()
    }
}

@Composable
internal fun ConfigureFullscreenDialogWindow(isLightBackground: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT),
        )
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        )
        window.setDimAmount(0f)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes =
                window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                }
        }
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = isLightBackground
            isAppearanceLightNavigationBars = isLightBackground
        }
    }
}

@Composable
fun AccountUnlockScreenContent(
    user: User,
    avatarModel: Any?,
    state: AccountUnlockState,
    isDismissible: Boolean,
    onDigitPressed: (Int) -> Unit,
    onBackspace: () -> Unit,
    onLaunchBiometric: () -> Unit,
    onUsePinClick: () -> Unit,
    onForgotPinClick: () -> Unit,
    onDismiss: () -> Unit,
    onSwitchProfile: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
            AnimatedContent(
                targetState = state.showBiometricBackdrop,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) },
                label = "unlock_mode",
            ) { isBiometricBackdrop ->
                if (isBiometricBackdrop) {
                    BiometricBackdropContent(
                        userName = user.name,
                        onUnlockClick = onLaunchBiometric,
                        onUsePinClick = onUsePinClick,
                        onSwitchProfile = onSwitchProfile,
                    )
                } else {
                    PinKeypadContent(
                        userName = user.name,
                        avatarModel = avatarModel,
                        enteredPinLength = state.enteredPin.length,
                        biometricAvailable = state.biometricAvailable,
                        showForgotPin = state.showForgotPin,
                        attemptsRemaining = state.attemptsRemaining,
                        lockoutRemainingSeconds = state.lockoutRemainingSeconds,
                        errorTrigger = state.errorTrigger,
                        onDigitPressed = onDigitPressed,
                        onBackspace = onBackspace,
                        onLaunchBiometric = onLaunchBiometric,
                        onForgotPinClick = onForgotPinClick,
                        onSwitchProfile = onSwitchProfile,
                    )
                }
            }

            if (isDismissible) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).zIndex(1f),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_x),
                        contentDescription = stringResource(CoreR.string.cancel),
                    )
                }
            }
        }
    }
}

@Composable
private fun BiometricBackdropContent(
    userName: String,
    onUnlockClick: () -> Unit,
    onUsePinClick: () -> Unit,
    onSwitchProfile: (() -> Unit)?,
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center).widthIn(max = 360.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(CoreR.drawable.ic_fingerprint),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = userName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(CoreR.string.account_locked),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(32.dp))
            OutlinedButton(
                onClick = onUnlockClick,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(
                    text = stringResource(CoreR.string.unlock),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onUsePinClick) {
                Text(text = stringResource(CoreR.string.use_pin))
            }
        }

        if (onSwitchProfile != null) {
            TextButton(
                onClick = onSwitchProfile,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            ) {
                Text(text = stringResource(CoreR.string.switch_profile))
            }
        }
    }
}

@Composable
private fun PinKeypadContent(
    userName: String,
    avatarModel: Any?,
    enteredPinLength: Int,
    biometricAvailable: Boolean,
    showForgotPin: Boolean,
    attemptsRemaining: Int?,
    lockoutRemainingSeconds: Int,
    errorTrigger: Int,
    onDigitPressed: (Int) -> Unit,
    onBackspace: () -> Unit,
    onLaunchBiometric: () -> Unit,
    onForgotPinClick: () -> Unit,
    onSwitchProfile: (() -> Unit)?,
) {
    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(errorTrigger) {
        if (errorTrigger > 0) {
            val offsets = listOf(-18f, 18f, -12f, 12f, -6f, 6f, 0f)
            for (target in offsets) {
                shakeOffset.animateTo(target, tween(45))
            }
        }
    }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        UserAvatar(
            name = userName,
            imageUrl = avatarModel,
            size = 64.dp,
            isLocked = true,
            lockBadgeBorderColor = MaterialTheme.colorScheme.background,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = userName,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(CoreR.string.enter_pin_to_unlock),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(24.dp))

        PinDotsRow(
            length = 4,
            filledCount = enteredPinLength,
            isError = attemptsRemaining != null || lockoutRemainingSeconds > 0,
            modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
        )

        Spacer(modifier = Modifier.height(16.dp))

        val statusMessage =
            when {
                lockoutRemainingSeconds > 0 ->
                    stringResource(
                        CoreR.string.too_many_attempts_countdown,
                        formatDurationSeconds(lockoutRemainingSeconds),
                    )
                attemptsRemaining != null ->
                    if (attemptsRemaining == 1) {
                        stringResource(CoreR.string.wrong_pin_attempt_remaining)
                    } else {
                        stringResource(CoreR.string.wrong_pin_attempts_remaining, attemptsRemaining)
                    }
                else -> ""
            }
        Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color =
                if (statusMessage.isNotEmpty()) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.height(20.dp),
        )

        Spacer(modifier = Modifier.height(20.dp))

        NumericPinKeypad(
            enabled = lockoutRemainingSeconds == 0,
            showBiometricButton = biometricAvailable,
            canBackspace = enteredPinLength > 0,
            onDigitPressed = onDigitPressed,
            onBackspace = onBackspace,
            onBiometricClick = onLaunchBiometric,
        )

        if (showForgotPin || onSwitchProfile != null) {
            Spacer(modifier = Modifier.height(20.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showForgotPin) {
                    TextButton(onClick = onForgotPinClick) {
                        Text(text = stringResource(CoreR.string.forgot_pin))
                    }
                }
                if (onSwitchProfile != null) {
                    TextButton(onClick = onSwitchProfile) {
                        Text(text = stringResource(CoreR.string.switch_profile))
                    }
                }
            }
        }
    }
}

@Composable
fun PinDotsRow(
    length: Int,
    filledCount: Int,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(length) { index ->
            val filled = index < filledCount
            val color =
                when {
                    isError && !filled -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                    filled -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            Box(
                modifier = Modifier.size(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier.size(if (filled) 16.dp else 14.dp)
                            .clip(CircleShape)
                            .background(color),
                )
            }
        }
    }
}

@Composable
fun NumericPinKeypad(
    enabled: Boolean,
    showBiometricButton: Boolean,
    canBackspace: Boolean,
    onDigitPressed: (Int) -> Unit,
    onBackspace: () -> Unit,
    onBiometricClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val rows =
        listOf(
            listOf(1, 2, 3),
            listOf(4, 5, 6),
            listOf(7, 8, 9),
        )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { digit ->
                    KeypadDigitButton(
                        digit = digit,
                        enabled = enabled,
                        onClick = {
                            haptics.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType
                                    .TextHandleMove,
                            )
                            onDigitPressed(digit)
                        },
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBiometricButton) {
                IconButton(
                    onClick = onBiometricClick,
                    enabled = enabled,
                    modifier = Modifier.size(72.dp),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_fingerprint),
                        contentDescription = stringResource(CoreR.string.biometric_unlock_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(72.dp))
            }

            KeypadDigitButton(
                digit = 0,
                enabled = enabled,
                onClick = {
                    haptics.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove,
                    )
                    onDigitPressed(0)
                },
            )

            IconButton(
                onClick = onBackspace,
                enabled = enabled && canBackspace,
                modifier = Modifier.size(72.dp),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_delete_left),
                    contentDescription = stringResource(CoreR.string.backspace),
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
private fun KeypadDigitButton(
    digit: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors =
            IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        modifier = Modifier.size(72.dp),
    ) {
        Text(
            text = digit.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ForgotPinDialog(
    userName: String,
    isOffline: Boolean,
    isVerifying: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onVerifyPassword: (String) -> Unit,
    onRequestRemoveAccount: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreR.string.forgot_pin_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small)) {
                Text(
                    text =
                        if (isOffline) {
                            stringResource(CoreR.string.forgot_pin_offline_desc)
                        } else {
                            stringResource(CoreR.string.forgot_pin_online_desc, userName)
                        },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!isOffline) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(CoreR.string.jellyfin_password)) },
                        singleLine = true,
                        enabled = !isVerifying,
                        isError = error != null,
                        visualTransformation =
                            if (showPassword) VisualTransformation.None
                            else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    painter =
                                        painterResource(
                                            if (showPassword) CoreR.drawable.ic_eye_off
                                            else CoreR.drawable.ic_eye,
                                        ),
                                    contentDescription =
                                        stringResource(
                                            if (showPassword) CoreR.string.hide_password
                                            else CoreR.string.show_password,
                                        ),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (error != null) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = onRequestRemoveAccount,
                    enabled = !isVerifying,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Text(
                        text = stringResource(CoreR.string.remove_account_from_device),
                        color = MaterialTheme.colorScheme.error,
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
                        Text(stringResource(CoreR.string.verify_and_remove_lock))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isVerifying) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}

fun formatDurationSeconds(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) {
        "${minutes}m ${seconds}s"
    } else {
        "${seconds}s"
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountUnlockBiometricBackdropDarkPreview() {
    FindroidTheme(darkTheme = true) {
        AccountUnlockScreenContent(
            user = dummyUser.copy(biometricEnabled = true),
            avatarModel = null,
            state =
                AccountUnlockState(
                    user = dummyUser.copy(biometricEnabled = true),
                    showBiometricBackdrop = true,
                    biometricAvailable = true,
                ),
            isDismissible = false,
            onDigitPressed = {},
            onBackspace = {},
            onLaunchBiometric = {},
            onUsePinClick = {},
            onForgotPinClick = {},
            onDismiss = {},
            onSwitchProfile = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountUnlockPinKeypadDarkPreview() {
    FindroidTheme(darkTheme = true) {
        AccountUnlockScreenContent(
            user = dummyUser,
            avatarModel = null,
            state =
                AccountUnlockState(
                    user = dummyUser,
                    enteredPin = "12",
                    showBiometricBackdrop = false,
                    biometricAvailable = true,
                    attemptsRemaining = 3,
                ),
            isDismissible = true,
            onDigitPressed = {},
            onBackspace = {},
            onLaunchBiometric = {},
            onUsePinClick = {},
            onForgotPinClick = {},
            onDismiss = {},
            onSwitchProfile = null,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountUnlockPinCooldownPreview() {
    FindroidTheme(darkTheme = true) {
        AccountUnlockScreenContent(
            user = dummyUser,
            avatarModel = null,
            state =
                AccountUnlockState(
                    user = dummyUser,
                    enteredPin = "",
                    showBiometricBackdrop = false,
                    biometricAvailable = false,
                    showForgotPin = true,
                    lockoutRemainingSeconds = 27,
                ),
            isDismissible = false,
            onDigitPressed = {},
            onBackspace = {},
            onLaunchBiometric = {},
            onUsePinClick = {},
            onForgotPinClick = {},
            onDismiss = {},
            onSwitchProfile = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ForgotPinDialogPreview() {
    FindroidTheme(darkTheme = true) {
        ForgotPinDialog(
            userName = dummyUser.name,
            isOffline = false,
            isVerifying = false,
            error = "Incorrect Jellyfin password",
            onDismiss = {},
            onVerifyPassword = {},
            onRequestRemoveAccount = {},
        )
    }
}

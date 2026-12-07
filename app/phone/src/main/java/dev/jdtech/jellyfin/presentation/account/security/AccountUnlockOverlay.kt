package dev.jdtech.jellyfin.presentation.account.security

import android.graphics.Color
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUser
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.setup.R as SetupR
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Full-screen or modal dialog unlock challenge for a PIN/biometric-protected account. When
 * biometric unlock is enabled and enrolled, starts in a clean biometric backdrop mode and launches
 * the system biometric prompt automatically.
 */
@Composable
fun AccountUnlockOverlay(
    user: User,
    isDismissible: Boolean,
    onUnlocked: (UUID) -> Unit,
    onAccountRemoved: (UUID) -> Unit,
    modifier: Modifier = Modifier,
    allowBiometric: Boolean = true,
    useDialog: Boolean = true,
    onDismiss: () -> Unit = {},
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

    val biometricPromptTitle = stringResource(CoreR.string.biometric_prompt_title, user.name)
    val biometricPromptSubtitle = stringResource(CoreR.string.biometric_prompt_subtitle)
    val usePinLabel = stringResource(CoreR.string.use_pin)

    val launchBiometric: () -> Unit = {
        val activity = context.findFragmentActivity()
        if (activity != null && biometricAvailable) {
            BiometricHelper.authenticate(
                activity = activity,
                title = biometricPromptTitle,
                subtitle = biometricPromptSubtitle,
                negativeButtonText = usePinLabel,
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

    // Derive the initial mode synchronously on first composition so biometric accounts never flash
    // the PIN keypad before LaunchedEffect runs ViewModel.initialize().
    val effectiveState =
        if (state.user?.id == user.id) {
            state
        } else {
            val now = remember(user.id) { System.currentTimeMillis() }
            val isLockedOut = user.lockoutUntilEpochMs > now
            val canUseBiometric = allowBiometric && user.biometricEnabled && biometricAvailable
            AccountUnlockState(
                user = user,
                showBiometricBackdrop = canUseBiometric && !isLockedOut,
                biometricAvailable = canUseBiometric,
                lockoutRemainingSeconds =
                    if (isLockedOut) ((user.lockoutUntilEpochMs - now + 999L) / 1000L).toInt()
                    else 0,
                showForgotPin = user.failedUnlockAttempts >= 1,
                isOffline = state.isOffline,
            )
        }

    val overlayContent: @Composable () -> Unit = {
        AccountUnlockScreenContent(
            user = effectiveState.user ?: user,
            avatarModel = effectiveState.avatarModel,
            state = effectiveState,
            isDismissible = isDismissible,
            onDigitPressed = viewModel::onDigitPressed,
            onBackspace = viewModel::onBackspace,
            onLaunchBiometric = launchBiometric,
            onUsePinClick = viewModel::switchToPinMode,
            onForgotPinClick = viewModel::openForgotDialog,
            onDismiss = onDismiss,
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

    if (isDismissible && useDialog) {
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
            if (isDismissible) {
                onDismiss()
            } else if (!state.showBiometricBackdrop && state.enteredPin.isNotEmpty()) {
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
        window.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
        )
        window.setDimAmount(0f)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes =
            window.attributes.apply {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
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
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .zIndex(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(modifier = Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
            key(user.id) {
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
                        )
                    } else {
                        PinKeypadContent(
                            userName = user.name,
                            avatarModel = avatarModel,
                            enteredPinLength = state.enteredPin.length,
                            biometricAvailable = state.biometricAvailable,
                            showForgotPin = state.showForgotPin,
                            isDismissible = isDismissible,
                            attemptsRemaining = state.attemptsRemaining,
                            lockoutRemainingSeconds = state.lockoutRemainingSeconds,
                            errorTrigger = state.errorTrigger,
                            onDigitPressed = onDigitPressed,
                            onBackspace = onBackspace,
                            onLaunchBiometric = onLaunchBiometric,
                            onForgotPinClick = onForgotPinClick,
                        )
                    }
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
) {
    Column(
        modifier =
            Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Center the identity header inside the remaining space above the bottom controls so it
        // stays optically balanced and clearly visible above the system biometric sheet.
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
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
            }
        }

        Column(
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TextButton(onClick = onUsePinClick) {
                Text(text = stringResource(CoreR.string.use_pin))
            }
            Spacer(modifier = Modifier.height(8.dp))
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
    isDismissible: Boolean,
    attemptsRemaining: Int?,
    lockoutRemainingSeconds: Int,
    errorTrigger: Int,
    onDigitPressed: (Int) -> Unit,
    onBackspace: () -> Unit,
    onLaunchBiometric: () -> Unit,
    onForgotPinClick: () -> Unit,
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useTwoColumnLayout = shouldUseTwoColumnPinLayout(maxWidth, maxHeight)
        val isCompactHeight = maxHeight < 340.dp

        val identityHeader: @Composable (Dp) -> Unit = { avatarSize ->
            UserAvatar(
                name = userName,
                imageUrl = avatarModel,
                size = avatarSize,
                isLocked = true,
                lockBadgeBorderColor = MaterialTheme.colorScheme.background,
            )
            Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 14.dp))
            Text(
                text = userName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(CoreR.string.enter_pin_to_unlock),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        val dotsAndStatus: @Composable (Dp) -> Unit = { gapBetweenDotsAndStatus ->
            PinDotsRow(
                length = 4,
                filledCount = enteredPinLength,
                isError = attemptsRemaining != null || lockoutRemainingSeconds > 0,
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            )
            Spacer(modifier = Modifier.height(gapBetweenDotsAndStatus))
            Text(
                text = statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (statusMessage.isNotEmpty()) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.height(20.dp),
            )
        }

        val forgotPinSlot: @Composable (Dp) -> Unit = { slotHeight ->
            Box(
                modifier = Modifier.height(slotHeight),
                contentAlignment = Alignment.Center,
            ) {
                if (showForgotPin) {
                    TextButton(onClick = onForgotPinClick) {
                        Text(text = stringResource(CoreR.string.forgot_pin))
                    }
                }
            }
        }

        val keypad: @Composable (LandscapeKeypadMetrics?) -> Unit = { metrics ->
            NumericPinKeypad(
                enabled = lockoutRemainingSeconds == 0,
                showBiometricButton = biometricAvailable,
                canBackspace = enteredPinLength > 0,
                onDigitPressed = onDigitPressed,
                onBackspace = onBackspace,
                onBiometricClick = onLaunchBiometric,
                buttonSize = metrics?.buttonSize ?: 72.dp,
                rowSpacing = metrics?.rowSpacing ?: 14.dp,
                columnSpacing = metrics?.columnSpacing ?: 20.dp,
            )
        }

        if (useTwoColumnLayout) {
            val metrics =
                computeLandscapeKeypadMetrics(
                    maxWidth = maxWidth,
                    maxHeight = maxHeight,
                    hasCloseButton = isDismissible,
                )
            Row(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(
                            start = 24.dp,
                            end = if (isDismissible) 56.dp else 24.dp,
                            top = 16.dp,
                            bottom = 16.dp,
                        ),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    identityHeader(if (isCompactHeight) 52.dp else 64.dp)
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 20.dp))
                    dotsAndStatus(10.dp)
                    Spacer(modifier = Modifier.height(8.dp))
                    forgotPinSlot(40.dp)
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    keypad(metrics)
                }
            }
        } else {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                identityHeader(64.dp)
                Spacer(modifier = Modifier.height(24.dp))
                dotsAndStatus(16.dp)
                Spacer(modifier = Modifier.height(20.dp))
                keypad(null)
                // Reserve a constant-height slot so showing "Forgot PIN?" never shifts the keypad.
                Spacer(modifier = Modifier.height(16.dp))
                forgotPinSlot(48.dp)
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

internal data class LandscapeKeypadMetrics(
    val buttonSize: Dp,
    val rowSpacing: Dp,
    val columnSpacing: Dp,
)

internal fun shouldUseTwoColumnPinLayout(maxWidth: Dp, maxHeight: Dp): Boolean =
    maxWidth > maxHeight && maxHeight < 680.dp && maxWidth >= 500.dp

internal fun computeLandscapeKeypadMetrics(
    maxWidth: Dp,
    maxHeight: Dp,
    hasCloseButton: Boolean,
): LandscapeKeypadMetrics {
    val endInset = if (hasCloseButton) 56.dp else 24.dp
    val availH = (maxHeight - 32.dp).coerceAtLeast(180.dp)
    val rightHalfW = ((maxWidth - 24.dp - endInset - 24.dp) * 0.5f).coerceAtLeast(180.dp)
    val rowSpacing = (availH * 0.035f).coerceIn(8.dp, 14.dp)
    val columnSpacing = (rightHalfW * 0.06f).coerceIn(12.dp, 20.dp)
    val maxBtnByH = (availH - rowSpacing * 3) / 4f
    val maxBtnByW = (rightHalfW - columnSpacing * 2) / 3f
    val buttonSize = minOf(maxBtnByH, maxBtnByW, 72.dp).coerceAtLeast(44.dp)
    return LandscapeKeypadMetrics(
        buttonSize = buttonSize,
        rowSpacing = rowSpacing,
        columnSpacing = columnSpacing,
    )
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
    buttonSize: Dp = 72.dp,
    rowSpacing: Dp = 14.dp,
    columnSpacing: Dp = 20.dp,
) {
    val haptics = LocalHapticFeedback.current
    val rows =
        listOf(
            listOf(1, 2, 3),
            listOf(4, 5, 6),
            listOf(7, 8, 9),
        )
    val isCompactButton = buttonSize < 60.dp

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(rowSpacing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(columnSpacing)) {
                row.forEach { digit ->
                    KeypadDigitButton(
                        digit = digit,
                        enabled = enabled,
                        buttonSize = buttonSize,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDigitPressed(digit)
                        },
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(columnSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBiometricButton) {
                IconButton(
                    onClick = onBiometricClick,
                    enabled = enabled,
                    modifier = Modifier.size(buttonSize),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_fingerprint),
                        contentDescription = stringResource(CoreR.string.biometric_unlock_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(if (isCompactButton) 22.dp else 28.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(buttonSize))
            }

            KeypadDigitButton(
                digit = 0,
                enabled = enabled,
                buttonSize = buttonSize,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDigitPressed(0)
                },
            )

            IconButton(
                onClick = onBackspace,
                enabled = enabled && canBackspace,
                modifier = Modifier.size(buttonSize),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_delete_left),
                    contentDescription = stringResource(CoreR.string.backspace),
                    modifier = Modifier.size(if (isCompactButton) 22.dp else 26.dp),
                )
            }
        }
    }
}

@Composable
private fun KeypadDigitButton(
    digit: Int,
    enabled: Boolean,
    buttonSize: Dp,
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
        modifier = Modifier.size(buttonSize),
    ) {
        Text(
            text = digit.toString(),
            style =
                if (buttonSize < 60.dp) MaterialTheme.typography.titleLarge
                else MaterialTheme.typography.headlineSmall,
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ForgotPinDialogContent(
            userName = userName,
            isOffline = isOffline,
            isVerifying = isVerifying,
            error = error,
            onDismiss = onDismiss,
            onVerifyPassword = onVerifyPassword,
            onRequestRemoveAccount = onRequestRemoveAccount,
        )
    }
}

@Composable
private fun ForgotPinDialogContent(
    userName: String,
    isOffline: Boolean,
    isVerifying: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onVerifyPassword: (String) -> Unit,
    onRequestRemoveAccount: () -> Unit,
) {
    val passwordState = rememberTextFieldState()
    var showPassword by remember { mutableStateOf(false) }

    Surface(
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).widthIn(max = 400.dp),
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text(
                text = stringResource(CoreR.string.forgot_pin_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = AlertDialogDefaults.titleContentColor,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text =
                    if (isOffline) {
                        stringResource(CoreR.string.forgot_pin_offline_desc)
                    } else {
                        stringResource(CoreR.string.forgot_pin_online_desc, userName)
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = AlertDialogDefaults.textContentColor,
            )

            if (!isOffline) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedSecureTextField(
                    state = passwordState,
                    label = { Text(stringResource(CoreR.string.jellyfin_password)) },
                    enabled = !isVerifying,
                    isError = error != null,
                    textObfuscationMode =
                        if (showPassword) TextObfuscationMode.Visible
                        else TextObfuscationMode.Hidden,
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
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss, enabled = !isVerifying) {
                        Text(stringResource(CoreR.string.cancel))
                    }
                    Button(
                        onClick = { onVerifyPassword(passwordState.text.toString()) },
                        enabled = !isVerifying,
                        shape = CircleShape,
                    ) {
                        if (isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(
                                text = stringResource(CoreR.string.verify_and_remove_lock),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    Text(
                        text = stringResource(SetupR.string.or),
                        color = DividerDefaults.color,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            } else {
                Spacer(modifier = Modifier.height(20.dp))
            }

            Button(
                onClick = onRequestRemoveAccount,
                enabled = !isVerifying,
                shape = CircleShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Text(text = stringResource(CoreR.string.remove_account_from_device))
            }

            if (isOffline) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onDismiss, enabled = !isVerifying) {
                        Text(stringResource(CoreR.string.cancel))
                    }
                }
            }
        }
    }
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
        )
    }
}

@Preview(showBackground = true, widthDp = 840, heightDp = 390)
@Composable
private fun AccountUnlockPinKeypadLandscapePreview() {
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
                    showForgotPin = true,
                ),
            isDismissible = true,
            onDigitPressed = {},
            onBackspace = {},
            onLaunchBiometric = {},
            onUsePinClick = {},
            onForgotPinClick = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 640, heightDp = 320)
@Composable
private fun AccountUnlockPinKeypadCompactLandscapePreview() {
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
                    showForgotPin = true,
                ),
            isDismissible = true,
            onDigitPressed = {},
            onBackspace = {},
            onLaunchBiometric = {},
            onUsePinClick = {},
            onForgotPinClick = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ForgotPinDialogPreview() {
    FindroidTheme(darkTheme = true) {
        Box(
            modifier =
                Modifier.background(MaterialTheme.colorScheme.background).padding(vertical = 24.dp),
        ) {
            ForgotPinDialogContent(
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
}

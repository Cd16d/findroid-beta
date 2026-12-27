package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.account.AccountMessageKey
import dev.jdtech.jellyfin.desktop.account.AccountPasswordError
import dev.jdtech.jellyfin.desktop.account.DesktopAccountManagementEvent
import dev.jdtech.jellyfin.desktop.account.DesktopAccountManagementState
import dev.jdtech.jellyfin.desktop.account.DesktopAccountManagementViewModel
import dev.jdtech.jellyfin.desktop.components.DesktopAccountUnlockOverlay
import dev.jdtech.jellyfin.desktop.components.DesktopPinSetupDialog
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.account_biometric_enable_prompt
import dev.jdtech.jellyfin.desktop.resources.account_biometric_unlock
import dev.jdtech.jellyfin.desktop.resources.account_biometric_unlock_sub
import dev.jdtech.jellyfin.desktop.resources.account_lock_timeout
import dev.jdtech.jellyfin.desktop.resources.account_lock_timeout_1m
import dev.jdtech.jellyfin.desktop.resources.account_lock_timeout_5m
import dev.jdtech.jellyfin.desktop.resources.account_lock_timeout_immediate
import dev.jdtech.jellyfin.desktop.resources.account_lock_timeout_never
import dev.jdtech.jellyfin.desktop.resources.account_manage_title
import dev.jdtech.jellyfin.desktop.resources.account_offline_unavailable
import dev.jdtech.jellyfin.desktop.resources.account_password_change
import dev.jdtech.jellyfin.desktop.resources.account_password_change_sub
import dev.jdtech.jellyfin.desktop.resources.account_password_confirm_label
import dev.jdtech.jellyfin.desktop.resources.account_password_current_label
import dev.jdtech.jellyfin.desktop.resources.account_password_empty
import dev.jdtech.jellyfin.desktop.resources.account_password_incorrect
import dev.jdtech.jellyfin.desktop.resources.account_password_mismatch
import dev.jdtech.jellyfin.desktop.resources.account_password_new_label
import dev.jdtech.jellyfin.desktop.resources.account_password_section
import dev.jdtech.jellyfin.desktop.resources.account_password_update_btn
import dev.jdtech.jellyfin.desktop.resources.account_password_update_failed
import dev.jdtech.jellyfin.desktop.resources.account_password_updated
import dev.jdtech.jellyfin.desktop.resources.account_password_verify_btn
import dev.jdtech.jellyfin.desktop.resources.account_password_verify_failed
import dev.jdtech.jellyfin.desktop.resources.account_photo_change
import dev.jdtech.jellyfin.desktop.resources.account_photo_remove
import dev.jdtech.jellyfin.desktop.resources.account_photo_remove_confirm_desc
import dev.jdtech.jellyfin.desktop.resources.account_photo_remove_confirm_title
import dev.jdtech.jellyfin.desktop.resources.account_photo_removed
import dev.jdtech.jellyfin.desktop.resources.account_photo_select_title
import dev.jdtech.jellyfin.desktop.resources.account_photo_update_failed
import dev.jdtech.jellyfin.desktop.resources.account_photo_updated
import dev.jdtech.jellyfin.desktop.resources.account_pin_change
import dev.jdtech.jellyfin.desktop.resources.account_pin_lock
import dev.jdtech.jellyfin.desktop.resources.account_pin_lock_disabled_sub
import dev.jdtech.jellyfin.desktop.resources.account_pin_lock_enabled_sub
import dev.jdtech.jellyfin.desktop.resources.account_security_section
import dev.jdtech.jellyfin.desktop.resources.account_sign_out
import dev.jdtech.jellyfin.desktop.resources.account_sign_out_confirm_desc
import dev.jdtech.jellyfin.desktop.resources.account_sign_out_confirm_title
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_camera
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_eye
import dev.jdtech.jellyfin.desktop.resources.ic_eye_off
import dev.jdtech.jellyfin.desktop.resources.ic_fingerprint
import dev.jdtech.jellyfin.desktop.resources.ic_key
import dev.jdtech.jellyfin.desktop.resources.ic_lock
import dev.jdtech.jellyfin.desktop.resources.ic_log_out
import dev.jdtech.jellyfin.desktop.resources.ic_trash
import dev.jdtech.jellyfin.desktop.resources.setup_back
import dev.jdtech.jellyfin.desktop.resources.setup_hide_password
import dev.jdtech.jellyfin.desktop.resources.setup_show_password
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.platform.Logger
import java.awt.FileDialog
import java.awt.Frame
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

private const val ACCOUNT_MGMT_TAG = "DesktopAccountMgmtUI"
private const val MAX_AVATAR_PX = 512

private enum class PendingPinVerification {
    CHANGE_PIN,
    DISABLE_PIN,
}

/**
 * Desktop Account Management screen supporting avatar upload/removal, Jellyfin password changes,
 * local 4-digit PIN lock setup/change/disable, auto-lock timeout, and signing out from the device.
 */
@Composable
fun DesktopAccountManagementScreen(
    userId: Uuid,
    onBack: () -> Unit,
    showInlineBackButton: Boolean = true,
    viewModel: DesktopAccountManagementViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showRemovePhotoConfirm by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var pendingPinVerification by remember { mutableStateOf<PendingPinVerification?>(null) }

    val selectPhotoTitle = stringResource(Res.string.account_photo_select_title)
    val biometricEnablePrompt = stringResource(Res.string.account_biometric_enable_prompt)

    LaunchedEffect(userId) { viewModel.load(userId) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DesktopAccountManagementEvent.ShowMessage -> {
                    val res =
                        when (event.key) {
                            AccountMessageKey.PHOTO_UPDATED -> Res.string.account_photo_updated
                            AccountMessageKey.PHOTO_REMOVED -> Res.string.account_photo_removed
                            AccountMessageKey.PHOTO_UPDATE_FAILED ->
                                Res.string.account_photo_update_failed
                            AccountMessageKey.PASSWORD_UPDATED ->
                                Res.string.account_password_updated
                        }
                    scope.launch { snackbarHostState.showSnackbar(getString(res)) }
                }
                DesktopAccountManagementEvent.PasswordUpdated -> {
                    showChangePasswordDialog = false
                }
                DesktopAccountManagementEvent.SignedOutBack -> onBack()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DesktopAccountManagementContent(
            state = state,
            snackbarHostState = snackbarHostState,
            showInlineBackButton = showInlineBackButton,
            onBack = onBack,
            onChangePhoto = {
                viewModel.suppressNextBackgroundLock()
                val file =
                    pickAvatarImageFile(selectPhotoTitle) ?: return@DesktopAccountManagementContent
                val jpeg = loadAndCropAvatarToJpeg(file)
                if (jpeg != null) {
                    viewModel.uploadAvatar(jpeg)
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            getString(Res.string.account_photo_update_failed),
                        )
                    }
                }
            },
            onRemovePhoto = { showRemovePhotoConfirm = true },
            onTogglePin = { enabled ->
                if (enabled) {
                    showPinSetupDialog = true
                } else {
                    pendingPinVerification = PendingPinVerification.DISABLE_PIN
                }
            },
            onChangePin = { pendingPinVerification = PendingPinVerification.CHANGE_PIN },
            onToggleBiometric = { enabled ->
                viewModel.setBiometricEnabled(enabled, biometricEnablePrompt)
            },
            onSelectTimeout = viewModel::setLockTimeout,
            onChangePassword = {
                viewModel.resetPasswordFlow()
                showChangePasswordDialog = true
            },
            onSignOut = { showSignOutConfirm = true },
        )

        val currentUser = state.user
        if (pendingPinVerification != null && currentUser != null && currentUser.isLocked) {
            DesktopAccountUnlockOverlay(
                user = currentUser,
                isDismissible = true,
                onUnlocked = {
                    val action = pendingPinVerification
                    pendingPinVerification = null
                    when (action) {
                        PendingPinVerification.CHANGE_PIN -> showPinSetupDialog = true
                        PendingPinVerification.DISABLE_PIN -> viewModel.disablePin()
                        null -> Unit
                    }
                },
                onAccountRemoved = {
                    pendingPinVerification = null
                    onBack()
                },
                onDismiss = { pendingPinVerification = null },
            )
        }

        if (showPinSetupDialog) {
            DesktopPinSetupDialog(
                onDismiss = { showPinSetupDialog = false },
                onPinConfirmed = { pin ->
                    showPinSetupDialog = false
                    viewModel.setPin(pin)
                },
            )
        }
    }

    if (showRemovePhotoConfirm) {
        AlertDialog(
            onDismissRequest = { showRemovePhotoConfirm = false },
            title = { Text(stringResource(Res.string.account_photo_remove_confirm_title)) },
            text = { Text(stringResource(Res.string.account_photo_remove_confirm_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        showRemovePhotoConfirm = false
                        viewModel.deleteAvatar()
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.account_photo_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemovePhotoConfirm = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            step = state.passwordStep,
            isLoading = state.isUpdatingPassword,
            error = state.passwordError,
            onDismiss = {
                if (!state.isUpdatingPassword) {
                    viewModel.resetPasswordFlow()
                    showChangePasswordDialog = false
                }
            },
            onVerifyCurrent = { current -> viewModel.verifyCurrentPassword(current) },
            onUpdatePassword = { newPw, confirmPw ->
                viewModel.changePassword(newPw, confirmPw)
            },
            onClearError = viewModel::clearPasswordError,
        )
    }

    if (showSignOutConfirm && state.user != null) {
        val user = state.user!!
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text(stringResource(Res.string.account_sign_out_confirm_title, user.name)) },
            text = { Text(stringResource(Res.string.account_sign_out_confirm_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        viewModel.signOutFromDevice()
                    },
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.account_sign_out))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DesktopAccountManagementContent(
    state: DesktopAccountManagementState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onChangePhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onTogglePin: (Boolean) -> Unit,
    onChangePin: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSelectTimeout: (AccountLockTimeout) -> Unit,
    onChangePassword: () -> Unit,
    onSignOut: () -> Unit,
    showInlineBackButton: Boolean = true,
) {
    val user = state.user
    var timeoutMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Row(
                    modifier =
                        if (showInlineBackButton) Modifier
                        else Modifier.padding(start = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showInlineBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_arrow_left),
                                contentDescription = stringResource(Res.string.setup_back),
                            )
                        }
                    }
                    Text(
                        text = stringResource(Res.string.account_manage_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (user != null) {
                    // Profile & Avatar Card
                    Surface(
                        shape = CentralShapes.ExtraLargeCard,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                UserAvatar(
                                    name = user.name,
                                    imageUrl = state.avatarModel,
                                    size = 96.dp,
                                    isLocked = user.isLocked,
                                )
                                if (state.isBusyPhoto) {
                                    CircularProgressIndicator(modifier = Modifier.size(36.dp))
                                }
                            }
                            Text(
                                text = user.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (state.serverName.isNotBlank()) {
                                Text(
                                    text = state.serverName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilledTonalButton(
                                    onClick = onChangePhoto,
                                    enabled = !state.isOffline && !state.isBusyPhoto,
                                    shape = CircleShape,
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_camera),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(stringResource(Res.string.account_photo_change))
                                }
                                if (state.hasProfilePhoto) {
                                    OutlinedButton(
                                        onClick = onRemovePhoto,
                                        enabled = !state.isOffline && !state.isBusyPhoto,
                                        shape = CircleShape,
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_trash),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text(stringResource(Res.string.account_photo_remove))
                                    }
                                }
                            }
                        }
                    }

                    // Security Section
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(Res.string.account_security_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
                        )
                        val showBiometricRow = user.isLocked && state.isBiometricAvailable
                        val securityItemCount =
                            when {
                                !user.isLocked -> 1
                                showBiometricRow -> 4
                                else -> 3
                            }
                        Surface(
                            shape = CentralShapes.getGroupShape(0, securityItemCount),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_lock),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_pin_lock),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text =
                                            stringResource(
                                                if (user.isLocked) {
                                                    Res.string.account_pin_lock_enabled_sub
                                                } else {
                                                    Res.string.account_pin_lock_disabled_sub
                                                },
                                            ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = user.isLocked, onCheckedChange = onTogglePin)
                            }
                        }

                        if (user.isLocked) {
                            Surface(
                                shape = CentralShapes.getGroupShape(1, securityItemCount),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().clickable { onChangePin() },
                            ) {
                                Row(
                                    modifier =
                                        Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_key),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.account_pin_change),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            if (showBiometricRow) {
                                Surface(
                                    shape = CentralShapes.getGroupShape(2, securityItemCount),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier =
                                            Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_fingerprint),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text =
                                                    stringResource(
                                                        Res.string.account_biometric_unlock,
                                                    ),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Text(
                                                text =
                                                    stringResource(
                                                        Res.string.account_biometric_unlock_sub,
                                                    ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(
                                            checked = user.biometricEnabled,
                                            enabled = !state.isVerifyingBiometric,
                                            onCheckedChange = onToggleBiometric,
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape =
                                    CentralShapes.getGroupShape(
                                        if (showBiometricRow) 3 else 2,
                                        securityItemCount,
                                    ),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier =
                                        Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.account_lock_timeout),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                                    )
                                    Box {
                                        OutlinedButton(
                                            onClick = { timeoutMenuExpanded = true },
                                            shape = CircleShape,
                                        ) {
                                            Text(timeoutLabel(user.resolvedLockTimeout))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Icon(
                                                painter =
                                                    painterResource(Res.drawable.ic_chevron_down),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = timeoutMenuExpanded,
                                            onDismissRequest = { timeoutMenuExpanded = false },
                                        ) {
                                            AccountLockTimeout.entries.forEach { option ->
                                                DropdownMenuItem(
                                                    text = { Text(timeoutLabel(option)) },
                                                    onClick = {
                                                        timeoutMenuExpanded = false
                                                        onSelectTimeout(option)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Password Section
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(Res.string.account_password_section),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
                        )
                        Surface(
                            shape = CentralShapes.GroupSingle,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable(
                                        enabled = !state.isOffline,
                                        onClick = onChangePassword,
                                    ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_key),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(Res.string.account_password_change),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text =
                                            stringResource(
                                                if (state.isOffline) {
                                                    Res.string.account_offline_unavailable
                                                } else {
                                                    Res.string.account_password_change_sub
                                                },
                                            ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    // Sign Out Section
                    Surface(
                        shape = CentralShapes.GroupSingle,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onSignOut),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_log_out),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(Res.string.account_sign_out),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ChangePasswordDialog(
    step: Int,
    isLoading: Boolean,
    error: AccountPasswordError?,
    onDismiss: () -> Unit,
    onVerifyCurrent: (String) -> Unit,
    onUpdatePassword: (String, String) -> Unit,
    onClearError: () -> Unit,
) {
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val errorText =
        when (error) {
            AccountPasswordError.INCORRECT_CURRENT ->
                stringResource(Res.string.account_password_incorrect)
            AccountPasswordError.VERIFICATION_FAILED ->
                stringResource(Res.string.account_password_verify_failed)
            AccountPasswordError.EMPTY -> stringResource(Res.string.account_password_empty)
            AccountPasswordError.MISMATCH -> stringResource(Res.string.account_password_mismatch)
            AccountPasswordError.UPDATE_FAILED ->
                stringResource(Res.string.account_password_update_failed)
            null -> null
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.account_password_change)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val visual =
                    if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
                val toggleIcon: @Composable () -> Unit = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            painter =
                                painterResource(
                                    if (showPassword) Res.drawable.ic_eye_off
                                    else Res.drawable.ic_eye,
                                ),
                            contentDescription =
                                stringResource(
                                    if (showPassword) Res.string.setup_hide_password
                                    else Res.string.setup_show_password,
                                ),
                        )
                    }
                }
                if (step == 1) {
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = {
                            currentPassword = it
                            onClearError()
                        },
                        label = { Text(stringResource(Res.string.account_password_current_label)) },
                        singleLine = true,
                        visualTransformation = visual,
                        trailingIcon = toggleIcon,
                        isError = errorText != null,
                        supportingText = errorText?.let { { Text(it) } },
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = {
                            newPassword = it
                            onClearError()
                        },
                        label = { Text(stringResource(Res.string.account_password_new_label)) },
                        singleLine = true,
                        visualTransformation = visual,
                        trailingIcon = toggleIcon,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            onClearError()
                        },
                        label = { Text(stringResource(Res.string.account_password_confirm_label)) },
                        singleLine = true,
                        visualTransformation = visual,
                        isError = errorText != null,
                        supportingText = errorText?.let { { Text(it) } },
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (step == 1) onVerifyCurrent(currentPassword)
                    else onUpdatePassword(newPassword, confirmPassword)
                },
                enabled =
                    !isLoading &&
                        if (step == 1) currentPassword.isNotBlank()
                        else newPassword.isNotBlank() && confirmPassword.isNotBlank(),
                shape = CircleShape,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(
                        stringResource(
                            if (step == 1) Res.string.account_password_verify_btn
                            else Res.string.account_password_update_btn,
                        ),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isLoading) {
                Text(stringResource(Res.string.cancel))
            }
        },
    )
}

@Composable
private fun timeoutLabel(timeout: AccountLockTimeout): String =
    when (timeout) {
        AccountLockTimeout.IMMEDIATE -> stringResource(Res.string.account_lock_timeout_immediate)
        AccountLockTimeout.ONE_MINUTE -> stringResource(Res.string.account_lock_timeout_1m)
        AccountLockTimeout.FIVE_MINUTES -> stringResource(Res.string.account_lock_timeout_5m)
        AccountLockTimeout.NEVER -> stringResource(Res.string.account_lock_timeout_never)
    }

private fun pickAvatarImageFile(dialogTitle: String): File? = runCatching {
    val dialog = FileDialog(null as Frame?, dialogTitle, FileDialog.LOAD)
    dialog.setFilenameFilter { _, name ->
        val lower = name.lowercase(Locale.ROOT)
        lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".png") ||
            lower.endsWith(".webp")
    }
    dialog.isVisible = true
    val fileName = dialog.file ?: return@runCatching null
    val dir = dialog.directory ?: return@runCatching null
    File(dir, fileName).takeIf { it.isFile }
}
    .onFailure { Logger.w(ACCOUNT_MGMT_TAG, "Failed to open avatar image picker", it) }
    .getOrNull()

/**
 * Loads an image file, center-crops it to a square, scales it down to at most [maxSizePx], and
 * encodes it as an RGB JPEG suitable for Jellyfin's `POST /UserImage` endpoint.
 */
internal fun loadAndCropAvatarToJpeg(file: File, maxSizePx: Int = MAX_AVATAR_PX): ByteArray? =
    runCatching {
        val source = ImageIO.read(file) ?: return@runCatching null
        encodeCroppedAvatarJpeg(source, maxSizePx)
    }
    .onFailure { Logger.w(ACCOUNT_MGMT_TAG, "Failed to decode/crop avatar image", it) }
    .getOrNull()

internal fun encodeCroppedAvatarJpeg(
    source: BufferedImage,
    maxSizePx: Int = MAX_AVATAR_PX,
): ByteArray {
    val side = minOf(source.width, source.height).coerceAtLeast(1)
    val cropX = (source.width - side) / 2
    val cropY = (source.height - side) / 2
    val targetSize = minOf(side, maxSizePx).coerceAtLeast(1)
    val out = BufferedImage(targetSize, targetSize, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    try {
        g.setRenderingHint(
            RenderingHints.KEY_INTERPOLATION,
            RenderingHints.VALUE_INTERPOLATION_BILINEAR,
        )
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.drawImage(
            source,
            0,
            0,
            targetSize,
            targetSize,
            cropX,
            cropY,
            cropX + side,
            cropY + side,
            null,
        )
    } finally {
        g.dispose()
    }
    return ByteArrayOutputStream().use { baos ->
        check(ImageIO.write(out, "jpg", baos)) { "No JPEG writer available" }
        baos.toByteArray()
    }
}

@Preview
@Composable
private fun DesktopAccountManagementUnlockedPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopAccountManagementContent(
            state =
                DesktopAccountManagementState(
                    user = User(id = Uuid.random(), name = "David", serverId = "s1"),
                    serverName = "Home Jellyfin",
                    hasProfilePhoto = false,
                ),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onChangePhoto = {},
            onRemovePhoto = {},
            onTogglePin = {},
            onChangePin = {},
            onToggleBiometric = {},
            onSelectTimeout = {},
            onChangePassword = {},
            onSignOut = {},
        )
    }
}

@Preview
@Composable
private fun DesktopAccountManagementPinEnabledPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopAccountManagementContent(
            state =
                DesktopAccountManagementState(
                    user =
                        User(
                            id = Uuid.random(),
                            name = "Alice",
                            serverId = "s1",
                            lockType = "PIN",
                            lockHash = "hash",
                            lockSalt = "salt",
                            biometricEnabled = true,
                            lockTimeout = AccountLockTimeout.FIVE_MINUTES.name,
                        ),
                    serverName = "Home Jellyfin",
                    hasProfilePhoto = true,
                    isBiometricAvailable = true,
                ),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            onChangePhoto = {},
            onRemovePhoto = {},
            onTogglePin = {},
            onChangePin = {},
            onToggleBiometric = {},
            onSelectTimeout = {},
            onChangePassword = {},
            onSignOut = {},
        )
    }
}

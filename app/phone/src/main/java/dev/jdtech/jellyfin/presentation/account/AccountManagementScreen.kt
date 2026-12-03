package dev.jdtech.jellyfin.presentation.account

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUser
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.presentation.account.components.AvatarCropDialog
import dev.jdtech.jellyfin.presentation.account.security.AccountUnlockOverlay
import dev.jdtech.jellyfin.presentation.account.security.BiometricAvailability
import dev.jdtech.jellyfin.presentation.account.security.BiometricHelper
import dev.jdtech.jellyfin.presentation.account.security.PinSetupDialog
import dev.jdtech.jellyfin.presentation.account.security.findFragmentActivity
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.plus
import dev.jdtech.jellyfin.presentation.utils.rememberBottomSheetSafePadding
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private enum class PendingPinVerification {
    CHANGE_PIN,
    DISABLE_PIN,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountManagementScreen(
    userId: UUID,
    navigateBack: () -> Unit,
    viewModel: AccountManagementViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showPhotoSourceSheet by remember { mutableStateOf(false) }
    var showRemovePhotoConfirm by remember { mutableStateOf(false) }
    var showChangePasswordSheet by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var pendingPinVerification by remember { mutableStateOf<PendingPinVerification?>(null) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(userId) { viewModel.load(userId) }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is AccountManagementEvent.ShowMessage -> {
                val msg = resources.getString(event.messageResId)
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
            AccountManagementEvent.PasswordUpdated -> {
                showChangePasswordSheet = false
            }
            AccountManagementEvent.SignedOutBack -> navigateBack()
        }
    }

    val galleryLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                pendingCropUri = uri
            }
        }

    val cameraLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val captured = pendingCameraUri
            pendingCameraUri = null
            if (success && captured != null) {
                pendingCropUri = captured
            }
        }

    val launchGallery: () -> Unit = {
        viewModel.suppressNextBackgroundLock()
        galleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val launchCamera: () -> Unit = {
        val dir = File(context.cacheDir, "avatar_captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        viewModel.suppressNextBackgroundLock()
        cameraLauncher.launch(uri)
    }

    val biometricSetupTitle = stringResource(CoreR.string.biometric_setup_title)
    val biometricSetupSubtitle = stringResource(CoreR.string.biometric_setup_subtitle)
    val cancelLabel = stringResource(CoreR.string.cancel)

    AccountManagementLayout(
        state = state,
        snackbarHostState = snackbarHostState,
        navigateBack = navigateBack,
        onChangePhotoClick = { showPhotoSourceSheet = true },
        onRemovePhotoClick = { showRemovePhotoConfirm = true },
        onSetOrChangePinClick = {
            if (state.user?.isLocked == true) {
                pendingPinVerification = PendingPinVerification.CHANGE_PIN
            } else {
                showPinSetupDialog = true
            }
        },
        onDisablePinClick = { pendingPinVerification = PendingPinVerification.DISABLE_PIN },
        onToggleBiometric = { enable ->
            if (!enable) {
                viewModel.setBiometricEnabled(false)
            } else {
                val activity = context.findFragmentActivity()
                if (activity != null) {
                    BiometricHelper.authenticate(
                        activity = activity,
                        title = biometricSetupTitle,
                        subtitle = biometricSetupSubtitle,
                        negativeButtonText = cancelLabel,
                        onSuccess = { viewModel.setBiometricEnabled(true) },
                        onUsePin = {},
                        onCancelled = {},
                        onError = {},
                    )
                }
            }
        },
        onTimeoutSelected = viewModel::setLockTimeout,
        onChangePasswordClick = {
            viewModel.resetPasswordFlow()
            showChangePasswordSheet = true
        },
        onSignOutClick = { showSignOutConfirm = true },
    )

    if (showPhotoSourceSheet) {
        val safePadding = rememberBottomSheetSafePadding()
        ModalBottomSheet(
            onDismissRequest = { showPhotoSourceSheet = false },
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) {
            PhotoSourceSheetContent(
                onGalleryClick = {
                    showPhotoSourceSheet = false
                    launchGallery()
                },
                onCameraClick = {
                    showPhotoSourceSheet = false
                    launchCamera()
                },
                modifier =
                    Modifier.padding(
                        start = safePadding.start,
                        end = safePadding.end,
                        bottom = safePadding.bottom + MaterialTheme.spacings.medium,
                    ),
            )
        }
    }

    pendingCropUri?.let { uri ->
        AvatarCropDialog(
            imageUri = uri,
            onDismiss = { pendingCropUri = null },
            onCropped = { bytes ->
                pendingCropUri = null
                viewModel.uploadAvatar(bytes)
            },
        )
    }

    if (showRemovePhotoConfirm) {
        AlertDialog(
            onDismissRequest = { showRemovePhotoConfirm = false },
            title = { Text(stringResource(CoreR.string.remove_photo_confirm_title)) },
            text = { Text(stringResource(CoreR.string.remove_photo_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemovePhotoConfirm = false
                        viewModel.deleteAvatar()
                    },
                ) {
                    Text(
                        text = stringResource(CoreR.string.remove),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemovePhotoConfirm = false }) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }

    if (showPinSetupDialog) {
        PinSetupDialog(
            onDismiss = { showPinSetupDialog = false },
            onPinConfirmed = { pin ->
                showPinSetupDialog = false
                viewModel.setPin(pin)
            },
        )
    }

    pendingPinVerification?.let { action ->
        val user = state.user
        if (user != null) {
            AccountUnlockOverlay(
                user = user,
                isDismissible = true,
                onUnlocked = {
                    pendingPinVerification = null
                    when (action) {
                        PendingPinVerification.CHANGE_PIN -> showPinSetupDialog = true
                        PendingPinVerification.DISABLE_PIN -> viewModel.disablePin()
                    }
                },
                onAccountRemoved = {
                    pendingPinVerification = null
                    navigateBack()
                },
                onDismiss = { pendingPinVerification = null },
            )
        }
    }

    if (showChangePasswordSheet) {
        ChangePasswordBottomSheet(
            step = state.passwordStep,
            isLoading = state.isUpdatingPassword,
            errorResId = state.passwordError,
            onClearError = viewModel::clearPasswordError,
            onDismissRequest = {
                viewModel.resetPasswordFlow()
                showChangePasswordSheet = false
            },
            onVerifyCurrentPassword = viewModel::verifyCurrentPassword,
            onSubmitNewPassword = viewModel::changePassword,
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text(stringResource(CoreR.string.remove_account_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        CoreR.string.remove_account_confirm_message,
                        state.user?.name.orEmpty(),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        viewModel.signOutFromDevice()
                    },
                ) {
                    Text(
                        text = stringResource(CoreR.string.remove),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountManagementLayout(
    state: AccountManagementState,
    snackbarHostState: SnackbarHostState,
    navigateBack: () -> Unit,
    onChangePhotoClick: () -> Unit,
    onRemovePhotoClick: () -> Unit,
    onSetOrChangePinClick: () -> Unit,
    onDisablePinClick: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onTimeoutSelected: (AccountLockTimeout) -> Unit,
    onChangePasswordClick: () -> Unit,
    onSignOutClick: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val user = state.user

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(CoreR.string.manage_account_title)) },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_arrow_left),
                            contentDescription = stringResource(CoreR.string.back),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(MaterialTheme.spacings.default) + innerPadding,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.large),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "profile_header") {
                Column(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(modifier = Modifier.size(96.dp)) {
                        UserAvatar(
                            name = user?.name.orEmpty(),
                            imageUrl = state.avatarModel,
                            size = 96.dp,
                            onClick =
                                if (!state.isOffline && !state.isBusyPhoto) onChangePhotoClick
                                else null,
                        )
                        if (state.isBusyPhoto) {
                            Box(
                                modifier =
                                    Modifier.fillMaxSize()
                                        .background(
                                            MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f),
                                            CircleShape,
                                        ),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.5.dp,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = user?.name.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (state.serverName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.serverName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = onChangePhotoClick,
                            enabled = !state.isOffline && !state.isBusyPhoto,
                            shape = CircleShape,
                        ) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_camera),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text =
                                    stringResource(
                                        if (state.hasProfilePhoto) CoreR.string.change_photo
                                        else CoreR.string.add_photo,
                                    ),
                            )
                        }

                        if (state.hasProfilePhoto) {
                            OutlinedButton(
                                onClick = onRemovePhotoClick,
                                enabled = !state.isOffline && !state.isBusyPhoto,
                                shape = CircleShape,
                            ) {
                                Text(stringResource(CoreR.string.remove_photo))
                            }
                        }
                    }

                    if (state.isOffline) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(CoreR.string.offline_account_server_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item(key = "app_security") {
                val isLocked = user?.isLocked == true
                val biometricRowEnabled =
                    isLocked && state.biometricAvailability == BiometricAvailability.AVAILABLE
                val biometricSummary =
                    when {
                        !isLocked -> stringResource(CoreR.string.biometric_requires_pin_summary)
                        state.biometricAvailability == BiometricAvailability.NOT_ENROLLED ->
                            stringResource(CoreR.string.biometric_not_enrolled_summary)
                        state.biometricAvailability == BiometricAvailability.UNAVAILABLE ->
                            stringResource(CoreR.string.biometric_unavailable_summary)
                        else -> stringResource(CoreR.string.biometric_unlock_summary)
                    }
                val timeout = user?.resolvedLockTimeout ?: AccountLockTimeout.IMMEDIATE

                Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    SectionLabel(stringResource(CoreR.string.app_security_section))
                    Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))

                    // PIN Row
                    val securityRowsCount = if (isLocked) 4 else 3
                    Surface(
                        shape = CentralShapes.getGroupShape(0, securityRowsCount),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable(onClick = onSetOrChangePinClick)
                                    .padding(MaterialTheme.spacings.medium),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_lock),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text =
                                        stringResource(
                                            if (isLocked) CoreR.string.change_pin
                                            else CoreR.string.set_up_pin,
                                        ),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text =
                                        stringResource(
                                            if (isLocked) CoreR.string.account_pin_enabled_summary
                                            else CoreR.string.account_pin_disabled_summary,
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (isLocked) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Surface(
                            shape = CentralShapes.getGroupShape(1, securityRowsCount),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .clickable(onClick = onDisablePinClick)
                                        .padding(MaterialTheme.spacings.medium),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(CoreR.drawable.ic_unlock),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                                Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                                Text(
                                    text = stringResource(CoreR.string.disable_pin),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    val biometricIdx = if (isLocked) 2 else 1
                    Surface(
                        shape = CentralShapes.getGroupShape(biometricIdx, securityRowsCount),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .alpha(if (biometricRowEnabled) 1f else 0.6f)
                                    .clickable(enabled = biometricRowEnabled) {
                                        onToggleBiometric(!(user?.biometricEnabled ?: false))
                                    }
                                    .padding(MaterialTheme.spacings.medium),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_fingerprint),
                                contentDescription = null,
                                tint =
                                    if (biometricRowEnabled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(CoreR.string.biometric_unlock_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = biometricSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                            Switch(
                                checked = user?.biometricEnabled == true && isLocked,
                                onCheckedChange = onToggleBiometric,
                                enabled = biometricRowEnabled,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    val timeoutIdx = if (isLocked) 3 else 2
                    val timeoutOptions = AccountLockTimeout.entries
                    val committedTimeoutIndex = timeoutOptions.indexOf(timeout).coerceAtLeast(0)
                    var sliderIndex by
                        remember(committedTimeoutIndex) { mutableIntStateOf(committedTimeoutIndex) }
                    val displayedTimeout = timeoutOptions[sliderIndex]
                    Surface(
                        shape = CentralShapes.getGroupShape(timeoutIdx, securityRowsCount),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .alpha(if (isLocked) 1f else 0.6f)
                                    .padding(MaterialTheme.spacings.medium),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(CoreR.drawable.ic_hourglass),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(CoreR.string.auto_lock_timeout_title),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = stringResource(timeoutLabelRes(displayedTimeout)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            val sliderValueRange = 0f..timeoutOptions.lastIndex.toFloat()
                            val sliderSteps = timeoutOptions.size - 2
                            val timeoutSliderState =
                                remember(sliderSteps, sliderValueRange) {
                                    SliderState(
                                        value = sliderIndex.toFloat(),
                                        steps = sliderSteps,
                                        trackRange = sliderValueRange,
                                    )
                                }
                            timeoutSliderState.value = sliderIndex.toFloat()
                            Slider(
                                state = timeoutSliderState,
                                onValueChange = { raw ->
                                    val snapped =
                                        raw.roundToInt().coerceIn(0, timeoutOptions.lastIndex)
                                    if (snapped != sliderIndex) {
                                        sliderIndex = snapped
                                        onTimeoutSelected(timeoutOptions[snapped])
                                    }
                                },
                                enabled = isLocked,
                                track = { state ->
                                    SliderDefaults.Track(
                                        sliderState = state,
                                        enabled = isLocked,
                                        drawTick = { offset, color ->
                                            val isAtStartEdge =
                                                if (layoutDirection == LayoutDirection.Rtl) {
                                                    offset.x >= size.width - size.height
                                                } else {
                                                    offset.x <= size.height
                                                }
                                            val isSelectedStartTick =
                                                state.coercedValueAsFraction == 0f && isAtStartEdge
                                            if (!isSelectedStartTick) {
                                                drawCircle(
                                                    color = color,
                                                    radius = SliderDefaults.TickSize.toPx() / 2f,
                                                    center = offset,
                                                )
                                            }
                                        },
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            item(key = "password") {
                Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    SectionLabel(stringResource(CoreR.string.password_section))
                    Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
                    Surface(
                        shape = CentralShapes.GroupSingle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .alpha(if (!state.isOffline) 1f else 0.55f)
                                    .clickable(
                                        enabled = !state.isOffline,
                                        onClick = onChangePasswordClick,
                                    )
                                    .padding(MaterialTheme.spacings.medium),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_key),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(CoreR.string.change_password_title),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = stringResource(CoreR.string.change_password_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item(key = "sign_out") {
                OutlinedButton(
                    onClick = onSignOutClick,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().height(52.dp),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_log_out),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(CoreR.string.sign_out_device))
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = MaterialTheme.spacings.medium),
    )
}

@Composable
private fun PhotoSourceSheetContent(
    onGalleryClick: () -> Unit,
    onCameraClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacings.large),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
    ) {
        Text(
            text = stringResource(CoreR.string.choose_photo_source),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
        ) {
            PhotoSourceTile(
                iconRes = CoreR.drawable.ic_image,
                label = stringResource(CoreR.string.choose_from_gallery),
                onClick = onGalleryClick,
                modifier = Modifier.weight(1f),
            )
            PhotoSourceTile(
                iconRes = CoreR.drawable.ic_camera,
                label = stringResource(CoreR.string.take_photo),
                onClick = onCameraClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PhotoSourceTile(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.height(128.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(MaterialTheme.spacings.medium),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChangePasswordBottomSheet(
    step: Int,
    isLoading: Boolean,
    errorResId: Int?,
    onClearError: () -> Unit,
    onDismissRequest: () -> Unit,
    onVerifyCurrentPassword: (current: String) -> Unit,
    onSubmitNewPassword: (new: String, confirm: String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = { if (!isLoading) onDismissRequest() },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        ChangePasswordFormContent(
            step = step,
            isLoading = isLoading,
            errorResId = errorResId,
            onClearError = onClearError,
            onVerifyCurrentPassword = onVerifyCurrentPassword,
            onSubmitNewPassword = onSubmitNewPassword,
        )
    }
}

@Composable
private fun ChangePasswordFormContent(
    step: Int,
    isLoading: Boolean,
    errorResId: Int?,
    onClearError: () -> Unit,
    onVerifyCurrentPassword: (current: String) -> Unit,
    onSubmitNewPassword: (new: String, confirm: String) -> Unit,
) {
    val currentPasswordState = rememberTextFieldState()
    val newPasswordState = rememberTextFieldState()
    val confirmPasswordState = rememberTextFieldState()
    var showCurrent by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var showConfirm by remember { mutableStateOf(false) }

    val safePadding = rememberBottomSheetSafePadding(handleImeInsets = true)

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = safePadding.start + MaterialTheme.spacings.large,
                    end = safePadding.end + MaterialTheme.spacings.large,
                    bottom = safePadding.bottom + MaterialTheme.spacings.large,
                ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(CoreR.string.change_password_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text =
                    stringResource(
                        if (step <= 1) CoreR.string.change_password_step1_desc
                        else CoreR.string.change_password_step2_desc,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (step <= 1) {
            PasswordField(
                state = currentPasswordState,
                onTextChanged = onClearError,
                label = stringResource(CoreR.string.current_password),
                visible = showCurrent,
                onToggleVisible = { showCurrent = !showCurrent },
                enabled = !isLoading,
            )
        } else {
            PasswordField(
                state = newPasswordState,
                onTextChanged = onClearError,
                label = stringResource(CoreR.string.new_password),
                visible = showNew,
                onToggleVisible = { showNew = !showNew },
                enabled = !isLoading,
            )

            Spacer(modifier = Modifier.height(12.dp))

            PasswordField(
                state = confirmPasswordState,
                onTextChanged = onClearError,
                label = stringResource(CoreR.string.confirm_new_password),
                visible = showConfirm,
                onToggleVisible = { showConfirm = !showConfirm },
                enabled = !isLoading,
            )
        }

        if (errorResId != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(errorResId),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                if (step <= 1) {
                    onVerifyCurrentPassword(currentPasswordState.text.toString())
                } else {
                    onSubmitNewPassword(
                        newPasswordState.text.toString(),
                        confirmPasswordState.text.toString(),
                    )
                }
            },
            enabled = !isLoading,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(
                    text =
                        stringResource(
                            if (step <= 1) CoreR.string.continue_btn
                            else CoreR.string.save_password,
                        ),
                )
            }
        }
    }
}

@Composable
private fun PasswordField(
    state: TextFieldState,
    onTextChanged: () -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    enabled: Boolean,
) {
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.drop(1).collect { onTextChanged() }
    }

    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        enabled = enabled,
        textObfuscationMode =
            if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    painter =
                        painterResource(
                            if (visible) CoreR.drawable.ic_eye_off else CoreR.drawable.ic_eye,
                        ),
                    contentDescription =
                        stringResource(
                            if (visible) CoreR.string.hide_password else CoreR.string.show_password,
                        ),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

fun timeoutLabelRes(timeout: AccountLockTimeout): Int =
    when (timeout) {
        AccountLockTimeout.IMMEDIATE -> CoreR.string.lock_timeout_immediate
        AccountLockTimeout.ONE_MINUTE -> CoreR.string.lock_timeout_one_minute
        AccountLockTimeout.FIVE_MINUTES -> CoreR.string.lock_timeout_five_minutes
        AccountLockTimeout.NEVER -> CoreR.string.lock_timeout_never
    }

@PreviewScreenSizes
@Composable
private fun AccountManagementUnlockedPreview() {
    FindroidTheme(darkTheme = true) {
        AccountManagementLayout(
            state =
                AccountManagementState(
                    user = dummyUser,
                    serverName = "Home Jellyfin",
                    hasProfilePhoto = true,
                    biometricAvailability = BiometricAvailability.AVAILABLE,
                ),
            snackbarHostState = remember { SnackbarHostState() },
            navigateBack = {},
            onChangePhotoClick = {},
            onRemovePhotoClick = {},
            onSetOrChangePinClick = {},
            onDisablePinClick = {},
            onToggleBiometric = {},
            onTimeoutSelected = {},
            onChangePasswordClick = {},
            onSignOutClick = {},
        )
    }
}

@PreviewScreenSizes
@Composable
private fun AccountManagementLockedPreview() {
    FindroidTheme(darkTheme = true) {
        AccountManagementLayout(
            state =
                AccountManagementState(
                    user =
                        dummyUser.copy(
                            lockType = "PIN",
                            lockHash = "hash",
                            lockSalt = "salt",
                            biometricEnabled = true,
                            lockTimeout = AccountLockTimeout.ONE_MINUTE.name,
                        ),
                    serverName = "Home Jellyfin",
                    hasProfilePhoto = false,
                    biometricAvailability = BiometricAvailability.AVAILABLE,
                ),
            snackbarHostState = remember { SnackbarHostState() },
            navigateBack = {},
            onChangePhotoClick = {},
            onRemovePhotoClick = {},
            onSetOrChangePinClick = {},
            onDisablePinClick = {},
            onToggleBiometric = {},
            onTimeoutSelected = {},
            onChangePasswordClick = {},
            onSignOutClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AccountManagementOfflinePreview() {
    FindroidTheme(darkTheme = true) {
        AccountManagementLayout(
            state =
                AccountManagementState(
                    user = dummyUser.copy(lockType = "PIN", lockHash = "hash", lockSalt = "salt"),
                    serverName = "Home Jellyfin",
                    hasProfilePhoto = true,
                    isOffline = true,
                    biometricAvailability = BiometricAvailability.NOT_ENROLLED,
                ),
            snackbarHostState = remember { SnackbarHostState() },
            navigateBack = {},
            onChangePhotoClick = {},
            onRemovePhotoClick = {},
            onSetOrChangePinClick = {},
            onDisablePinClick = {},
            onToggleBiometric = {},
            onTimeoutSelected = {},
            onChangePasswordClick = {},
            onSignOutClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PhotoSourceSheetContentPreview() {
    FindroidTheme(darkTheme = true) {
        Surface {
            PhotoSourceSheetContent(
                onGalleryClick = {},
                onCameraClick = {},
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ChangePasswordStep1Preview() {
    FindroidTheme(darkTheme = true) {
        Surface {
            ChangePasswordFormContent(
                step = 1,
                isLoading = false,
                errorResId = null,
                onClearError = {},
                onVerifyCurrentPassword = {},
                onSubmitNewPassword = { _, _ -> },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ChangePasswordStep2Preview() {
    FindroidTheme(darkTheme = true) {
        Surface {
            ChangePasswordFormContent(
                step = 2,
                isLoading = false,
                errorResId = CoreR.string.password_mismatch_error,
                onClearError = {},
                onVerifyCurrentPassword = {},
                onSubmitNewPassword = { _, _ -> },
            )
        }
    }
}

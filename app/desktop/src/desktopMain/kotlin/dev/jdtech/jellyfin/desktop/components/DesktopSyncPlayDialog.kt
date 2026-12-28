package dev.jdtech.jellyfin.desktop.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PaletteAmber
import dev.jdtech.jellyfin.core.presentation.theme.PaletteRed
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.close
import dev.jdtech.jellyfin.desktop.resources.ic_cast
import dev.jdtech.jellyfin.desktop.resources.ic_minus
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_rotate_ccw
import dev.jdtech.jellyfin.desktop.resources.ic_server_off
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.desktop.resources.syncplay_active_stream_fallback
import dev.jdtech.jellyfin.desktop.resources.syncplay_available_groups
import dev.jdtech.jellyfin.desktop.resources.syncplay_cast_active_notice
import dev.jdtech.jellyfin.desktop.resources.syncplay_create_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_description
import dev.jdtech.jellyfin.desktop.resources.syncplay_episode_subtitle
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_decrease
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_increase
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_label
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_reset
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_step_minus
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_step_plus
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_value
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_zero
import dev.jdtech.jellyfin.desktop.resources.syncplay_group_name_label
import dev.jdtech.jellyfin.desktop.resources.syncplay_join_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_leave_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_no_groups
import dev.jdtech.jellyfin.desktop.resources.syncplay_no_permission
import dev.jdtech.jellyfin.desktop.resources.syncplay_now_playing
import dev.jdtech.jellyfin.desktop.resources.syncplay_offline_notice
import dev.jdtech.jellyfin.desktop.resources.syncplay_open_player
import dev.jdtech.jellyfin.desktop.resources.syncplay_participant_multi_device
import dev.jdtech.jellyfin.desktop.resources.syncplay_participants
import dev.jdtech.jellyfin.desktop.resources.syncplay_participants_header
import dev.jdtech.jellyfin.desktop.resources.syncplay_reconnect
import dev.jdtech.jellyfin.desktop.resources.syncplay_refresh
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_idle
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_paused
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_playing
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_waiting
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_connected
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_connecting
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_disconnected
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_reconnecting
import dev.jdtech.jellyfin.desktop.resources.syncplay_title
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayActiveGroupMedia
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCorrectionMode
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayGroup
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayParticipant
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeTelemetry
import dev.jdtech.jellyfin.player.core.syncplay.groupSyncPlayParticipants
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toOptimizedImageModel
import kotlin.math.roundToLong
import kotlin.uuid.Uuid
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.SyncPlayUserAccessType
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val EXTRA_OFFSET_MIN_MS = -1000L
private const val EXTRA_OFFSET_MAX_MS = 1000L
private const val EXTRA_OFFSET_STEP_MS = 5L

/**
 * M3 Expressive modal dialog for managing desktop SyncPlay rooms powered by the shared
 * [SyncPlayState] and [SyncPlayTimeTelemetry].
 */
@Composable
fun DesktopSyncPlayDialog(
    state: SyncPlayState,
    @Suppress("UNUSED_PARAMETER") telemetry: SyncPlayTimeTelemetry = SyncPlayTimeTelemetry(),
    defaultGroupName: String = "",
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
    isInPlayer: Boolean = false,
    onRefresh: () -> Unit,
    onReconnect: () -> Unit = {},
    onRejoinStream: () -> Unit = {},
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (Uuid) -> Unit,
    onLeaveGroup: () -> Unit,
    onUpdateExtraOffset: (Long) -> Unit = {},
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        DesktopSyncPlayDialogContent(
            state = state,
            telemetry = telemetry,
            defaultGroupName = defaultGroupName,
            isOffline = isOffline,
            isCastConnected = isCastConnected,
            isInPlayer = isInPlayer,
            onRefresh = onRefresh,
            onReconnect = onReconnect,
            onRejoinStream = onRejoinStream,
            onCreateGroup = onCreateGroup,
            onJoinGroup = onJoinGroup,
            onLeaveGroup = onLeaveGroup,
            onUpdateExtraOffset = onUpdateExtraOffset,
            onClearError = onClearError,
            onDismiss = onDismiss,
        )
    }
}

/**
 * Floating right-hand side panel for managing desktop SyncPlay rooms inside the main shell,
 * matching the detached rounded surface of the Connect and expanded Cast panels.
 */
@Composable
fun DesktopSyncPlaySidePanel(
    state: SyncPlayState,
    @Suppress("UNUSED_PARAMETER") telemetry: SyncPlayTimeTelemetry = SyncPlayTimeTelemetry(),
    defaultGroupName: String = "",
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
    isInPlayer: Boolean = false,
    onRefresh: () -> Unit,
    onReconnect: () -> Unit = {},
    onRejoinStream: () -> Unit = {},
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (Uuid) -> Unit,
    onLeaveGroup: () -> Unit,
    onUpdateExtraOffset: (Long) -> Unit = {},
    onClearError: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxSize(),
    ) {
        DesktopSyncPlayInnerContent(
            state = state,
            telemetry = telemetry,
            defaultGroupName = defaultGroupName,
            isOffline = isOffline,
            isCastConnected = isCastConnected,
            isInPlayer = isInPlayer,
            onRefresh = onRefresh,
            onReconnect = onReconnect,
            onRejoinStream = onRejoinStream,
            onCreateGroup = onCreateGroup,
            onJoinGroup = onJoinGroup,
            onLeaveGroup = onLeaveGroup,
            onUpdateExtraOffset = onUpdateExtraOffset,
            onClearError = onClearError,
            onDismiss = onClose,
            isSidePanel = true,
        )
    }
}

@Composable
private fun DesktopSyncPlayDialogContent(
    state: SyncPlayState,
    @Suppress("UNUSED_PARAMETER") telemetry: SyncPlayTimeTelemetry = SyncPlayTimeTelemetry(),
    defaultGroupName: String = "",
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
    isInPlayer: Boolean = false,
    onRefresh: () -> Unit = {},
    onReconnect: () -> Unit = {},
    onRejoinStream: () -> Unit = {},
    onCreateGroup: (String) -> Unit = {},
    onJoinGroup: (Uuid) -> Unit = {},
    onLeaveGroup: () -> Unit = {},
    onUpdateExtraOffset: (Long) -> Unit = {},
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit = {},
) {
    Surface(
        shape = CentralShapes.Dialog,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 6.dp,
        shadowElevation = 16.dp,
        modifier = Modifier.widthIn(min = 440.dp, max = 540.dp).fillMaxWidth(),
    ) {
        DesktopSyncPlayInnerContent(
            state = state,
            telemetry = telemetry,
            defaultGroupName = defaultGroupName,
            isOffline = isOffline,
            isCastConnected = isCastConnected,
            isInPlayer = isInPlayer,
            onRefresh = onRefresh,
            onReconnect = onReconnect,
            onRejoinStream = onRejoinStream,
            onCreateGroup = onCreateGroup,
            onJoinGroup = onJoinGroup,
            onLeaveGroup = onLeaveGroup,
            onUpdateExtraOffset = onUpdateExtraOffset,
            onClearError = onClearError,
            onDismiss = onDismiss,
            isSidePanel = false,
        )
    }
}

@Composable
private fun DesktopSyncPlayInnerContent(
    state: SyncPlayState,
    @Suppress("UNUSED_PARAMETER") telemetry: SyncPlayTimeTelemetry = SyncPlayTimeTelemetry(),
    defaultGroupName: String = "",
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
    isInPlayer: Boolean = false,
    onRefresh: () -> Unit = {},
    onReconnect: () -> Unit = {},
    onRejoinStream: () -> Unit = {},
    onCreateGroup: (String) -> Unit = {},
    onJoinGroup: (Uuid) -> Unit = {},
    onLeaveGroup: () -> Unit = {},
    onUpdateExtraOffset: (Long) -> Unit = {},
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit = {},
    isSidePanel: Boolean = false,
) {
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    val isLoading = state.isLoadingGroups || state.isBusy

    Column(
        modifier =
            Modifier.then(if (isSidePanel) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .padding(if (isSidePanel) 20.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier.size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_syncplay),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.syncplay_title),
                    style =
                        if (isSidePanel) MaterialTheme.typography.titleLarge
                        else MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(Res.string.syncplay_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (isSidePanel) 2 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    painter = painterResource(Res.drawable.ic_x),
                    contentDescription = stringResource(Res.string.close),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Scrollable body
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .then(if (isSidePanel) Modifier.weight(1f) else Modifier.heightIn(max = 520.dp))
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (isCastConnected) {
                SyncPlayNoticeCard(
                    text = stringResource(Res.string.syncplay_cast_active_notice),
                    iconRes = Res.drawable.ic_cast,
                    border = cardBorder,
                )
            } else if (isOffline) {
                SyncPlayNoticeCard(
                    text = stringResource(Res.string.syncplay_offline_notice),
                    iconRes = Res.drawable.ic_server_off,
                    border = cardBorder,
                )
            } else if (state.accessType == SyncPlayUserAccessType.NONE) {
                SyncPlayNoticeCard(
                    text = stringResource(Res.string.syncplay_no_permission),
                    iconRes = Res.drawable.ic_syncplay,
                    border = cardBorder,
                )
            }

            if (state.errorMessage != null) {
                Surface(
                    shape = CentralShapes.GroupSingle,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                onClearError()
                                onRefresh()
                            },
                        ) {
                            Text(
                                text = stringResource(Res.string.retry),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            val activeGroup = state.activeGroup
            if (activeGroup == null) {
                SyncPlayLobbySection(
                    state = state,
                    isLoading = isLoading,
                    defaultGroupName = defaultGroupName,
                    canInteract = !isOffline && !isCastConnected && state.canJoinGroup,
                    canCreate = !isOffline && !isCastConnected && state.canCreateGroup,
                    cardBorder = cardBorder,
                    onRefresh = onRefresh,
                    onCreateGroup = onCreateGroup,
                    onJoinGroup = onJoinGroup,
                )
            } else {
                SyncPlayActiveGroupSection(
                    state = state,
                    group = activeGroup,
                    isLoading = isLoading,
                    isInPlayer = isInPlayer,
                    canRefresh = !isOffline && !isCastConnected,
                    cardBorder = cardBorder,
                    onReconnect = onReconnect,
                    onRejoinStream = onRejoinStream,
                    onUpdateExtraOffset = onUpdateExtraOffset,
                    onLeaveGroup = onLeaveGroup,
                )
            }
        }
    }
}

@Composable
private fun SyncPlayLobbySection(
    state: SyncPlayState,
    isLoading: Boolean,
    defaultGroupName: String,
    canInteract: Boolean,
    canCreate: Boolean,
    cardBorder: BorderStroke,
    onRefresh: () -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (Uuid) -> Unit,
) {
    var groupName by remember(defaultGroupName) { mutableStateOf(defaultGroupName) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Create group block
        Surface(
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text(stringResource(Res.string.syncplay_group_name_label)) },
                    singleLine = true,
                    enabled = canCreate && !isLoading,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions =
                        KeyboardActions(
                            onDone = {
                                if (groupName.isNotBlank() && canCreate && !isLoading) {
                                    onCreateGroup(groupName.trim())
                                }
                            },
                        ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onCreateGroup(groupName.trim()) },
                    enabled = canCreate && groupName.isNotBlank() && !isLoading,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            painter = painterResource(Res.drawable.ic_plus),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.syncplay_create_group))
                }
            }
        }

        // Available groups block
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(Res.string.syncplay_available_groups),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(
                    onClick = onRefresh,
                    enabled = canInteract && !isLoading,
                    modifier = Modifier.size(34.dp),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(Res.drawable.ic_rotate_ccw),
                            contentDescription = stringResource(Res.string.syncplay_refresh),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (state.availableGroups.isEmpty()) {
                Surface(
                    shape = CentralShapes.GroupSingle,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(Res.string.syncplay_no_groups),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    state.availableGroups.forEachIndexed { index, group ->
                        val groupId = group.groupId.toKotlinUuid()
                        Surface(
                            shape = CentralShapes.getGroupShape(index, state.availableGroups.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = group.groupName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text =
                                                stringResource(
                                                    Res.string.syncplay_participants,
                                                    group.participants.size,
                                                ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        SyncPlayStateBadge(
                                            stateLabel = groupStateLabel(group.state),
                                        )
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { onJoinGroup(groupId) },
                                    enabled = canInteract && !isLoading,
                                    shape = CircleShape,
                                ) {
                                    Text(stringResource(Res.string.syncplay_join_group))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncPlayActiveGroupSection(
    state: SyncPlayState,
    group: SyncPlayGroup,
    isLoading: Boolean,
    isInPlayer: Boolean,
    canRefresh: Boolean,
    cardBorder: BorderStroke,
    onReconnect: () -> Unit,
    onRejoinStream: () -> Unit,
    onUpdateExtraOffset: (Long) -> Unit,
    onLeaveGroup: () -> Unit,
) {
    val participants =
        state.participants.ifEmpty {
            groupSyncPlayParticipants(
                rawParticipants = group.participants,
                currentUsername = state.currentUsername,
            )
        }
    val showReconnect = canRefresh && state.connectionStatus != SyncPlayConnectionStatus.CONNECTED

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Room card (aligned with Android tablet SyncPlayRoomCard)
        Surface(
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_syncplay),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = group.groupName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SyncPlayConnectionBadge(status = state.connectionStatus)
                            SyncPlayStateChip(groupState = group.state)
                        }
                    }
                    if (showReconnect) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            border =
                                BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                ),
                            onClick = onReconnect,
                            enabled = !isLoading,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_rotate_ccw),
                                    contentDescription =
                                        stringResource(Res.string.syncplay_reconnect),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                if (participants.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CentralShapes.SmallCard,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
                        border = cardBorder,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.syncplay_participants_header),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                participants.forEach { participant ->
                                    SyncPlayParticipantChip(
                                        participant = participant,
                                        border = cardBorder,
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onLeaveGroup,
                    enabled = !isLoading,
                    shape = MaterialTheme.shapes.extraLarge,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_x),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(Res.string.syncplay_leave_group),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Now playing card (outside player only, matching Android tablet)
        if (!isInPlayer) {
            state.activeGroupMedia?.let { media ->
                SyncPlayNowPlayingCard(
                    media = media,
                    cardBorder = cardBorder,
                    onOpenPlayer = onRejoinStream,
                )
            }
        }

        // Extra time offset slider card (in player only, matching Android tablet)
        if (isInPlayer) {
            Surface(
                shape = CentralShapes.GroupSingle,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth(),
            ) {
                DesktopCenteredOffsetSliderSection(
                    title = stringResource(Res.string.syncplay_extra_offset_label),
                    valueMs = state.timingConfig.extraTimeOffsetMs,
                    minValueMs = EXTRA_OFFSET_MIN_MS,
                    maxValueMs = EXTRA_OFFSET_MAX_MS,
                    stepMs = EXTRA_OFFSET_STEP_MS,
                    onValueChange = onUpdateExtraOffset,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SyncPlayStateChip(groupState: GroupStateType) {
    val label = groupStateLabel(groupState)
    val containerColor =
        when (groupState) {
            GroupStateType.PLAYING -> MaterialTheme.colorScheme.primaryContainer
            GroupStateType.WAITING -> MaterialTheme.colorScheme.tertiaryContainer
            GroupStateType.PAUSED -> MaterialTheme.colorScheme.secondaryContainer
            GroupStateType.IDLE -> MaterialTheme.colorScheme.surfaceContainer
        }
    val contentColor =
        when (groupState) {
            GroupStateType.PLAYING -> MaterialTheme.colorScheme.onPrimaryContainer
            GroupStateType.WAITING -> MaterialTheme.colorScheme.onTertiaryContainer
            GroupStateType.PAUSED -> MaterialTheme.colorScheme.onSecondaryContainer
            GroupStateType.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    Box(
        modifier =
            Modifier.clip(CircleShape)
                .background(containerColor)
                .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

@Composable
private fun SyncPlayParticipantChip(
    participant: SyncPlayParticipant,
    border: BorderStroke,
) {
    val label =
        if (participant.sessionCount > 1) {
            stringResource(
                Res.string.syncplay_participant_multi_device,
                participant.username,
                participant.sessionCount,
            )
        } else {
            participant.username
        }
    val containerColor =
        if (participant.isCurrentUser) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    val textColor =
        if (participant.isCurrentUser) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val chipBorder =
        if (participant.isCurrentUser) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            border
        }

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = chipBorder,
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UserAvatar(
                name = participant.username,
                imageUrl = participant.avatarUrl,
                size = 24.dp,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight =
                    if (participant.isCurrentUser) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SyncPlayNowPlayingCard(
    media: SyncPlayActiveGroupMedia,
    cardBorder: BorderStroke,
    onOpenPlayer: () -> Unit,
) {
    val primaryTitle =
        media.seriesName?.takeIf { it.isNotBlank() }
            ?: media.itemTitle?.takeIf { it.isNotBlank() }
            ?: stringResource(Res.string.syncplay_active_stream_fallback)
    val seasonNum = media.seasonNumber
    val episodeNum = media.episodeNumber
    val secondaryLine =
        if (seasonNum != null && episodeNum != null) {
            stringResource(
                Res.string.syncplay_episode_subtitle,
                seasonNum,
                episodeNum,
                media.itemTitle.orEmpty(),
            )
        } else if (!media.seriesName.isNullOrBlank()) {
            media.itemTitle?.takeIf { it.isNotBlank() }
        } else {
            null
        }
    val blurPlaceholder =
        remember(media.imageBlurHash) {
            media.imageBlurHash.toBlurHashPainter(width = 64, height = 36, punch = 1.25f)
        }
    val optimizedModel = media.imageUrl.toOptimizedImageModel(widthDp = 240.dp, heightDp = 135.dp)

    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = cardBorder,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier.weight(1.2f)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        optimizedModel != null -> {
                            AsyncImage(
                                model = optimizedModel,
                                contentDescription = primaryTitle,
                                placeholder = blurPlaceholder,
                                error = blurPlaceholder,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        blurPlaceholder != null -> {
                            Image(
                                painter = blurPlaceholder,
                                contentDescription = primaryTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        else -> {
                            Icon(
                                painter = painterResource(Res.drawable.ic_play),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.syncplay_now_playing),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = primaryTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!secondaryLine.isNullOrBlank()) {
                        Text(
                            text = secondaryLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Button(
                onClick = onOpenPlayer,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_play),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.syncplay_open_player))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DesktopCenteredOffsetSliderSection(
    title: String,
    valueMs: Long,
    minValueMs: Long,
    maxValueMs: Long,
    stepMs: Long,
    onValueChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val span = (maxValueMs - minValueMs).coerceAtLeast(1L).toFloat()
    val clampedValue = valueMs.coerceIn(minValueMs, maxValueMs)
    val sliderFraction = ((clampedValue - minValueMs).toFloat() / span).coerceIn(0f, 1f)
    val formattedValue =
        if (clampedValue == 0L) {
            stringResource(Res.string.syncplay_extra_offset_zero)
        } else {
            val signed = if (clampedValue > 0L) "+$clampedValue" else "$clampedValue"
            stringResource(Res.string.syncplay_extra_offset_value, signed)
        }

    val sliderInteractionSource = remember { MutableInteractionSource() }
    val isPressed by sliderInteractionSource.collectIsPressedAsState()
    val isDragged by sliderInteractionSource.collectIsDraggedAsState()
    val isInteracting = isPressed || isDragged
    val thumbWidth = if (isInteracting) 2.dp else 4.dp
    val thumbHeight = if (isInteracting) 38.dp else 32.dp

    val sliderState = remember { SliderState(value = sliderFraction, trackRange = 0f..1f) }
    val currentFraction = sliderState.value
    if (!isInteracting && currentFraction != sliderFraction) {
        sliderState.value = sliderFraction
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (clampedValue != 0L) {
                TextButton(onClick = { onValueChange(0L) }) {
                    Text(stringResource(Res.string.syncplay_extra_offset_reset))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = formattedValue,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier =
                        Modifier.size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable {
                                onValueChange(
                                    (clampedValue - stepMs).coerceIn(minValueMs, maxValueMs),
                                )
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_minus),
                        contentDescription =
                            stringResource(Res.string.syncplay_extra_offset_decrease),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.syncplay_extra_offset_step_minus),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            val activeColor = MaterialTheme.colorScheme.primary
            val inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
            val thumbColor = MaterialTheme.colorScheme.primary
            Slider(
                state = sliderState,
                onValueChange = { f ->
                    val raw = minValueMs + (f.coerceIn(0f, 1f) * span)
                    val snapped =
                        ((raw / stepMs).roundToLong() * stepMs).coerceIn(minValueMs, maxValueMs)
                    sliderState.value = ((snapped - minValueMs).toFloat() / span).coerceIn(0f, 1f)
                    onValueChange(snapped)
                },
                interactionSource = sliderInteractionSource,
                colors =
                    SliderDefaults.colors(
                        thumbColor = thumbColor,
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                    ),
                thumb = {
                    Box(
                        modifier =
                            Modifier.size(width = thumbWidth, height = thumbHeight)
                                .clip(RoundedCornerShape(thumbWidth / 2f))
                                .background(thumbColor),
                    )
                },
                track = { trackState ->
                    val f = trackState.value
                    Canvas(modifier = Modifier.fillMaxWidth().height(44.dp)) {
                        val trackH = 16.dp.toPx()
                        val centerY = size.height / 2f
                        val centerX = size.width * 0.5f
                        val thumbX = size.width * f.coerceIn(0f, 1f)
                        val thumbW = thumbWidth.toPx()
                        val thumbGap = 4.dp.toPx()
                        val centerGap = 4.dp.toPx()
                        val centerLeft = centerX - centerGap / 2f
                        val centerRight = centerX + centerGap / 2f
                        val fullR = CornerRadius(trackH / 2f, trackH / 2f)
                        val smallR = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        val clampedThumbX = thumbX.coerceIn(thumbW / 2f, size.width - thumbW / 2f)
                        val gapStart = (clampedThumbX - thumbW / 2f - thumbGap).coerceAtLeast(0f)
                        val gapEnd =
                            (clampedThumbX + thumbW / 2f + thumbGap).coerceAtMost(size.width)

                        fun drawRoundedBar(
                            color: Color,
                            left: Float,
                            right: Float,
                            leftR: CornerRadius,
                            rightR: CornerRadius,
                        ) {
                            if (right <= left) return
                            val path =
                                Path().apply {
                                    addRoundRect(
                                        RoundRect(
                                            left = left,
                                            top = centerY - trackH / 2f,
                                            right = right,
                                            bottom = centerY + trackH / 2f,
                                            topLeftCornerRadius = leftR,
                                            bottomLeftCornerRadius = leftR,
                                            topRightCornerRadius = rightR,
                                            bottomRightCornerRadius = rightR,
                                        ),
                                    )
                                }
                            drawPath(path, color)
                        }

                        drawRoundedBar(
                            inactiveColor,
                            0f,
                            minOf(centerLeft, gapStart),
                            fullR,
                            smallR,
                        )
                        if (thumbX >= centerX) {
                            drawRoundedBar(activeColor, centerRight, gapStart, smallR, smallR)
                        } else {
                            drawRoundedBar(activeColor, gapEnd, centerLeft, smallR, smallR)
                        }
                        drawRoundedBar(
                            inactiveColor,
                            maxOf(centerRight, gapEnd),
                            size.width,
                            smallR,
                            fullR,
                        )
                    }
                },
                modifier = Modifier.weight(1f),
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier =
                        Modifier.size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable {
                                onValueChange(
                                    (clampedValue + stepMs).coerceIn(minValueMs, maxValueMs),
                                )
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_plus),
                        contentDescription =
                            stringResource(Res.string.syncplay_extra_offset_increase),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.syncplay_extra_offset_step_plus),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SyncPlayConnectionBadge(status: SyncPlayConnectionStatus) {
    val (label, dotColor) =
        when (status) {
            SyncPlayConnectionStatus.CONNECTED ->
                stringResource(Res.string.syncplay_status_connected) to Color(0xFF4CAF50)
            SyncPlayConnectionStatus.CONNECTING ->
                stringResource(Res.string.syncplay_status_connecting) to PaletteAmber
            SyncPlayConnectionStatus.RECONNECTING ->
                stringResource(Res.string.syncplay_status_reconnecting) to PaletteAmber
            SyncPlayConnectionStatus.DISCONNECTED ->
                stringResource(Res.string.syncplay_status_disconnected) to PaletteRed
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun groupStateLabel(state: GroupStateType): String =
    when (state) {
        GroupStateType.PLAYING -> stringResource(Res.string.syncplay_state_playing)
        GroupStateType.PAUSED -> stringResource(Res.string.syncplay_state_paused)
        GroupStateType.WAITING -> stringResource(Res.string.syncplay_state_waiting)
        GroupStateType.IDLE -> stringResource(Res.string.syncplay_state_idle)
    }

@Composable
private fun SyncPlayNoticeCard(
    text: String,
    iconRes: DrawableResource,
    border: BorderStroke,
) {
    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = border,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun SyncPlayStateBadge(stateLabel: String) {
    Surface(
        shape = CentralShapes.Chip,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
    ) {
        Text(
            text = stateLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Preview
@Composable
private fun DesktopSyncPlayLobbyPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(24.dp)) {
            DesktopSyncPlayDialogContent(
                state =
                    SyncPlayState(
                        availableGroups =
                            listOf(
                                GroupInfoDto(
                                    groupId = Uuid.random().toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("David", "Alice"),
                                    lastUpdatedAt = java.time.LocalDateTime.now(),
                                ),
                                GroupInfoDto(
                                    groupId = Uuid.random().toJavaUuid(),
                                    groupName = "Anime Watch",
                                    state = GroupStateType.PAUSED,
                                    participants = listOf("Bob"),
                                    lastUpdatedAt = java.time.LocalDateTime.now(),
                                ),
                            ),
                    ),
                defaultGroupName = "David's group",
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSyncPlayOfflinePreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(24.dp)) {
            DesktopSyncPlayDialogContent(
                state = SyncPlayState(),
                isOffline = true,
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSyncPlayActivePreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(24.dp)) {
            DesktopSyncPlayDialogContent(
                state =
                    SyncPlayState(
                        connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                        activeGroup =
                            SyncPlayGroup(
                                groupId = Uuid.random(),
                                groupName = "Movie Night",
                                state = GroupStateType.PLAYING,
                                participants = listOf("David", "David", "Alice", "Marco"),
                            ),
                        participants =
                            listOf(
                                SyncPlayParticipant(
                                    username = "David",
                                    isCurrentUser = true,
                                    sessionCount = 2,
                                ),
                                SyncPlayParticipant(username = "Alice"),
                                SyncPlayParticipant(username = "Marco"),
                            ),
                        activeGroupMedia =
                            SyncPlayActiveGroupMedia(
                                itemId = Uuid.random(),
                                playlistItemId = Uuid.random(),
                                itemTitle = "The Beginning",
                                seriesName = "Sci-Fi Anthology",
                                seasonNumber = 1,
                                episodeNumber = 3,
                                isGroupPlaying = true,
                            ),
                        isPlayerAttached = false,
                    ),
                telemetry =
                    SyncPlayTimeTelemetry(
                        offsetMs = -12.4,
                        rttMs = 34L,
                        driftMs = 18.0,
                        correctionMode = SyncPlayCorrectionMode.SPEED_TO_SYNC,
                        isCalibrated = true,
                    ),
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSyncPlayActiveInPlayerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(24.dp)) {
            DesktopSyncPlayDialogContent(
                state =
                    SyncPlayState(
                        connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                        activeGroup =
                            SyncPlayGroup(
                                groupId = Uuid.random(),
                                groupName = "Movie Night",
                                state = GroupStateType.PLAYING,
                                participants = listOf("David", "Alice"),
                            ),
                        participants =
                            listOf(
                                SyncPlayParticipant(username = "David", isCurrentUser = true),
                                SyncPlayParticipant(username = "Alice"),
                            ),
                        isPlayerAttached = true,
                        timingConfig =
                            dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimingConfig(
                                extraTimeOffsetMs = 25L,
                            ),
                    ),
                isInPlayer = true,
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSyncPlaySidePanelPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(380.dp, 640.dp).padding(12.dp)) {
            DesktopSyncPlaySidePanel(
                state =
                    SyncPlayState(
                        connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                        activeGroup =
                            SyncPlayGroup(
                                groupId = Uuid.random(),
                                groupName = "Movie Night",
                                state = GroupStateType.PLAYING,
                                participants = listOf("David", "Alice"),
                            ),
                        participants =
                            listOf(
                                SyncPlayParticipant(username = "David", isCurrentUser = true),
                                SyncPlayParticipant(username = "Alice"),
                            ),
                    ),
                onRefresh = {},
                onCreateGroup = {},
                onJoinGroup = {},
                onLeaveGroup = {},
                onClearError = {},
                onClose = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSyncPlayReconnectingPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(24.dp)) {
            DesktopSyncPlayDialogContent(
                state =
                    SyncPlayState(
                        connectionStatus = SyncPlayConnectionStatus.RECONNECTING,
                        activeGroup =
                            SyncPlayGroup(
                                groupId = Uuid.random(),
                                groupName = "Movie Night",
                                state = GroupStateType.WAITING,
                                participants = listOf("David", "Alice"),
                            ),
                    ),
            )
        }
    }
}

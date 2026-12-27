package dev.jdtech.jellyfin.desktop.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PaletteAmber
import dev.jdtech.jellyfin.core.presentation.theme.PaletteRed
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.close
import dev.jdtech.jellyfin.desktop.resources.ic_cast
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_rotate_ccw
import dev.jdtech.jellyfin.desktop.resources.ic_server_off
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.desktop.resources.syncplay_active_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_active_stream_fallback
import dev.jdtech.jellyfin.desktop.resources.syncplay_available_groups
import dev.jdtech.jellyfin.desktop.resources.syncplay_cast_active_notice
import dev.jdtech.jellyfin.desktop.resources.syncplay_create_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_description
import dev.jdtech.jellyfin.desktop.resources.syncplay_episode_subtitle
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_label
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_minus
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_plus
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_reset
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_value
import dev.jdtech.jellyfin.desktop.resources.syncplay_extra_offset_zero
import dev.jdtech.jellyfin.desktop.resources.syncplay_group_name_label
import dev.jdtech.jellyfin.desktop.resources.syncplay_join_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_leave_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_no_groups
import dev.jdtech.jellyfin.desktop.resources.syncplay_no_permission
import dev.jdtech.jellyfin.desktop.resources.syncplay_now_playing_in_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_offline_notice
import dev.jdtech.jellyfin.desktop.resources.syncplay_participant_multi_device
import dev.jdtech.jellyfin.desktop.resources.syncplay_participants
import dev.jdtech.jellyfin.desktop.resources.syncplay_participants_header
import dev.jdtech.jellyfin.desktop.resources.syncplay_reconnect
import dev.jdtech.jellyfin.desktop.resources.syncplay_refresh
import dev.jdtech.jellyfin.desktop.resources.syncplay_rejoin_stream
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_idle
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_label
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_paused
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_playing
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_waiting
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_connected
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_connecting
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_disconnected
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_reconnecting
import dev.jdtech.jellyfin.desktop.resources.syncplay_telemetry_drift_ms
import dev.jdtech.jellyfin.desktop.resources.syncplay_telemetry_offset_ms
import dev.jdtech.jellyfin.desktop.resources.syncplay_telemetry_rtt_ms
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
import kotlin.math.roundToLong
import kotlin.uuid.Uuid
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.SyncPlayUserAccessType
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val EXTRA_OFFSET_STEP_MS = 25L

/**
 * M3 Expressive modal dialog for managing desktop SyncPlay rooms powered by the shared
 * [SyncPlayState] and [SyncPlayTimeTelemetry].
 */
@Composable
fun DesktopSyncPlayDialog(
    state: SyncPlayState,
    telemetry: SyncPlayTimeTelemetry = SyncPlayTimeTelemetry(),
    defaultGroupName: String = "",
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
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

@Composable
private fun DesktopSyncPlayDialogContent(
    state: SyncPlayState,
    telemetry: SyncPlayTimeTelemetry = SyncPlayTimeTelemetry(),
    defaultGroupName: String = "",
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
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
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    val isLoading = state.isLoadingGroups || state.isBusy

    Surface(
        shape = CentralShapes.Dialog,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 6.dp,
        shadowElevation = 16.dp,
        modifier = Modifier.widthIn(min = 440.dp, max = 540.dp).fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Dialog header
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
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(Res.string.syncplay_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        .heightIn(max = 520.dp)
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
                        telemetry = telemetry,
                        isLoading = isLoading,
                        canRefresh = !isOffline && !isCastConnected,
                        cardBorder = cardBorder,
                        onRefresh = onRefresh,
                        onReconnect = onReconnect,
                        onRejoinStream = onRejoinStream,
                        onUpdateExtraOffset = onUpdateExtraOffset,
                        onLeaveGroup = onLeaveGroup,
                    )
                }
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

@Composable
private fun SyncPlayActiveGroupSection(
    state: SyncPlayState,
    group: SyncPlayGroup,
    telemetry: SyncPlayTimeTelemetry,
    isLoading: Boolean,
    canRefresh: Boolean,
    cardBorder: BorderStroke,
    onRefresh: () -> Unit,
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
    val showReconnect =
        canRefresh &&
            (state.connectionStatus == SyncPlayConnectionStatus.DISCONNECTED ||
                state.connectionStatus == SyncPlayConnectionStatus.RECONNECTING)

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Active group summary + connection status badge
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
                            Modifier.size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_syncplay),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text =
                                stringResource(Res.string.syncplay_active_group, group.groupName),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SyncPlayConnectionBadge(status = state.connectionStatus)
                            Text(
                                text =
                                    stringResource(
                                        Res.string.syncplay_state_label,
                                        groupStateLabel(group.state),
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                if (showReconnect) {
                    OutlinedButton(
                        onClick = onReconnect,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_rotate_ccw),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.syncplay_reconnect))
                    }
                }
            }
        }

        // Active group media card + Rejoin stream
        state.activeGroupMedia?.let { media ->
            Surface(
                shape = CentralShapes.GroupSingle,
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
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.syncplay_now_playing_in_group),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        val title =
                            media.seriesName?.takeIf { it.isNotBlank() }
                                ?: media.itemTitle?.takeIf { it.isNotBlank() }
                                ?: stringResource(Res.string.syncplay_active_stream_fallback)
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val seasonNum = media.seasonNumber
                        val episodeNum = media.episodeNumber
                        if (seasonNum != null && episodeNum != null) {
                            Text(
                                text =
                                    stringResource(
                                        Res.string.syncplay_episode_subtitle,
                                        seasonNum,
                                        episodeNum,
                                        media.itemTitle.orEmpty(),
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!state.isPlayerAttached) {
                        FilledTonalButton(
                            onClick = onRejoinStream,
                            shape = CircleShape,
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_play),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(Res.string.syncplay_rejoin_stream))
                        }
                    }
                }
            }
        }

        // Participants grouped card list
        if (participants.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.syncplay_participants_header),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    participants.forEachIndexed { index, participant ->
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
                        Surface(
                            shape = CentralShapes.getGroupShape(index, participants.size),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                UserAvatar(
                                    name = participant.username,
                                    imageUrl = participant.avatarUrl,
                                    size = 32.dp,
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight =
                                        if (participant.isCurrentUser) FontWeight.Bold
                                        else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live telemetry & manual extra offset adjustment
        val extraOffsetMs = state.timingConfig.extraTimeOffsetMs
        Surface(
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text =
                            stringResource(Res.string.syncplay_telemetry_rtt_ms, telemetry.rttMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text =
                            stringResource(
                                Res.string.syncplay_telemetry_offset_ms,
                                telemetry.offsetMs.roundToLong(),
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val driftMs = telemetry.driftMs.roundToLong()
                    val driftSigned = if (driftMs >= 0L) "+$driftMs" else "$driftMs"
                    Text(
                        text =
                            stringResource(
                                Res.string.syncplay_telemetry_drift_ms,
                                driftSigned,
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = stringResource(Res.string.syncplay_extra_offset_label),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text =
                                if (extraOffsetMs == 0L) {
                                    stringResource(Res.string.syncplay_extra_offset_zero)
                                } else {
                                    val offsetSigned =
                                        if (extraOffsetMs > 0L) "+$extraOffsetMs"
                                        else "$extraOffsetMs"
                                    stringResource(
                                        Res.string.syncplay_extra_offset_value,
                                        offsetSigned,
                                    )
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { onUpdateExtraOffset(extraOffsetMs - EXTRA_OFFSET_STEP_MS) },
                            shape = CircleShape,
                        ) {
                            Text(stringResource(Res.string.syncplay_extra_offset_minus))
                        }
                        TextButton(onClick = { onUpdateExtraOffset(0L) }) {
                            Text(stringResource(Res.string.syncplay_extra_offset_reset))
                        }
                        OutlinedButton(
                            onClick = { onUpdateExtraOffset(extraOffsetMs + EXTRA_OFFSET_STEP_MS) },
                            shape = CircleShape,
                        ) {
                            Text(stringResource(Res.string.syncplay_extra_offset_plus))
                        }
                    }
                }
            }
        }

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onRefresh,
                enabled = canRefresh && !isLoading,
                shape = CircleShape,
                modifier = Modifier.weight(1f).height(42.dp),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        painter = painterResource(Res.drawable.ic_rotate_ccw),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.syncplay_refresh),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onLeaveGroup,
                enabled = !isLoading,
                shape = CircleShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                modifier = Modifier.weight(1f).height(42.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_x),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.syncplay_leave_group),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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

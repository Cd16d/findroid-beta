package dev.jdtech.jellyfin.presentation.syncplay

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.presentation.syncplay.formatSyncPlayParticipantsLabel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.groupSyncPlayParticipants
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayActiveGroupMedia
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayGroup
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayParticipant
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimingConfig
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.DateTime
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.SyncPlayUserAccessType

/**
 * Shared Material 3 SyncPlay panel content rendered inside both [SyncPlayBottomSheet] and the
 * tablet [dev.jdtech.jellyfin.presentation.player.components.PlayerSidePanel].
 */
@Composable
fun SyncPlayPanelContent(
    state: SyncPlayState,
    defaultGroupName: String,
    modifier: Modifier = Modifier,
    isInPlayer: Boolean = false,
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
    onRefresh: () -> Unit = {},
    onCreateGroup: (String) -> Unit = {},
    onJoinGroup: (UUID) -> Unit = {},
    onLeaveGroup: () -> Unit = {},
    onRejoinStream: () -> Unit = {},
    onReconnect: () -> Unit = {},
    onExtraTimeOffsetChange: (Long) -> Unit = {},
    onClearError: () -> Unit = {},
) {
    val activeGroup = state.activeGroup
    if (activeGroup == null) {
        SyncPlayLobbyContent(
            state = state,
            defaultGroupName = defaultGroupName,
            isOffline = isOffline,
            isCastConnected = isCastConnected,
            onRefresh = onRefresh,
            onCreateGroup = onCreateGroup,
            onJoinGroup = onJoinGroup,
            onClearError = onClearError,
            modifier = modifier,
        )
    } else {
        SyncPlayActiveGroupContent(
            state = state,
            group = activeGroup,
            isInPlayer = isInPlayer,
            onLeaveGroup = onLeaveGroup,
            onRejoinStream = onRejoinStream,
            onReconnect = onReconnect,
            onExtraTimeOffsetChange = onExtraTimeOffsetChange,
            modifier = modifier,
        )
    }
}

@Composable
private fun SyncPlayLobbyContent(
    state: SyncPlayState,
    defaultGroupName: String,
    isOffline: Boolean,
    isCastConnected: Boolean,
    onRefresh: () -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (UUID) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var groupNameInput by rememberSaveable { mutableStateOf(defaultGroupName) }
    var hasUserEditedName by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(defaultGroupName) {
        if (!hasUserEditedName && defaultGroupName.isNotBlank()) {
            groupNameInput = defaultGroupName
        }
    }

    val isJoinCreateAllowed = !isOffline && !isCastConnected

    Column(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            if (isCastConnected) {
                item(key = "cast_notice") {
                    SyncPlayNoticeCard(
                        text = stringResource(PlayerR.string.syncplay_cast_active_notice),
                        iconRes = CoreR.drawable.ic_cast,
                    )
                }
            } else if (isOffline) {
                item(key = "offline_notice") {
                    SyncPlayNoticeCard(
                        text = stringResource(PlayerR.string.syncplay_offline_notice),
                        iconRes = CoreR.drawable.ic_server_off,
                    )
                }
            }

            item(key = "groups_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(PlayerR.string.syncplay_available_groups),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(
                        onClick = onRefresh,
                        enabled = isJoinCreateAllowed && !state.isLoadingGroups,
                    ) {
                        if (state.isLoadingGroups) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_rotate_ccw),
                                contentDescription =
                                    stringResource(PlayerR.string.syncplay_refresh),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (state.errorMessage != null) {
                item(key = "error_banner") {
                    Surface(
                        shape = CentralShapes.GroupSingle,
                        color = MaterialTheme.colorScheme.errorContainer,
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
                                    text = stringResource(PlayerR.string.syncplay_retry),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }

            if (state.availableGroups.isEmpty()) {
                item(key = "empty_groups") {
                    Surface(
                        shape = CentralShapes.GroupSingle,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(PlayerR.string.syncplay_no_groups),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(PlayerR.string.syncplay_no_groups_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = state.availableGroups,
                    key = { group -> group.groupId },
                ) { group ->
                    SyncPlayAvailableGroupCard(
                        group = group,
                        enabled = isJoinCreateAllowed && state.canJoinGroup && !state.isBusy,
                        onJoin = { onJoinGroup(group.groupId) },
                    )
                }
            }
        }

        if (state.canCreateGroup && isJoinCreateAllowed) {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { showCreateDialog = true },
                enabled = !state.isBusy,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_plus),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(PlayerR.string.syncplay_create_group))
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(PlayerR.string.syncplay_create_group_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = groupNameInput,
                    onValueChange = {
                        hasUserEditedName = true
                        groupNameInput = it
                    },
                    label = { Text(stringResource(PlayerR.string.syncplay_create_group_hint)) },
                    singleLine = true,
                    enabled = !state.isBusy,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions =
                        KeyboardActions(
                            onDone = {
                                if (groupNameInput.isNotBlank() && !state.isBusy) {
                                    showCreateDialog = false
                                    onCreateGroup(groupNameInput.trim())
                                }
                            },
                        ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(PlayerR.string.syncplay_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateDialog = false
                        onCreateGroup(groupNameInput.trim())
                    },
                    enabled = groupNameInput.isNotBlank() && !state.isBusy,
                ) {
                    Text(stringResource(PlayerR.string.syncplay_create_group))
                }
            },
        )
    }
}

@Composable
private fun SyncPlayActiveGroupContent(
    state: SyncPlayState,
    group: SyncPlayGroup,
    isInPlayer: Boolean,
    onLeaveGroup: () -> Unit,
    onRejoinStream: () -> Unit,
    onReconnect: () -> Unit,
    onExtraTimeOffsetChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeMedia = state.activeGroupMedia
    val participants =
        remember(
            state.participants,
            group.participants,
            state.currentUsername,
        ) {
            state.participants.ifEmpty {
                groupSyncPlayParticipants(
                    rawParticipants = group.participants,
                    currentUsername = state.currentUsername,
                )
            }
        }

    Column(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            item(key = "active_header") {
                val connectionTextRes =
                    when (state.connectionStatus) {
                        SyncPlayConnectionStatus.CONNECTED ->
                            PlayerR.string.syncplay_status_connected
                        SyncPlayConnectionStatus.CONNECTING,
                        SyncPlayConnectionStatus.RECONNECTING ->
                            PlayerR.string.syncplay_status_connecting
                        SyncPlayConnectionStatus.DISCONNECTED ->
                            PlayerR.string.syncplay_status_disconnected
                    }
                val connectionColor =
                    when (state.connectionStatus) {
                        SyncPlayConnectionStatus.CONNECTED ->
                            MaterialTheme.colorScheme.onSurfaceVariant
                        SyncPlayConnectionStatus.CONNECTING,
                        SyncPlayConnectionStatus.RECONNECTING -> MaterialTheme.colorScheme.primary
                        SyncPlayConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.error
                    }
                Surface(
                    shape = CentralShapes.GroupSingle,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border =
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier.size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_syncplay),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.groupName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(connectionTextRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = connectionColor,
                            )
                        }
                        if (state.connectionStatus != SyncPlayConnectionStatus.CONNECTED) {
                            TextButton(
                                onClick = onReconnect,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(stringResource(PlayerR.string.syncplay_reconnect))
                            }
                        }
                        SyncPlayStateChip(groupState = group.state)
                    }
                }
            }

            if (!isInPlayer && activeMedia != null) {
                item(key = "now_playing") {
                    SyncPlayNowPlayingCard(
                        media = activeMedia,
                        onOpenPlayer = onRejoinStream,
                    )
                }
            }

            if (participants.isNotEmpty()) {
                item(key = "participants") {
                    Surface(
                        shape = CentralShapes.GroupSingle,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(PlayerR.string.syncplay_participants),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                participants.forEach { participant ->
                                    SyncPlayParticipantChip(participant = participant)
                                }
                            }
                        }
                    }
                }
            }

            if (isInPlayer) {
                item(key = "extra_time_offset") {
                    SyncPlayExtraTimeOffsetCard(
                        extraTimeOffsetMs = state.timingConfig.extraTimeOffsetMs,
                        onOffsetChange = onExtraTimeOffsetChange,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onLeaveGroup,
            enabled = !state.isBusy,
            shape = MaterialTheme.shapes.extraLarge,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(PlayerR.string.syncplay_leave_group))
        }
    }
}

@Composable
private fun SyncPlayNowPlayingCard(
    media: SyncPlayActiveGroupMedia,
    onOpenPlayer: () -> Unit,
) {
    val primaryTitle =
        media.seriesName?.takeIf { it.isNotBlank() }
            ?: media.itemTitle?.takeIf { it.isNotBlank() }
            ?: stringResource(PlayerR.string.syncplay_active_stream_fallback)
    val seasonNum = media.seasonNumber
    val episodeNum = media.episodeNumber
    val year = media.year
    val secondaryLine =
        when {
            seasonNum != null && episodeNum != null ->
                stringResource(
                    PlayerR.string.syncplay_episode_subtitle_format,
                    seasonNum,
                    episodeNum,
                    media.itemTitle.orEmpty(),
                )
            year != null -> year.toString()
            else -> null
        }

    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(PlayerR.string.syncplay_now_playing),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier.width(96.dp)
                            .height(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    if (media.imageUrl != null) {
                        AsyncImage(
                            model = media.imageUrl,
                            contentDescription = primaryTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_play),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = primaryTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!secondaryLine.isNullOrBlank()) {
                        Text(
                            text = secondaryLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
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
                    painter = painterResource(CoreR.drawable.ic_play),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(PlayerR.string.syncplay_open_player))
            }
        }
    }
}

@Composable
private fun SyncPlayExtraTimeOffsetCard(
    extraTimeOffsetMs: Long,
    onOffsetChange: (Long) -> Unit,
) {
    val latestOffsetMs by rememberUpdatedState(extraTimeOffsetMs)
    val latestOnOffsetChange by rememberUpdatedState(onOffsetChange)
    val coroutineScope = rememberCoroutineScope()
    val decreaseContentDesc = stringResource(PlayerR.string.syncplay_extra_time_offset_decrease)
    val increaseContentDesc = stringResource(PlayerR.string.syncplay_extra_time_offset_increase)
    val minusInteractionSource = remember { MutableInteractionSource() }
    val plusInteractionSource = remember { MutableInteractionSource() }

    val formattedValue =
        if (extraTimeOffsetMs == 0L) {
            stringResource(PlayerR.string.syncplay_extra_time_offset_zero)
        } else {
            stringResource(PlayerR.string.syncplay_extra_time_offset_format, extraTimeOffsetMs)
        }

    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(PlayerR.string.syncplay_extra_time_offset_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (extraTimeOffsetMs != 0L) {
                    TextButton(
                        onClick = { onOffsetChange(0L) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(PlayerR.string.reset),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier =
                            Modifier.size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .indication(
                                    minusInteractionSource,
                                    ripple(bounded = true, radius = 22.dp),
                                )
                                .repeatingClickable(
                                    interactionSource = minusInteractionSource,
                                    coroutineScope = coroutineScope,
                                    contentDescription = decreaseContentDesc,
                                    onClick = { latestOnOffsetChange(latestOffsetMs - 10L) },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(id = CoreR.drawable.ic_minus),
                            contentDescription = decreaseContentDesc,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(PlayerR.string.syncplay_extra_time_offset_step_minus),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = formattedValue,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier =
                            Modifier.size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .indication(
                                    plusInteractionSource,
                                    ripple(bounded = true, radius = 22.dp),
                                )
                                .repeatingClickable(
                                    interactionSource = plusInteractionSource,
                                    coroutineScope = coroutineScope,
                                    contentDescription = increaseContentDesc,
                                    onClick = { latestOnOffsetChange(latestOffsetMs + 10L) },
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(id = CoreR.drawable.ic_plus),
                            contentDescription = increaseContentDesc,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(PlayerR.string.syncplay_extra_time_offset_step_plus),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun Modifier.repeatingClickable(
    interactionSource: MutableInteractionSource,
    coroutineScope: CoroutineScope,
    contentDescription: String,
    initialDelayMs: Long = 400L,
    repeatDelayMs: Long = 80L,
    onClick: () -> Unit,
): Modifier {
    return this.semantics {
            role = Role.Button
            onClick(label = contentDescription) {
                onClick()
                true
            }
        }
        .pointerInput(interactionSource, coroutineScope, onClick) {
            detectTapGestures(
                onPress = { offset ->
                    val press = PressInteraction.Press(offset)
                    interactionSource.emit(press)
                    onClick()
                    val job = coroutineScope.launch {
                        delay(initialDelayMs.milliseconds)
                        while (isActive) {
                            onClick()
                            delay(repeatDelayMs.milliseconds)
                        }
                    }
                    try {
                        tryAwaitRelease()
                    } finally {
                        job.cancel()
                        interactionSource.emit(PressInteraction.Release(press))
                    }
                },
            )
        }
}

@Composable
private fun SyncPlayAvailableGroupCard(
    group: GroupInfoDto,
    enabled: Boolean,
    onJoin: () -> Unit,
) {
    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = group.groupName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    SyncPlayStateChip(groupState = group.state)
                }
                val groupedParticipants =
                    remember(group.participants) {
                        groupSyncPlayParticipants(
                            rawParticipants = group.participants,
                            currentUsername = null,
                        )
                    }
                val participantsText = formatSyncPlayParticipantsLabel(groupedParticipants)
                Text(
                    text = participantsText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FilledTonalButton(
                onClick = onJoin,
                enabled = enabled,
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                Text(stringResource(PlayerR.string.syncplay_join))
            }
        }
    }
}

@Composable
private fun SyncPlayNoticeCard(
    text: String,
    @DrawableRes iconRes: Int,
) {
    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.secondaryContainer,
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
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun SyncPlayStateChip(groupState: GroupStateType) {
    val labelRes =
        when (groupState) {
            GroupStateType.PLAYING -> PlayerR.string.syncplay_state_playing
            GroupStateType.PAUSED -> PlayerR.string.syncplay_state_paused
            GroupStateType.WAITING -> PlayerR.string.syncplay_state_waiting
            GroupStateType.IDLE -> PlayerR.string.syncplay_state_idle
        }
    val containerColor =
        when (groupState) {
            GroupStateType.PLAYING -> MaterialTheme.colorScheme.primaryContainer
            GroupStateType.WAITING -> MaterialTheme.colorScheme.tertiaryContainer
            GroupStateType.PAUSED -> MaterialTheme.colorScheme.secondaryContainer
            GroupStateType.IDLE -> MaterialTheme.colorScheme.surfaceVariant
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
                .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

@Composable
private fun SyncPlayParticipantChip(participant: SyncPlayParticipant) {
    val label =
        if (participant.sessionCount > 1) {
            stringResource(
                PlayerR.string.syncplay_participant_multi_device,
                participant.username,
                participant.sessionCount,
            )
        } else {
            participant.username
        }
    val containerColor =
        if (participant.isCurrentUser) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    val textColor =
        if (participant.isCurrentUser) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val border =
        if (participant.isCurrentUser) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        }

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = border,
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

@Preview(showBackground = true, backgroundColor = 0xFF141416)
@Composable
private fun SyncPlayLobbyWithGroupsPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp).height(460.dp)) {
                SyncPlayPanelContent(
                    state =
                        SyncPlayState(
                            availableGroups =
                                listOf(
                                    GroupInfoDto(
                                        groupId = UUID.randomUUID(),
                                        groupName = "Movie Night",
                                        state = GroupStateType.PLAYING,
                                        participants = listOf("Alice", "Bob"),
                                        lastUpdatedAt = DateTime.now(),
                                    ),
                                    GroupInfoDto(
                                        groupId = UUID.randomUUID(),
                                        groupName = "Anime Marathon",
                                        state = GroupStateType.WAITING,
                                        participants = listOf("Charlie"),
                                        lastUpdatedAt = DateTime.now(),
                                    ),
                                ),
                        ),
                    defaultGroupName = "David's group",
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF141416)
@Composable
private fun SyncPlayLobbyLoadingAndErrorPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp).height(380.dp)) {
                SyncPlayPanelContent(
                    state =
                        SyncPlayState(
                            accessType = SyncPlayUserAccessType.JOIN_GROUPS,
                            isLoadingGroups = true,
                            errorMessage = "Timed out loading SyncPlay groups",
                        ),
                    defaultGroupName = "David's group",
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF141416)
@Composable
private fun SyncPlayHomeActiveEpisodePreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp).height(500.dp)) {
                SyncPlayPanelContent(
                    state =
                        SyncPlayState(
                            connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                            isPlayerAttached = false,
                            currentUsername = "David",
                            activeGroup =
                                SyncPlayGroup(
                                    groupId = UUID.randomUUID(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("David", "David", "Alice"),
                                ),
                            participants =
                                listOf(
                                    SyncPlayParticipant(
                                        username = "David",
                                        isCurrentUser = true,
                                        sessionCount = 2,
                                    ),
                                    SyncPlayParticipant(username = "Alice"),
                                ),
                            activeGroupMedia =
                                SyncPlayActiveGroupMedia(
                                    itemId = UUID.randomUUID(),
                                    playlistItemId = UUID.randomUUID(),
                                    seriesName = "Severance",
                                    seasonNumber = 2,
                                    episodeNumber = 4,
                                    itemTitle = "Woe's Hollow",
                                    isGroupPlaying = true,
                                ),
                        ),
                    defaultGroupName = "David's group",
                    isInPlayer = false,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF141416)
@Composable
private fun SyncPlayActiveInPlayerPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp).height(520.dp)) {
                SyncPlayPanelContent(
                    state =
                        SyncPlayState(
                            connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                            isPlayerAttached = true,
                            currentUsername = "David",
                            activeGroup =
                                SyncPlayGroup(
                                    groupId = UUID.randomUUID(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("Alice", "David", "Bob"),
                                ),
                            participants =
                                listOf(
                                    SyncPlayParticipant(username = "Alice"),
                                    SyncPlayParticipant(username = "David", isCurrentUser = true),
                                    SyncPlayParticipant(username = "Bob"),
                                ),
                            timingConfig = SyncPlayTimingConfig(extraTimeOffsetMs = 20L),
                        ),
                    defaultGroupName = "David's group",
                    isInPlayer = true,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF141416)
@Composable
private fun SyncPlayActiveReconnectingPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Box(modifier = Modifier.padding(16.dp).height(560.dp)) {
                SyncPlayPanelContent(
                    state =
                        SyncPlayState(
                            connectionStatus = SyncPlayConnectionStatus.RECONNECTING,
                            isPlayerAttached = true,
                            activeGroup =
                                SyncPlayGroup(
                                    groupId = UUID.randomUUID(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.WAITING,
                                    participants = listOf("Alice", "David"),
                                ),
                            activeGroupMedia =
                                SyncPlayActiveGroupMedia(
                                    itemId = UUID.randomUUID(),
                                    playlistItemId = UUID.randomUUID(),
                                    itemTitle = "Blade Runner 2049",
                                    year = 2017,
                                    isGroupPlaying = true,
                                ),
                        ),
                    defaultGroupName = "David's group",
                    isInPlayer = true,
                )
            }
        }
    }
}

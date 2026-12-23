package dev.jdtech.jellyfin.presentation.syncplay

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PaletteAmber
import dev.jdtech.jellyfin.core.presentation.theme.PaletteRed
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetContainer
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.presentation.syncplay.displayText
import dev.jdtech.jellyfin.player.core.presentation.syncplay.formatExtraTimeOffset
import dev.jdtech.jellyfin.player.core.presentation.syncplay.formatSyncPlayParticipantsLabel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.formattedLabel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.labelRes
import dev.jdtech.jellyfin.player.core.presentation.syncplay.resolvedParticipants
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayActiveGroupMedia
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayGroup
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayParticipant
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimingConfig
import dev.jdtech.jellyfin.player.core.syncplay.groupSyncPlayParticipants
import dev.jdtech.jellyfin.presentation.player.components.CenteredOffsetSliderSection
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toOptimizedImageUri
import kotlin.uuid.Uuid
import org.jellyfin.sdk.model.DateTime
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.SyncPlayUserAccessType

@Composable
private fun syncPlayCardColor(isInPlayer: Boolean): Color =
    MaterialTheme.colorScheme.surfaceContainerLowest

@Composable
private fun syncPlayControlBackground(isInPlayer: Boolean): Color =
    MaterialTheme.colorScheme.surfaceContainer

@Composable
private fun syncPlayCardBorder(): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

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
    onJoinGroup: (Uuid) -> Unit = {},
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
            isInPlayer = isInPlayer,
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
    isInPlayer: Boolean,
    isOffline: Boolean,
    isCastConnected: Boolean,
    onRefresh: () -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (Uuid) -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(if (isInPlayer) 8.dp else 10.dp),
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
                        border = syncPlayCardBorder(),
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
                        color = syncPlayCardColor(isInPlayer),
                        border = syncPlayCardBorder(),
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
                        isInPlayer = isInPlayer,
                        enabled = isJoinCreateAllowed && state.canJoinGroup && !state.isBusy,
                        onJoin = { onJoinGroup(group.groupId.toKotlinUuid()) },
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
            state.resolvedParticipants()
        }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (isInPlayer) 8.dp else 10.dp),
        contentPadding = PaddingValues(bottom = if (isInPlayer) 24.dp else 8.dp),
    ) {
        item(key = "active_room_card") {
            SyncPlayRoomCard(
                group = group,
                connectionStatus = state.connectionStatus,
                participants = participants,
                isBusy = state.isBusy,
                isInPlayer = isInPlayer,
                onLeaveGroup = onLeaveGroup,
                onReconnect = onReconnect,
            )
        }

        if (!isInPlayer && activeMedia != null) {
            item(key = "now_playing") {
                SyncPlayNowPlayingCard(
                    media = activeMedia,
                    isInPlayer = isInPlayer,
                    onOpenPlayer = onRejoinStream,
                )
            }
        }

        if (isInPlayer) {
            item(key = "extra_time_offset") {
                SyncPlayExtraTimeOffsetCard(
                    extraTimeOffsetMs = state.timingConfig.extraTimeOffsetMs,
                    isInPlayer = isInPlayer,
                    onOffsetChange = onExtraTimeOffsetChange,
                )
            }
        }
    }
}

@Composable
private fun SyncPlayRoomCard(
    group: SyncPlayGroup,
    connectionStatus: SyncPlayConnectionStatus,
    participants: List<SyncPlayParticipant>,
    isBusy: Boolean,
    isInPlayer: Boolean,
    onLeaveGroup: () -> Unit,
    onReconnect: () -> Unit,
) {
    val connectionTextRes = connectionStatus.labelRes()
    val connectionColor =
        when (connectionStatus) {
            SyncPlayConnectionStatus.CONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
            SyncPlayConnectionStatus.CONNECTING,
            SyncPlayConnectionStatus.RECONNECTING -> MaterialTheme.colorScheme.primary
            SyncPlayConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.error
        }
    val connectionDotColor =
        when (connectionStatus) {
            SyncPlayConnectionStatus.CONNECTED -> MaterialTheme.colorScheme.primary
            SyncPlayConnectionStatus.CONNECTING,
            SyncPlayConnectionStatus.RECONNECTING -> PaletteAmber
            SyncPlayConnectionStatus.DISCONNECTED -> PaletteRed
        }

    Surface(
        shape = CentralShapes.GroupSingle,
        color = syncPlayCardColor(isInPlayer),
        border = syncPlayCardBorder(),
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
                        painter = painterResource(CoreR.drawable.ic_syncplay),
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
                        Box(
                            modifier =
                                Modifier.size(6.dp)
                                    .clip(CircleShape)
                                    .background(connectionDotColor),
                        )
                        Text(
                            text = stringResource(connectionTextRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = connectionColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        SyncPlayStateChip(groupState = group.state, isInPlayer = isInPlayer)
                    }
                }

                if (connectionStatus != SyncPlayConnectionStatus.CONNECTED) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        border =
                            BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            ),
                        onClick = onReconnect,
                        enabled = !isBusy,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_rotate_ccw),
                                contentDescription =
                                    stringResource(PlayerR.string.syncplay_reconnect),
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
                    border = syncPlayCardBorder(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(PlayerR.string.syncplay_participants),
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
                                    isInPlayer = isInPlayer,
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onLeaveGroup,
                enabled = !isBusy,
                shape = MaterialTheme.shapes.extraLarge,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_x),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(PlayerR.string.syncplay_leave_group),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SyncPlayNowPlayingCard(
    media: SyncPlayActiveGroupMedia,
    isInPlayer: Boolean,
    onOpenPlayer: () -> Unit,
) {
    val (primaryTitle, secondaryLine) = media.displayText()
    val blurPlaceholder =
        remember(media.imageBlurHash) {
            media.imageBlurHash.toBlurHashPainter(width = 64, height = 36, punch = 1.25f)
        }
    val optimizedImageUri =
        media.imageUrl?.toUri().toOptimizedImageUri(widthDp = 240.dp, heightDp = 135.dp)

    Surface(
        shape = CentralShapes.GroupSingle,
        color = syncPlayCardColor(isInPlayer),
        border = syncPlayCardBorder(),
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
                            .background(syncPlayControlBackground(isInPlayer)),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        optimizedImageUri != null -> {
                            AsyncImage(
                                model = optimizedImageUri,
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
                                painter = painterResource(CoreR.drawable.ic_play),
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
                        text = stringResource(PlayerR.string.syncplay_now_playing),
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
    isInPlayer: Boolean,
    onOffsetChange: (Long) -> Unit,
) {
    Surface(
        shape = CentralShapes.GroupSingle,
        color = syncPlayCardColor(isInPlayer),
        border = syncPlayCardBorder(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        CenteredOffsetSliderSection(
            title = stringResource(PlayerR.string.syncplay_extra_time_offset_title),
            valueMs = extraTimeOffsetMs,
            formattedValue = formatExtraTimeOffset(extraTimeOffsetMs),
            minValueMs = -1000L,
            maxValueMs = 1000L,
            sliderSnapStepMs = 5L,
            buttonStepMs = 5L,
            minusStepLabel = stringResource(PlayerR.string.syncplay_extra_time_offset_step_minus),
            plusStepLabel = stringResource(PlayerR.string.syncplay_extra_time_offset_step_plus),
            decreaseContentDescription =
                stringResource(PlayerR.string.syncplay_extra_time_offset_decrease),
            increaseContentDescription =
                stringResource(PlayerR.string.syncplay_extra_time_offset_increase),
            onValueChange = onOffsetChange,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun SyncPlayAvailableGroupCard(
    group: GroupInfoDto,
    isInPlayer: Boolean,
    enabled: Boolean,
    onJoin: () -> Unit,
) {
    Surface(
        shape = CentralShapes.GroupSingle,
        color = syncPlayCardColor(isInPlayer),
        border = syncPlayCardBorder(),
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
                    SyncPlayStateChip(groupState = group.state, isInPlayer = isInPlayer)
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
        border = syncPlayCardBorder(),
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
private fun SyncPlayStateChip(
    groupState: GroupStateType,
    isInPlayer: Boolean = false,
) {
    val labelRes = groupState.labelRes()
    val containerColor =
        when (groupState) {
            GroupStateType.PLAYING -> MaterialTheme.colorScheme.primaryContainer
            GroupStateType.WAITING -> MaterialTheme.colorScheme.tertiaryContainer
            GroupStateType.PAUSED -> MaterialTheme.colorScheme.secondaryContainer
            GroupStateType.IDLE -> syncPlayControlBackground(isInPlayer)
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
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

@Composable
private fun SyncPlayParticipantChip(
    participant: SyncPlayParticipant,
    isInPlayer: Boolean = false,
) {
    val label = participant.formattedLabel()
    val containerColor =
        if (participant.isCurrentUser) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            syncPlayControlBackground(isInPlayer)
        }
    val textColor =
        if (participant.isCurrentUser) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val border =
        if (participant.isCurrentUser) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            syncPlayCardBorder()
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
                                        groupId = Uuid.random().toJavaUuid(),
                                        groupName = "Movie Night",
                                        state = GroupStateType.PLAYING,
                                        participants = listOf("Alice", "Bob"),
                                        lastUpdatedAt = DateTime.now(),
                                    ),
                                    GroupInfoDto(
                                        groupId = Uuid.random().toJavaUuid(),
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
                                    groupId = Uuid.random(),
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
                                    itemId = Uuid.random(),
                                    playlistItemId = Uuid.random(),
                                    seriesName = "Severance",
                                    seasonNumber = 2,
                                    episodeNumber = 4,
                                    itemTitle = "Woe's Hollow",
                                    imageBlurHash = "L6PZfSi_.AyE_3t7t7R**0o#DgR4",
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

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, widthDp = 380)
@Composable
private fun SyncPlayActiveInPlayerPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                SyncPlayPanelContent(
                    state =
                        SyncPlayState(
                            connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                            isPlayerAttached = true,
                            currentUsername = "David",
                            activeGroup =
                                SyncPlayGroup(
                                    groupId = Uuid.random(),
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
                            timingConfig = SyncPlayTimingConfig(extraTimeOffsetMs = 120L),
                        ),
                    defaultGroupName = "David's group",
                    isInPlayer = true,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, widthDp = 432)
@Composable
private fun SyncPlayActiveInPlayerMultiSessionPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                SyncPlayPanelContent(
                    state =
                        SyncPlayState(
                            connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                            isPlayerAttached = true,
                            currentUsername = "David",
                            activeGroup =
                                SyncPlayGroup(
                                    groupId = Uuid.random(),
                                    groupName = "Sci-Fi Weekend Marathon",
                                    state = GroupStateType.PAUSED,
                                    participants =
                                        listOf(
                                            "David",
                                            "David",
                                            "Alice",
                                            "Alice",
                                            "Alice",
                                            "Bob",
                                        ),
                                ),
                            participants =
                                listOf(
                                    SyncPlayParticipant(
                                        username = "David",
                                        isCurrentUser = true,
                                        sessionCount = 2,
                                    ),
                                    SyncPlayParticipant(username = "Alice", sessionCount = 3),
                                    SyncPlayParticipant(username = "Bob", sessionCount = 1),
                                ),
                            timingConfig = SyncPlayTimingConfig(extraTimeOffsetMs = 0L),
                        ),
                    defaultGroupName = "David's group",
                    isInPlayer = true,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, widthDp = 380)
@Composable
private fun SyncPlayActiveReconnectingPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                SyncPlayPanelContent(
                    state =
                        SyncPlayState(
                            connectionStatus = SyncPlayConnectionStatus.RECONNECTING,
                            isPlayerAttached = true,
                            currentUsername = "David",
                            activeGroup =
                                SyncPlayGroup(
                                    groupId = Uuid.random(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.WAITING,
                                    participants = listOf("Alice", "David"),
                                ),
                            participants =
                                listOf(
                                    SyncPlayParticipant(username = "Alice"),
                                    SyncPlayParticipant(username = "David", isCurrentUser = true),
                                ),
                            activeGroupMedia =
                                SyncPlayActiveGroupMedia(
                                    itemId = Uuid.random(),
                                    playlistItemId = Uuid.random(),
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

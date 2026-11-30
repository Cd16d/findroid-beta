package dev.jdtech.jellyfin.presentation.player.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ClickableSurfaceScale
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PlayerTvSidePanelContainer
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
import org.jellyfin.sdk.model.DateTime
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.SyncPlayUserAccessType

/**
 * Fullscreen TV modal dialog hosting [TvSyncPlayPanel] for creating, browsing, joining, and
 * managing SyncPlay rooms from the TV home screen.
 */
@Composable
fun TvSyncPlayDialog(
    state: SyncPlayState,
    defaultGroupName: String,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (UUID) -> Unit,
    onLeaveGroup: () -> Unit,
    modifier: Modifier = Modifier,
    onRejoinStream: () -> Unit = {},
    onReconnect: () -> Unit = {},
) {
    val initialFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { onRefresh() }
    LaunchedEffect(state.isActive) { runCatching { initialFocusRequester.requestFocus() } }

    BackHandler(onBack = onDismiss)

    Box(
        modifier =
            modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.78f)).padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CentralShapes.LargeCard,
            colors = SurfaceDefaults.colors(containerColor = Color(0xFF1A1A1E)),
            modifier = Modifier.width(520.dp).height(540.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_syncplay),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = stringResource(PlayerR.string.syncplay_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(16.dp))
                TvSyncPlayPanel(
                    state = state,
                    defaultGroupName = defaultGroupName,
                    isInPlayer = false,
                    initialFocusRequester = initialFocusRequester,
                    onRefresh = onRefresh,
                    onCreateGroup = onCreateGroup,
                    onJoinGroup = onJoinGroup,
                    onLeaveGroup = {
                        onLeaveGroup()
                        onDismiss()
                    },
                    onRejoinStream = {
                        onRejoinStream()
                        onDismiss()
                    },
                    onReconnect = onReconnect,
                )
            }
        }
    }
}

/**
 * D-pad focusable SyncPlay panel used inside both [TvSyncPlayDialog] and the TV player's
 * [PlayerSidePanel].
 */
@Composable
fun TvSyncPlayPanel(
    state: SyncPlayState,
    defaultGroupName: String,
    modifier: Modifier = Modifier,
    isInPlayer: Boolean = false,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    onRefresh: () -> Unit = {},
    onCreateGroup: (String) -> Unit = {},
    onJoinGroup: (UUID) -> Unit = {},
    onLeaveGroup: () -> Unit = {},
    onRejoinStream: () -> Unit = {},
    onReconnect: () -> Unit = {},
    onExtraTimeOffsetChange: (Long) -> Unit = {},
) {
    Box(modifier = modifier) {
        val activeGroup = state.activeGroup
        if (activeGroup == null) {
            TvSyncPlayLobbyContent(
                state = state,
                defaultGroupName = defaultGroupName,
                initialFocusRequester = initialFocusRequester,
                onRefresh = onRefresh,
                onCreateGroup = onCreateGroup,
                onJoinGroup = onJoinGroup,
            )
        } else {
            TvSyncPlayActiveContent(
                state = state,
                group = activeGroup,
                isInPlayer = isInPlayer,
                initialFocusRequester = initialFocusRequester,
                onRejoinStream = onRejoinStream,
                onReconnect = onReconnect,
                onExtraTimeOffsetChange = onExtraTimeOffsetChange,
                onLeaveGroup = onLeaveGroup,
            )
        }
    }
}

@Composable
private fun TvSyncPlayLobbyContent(
    state: SyncPlayState,
    defaultGroupName: String,
    initialFocusRequester: FocusRequester,
    onRefresh: () -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (UUID) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            item(key = "tv_refresh_groups") {
                NavigationItem(
                    title = stringResource(PlayerR.string.syncplay_available_groups),
                    subtitle = stringResource(PlayerR.string.syncplay_refresh),
                    iconRes = CoreR.drawable.ic_rotate_ccw,
                    onClick = onRefresh,
                    enabled = state.isAvailable && !state.isLoadingGroups && !state.isBusy,
                    modifier = Modifier.focusRequester(initialFocusRequester),
                    trailingContent = {
                        if (state.isLoadingGroups) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LocalContentColor.current,
                            )
                        }
                    },
                )
            }

            if (!state.isAvailable && state.accessType != SyncPlayUserAccessType.NONE) {
                item(key = "tv_offline_notice") {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(PanelItemShape)
                                .background(PlayerTvSidePanelContainer)
                                .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_server_off),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(PlayerR.string.syncplay_offline_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            if (state.errorMessage != null) {
                item(key = "tv_error") {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }

            if (state.availableGroups.isEmpty()) {
                item(key = "tv_empty") {
                    Text(
                        text = stringResource(PlayerR.string.syncplay_no_groups),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
            } else {
                items(
                    items = state.availableGroups,
                    key = { group -> group.groupId },
                ) { group ->
                    val stateLabel =
                        when (group.state) {
                            GroupStateType.PLAYING ->
                                stringResource(PlayerR.string.syncplay_state_playing)
                            GroupStateType.PAUSED ->
                                stringResource(PlayerR.string.syncplay_state_paused)
                            GroupStateType.WAITING ->
                                stringResource(PlayerR.string.syncplay_state_waiting)
                            GroupStateType.IDLE ->
                                stringResource(PlayerR.string.syncplay_state_idle)
                        }
                    val groupedParticipants =
                        remember(group.participants) {
                            groupSyncPlayParticipants(
                                rawParticipants = group.participants,
                                currentUsername = null,
                            )
                        }
                    val participantsLabel = formatSyncPlayParticipantsLabel(groupedParticipants)
                    NavigationItem(
                        title = group.groupName,
                        subtitle =
                            stringResource(
                                PlayerR.string.syncplay_group_subtitle_format,
                                stateLabel,
                                participantsLabel,
                            ),
                        iconRes = CoreR.drawable.ic_syncplay,
                        onClick = { onJoinGroup(group.groupId) },
                        enabled = state.canJoinGroup && !state.isBusy,
                    )
                }
            }
        }

        if (state.canCreateGroup) {
            Spacer(Modifier.height(8.dp))
            NavigationItem(
                title = stringResource(PlayerR.string.syncplay_create_group),
                subtitle = defaultGroupName,
                iconRes = CoreR.drawable.ic_plus,
                onClick = { onCreateGroup(defaultGroupName) },
                enabled = !state.isBusy,
                trailingContent = {
                    if (state.isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun TvSyncPlayActiveContent(
    state: SyncPlayState,
    group: SyncPlayGroup,
    isInPlayer: Boolean,
    initialFocusRequester: FocusRequester,
    onRejoinStream: () -> Unit,
    onReconnect: () -> Unit,
    onExtraTimeOffsetChange: (Long) -> Unit,
    onLeaveGroup: () -> Unit,
) {
    val activeMedia = state.activeGroupMedia
    val showHomeNowPlaying = !isInPlayer && activeMedia != null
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

    val focusRejoinModifier =
        if (showHomeNowPlaying) Modifier.focusRequester(initialFocusRequester) else Modifier
    val focusLeaveModifier =
        if (!showHomeNowPlaying) Modifier.focusRequester(initialFocusRequester) else Modifier

    val stateLabelRes =
        when (group.state) {
            GroupStateType.PLAYING -> PlayerR.string.syncplay_state_playing
            GroupStateType.PAUSED -> PlayerR.string.syncplay_state_paused
            GroupStateType.WAITING -> PlayerR.string.syncplay_state_waiting
            GroupStateType.IDLE -> PlayerR.string.syncplay_state_idle
        }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            item(key = "tv_active_header") {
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
                        SyncPlayConnectionStatus.CONNECTED -> Color.White.copy(alpha = 0.65f)
                        SyncPlayConnectionStatus.CONNECTING,
                        SyncPlayConnectionStatus.RECONNECTING -> MaterialTheme.colorScheme.primary
                        SyncPlayConnectionStatus.DISCONNECTED -> MaterialTheme.colorScheme.error
                    }
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(PanelItemShape)
                            .background(PlayerTvSidePanelContainer)
                            .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.groupName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(connectionTextRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = connectionColor,
                        )
                    }
                    Box(
                        modifier =
                            Modifier.clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = stringResource(stateLabelRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (state.connectionStatus != SyncPlayConnectionStatus.CONNECTED) {
                item(key = "tv_reconnect") {
                    NavigationItem(
                        title = stringResource(PlayerR.string.syncplay_reconnect),
                        iconRes = CoreR.drawable.ic_rotate_ccw,
                        onClick = onReconnect,
                    )
                }
            }

            if (showHomeNowPlaying) {
                item(key = "tv_now_playing") {
                    TvSyncPlayNowPlayingCard(
                        media = activeMedia,
                        onOpenPlayer = onRejoinStream,
                        modifier = focusRejoinModifier,
                    )
                }
            }

            if (participants.isNotEmpty()) {
                item(key = "tv_participants") {
                    Column(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(PanelItemShape)
                                .background(PlayerTvSidePanelContainer)
                                .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(PlayerR.string.syncplay_participants),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            participants.forEach { participant ->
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier =
                                        Modifier.clip(CircleShape)
                                            .background(
                                                if (participant.isCurrentUser) {
                                                    MaterialTheme.colorScheme.primary.copy(
                                                        alpha = 0.28f,
                                                    )
                                                } else {
                                                    Color.White.copy(alpha = 0.1f)
                                                },
                                            )
                                            .padding(
                                                start = 4.dp,
                                                end = 10.dp,
                                                top = 4.dp,
                                                bottom = 4.dp,
                                            ),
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
                                            if (participant.isCurrentUser) FontWeight.Bold
                                            else FontWeight.Medium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isInPlayer) {
                item(key = "tv_extra_offset") {
                    val offsetMs = state.timingConfig.extraTimeOffsetMs
                    val offsetText =
                        if (offsetMs == 0L) {
                            stringResource(PlayerR.string.syncplay_extra_time_offset_zero)
                        } else {
                            stringResource(
                                PlayerR.string.syncplay_extra_time_offset_format,
                                offsetMs,
                            )
                        }
                    TvExtraOffsetRow(
                        title = stringResource(PlayerR.string.syncplay_extra_time_offset_title),
                        valueText = offsetText,
                        showReset = offsetMs != 0L,
                        onDecrement = { onExtraTimeOffsetChange(offsetMs - 10L) },
                        onIncrement = { onExtraTimeOffsetChange(offsetMs + 10L) },
                        onReset = { onExtraTimeOffsetChange(0L) },
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        NavigationItem(
            title = stringResource(PlayerR.string.syncplay_leave_group),
            iconRes = CoreR.drawable.ic_x,
            onClick = onLeaveGroup,
            modifier = focusLeaveModifier,
        )
    }
}

@Composable
private fun TvSyncPlayNowPlayingCard(
    media: SyncPlayActiveGroupMedia,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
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

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(PanelItemShape)
                .background(PlayerTvSidePanelContainer)
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier.width(88.dp)
                        .height(50.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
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
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(PlayerR.string.syncplay_now_playing),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = primaryTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!secondaryLine.isNullOrBlank()) {
                    Text(
                        text = secondaryLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        NavigationItem(
            title = stringResource(PlayerR.string.syncplay_open_player),
            iconRes = CoreR.drawable.ic_play,
            onClick = onOpenPlayer,
            modifier = modifier,
        )
    }
}

@Composable
private fun TvExtraOffsetRow(
    title: String,
    valueText: String,
    showReset: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onReset: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(PanelItemShape)
                .background(PlayerTvSidePanelContainer)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
        if (showReset) {
            Surface(
                onClick = onReset,
                shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black,
                    ),
                border =
                    ClickableSurfaceDefaults.border(
                        focusedBorder =
                            Border(BorderStroke(2.dp, Color.White), shape = CircleShape),
                    ),
                scale = ClickableSurfaceScale.None,
                modifier = Modifier.height(34.dp),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(PlayerR.string.reset),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalContentColor.current,
                    )
                }
            }
        }
        Surface(
            onClick = onDecrement,
            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.14f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black,
                ),
            scale = ClickableSurfaceScale.None,
            modifier = Modifier.size(34.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_minus),
                    contentDescription =
                        stringResource(PlayerR.string.syncplay_extra_time_offset_decrease),
                    tint = LocalContentColor.current,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Surface(
            onClick = onIncrement,
            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.14f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black,
                ),
            scale = ClickableSurfaceScale.None,
            modifier = Modifier.size(34.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_plus),
                    contentDescription =
                        stringResource(PlayerR.string.syncplay_extra_time_offset_increase),
                    tint = LocalContentColor.current,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvSyncPlayPanelLobbyPreview() {
    FindroidTheme {
        Box(modifier = Modifier.background(Color.Black).padding(24.dp).width(360.dp)) {
            TvSyncPlayPanel(
                state =
                    SyncPlayState(
                        availableGroups =
                            listOf(
                                GroupInfoDto(
                                    groupId = UUID.randomUUID(),
                                    groupName = "Living Room",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("Alice", "Bob"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                            ),
                    ),
                defaultGroupName = "David's group",
                initialFocusRequester = remember { FocusRequester() },
            )
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvSyncPlayPanelActivePreview() {
    FindroidTheme {
        Box(modifier = Modifier.background(Color.Black).padding(24.dp).width(360.dp)) {
            TvSyncPlayPanel(
                state =
                    SyncPlayState(
                        connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                        isPlayerAttached = true,
                        currentUsername = "David",
                        activeGroup =
                            SyncPlayGroup(
                                groupId = UUID.randomUUID(),
                                groupName = "Living Room",
                                state = GroupStateType.PLAYING,
                                participants = listOf("Alice", "David"),
                            ),
                        participants =
                            listOf(
                                SyncPlayParticipant(username = "Alice"),
                                SyncPlayParticipant(username = "David", isCurrentUser = true),
                            ),
                        timingConfig = SyncPlayTimingConfig(extraTimeOffsetMs = 10L),
                    ),
                defaultGroupName = "David's group",
                isInPlayer = true,
                initialFocusRequester = remember { FocusRequester() },
            )
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvSyncPlayPanelHomeNowPlayingPreview() {
    FindroidTheme {
        Box(modifier = Modifier.background(Color.Black).padding(24.dp).width(360.dp)) {
            TvSyncPlayPanel(
                state =
                    SyncPlayState(
                        connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                        isPlayerAttached = false,
                        currentUsername = "David",
                        activeGroup =
                            SyncPlayGroup(
                                groupId = UUID.randomUUID(),
                                groupName = "Living Room",
                                state = GroupStateType.PLAYING,
                                participants = listOf("Alice", "David", "David"),
                            ),
                        participants =
                            listOf(
                                SyncPlayParticipant(username = "Alice"),
                                SyncPlayParticipant(
                                    username = "David",
                                    isCurrentUser = true,
                                    sessionCount = 2,
                                ),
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
                isInPlayer = false,
                initialFocusRequester = remember { FocusRequester() },
            )
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvSyncPlayDialogPreview() {
    FindroidTheme {
        TvSyncPlayDialog(
            state =
                SyncPlayState(
                    connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                    activeGroup =
                        SyncPlayGroup(
                            groupId = UUID.randomUUID(),
                            groupName = "Living Room",
                            state = GroupStateType.PLAYING,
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
            onDismiss = {},
            onRefresh = {},
            onCreateGroup = {},
            onJoinGroup = {},
            onLeaveGroup = {},
        )
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvSyncPlayPanelReconnectingPreview() {
    FindroidTheme {
        Box(modifier = Modifier.background(Color.Black).padding(24.dp).width(360.dp)) {
            TvSyncPlayPanel(
                state =
                    SyncPlayState(
                        connectionStatus = SyncPlayConnectionStatus.RECONNECTING,
                        isPlayerAttached = true,
                        currentUsername = "David",
                        activeGroup =
                            SyncPlayGroup(
                                groupId = UUID.randomUUID(),
                                groupName = "Living Room",
                                state = GroupStateType.WAITING,
                                participants = listOf("Alice", "David"),
                            ),
                    ),
                defaultGroupName = "David's group",
                isInPlayer = true,
                initialFocusRequester = remember { FocusRequester() },
            )
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun TvSyncPlayPanelOfflinePreview() {
    FindroidTheme {
        Box(modifier = Modifier.background(Color.Black).padding(24.dp).width(360.dp)) {
            TvSyncPlayPanel(
                state =
                    SyncPlayState(
                        isAvailable = false,
                        accessType = SyncPlayUserAccessType.CREATE_AND_JOIN_GROUPS,
                    ),
                defaultGroupName = "David's group",
                isInPlayer = false,
                initialFocusRequester = remember { FocusRequester() },
            )
        }
    }
}

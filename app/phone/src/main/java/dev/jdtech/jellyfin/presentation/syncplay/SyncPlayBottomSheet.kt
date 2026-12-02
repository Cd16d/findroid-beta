package dev.jdtech.jellyfin.presentation.syncplay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayGroup
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.rememberBottomSheetSafePadding
import java.util.UUID
import org.jellyfin.sdk.model.api.GroupStateType

/**
 * Standalone [ModalBottomSheet] for browsing, creating, joining, and managing SyncPlay rooms from
 * outside the video player (Account Menu and Home Header).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncPlayBottomSheet(
    state: SyncPlayState,
    defaultGroupName: String,
    isOffline: Boolean,
    isCastConnected: Boolean,
    onDismissRequest: () -> Unit,
    onRefresh: () -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (UUID) -> Unit,
    onLeaveGroup: () -> Unit,
    onRejoinStream: () -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
    onReconnect: () -> Unit = {},
) {
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    LaunchedEffect(Unit) { onRefresh() }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        SyncPlayBottomSheetLayout(
            state = state,
            defaultGroupName = defaultGroupName,
            isOffline = isOffline,
            isCastConnected = isCastConnected,
            onRefresh = onRefresh,
            onCreateGroup = onCreateGroup,
            onJoinGroup = onJoinGroup,
            onLeaveGroup = onLeaveGroup,
            onRejoinStream = {
                onRejoinStream()
                onDismissRequest()
            },
            onClearError = onClearError,
            onReconnect = onReconnect,
        )
    }
}

@Composable
private fun SyncPlayBottomSheetLayout(
    state: SyncPlayState,
    defaultGroupName: String,
    isOffline: Boolean,
    isCastConnected: Boolean,
    onRefresh: () -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (UUID) -> Unit,
    onLeaveGroup: () -> Unit,
    onRejoinStream: () -> Unit,
    onClearError: () -> Unit,
    onReconnect: () -> Unit = {},
) {
    val safePadding = rememberBottomSheetSafePadding(handleImeInsets = true)
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = safePadding.start + MaterialTheme.spacings.default,
                    end = safePadding.end + MaterialTheme.spacings.default,
                    bottom = safePadding.bottom + MaterialTheme.spacings.default,
                ),
    ) {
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
            Column {
                Text(
                    text = stringResource(PlayerR.string.syncplay_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(PlayerR.string.syncplay_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        SyncPlayPanelContent(
            state = state,
            defaultGroupName = defaultGroupName,
            isInPlayer = false,
            isOffline = isOffline,
            isCastConnected = isCastConnected,
            onRefresh = onRefresh,
            onCreateGroup = onCreateGroup,
            onJoinGroup = onJoinGroup,
            onLeaveGroup = onLeaveGroup,
            onRejoinStream = onRejoinStream,
            onReconnect = onReconnect,
            onClearError = onClearError,
            modifier = Modifier.heightIn(max = 520.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SyncPlayBottomSheetLobbyPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            SyncPlayBottomSheetLayout(
                state = SyncPlayState(),
                defaultGroupName = "David's group",
                isOffline = false,
                isCastConnected = false,
                onRefresh = {},
                onCreateGroup = {},
                onJoinGroup = {},
                onLeaveGroup = {},
                onRejoinStream = {},
                onClearError = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SyncPlayBottomSheetActivePreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            SyncPlayBottomSheetLayout(
                state =
                    SyncPlayState(
                        connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                        activeGroup =
                            SyncPlayGroup(
                                groupId = UUID.randomUUID(),
                                groupName = "Movie Night",
                                state = GroupStateType.PLAYING,
                                participants = listOf("Alice", "David"),
                            ),
                    ),
                defaultGroupName = "David's group",
                isOffline = false,
                isCastConnected = false,
                onRefresh = {},
                onCreateGroup = {},
                onJoinGroup = {},
                onLeaveGroup = {},
                onRejoinStream = {},
                onClearError = {},
            )
        }
    }
}

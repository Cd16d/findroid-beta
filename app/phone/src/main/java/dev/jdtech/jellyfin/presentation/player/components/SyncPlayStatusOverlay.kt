package dev.jdtech.jellyfin.presentation.player.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.presentation.syncplay.persistentStatusMessage
import dev.jdtech.jellyfin.player.core.presentation.syncplay.toMessage
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayGroup
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNotification
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.jellyfin.sdk.model.api.GroupStateType

/**
 * Standalone top-bar pill displayed only while a SyncPlay session is active, styled after
 * [PlayerTopBar]'s Sleep Timer pill.
 */
@Composable
fun SyncPlayTopBarPill(
    participantCount: Int,
    isWaiting: Boolean,
    isReconnecting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPending = isWaiting || isReconnecting
    val backgroundColor by
        animateColorAsState(
            targetValue =
                if (isPending) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.primary
                },
            label = "syncplay_pill_bg",
        )
    Box(
        modifier =
            modifier
                .clip(CircleShape)
                .background(backgroundColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, radius = 22.dp),
                    onClick = onClick,
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isPending) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Icon(
                    painter = painterResource(id = CoreR.drawable.ic_syncplay),
                    contentDescription = stringResource(id = PlayerR.string.syncplay_title),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Text(
                text = participantCount.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

/**
 * Non-intrusive top-center player pill surfacing SyncPlay connection/waiting states and transient
 * group events (`Paused by group`, `Alice joined`, etc.).
 */
@Composable
fun SyncPlayStatusBanner(
    syncPlayState: SyncPlayState,
    modifier: Modifier = Modifier,
    notifications: Flow<SyncPlayNotification> = emptyFlow(),
    suppressDisplay: Boolean = false,
) {
    val context = LocalContext.current
    var transientMessage by remember { mutableStateOf<String?>(null) }
    var transientSeq by remember { mutableLongStateOf(0L) }

    LaunchedEffect(notifications) {
        notifications.collect { notification ->
            val msg = notification.toMessage(context)
            if (msg.isNotBlank()) {
                transientMessage = msg
                transientSeq++
            }
        }
    }

    LaunchedEffect(transientMessage, transientSeq) {
        if (transientMessage != null) {
            delay(2_500L.milliseconds)
            transientMessage = null
        }
    }

    val persistentMessage = syncPlayState.persistentStatusMessage()

    val displayMessage = persistentMessage ?: transientMessage
    var lastDisplayText by remember { mutableStateOf("") }
    if (displayMessage != null) {
        lastDisplayText = displayMessage
    }
    AnimatedVisibility(
        visible = !suppressDisplay && displayMessage != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        PlayerFeedbackPill(
            text = lastDisplayText,
            leadingIcon = CoreR.drawable.ic_syncplay,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun SyncPlayTopBarPillPlayingPreview() {
    FindroidTheme(darkTheme = true) {
        SyncPlayTopBarPill(
            participantCount = 3,
            isWaiting = false,
            isReconnecting = false,
            onClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun SyncPlayTopBarPillWaitingPreview() {
    FindroidTheme(darkTheme = true) {
        SyncPlayTopBarPill(
            participantCount = 2,
            isWaiting = true,
            isReconnecting = false,
            onClick = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun SyncPlayStatusBannerWaitingPreview() {
    FindroidTheme(darkTheme = true) {
        SyncPlayStatusBanner(
            syncPlayState =
                SyncPlayState(
                    connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                    activeGroup =
                        SyncPlayGroup(
                            groupId = UUID.randomUUID(),
                            groupName = "Movie Night",
                            state = GroupStateType.WAITING,
                            participants = listOf("Alice", "Bob"),
                        ),
                ),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun SyncPlayStatusBannerReconnectingPreview() {
    FindroidTheme(darkTheme = true) {
        SyncPlayStatusBanner(
            syncPlayState =
                SyncPlayState(
                    connectionStatus = SyncPlayConnectionStatus.RECONNECTING,
                    activeGroup =
                        SyncPlayGroup(
                            groupId = UUID.randomUUID(),
                            groupName = "Movie Night",
                            state = GroupStateType.PLAYING,
                            participants = listOf("Alice", "Bob"),
                        ),
                ),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun SyncPlayStatusBannerDisconnectedPreview() {
    FindroidTheme(darkTheme = true) {
        SyncPlayStatusBanner(
            syncPlayState =
                SyncPlayState(
                    connectionStatus = SyncPlayConnectionStatus.DISCONNECTED,
                    activeGroup =
                        SyncPlayGroup(
                            groupId = UUID.randomUUID(),
                            groupName = "Movie Night",
                            state = GroupStateType.PLAYING,
                            participants = listOf("Alice", "Bob"),
                        ),
                ),
        )
    }
}

package dev.jdtech.jellyfin.player.core.presentation.syncplay

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.jdtech.jellyfin.core.presentation.theme.PaletteAmber
import dev.jdtech.jellyfin.core.presentation.theme.PaletteRed
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayActiveGroupMedia
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNotification
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayParticipant
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.groupSyncPlayParticipants
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.SendCommandType

/** Formats a transient [SyncPlayNotification] into a localized message for the player banner. */
fun SyncPlayNotification.toMessage(context: Context): String =
    when (this) {
        is SyncPlayNotification.UserJoined ->
            context.getString(PlayerR.string.syncplay_user_joined, username)
        is SyncPlayNotification.UserLeft ->
            context.getString(PlayerR.string.syncplay_user_left, username)
        is SyncPlayNotification.RemoteCommandReceived ->
            when (command) {
                SendCommandType.PAUSE -> context.getString(PlayerR.string.syncplay_paused_by_group)
                SendCommandType.UNPAUSE ->
                    context.getString(PlayerR.string.syncplay_resumed_by_group)
                SendCommandType.SEEK -> context.getString(PlayerR.string.syncplay_seeked_by_group)
                SendCommandType.STOP -> context.getString(PlayerR.string.syncplay_stopped_by_group)
            }
        is SyncPlayNotification.Reconnected ->
            context.getString(PlayerR.string.syncplay_reconnected)
        is SyncPlayNotification.GroupLeft -> context.getString(PlayerR.string.syncplay_group_left)
        is SyncPlayNotification.GroupDoesNotExist ->
            context.getString(PlayerR.string.syncplay_group_not_found)
        is SyncPlayNotification.LibraryAccessDenied ->
            context.getString(PlayerR.string.syncplay_library_access_denied)
        is SyncPlayNotification.SkipToSync ->
            context.getString(PlayerR.string.syncplay_skip_to_sync)
        is SyncPlayNotification.Error -> message
    }

/**
 * Returns the persistent SyncPlay status banner message when reconnecting, disconnected, or waiting
 * for the group, or `null` when normal playback notifications may be shown.
 */
@Composable
fun SyncPlayState.persistentStatusMessage(): String? =
    when {
        isIndicatorReconnecting -> stringResource(PlayerR.string.syncplay_reconnecting)
        isIndicatorDisconnected -> stringResource(PlayerR.string.syncplay_status_disconnected)
        isActive && (activeGroup?.state == GroupStateType.WAITING || isCommandPending) ->
            stringResource(PlayerR.string.syncplay_waiting_for_group)
        else -> null
    }

/** Derives the default SyncPlay group name from the signed-in username, falling back safely. */
@Composable
fun resolveDefaultSyncPlayGroupName(username: String?): String =
    username
        ?.takeIf { it.isNotBlank() }
        ?.let { name -> stringResource(PlayerR.string.syncplay_default_group_name, name) }
        ?: stringResource(PlayerR.string.syncplay_title)

val SyncPlayState.isIndicatorReconnecting: Boolean
    get() =
        isActive &&
            (connectionStatus == SyncPlayConnectionStatus.CONNECTING ||
                connectionStatus == SyncPlayConnectionStatus.RECONNECTING)

val SyncPlayState.isIndicatorDisconnected: Boolean
    get() = isActive && connectionStatus == SyncPlayConnectionStatus.DISCONNECTED

val SyncPlayState.isIndicatorPlaying: Boolean
    get() =
        isActive &&
            connectionStatus == SyncPlayConnectionStatus.CONNECTED &&
            activeGroupMedia != null &&
            activeGroup?.state != GroupStateType.IDLE

/**
 * Resolves the status badge dot color for SyncPlay header indicators, or `null` when connected and
 * idle.
 */
fun resolveSyncPlayIndicatorDotColor(
    isDisconnected: Boolean,
    isReconnecting: Boolean,
    isPlaying: Boolean,
    playingColor: Color,
): Color? =
    when {
        isDisconnected -> PaletteRed
        isReconnecting -> PaletteAmber
        isPlaying -> playingColor
        else -> null
    }

val SyncPlayState.isSyncPlayBufferingOrWaiting: Boolean
    get() = isActive && (activeGroup?.state == GroupStateType.WAITING || isCommandPending)

/** Returns pre-resolved participants or falls back to deduplicating raw group participants. */
fun SyncPlayState.resolvedParticipants(): List<SyncPlayParticipant> {
    val rawParticipants = activeGroup?.participants.orEmpty()
    return participants.ifEmpty {
        groupSyncPlayParticipants(
            rawParticipants = rawParticipants,
            currentUsername = currentUsername,
        )
    }
}

/** Formats the manual extra time offset in milliseconds for SyncPlay UI controls. */
@Composable
fun formatExtraTimeOffset(offsetMs: Long): String =
    if (offsetMs == 0L) {
        stringResource(PlayerR.string.syncplay_extra_time_offset_zero)
    } else {
        stringResource(PlayerR.string.syncplay_extra_time_offset_format, offsetMs)
    }

/** Refreshes the active SyncPlay group when its player panel opens, or closes it if inactive. */
@Composable
fun SyncPlayPanelAutoRefreshEffect(
    isSyncPlayPanelOpen: Boolean,
    isSyncPlayActive: Boolean,
    onRefreshGroup: () -> Unit,
    onClosePanel: () -> Unit,
) {
    val currentOnRefresh by rememberUpdatedState(onRefreshGroup)
    val currentOnClose by rememberUpdatedState(onClosePanel)
    LaunchedEffect(isSyncPlayPanelOpen, isSyncPlayActive) {
        if (isSyncPlayPanelOpen) {
            if (!isSyncPlayActive) {
                currentOnClose()
            } else {
                currentOnRefresh()
            }
        }
    }
}

/** Maps [SyncPlayConnectionStatus] to its localized status string resource. */
@StringRes
fun SyncPlayConnectionStatus.labelRes(): Int =
    when (this) {
        SyncPlayConnectionStatus.CONNECTED -> PlayerR.string.syncplay_status_connected
        SyncPlayConnectionStatus.CONNECTING,
        SyncPlayConnectionStatus.RECONNECTING -> PlayerR.string.syncplay_status_connecting
        SyncPlayConnectionStatus.DISCONNECTED -> PlayerR.string.syncplay_status_disconnected
    }

/** Maps Jellyfin [GroupStateType] to its localized SyncPlay room state string resource. */
@StringRes
fun GroupStateType.labelRes(): Int =
    when (this) {
        GroupStateType.PLAYING -> PlayerR.string.syncplay_state_playing
        GroupStateType.PAUSED -> PlayerR.string.syncplay_state_paused
        GroupStateType.WAITING -> PlayerR.string.syncplay_state_waiting
        GroupStateType.IDLE -> PlayerR.string.syncplay_state_idle
    }

data class SyncPlayMediaDisplayText(
    val primaryTitle: String,
    val secondaryLine: String?,
)

/** Resolves display titles for an active group's currently playing media item or episode. */
@Composable
fun SyncPlayActiveGroupMedia.displayText(): SyncPlayMediaDisplayText {
    val primaryTitle =
        seriesName?.takeIf { it.isNotBlank() }
            ?: itemTitle?.takeIf { it.isNotBlank() }
            ?: stringResource(PlayerR.string.syncplay_active_stream_fallback)
    val seasonNum = seasonNumber
    val episodeNum = episodeNumber
    val releaseYear = year
    val secondaryLine =
        when {
            seasonNum != null && episodeNum != null ->
                stringResource(
                    PlayerR.string.syncplay_episode_subtitle_format,
                    seasonNum,
                    episodeNum,
                    itemTitle.orEmpty(),
                )
            releaseYear != null -> releaseYear.toString()
            else -> null
        }
    return SyncPlayMediaDisplayText(primaryTitle = primaryTitle, secondaryLine = secondaryLine)
}

/** Formats a participant chip label, appending device count when > 1. */
@Composable
fun SyncPlayParticipant.formattedLabel(): String =
    if (sessionCount > 1) {
        stringResource(PlayerR.string.syncplay_participant_multi_device, username, sessionCount)
    } else {
        username
    }

/**
 * Tracks persistent and transient SyncPlay banner text for player overlays, returning whether a
 * banner should currently be visible paired with the latest non-blank text for smooth fade-outs.
 */
@Composable
fun rememberSyncPlayBannerState(
    syncPlayState: SyncPlayState,
    notifications: Flow<SyncPlayNotification>,
): Pair<Boolean, String> {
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

    val displayMessage = syncPlayState.persistentStatusMessage() ?: transientMessage
    var lastDisplayText by remember { mutableStateOf("") }
    if (displayMessage != null) {
        lastDisplayText = displayMessage
    }
    return (displayMessage != null) to lastDisplayText
}

/**
 * Formats grouped SyncPlay participants for summary text, appending session counts only when a user
 * has more than one active device in the group.
 */
@Composable
fun formatSyncPlayParticipantsLabel(participants: List<SyncPlayParticipant>): String {
    if (participants.isEmpty()) {
        return stringResource(PlayerR.string.syncplay_participant_count, 0)
    }
    val builder = StringBuilder()
    for (index in participants.indices) {
        if (index > 0) builder.append(", ")
        builder.append(participants[index].formattedLabel())
    }
    return builder.toString()
}

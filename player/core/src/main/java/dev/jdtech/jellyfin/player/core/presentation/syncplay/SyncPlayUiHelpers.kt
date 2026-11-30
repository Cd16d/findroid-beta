package dev.jdtech.jellyfin.player.core.presentation.syncplay

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNotification
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayParticipant
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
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
            activeGroup?.state == GroupStateType.PLAYING &&
            (activeGroupMedia?.isGroupPlaying ?: true)

val SyncPlayState.isIndicatorWaiting: Boolean
    get() = isActive && (activeGroup?.state == GroupStateType.WAITING || isIndicatorReconnecting)

/**
 * Deduplicates raw SyncPlay session usernames case-insensitively while preserving first-seen
 * display casing and counting multiple concurrent sessions per user.
 */
fun groupSyncPlayParticipants(
    rawParticipants: List<String>,
    currentUsername: String? = null,
    avatarUrlProvider: (String) -> String? = { null },
): List<SyncPlayParticipant> {
    if (rawParticipants.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, Pair<String, Int>>()
    for (rawName in rawParticipants) {
        val key = rawName.lowercase()
        val existing = grouped[key]
        if (existing == null) {
            grouped[key] = rawName to 1
        } else {
            grouped[key] = existing.first to (existing.second + 1)
        }
    }
    return grouped.values.map { (displayName, count) ->
        SyncPlayParticipant(
            username = displayName,
            isCurrentUser =
                currentUsername != null && displayName.equals(currentUsername, ignoreCase = true),
            sessionCount = count,
            avatarUrl = avatarUrlProvider(displayName),
        )
    }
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
        val participant = participants[index]
        if (index > 0) builder.append(", ")
        builder.append(
            if (participant.sessionCount > 1) {
                stringResource(
                    PlayerR.string.syncplay_participant_multi_device,
                    participant.username,
                    participant.sessionCount,
                )
            } else {
                participant.username
            },
        )
    }
    return builder.toString()
}

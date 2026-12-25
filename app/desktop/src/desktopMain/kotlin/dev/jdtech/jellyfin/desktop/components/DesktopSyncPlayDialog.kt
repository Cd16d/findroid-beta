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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.close
import dev.jdtech.jellyfin.desktop.resources.ic_cast
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_rotate_ccw
import dev.jdtech.jellyfin.desktop.resources.ic_server_off
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.desktop.resources.syncplay_active_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_available_groups
import dev.jdtech.jellyfin.desktop.resources.syncplay_cast_active_notice
import dev.jdtech.jellyfin.desktop.resources.syncplay_create_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_description
import dev.jdtech.jellyfin.desktop.resources.syncplay_group_name_label
import dev.jdtech.jellyfin.desktop.resources.syncplay_join_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_leave_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_no_groups
import dev.jdtech.jellyfin.desktop.resources.syncplay_offline_notice
import dev.jdtech.jellyfin.desktop.resources.syncplay_participants
import dev.jdtech.jellyfin.desktop.resources.syncplay_participants_header
import dev.jdtech.jellyfin.desktop.resources.syncplay_refresh
import dev.jdtech.jellyfin.desktop.resources.syncplay_state_label
import dev.jdtech.jellyfin.desktop.resources.syncplay_title
import dev.jdtech.jellyfin.desktop.syncplay.DesktopSyncPlayGroup
import dev.jdtech.jellyfin.desktop.syncplay.DesktopSyncPlayState
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * M3 Expressive modal dialog for managing desktop SyncPlay groups, modeled after the phone/tablet
 * SyncPlay panel using [CentralShapes.getGroupShape] cards (`2.dp` intra-group gaps, `16.dp` block
 * spacing).
 */
@Composable
fun DesktopSyncPlayDialog(
    state: DesktopSyncPlayState,
    defaultGroupName: String = "",
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
    onRefresh: () -> Unit,
    onCreateGroup: (String) -> Unit,
    onJoinGroup: (Uuid) -> Unit,
    onLeaveGroup: () -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        DesktopSyncPlayDialogContent(
            state = state,
            defaultGroupName = defaultGroupName,
            isOffline = isOffline,
            isCastConnected = isCastConnected,
            onRefresh = onRefresh,
            onCreateGroup = onCreateGroup,
            onJoinGroup = onJoinGroup,
            onLeaveGroup = onLeaveGroup,
            onClearError = onClearError,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun DesktopSyncPlayDialogContent(
    state: DesktopSyncPlayState,
    defaultGroupName: String = "",
    isOffline: Boolean = false,
    isCastConnected: Boolean = false,
    onRefresh: () -> Unit = {},
    onCreateGroup: (String) -> Unit = {},
    onJoinGroup: (Uuid) -> Unit = {},
    onLeaveGroup: () -> Unit = {},
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit = {},
) {
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

    Surface(
        shape = CentralShapes.Dialog,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 6.dp,
        shadowElevation = 16.dp,
        modifier = Modifier.widthIn(min = 420.dp, max = 520.dp).fillMaxWidth(),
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
                        .heightIn(max = 460.dp)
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
                }

                if (state.error != null) {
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
                                text = state.error,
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
                        defaultGroupName = defaultGroupName,
                        canInteract = !isOffline && !isCastConnected,
                        cardBorder = cardBorder,
                        onRefresh = onRefresh,
                        onCreateGroup = onCreateGroup,
                        onJoinGroup = onJoinGroup,
                    )
                } else {
                    SyncPlayActiveGroupSection(
                        group = activeGroup,
                        isLoading = state.isLoading,
                        canRefresh = !isOffline && !isCastConnected,
                        cardBorder = cardBorder,
                        onRefresh = onRefresh,
                        onLeaveGroup = onLeaveGroup,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncPlayLobbySection(
    state: DesktopSyncPlayState,
    defaultGroupName: String,
    canInteract: Boolean,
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
                    enabled = canInteract && !state.isLoading,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions =
                        KeyboardActions(
                            onDone = {
                                if (groupName.isNotBlank() && canInteract && !state.isLoading) {
                                    onCreateGroup(groupName.trim())
                                }
                            },
                        ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { onCreateGroup(groupName.trim()) },
                    enabled = canInteract && groupName.isNotBlank() && !state.isLoading,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                ) {
                    if (state.isLoading) {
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
                    enabled = canInteract && !state.isLoading,
                    modifier = Modifier.size(34.dp),
                ) {
                    if (state.isLoading) {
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
                                        text = group.name,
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
                                        SyncPlayStateBadge(stateLabel = group.stateLabel)
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { onJoinGroup(group.id) },
                                    enabled = canInteract && !state.isLoading,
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
    group: DesktopSyncPlayGroup,
    isLoading: Boolean,
    canRefresh: Boolean,
    cardBorder: BorderStroke,
    onRefresh: () -> Unit,
    onLeaveGroup: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Active group summary card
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
                        text = stringResource(Res.string.syncplay_active_group, group.name),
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
                        Text(
                            text =
                                stringResource(
                                    Res.string.syncplay_participants,
                                    group.participants.size,
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text =
                                stringResource(Res.string.syncplay_state_label, group.stateLabel),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Participants grouped card list
        if (group.participants.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.syncplay_participants_header),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    group.participants.forEachIndexed { index, participant ->
                        Surface(
                            shape = CentralShapes.getGroupShape(index, group.participants.size),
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
                                UserAvatar(name = participant, size = 32.dp)
                                Text(
                                    text = participant,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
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
                    DesktopSyncPlayState(
                        availableGroups =
                            listOf(
                                DesktopSyncPlayGroup(
                                    id = Uuid.random(),
                                    name = "Movie Night",
                                    participants = listOf("David", "Alice"),
                                    stateLabel = "Playing",
                                ),
                                DesktopSyncPlayGroup(
                                    id = Uuid.random(),
                                    name = "Anime Watch",
                                    participants = listOf("Bob"),
                                    stateLabel = "Paused",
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
                state = DesktopSyncPlayState(),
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
                    DesktopSyncPlayState(
                        activeGroup =
                            DesktopSyncPlayGroup(
                                id = Uuid.random(),
                                name = "Movie Night",
                                participants = listOf("David", "Alice", "Marco"),
                                stateLabel = "Playing",
                            ),
                    ),
            )
        }
    }
}

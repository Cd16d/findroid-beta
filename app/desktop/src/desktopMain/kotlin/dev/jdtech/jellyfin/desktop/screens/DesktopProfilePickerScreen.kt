package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopAccountUnlockOverlay
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_logo
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_server
import dev.jdtech.jellyfin.desktop.resources.ic_user_settings
import dev.jdtech.jellyfin.desktop.resources.profile_picker_add_account
import dev.jdtech.jellyfin.desktop.resources.profile_picker_current
import dev.jdtech.jellyfin.desktop.resources.profile_picker_manage
import dev.jdtech.jellyfin.desktop.resources.profile_picker_title
import dev.jdtech.jellyfin.desktop.resources.profile_picker_users_count
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerEvent
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerServer
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerState
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerUser
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerViewModel
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

/**
 * Full-window Desktop "Who's watching?" profile picker backed by the shared
 * [ProfilePickerViewModel]. Intercepts locked profiles with [DesktopAccountUnlockOverlay].
 */
@Composable
fun DesktopProfilePickerScreen(
    onProfileSelected: (Uuid) -> Unit,
    onManageProfiles: () -> Unit,
    onAddAccount: () -> Unit,
    viewModel: ProfilePickerViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var pendingUnlockUser by remember { mutableStateOf<User?>(null) }

    LaunchedEffect(Unit) {
        viewModel.load()
        viewModel.events.collect { event ->
            when (event) {
                is ProfilePickerEvent.NavigateToHome -> onProfileSelected(event.selectedUserId)
                is ProfilePickerEvent.NavigateToLogin -> onAddAccount()
                is ProfilePickerEvent.RequireUnlock -> pendingUnlockUser = event.user
                is ProfilePickerEvent.DismissUnlock -> pendingUnlockUser = null
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DesktopProfilePickerContent(
            state = state,
            onUserClick = viewModel::selectUser,
            onSwitchServer = viewModel::switchServer,
            onManageProfiles = onManageProfiles,
            onAddAccount = onAddAccount,
        )

        pendingUnlockUser?.let { target ->
            DesktopAccountUnlockOverlay(
                user = target,
                isDismissible = true,
                onUnlocked = { unlockedId ->
                    // Keep the overlay mounted until MainViewModel closes the picker so the
                    // profile grid does not flash right before Home appears.
                    viewModel.confirmUserUnlocked(unlockedId)
                },
                onAccountRemoved = {
                    pendingUnlockUser = null
                    viewModel.load()
                },
                onDismiss = { pendingUnlockUser = null },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopProfilePickerContent(
    state: ProfilePickerState,
    onUserClick: (Uuid) -> Unit,
    onSwitchServer: (String) -> Unit,
    onManageProfiles: () -> Unit,
    onAddAccount: () -> Unit,
) {
    var serverMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(Res.drawable.ic_logo),
                contentDescription = null,
                modifier = Modifier.size(56.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(Res.string.profile_picker_title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )

            if (state.hasMultipleServers) {
                Spacer(modifier = Modifier.height(12.dp))
                Box {
                    OutlinedButton(
                        onClick = { serverMenuExpanded = true },
                        shape = CircleShape,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_server),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(state.serverName)
                        Spacer(modifier = Modifier.size(6.dp))
                        Icon(
                            painter = painterResource(Res.drawable.ic_chevron_down),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = serverMenuExpanded,
                        onDismissRequest = { serverMenuExpanded = false },
                    ) {
                        state.servers.forEach { server ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = server.name,
                                            fontWeight =
                                                if (server.isCurrent) FontWeight.SemiBold
                                                else FontWeight.Normal,
                                        )
                                        Text(
                                            text =
                                                stringResource(
                                                    Res.string.profile_picker_users_count,
                                                    server.userCount,
                                                ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {
                                    serverMenuExpanded = false
                                    onSwitchServer(server.id)
                                },
                            )
                        }
                    }
                }
            } else if (state.serverName.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = state.serverName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(40.dp))

            FlowRow(
                modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                state.users.forEach { profile ->
                    Column(
                        modifier =
                            Modifier.clip(CentralShapes.LargeCard)
                                .clickable { onUserClick(profile.user.id) }
                                .padding(14.dp)
                                .widthIn(min = 124.dp, max = 148.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        UserAvatar(
                            name = profile.user.name,
                            imageUrl = profile.avatarModel,
                            size = 108.dp,
                            isLocked = profile.isLocked,
                        )
                        Text(
                            text = profile.user.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight =
                                if (profile.isCurrentUser) FontWeight.SemiBold
                                else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (profile.isCurrentUser) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = stringResource(Res.string.profile_picker_current),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier =
                                        Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(44.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(onClick = onManageProfiles, shape = CircleShape) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_user_settings),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(Res.string.profile_picker_manage))
                }
                OutlinedButton(onClick = onAddAccount, shape = CircleShape) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_plus),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(Res.string.profile_picker_add_account))
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopProfilePickerSingleServerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopProfilePickerContent(
            state =
                ProfilePickerState(
                    serverId = "s1",
                    serverName = "Home Jellyfin",
                    users =
                        listOf(
                            ProfilePickerUser(
                                user = User(id = Uuid.random(), name = "David", serverId = "s1"),
                                avatarModel = null,
                                isLocked = true,
                                isCurrentUser = true,
                            ),
                            ProfilePickerUser(
                                user = User(id = Uuid.random(), name = "Alice", serverId = "s1"),
                                avatarModel = null,
                                isLocked = false,
                                isCurrentUser = false,
                            ),
                            ProfilePickerUser(
                                user = User(id = Uuid.random(), name = "Kids", serverId = "s1"),
                                avatarModel = null,
                                isLocked = false,
                                isCurrentUser = false,
                            ),
                        ),
                    servers =
                        listOf(
                            ProfilePickerServer(
                                id = "s1",
                                name = "Home Jellyfin",
                                userCount = 3,
                                isCurrent = true,
                            ),
                        ),
                    isLoading = false,
                ),
            onUserClick = {},
            onSwitchServer = {},
            onManageProfiles = {},
            onAddAccount = {},
        )
    }
}

@Preview
@Composable
private fun DesktopProfilePickerMultiServerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopProfilePickerContent(
            state =
                ProfilePickerState(
                    serverId = "s1",
                    serverName = "Home Jellyfin",
                    users =
                        listOf(
                            ProfilePickerUser(
                                user = User(id = Uuid.random(), name = "David", serverId = "s1"),
                                avatarModel = null,
                                isLocked = true,
                                isCurrentUser = true,
                            ),
                            ProfilePickerUser(
                                user = User(id = Uuid.random(), name = "Guest", serverId = "s1"),
                                avatarModel = null,
                                isLocked = false,
                                isCurrentUser = false,
                            ),
                        ),
                    servers =
                        listOf(
                            ProfilePickerServer("s1", "Home Jellyfin", 2, true),
                            ProfilePickerServer("s2", "Cabin Server", 1, false),
                        ),
                    isLoading = false,
                ),
            onUserClick = {},
            onSwitchServer = {},
            onManageProfiles = {},
            onAddAccount = {},
        )
    }
}

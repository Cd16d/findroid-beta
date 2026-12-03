package dev.jdtech.jellyfin.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUsers
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.presentation.account.security.AccountUnlockOverlay
import dev.jdtech.jellyfin.presentation.settings.components.SettingsActionPill
import dev.jdtech.jellyfin.presentation.settings.components.SettingsPillAction
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.plus
import dev.jdtech.jellyfin.setup.R as SetupR
import dev.jdtech.jellyfin.setup.presentation.users.SettingsUserEntry
import dev.jdtech.jellyfin.setup.presentation.users.SettingsUsersState
import dev.jdtech.jellyfin.setup.presentation.users.SettingsUsersViewModel
import java.util.UUID

private sealed interface PendingUserUnlockAction {
    val user: User

    data class Switch(override val user: User) : PendingUserUnlockAction

    data class Manage(override val user: User) : PendingUserUnlockAction

    data class Delete(override val user: User) : PendingUserUnlockAction
}

@Composable
fun SettingsUsersScreen(
    serverId: String?,
    onAddUserClick: () -> Unit,
    onPublicUserClick: (username: String) -> Unit,
    onManageUserClick: (userId: UUID) -> Unit,
    navigateBack: () -> Unit,
    viewModel: SettingsUsersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingUnlockAction by remember { mutableStateOf<PendingUserUnlockAction?>(null) }

    LaunchedEffect(serverId) { viewModel.loadUsers(serverId) }

    DisposableEffect(lifecycleOwner, serverId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadUsers(serverId)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        SettingsUsersLayout(
            state = state,
            onUserClick = { entry ->
                if (entry.isLocked && !viewModel.isUserUnlocked(entry.user.id)) {
                    pendingUnlockAction = PendingUserUnlockAction.Switch(entry.user)
                } else {
                    viewModel.switchToUser(entry.user.id)
                }
            },
            onManageUser = { entry ->
                if (entry.isLocked && !viewModel.isUserUnlocked(entry.user.id)) {
                    pendingUnlockAction = PendingUserUnlockAction.Manage(entry.user)
                } else {
                    onManageUserClick(entry.user.id)
                }
            },
            onDeleteUser = { user ->
                if (user.isLocked) {
                    pendingUnlockAction = PendingUserUnlockAction.Delete(user)
                } else {
                    viewModel.deleteUser(user.id)
                }
            },
            onAddUserClick = { viewModel.prepareServerForLogin(onAddUserClick) },
            onPublicUserClick = { username ->
                viewModel.prepareServerForLogin { onPublicUserClick(username) }
            },
            navigateBack = navigateBack,
        )

        pendingUnlockAction?.let { action ->
            AccountUnlockOverlay(
                user = action.user,
                isDismissible = true,
                useDialog = false,
                onUnlocked = {
                    when (action) {
                        is PendingUserUnlockAction.Switch ->
                            viewModel.switchToUser(action.user.id) {
                                pendingUnlockAction = null
                            }
                        is PendingUserUnlockAction.Manage -> {
                            pendingUnlockAction = null
                            onManageUserClick(action.user.id)
                        }
                        is PendingUserUnlockAction.Delete -> {
                            pendingUnlockAction = null
                            viewModel.deleteUser(action.user.id)
                        }
                    }
                },
                onAccountRemoved = {
                    pendingUnlockAction = null
                    viewModel.loadUsers(serverId)
                },
                onDismiss = { pendingUnlockAction = null },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsUsersLayout(
    state: SettingsUsersState,
    onUserClick: (SettingsUserEntry) -> Unit,
    onManageUser: (SettingsUserEntry) -> Unit,
    onDeleteUser: (User) -> Unit,
    onAddUserClick: () -> Unit,
    onPublicUserClick: (String) -> Unit,
    navigateBack: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var userToDelete by remember { mutableStateOf<User?>(null) }

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text = stringResource(SetupR.string.users))
                        if (state.serverName.isNotBlank()) {
                            Text(
                                text = state.serverName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_arrow_left),
                            contentDescription = null,
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                    MaterialTheme.colorScheme.background,
                                ),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(
                            horizontal = MaterialTheme.spacings.default,
                            vertical = MaterialTheme.spacings.medium,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Button(
                    onClick = onAddUserClick,
                    enabled = !state.isOffline,
                    shape = CircleShape,
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().height(52.dp),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_plus),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(SetupR.string.users_btn_add_user))
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(MaterialTheme.spacings.default) + innerPadding,
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "saved_accounts") {
                Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    Text(
                        text = stringResource(SetupR.string.saved_accounts),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = MaterialTheme.spacings.medium),
                    )
                    Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))

                    if (state.savedUsers.isEmpty() && !state.isLoading) {
                        Surface(
                            shape = CentralShapes.GroupSingle,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(SetupR.string.users_no_users),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(MaterialTheme.spacings.medium),
                            )
                        }
                    } else {
                        state.savedUsers.forEachIndexed { index, entry ->
                            Surface(
                                shape = CentralShapes.getGroupShape(index, state.savedUsers.size),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .clickable { onUserClick(entry) }
                                            .padding(MaterialTheme.spacings.medium),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(
                                        name = entry.user.name,
                                        imageUrl = entry.avatarModel,
                                        size = 40.dp,
                                    )
                                    Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement =
                                            Arrangement.spacedBy(MaterialTheme.spacings.small),
                                    ) {
                                        Text(
                                            text = entry.user.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (entry.isActive) {
                                            Surface(
                                                shape = CentralShapes.Chip,
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                            ) {
                                                Text(
                                                    text = stringResource(SetupR.string.active),
                                                    style =
                                                        MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                    color =
                                                        MaterialTheme.colorScheme
                                                            .onPrimaryContainer,
                                                    modifier =
                                                        Modifier.padding(
                                                            horizontal = 6.dp,
                                                            vertical = 2.dp,
                                                        ),
                                                )
                                            }
                                        }
                                        if (entry.isLocked) {
                                            Surface(
                                                shape = CentralShapes.Chip,
                                                color =
                                                    MaterialTheme.colorScheme.secondaryContainer,
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        painter =
                                                            painterResource(CoreR.drawable.ic_lock),
                                                        contentDescription =
                                                            stringResource(
                                                                SetupR.string
                                                                    .profile_locked_content_description,
                                                            ),
                                                        tint =
                                                            MaterialTheme.colorScheme
                                                                .onSecondaryContainer,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                                    SettingsActionPill(
                                        actions =
                                            listOf(
                                                SettingsPillAction(
                                                    iconRes = CoreR.drawable.ic_user_settings,
                                                    contentDescription =
                                                        stringResource(
                                                            SetupR.string
                                                                .manage_user_content_description,
                                                        ),
                                                    onClick = { onManageUser(entry) },
                                                ),
                                                SettingsPillAction(
                                                    iconRes = CoreR.drawable.ic_trash,
                                                    contentDescription =
                                                        stringResource(
                                                            SetupR.string.remove_user_dialog,
                                                        ),
                                                    onClick = { userToDelete = entry.user },
                                                    contentColor = MaterialTheme.colorScheme.error,
                                                ),
                                            ),
                                    )
                                }
                            }
                            if (index < state.savedUsers.lastIndex) {
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }

            if (!state.isOffline && state.publicUsers.isNotEmpty()) {
                item(key = "public_users") {
                    Column(modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                        Text(
                            text = stringResource(SetupR.string.public_users),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = MaterialTheme.spacings.medium),
                        )
                        Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))

                        state.publicUsers.forEachIndexed { index, entry ->
                            Surface(
                                shape = CentralShapes.getGroupShape(index, state.publicUsers.size),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .clickable { onPublicUserClick(entry.user.name) }
                                            .padding(MaterialTheme.spacings.medium),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(
                                        name = entry.user.name,
                                        imageUrl = entry.avatarModel,
                                        size = 40.dp,
                                    )
                                    Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                                    Text(
                                        text = entry.user.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        painter = painterResource(CoreR.drawable.ic_chevron_right),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (index < state.publicUsers.lastIndex) {
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }

            if (state.isOffline) {
                item(key = "offline_add_user_note") {
                    Text(
                        text = stringResource(SetupR.string.offline_add_user_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    )
                }
            }
        }
    }

    userToDelete?.let { user ->
        AlertDialog(
            onDismissRequest = { userToDelete = null },
            title = { Text(text = stringResource(SetupR.string.remove_user_dialog)) },
            text = {
                Text(
                    text =
                        stringResource(
                            SetupR.string.remove_user_dialog_text,
                            user.name,
                        ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteUser(user)
                        userToDelete = null
                    },
                ) {
                    Text(
                        text = stringResource(SetupR.string.confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { userToDelete = null }) {
                    Text(text = stringResource(SetupR.string.cancel))
                }
            },
        )
    }
}

@PreviewScreenSizes
@Composable
private fun SettingsUsersLayoutPreview() {
    FindroidTheme(darkTheme = true) {
        SettingsUsersLayout(
            state =
                SettingsUsersState(
                    serverId = "server",
                    serverName = "Home Jellyfin",
                    savedUsers =
                        dummyUsers.mapIndexed { idx, user ->
                            SettingsUserEntry(
                                user = user,
                                avatarModel = null,
                                isActive = idx == 0,
                                isLocked = idx > 0,
                            )
                        },
                    publicUsers =
                        listOf(
                            SettingsUserEntry(
                                user = dummyUsers.last().copy(name = "Guest"),
                                avatarModel = null,
                                isActive = false,
                            ),
                        ),
                    isOffline = false,
                    isLoading = false,
                ),
            onUserClick = {},
            onManageUser = {},
            onDeleteUser = {},
            onAddUserClick = {},
            onPublicUserClick = {},
            navigateBack = {},
        )
    }
}

@PreviewScreenSizes
@Composable
private fun SettingsUsersLayoutOfflinePreview() {
    FindroidTheme(darkTheme = true) {
        SettingsUsersLayout(
            state =
                SettingsUsersState(
                    serverId = "server",
                    serverName = "Home Jellyfin",
                    savedUsers =
                        listOf(
                            SettingsUserEntry(
                                user = dummyUsers.first(),
                                avatarModel = null,
                                isActive = true,
                                isLocked = true,
                            ),
                        ),
                    isOffline = true,
                    isLoading = false,
                ),
            onUserClick = {},
            onManageUser = {},
            onDeleteUser = {},
            onAddUserClick = {},
            onPublicUserClick = {},
            navigateBack = {},
        )
    }
}

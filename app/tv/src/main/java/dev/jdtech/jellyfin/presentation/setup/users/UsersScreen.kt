package dev.jdtech.jellyfin.presentation.setup.users

import android.view.KeyEvent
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import dev.jdtech.jellyfin.core.presentation.dummy.dummyServer
import dev.jdtech.jellyfin.core.presentation.theme.DisabledText
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.presentation.account.TvAccountUnlockOverlay
import dev.jdtech.jellyfin.presentation.setup.components.UserItem
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.setup.R as SetupR
import dev.jdtech.jellyfin.setup.presentation.users.UsersAction
import dev.jdtech.jellyfin.setup.presentation.users.UsersEvent
import dev.jdtech.jellyfin.setup.presentation.users.UsersState
import dev.jdtech.jellyfin.setup.presentation.users.UsersViewModel
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import java.util.UUID
import kotlin.math.ceil

@Composable
fun UsersScreen(
    navigateToHome: () -> Unit,
    onChangeServerClick: () -> Unit,
    onAddClick: () -> Unit,
    onPublicUserClick: (String) -> Unit,
    isStartupPicker: Boolean = false,
    viewModel: UsersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingUnlockUser by remember { mutableStateOf<User?>(null) }
    var pendingDeleteAfterUnlock by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, isStartupPicker, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadUsers(includePublicUsers = !isStartupPicker)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is UsersEvent.NavigateToHome -> navigateToHome()
            is UsersEvent.RequireUnlock -> {
                pendingDeleteAfterUnlock = false
                pendingUnlockUser = event.user
            }
        }
    }

    UsersScreenLayout(
        state = state,
        isStartupPicker = isStartupPicker,
        onAction = { action ->
            when (action) {
                is UsersAction.OnChangeServerClick -> onChangeServerClick()
                is UsersAction.OnAddClick -> onAddClick()
                is UsersAction.OnPublicUserClick -> onPublicUserClick(action.username)
                is UsersAction.OnDeleteUser -> {
                    val target = state.users.firstOrNull { it.id == action.userId }
                    if (target != null && target.isLocked) {
                        pendingDeleteAfterUnlock = true
                        pendingUnlockUser = target
                        return@UsersScreenLayout
                    }
                }
                else -> Unit
            }
            viewModel.onAction(action)
        },
    )

    pendingUnlockUser?.let { targetUser ->
        TvAccountUnlockOverlay(
            user = targetUser,
            isDismissible = true,
            onUnlocked = {
                val shouldDelete = pendingDeleteAfterUnlock
                pendingUnlockUser = null
                pendingDeleteAfterUnlock = false
                if (shouldDelete) {
                    viewModel.onAction(UsersAction.OnDeleteUser(targetUser.id))
                } else {
                    viewModel.confirmUserUnlocked(targetUser.id)
                }
            },
            onAccountRemoved = {
                pendingUnlockUser = null
                pendingDeleteAfterUnlock = false
                viewModel.loadUsers(includePublicUsers = !isStartupPicker)
            },
            onDismiss = {
                pendingUnlockUser = null
                pendingDeleteAfterUnlock = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UsersScreenLayout(
    state: UsersState,
    onAction: (UsersAction) -> Unit,
    isStartupPicker: Boolean = false,
) {
    val focusRequester = remember { FocusRequester() }
    var openDeleteDialog by remember { mutableStateOf(false) }
    var selectedUser by remember { mutableStateOf<User?>(null) }

    val displayedPublicUsers = if (isStartupPicker) emptyList() else state.publicUsers
    val totalItems = state.users.size + displayedPublicUsers.size
    val maxPerRow =
        if (totalItems <= 5) {
            totalItems.coerceAtLeast(1)
        } else {
            val rows = ceil(totalItems / 5f).toInt().coerceAtLeast(1)
            ceil(totalItems / rows.toFloat()).toInt().coerceAtMost(5)
        }

    Box(modifier = Modifier.fillMaxSize().padding(48.dp)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().align(Alignment.Center),
        ) {
            Text(
                text =
                    stringResource(
                        id =
                            if (state.users.isNotEmpty()) SetupR.string.whos_watching
                            else SetupR.string.users,
                    ),
                style = MaterialTheme.typography.displayMedium,
            )
            if (!state.serverName.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
                Text(
                    text =
                        stringResource(SetupR.string.server_subtitle, state.serverName.orEmpty()),
                    style = MaterialTheme.typography.titleMedium,
                    color = DisabledText,
                )
            }
            Spacer(modifier = Modifier.height(MaterialTheme.spacings.large))
            if (state.users.isEmpty() && displayedPublicUsers.isEmpty()) {
                Text(
                    text = stringResource(id = SetupR.string.users_no_users),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                val hasCurrentUserInList =
                    state.currentUserId != null && state.users.any { it.id == state.currentUserId }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    maxItemsInEachRow = maxPerRow,
                ) {
                    state.users.forEachIndexed { index, user ->
                        val isInitialFocusTarget =
                            if (hasCurrentUserInList) {
                                user.id == state.currentUserId
                            } else {
                                index == 0
                            }
                        UserItem(
                            user = user,
                            imageModel = state.avatarModels[user.id],
                            isLocked = user.isLocked,
                            focusRequester = if (isInitialFocusTarget) focusRequester else null,
                            onClick = { onAction(UsersAction.OnUserClick(user.id)) },
                            onLongClick = {
                                selectedUser = user
                                openDeleteDialog = true
                            },
                        )
                    }
                    displayedPublicUsers.forEachIndexed { index, user ->
                        val isInitialFocusTarget = state.users.isEmpty() && index == 0
                        UserItem(
                            user = user,
                            imageModel = state.avatarModels[user.id],
                            focusRequester = if (isInitialFocusTarget) focusRequester else null,
                            modifier = Modifier.alpha(0.7f),
                            onClick = {
                                onAction(UsersAction.OnPublicUserClick(username = user.name))
                            },
                        )
                    }
                }
                LaunchedEffect(state.users, displayedPublicUsers) {
                    runCatching { focusRequester.requestFocus() }
                }
            }
            Spacer(modifier = Modifier.height(MaterialTheme.spacings.large))
            Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium)) {
                OutlinedButton(onClick = { onAction(UsersAction.OnAddClick) }) {
                    Text(text = stringResource(id = SetupR.string.users_btn_add_user))
                }
                if (state.hasMultipleServers) {
                    OutlinedButton(onClick = { onAction(UsersAction.OnChangeServerClick) }) {
                        Text(text = stringResource(id = SetupR.string.switch_server_btn))
                    }
                }
            }
        }
    }

    if (openDeleteDialog && selectedUser != null) {
        var firstInteraction by remember { mutableStateOf(true) }
        AlertDialog(
            title = { Text(text = stringResource(SetupR.string.remove_user_dialog)) },
            text = {
                Text(
                    text =
                        stringResource(
                            SetupR.string.remove_user_dialog_text,
                            selectedUser!!.name,
                        ),
                )
            },
            onDismissRequest = { openDeleteDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        openDeleteDialog = false
                        onAction(UsersAction.OnDeleteUser(selectedUser!!.id))
                    },
                ) {
                    Text(text = stringResource(SetupR.string.confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { openDeleteDialog = false },
                    modifier =
                        Modifier.onPreviewKeyEvent { event ->
                            // Long press on user would trigger the cancel button. This fixes that
                            // by capturing the first up event.
                            when (event.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_DPAD_CENTER,
                                KeyEvent.KEYCODE_ENTER,
                                KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                    if (firstInteraction) {
                                        if (event.nativeKeyEvent.action == KeyEvent.ACTION_UP) {
                                            firstInteraction = false
                                        }
                                        return@onPreviewKeyEvent true
                                    }
                                }
                            }
                            false
                        },
                ) {
                    Text(text = stringResource(SetupR.string.cancel))
                }
            },
        )
    }
}

private val previewUsers =
    listOf("Alice", "Bob", "Charlie", "Diana", "Ethan", "Fiona").map { name ->
        User(
            id = UUID.nameUUIDFromBytes(name.toByteArray()),
            name = name,
            serverId = dummyServer.id,
        )
    }

@Preview(device = "id:tv_1080p")
@Composable
private fun UsersScreenLayoutSingleRowPreview() {
    FindroidTheme {
        UsersScreenLayout(
            state =
                UsersState(
                    users = previewUsers.take(4),
                    serverName = dummyServer.name,
                    currentUserId = previewUsers.first().id,
                    hasMultipleServers = true,
                ),
            onAction = {},
        )
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun UsersScreenLayoutTwoRowsPreview() {
    FindroidTheme {
        UsersScreenLayout(
            state =
                UsersState(
                    users = previewUsers,
                    serverName = dummyServer.name,
                    currentUserId = previewUsers[1].id,
                    hasMultipleServers = false,
                ),
            onAction = {},
        )
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun UsersScreenLayoutPreviewNoUsers() {
    FindroidTheme {
        UsersScreenLayout(
            state = UsersState(serverName = dummyServer.name),
            onAction = {},
        )
    }
}

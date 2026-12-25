package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.about
import dev.jdtech.jellyfin.desktop.resources.account_footer
import dev.jdtech.jellyfin.desktop.resources.account_locked
import dev.jdtech.jellyfin.desktop.resources.add_account
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.close_menu
import dev.jdtech.jellyfin.desktop.resources.github
import dev.jdtech.jellyfin.desktop.resources.hi_user
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_up
import dev.jdtech.jellyfin.desktop.resources.ic_coffee
import dev.jdtech.jellyfin.desktop.resources.ic_external_link
import dev.jdtech.jellyfin.desktop.resources.ic_github
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_lock
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_quick_connect_code
import dev.jdtech.jellyfin.desktop.resources.ic_settings
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_user_settings
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.manage_account
import dev.jdtech.jellyfin.desktop.resources.manage_accounts
import dev.jdtech.jellyfin.desktop.resources.nav_syncplay
import dev.jdtech.jellyfin.desktop.resources.offline_mode
import dev.jdtech.jellyfin.desktop.resources.quick_connect
import dev.jdtech.jellyfin.desktop.resources.quick_connect_authorize
import dev.jdtech.jellyfin.desktop.resources.quick_connect_error
import dev.jdtech.jellyfin.desktop.resources.quick_connect_prompt
import dev.jdtech.jellyfin.desktop.resources.quick_connect_success
import dev.jdtech.jellyfin.desktop.resources.settings
import dev.jdtech.jellyfin.desktop.resources.sponsor_project
import dev.jdtech.jellyfin.desktop.resources.support_kofi
import dev.jdtech.jellyfin.desktop.resources.switch_account
import dev.jdtech.jellyfin.desktop.resources.user_default
import dev.jdtech.jellyfin.desktop.resources.view_source_code
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageUrl
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * Exact desktop counterpart of Android tablet `AccountMenu`: `420.dp`, `extraLarge` shape,
 * `primaryContainer` surface, anchored at `Alignment.BottomStart` directly beside the bottom-left
 * sidebar avatar over a dimmed scrim.
 */
@Composable
fun DesktopAccountMenuOverlay(
    isOpen: Boolean,
    userName: String,
    userImageUrl: Any?,
    otherUsers: List<User>,
    isAccountListExpanded: Boolean,
    baseUrl: String,
    isOffline: Boolean,
    isQuickConnectLoading: Boolean,
    quickConnectSuccess: Boolean?,
    onClose: () -> Unit,
    onToggleAccountList: () -> Unit,
    onSwitchUser: (User) -> Unit,
    onAddUser: () -> Unit,
    onManageAccounts: () -> Unit,
    onManageAccount: () -> Unit,
    onQuickConnectSubmit: (String) -> Unit,
    onClearQuickConnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSyncPlay: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    syncPlaySummary: String? = null,
    versionName: String = "1.2.1",
    versionCode: Int = 35,
) {
    var showQuickConnectDialog by remember { mutableStateOf(false) }

    LaunchedEffect(quickConnectSuccess) {
        if (quickConnectSuccess == true && showQuickConnectDialog) {
            delay(1000.milliseconds)
            showQuickConnectDialog = false
            onClearQuickConnect()
        }
    }

    AnimatedVisibility(
        visible = isOpen,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize().zIndex(100f),
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    ),
            contentAlignment = Alignment.BottomStart,
        ) {
            Surface(
                modifier =
                    Modifier.padding(start = 16.dp, bottom = 72.dp, top = 64.dp)
                        .width(420.dp)
                        .wrapContentHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
            ) {
                DesktopAccountMenuContent(
                    userName = userName.ifBlank { stringResource(Res.string.user_default) },
                    userImageUrl = userImageUrl,
                    otherUsers = otherUsers,
                    isAccountListExpanded = isAccountListExpanded,
                    baseUrl = baseUrl,
                    isOffline = isOffline,
                    syncPlaySummary = syncPlaySummary,
                    versionName = versionName,
                    versionCode = versionCode,
                    onClose = onClose,
                    onToggleAccountList = onToggleAccountList,
                    onSwitchUser = onSwitchUser,
                    onAddUser = {
                        onClose()
                        onAddUser()
                    },
                    onManageAccounts = {
                        onClose()
                        onManageAccounts()
                    },
                    onManageAccount = {
                        onClose()
                        onManageAccount()
                    },
                    onOpenQuickConnect = { showQuickConnectDialog = true },
                    onOpenSettings = {
                        onClose()
                        onOpenSettings()
                    },
                    onOpenSyncPlay = {
                        onClose()
                        onOpenSyncPlay()
                    },
                    onOpenAbout = {
                        onClose()
                        onOpenAbout()
                    },
                    onOpenGithub = { onOpenUrl("https://github.com/Cd16d/findroid") },
                    onOpenKofi = { onOpenUrl("https://ko-fi.com/jarnedemeulemeester") },
                )
            }
        }
    }

    if (showQuickConnectDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showQuickConnectDialog = false
                onClearQuickConnect()
            },
            title = { Text(stringResource(Res.string.quick_connect)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(Res.string.quick_connect_prompt))
                    OutlinedTextField(
                        value = code,
                        onValueChange = {
                            code = it
                            if (quickConnectSuccess != null) onClearQuickConnect()
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    when (quickConnectSuccess) {
                        true ->
                            Text(
                                text = stringResource(Res.string.quick_connect_success),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        false ->
                            Text(
                                text = stringResource(Res.string.quick_connect_error),
                                color = MaterialTheme.colorScheme.error,
                            )
                        null -> Unit
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = code.isNotBlank() && !isQuickConnectLoading,
                    onClick = { onQuickConnectSubmit(code.trim()) },
                ) {
                    Text(stringResource(Res.string.quick_connect_authorize))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showQuickConnectDialog = false
                        onClearQuickConnect()
                    },
                ) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

@Composable
fun DesktopAccountMenuContent(
    userName: String,
    userImageUrl: Any?,
    otherUsers: List<User>,
    isAccountListExpanded: Boolean,
    baseUrl: String,
    isOffline: Boolean,
    onClose: () -> Unit,
    onToggleAccountList: () -> Unit,
    onSwitchUser: (User) -> Unit,
    onAddUser: () -> Unit,
    onManageAccounts: () -> Unit,
    onManageAccount: () -> Unit,
    onOpenQuickConnect: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSyncPlay: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenGithub: () -> Unit,
    onOpenKofi: () -> Unit,
    modifier: Modifier = Modifier,
    syncPlaySummary: String? = null,
    versionName: String = "1.2.1",
    versionCode: Int = 35,
) {
    val scrollState = rememberScrollState()
    val showHeaderBackground by remember { derivedStateOf { scrollState.value > 10 } }
    val headerElevation by
        animateDpAsState(
            targetValue = if (showHeaderBackground) 8.dp else 0.dp,
            animationSpec = tween(durationMillis = 300),
            label = "accountMenuHeaderElevation",
        )

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier.fillMaxWidth().verticalScroll(scrollState).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(64.dp))

            // Profile section matching AccountMenuProfileSection
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                UserAvatar(name = userName, imageUrl = userImageUrl, size = 96.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(Res.string.hi_user, userName),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onManageAccount,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text(stringResource(Res.string.manage_account))
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Change account section matching AccountMenuChangeAccountSection
            DesktopChangeAccountSection(
                otherUsers = otherUsers,
                isExpanded = isAccountListExpanded,
                baseUrl = baseUrl,
                onToggleExpand = onToggleAccountList,
                onUserClick = onSwitchUser,
                onAddUserClick = onAddUser,
                onManageAccountsClick = onManageAccounts,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Separate M3 Expressive blocks matching AccountMenuItemsList
            DesktopAccountMenuItemsList(
                isOffline = isOffline,
                syncPlaySummary = syncPlaySummary,
                onOpenQuickConnect = onOpenQuickConnect,
                onOpenSyncPlay = onOpenSyncPlay,
                onOpenSettings = onOpenSettings,
                onOpenAbout = onOpenAbout,
                onOpenGithub = onOpenGithub,
                onOpenKofi = onOpenKofi,
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Footer matching AccountMenuFooter
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.account_footer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "$versionName ($versionCode)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        // Fixed header matching tablet AccountMenu
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .height(64.dp)
                    .then(
                        if (showHeaderBackground) {
                            Modifier.shadow(elevation = headerElevation)
                                .background(color = MaterialTheme.colorScheme.surfaceVariant)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showHeaderBackground) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UserAvatar(name = userName, imageUrl = userImageUrl, size = 32.dp)
                        Text(
                            text = userName,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isOffline) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Text(
                            text = stringResource(Res.string.offline_mode),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color =
                    if (showHeaderBackground) MaterialTheme.colorScheme.surfaceVariant
                    else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.align(Alignment.CenterEnd).padding(horizontal = 8.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_x),
                        contentDescription = stringResource(Res.string.close_menu),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopChangeAccountSection(
    otherUsers: List<User>,
    isExpanded: Boolean,
    baseUrl: String,
    onToggleExpand: () -> Unit,
    onUserClick: (User) -> Unit,
    onAddUserClick: () -> Unit,
    onManageAccountsClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = onToggleExpand,
            shape = if (isExpanded) CentralShapes.GroupTop else CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ListItem(
                headlineContent = { Text(stringResource(Res.string.switch_account)) },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isExpanded) {
                            otherUsers.take(2).forEachIndexed { index, user ->
                                UserAvatar(
                                    name = user.name,
                                    imageUrl = user.getProfileImageUrl(baseUrl),
                                    size = 24.dp,
                                )
                                if (index == 0 && otherUsers.size > 1) {
                                    Spacer(Modifier.width(4.dp))
                                }
                            }
                            if (otherUsers.size > 2) {
                                Spacer(Modifier.width(4.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.height(24.dp).wrapContentWidth(),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier =
                                            Modifier.widthIn(min = 24.dp)
                                                .padding(horizontal = 4.dp),
                                    ) {
                                        Text(
                                            text = "+${otherUsers.size - 2}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(24.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter =
                                        painterResource(
                                            if (isExpanded) Res.drawable.ic_chevron_up
                                            else Res.drawable.ic_chevron_down,
                                        ),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column {
                otherUsers.forEach { user ->
                    Spacer(Modifier.height(2.dp))
                    Surface(
                        onClick = { onUserClick(user) },
                        shape = CentralShapes.GroupMiddle,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = user.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingContent = {
                                UserAvatar(
                                    name = user.name,
                                    imageUrl = user.getProfileImageUrl(baseUrl),
                                    size = 32.dp,
                                )
                            },
                            trailingContent =
                                if (user.isLocked) {
                                    {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_lock),
                                            contentDescription =
                                                stringResource(Res.string.account_locked),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }

                // Add user
                Spacer(Modifier.height(2.dp))
                Surface(
                    onClick = onAddUserClick,
                    shape = CentralShapes.GroupMiddle,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ListItem(
                        headlineContent = { Text(stringResource(Res.string.add_account)) },
                        leadingContent = {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(24.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_plus),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }

                // Manage accounts
                Spacer(Modifier.height(2.dp))
                Surface(
                    onClick = onManageAccountsClick,
                    shape = CentralShapes.GroupBottom,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ListItem(
                        headlineContent = { Text(stringResource(Res.string.manage_accounts)) },
                        leadingContent = {
                            Icon(
                                painter = painterResource(Res.drawable.ic_user_settings),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopAccountMenuItemsList(
    isOffline: Boolean,
    syncPlaySummary: String?,
    onOpenQuickConnect: () -> Unit,
    onOpenSyncPlay: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenGithub: () -> Unit,
    onOpenKofi: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Block 1: Quick Connect
        Surface(
            onClick = onOpenQuickConnect,
            enabled = !isOffline,
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(Res.string.quick_connect),
                        color =
                            if (isOffline) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            else Color.Unspecified,
                    )
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_quick_connect_code),
                        contentDescription = null,
                        tint =
                            if (isOffline) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Block 2: SyncPlay
        Surface(
            onClick = onOpenSyncPlay,
            enabled = !isOffline,
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(Res.string.nav_syncplay),
                        color =
                            if (isOffline) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            else Color.Unspecified,
                    )
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_syncplay),
                        contentDescription = null,
                        tint =
                            when {
                                isOffline -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                syncPlaySummary != null -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier = Modifier.size(22.dp),
                    )
                },
                supportingContent =
                    syncPlaySummary?.let { summary ->
                        {
                            Text(
                                text = summary,
                                color =
                                    if (isOffline)
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    else MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Block 3: Settings
        Surface(
            onClick = onOpenSettings,
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ListItem(
                headlineContent = { Text(stringResource(Res.string.settings)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_settings),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Block 4: About + GitHub + Ko-fi
        Column {
            Surface(
                onClick = onOpenAbout,
                shape = CentralShapes.GroupTop,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.about)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_info),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
            Spacer(Modifier.height(2.dp))
            Surface(
                onClick = onOpenGithub,
                shape = CentralShapes.GroupMiddle,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.github)) },
                    supportingContent = { Text(stringResource(Res.string.view_source_code)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_github),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    trailingContent = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_external_link),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
            Spacer(Modifier.height(2.dp))
            Surface(
                onClick = onOpenKofi,
                shape = CentralShapes.GroupBottom,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ListItem(
                    headlineContent = { Text(stringResource(Res.string.support_kofi)) },
                    supportingContent = { Text(stringResource(Res.string.sponsor_project)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_coffee),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    trailingContent = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_external_link),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

private fun previewOtherUsers(): List<User> =
    listOf(
        User(
            id = Uuid.random(),
            name = "Alex",
            serverId = "s1",
            lockType = "PIN",
            lockHash = "x",
            lockSalt = "y",
        ),
        User(id = Uuid.random(), name = "Maya", serverId = "s1"),
        User(id = Uuid.random(), name = "Liam", serverId = "s1"),
    )

@Preview
@Composable
private fun DesktopAccountMenuCollapsedPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.width(420.dp),
        ) {
            DesktopAccountMenuContent(
                userName = "David",
                userImageUrl = null,
                otherUsers = previewOtherUsers(),
                isAccountListExpanded = false,
                baseUrl = "",
                isOffline = false,
                syncPlaySummary = null,
                onClose = {},
                onToggleAccountList = {},
                onSwitchUser = {},
                onAddUser = {},
                onManageAccounts = {},
                onManageAccount = {},
                onOpenQuickConnect = {},
                onOpenSettings = {},
                onOpenSyncPlay = {},
                onOpenAbout = {},
                onOpenGithub = {},
                onOpenKofi = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopAccountMenuExpandedPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.width(420.dp),
        ) {
            DesktopAccountMenuContent(
                userName = "David",
                userImageUrl = null,
                otherUsers = previewOtherUsers(),
                isAccountListExpanded = true,
                baseUrl = "",
                isOffline = false,
                syncPlaySummary = "Movie Night (3)",
                onClose = {},
                onToggleAccountList = {},
                onSwitchUser = {},
                onAddUser = {},
                onManageAccounts = {},
                onManageAccount = {},
                onOpenQuickConnect = {},
                onOpenSettings = {},
                onOpenSyncPlay = {},
                onOpenAbout = {},
                onOpenGithub = {},
                onOpenKofi = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopAccountMenuOfflinePreview() {
    SharedFindroidTheme(darkTheme = false) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.width(420.dp),
        ) {
            DesktopAccountMenuContent(
                userName = "David",
                userImageUrl = null,
                otherUsers = previewOtherUsers(),
                isAccountListExpanded = false,
                baseUrl = "",
                isOffline = true,
                onClose = {},
                onToggleAccountList = {},
                onSwitchUser = {},
                onAddUser = {},
                onManageAccounts = {},
                onManageAccount = {},
                onOpenQuickConnect = {},
                onOpenSettings = {},
                onOpenSyncPlay = {},
                onOpenAbout = {},
                onOpenGithub = {},
                onOpenKofi = {},
            )
        }
    }
}

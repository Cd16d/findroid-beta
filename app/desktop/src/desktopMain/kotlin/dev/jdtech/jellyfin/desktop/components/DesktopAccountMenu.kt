package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import dev.jdtech.jellyfin.desktop.resources.add_account
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.close_menu
import dev.jdtech.jellyfin.desktop.resources.github
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_up
import dev.jdtech.jellyfin.desktop.resources.ic_coffee
import dev.jdtech.jellyfin.desktop.resources.ic_github
import dev.jdtech.jellyfin.desktop.resources.ic_info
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
import dev.jdtech.jellyfin.desktop.resources.support_kofi
import dev.jdtech.jellyfin.desktop.resources.switch_account
import dev.jdtech.jellyfin.desktop.resources.user_default
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageUrl
import org.jetbrains.compose.resources.DrawableResource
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
) {
    var showQuickConnectDialog by remember { mutableStateOf(false) }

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
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        // Header row matching Android tablet AccountMenu
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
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
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }
            IconButton(onClick = onClose) {
                Icon(
                    painter = painterResource(Res.drawable.ic_x),
                    contentDescription = stringResource(Res.string.close_menu),
                )
            }
        }

        // Profile section
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            UserAvatar(name = userName, imageUrl = userImageUrl, size = 76.dp)
            Text(
                text = userName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            OutlinedButton(onClick = onManageAccount, shape = CircleShape) {
                Text(stringResource(Res.string.manage_account))
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Account switcher group card
        Surface(
            shape = CentralShapes.ExtraLargeCard,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clickable(onClick = onToggleAccountList)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(Res.string.switch_account),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        painter =
                            painterResource(
                                if (isAccountListExpanded) Res.drawable.ic_chevron_up
                                else Res.drawable.ic_chevron_down,
                            ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }

                if (isAccountListExpanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(0.4f))
                    otherUsers.forEach { user ->
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable { onSwitchUser(user) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UserAvatar(
                                name = user.name,
                                imageUrl = user.getProfileImageUrl(baseUrl),
                                size = 32.dp,
                                isLocked = user.isLocked,
                            )
                            Text(
                                text = user.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    AccountActionRow(
                        icon = Res.drawable.ic_plus,
                        label = stringResource(Res.string.add_account),
                        onClick = onAddUser,
                    )
                    AccountActionRow(
                        icon = Res.drawable.ic_user_settings,
                        label = stringResource(Res.string.manage_accounts),
                        onClick = onManageAccounts,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Grouped action list
        Surface(
            shape = CentralShapes.ExtraLargeCard,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                AccountActionRow(
                    icon = Res.drawable.ic_quick_connect_code,
                    label = stringResource(Res.string.quick_connect),
                    onClick = onOpenQuickConnect,
                )
                AccountActionRow(
                    icon = Res.drawable.ic_syncplay,
                    label = stringResource(Res.string.nav_syncplay),
                    onClick = onOpenSyncPlay,
                )
                AccountActionRow(
                    icon = Res.drawable.ic_settings,
                    label = stringResource(Res.string.settings),
                    onClick = onOpenSettings,
                )
                AccountActionRow(
                    icon = Res.drawable.ic_info,
                    label = stringResource(Res.string.about),
                    onClick = onOpenAbout,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(0.4f))
                AccountActionRow(
                    icon = Res.drawable.ic_github,
                    label = stringResource(Res.string.github),
                    onClick = onOpenGithub,
                )
                AccountActionRow(
                    icon = Res.drawable.ic_coffee,
                    label = stringResource(Res.string.support_kofi),
                    onClick = onOpenKofi,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(Res.string.account_footer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun AccountActionRow(
    icon: DrawableResource,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Preview
@Composable
private fun DesktopAccountMenuPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.width(420.dp),
        ) {
            DesktopAccountMenuContent(
                userName = "David",
                userImageUrl = null,
                otherUsers = emptyList(),
                isAccountListExpanded = true,
                baseUrl = "",
                isOffline = false,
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

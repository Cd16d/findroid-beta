package dev.jdtech.jellyfin.presentation.account.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUsers
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.getProfileImageModel
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings

@Composable
fun AccountMenuChangeAccountSection(
    otherUsers: List<User>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onUserClick: (User) -> Unit,
    onAddUserClick: () -> Unit,
    onManageAccountsClick: () -> Unit,
    baseUrl: String,
    modifier: Modifier = Modifier,
) {
    val singleShape = CentralShapes.GroupSingle
    val topShape = CentralShapes.GroupTop
    val bottomShape = CentralShapes.GroupBottom
    val middleShape = CentralShapes.GroupMiddle

    Column(modifier = modifier) {
        Surface(
            onClick = onToggleExpand,
            shape = if (isExpanded) topShape else singleShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ListItem(
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Avatars of other users
                        if (!isExpanded) {
                            otherUsers.take(2).forEachIndexed { index, user ->
                                val userImageUrl =
                                    user.getProfileImageModel(LocalContext.current, baseUrl)
                                UserAvatar(
                                    name = user.name,
                                    imageUrl = userImageUrl,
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
                                                .padding(
                                                    horizontal = MaterialTheme.spacings.extraSmall,
                                                ),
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
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Icon(
                                imageVector =
                                    ImageVector.vectorResource(
                                        if (isExpanded) CoreR.drawable.ic_chevron_up
                                        else CoreR.drawable.ic_chevron_down,
                                    ),
                                contentDescription = null,
                            )
                        }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            ) {
                Text(stringResource(CoreR.string.change_user))
            }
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
                        shape = middleShape,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ListItem(
                            leadingContent = {
                                val userImageUrl =
                                    user.getProfileImageModel(LocalContext.current, baseUrl)
                                UserAvatar(
                                    name = user.name,
                                    imageUrl = userImageUrl,
                                    size = 32.dp,
                                )
                            },
                            trailingContent =
                                if (user.isLocked) {
                                    {
                                        Icon(
                                            imageVector =
                                                ImageVector.vectorResource(CoreR.drawable.ic_lock),
                                            contentDescription =
                                                stringResource(CoreR.string.account_locked),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        ) {
                            Text(user.name)
                        }
                    }
                }

                // Add User
                Spacer(Modifier.height(2.dp))
                Surface(
                    onClick = onAddUserClick,
                    shape = middleShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ListItem(
                        leadingContent = {
                            Surface(
                                shape = CircleShape,
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Icon(
                                    imageVector =
                                        ImageVector.vectorResource(CoreR.drawable.ic_plus),
                                    contentDescription = null,
                                )
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    ) {
                        Text(stringResource(CoreR.string.add_user))
                    }
                }

                // Manage Accounts
                Spacer(Modifier.height(2.dp))
                Surface(
                    onClick = onManageAccountsClick,
                    shape = bottomShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ListItem(
                        leadingContent = {
                            Icon(
                                imageVector =
                                    ImageVector.vectorResource(CoreR.drawable.ic_user_settings),
                                contentDescription = null,
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    ) {
                        Text(stringResource(CoreR.string.manage_accounts))
                    }
                }
            }
        }
    }
}

@Preview
@Composable
fun AccountMenuChangeAccountSectionPreview() {
    FindroidTheme {
        Surface {
            AccountMenuChangeAccountSection(
                otherUsers =
                    dummyUsers.mapIndexed { index, user ->
                        if (index == 0) user.copy(lockType = "PIN", lockHash = "x", lockSalt = "y")
                        else user
                    },
                isExpanded = true,
                onToggleExpand = {},
                onUserClick = {},
                onAddUserClick = {},
                onManageAccountsClick = {},
                baseUrl = "",
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

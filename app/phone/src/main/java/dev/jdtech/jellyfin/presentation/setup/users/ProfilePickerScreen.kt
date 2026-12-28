package dev.jdtech.jellyfin.presentation.setup.users

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.presentation.account.security.AccountUnlockOverlay
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.rememberBottomSheetSafePadding
import dev.jdtech.jellyfin.setup.R as SetupR
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerEvent
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerServer
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerState
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerUser
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerViewModel
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import kotlin.math.ceil
import kotlin.uuid.Uuid
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ProfilePickerScreen(
    onProfileSelected: (Uuid) -> Unit,
    onManageClick: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onAddAccountClick: () -> Unit = onNavigateToLogin,
    viewModel: ProfilePickerViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var pendingUnlockUser by remember { mutableStateOf<User?>(null) }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.load()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ProfilePickerEvent.NavigateToHome -> onProfileSelected(event.selectedUserId)
            is ProfilePickerEvent.NavigateToLogin -> onNavigateToLogin()
            is ProfilePickerEvent.RequireUnlock -> pendingUnlockUser = event.user
            is ProfilePickerEvent.DismissUnlock -> pendingUnlockUser = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ProfilePickerScreenLayout(
            state = state,
            onUserClick = viewModel::selectUser,
            onManageClick = onManageClick,
            onAddAccountClick = onAddAccountClick,
            onSwitchServer = viewModel::switchServer,
        )

        pendingUnlockUser?.let { targetUser ->
            AccountUnlockOverlay(
                user = targetUser,
                isDismissible = true,
                useDialog = false,
                onUnlocked = {
                    // Keep the unlock overlay mounted until MainViewModel closes the picker so the
                    // underlying "Who's Watching?" grid never flashes before Home appears.
                    viewModel.confirmUserUnlocked(targetUser.id)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilePickerScreenLayout(
    state: ProfilePickerState,
    onUserClick: (Uuid) -> Unit,
    onManageClick: () -> Unit,
    onAddAccountClick: () -> Unit,
    onSwitchServer: (String) -> Unit,
) {
    var showServerSheet by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val windowSizeClass = currentWindowAdaptiveInfo().windowSizeClass
    val isPhonePortrait =
        !windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) &&
            windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
    val isTablet =
        windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) &&
            windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().systemBarsPadding(),
        ) {
            val availableWidth = maxWidth - 48.dp
            val minHeight = maxHeight

            Column(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = minHeight)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_logo),
                    contentDescription = null,
                    modifier = Modifier.size(if (isPhonePortrait) 48.dp else 56.dp),
                    tint = Color.Unspecified,
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(SetupR.string.whos_watching),
                    style =
                        if (isTablet) MaterialTheme.typography.displaySmall
                        else MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                if (state.hasMultipleServers) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showServerSheet = true },
                        shape = CircleShape,
                    ) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_server),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = state.serverName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_chevron_down),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else if (state.serverName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.serverName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(if (isPhonePortrait) 32.dp else 40.dp))

                AnimatedContent(
                    targetState = state.serverId to state.users,
                    contentKey = { it.first },
                    label = "profile_picker_server",
                ) { (_, serverUsers) ->
                    val avatarSize = if (isPhonePortrait) 100.dp else 112.dp
                    val tileWidth = if (isPhonePortrait) 128.dp else 140.dp
                    val hSpacing = if (isPhonePortrait) 24.dp else 28.dp
                    val vSpacing = 24.dp
                    val maxItemsInEachRow =
                        if (isPhonePortrait) {
                            2
                        } else {
                            val maxFit =
                                ((availableWidth + hSpacing) / (tileWidth + hSpacing))
                                    .toInt()
                                    .coerceIn(2, 5)
                            if (serverUsers.size <= maxFit) {
                                serverUsers.size.coerceAtLeast(1)
                            } else {
                                val rows =
                                    ceil(serverUsers.size / maxFit.toFloat())
                                        .toInt()
                                        .coerceAtLeast(1)
                                ceil(serverUsers.size / rows.toFloat()).toInt().coerceAtMost(maxFit)
                            }
                        }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.spacedBy(hSpacing, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(vSpacing),
                        maxItemsInEachRow = maxItemsInEachRow,
                    ) {
                        serverUsers.forEach { entry ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier =
                                    Modifier.width(tileWidth)
                                        .clip(MaterialTheme.shapes.large)
                                        .clickable { onUserClick(entry.user.id) }
                                        .padding(8.dp),
                            ) {
                                UserAvatar(
                                    name = entry.user.name,
                                    imageUrl = entry.avatarModel,
                                    size = avatarSize,
                                    isLocked = entry.isLocked,
                                    lockBadgeBorderColor = MaterialTheme.colorScheme.background,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = entry.user.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (isPhonePortrait) 32.dp else 40.dp))

                FlowRow(
                    horizontalArrangement =
                        Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalButton(
                        onClick = onManageClick,
                        shape = CircleShape,
                    ) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_user_settings),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(SetupR.string.manage_profiles))
                    }

                    OutlinedButton(
                        onClick = onAddAccountClick,
                        shape = CircleShape,
                    ) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_plus),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(SetupR.string.add_account))
                    }
                }
            }
        }
    }

    if (showServerSheet) {
        val safePadding = rememberBottomSheetSafePadding()
        ModalBottomSheet(
            onDismissRequest = { showServerSheet = false },
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) {
            Column(
                modifier =
                    Modifier.padding(
                        start = safePadding.start,
                        end = safePadding.end,
                        bottom = safePadding.bottom + MaterialTheme.spacings.medium,
                    ),
            ) {
                Text(
                    text = stringResource(SetupR.string.switch_server_btn),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier =
                        Modifier.padding(
                            horizontal = MaterialTheme.spacings.large,
                            vertical = MaterialTheme.spacings.small,
                        ),
                )
                Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
                state.servers.forEach { server ->
                    val accountsSubtitle =
                        when (server.userCount) {
                            0 -> stringResource(SetupR.string.no_saved_accounts)
                            1 -> stringResource(SetupR.string.saved_accounts_count_single)
                            else ->
                                stringResource(
                                    SetupR.string.saved_accounts_count,
                                    server.userCount,
                                )
                        }
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable {
                                    showServerSheet = false
                                    onSwitchServer(server.id)
                                }
                                .padding(
                                    horizontal = MaterialTheme.spacings.large,
                                    vertical = MaterialTheme.spacings.medium,
                                ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_server),
                            contentDescription = null,
                            tint =
                                if (server.isCurrent) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = server.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight =
                                    if (server.isCurrent) FontWeight.SemiBold
                                    else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = accountsSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (server.isCurrent) {
                            Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun previewUsers(count: Int, lockedIndex: Int? = null): List<ProfilePickerUser> {
    val names = listOf("Alice", "Bob", "Charlie", "Diana", "Ethan")
    return (0 until count).map { index ->
        val name = names.getOrElse(index) { "User ${index + 1}" }
        ProfilePickerUser(
            user =
                User(
                    id = Uuid.fromLongs(0L, index.toLong() + 1L),
                    name = name,
                    serverId = "server-1",
                ),
            avatarModel = null,
            isLocked = index == lockedIndex,
            isCurrentUser = index == 0,
        )
    }
}

private val previewServers =
    listOf(
        ProfilePickerServer(
            id = "server-1",
            name = "Home Jellyfin",
            userCount = 4,
            isCurrent = true,
        ),
        ProfilePickerServer(
            id = "server-2",
            name = "Backup Server",
            userCount = 2,
            isCurrent = false,
        ),
    )

@Preview(widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun ProfilePickerPhoneFourUsersMultiServerPreview() {
    FindroidTheme(darkTheme = true) {
        ProfilePickerScreenLayout(
            state =
                ProfilePickerState(
                    serverId = "server-1",
                    serverName = "Home Jellyfin",
                    users = previewUsers(count = 4, lockedIndex = 2),
                    servers = previewServers,
                    isLoading = false,
                ),
            onUserClick = {},
            onManageClick = {},
            onAddAccountClick = {},
            onSwitchServer = {},
        )
    }
}

@Preview(widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun ProfilePickerPhoneThreeUsersSingleServerPreview() {
    FindroidTheme(darkTheme = true) {
        ProfilePickerScreenLayout(
            state =
                ProfilePickerState(
                    serverId = "server-1",
                    serverName = "Home Jellyfin",
                    users = previewUsers(count = 3),
                    servers = listOf(previewServers.first().copy(userCount = 3)),
                    isLoading = false,
                ),
            onUserClick = {},
            onManageClick = {},
            onAddAccountClick = {},
            onSwitchServer = {},
        )
    }
}

@Preview(widthDp = 1024, heightDp = 640, showBackground = true)
@Composable
private fun ProfilePickerTabletFourUsersPreview() {
    FindroidTheme(darkTheme = true) {
        ProfilePickerScreenLayout(
            state =
                ProfilePickerState(
                    serverId = "server-1",
                    serverName = "Home Jellyfin",
                    users = previewUsers(count = 4),
                    servers = previewServers,
                    isLoading = false,
                ),
            onUserClick = {},
            onManageClick = {},
            onAddAccountClick = {},
            onSwitchServer = {},
        )
    }
}

@Preview(widthDp = 1024, heightDp = 640, showBackground = true)
@Composable
private fun ProfilePickerTabletFiveUsersPreview() {
    FindroidTheme(darkTheme = true) {
        ProfilePickerScreenLayout(
            state =
                ProfilePickerState(
                    serverId = "server-1",
                    serverName = "Home Jellyfin",
                    users = previewUsers(count = 5),
                    servers = previewServers,
                    isLoading = false,
                ),
            onUserClick = {},
            onManageClick = {},
            onAddAccountClick = {},
            onSwitchServer = {},
        )
    }
}

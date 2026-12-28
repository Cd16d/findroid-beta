package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.zIndex
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.DesktopRoute
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.account_menu_open
import dev.jdtech.jellyfin.desktop.resources.app_name
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_left
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_right
import dev.jdtech.jellyfin.desktop.resources.ic_devices
import dev.jdtech.jellyfin.desktop.resources.ic_download
import dev.jdtech.jellyfin.desktop.resources.ic_heart
import dev.jdtech.jellyfin.desktop.resources.ic_home
import dev.jdtech.jellyfin.desktop.resources.ic_library
import dev.jdtech.jellyfin.desktop.resources.ic_logo
import dev.jdtech.jellyfin.desktop.resources.ic_minus
import dev.jdtech.jellyfin.desktop.resources.ic_rotate_ccw
import dev.jdtech.jellyfin.desktop.resources.ic_search
import dev.jdtech.jellyfin.desktop.resources.ic_server
import dev.jdtech.jellyfin.desktop.resources.ic_settings
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_window_maximize
import dev.jdtech.jellyfin.desktop.resources.ic_window_restore
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.nav_back
import dev.jdtech.jellyfin.desktop.resources.nav_downloads
import dev.jdtech.jellyfin.desktop.resources.nav_favorites
import dev.jdtech.jellyfin.desktop.resources.nav_home
import dev.jdtech.jellyfin.desktop.resources.nav_library
import dev.jdtech.jellyfin.desktop.resources.nav_refresh
import dev.jdtech.jellyfin.desktop.resources.nav_syncplay
import dev.jdtech.jellyfin.desktop.resources.remote_devices
import dev.jdtech.jellyfin.desktop.resources.search_history_hint
import dev.jdtech.jellyfin.desktop.resources.search_placeholder
import dev.jdtech.jellyfin.desktop.resources.search_remove_history
import dev.jdtech.jellyfin.desktop.resources.search_shortcut_hint
import dev.jdtech.jellyfin.desktop.resources.settings
import dev.jdtech.jellyfin.desktop.resources.setup_servers_title
import dev.jdtech.jellyfin.desktop.resources.sidebar_collapse
import dev.jdtech.jellyfin.desktop.resources.sidebar_expand
import dev.jdtech.jellyfin.desktop.resources.titlebar_refresh_tooltip
import dev.jdtech.jellyfin.desktop.resources.titlebar_remote_devices_connected_tooltip
import dev.jdtech.jellyfin.desktop.resources.titlebar_remote_devices_tooltip
import dev.jdtech.jellyfin.desktop.resources.titlebar_syncplay_active_tooltip
import dev.jdtech.jellyfin.desktop.resources.titlebar_syncplay_tooltip
import dev.jdtech.jellyfin.desktop.resources.window_close
import dev.jdtech.jellyfin.desktop.resources.window_maximize
import dev.jdtech.jellyfin.desktop.resources.window_minimize
import dev.jdtech.jellyfin.desktop.resources.window_restore
import dev.jdtech.jellyfin.desktop.window.DesktopWindowDragArea
import java.awt.Point
import java.awt.Window
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private enum class SidebarItem(
    val route: DesktopRoute,
    val labelRes: StringResource,
    val iconRes: DrawableResource,
) {
    HOME(DesktopRoute.Home, Res.string.nav_home, Res.drawable.ic_home),
    LIBRARIES(DesktopRoute.Libraries, Res.string.nav_library, Res.drawable.ic_library),
    FAVORITES(DesktopRoute.Favorites, Res.string.nav_favorites, Res.drawable.ic_heart),
    DOWNLOADS(DesktopRoute.Downloads, Res.string.nav_downloads, Res.drawable.ic_download),
}

private val WindowCloseHoverColor = Color(0xFFE81123)

val DesktopSidebarCollapsedWidth = 72.dp
val DesktopSidebarExpandedWidth = 220.dp

/**
 * Standard 3-button desktop window controls (`—`, `□`/`❐`, `×`) with optional light tinting for
 * rendering over dark video surfaces.
 *
 * When [edgeFlushHitTargets] is enabled, each control stretches to the full height of the title bar
 * and the Close (`×`) hit target extends flush to the top-end corner (`top = 0, end = 0`) while
 * keeping its rounded pill visually inset — matching Antigravity/VS Code/Chromium edge UX.
 */
@Composable
fun DesktopWindowControlButtons(
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onCloseWindow: () -> Unit,
    lightContent: Boolean = false,
    edgeFlushHitTargets: Boolean = false,
    externalCloseHovered: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = if (edgeFlushHitTargets) modifier.fillMaxHeight() else modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (edgeFlushHitTargets) 0.dp else 2.dp),
    ) {
        WindowControlButton(
            iconRes = Res.drawable.ic_minus,
            contentDescription = stringResource(Res.string.window_minimize),
            iconSize = 16.dp,
            lightContent = lightContent,
            edgeFlushHitTarget = edgeFlushHitTargets,
            onClick = onMinimize,
        )
        WindowControlButton(
            iconRes =
                if (isMaximized) Res.drawable.ic_window_restore
                else Res.drawable.ic_window_maximize,
            contentDescription =
                stringResource(
                    if (isMaximized) Res.string.window_restore else Res.string.window_maximize,
                ),
            iconSize = 15.dp,
            lightContent = lightContent,
            edgeFlushHitTarget = edgeFlushHitTargets,
            onClick = onToggleMaximize,
        )
        WindowControlButton(
            iconRes = Res.drawable.ic_x,
            contentDescription = stringResource(Res.string.window_close),
            iconSize = 17.dp,
            isCloseButton = true,
            lightContent = lightContent,
            edgeFlushHitTarget = edgeFlushHitTargets,
            externalHovered = externalCloseHovered,
            onClick = onCloseWindow,
        )
    }
}

/**
 * Reusable frameless desktop window title bar with draggable background area, double-click to
 * maximize/restore, optional back button or custom leading content, and the 3 standard window
 * controls in top-right (Minimize, Maximize/Restore, Close with subtle red hover highlight and
 * corner-flush hit targeting).
 */
@Composable
fun DesktopWindowTitleBar(
    windowScope: WindowScope?,
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onCloseWindow: () -> Unit,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    leadingContent: (@Composable () -> Unit)? = null,
    trailingActions: (@Composable () -> Unit)? = null,
    isDraggable: Boolean = true,
    lightContent: Boolean = false,
    onBeginDragFromMaximized: ((Int, Int) -> Point?)? = null,
    onSnapMaximize: (() -> Unit)? = null,
    window: Window? = windowScope?.window,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().height(52.dp)) {
        // Sits behind interactive buttons so empty bar space, gaps, and title text drag cleanly
        DesktopWindowDragArea(
            window = window,
            isDraggable = isDraggable,
            onDoubleClick = onToggleMaximize,
            onBeginDragFromMaximized = onBeginDragFromMaximized,
            onSnapMaximize = onSnapMaximize,
            modifier = Modifier.fillMaxSize(),
        ) {}

        Row(
            modifier = Modifier.fillMaxSize().padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (leadingContent != null) {
                    leadingContent()
                } else if (showBack) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_left),
                            contentDescription = stringResource(Res.string.nav_back),
                            tint =
                                if (lightContent) Color.White
                                else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f).fillMaxHeight())

            if (trailingActions != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(end = 4.dp),
                ) {
                    trailingActions()
                }
                Box(
                    modifier =
                        Modifier.padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(18.dp)
                            .background(
                                if (lightContent) Color.White.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            ),
                )
            }

            DesktopWindowControlButtons(
                isMaximized = isMaximized,
                onMinimize = onMinimize,
                onToggleMaximize = onToggleMaximize,
                onCloseWindow = onCloseWindow,
                lightContent = lightContent,
                edgeFlushHitTargets = true,
            )
        }
    }
}

@Composable
private fun WindowControlButton(
    iconRes: DrawableResource,
    contentDescription: String,
    iconSize: androidx.compose.ui.unit.Dp,
    isCloseButton: Boolean = false,
    lightContent: Boolean = false,
    edgeFlushHitTarget: Boolean = false,
    externalHovered: Boolean = false,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isButtonHovered by interactionSource.collectIsHoveredAsState()
    val isHovered = isButtonHovered || externalHovered

    val containerColor =
        when {
            isCloseButton && isHovered -> WindowCloseHoverColor.copy(alpha = 0.9f)
            isHovered && lightContent -> Color.White.copy(alpha = 0.14f)
            isHovered -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            else -> Color.Transparent
        }
    val contentTint =
        when {
            isCloseButton && isHovered -> Color.White
            lightContent -> Color.White
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    if (edgeFlushHitTarget) {
        val outerWidth = if (isCloseButton) 45.dp else 38.dp
        val hitAlignment = if (isCloseButton) Alignment.CenterStart else Alignment.Center
        Box(
            modifier =
                Modifier.width(outerWidth)
                    .fillMaxHeight()
                    .hoverable(interactionSource)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    ),
            contentAlignment = hitAlignment,
        ) {
            Box(
                modifier =
                    Modifier.then(if (isCloseButton) Modifier.padding(start = 2.dp) else Modifier)
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = contentDescription,
                    tint = contentTint,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    } else {
        Box(
            modifier =
                Modifier.size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(containerColor)
                    .hoverable(interactionSource)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = contentTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * Outer desktop window frame implementing the integrated borderless layout:
 * - Draggable title bar with nav arrows, centered `Ctrl+K` search pill with history popover, and
 *   standard window controls (`—`, `□`/`❐`, `×`).
 * - Collapsible left navigation rail with `[Home, Library, Favorites, Downloads]` and bottom-left
 *   stack: active SyncPlay pill (only when active), Cast/Remote device button, and user avatar.
 * - Rounded inset content card reaching the bottom edge (NO persistent bottom player bar).
 */
@Composable
fun DesktopShell(
    windowScope: WindowScope?,
    currentRoute: DesktopRoute,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isMaximized: Boolean,
    isSidebarExpanded: Boolean,
    isRemoteConnected: Boolean,
    userName: String,
    userImageUrl: Any?,
    serverName: String = "",
    onServerClick: () -> Unit = {},
    searchQuery: String,
    searchHistory: List<String>,
    isSearchPopoverOpen: Boolean,
    searchFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchPopoverOpenChange: (Boolean) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onRemoveSearchHistory: (String) -> Unit,
    onOpenRemoteDevices: () -> Unit,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onCloseWindow: () -> Unit,
    onToggleSidebar: () -> Unit,
    onNavigate: (DesktopRoute) -> Unit,
    onAvatarClick: () -> Unit,
    isSyncPlayActive: Boolean = false,
    syncPlayLabel: String? = null,
    onOpenSyncPlay: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    showRemoteButton: Boolean = true,
    isRefreshing: Boolean = false,
    isDraggable: Boolean = true,
    onBeginDragFromMaximized: ((Int, Int) -> Point?)? = null,
    onSnapMaximize: (() -> Unit)? = null,
    sidePanel: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val isRootTab =
        currentRoute is DesktopRoute.Home ||
            currentRoute is DesktopRoute.Libraries ||
            currentRoute is DesktopRoute.Favorites ||
            currentRoute is DesktopRoute.Downloads

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        val effectiveSidebarExpanded = isSidebarExpanded && maxWidth >= 900.dp
        val leftSafe = 160.dp
        val rightSafe = if (showRemoteButton) 264.dp else 224.dp
        val isWideEnoughToCenter = maxWidth >= (rightSafe * 2 + 260.dp)
        val searchStartPad = if (isWideEnoughToCenter) rightSafe else leftSafe
        val searchEndPad = rightSafe
        val availableSearchWidth = (maxWidth - searchStartPad - searchEndPad).coerceAtLeast(120.dp)
        val searchMaxWidth = availableSearchWidth.coerceAtMost(420.dp)
        val showSearchShortcutHint = searchMaxWidth >= 280.dp
        val sidePanelWidth = (maxWidth * 0.38f).coerceIn(320.dp, 400.dp)
        val mainTopEndRadius by
            animateDpAsState(targetValue = if (sidePanel != null) 20.dp else 0.dp)
        val mainEndPad by animateDpAsState(targetValue = if (sidePanel != null) 10.dp else 0.dp)
        val railWidth by
            animateDpAsState(
                targetValue =
                    if (effectiveSidebarExpanded) DesktopSidebarExpandedWidth
                    else DesktopSidebarCollapsedWidth,
            )
        Column(modifier = Modifier.fillMaxSize()) {
            DesktopWindowTitleBar(
                windowScope = windowScope,
                isMaximized = isMaximized,
                onMinimize = onMinimize,
                onToggleMaximize = onToggleMaximize,
                onCloseWindow = onCloseWindow,
                isDraggable = isDraggable,
                onBeginDragFromMaximized = onBeginDragFromMaximized,
                onSnapMaximize = onSnapMaximize,
                leadingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 6.dp),
                    ) {
                        Image(
                            painter = painterResource(Res.drawable.ic_logo),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(Res.string.app_name),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                },
                trailingActions = {
                    if (isRefreshing) {
                        @OptIn(ExperimentalFoundationApi::class)
                        TooltipArea(
                            tooltip = {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.inverseSurface,
                                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                    shadowElevation = 6.dp,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.nav_refresh),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        modifier =
                                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            },
                            delayMillis = 300,
                            tooltipPlacement =
                                TooltipPlacement.ComponentRect(
                                    anchor = Alignment.BottomCenter,
                                    alignment = Alignment.BottomCenter,
                                    offset = DpOffset(0.dp, 6.dp),
                                ),
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    } else {
                        DesktopTitleBarActionButton(
                            iconRes = Res.drawable.ic_rotate_ccw,
                            contentDescription = stringResource(Res.string.nav_refresh),
                            tooltipText = stringResource(Res.string.titlebar_refresh_tooltip),
                            isActive = false,
                            onClick = onRefresh,
                        )
                    }
                    val syncPlayTooltip =
                        if (syncPlayLabel != null) {
                            stringResource(
                                Res.string.titlebar_syncplay_active_tooltip,
                                syncPlayLabel,
                            )
                        } else {
                            stringResource(Res.string.titlebar_syncplay_tooltip)
                        }
                    DesktopTitleBarActionButton(
                        iconRes = Res.drawable.ic_syncplay,
                        contentDescription =
                            syncPlayLabel ?: stringResource(Res.string.nav_syncplay),
                        tooltipText = syncPlayTooltip,
                        isActive = isSyncPlayActive,
                        onClick = onOpenSyncPlay,
                    )
                    if (showRemoteButton) {
                        val remoteTooltip =
                            stringResource(
                                if (isRemoteConnected) {
                                    Res.string.titlebar_remote_devices_connected_tooltip
                                } else {
                                    Res.string.titlebar_remote_devices_tooltip
                                },
                            )
                        DesktopTitleBarActionButton(
                            iconRes = Res.drawable.ic_devices,
                            contentDescription = stringResource(Res.string.remote_devices),
                            tooltipText = remoteTooltip,
                            isActive = isRemoteConnected,
                            onClick = onOpenRemoteDevices,
                        )
                    }
                },
            )

            // Main body: collapsible sidebar + rounded inset content card (+ optional remote
            // sidepanel)
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Collapsible sidebar rail with bottom-left stack
                Column(
                    modifier =
                        Modifier.width(railWidth)
                            .fillMaxHeight()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = onToggleSidebar,
                            modifier = Modifier.size(40.dp).padding(start = 2.dp),
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        if (effectiveSidebarExpanded) Res.drawable.ic_chevron_left
                                        else Res.drawable.ic_chevron_right,
                                    ),
                                contentDescription =
                                    stringResource(
                                        if (effectiveSidebarExpanded) Res.string.sidebar_collapse
                                        else Res.string.sidebar_expand,
                                    ),
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        SidebarItem.entries.forEach { item ->
                            val isSelected =
                                when (item) {
                                    SidebarItem.HOME -> currentRoute is DesktopRoute.Home
                                    SidebarItem.LIBRARIES ->
                                        currentRoute is DesktopRoute.Libraries ||
                                            currentRoute is DesktopRoute.Library ||
                                            currentRoute is DesktopRoute.Collection
                                    SidebarItem.FAVORITES -> currentRoute is DesktopRoute.Favorites
                                    SidebarItem.DOWNLOADS ->
                                        currentRoute is DesktopRoute.Downloads ||
                                            currentRoute is DesktopRoute.ShowDownloads
                                }
                            Surface(
                                onClick = { onNavigate(item.route) },
                                shape = CircleShape,
                                color =
                                    if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                    else Color.Transparent,
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                            ) {
                                Row(
                                    modifier =
                                        Modifier.fillMaxSize()
                                            .padding(
                                                horizontal =
                                                    if (effectiveSidebarExpanded) 14.dp else 0.dp,
                                            ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement =
                                        if (effectiveSidebarExpanded) Arrangement.Start
                                        else Arrangement.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(item.iconRes),
                                        contentDescription = stringResource(item.labelRes),
                                        tint =
                                            if (isSelected)
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    if (effectiveSidebarExpanded) {
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(item.labelRes),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight =
                                                if (isSelected) FontWeight.SemiBold
                                                else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bottom-left stack (top-to-bottom): Server chip -> User Avatar -> Settings
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val serverTooltip = serverName.ifBlank {
                            stringResource(Res.string.setup_servers_title)
                        }
                        @OptIn(ExperimentalFoundationApi::class)
                        TooltipArea(
                            tooltip = {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.inverseSurface,
                                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                    shadowElevation = 6.dp,
                                ) {
                                    Text(
                                        text = serverTooltip,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        modifier =
                                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            },
                            delayMillis = 300,
                            tooltipPlacement =
                                TooltipPlacement.ComponentRect(
                                    anchor = Alignment.CenterEnd,
                                    alignment = Alignment.CenterEnd,
                                    offset = DpOffset(8.dp, 0.dp),
                                ),
                        ) {
                            if (effectiveSidebarExpanded) {
                                Surface(
                                    onClick = onServerClick,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.fillMaxWidth().height(36.dp),
                                ) {
                                    Row(
                                        modifier =
                                            Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_server),
                                            contentDescription = serverTooltip,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = serverTooltip,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Surface(
                                        onClick = onServerClick,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(Res.drawable.ic_server),
                                                contentDescription = serverTooltip,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (effectiveSidebarExpanded) {
                            Surface(
                                onClick = onAvatarClick,
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    UserAvatar(
                                        name = userName,
                                        imageUrl = userImageUrl,
                                        size = 34.dp,
                                        contentDescription =
                                            stringResource(Res.string.account_menu_open),
                                        onClick = null,
                                    )
                                    if (userName.isNotBlank()) {
                                        Text(
                                            text = userName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                UserAvatar(
                                    name = userName,
                                    imageUrl = userImageUrl,
                                    size = 36.dp,
                                    contentDescription =
                                        stringResource(Res.string.account_menu_open),
                                    onClick = onAvatarClick,
                                )
                            }
                        }

                        Surface(
                            onClick = onOpenSettings,
                            shape = CircleShape,
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                        ) {
                            Row(
                                modifier =
                                    Modifier.fillMaxSize()
                                        .padding(
                                            horizontal =
                                                if (effectiveSidebarExpanded) 14.dp else 0.dp,
                                        ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement =
                                    if (effectiveSidebarExpanded) Arrangement.Start
                                    else Arrangement.Center,
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_settings),
                                    contentDescription = stringResource(Res.string.settings),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                if (effectiveSidebarExpanded) {
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(Res.string.settings),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // Rounded inset content card (detaches from end edge with rounded topEnd when a
                // floating side panel is open)
                Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = mainTopEndRadius),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.weight(1f).fillMaxHeight().padding(end = mainEndPad),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        content()

                        if (canGoBack && !isRootTab) {
                            Surface(
                                onClick = onBack,
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.58f),
                                contentColor = Color.White,
                                modifier =
                                    Modifier.align(Alignment.TopStart)
                                        .padding(start = 16.dp, top = 16.dp)
                                        .size(40.dp)
                                        .zIndex(20f),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_arrow_left),
                                        contentDescription = stringResource(Res.string.nav_back),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating spaced right-hand side panel (Connect / SyncPlay / Cast expanded)
                if (sidePanel != null) {
                    Box(
                        modifier =
                            Modifier.width(sidePanelWidth)
                                .fillMaxHeight()
                                .padding(end = 10.dp, bottom = 10.dp),
                    ) {
                        sidePanel()
                    }
                }
            }
        }

        // Centered search pill + elevated history popover overlay
        Box(
            modifier =
                Modifier.align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = 7.dp, start = searchStartPad, end = searchEndPad)
                    .zIndex(50f),
            contentAlignment = Alignment.TopCenter,
        ) {
            CenteredSearchPill(
                query = searchQuery,
                history = searchHistory,
                isPopoverOpen = isSearchPopoverOpen,
                focusRequester = searchFocusRequester,
                onQueryChange = onSearchQueryChange,
                onPopoverOpenChange = onSearchPopoverOpenChange,
                onSubmit = onSubmitSearch,
                onRemoveHistory = onRemoveSearchHistory,
                maxWidth = searchMaxWidth,
                showShortcutHint = showSearchShortcutHint,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DesktopTitleBarActionButton(
    iconRes: DrawableResource,
    contentDescription: String,
    tooltipText: String,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val containerColor =
        when {
            isActive -> MaterialTheme.colorScheme.primaryContainer
            isHovered -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            else -> Color.Transparent
        }
    val tint =
        if (isActive) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant
    TooltipArea(
        tooltip = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 6.dp,
            ) {
                Text(
                    text = tooltipText,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        },
        delayMillis = 300,
        tooltipPlacement =
            TooltipPlacement.ComponentRect(
                anchor = Alignment.BottomCenter,
                alignment = Alignment.BottomCenter,
                offset = DpOffset(0.dp, 6.dp),
            ),
    ) {
        Box(
            modifier =
                Modifier.size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(containerColor)
                    .hoverable(interactionSource)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            if (isActive) {
                Box(
                    modifier =
                        Modifier.align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun CenteredSearchPill(
    query: String,
    history: List<String>,
    isPopoverOpen: Boolean,
    focusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onPopoverOpenChange: (Boolean) -> Unit,
    onSubmit: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    maxWidth: androidx.compose.ui.unit.Dp = 420.dp,
    showShortcutHint: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var selectedHistoryIndex by remember(history.size, isPopoverOpen) { mutableIntStateOf(-1) }
    val matchingHistory =
        remember(query, history) {
            if (query.isBlank()) history
            else history.filter { it.contains(query, ignoreCase = true) }
        }

    Column(modifier = modifier.fillMaxWidth().widthIn(min = 120.dp, max = maxWidth)) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = if (isPopoverOpen) 4.dp else 0.dp,
            modifier = Modifier.fillMaxWidth().height(38.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.search_placeholder),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = {
                            onQueryChange(it)
                            onPopoverOpenChange(true)
                        },
                        singleLine = true,
                        textStyle =
                            MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier =
                            Modifier.fillMaxWidth()
                                .focusRequester(focusRequester)
                                .focusable()
                                .onFocusChanged { fs ->
                                    if (fs.isFocused) onPopoverOpenChange(true)
                                }
                                .onPreviewKeyEvent { event ->
                                    if (event.type != KeyEventType.KeyDown)
                                        return@onPreviewKeyEvent false
                                    when (event.key) {
                                        Key.DirectionDown -> {
                                            if (matchingHistory.isNotEmpty()) {
                                                selectedHistoryIndex =
                                                    (selectedHistoryIndex + 1).coerceAtMost(
                                                        matchingHistory.lastIndex,
                                                    )
                                                onPopoverOpenChange(true)
                                                true
                                            } else false
                                        }
                                        Key.DirectionUp -> {
                                            if (matchingHistory.isNotEmpty()) {
                                                selectedHistoryIndex =
                                                    (selectedHistoryIndex - 1).coerceAtLeast(-1)
                                                true
                                            } else false
                                        }
                                        Key.Enter,
                                        Key.NumPadEnter -> {
                                            val chosen =
                                                matchingHistory.getOrNull(selectedHistoryIndex)
                                                    ?: query
                                            onSubmit(chosen)
                                            true
                                        }
                                        Key.Delete -> {
                                            val target =
                                                matchingHistory.getOrNull(selectedHistoryIndex)
                                            if (target != null && isPopoverOpen) {
                                                onRemoveHistory(target)
                                                true
                                            } else false
                                        }
                                        Key.Escape -> {
                                            onPopoverOpenChange(false)
                                            true
                                        }
                                        else -> false
                                    }
                                },
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(22.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_x),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                } else if (showShortcutHint) {
                    Text(
                        text = stringResource(Res.string.search_shortcut_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (isPopoverOpen && matchingHistory.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 10.dp,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = stringResource(Res.string.search_history_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                    matchingHistory.forEachIndexed { idx, entry ->
                        val highlighted = idx == selectedHistoryIndex
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .background(
                                        if (highlighted)
                                            MaterialTheme.colorScheme.secondaryContainer
                                        else Color.Transparent,
                                    )
                                    .clickable { onSubmit(entry) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = entry,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { onRemoveHistory(entry) },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_x),
                                    contentDescription =
                                        stringResource(Res.string.search_remove_history),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopShellPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopShell(
            windowScope = null,
            currentRoute = DesktopRoute.Home,
            canGoBack = true,
            canGoForward = false,
            isMaximized = false,
            isSidebarExpanded = true,
            isRemoteConnected = false,
            userName = "David",
            userImageUrl = null,
            serverName = "Home Jellyfin",
            searchQuery = "",
            searchHistory = listOf("Inception", "Severance"),
            isSearchPopoverOpen = false,
            searchFocusRequester = remember { FocusRequester() },
            onBack = {},
            onForward = {},
            onRefresh = {},
            onSearchQueryChange = {},
            onSearchPopoverOpenChange = {},
            onSubmitSearch = {},
            onRemoveSearchHistory = {},
            onOpenRemoteDevices = {},
            onMinimize = {},
            onToggleMaximize = {},
            onCloseWindow = {},
            onToggleSidebar = {},
            onNavigate = {},
            onAvatarClick = {},
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Text(
                    stringResource(Res.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopShellActiveSyncPlayAndCastPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopShell(
            windowScope = null,
            currentRoute = DesktopRoute.Home,
            canGoBack = true,
            canGoForward = false,
            isMaximized = true,
            isSidebarExpanded = true,
            isRemoteConnected = true,
            isSyncPlayActive = true,
            syncPlayLabel = "Movie Night (3)",
            userName = "David",
            userImageUrl = null,
            serverName = "Home Jellyfin",
            searchQuery = "",
            searchHistory = listOf("Inception", "Severance"),
            isSearchPopoverOpen = false,
            searchFocusRequester = remember { FocusRequester() },
            onBack = {},
            onForward = {},
            onRefresh = {},
            onSearchQueryChange = {},
            onSearchPopoverOpenChange = {},
            onSubmitSearch = {},
            onRemoveSearchHistory = {},
            onOpenRemoteDevices = {},
            onMinimize = {},
            onToggleMaximize = {},
            onCloseWindow = {},
            onToggleSidebar = {},
            onNavigate = {},
            onAvatarClick = {},
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Text(
                    stringResource(Res.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
        }
    }
}

@Preview(widthDp = 760, heightDp = 520)
@Composable
private fun DesktopShellNarrowRefreshingWithSidePanelPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopShell(
            windowScope = null,
            currentRoute = DesktopRoute.Home,
            canGoBack = false,
            canGoForward = false,
            isMaximized = false,
            isSidebarExpanded = false,
            isRemoteConnected = false,
            isRefreshing = true,
            userName = "David",
            userImageUrl = null,
            serverName = "Home Jellyfin",
            searchQuery = "",
            searchHistory = emptyList(),
            isSearchPopoverOpen = false,
            searchFocusRequester = remember { FocusRequester() },
            onBack = {},
            onForward = {},
            onRefresh = {},
            onSearchQueryChange = {},
            onSearchPopoverOpenChange = {},
            onSubmitSearch = {},
            onRemoveSearchHistory = {},
            onOpenRemoteDevices = {},
            onMinimize = {},
            onToggleMaximize = {},
            onCloseWindow = {},
            onToggleSidebar = {},
            onNavigate = {},
            onAvatarClick = {},
            sidePanel = {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Side Panel", style = MaterialTheme.typography.titleMedium)
                    }
                }
            },
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Text(
                    stringResource(Res.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopWindowControlButtonsPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Column(
            modifier = Modifier.background(Color(0xFF1A1C20)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DesktopWindowControlButtons(
                isMaximized = false,
                onMinimize = {},
                onToggleMaximize = {},
                onCloseWindow = {},
                lightContent = false,
            )
            DesktopWindowControlButtons(
                isMaximized = true,
                onMinimize = {},
                onToggleMaximize = {},
                onCloseWindow = {},
                lightContent = true,
                externalCloseHovered = true,
            )
            Box(
                modifier = Modifier.width(200.dp).height(52.dp).background(Color(0xFF121418)),
                contentAlignment = Alignment.CenterEnd,
            ) {
                DesktopWindowControlButtons(
                    isMaximized = true,
                    onMinimize = {},
                    onToggleMaximize = {},
                    onCloseWindow = {},
                    lightContent = false,
                    edgeFlushHitTargets = true,
                    externalCloseHovered = true,
                )
            }
        }
    }
}

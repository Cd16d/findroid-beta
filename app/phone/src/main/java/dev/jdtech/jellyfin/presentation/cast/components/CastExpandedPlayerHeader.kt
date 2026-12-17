package dev.jdtech.jellyfin.presentation.cast.components

import android.content.res.Configuration
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.player.cast.models.DeviceSource
import dev.jdtech.jellyfin.presentation.cast.MiniPlayerThemeColors
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme

private val HEADER_MENU_WIDTH = 260.dp

@Composable
fun CastExpandedPlayerHeader(
    deviceName: String?,
    onClose: () -> Unit,
    onDeviceClick: () -> Unit,
    modifier: Modifier = Modifier,
    deviceSource: DeviceSource = DeviceSource.GOOGLE_CAST,
    supportsRemoteNavigation: Boolean = false,
    isRemoteMode: Boolean = false,
    onSelectRemoteMode: (Boolean) -> Unit = {},
    onDisconnect: () -> Unit = {},
    showSettingsButton: Boolean = false,
    onSettingsClick: () -> Unit = {},
    isExpandedScreen: Boolean = false,
    themeColors: MiniPlayerThemeColors? = null,
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val headerHeight = if (isLandscape && !isExpandedScreen) 52.dp else 72.dp

    val deviceIconRes =
        when (deviceSource) {
            DeviceSource.JELLYFIN_SESSION -> CoreR.drawable.ic_jellyfin
            DeviceSource.GOOGLE_CAST -> CoreR.drawable.ic_cast
        }
    val secondaryContainer =
        themeColors?.secondaryButtonContainerColor ?: MaterialTheme.colorScheme.surfaceVariant
    val secondaryContent =
        themeColors?.secondaryButtonContentColor ?: MaterialTheme.colorScheme.onSurfaceVariant
    val accentColor = themeColors?.accentColor ?: MaterialTheme.colorScheme.primary
    val onAccentColor = themeColors?.onAccentColor ?: MaterialTheme.colorScheme.onPrimary

    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxWidth().height(headerHeight).padding(horizontal = 16.dp),
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.CenterStart),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = secondaryContainer,
                    contentColor = secondaryContent,
                ),
        ) {
            Icon(
                painter =
                    painterResource(
                        if (isExpandedScreen) CoreR.drawable.ic_x
                        else CoreR.drawable.ic_chevron_down,
                    ),
                contentDescription =
                    stringResource(
                        if (isExpandedScreen) CoreR.string.close else CoreR.string.collapse,
                    ),
            )
        }

        val leftInteractionSource = remember { MutableInteractionSource() }
        val rightInteractionSource = remember { MutableInteractionSource() }
        val isLeftPressed by leftInteractionSource.collectIsPressedAsState()
        val isRightPressed by rightInteractionSource.collectIsPressedAsState()

        val leftInnerCorner by
            animateDpAsState(
                targetValue = if (isLeftPressed) 20.dp else 4.dp,
                animationSpec = tween(durationMillis = 180),
                label = "splitHeaderLeftInnerCorner",
            )
        val rightInnerCorner by
            animateDpAsState(
                targetValue = if (menuExpanded || isRightPressed) 24.dp else 4.dp,
                animationSpec = tween(durationMillis = 180),
                label = "splitHeaderRightInnerCorner",
            )
        val chevronRotation by
            animateFloatAsState(
                targetValue = if (menuExpanded) 180f else 0f,
                animationSpec = tween(durationMillis = 180),
                label = "splitHeaderChevronRotation",
            )

        Box(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.weight(1f, fill = false).height(40.dp),
                    shape =
                        RoundedCornerShape(
                            topStart = 24.dp,
                            bottomStart = 24.dp,
                            topEnd = leftInnerCorner,
                            bottomEnd = leftInnerCorner,
                        ),
                    color = accentColor,
                    interactionSource = leftInteractionSource,
                    onClick = onDeviceClick,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(deviceIconRes),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = onAccentColor,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text =
                                deviceName?.ifBlank { null }
                                    ?: stringResource(CoreR.string.cast_select_device),
                            modifier = Modifier.weight(1f, fill = false),
                            color = onAccentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(2.5.dp))

                Surface(
                    modifier = Modifier.width(44.dp).height(40.dp),
                    shape =
                        RoundedCornerShape(
                            topStart = rightInnerCorner,
                            bottomStart = rightInnerCorner,
                            topEnd = 24.dp,
                            bottomEnd = 24.dp,
                        ),
                    color = accentColor,
                    interactionSource = rightInteractionSource,
                    onClick = { menuExpanded = !menuExpanded },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_chevron_down),
                            contentDescription = stringResource(CoreR.string.cast_device_menu),
                            modifier =
                                Modifier.size(18.dp).graphicsLayer { rotationZ = chevronRotation },
                            tint = onAccentColor,
                        )
                    }
                }
            }
        }

        // Anchor the dropdown to a centered box matching the menu width so it aligns symmetrically
        // with the sheet instead of overflowing only past the pill's trailing edge.
        Box(
            modifier = Modifier.align(Alignment.Center).width(HEADER_MENU_WIDTH).height(40.dp),
        ) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.width(HEADER_MENU_WIDTH),
                shape = RoundedCornerShape(16.dp),
                containerColor =
                    themeColors?.colorScheme?.surfaceContainerHigh
                        ?: MaterialTheme.colorScheme.surfaceContainerHigh,
                offset = DpOffset(0.dp, 6.dp),
            ) {
                if (supportsRemoteNavigation) {
                    CastModeSegmentedSelector(
                        isRemoteMode = isRemoteMode,
                        accentColor = accentColor,
                        onAccentColor = onAccentColor,
                        unselectedContainerColor =
                            themeColors?.colorScheme?.surfaceContainerHighest
                                ?: MaterialTheme.colorScheme.surfaceContainerHighest,
                        unselectedContentColor =
                            themeColors?.colorScheme?.onSurfaceVariant
                                ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        onSelectRemoteMode = { remote ->
                            menuExpanded = false
                            onSelectRemoteMode(remote)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color =
                            (themeColors?.colorScheme?.outlineVariant
                                    ?: MaterialTheme.colorScheme.outlineVariant)
                                .copy(alpha = 0.45f),
                    )
                }

                DropdownMenuItem(
                    text = { Text(text = stringResource(CoreR.string.cast_select_device)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_devices),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDeviceClick()
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = stringResource(CoreR.string.cast_disconnect)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_monitor_off),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDisconnect()
                    },
                )
            }
        }

        if (showSettingsButton) {
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.align(Alignment.CenterEnd),
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor = secondaryContainer,
                        contentColor = secondaryContent,
                    ),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_settings),
                    contentDescription = stringResource(CoreR.string.cast_settings),
                )
            }
        }
    }
}

@Composable
private fun CastModeSegmentedSelector(
    isRemoteMode: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    onAccentColor: androidx.compose.ui.graphics.Color,
    unselectedContainerColor: androidx.compose.ui.graphics.Color,
    unselectedContentColor: androidx.compose.ui.graphics.Color,
    onSelectRemoteMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerEndRadius by
        animateDpAsState(
            targetValue = if (!isRemoteMode) 50.dp else 6.dp,
            animationSpec = tween(durationMillis = 200),
            label = "playerModeEndRadius",
        )
    val remoteStartRadius by
        animateDpAsState(
            targetValue = if (isRemoteMode) 50.dp else 6.dp,
            animationSpec = tween(durationMillis = 200),
            label = "remoteModeStartRadius",
        )

    Row(
        modifier = modifier.widthIn(min = 224.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f).height(40.dp),
            shape =
                RoundedCornerShape(
                    topStart = 50.dp,
                    bottomStart = 50.dp,
                    topEnd = playerEndRadius,
                    bottomEnd = playerEndRadius,
                ),
            color = if (!isRemoteMode) accentColor else unselectedContainerColor,
            contentColor = if (!isRemoteMode) onAccentColor else unselectedContentColor,
            onClick = { onSelectRemoteMode(false) },
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_play),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(CoreR.string.cast_player_mode),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (!isRemoteMode) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            modifier = Modifier.weight(1f).height(40.dp),
            shape =
                RoundedCornerShape(
                    topStart = remoteStartRadius,
                    bottomStart = remoteStartRadius,
                    topEnd = 50.dp,
                    bottomEnd = 50.dp,
                ),
            color = if (isRemoteMode) accentColor else unselectedContainerColor,
            contentColor = if (isRemoteMode) onAccentColor else unselectedContentColor,
            onClick = { onSelectRemoteMode(true) },
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_remote),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(CoreR.string.cast_remote_mode),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isRemoteMode) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Preview(name = "Mode Selector - Player Selected", showBackground = true)
@Composable
private fun CastModeSegmentedSelectorPlayerPreview() {
    FindroidTheme(darkTheme = true) {
        CastModeSegmentedSelector(
            isRemoteMode = false,
            accentColor = MaterialTheme.colorScheme.primary,
            onAccentColor = MaterialTheme.colorScheme.onPrimary,
            unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onSelectRemoteMode = {},
        )
    }
}

@Preview(name = "Mode Selector - Remote Selected", showBackground = true)
@Composable
private fun CastModeSegmentedSelectorRemotePreview() {
    FindroidTheme(darkTheme = true) {
        CastModeSegmentedSelector(
            isRemoteMode = true,
            accentColor = MaterialTheme.colorScheme.primary,
            onAccentColor = MaterialTheme.colorScheme.onPrimary,
            unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onSelectRemoteMode = {},
        )
    }
}

@Preview(name = "Header - Chromecast Split Pill + Settings", showBackground = true)
@Composable
private fun CastExpandedPlayerHeaderPhonePreview() {
    FindroidTheme {
        CastExpandedPlayerHeader(
            deviceName = "Living Room TV",
            onClose = {},
            onDeviceClick = {},
            showSettingsButton = true,
            isExpandedScreen = false,
        )
    }
}

@Preview(name = "Header - Jellyfin Split (Player Mode)", showBackground = true)
@Composable
private fun CastExpandedPlayerHeaderSplitPlayerPreview() {
    FindroidTheme {
        CastExpandedPlayerHeader(
            deviceName = "Shield TV",
            onClose = {},
            onDeviceClick = {},
            deviceSource = DeviceSource.JELLYFIN_SESSION,
            supportsRemoteNavigation = true,
            isRemoteMode = false,
            showSettingsButton = true,
            isExpandedScreen = false,
        )
    }
}

@Preview(name = "Header - Jellyfin Split (Remote Mode)", showBackground = true)
@Composable
private fun CastExpandedPlayerHeaderSplitRemotePreview() {
    FindroidTheme {
        CastExpandedPlayerHeader(
            deviceName = "Shield TV",
            onClose = {},
            onDeviceClick = {},
            deviceSource = DeviceSource.JELLYFIN_SESSION,
            supportsRemoteNavigation = true,
            isRemoteMode = true,
            showSettingsButton = false,
            isExpandedScreen = false,
        )
    }
}

@Preview(name = "Header - Tablet Split Pill", showBackground = true)
@Composable
private fun CastExpandedPlayerHeaderTabletPreview() {
    FindroidTheme {
        CastExpandedPlayerHeader(
            deviceName = "Shield TV",
            onClose = {},
            onDeviceClick = {},
            deviceSource = DeviceSource.JELLYFIN_SESSION,
            supportsRemoteNavigation = true,
            isRemoteMode = false,
            showSettingsButton = true,
            isExpandedScreen = true,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CastExpandedPlayerHeaderNoDevicePreview() {
    FindroidTheme {
        CastExpandedPlayerHeader(
            deviceName = null,
            onClose = {},
            onDeviceClick = {},
            isExpandedScreen = false,
        )
    }
}

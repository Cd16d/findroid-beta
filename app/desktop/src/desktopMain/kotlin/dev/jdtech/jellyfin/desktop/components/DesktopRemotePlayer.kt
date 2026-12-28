package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.cast_audio_tracks
import dev.jdtech.jellyfin.desktop.resources.cast_chapters
import dev.jdtech.jellyfin.desktop.resources.cast_connected
import dev.jdtech.jellyfin.desktop.resources.cast_device_menu
import dev.jdtech.jellyfin.desktop.resources.cast_disconnect
import dev.jdtech.jellyfin.desktop.resources.cast_dpad_ok
import dev.jdtech.jellyfin.desktop.resources.cast_ends_at
import dev.jdtech.jellyfin.desktop.resources.cast_expand
import dev.jdtech.jellyfin.desktop.resources.cast_mode_media
import dev.jdtech.jellyfin.desktop.resources.cast_mode_remote
import dev.jdtech.jellyfin.desktop.resources.cast_no_devices
import dev.jdtech.jellyfin.desktop.resources.cast_remote_back
import dev.jdtech.jellyfin.desktop.resources.cast_remote_hint
import dev.jdtech.jellyfin.desktop.resources.cast_remote_home
import dev.jdtech.jellyfin.desktop.resources.cast_remote_settings
import dev.jdtech.jellyfin.desktop.resources.cast_select_device
import dev.jdtech.jellyfin.desktop.resources.cast_settings
import dev.jdtech.jellyfin.desktop.resources.cast_stop
import dev.jdtech.jellyfin.desktop.resources.cast_subtitle_tracks
import dev.jdtech.jellyfin.desktop.resources.cast_subtitles_off
import dev.jdtech.jellyfin.desktop.resources.close
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_audio
import dev.jdtech.jellyfin.desktop.resources.ic_cast
import dev.jdtech.jellyfin.desktop.resources.ic_chapters
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_closed_caption
import dev.jdtech.jellyfin.desktop.resources.ic_devices
import dev.jdtech.jellyfin.desktop.resources.ic_home
import dev.jdtech.jellyfin.desktop.resources.ic_jellyfin
import dev.jdtech.jellyfin.desktop.resources.ic_monitor_off
import dev.jdtech.jellyfin.desktop.resources.ic_pause
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_remote
import dev.jdtech.jellyfin.desktop.resources.ic_settings
import dev.jdtech.jellyfin.desktop.resources.ic_skip_back
import dev.jdtech.jellyfin.desktop.resources.ic_skip_forward
import dev.jdtech.jellyfin.desktop.resources.ic_stop
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.player_next
import dev.jdtech.jellyfin.desktop.resources.player_pause
import dev.jdtech.jellyfin.desktop.resources.player_play
import dev.jdtech.jellyfin.desktop.resources.player_previous
import dev.jdtech.jellyfin.desktop.resources.remote_devices
import dev.jdtech.jellyfin.desktop.resources.remote_message_default_header
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import dev.jdtech.jellyfin.player.core.controller.RemoteDevice
import dev.jdtech.jellyfin.player.core.controller.RemoteDeviceKind
import dev.jdtech.jellyfin.player.core.controller.RemoteMediaSummary
import dev.jdtech.jellyfin.player.core.controller.RemotePlaybackState
import dev.jdtech.jellyfin.utils.PlayerThemeColors
import dev.jdtech.jellyfin.utils.rememberPlayerThemeColors
import dev.jdtech.jellyfin.utils.toOptimizedImageModel
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private enum class DesktopDpadDirection(
    val rotationRad: Double,
    val command: FindroidRemoteCommand,
) {
    UP(-PI / 2.0, FindroidRemoteCommand.MOVE_UP),
    RIGHT(0.0, FindroidRemoteCommand.MOVE_RIGHT),
    DOWN(PI / 2.0, FindroidRemoteCommand.MOVE_DOWN),
    LEFT(PI, FindroidRemoteCommand.MOVE_LEFT),
}

private const val INNER_RADIUS_RATIO = 0.47f
private const val CENTER_BUTTON_DIAMETER_RATIO = 0.38f
private const val HALF_GAP_RATIO = 0.0425f
private const val OUTER_CORNER_RATIO = 0.095f
private const val INNER_CORNER_RATIO = 0.075f
private val HEADER_MENU_WIDTH = 260.dp
private val END_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Floating right-hand side panel for discovering and connecting to controllable Jellyfin remote
 * sessions, matching the detached rounded surface style of the expanded Cast and SyncPlay panels.
 */
@Composable
fun DesktopRemoteDeviceSidePanel(
    state: RemotePlaybackState,
    onConnect: (RemoteDevice) -> Unit,
    onDisconnect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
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
                        painter = painterResource(Res.drawable.ic_devices),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = stringResource(Res.string.remote_devices),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_x),
                        contentDescription = stringResource(Res.string.close),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.availableDevices.isEmpty()) {
                    Surface(
                        shape = CentralShapes.GroupSingle,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(Res.string.cast_no_devices),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                } else {
                    state.availableDevices.forEachIndexed { index, device ->
                        Surface(
                            onClick = { onConnect(device) },
                            shape = CentralShapes.getGroupShape(index, state.availableDevices.size),
                            color =
                                if (device.isConnected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_devices),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    device.subtitle?.let { sub ->
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (device.isConnected) {
                                    Text(
                                        text = stringResource(Res.string.cast_connected),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.isConnected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(Res.string.cast_disconnect))
                }
            }
        }
    }
}

/** Device picker modal for connecting to controllable Jellyfin remote sessions. */
@Composable
fun DesktopRemoteDeviceDialog(
    state: RemotePlaybackState,
    onConnect: (RemoteDevice) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.remote_devices)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.availableDevices.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.cast_no_devices),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    state.availableDevices.forEach { device ->
                        Surface(
                            onClick = {
                                onConnect(device)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(16.dp),
                            color =
                                if (device.isConnected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_devices),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    device.subtitle?.let { sub ->
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (device.isConnected) {
                                    Text(
                                        text = stringResource(Res.string.cast_connected),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (state.isConnected) {
                TextButton(onClick = onDisconnect) {
                    Text(stringResource(Res.string.cast_disconnect))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/**
 * Floating `420.dp × 72.dp` pill miniplayer displayed ONLY when a remote device session is active,
 * matching Android tablet `CastMiniPlayer` with BlurHash-derived theming.
 */
@Composable
fun DesktopCastMiniPlayer(
    state: RemotePlaybackState,
    onTogglePlayPause: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val device = state.connectedDevice ?: return
    val themeColors = rememberPlayerThemeColors(state.currentMedia?.blurHash)
    val progress =
        if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
        else 0f
    val deviceIconRes =
        if (device.kind == RemoteDeviceKind.GOOGLE_CAST) Res.drawable.ic_cast
        else Res.drawable.ic_jellyfin

    MaterialTheme(colorScheme = themeColors.colorScheme) {
        Surface(
            onClick = onExpand,
            shape = CircleShape,
            color = themeColors.containerColor,
            border = BorderStroke(1.dp, themeColors.colorScheme.outlineVariant.copy(alpha = 0.25f)),
            shadowElevation = 8.dp,
            modifier = modifier.width(420.dp).height(72.dp),
        ) {
            Box(
                modifier =
                    Modifier.fillMaxSize().clip(CircleShape).drawBehind {
                        if (state.currentMedia != null && progress > 0f) {
                            drawRect(
                                color = themeColors.progressColor,
                                size = Size(size.width * progress, size.height),
                            )
                        }
                    },
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val media = state.currentMedia
                    if (media != null) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (media.seriesName != null) {
                                // Episode 3-line layout matching MiniPlayerMediaInfo
                                Text(
                                    text = media.seriesName.orEmpty(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val episodeLine =
                                    if (media.episodeInfo.isNullOrBlank()) media.title
                                    else "${media.episodeInfo} · ${media.title}"
                                Text(
                                    text = episodeLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = device.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                // Movie 2-line layout matching MiniPlayerMediaInfo
                                Text(
                                    text = media.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = device.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            IconButton(
                                onClick = onTogglePlayPause,
                                colors =
                                    IconButtonDefaults.iconButtonColors(
                                        containerColor = themeColors.playButtonContainerColor,
                                        contentColor = themeColors.playButtonContentColor,
                                    ),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    painter =
                                        painterResource(
                                            if (state.isPlaying) Res.drawable.ic_pause
                                            else Res.drawable.ic_play,
                                        ),
                                    contentDescription =
                                        stringResource(
                                            if (state.isPlaying) Res.string.player_pause
                                            else Res.string.player_play,
                                        ),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(deviceIconRes),
                                contentDescription = stringResource(Res.string.cast_expand),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = device.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(Res.string.cast_connected),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Right-anchored `400.dp` remote sidepanel replicating Android tablet `CastExpandedPlayer`:
 * BlurHash-derived palette, split accent header pill with animated mode selector dropdown,
 * dynamic-aspect artwork + tablet scrubbing timeline using [DesktopVideoSeekBar], pure-Kotlin
 * C1-filleted 5-piece D-pad, expressive 3-button spring deck, and connected track cluster paired
 * with [DesktopVolumeSlider].
 */
@Composable
fun DesktopCastExpandedSidePanel(
    state: RemotePlaybackState,
    onClose: () -> Unit,
    onDisconnect: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onSelectAudio: (Int) -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onSetRemoteMode: (Boolean) -> Unit,
    onSendCommand: (FindroidRemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
    onSelectDevice: () -> Unit = {},
) {
    val device = state.connectedDevice ?: return
    val themeColors = rememberPlayerThemeColors(state.currentMedia?.blurHash)
    val deviceIconRes =
        if (device.kind == RemoteDeviceKind.GOOGLE_CAST) Res.drawable.ic_cast
        else Res.drawable.ic_jellyfin

    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showChaptersDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    val showRemote = state.isRemoteControlMode && state.supportsRemoteNav
    val fileLoaded = state.currentMedia != null

    MaterialTheme(colorScheme = themeColors.colorScheme) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = themeColors.containerColor,
            shadowElevation = 6.dp,
            modifier = modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DesktopCastExpandedHeader(
                    deviceName = device.name,
                    deviceIconRes = deviceIconRes,
                    supportsRemoteNav = state.supportsRemoteNav,
                    isRemoteMode = showRemote,
                    themeColors = themeColors,
                    onClose = onClose,
                    onSelectDevice = onSelectDevice,
                    onSelectRemoteMode = onSetRemoteMode,
                    onDisconnect = onDisconnect,
                    onOpenSettings = { showSettingsDialog = true },
                )

                AnimatedContent(
                    targetState = showRemote,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220)) togetherWith
                            fadeOut(animationSpec = tween(180))
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "desktopCastModeSwitch",
                ) { remoteActive ->
                    if (remoteActive) {
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                        ) {
                            val dpadSize =
                                minOf(maxWidth, maxHeight - 56.dp - 64.dp, 268.dp)
                                    .coerceAtLeast(160.dp)
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Spacer(modifier = Modifier.weight(0.75f))
                                DesktopRemoteDpad(
                                    dpadSize = dpadSize,
                                    accentColor = themeColors.accentColor,
                                    onAccentColor = themeColors.onAccentColor,
                                    wedgeColor = themeColors.colorScheme.surfaceContainerHighest,
                                    pressedColor = themeColors.colorScheme.secondaryContainer,
                                    borderColor =
                                        themeColors.colorScheme.outlineVariant.copy(alpha = 0.22f),
                                    onSendCommand = onSendCommand,
                                )
                                Spacer(modifier = Modifier.weight(0.95f))
                                DesktopRemoteNavBar(
                                    supportedCommands = device.supportedCommands,
                                    supportsRemoteNav = state.supportsRemoteNav,
                                    containerColor = themeColors.colorScheme.secondaryContainer,
                                    contentColor = themeColors.colorScheme.onSecondaryContainer,
                                    onSendCommand = onSendCommand,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(Res.string.cast_remote_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.weight(0.45f))
                            }
                        }
                    } else {
                        val media = state.currentMedia
                        if (media != null) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                // Dynamic aspect-ratio artwork matching PlayerTopSection
                                BoxWithConstraints(
                                    modifier =
                                        Modifier.weight(1f)
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val targetAspect =
                                        (if (media.aspectRatio.isFinite() && media.aspectRatio > 0f)
                                                media.aspectRatio
                                            else 16f / 9f)
                                            .coerceIn(0.5f, 2.75f)
                                    val maxAllowedHeight = (maxHeight * 0.78f).coerceAtMost(320.dp)
                                    val maxAllowedWidth = maxWidth * 0.98f
                                    val candidateWidth = maxAllowedHeight * targetAspect
                                    val (artW, artH) =
                                        if (candidateWidth <= maxAllowedWidth)
                                            candidateWidth to maxAllowedHeight
                                        else maxAllowedWidth to (maxAllowedWidth / targetAspect)
                                    val animatedW by
                                        animateDpAsState(
                                            targetValue = artW,
                                            animationSpec =
                                                tween(200, easing = FastOutSlowInEasing),
                                            label = "castArtWidth",
                                        )
                                    val animatedH by
                                        animateDpAsState(
                                            targetValue = artH,
                                            animationSpec =
                                                tween(200, easing = FastOutSlowInEasing),
                                            label = "castArtHeight",
                                        )
                                    val artworkRawModel =
                                        if (media.itemKind == FindroidItemKind.MOVIE)
                                            media.artworkUrl ?: media.backdropUrl
                                        else media.backdropUrl ?: media.artworkUrl
                                    val artworkTargetW =
                                        if (media.itemKind == FindroidItemKind.MOVIE) 214.dp
                                        else 320.dp
                                    val artworkTargetH =
                                        if (media.itemKind == FindroidItemKind.MOVIE) 320.dp
                                        else 180.dp
                                    val artworkModel =
                                        artworkRawModel.toOptimizedImageModel(
                                            widthDp = artworkTargetW,
                                            heightDp = artworkTargetH,
                                        )

                                    Box(
                                        modifier =
                                            Modifier.size(animatedW, animatedH)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(
                                                    MaterialTheme.colorScheme
                                                        .surfaceContainerHighest,
                                                ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (artworkModel != null) {
                                            AsyncImage(
                                                model = artworkModel,
                                                contentDescription = media.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(deviceIconRes),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(56.dp),
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                // Title & subtitle
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                    horizontalAlignment = Alignment.Start,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    if (media.seriesName != null) {
                                        Text(
                                            text = media.seriesName.orEmpty(),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val headline =
                                            if (media.episodeInfo.isNullOrBlank()) media.title
                                            else "${media.episodeInfo} · ${media.title}"
                                        Text(
                                            text = headline,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    } else {
                                        Text(
                                            text = media.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        media.subtitle?.let { sub ->
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Tablet Scrubbing Timeline
                                val displayedPosMs =
                                    if (isScrubbing) scrubPositionMs else state.positionMs
                                DesktopCastScrubbingTimeline(
                                    positionMs = displayedPosMs,
                                    durationMs = state.durationMs,
                                    chapters = media.chapters,
                                    isBuffering = state.isBuffering,
                                    isItemLoaded = true,
                                    enabled = state.durationMs > 0L,
                                    themeColors = themeColors,
                                    onScrubbingChanged = { scrubbing, posMs ->
                                        isScrubbing = scrubbing
                                        scrubPositionMs = posMs
                                    },
                                    onSeekFraction = { fraction ->
                                        isScrubbing = false
                                        onSeekTo((fraction * state.durationMs).toLong())
                                    },
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(deviceIconRes),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(56.dp),
                                    )
                                    Text(
                                        text = stringResource(Res.string.cast_connected),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom Expressive Playback Buttons Deck
                DesktopCastPlaybackButtons(
                    isPlaying = state.isPlaying,
                    fileLoaded = fileLoaded,
                    themeColors = themeColors,
                    onPlayPause = onPlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Connected 3-pill track cluster + DesktopVolumeSlider
                DesktopCastTrackVolumeControls(
                    hasChapters = state.currentMedia?.chapters?.isNotEmpty() == true,
                    hasAudio = state.currentMedia?.audioTracks?.isNotEmpty() == true,
                    hasSubtitles = state.currentMedia?.subtitleTracks?.isNotEmpty() == true,
                    volumePercent = state.volumeLevel,
                    isMuted = state.isMuted,
                    enabled = fileLoaded || state.supportsRemoteNav,
                    themeColors = themeColors,
                    onClickChapters = { showChaptersDialog = true },
                    onClickAudio = { showAudioDialog = true },
                    onClickSubtitles = { showSubtitleDialog = true },
                    onVolumeChange = onVolumeChange,
                    onToggleMute = onToggleMute,
                )

                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text(stringResource(Res.string.cast_settings)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (fileLoaded) {
                        Surface(
                            onClick = {
                                onStop()
                                showSettingsDialog = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_stop),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(Res.string.cast_stop),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = {
                            onDisconnect()
                            showSettingsDialog = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_monitor_off),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(Res.string.cast_disconnect),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text(stringResource(Res.string.close))
                }
            },
        )
    }

    if (showAudioDialog) {
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            title = { Text(stringResource(Res.string.cast_audio_tracks)) },
            text = {
                Column {
                    state.currentMedia?.audioTracks.orEmpty().forEach { t ->
                        Text(
                            text = t.title,
                            fontWeight = if (t.isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        onSelectAudio(t.id)
                                        showAudioDialog = false
                                    }
                                    .padding(12.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioDialog = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    if (showSubtitleDialog) {
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text(stringResource(Res.string.cast_subtitle_tracks)) },
            text = {
                Column {
                    Text(
                        text = stringResource(Res.string.cast_subtitles_off),
                        fontWeight =
                            if (state.currentMedia?.selectedSubtitleTrackId == null) FontWeight.Bold
                            else FontWeight.Normal,
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable {
                                    onSelectSubtitle(null)
                                    showSubtitleDialog = false
                                }
                                .padding(12.dp),
                    )
                    state.currentMedia?.subtitleTracks.orEmpty().forEach { t ->
                        Text(
                            text = t.title,
                            fontWeight = if (t.isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        onSelectSubtitle(t.id)
                                        showSubtitleDialog = false
                                    }
                                    .padding(12.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitleDialog = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    if (showChaptersDialog) {
        AlertDialog(
            onDismissRequest = { showChaptersDialog = false },
            title = { Text(stringResource(Res.string.cast_chapters)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    state.currentMedia?.chapters.orEmpty().forEach { ch ->
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        onSeekTo(ch.startPositionMs)
                                        showChaptersDialog = false
                                    }
                                    .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = ch.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                            )
                            Text(
                                text = formatDurationMs(ch.startPositionMs),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChaptersDialog = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DesktopCastExpandedHeader(
    deviceName: String,
    deviceIconRes: DrawableResource,
    supportsRemoteNav: Boolean,
    isRemoteMode: Boolean,
    themeColors: PlayerThemeColors,
    onClose: () -> Unit,
    onSelectDevice: () -> Unit,
    onSelectRemoteMode: (Boolean) -> Unit,
    onDisconnect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val leftInteraction = remember { MutableInteractionSource() }
    val rightInteraction = remember { MutableInteractionSource() }
    val isLeftPressed by leftInteraction.collectIsPressedAsState()
    val isRightPressed by rightInteraction.collectIsPressedAsState()

    val leftInnerCorner by
        animateDpAsState(
            targetValue = if (isLeftPressed) 20.dp else 4.dp,
            animationSpec = tween(180),
            label = "headerLeftInner",
        )
    val rightInnerCorner by
        animateDpAsState(
            targetValue = if (menuExpanded || isRightPressed) 24.dp else 4.dp,
            animationSpec = tween(180),
            label = "headerRightInner",
        )
    val chevronRotation by
        animateFloatAsState(
            targetValue = if (menuExpanded) 180f else 0f,
            animationSpec = tween(180),
            label = "headerChevronRot",
        )

    Box(
        modifier = Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp),
    ) {
        // Left circular close button
        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.CenterStart),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = themeColors.secondaryButtonContainerColor,
                    contentColor = themeColors.secondaryButtonContentColor,
                ),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_x),
                contentDescription = stringResource(Res.string.close),
            )
        }

        // Centered split accent pill
        Box(modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onSelectDevice,
                    interactionSource = leftInteraction,
                    shape =
                        RoundedCornerShape(
                            topStart = 24.dp,
                            bottomStart = 24.dp,
                            topEnd = leftInnerCorner,
                            bottomEnd = leftInnerCorner,
                        ),
                    color = themeColors.accentColor,
                    modifier = Modifier.weight(1f, fill = false).height(40.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(deviceIconRes),
                            contentDescription = null,
                            tint = themeColors.onAccentColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text =
                                deviceName.ifBlank {
                                    stringResource(Res.string.cast_select_device)
                                },
                            color = themeColors.onAccentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(2.5.dp))

                Surface(
                    onClick = { menuExpanded = !menuExpanded },
                    interactionSource = rightInteraction,
                    shape =
                        RoundedCornerShape(
                            topStart = rightInnerCorner,
                            bottomStart = rightInnerCorner,
                            topEnd = 24.dp,
                            bottomEnd = 24.dp,
                        ),
                    color = themeColors.accentColor,
                    modifier = Modifier.width(44.dp).height(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_chevron_down),
                            contentDescription = stringResource(Res.string.cast_device_menu),
                            tint = themeColors.onAccentColor,
                            modifier =
                                Modifier.size(18.dp).graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                }
            }
        }

        // Centered dropdown anchor matching CastExpandedPlayerHeader
        Box(
            modifier = Modifier.align(Alignment.Center).width(HEADER_MENU_WIDTH).height(40.dp),
        ) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.width(HEADER_MENU_WIDTH),
                shape = RoundedCornerShape(16.dp),
                containerColor = themeColors.colorScheme.surfaceContainerHigh,
                offset = DpOffset(0.dp, 6.dp),
            ) {
                if (supportsRemoteNav) {
                    DesktopCastModeSegmentedSelector(
                        isRemoteMode = isRemoteMode,
                        accentColor = themeColors.accentColor,
                        onAccentColor = themeColors.onAccentColor,
                        unselectedContainer = themeColors.colorScheme.surfaceContainerHighest,
                        unselectedContent = themeColors.colorScheme.onSurfaceVariant,
                        onSelectRemoteMode = { remote ->
                            menuExpanded = false
                            onSelectRemoteMode(remote)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = themeColors.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                }

                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.cast_select_device)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_devices),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSelectDevice()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.cast_disconnect)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(Res.drawable.ic_monitor_off),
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

        // Right circular Settings button
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.align(Alignment.CenterEnd),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = themeColors.secondaryButtonContainerColor,
                    contentColor = themeColors.secondaryButtonContentColor,
                ),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_settings),
                contentDescription = stringResource(Res.string.cast_settings),
            )
        }
    }
}

@Composable
private fun DesktopCastModeSegmentedSelector(
    isRemoteMode: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    unselectedContainer: Color,
    unselectedContent: Color,
    onSelectRemoteMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerEndRadius by
        animateDpAsState(
            targetValue = if (!isRemoteMode) 50.dp else 6.dp,
            animationSpec = tween(200),
            label = "desktopPlayerModeEndRadius",
        )
    val remoteStartRadius by
        animateDpAsState(
            targetValue = if (isRemoteMode) 50.dp else 6.dp,
            animationSpec = tween(200),
            label = "desktopRemoteModeStartRadius",
        )

    Row(
        modifier = modifier.widthIn(min = 224.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = { onSelectRemoteMode(false) },
            shape =
                RoundedCornerShape(
                    topStart = 50.dp,
                    bottomStart = 50.dp,
                    topEnd = playerEndRadius,
                    bottomEnd = playerEndRadius,
                ),
            color = if (!isRemoteMode) accentColor else unselectedContainer,
            contentColor = if (!isRemoteMode) onAccentColor else unselectedContent,
            modifier = Modifier.weight(1f).height(40.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_play),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(Res.string.cast_mode_media),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (!isRemoteMode) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            onClick = { onSelectRemoteMode(true) },
            shape =
                RoundedCornerShape(
                    topStart = remoteStartRadius,
                    bottomStart = remoteStartRadius,
                    topEnd = 50.dp,
                    bottomEnd = 50.dp,
                ),
            color = if (isRemoteMode) accentColor else unselectedContainer,
            contentColor = if (isRemoteMode) onAccentColor else unselectedContent,
            modifier = Modifier.weight(1f).height(40.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_remote),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(Res.string.cast_mode_remote),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isRemoteMode) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DesktopCastScrubbingTimeline(
    positionMs: Long,
    durationMs: Long,
    chapters: List<PlayerChapterInfo>,
    isBuffering: Boolean,
    isItemLoaded: Boolean,
    enabled: Boolean,
    themeColors: PlayerThemeColors,
    onScrubbingChanged: (Boolean, Long) -> Unit,
    onSeekFraction: (Float) -> Unit,
) {
    val safeDuration = durationMs.coerceAtLeast(0L)
    val safePos = positionMs.coerceIn(0L, safeDuration.coerceAtLeast(1L))
    val remainingMs = if (safeDuration > 0L) (safeDuration - safePos).coerceAtLeast(0L) else 0L
    val endsAtText =
        if (safeDuration > 0L) {
            val endTime = LocalTime.now().plusNanos(remainingMs * 1_000_000L)
            stringResource(Res.string.cast_ends_at, endTime.format(END_TIME_FORMATTER))
        } else {
            null
        }

    val pillBg = themeColors.subtleContainerColor
    val pillText = themeColors.colorScheme.onSurfaceVariant
    val pillBorder = BorderStroke(1.dp, themeColors.colorScheme.outlineVariant.copy(alpha = 0.35f))

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Box(modifier = Modifier.fillMaxWidth().alpha(if (isItemLoaded) 1f else 0f)) {
            Box(
                modifier =
                    Modifier.align(Alignment.CenterStart)
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(pillBorder, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = formatDurationMs(safePos),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = pillText,
                    )
                    Box(
                        modifier =
                            Modifier.size(4.dp)
                                .clip(CircleShape)
                                .background(pillText.copy(alpha = 0.6f)),
                    )
                    Text(
                        text = if (safeDuration > 0L) formatDurationMs(safeDuration) else "--:--",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = pillText.copy(alpha = 0.85f),
                    )
                }
            }

            endsAtText?.let { text ->
                Box(
                    modifier =
                        Modifier.align(Alignment.CenterEnd)
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(pillBorder, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = pillText.copy(alpha = 0.85f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val progressFraction =
            if (safeDuration > 0L) (safePos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            else 0f

        DesktopVideoSeekBar(
            progress = progressFraction,
            onSeek = onSeekFraction,
            durationMs = safeDuration,
            chapters = chapters,
            onScrubbingChanged = { scrubbing, posMs, _ -> onScrubbingChanged(scrubbing, posMs) },
            isBuffering = isBuffering,
            enabled = enabled,
            inactiveTrackColor = themeColors.subtleContainerColor,
            activeTrackColor = themeColors.accentColor,
            thumbColor = themeColors.accentColor,
            trackHeight = 16.dp,
            highlightTrackHeight = 16.dp,
            thumbWidth = 4.dp,
            highlightThumbWidth = 2.dp,
            thumbHeight = 44.dp,
            highlightThumbHeight = 44.dp,
            canvasHeight = 48.dp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DesktopCastPlaybackButtons(
    isPlaying: Boolean,
    fileLoaded: Boolean,
    themeColors: PlayerThemeColors,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val backInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }
    val playPauseInteraction = remember { MutableInteractionSource() }
    val isBackPressed by backInteraction.collectIsPressedAsState()
    val isNextPressed by nextInteraction.collectIsPressedAsState()
    val isPlayPausePressed by playPauseInteraction.collectIsPressedAsState()

    val playPauseWeight by
        animateFloatAsState(
            targetValue =
                when {
                    isPlayPausePressed -> 1.7f
                    isBackPressed || isNextPressed -> 1.1f
                    else -> 1.3f
                },
            animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
            label = "desktopCastPlayWeight",
        )
    val backWeight by
        animateFloatAsState(
            targetValue =
                when {
                    isBackPressed -> 0.65f
                    isPlayPausePressed -> 0.25f
                    else -> 0.45f
                },
            animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
            label = "desktopCastBackWeight",
        )
    val nextWeight by
        animateFloatAsState(
            targetValue =
                when {
                    isNextPressed -> 0.65f
                    isPlayPausePressed -> 0.25f
                    else -> 0.45f
                },
            animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
            label = "desktopCastNextWeight",
        )

    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
    ) {
        FilledIconButton(
            onClick = onPrevious,
            enabled = fileLoaded,
            shape = CircleShape,
            interactionSource = backInteraction,
            colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = themeColors.secondaryButtonContainerColor,
                    contentColor = themeColors.secondaryButtonContentColor,
                ),
            modifier = Modifier.height(68.dp).weight(backWeight),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_skip_back),
                contentDescription = stringResource(Res.string.player_previous),
                modifier = Modifier.size(30.dp),
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        FilledIconButton(
            onClick = onPlayPause,
            enabled = fileLoaded,
            shape = CircleShape,
            interactionSource = playPauseInteraction,
            colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = themeColors.playButtonContainerColor,
                    contentColor = themeColors.playButtonContentColor,
                ),
            modifier = Modifier.height(68.dp).weight(playPauseWeight),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painter =
                        painterResource(
                            if (isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play,
                        ),
                    contentDescription =
                        stringResource(
                            if (isPlaying) Res.string.player_pause else Res.string.player_play,
                        ),
                    modifier = Modifier.size(30.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text =
                        stringResource(
                            if (isPlaying) Res.string.player_pause else Res.string.player_play,
                        ),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        FilledIconButton(
            onClick = onNext,
            enabled = fileLoaded,
            shape = CircleShape,
            interactionSource = nextInteraction,
            colors =
                IconButtonDefaults.filledIconButtonColors(
                    containerColor = themeColors.secondaryButtonContainerColor,
                    contentColor = themeColors.secondaryButtonContentColor,
                ),
            modifier = Modifier.height(68.dp).weight(nextWeight),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_skip_forward),
                contentDescription = stringResource(Res.string.player_next),
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun DesktopCastTrackVolumeControls(
    hasChapters: Boolean,
    hasAudio: Boolean,
    hasSubtitles: Boolean,
    volumePercent: Int,
    isMuted: Boolean,
    enabled: Boolean,
    themeColors: PlayerThemeColors,
    onClickChapters: () -> Unit,
    onClickAudio: () -> Unit,
    onClickSubtitles: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
) {
    val chaptersInteraction = remember { MutableInteractionSource() }
    val audioInteraction = remember { MutableInteractionSource() }
    val subtitlesInteraction = remember { MutableInteractionSource() }
    val isChaptersPressed by chaptersInteraction.collectIsPressedAsState()
    val isAudioPressed by audioInteraction.collectIsPressedAsState()
    val isSubtitlePressed by subtitlesInteraction.collectIsPressedAsState()

    val chaptersInner by
        animateDpAsState(if (isChaptersPressed) 50.dp else 3.dp, tween(200), label = "chCorner")
    val audioCorner by
        animateDpAsState(if (isAudioPressed) 50.dp else 3.dp, tween(200), label = "auCorner")
    val subInner by
        animateDpAsState(if (isSubtitlePressed) 50.dp else 3.dp, tween(200), label = "subCorner")

    val buttonColors =
        IconButtonDefaults.filledIconButtonColors(
            containerColor = themeColors.accentColor,
            contentColor = themeColors.onAccentColor,
            disabledContainerColor = themeColors.accentColor.copy(alpha = 0.15f),
            disabledContentColor = themeColors.colorScheme.onSurface.copy(alpha = 0.38f),
        )

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(
                onClick = onClickChapters,
                enabled = hasChapters,
                interactionSource = chaptersInteraction,
                shape =
                    RoundedCornerShape(
                        topStart = 50.dp,
                        bottomStart = 50.dp,
                        topEnd = chaptersInner,
                        bottomEnd = chaptersInner,
                    ),
                colors = buttonColors,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_chapters),
                    contentDescription = stringResource(Res.string.cast_chapters),
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(2.5.dp))
            FilledIconButton(
                onClick = onClickAudio,
                enabled = hasAudio,
                interactionSource = audioInteraction,
                shape = RoundedCornerShape(audioCorner),
                colors = buttonColors,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_audio),
                    contentDescription = stringResource(Res.string.cast_audio_tracks),
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(2.5.dp))
            FilledIconButton(
                onClick = onClickSubtitles,
                enabled = hasSubtitles,
                interactionSource = subtitlesInteraction,
                shape =
                    RoundedCornerShape(
                        topStart = subInner,
                        bottomStart = subInner,
                        topEnd = 50.dp,
                        bottomEnd = 50.dp,
                    ),
                colors = buttonColors,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_closed_caption),
                    contentDescription = stringResource(Res.string.cast_subtitle_tracks),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        DesktopVolumeSlider(
            volume = (volumePercent / 100f).coerceIn(0f, 1f),
            onValueChange = { onVolumeChange((it * 100f).toInt().coerceIn(0, 100)) },
            enabled = enabled,
            isMuted = isMuted,
            accentColor = themeColors.accentColor,
            onAccentColor = themeColors.onAccentColor,
            inactiveTrackColor = themeColors.subtleContainerColor,
            inactiveIconColor = themeColors.colorScheme.onSurfaceVariant,
            onToggleMute = onToggleMute,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Pure Compose Multiplatform sculpted 5-piece circular annular-sector D-pad with C1-tangent outer
 * and inner corner fillets computed entirely in Kotlin math (zero `android.graphics.Matrix`).
 */
@Composable
fun DesktopRemoteDpad(
    dpadSize: Dp,
    accentColor: Color,
    onAccentColor: Color,
    wedgeColor: Color,
    pressedColor: Color,
    onSendCommand: (FindroidRemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
    borderColor: Color = Color.White.copy(alpha = 0.08f),
) {
    var pressed by remember { mutableStateOf<DesktopDpadDirection?>(null) }
    val centerInteraction = remember { MutableInteractionSource() }
    val isCenterPressed by centerInteraction.collectIsPressedAsState()
    val centerScale by
        animateFloatAsState(
            targetValue = if (isCenterPressed) 0.90f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "desktopDpadCenterScale",
        )
    val centerDiameter = dpadSize * CENTER_BUTTON_DIAMETER_RATIO

    val animatedColors =
        DesktopDpadDirection.entries.associateWith { dir ->
            animateColorAsState(
                    targetValue = if (pressed == dir) pressedColor else wedgeColor,
                    animationSpec = tween(150),
                    label = "dpadColor_${dir.name}",
                )
                .value
        }
    val animatedScales =
        DesktopDpadDirection.entries.associateWith { dir ->
            animateFloatAsState(
                    targetValue = if (pressed == dir) 0.96f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "dpadScale_${dir.name}",
                )
                .value
        }

    Box(modifier = modifier.size(dpadSize), contentAlignment = Alignment.Center) {
        Canvas(
            modifier =
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx, dy)
                            val outerR = minOf(cx, cy)
                            val innerR = outerR * INNER_RADIUS_RATIO
                            if (dist in innerR..outerR) {
                                val deg = atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI
                                val dir =
                                    when {
                                        deg in -135.0..-45.0 -> DesktopDpadDirection.UP
                                        deg in -45.0..45.0 -> DesktopDpadDirection.RIGHT
                                        deg in 45.0..135.0 -> DesktopDpadDirection.DOWN
                                        else -> DesktopDpadDirection.LEFT
                                    }
                                pressed = dir
                                val released = tryAwaitRelease()
                                pressed = null
                                if (released) onSendCommand(dir.command)
                            }
                        },
                    )
                },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = minOf(size.width, size.height) / 2f
            val innerR = outerR * INNER_RADIUS_RATIO
            val halfGap = outerR * HALF_GAP_RATIO
            val outerCorner = outerR * OUTER_CORNER_RATIO
            val innerCorner = outerR * INNER_CORNER_RATIO
            val strokePx = 1.dp.toPx()

            for (dir in DesktopDpadDirection.entries) {
                val path =
                    buildFilletedAnnularSectorPath(
                        center = center,
                        outerR = outerR,
                        innerR = innerR,
                        halfGapPx = halfGap,
                        outerCornerR = outerCorner,
                        innerCornerR = innerCorner,
                        rotationRad = dir.rotationRad,
                    )
                scale(scale = animatedScales[dir] ?: 1f, pivot = center) {
                    drawPath(path = path, color = animatedColors[dir] ?: wedgeColor)
                    drawPath(path = path, color = borderColor, style = Stroke(width = strokePx))
                }
            }
        }

        Surface(
            onClick = { onSendCommand(FindroidRemoteCommand.SELECT) },
            interactionSource = centerInteraction,
            shape = CircleShape,
            color = accentColor,
            contentColor = onAccentColor,
            shadowElevation = 4.dp,
            modifier =
                Modifier.size(centerDiameter).graphicsLayer {
                    scaleX = centerScale
                    scaleY = centerScale
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(Res.string.cast_dpad_ok),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Pure Kotlin C1-tangent rounded annular-sector path generator (identical geometry to Android's
 * `CastRemoteControlView.buildAnnularSectorPath`, rotated mathematically without `Matrix`).
 */
private fun buildFilletedAnnularSectorPath(
    center: Offset,
    outerR: Float,
    innerR: Float,
    halfGapPx: Float,
    outerCornerR: Float,
    innerCornerR: Float,
    rotationRad: Double,
): Path {
    val ringThickness = (outerR - innerR).coerceAtLeast(4f)
    val ro = outerCornerR.coerceIn(1f, ringThickness * 0.42f)
    val ri = innerCornerR.coerceIn(1f, ringThickness * 0.42f)

    val thetaCo = PI / 4.0 - asin(((halfGapPx + ro) / (outerR - ro)).coerceIn(0f, 0.7f).toDouble())
    val thetaCi = PI / 4.0 - asin(((halfGapPx + ri) / (innerR + ri)).coerceIn(0f, 0.7f).toDouble())

    val outerCenterDist = outerR - ro
    val obCx = outerCenterDist * cos(thetaCo)
    val obCy = outerCenterDist * sin(thetaCo)
    val innerCenterDist = innerR + ri
    val ibCx = innerCenterDist * cos(thetaCi)
    val ibCy = innerCenterDist * sin(thetaCi)

    val cosR = cos(rotationRad)
    val sinR = sin(rotationRad)
    val path = Path()
    var moved = false

    fun emitArc(
        cx: Double,
        cy: Double,
        radius: Double,
        startRad: Double,
        sweepRad: Double,
        steps: Int,
    ) {
        for (i in 0..steps) {
            val a = startRad + sweepRad * (i.toDouble() / steps)
            val lx = cx + radius * cos(a)
            val ly = cy + radius * sin(a)
            val px = (center.x + lx * cosR - ly * sinR).toFloat()
            val py = (center.y + lx * sinR + ly * cosR).toFloat()
            if (!moved) {
                path.moveTo(px, py)
                moved = true
            } else {
                path.lineTo(px, py)
            }
        }
    }

    // 1. Outer arc
    emitArc(0.0, 0.0, outerR.toDouble(), -thetaCo, 2.0 * thetaCo, 20)
    // 2. Bottom-outer C1 fillet
    emitArc(obCx, obCy, ro.toDouble(), thetaCo, (3.0 * PI / 4.0) - thetaCo, 8)
    // 3. Bottom-inner C1 fillet
    emitArc(ibCx, ibCy, ri.toDouble(), 3.0 * PI / 4.0, (PI / 4.0) + thetaCi, 8)
    // 4. Inner arc (clockwise back to top)
    emitArc(0.0, 0.0, innerR.toDouble(), thetaCi, -2.0 * thetaCi, 16)
    // 5. Top-inner C1 fillet
    emitArc(ibCx, -ibCy, ri.toDouble(), PI - thetaCi, (PI / 4.0) + thetaCi, 8)
    // 6. Top-outer C1 fillet
    emitArc(obCx, -obCy, ro.toDouble(), 5.0 * PI / 4.0, (3.0 * PI / 4.0) - thetaCo, 8)

    path.close()
    return path
}

@Composable
private fun DesktopRemoteNavBar(
    supportedCommands: Set<FindroidRemoteCommand>,
    supportsRemoteNav: Boolean,
    containerColor: Color,
    contentColor: Color,
    onSendCommand: (FindroidRemoteCommand) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        ConnectedRemoteNavButton(
            icon = Res.drawable.ic_settings,
            contentDescription = stringResource(Res.string.cast_remote_settings),
            enabled = FindroidRemoteCommand.GO_TO_SETTINGS in supportedCommands,
            isLeading = true,
            isTrailing = false,
            containerColor = containerColor,
            contentColor = contentColor,
            onClick = { onSendCommand(FindroidRemoteCommand.GO_TO_SETTINGS) },
        )
        Spacer(modifier = Modifier.width(3.dp))
        ConnectedRemoteNavButton(
            icon = Res.drawable.ic_home,
            contentDescription = stringResource(Res.string.cast_remote_home),
            enabled = FindroidRemoteCommand.GO_HOME in supportedCommands,
            isLeading = false,
            isTrailing = false,
            containerColor = containerColor,
            contentColor = contentColor,
            onClick = { onSendCommand(FindroidRemoteCommand.GO_HOME) },
        )
        Spacer(modifier = Modifier.width(3.dp))
        ConnectedRemoteNavButton(
            icon = Res.drawable.ic_arrow_left,
            contentDescription = stringResource(Res.string.cast_remote_back),
            enabled = supportsRemoteNav || FindroidRemoteCommand.BACK in supportedCommands,
            isLeading = false,
            isTrailing = true,
            containerColor = containerColor,
            contentColor = contentColor,
            onClick = { onSendCommand(FindroidRemoteCommand.BACK) },
        )
    }
}

@Composable
private fun ConnectedRemoteNavButton(
    icon: DrawableResource,
    contentDescription: String,
    enabled: Boolean,
    isLeading: Boolean,
    isTrailing: Boolean,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val innerCorner by
        animateDpAsState(
            targetValue = if (isPressed) 28.dp else 8.dp,
            animationSpec = tween(180),
            label = "remoteNavCorner",
        )
    val startR = if (isLeading) 28.dp else innerCorner
    val endR = if (isTrailing) 28.dp else innerCorner

    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape =
            RoundedCornerShape(
                topStart = startR,
                bottomStart = startR,
                topEnd = endR,
                bottomEnd = endR,
            ),
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.25f),
        contentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        modifier = Modifier.width(80.dp).height(56.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val h = totalSeconds / 3600L
    val m = (totalSeconds % 3600L) / 60L
    val s = totalSeconds % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun previewRemoteDevice(): RemoteDevice =
    RemoteDevice(
        id = "tv-1",
        name = "Living Room TV",
        clientName = "Findroid TV",
        supportedCommands =
            setOf(
                FindroidRemoteCommand.MOVE_UP,
                FindroidRemoteCommand.MOVE_DOWN,
                FindroidRemoteCommand.MOVE_LEFT,
                FindroidRemoteCommand.MOVE_RIGHT,
                FindroidRemoteCommand.SELECT,
                FindroidRemoteCommand.BACK,
                FindroidRemoteCommand.GO_HOME,
                FindroidRemoteCommand.GO_TO_SETTINGS,
                FindroidRemoteCommand.SET_VOLUME,
            ),
        isConnected = true,
    )

private fun previewEpisodeMedia(): RemoteMediaSummary =
    RemoteMediaSummary(
        itemId = Uuid.random(),
        title = "Pilot",
        seriesName = "Breaking Bad",
        episodeInfo = "S01E01",
        itemKind = FindroidItemKind.EPISODE,
        aspectRatio = 16f / 9f,
        durationMs = 3_480_000L,
        chapters =
            listOf(
                PlayerChapterInfo("Intro", 0L),
                PlayerChapterInfo("Act I", 420_000L),
                PlayerChapterInfo("Act II", 1_800_000L),
            ),
        audioTracks = listOf(PlayerTrackInfo(0, "English (5.1)", "eng", isSelected = true)),
        subtitleTracks = listOf(PlayerTrackInfo(1, "English (SRT)", "eng", isSelected = false)),
    )

@Preview
@Composable
private fun DesktopCastMiniPlayerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(16.dp)) {
            DesktopCastMiniPlayer(
                state =
                    RemotePlaybackState(
                        connectedDevice = previewRemoteDevice(),
                        currentMedia = previewEpisodeMedia(),
                        isPlaying = true,
                        positionMs = 1_400_000L,
                        durationMs = 3_480_000L,
                    ),
                onTogglePlayPause = {},
                onExpand = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopCastMiniPlayerIdlePreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(16.dp)) {
            DesktopCastMiniPlayer(
                state = RemotePlaybackState(connectedDevice = previewRemoteDevice()),
                onTogglePlayPause = {},
                onExpand = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopRemoteSidePanelMediaPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopCastExpandedSidePanel(
            state =
                RemotePlaybackState(
                    connectedDevice = previewRemoteDevice(),
                    currentMedia = previewEpisodeMedia(),
                    isPlaying = true,
                    positionMs = 1_200_000L,
                    durationMs = 3_480_000L,
                    isRemoteControlMode = false,
                    isExpandedPanelOpen = true,
                    volumeLevel = 72,
                ),
            onClose = {},
            onDisconnect = {},
            onPlayPause = {},
            onStop = {},
            onPrevious = {},
            onNext = {},
            onSeekTo = {},
            onVolumeChange = {},
            onToggleMute = {},
            onSelectAudio = {},
            onSelectSubtitle = {},
            onSetRemoteMode = {},
            onSendCommand = {},
            modifier = Modifier.height(780.dp),
        )
    }
}

@Preview
@Composable
private fun DesktopRemoteSidePanelDpadPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopCastExpandedSidePanel(
            state =
                RemotePlaybackState(
                    connectedDevice = previewRemoteDevice(),
                    isRemoteControlMode = true,
                    isExpandedPanelOpen = true,
                    volumeLevel = 65,
                ),
            onClose = {},
            onDisconnect = {},
            onPlayPause = {},
            onStop = {},
            onPrevious = {},
            onNext = {},
            onSeekTo = {},
            onVolumeChange = {},
            onToggleMute = {},
            onSelectAudio = {},
            onSelectSubtitle = {},
            onSetRemoteMode = {},
            onSendCommand = {},
            modifier = Modifier.height(760.dp),
        )
    }
}

@Preview
@Composable
private fun DesktopRemoteDeviceDialogPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopRemoteDeviceDialog(
            state =
                RemotePlaybackState(
                    availableDevices = listOf(previewRemoteDevice()),
                    connectedDevice = previewRemoteDevice(),
                ),
            onConnect = {},
            onDisconnect = {},
            onDismiss = {},
        )
    }
}

/** Floating toast banner shown when a Jellyfin `DisplayMessage` remote command arrives. */
@Composable
fun DesktopRemoteMessageBanner(
    header: String?,
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 8.dp,
        modifier = modifier.widthIn(min = 280.dp, max = 480.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_devices),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text =
                        header?.takeIf { it.isNotBlank() }
                            ?: stringResource(Res.string.remote_message_default_header),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (text.isNotBlank()) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    painter = painterResource(Res.drawable.ic_x),
                    contentDescription = stringResource(Res.string.close),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopRemoteMessageBannerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(24.dp)) {
            DesktopRemoteMessageBanner(
                header = "Jellyfin Server",
                text = "Scheduled maintenance in 10 minutes.",
                onDismiss = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopRemoteDeviceSidePanelEmptyPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(380.dp, 560.dp).padding(12.dp)) {
            DesktopRemoteDeviceSidePanel(
                state = RemotePlaybackState(),
                onConnect = {},
                onDisconnect = {},
                onClose = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopRemoteDeviceSidePanelConnectedPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(380.dp, 560.dp).padding(12.dp)) {
            val device =
                RemoteDevice(
                    id = "tv-1",
                    name = "Living Room TV",
                    clientName = "Findroid Android TV",
                    subtitle = "Findroid Android TV",
                    kind = RemoteDeviceKind.JELLYFIN_SESSION,
                    isConnected = true,
                )
            DesktopRemoteDeviceSidePanel(
                state =
                    RemotePlaybackState(
                        connectedDevice = device,
                        availableDevices =
                            listOf(
                                device,
                                RemoteDevice(
                                    id = "web-1",
                                    name = "Bedroom Chrome",
                                    clientName = "Jellyfin Web",
                                    subtitle = "Jellyfin Web",
                                    kind = RemoteDeviceKind.JELLYFIN_SESSION,
                                    isConnected = false,
                                ),
                            ),
                    ),
                onConnect = {},
                onDisconnect = {},
                onClose = {},
            )
        }
    }
}

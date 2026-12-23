package dev.jdtech.jellyfin.desktop.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.cast_audio_tracks
import dev.jdtech.jellyfin.desktop.resources.cast_chapters
import dev.jdtech.jellyfin.desktop.resources.cast_connected
import dev.jdtech.jellyfin.desktop.resources.cast_disconnect
import dev.jdtech.jellyfin.desktop.resources.cast_dpad_ok
import dev.jdtech.jellyfin.desktop.resources.cast_expand
import dev.jdtech.jellyfin.desktop.resources.cast_mode_media
import dev.jdtech.jellyfin.desktop.resources.cast_mode_remote
import dev.jdtech.jellyfin.desktop.resources.cast_no_devices
import dev.jdtech.jellyfin.desktop.resources.cast_remote_back
import dev.jdtech.jellyfin.desktop.resources.cast_remote_hint
import dev.jdtech.jellyfin.desktop.resources.cast_remote_home
import dev.jdtech.jellyfin.desktop.resources.cast_remote_settings
import dev.jdtech.jellyfin.desktop.resources.cast_stop
import dev.jdtech.jellyfin.desktop.resources.cast_subtitle_tracks
import dev.jdtech.jellyfin.desktop.resources.cast_subtitles_off
import dev.jdtech.jellyfin.desktop.resources.cast_volume
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_audio
import dev.jdtech.jellyfin.desktop.resources.ic_chapters
import dev.jdtech.jellyfin.desktop.resources.ic_closed_caption
import dev.jdtech.jellyfin.desktop.resources.ic_devices
import dev.jdtech.jellyfin.desktop.resources.ic_home
import dev.jdtech.jellyfin.desktop.resources.ic_jellyfin
import dev.jdtech.jellyfin.desktop.resources.ic_pause
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_remote
import dev.jdtech.jellyfin.desktop.resources.ic_settings
import dev.jdtech.jellyfin.desktop.resources.ic_skip_back
import dev.jdtech.jellyfin.desktop.resources.ic_skip_forward
import dev.jdtech.jellyfin.desktop.resources.ic_stop
import dev.jdtech.jellyfin.desktop.resources.ic_volume_100
import dev.jdtech.jellyfin.desktop.resources.ic_volume_off
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.player_pause
import dev.jdtech.jellyfin.desktop.resources.player_play
import dev.jdtech.jellyfin.desktop.resources.remote_devices
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.player.core.controller.RemoteDevice
import dev.jdtech.jellyfin.player.core.controller.RemotePlaybackState
import dev.jdtech.jellyfin.utils.rememberPlayerThemeColors
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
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
 * Floating `420.dp × 72.dp` pill miniplayer displayed ONLY when a remote device session is active.
 */
@Composable
fun DesktopCastMiniPlayer(
    state: RemotePlaybackState,
    onTogglePlayPause: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val device = state.connectedDevice ?: return
    val themeColors = rememberPlayerThemeColors(null)
    val progress =
        if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
        else 0f

    MaterialTheme(colorScheme = themeColors.colorScheme) {
        Surface(
            onClick = onExpand,
            shape = CircleShape,
            color = themeColors.containerColor,
            border = BorderStroke(1.dp, themeColors.colorScheme.outlineVariant.copy(alpha = 0.25f)),
            shadowElevation = 10.dp,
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = media.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text =
                                    listOfNotNull(media.subtitle, device.name).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
                    } else {
                        Icon(
                            painter = painterResource(Res.drawable.ic_jellyfin),
                            contentDescription = stringResource(Res.string.cast_expand),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(Res.string.cast_connected),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Right-anchored `400.dp` remote sidepanel replicating Android `CastExpandedPlayer`: Media controls
 * plus a pure-Compose 5-piece annular-sector D-pad supporting mouse clicks and keyboard Arrow/WASD.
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
) {
    val device = state.connectedDevice ?: return
    val themeColors = rememberPlayerThemeColors(null)
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showChaptersDialog by remember { mutableStateOf(false) }

    MaterialTheme(colorScheme = themeColors.colorScheme) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp),
            color = themeColors.containerColor,
            shadowElevation = 8.dp,
            modifier = modifier.width(400.dp).fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text =
                                device.clientName.ifBlank {
                                    stringResource(Res.string.cast_connected)
                                },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.supportsRemoteNav) {
                            IconButton(
                                onClick = { onSetRemoteMode(!state.isRemoteControlMode) },
                                colors =
                                    if (state.isRemoteControlMode)
                                        IconButtonDefaults.iconButtonColors(
                                            containerColor =
                                                MaterialTheme.colorScheme.primaryContainer,
                                        )
                                    else IconButtonDefaults.iconButtonColors(),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_remote),
                                    contentDescription =
                                        stringResource(
                                            if (state.isRemoteControlMode)
                                                Res.string.cast_mode_media
                                            else Res.string.cast_mode_remote,
                                        ),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        IconButton(onClick = onDisconnect) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_stop),
                                contentDescription = stringResource(Res.string.cast_disconnect),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = onClose) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_x),
                                contentDescription = stringResource(Res.string.cancel),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (state.isRemoteControlMode && state.supportsRemoteNav) {
                    Spacer(modifier = Modifier.weight(0.5f))
                    DesktopRemoteDpad(
                        dpadSize = 248.dp,
                        accentColor = themeColors.accentColor,
                        onAccentColor = themeColors.onAccentColor,
                        wedgeColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        pressedColor = MaterialTheme.colorScheme.secondaryContainer,
                        onSendCommand = onSendCommand,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RemoteNavButton(
                            icon = Res.drawable.ic_settings,
                            contentDescription = stringResource(Res.string.cast_remote_settings),
                            onClick = { onSendCommand(FindroidRemoteCommand.GO_TO_SETTINGS) },
                        )
                        RemoteNavButton(
                            icon = Res.drawable.ic_home,
                            contentDescription = stringResource(Res.string.cast_remote_home),
                            onClick = { onSendCommand(FindroidRemoteCommand.GO_HOME) },
                        )
                        RemoteNavButton(
                            icon = Res.drawable.ic_arrow_left,
                            contentDescription = stringResource(Res.string.cast_remote_back),
                            onClick = { onSendCommand(FindroidRemoteCommand.BACK) },
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(Res.string.cast_remote_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.weight(0.5f))
                } else {
                    val media = state.currentMedia
                    if (media != null) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                        ) {
                            media.backdropUrl?.let { url ->
                                AsyncImage(
                                    model = url,
                                    contentDescription = media.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = media.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        media.subtitle?.let { sub ->
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Slider(
                            value = state.positionMs.toFloat(),
                            onValueChange = { onSeekTo(it.toLong()) },
                            valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                formatDurationMs(state.positionMs),
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                formatDurationMs(state.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = stringResource(Res.string.cast_connected),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                // Shared bottom transport + volume deck
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(0.3f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(onClick = onPrevious, modifier = Modifier.size(44.dp)) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_skip_back),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onPlayPause,
                        colors =
                            IconButtonDefaults.iconButtonColors(
                                containerColor = themeColors.playButtonContainerColor,
                                contentColor = themeColors.playButtonContentColor,
                            ),
                        modifier = Modifier.size(56.dp),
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
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    FilledTonalIconButton(onClick = onNext, modifier = Modifier.size(44.dp)) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_skip_forward),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    FilledTonalIconButton(onClick = onStop, modifier = Modifier.size(40.dp)) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_stop),
                            contentDescription = stringResource(Res.string.cast_stop),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(onClick = onToggleMute, modifier = Modifier.size(34.dp)) {
                        Icon(
                            painter =
                                painterResource(
                                    if (state.isMuted) Res.drawable.ic_volume_off
                                    else Res.drawable.ic_volume_100,
                                ),
                            contentDescription = stringResource(Res.string.cast_volume),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Slider(
                        value = state.volumeLevel.toFloat(),
                        onValueChange = { onVolumeChange(it.toInt()) },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.currentMedia?.audioTracks?.isNotEmpty() == true) {
                        IconButton(
                            onClick = { showAudioDialog = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_audio),
                                contentDescription = stringResource(Res.string.cast_audio_tracks),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (state.currentMedia?.subtitleTracks?.isNotEmpty() == true) {
                        IconButton(
                            onClick = { showSubtitleDialog = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_closed_caption),
                                contentDescription =
                                    stringResource(Res.string.cast_subtitle_tracks),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (state.currentMedia?.chapters?.isNotEmpty() == true) {
                        IconButton(
                            onClick = { showChaptersDialog = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_chapters),
                                contentDescription = stringResource(Res.string.cast_chapters),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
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
                            Text(ch.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                formatDurationMs(ch.startPositionMs),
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

/**
 * Pure Compose Multiplatform sculpted 5-piece annular-sector D-pad (zero `android.graphics.Matrix`
 * — points are rotated in Kotlin using `cos`/`sin`).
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
) {
    var pressed by remember { mutableStateOf<DesktopDpadDirection?>(null) }
    val innerRatio = 0.47f
    val centerDiameter = dpadSize * 0.38f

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
                            val innerR = outerR * innerRatio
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
            val innerR = outerR * innerRatio
            val halfGap = outerR * 0.045f

            for (dir in DesktopDpadDirection.entries) {
                val path = buildPureWedgePath(center, outerR, innerR, halfGap, dir.rotationRad)
                drawPath(path = path, color = if (pressed == dir) pressedColor else wedgeColor)
                drawPath(
                    path = path,
                    color = Color.White.copy(alpha = 0.08f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }

        Surface(
            onClick = { onSendCommand(FindroidRemoteCommand.SELECT) },
            shape = CircleShape,
            color = accentColor,
            contentColor = onAccentColor,
            shadowElevation = 4.dp,
            modifier = Modifier.size(centerDiameter),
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

private fun buildPureWedgePath(
    center: Offset,
    outerR: Float,
    innerR: Float,
    halfGap: Float,
    rotationRad: Double,
): Path {
    val outerHalfSpan =
        (PI / 4.0 - asin((halfGap / outerR).coerceIn(0f, 0.7f).toDouble())).coerceAtLeast(0.1)
    val innerHalfSpan =
        (PI / 4.0 - asin((halfGap / innerR).coerceIn(0f, 0.7f).toDouble())).coerceAtLeast(0.1)
    val steps = 20
    val path = Path()
    for (i in 0..steps) {
        val a = rotationRad - outerHalfSpan + (2.0 * outerHalfSpan * i / steps)
        val x = center.x + (outerR * cos(a)).toFloat()
        val y = center.y + (outerR * sin(a)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    for (i in steps downTo 0) {
        val a = rotationRad - innerHalfSpan + (2.0 * innerHalfSpan * i / steps)
        val x = center.x + (innerR * cos(a)).toFloat()
        val y = center.y + (innerR * sin(a)).toFloat()
        path.lineTo(x, y)
    }
    path.close()
    return path
}

@Composable
private fun RemoteNavButton(
    icon: org.jetbrains.compose.resources.DrawableResource,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.width(76.dp).height(52.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                modifier = Modifier.size(22.dp),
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

@Preview
@Composable
private fun DesktopRemoteSidePanelPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopCastExpandedSidePanel(
            state =
                RemotePlaybackState(
                    connectedDevice =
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
                                ),
                            isConnected = true,
                        ),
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
            modifier = Modifier.height(700.dp),
        )
    }
}

package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.formatDurationMs
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_audio
import dev.jdtech.jellyfin.desktop.resources.ic_chapters
import dev.jdtech.jellyfin.desktop.resources.ic_closed_caption
import dev.jdtech.jellyfin.desktop.resources.ic_dialog_boost
import dev.jdtech.jellyfin.desktop.resources.ic_fast_forward
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_pause
import dev.jdtech.jellyfin.desktop.resources.ic_picture_in_picture
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_rewind
import dev.jdtech.jellyfin.desktop.resources.ic_volume_100
import dev.jdtech.jellyfin.desktop.resources.ic_volume_off
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.player_aspect_crop
import dev.jdtech.jellyfin.desktop.resources.player_aspect_fit
import dev.jdtech.jellyfin.desktop.resources.player_aspect_stretch
import dev.jdtech.jellyfin.desktop.resources.player_audio
import dev.jdtech.jellyfin.desktop.resources.player_back_10
import dev.jdtech.jellyfin.desktop.resources.player_chapters
import dev.jdtech.jellyfin.desktop.resources.player_close
import dev.jdtech.jellyfin.desktop.resources.player_dialogue_boost
import dev.jdtech.jellyfin.desktop.resources.player_dialogue_boost_level
import dev.jdtech.jellyfin.desktop.resources.player_dialogue_boost_off
import dev.jdtech.jellyfin.desktop.resources.player_error_title
import dev.jdtech.jellyfin.desktop.resources.player_forward_10
import dev.jdtech.jellyfin.desktop.resources.player_info
import dev.jdtech.jellyfin.desktop.resources.player_info_audio
import dev.jdtech.jellyfin.desktop.resources.player_info_container
import dev.jdtech.jellyfin.desktop.resources.player_info_engine
import dev.jdtech.jellyfin.desktop.resources.player_info_hwdec
import dev.jdtech.jellyfin.desktop.resources.player_info_method
import dev.jdtech.jellyfin.desktop.resources.player_info_video
import dev.jdtech.jellyfin.desktop.resources.player_mute
import dev.jdtech.jellyfin.desktop.resources.player_pause
import dev.jdtech.jellyfin.desktop.resources.player_pip
import dev.jdtech.jellyfin.desktop.resources.player_pip_restore
import dev.jdtech.jellyfin.desktop.resources.player_play
import dev.jdtech.jellyfin.desktop.resources.player_shortcuts_hint
import dev.jdtech.jellyfin.desktop.resources.player_skip_commercial
import dev.jdtech.jellyfin.desktop.resources.player_skip_intro
import dev.jdtech.jellyfin.desktop.resources.player_skip_outro
import dev.jdtech.jellyfin.desktop.resources.player_skip_preview
import dev.jdtech.jellyfin.desktop.resources.player_skip_recap
import dev.jdtech.jellyfin.desktop.resources.player_subtitles
import dev.jdtech.jellyfin.desktop.resources.player_unmute
import dev.jdtech.jellyfin.models.FindroidSegmentType
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import java.awt.Canvas
import java.awt.Color as AwtColor
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private enum class PlayerDrawerTab {
    AUDIO,
    SUBTITLES,
    CHAPTERS,
    INFO,
}

/**
 * Embedded AWT [Canvas] viewport hosting `libmpv` via `--wid`. Re-attaching across the in-window
 * player and the floating Desktop PiP window preserves uninterrupted playback.
 */
@Composable
fun DesktopMpvCanvasHost(
    controller: DesktopMpvPlayerController,
    modifier: Modifier = Modifier,
) {
    val canvas = remember {
        Canvas().apply {
            background = AwtColor.BLACK
            isFocusable = false
        }
    }
    DisposableEffect(controller, canvas) {
        onDispose { controller.detachCanvas(canvas) }
    }
    SwingPanel(
        background = Color.Black,
        factory = { canvas },
        update = { c -> controller.attachCanvas(c) },
        modifier = modifier,
    )
}

/**
 * In-window `libmpv` video player with auto-hiding mouse HUD, chapter scrubber, tracks/chapters/
 * playback-info side drawer, aspect ratio, Dialogue Boost, Skip Intro/Outro, full keyboard
 * shortcuts, and Desktop Picture-in-Picture (`P`).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopInWindowPlayerScreen(
    request: MediaPlaybackRequest,
    controller: DesktopMpvPlayerController,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onClose: () -> Unit,
) {
    val state by controller.state.collectAsState()
    val focusRequester = remember { FocusRequester() }
    var showHud by remember { mutableStateOf(true) }
    var lastPointerMove by remember { mutableStateOf(0L) }
    var activeDrawer by remember { mutableStateOf<PlayerDrawerTab?>(null) }

    LaunchedEffect(request.itemId, request.streamUrl) {
        if (state.currentRequest?.streamUrl != request.streamUrl) {
            controller.load(request)
        }
        focusRequester.requestFocus()
    }

    LaunchedEffect(lastPointerMove, state.isPlaying, activeDrawer) {
        showHud = true
        if (state.isPlaying && activeDrawer == null) {
            delay(3_000L)
            showHud = false
        }
    }

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(Color.Black)
                .focusRequester(focusRequester)
                .focusable()
                .onPointerEvent(PointerEventType.Move) { lastPointerMove++ }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    lastPointerMove++
                    when (event.key) {
                        Key.Spacebar,
                        Key.K -> {
                            controller.togglePlayPause()
                            true
                        }
                        Key.DirectionLeft -> {
                            controller.seekBy(-10_000L)
                            true
                        }
                        Key.DirectionRight -> {
                            controller.seekBy(10_000L)
                            true
                        }
                        Key.J -> {
                            controller.seekBy(-15_000L)
                            true
                        }
                        Key.L -> {
                            controller.seekBy(15_000L)
                            true
                        }
                        Key.DirectionUp -> {
                            controller.setVolume(state.volume + 5)
                            true
                        }
                        Key.DirectionDown -> {
                            controller.setVolume(state.volume - 5)
                            true
                        }
                        Key.M -> {
                            controller.toggleMute()
                            true
                        }
                        Key.F,
                        Key.F11 -> {
                            onToggleFullscreen()
                            true
                        }
                        Key.P -> {
                            onEnterPip()
                            true
                        }
                        Key.A -> {
                            controller.cycleAspectRatioMode()
                            true
                        }
                        Key.C -> {
                            activeDrawer =
                                if (activeDrawer == PlayerDrawerTab.CHAPTERS) null
                                else PlayerDrawerTab.CHAPTERS
                            true
                        }
                        Key.LeftBracket -> {
                            controller.setSpeed(state.speed - 0.25f)
                            true
                        }
                        Key.RightBracket -> {
                            controller.setSpeed(state.speed + 0.25f)
                            true
                        }
                        Key.Escape -> {
                            if (activeDrawer != null) activeDrawer = null else onClose()
                            true
                        }
                        else -> false
                    }
                },
    ) {
        if (!state.isPipActive) {
            DesktopMpvCanvasHost(controller = controller, modifier = Modifier.fillMaxSize())
        }

        if (state.isBuffering || state.status == PlaybackStatus.LOADING) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        if (state.status == PlaybackStatus.ERROR) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.player_error_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = state.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = onClose, shape = CircleShape) {
                        Text(stringResource(Res.string.player_close))
                    }
                }
            }
        }

        // Skip Intro / Outro floating pill
        state.activeSegment?.let { seg ->
            val label =
                when (seg.type) {
                    FindroidSegmentType.INTRO -> stringResource(Res.string.player_skip_intro)
                    FindroidSegmentType.OUTRO -> stringResource(Res.string.player_skip_outro)
                    FindroidSegmentType.RECAP -> stringResource(Res.string.player_skip_recap)
                    FindroidSegmentType.PREVIEW -> stringResource(Res.string.player_skip_preview)
                    else -> stringResource(Res.string.player_skip_commercial)
                }
            Button(
                onClick = { controller.skipActiveSegment() },
                shape = CircleShape,
                modifier =
                    Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 128.dp),
            ) {
                Text(label)
            }
        }

        // Auto-hiding top + bottom HUD
        AnimatedVisibility(
            visible = showHud || !state.isPlaying,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(0.75f), Color.Transparent),
                                ),
                            )
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_arrow_left),
                                contentDescription = stringResource(Res.string.player_close),
                                tint = Color.White,
                            )
                        }
                        Column {
                            Text(
                                text = request.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                            request.subtitle?.let { sub ->
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(0.75f),
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onEnterPip) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_picture_in_picture),
                                contentDescription = stringResource(Res.string.player_pip),
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = {
                                activeDrawer =
                                    if (activeDrawer == PlayerDrawerTab.INFO) null
                                    else PlayerDrawerTab.INFO
                            },
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_info),
                                contentDescription = stringResource(Res.string.player_info),
                                tint = Color.White,
                            )
                        }
                    }
                }

                // Bottom controls deck
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(0.85f)),
                                ),
                            )
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Slider(
                        value = state.positionMs.toFloat(),
                        onValueChange = { controller.seekTo(it.toLong()) },
                        valueRange = 0f..state.durationMs.coerceAtLeast(1L).toFloat(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(onClick = { controller.seekBy(-10_000L) }) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_rewind),
                                    contentDescription = stringResource(Res.string.player_back_10),
                                    tint = Color.White,
                                )
                            }
                            FilledTonalIconButton(onClick = { controller.togglePlayPause() }) {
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
                                )
                            }
                            IconButton(onClick = { controller.seekBy(10_000L) }) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_fast_forward),
                                    contentDescription =
                                        stringResource(Res.string.player_forward_10),
                                    tint = Color.White,
                                )
                            }
                            Text(
                                text =
                                    "${formatDurationMs(state.positionMs)} / ${formatDurationMs(state.durationMs)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(onClick = { controller.toggleMute() }) {
                                Icon(
                                    painter =
                                        painterResource(
                                            if (state.isMuted) Res.drawable.ic_volume_off
                                            else Res.drawable.ic_volume_100,
                                        ),
                                    contentDescription =
                                        stringResource(
                                            if (state.isMuted) Res.string.player_unmute
                                            else Res.string.player_mute,
                                        ),
                                    tint = Color.White,
                                )
                            }
                            Slider(
                                value = state.volume.toFloat(),
                                onValueChange = { controller.setVolume(it.toInt()) },
                                valueRange = 0f..150f,
                                modifier = Modifier.width(100.dp),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Surface(
                                onClick = { controller.cycleAspectRatioMode() },
                                shape = CircleShape,
                                color = Color.White.copy(0.14f),
                            ) {
                                Text(
                                    text =
                                        when (state.aspectRatioMode) {
                                            AspectRatioMode.FIT ->
                                                stringResource(Res.string.player_aspect_fit)
                                            AspectRatioMode.CROP ->
                                                stringResource(Res.string.player_aspect_crop)
                                            AspectRatioMode.STRETCH ->
                                                stringResource(Res.string.player_aspect_stretch)
                                        },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier =
                                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                            Surface(
                                onClick = {
                                    val next = (state.dialogueBoostLevel + 1) % 4
                                    controller.setDialogueBoostLevel(next)
                                },
                                shape = CircleShape,
                                color =
                                    if (state.dialogueBoostLevel > 0)
                                        MaterialTheme.colorScheme.primary
                                    else Color.White.copy(0.14f),
                            ) {
                                Row(
                                    modifier =
                                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_dialog_boost),
                                        contentDescription =
                                            stringResource(Res.string.player_dialogue_boost),
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text =
                                            if (state.dialogueBoostLevel == 0)
                                                stringResource(Res.string.player_dialogue_boost_off)
                                            else
                                                stringResource(
                                                    Res.string.player_dialogue_boost_level,
                                                    state.dialogueBoostLevel,
                                                ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    val next =
                                        when {
                                            state.speed < 1.0f -> 1.0f
                                            state.speed < 1.25f -> 1.25f
                                            state.speed < 1.5f -> 1.5f
                                            state.speed < 2.0f -> 2.0f
                                            else -> 0.75f
                                        }
                                    controller.setSpeed(next)
                                },
                                shape = CircleShape,
                                color = Color.White.copy(0.14f),
                            ) {
                                Text(
                                    text = "${state.speed}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier =
                                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    activeDrawer =
                                        if (activeDrawer == PlayerDrawerTab.AUDIO) null
                                        else PlayerDrawerTab.AUDIO
                                },
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_audio),
                                    contentDescription = stringResource(Res.string.player_audio),
                                    tint = Color.White,
                                )
                            }
                            IconButton(
                                onClick = {
                                    activeDrawer =
                                        if (activeDrawer == PlayerDrawerTab.SUBTITLES) null
                                        else PlayerDrawerTab.SUBTITLES
                                },
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_closed_caption),
                                    contentDescription =
                                        stringResource(Res.string.player_subtitles),
                                    tint = Color.White,
                                )
                            }
                            IconButton(
                                onClick = {
                                    activeDrawer =
                                        if (activeDrawer == PlayerDrawerTab.CHAPTERS) null
                                        else PlayerDrawerTab.CHAPTERS
                                },
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_chapters),
                                    contentDescription = stringResource(Res.string.player_chapters),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(Res.string.player_shortcuts_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(0.55f),
                    )
                }
            }
        }

        // Right drawer for Audio / Subtitles / Chapters / Playback Info
        activeDrawer?.let { tab ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                modifier = Modifier.align(Alignment.CenterEnd).width(320.dp).fillMaxHeight(),
            ) {
                PlayerDrawerContent(
                    tab = tab,
                    state = state,
                    onSelectAudio = {
                        controller.selectAudioTrack(it)
                        activeDrawer = null
                    },
                    onSelectSubtitle = {
                        controller.selectSubtitleTrack(it)
                        activeDrawer = null
                    },
                    onSeekChapter = {
                        controller.seekTo(it)
                        activeDrawer = null
                    },
                    onClose = { activeDrawer = null },
                )
            }
        }
    }
}

@Composable
private fun PlayerDrawerContent(
    tab: PlayerDrawerTab,
    state: PlayerState,
    onSelectAudio: (Int) -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onSeekChapter: (Long) -> Unit,
    onClose: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    stringResource(
                        when (tab) {
                            PlayerDrawerTab.AUDIO -> Res.string.player_audio
                            PlayerDrawerTab.SUBTITLES -> Res.string.player_subtitles
                            PlayerDrawerTab.CHAPTERS -> Res.string.player_chapters
                            PlayerDrawerTab.INFO -> Res.string.player_info
                        },
                    ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = onClose) {
                Icon(painter = painterResource(Res.drawable.ic_x), contentDescription = null)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (tab) {
                PlayerDrawerTab.AUDIO -> {
                    state.audioTracks.forEach { t ->
                        Text(
                            text = listOfNotNull(t.title, t.codec).joinToString(" • "),
                            fontWeight = if (t.isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable { onSelectAudio(t.id) }
                                    .padding(12.dp),
                        )
                    }
                }
                PlayerDrawerTab.SUBTITLES -> {
                    Text(
                        text = stringResource(Res.string.player_dialogue_boost_off),
                        fontWeight =
                            if (state.selectedSubtitleTrackId == null) FontWeight.Bold
                            else FontWeight.Normal,
                        modifier =
                            Modifier.fillMaxWidth()
                                .clickable { onSelectSubtitle(null) }
                                .padding(12.dp),
                    )
                    state.subtitleTracks.forEach { t ->
                        Text(
                            text = t.title,
                            fontWeight = if (t.isSelected) FontWeight.Bold else FontWeight.Normal,
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable { onSelectSubtitle(t.id) }
                                    .padding(12.dp),
                        )
                    }
                }
                PlayerDrawerTab.CHAPTERS -> {
                    state.chapters.forEach { ch ->
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable { onSeekChapter(ch.startPositionMs) }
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
                PlayerDrawerTab.INFO -> {
                    InfoRow(stringResource(Res.string.player_info_engine), state.stats.backendName)
                    InfoRow(
                        stringResource(Res.string.player_info_method),
                        state.stats.playMethod.name,
                    )
                    InfoRow(stringResource(Res.string.player_info_hwdec), state.stats.hwdec ?: "-")
                    InfoRow(
                        stringResource(Res.string.player_info_video),
                        state.stats.videoCodec ?: "-",
                    )
                    InfoRow(
                        stringResource(Res.string.player_info_audio),
                        state.stats.audioCodec ?: "-",
                    )
                    InfoRow(
                        stringResource(Res.string.player_info_container),
                        state.stats.container ?: "-",
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

/**
 * Floating borderless, always-on-top 16:9 Picture-in-Picture window with seamless `--wid`
 * re-attachment and hover controls.
 */
@Composable
fun DesktopPictureInPictureWindow(
    controller: DesktopMpvPlayerController,
    onRestore: () -> Unit,
    onClose: () -> Unit,
) {
    val state by controller.state.collectAsState()
    val pipState = rememberWindowState(size = DpSize(480.dp, 270.dp))
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Window(
        onCloseRequest = onClose,
        state = pipState,
        undecorated = true,
        alwaysOnTop = true,
        resizable = true,
        title = state.currentRequest?.title ?: stringResource(Res.string.player_pip),
    ) {
        WindowDraggableArea(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier =
                    Modifier.fillMaxSize().background(Color.Black).hoverable(interactionSource),
            ) {
                DesktopMpvCanvasHost(controller = controller, modifier = Modifier.fillMaxSize())
                AnimatedVisibility(
                    visible = isHovered || !state.isPlaying,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.32f))) {
                        Row(
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(onClick = onRestore) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_picture_in_picture),
                                    contentDescription =
                                        stringResource(Res.string.player_pip_restore),
                                    tint = Color.White,
                                )
                            }
                            IconButton(onClick = onClose) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_x),
                                    contentDescription = stringResource(Res.string.player_close),
                                    tint = Color.White,
                                )
                            }
                        }
                        FilledTonalIconButton(
                            onClick = { controller.togglePlayPause() },
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        if (state.isPlaying) Res.drawable.ic_pause
                                        else Res.drawable.ic_play,
                                    ),
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerDrawerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(modifier = Modifier.width(320.dp).height(400.dp)) {
            PlayerDrawerContent(
                tab = PlayerDrawerTab.INFO,
                state = PlayerState(),
                onSelectAudio = {},
                onSelectSubtitle = {},
                onSeekChapter = {},
                onClose = {},
            )
        }
    }
}

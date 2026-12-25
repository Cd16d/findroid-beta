package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import dev.jdtech.jellyfin.core.presentation.theme.PlayerOverlayBackground
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetBackground
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetContainer
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopVideoSeekBar
import dev.jdtech.jellyfin.desktop.components.DesktopVolumeSlider
import dev.jdtech.jellyfin.desktop.components.formatDurationMs
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.close
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_right
import dev.jdtech.jellyfin.desktop.resources.ic_audio
import dev.jdtech.jellyfin.desktop.resources.ic_chapters
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_right
import dev.jdtech.jellyfin.desktop.resources.ic_closed_caption
import dev.jdtech.jellyfin.desktop.resources.ic_dialog_boost
import dev.jdtech.jellyfin.desktop.resources.ic_fast_forward
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_launcher
import dev.jdtech.jellyfin.desktop.resources.ic_pause
import dev.jdtech.jellyfin.desktop.resources.ic_picture_in_picture
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_rewind
import dev.jdtech.jellyfin.desktop.resources.ic_settings
import dev.jdtech.jellyfin.desktop.resources.ic_skip_back
import dev.jdtech.jellyfin.desktop.resources.ic_skip_forward
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_window_maximize
import dev.jdtech.jellyfin.desktop.resources.ic_window_restore
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.nav_back
import dev.jdtech.jellyfin.desktop.resources.player_aspect_crop
import dev.jdtech.jellyfin.desktop.resources.player_aspect_fit
import dev.jdtech.jellyfin.desktop.resources.player_aspect_ratio
import dev.jdtech.jellyfin.desktop.resources.player_aspect_stretch
import dev.jdtech.jellyfin.desktop.resources.player_audio
import dev.jdtech.jellyfin.desktop.resources.player_back_10
import dev.jdtech.jellyfin.desktop.resources.player_chapters
import dev.jdtech.jellyfin.desktop.resources.player_close
import dev.jdtech.jellyfin.desktop.resources.player_dialogue_boost
import dev.jdtech.jellyfin.desktop.resources.player_dialogue_boost_level
import dev.jdtech.jellyfin.desktop.resources.player_dialogue_boost_off
import dev.jdtech.jellyfin.desktop.resources.player_ends_at
import dev.jdtech.jellyfin.desktop.resources.player_error_title
import dev.jdtech.jellyfin.desktop.resources.player_exit_fullscreen
import dev.jdtech.jellyfin.desktop.resources.player_forward_10
import dev.jdtech.jellyfin.desktop.resources.player_fullscreen
import dev.jdtech.jellyfin.desktop.resources.player_info
import dev.jdtech.jellyfin.desktop.resources.player_info_audio
import dev.jdtech.jellyfin.desktop.resources.player_info_container
import dev.jdtech.jellyfin.desktop.resources.player_info_engine
import dev.jdtech.jellyfin.desktop.resources.player_info_hwdec
import dev.jdtech.jellyfin.desktop.resources.player_info_method
import dev.jdtech.jellyfin.desktop.resources.player_info_video
import dev.jdtech.jellyfin.desktop.resources.player_next
import dev.jdtech.jellyfin.desktop.resources.player_no_chapters
import dev.jdtech.jellyfin.desktop.resources.player_no_tracks
import dev.jdtech.jellyfin.desktop.resources.player_none
import dev.jdtech.jellyfin.desktop.resources.player_pause
import dev.jdtech.jellyfin.desktop.resources.player_pip
import dev.jdtech.jellyfin.desktop.resources.player_pip_restore
import dev.jdtech.jellyfin.desktop.resources.player_play
import dev.jdtech.jellyfin.desktop.resources.player_previous
import dev.jdtech.jellyfin.desktop.resources.player_settings
import dev.jdtech.jellyfin.desktop.resources.player_skip_commercial
import dev.jdtech.jellyfin.desktop.resources.player_skip_intro
import dev.jdtech.jellyfin.desktop.resources.player_skip_outro
import dev.jdtech.jellyfin.desktop.resources.player_skip_preview
import dev.jdtech.jellyfin.desktop.resources.player_skip_recap
import dev.jdtech.jellyfin.desktop.resources.player_speed
import dev.jdtech.jellyfin.desktop.resources.player_speed_format
import dev.jdtech.jellyfin.desktop.resources.player_subtitles
import dev.jdtech.jellyfin.desktop.resources.syncplay_speed_locked
import dev.jdtech.jellyfin.desktop.resources.syncplay_title
import dev.jdtech.jellyfin.models.FindroidSegmentType
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerSegmentInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo

private val GlassBackgroundColor = PlayerOverlayBackground.copy(alpha = 0.6f)
private val SeekerPillBackgroundColor = PlayerOverlayBackground.copy(alpha = 0.75f)
private val GlassBorderStroke = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
private val SidePanelWidth: Dp = 432.dp
private val SpeedPresets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

private enum class DesktopPlayerSidePanelType {
    SETTINGS,
    AUDIO,
    SUBTITLES,
    SPEED,
    ASPECT_RATIO,
    CHAPTERS,
    DIALOGUE_BOOST,
    PLAYBACK_INFO,
    SYNC_PLAY,
}

/**
 * Pure Compose video surface backed by `libmpv`'s Render API (`sw` + `bgra`) frames. Eliminates
 * heavyweight AWT airspace issues so translucent overlays, shrinking-video animations, and sliding
 * side panels compose seamlessly over live video.
 */
@Composable
fun DesktopMpvVideoSurface(
    controller: DesktopMpvPlayerController,
    aspectRatioMode: AspectRatioMode,
    modifier: Modifier = Modifier,
) {
    val frame by controller.videoFrame.collectAsState()
    val bitmap =
        remember(frame?.frameId) {
            frame?.let { f ->
                runCatching {
                    SkiaImage.makeRaster(
                            ImageInfo(
                                f.width,
                                f.height,
                                ColorType.BGRA_8888,
                                ColorAlphaType.OPAQUE,
                            ),
                            f.bgraBytes,
                            f.width * 4,
                        )
                        .use { it.toComposeImageBitmap() }
                }
                    .getOrNull()
            }
        }

    Canvas(
        modifier =
            modifier.background(Color.Black).onSizeChanged { size ->
                if (size.width > 0 && size.height > 0) {
                    controller.setViewportSize(size.width, size.height)
                }
            },
    ) {
        val bmp = bitmap ?: return@Canvas
        val srcW = bmp.width.toFloat()
        val srcH = bmp.height.toFloat()
        val dstW = size.width
        val dstH = size.height
        if (srcW <= 0f || srcH <= 0f || dstW <= 0f || dstH <= 0f) return@Canvas

        when (aspectRatioMode) {
            AspectRatioMode.STRETCH -> {
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
                    filterQuality = FilterQuality.Low,
                )
            }
            AspectRatioMode.FIT -> {
                val srcAspect = srcW / srcH
                val dstAspect = dstW / dstH
                val drawW: Float
                val drawH: Float
                if (dstAspect > srcAspect) {
                    drawH = dstH
                    drawW = dstH * srcAspect
                } else {
                    drawW = dstW
                    drawH = dstW / srcAspect
                }
                val left = ((dstW - drawW) / 2f).roundToInt()
                val top = ((dstH - drawH) / 2f).roundToInt()
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(left, top),
                    dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
                    filterQuality = FilterQuality.Low,
                )
            }
            AspectRatioMode.CROP -> {
                val srcAspect = srcW / srcH
                val dstAspect = dstW / dstH
                val cropW: Float
                val cropH: Float
                if (dstAspect > srcAspect) {
                    cropW = srcW
                    cropH = srcW / dstAspect
                } else {
                    cropH = srcH
                    cropW = srcH * dstAspect
                }
                val srcX = ((srcW - cropW) / 2f).roundToInt()
                val srcY = ((srcH - cropH) / 2f).roundToInt()
                drawImage(
                    image = bmp,
                    srcOffset = IntOffset(srcX, srcY),
                    srcSize = IntSize(cropW.roundToInt(), cropH.roundToInt()),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
                    filterQuality = FilterQuality.Low,
                )
            }
        }
    }
}

/**
 * In-window `libmpv` video player matching Findroid's Android tablet `PlayerScreen`: pure Compose
 * video rendering, shrinking video viewport with sliding `432.dp` side panel, glass-pill top bar
 * and center controls, chapter/segment seeker with Expressive volume slider directly beneath,
 * floating Skip Intro/Outro pill, pointer/touch gestures, and full keyboard shortcuts.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopInWindowPlayerScreen(
    request: MediaPlaybackRequest,
    controller: DesktopMpvPlayerController,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onClose: () -> Unit,
    gesturesEnabled: Boolean = true,
    isFullscreen: Boolean = false,
    controlsTimeoutMs: Long = 3_200L,
    seekBackMs: Long = 10_000L,
    seekForwardMs: Long = 15_000L,
    showChapterMarkers: Boolean = true,
    defaultResizeMode: AspectRatioMode = AspectRatioMode.FIT,
    rememberPlaybackSpeed: Boolean = false,
    defaultPlaybackSpeed: Float = 1f,
    defaultDialogueClarityLevel: Int = 0,
    autoplayNext: Boolean = true,
    autoSkipIntro: Boolean = false,
    autoSkipOutro: Boolean = false,
    autoSkipRecap: Boolean = false,
    autoSkipPreview: Boolean = false,
    autoSkipCommercial: Boolean = false,
    showSkipButtonIntro: Boolean = true,
    showSkipButtonOutro: Boolean = true,
    showSkipButtonRecap: Boolean = true,
    showSkipButtonPreview: Boolean = true,
    showSkipButtonCommercial: Boolean = true,
    nextEpisodeThresholdSeconds: Int = 0,
    syncPlaySummary: String? = null,
    onOpenSyncPlayPanel: (() -> Unit)? = null,
    onPreviousItem: (() -> Unit)? = null,
    onNextItem: (() -> Unit)? = null,
    hasPreviousItem: Boolean = false,
    hasNextItem: Boolean = false,
) {
    val state by controller.state.collectAsState()
    val focusRequester = remember { FocusRequester() }
    var showHud by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(0L) }
    var activePanel by remember { mutableStateOf<DesktopPlayerSidePanelType?>(null) }
    var openedPanelDirectly by remember { mutableStateOf(false) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var containerWidthPx by remember { mutableIntStateOf(1) }
    var volumeDragRemainder by remember { mutableFloatStateOf(0f) }
    var lastAutoSkippedSegment by
        remember(request.itemId, request.streamUrl) { mutableStateOf<PlayerSegmentInfo?>(null) }
    var autoAdvanceTriggered by
        remember(request.itemId, request.streamUrl) { mutableStateOf(false) }

    val currentState by rememberUpdatedState(state)
    val currentGesturesEnabled by rememberUpdatedState(gesturesEnabled)
    val currentSeekBackMs by rememberUpdatedState(seekBackMs)
    val currentSeekForwardMs by rememberUpdatedState(seekForwardMs)
    val currentOnToggleFullscreen by rememberUpdatedState(onToggleFullscreen)

    fun shouldAutoSkipSegment(type: FindroidSegmentType): Boolean =
        when (type) {
            FindroidSegmentType.INTRO -> autoSkipIntro
            FindroidSegmentType.OUTRO -> autoSkipOutro
            FindroidSegmentType.RECAP -> autoSkipRecap
            FindroidSegmentType.PREVIEW -> autoSkipPreview
            FindroidSegmentType.COMMERCIAL -> autoSkipCommercial
            FindroidSegmentType.UNKNOWN -> false
        }

    fun shouldShowSkipButton(type: FindroidSegmentType): Boolean =
        when (type) {
            FindroidSegmentType.INTRO -> showSkipButtonIntro
            FindroidSegmentType.OUTRO -> showSkipButtonOutro
            FindroidSegmentType.RECAP -> showSkipButtonRecap
            FindroidSegmentType.PREVIEW -> showSkipButtonPreview
            FindroidSegmentType.COMMERCIAL -> showSkipButtonCommercial
            FindroidSegmentType.UNKNOWN -> false
        }

    fun openPanel(type: DesktopPlayerSidePanelType, direct: Boolean) {
        if (activePanel == type) {
            activePanel = null
            openedPanelDirectly = false
        } else {
            activePanel = type
            openedPanelDirectly = direct
        }
        lastInteraction++
    }

    fun handleBackAction() {
        val panel = activePanel
        when {
            panel != null &&
                panel != DesktopPlayerSidePanelType.SETTINGS &&
                !openedPanelDirectly -> {
                activePanel = DesktopPlayerSidePanelType.SETTINGS
            }
            panel != null -> {
                activePanel = null
                openedPanelDirectly = false
            }
            else -> onClose()
        }
    }

    LaunchedEffect(request.itemId, request.streamUrl) {
        if (state.currentRequest?.streamUrl != request.streamUrl) {
            controller.setAspectRatioMode(defaultResizeMode)
            controller.setDialogueBoostLevel(defaultDialogueClarityLevel)
            if (syncPlaySummary == null) {
                controller.setSpeed(if (rememberPlaybackSpeed) defaultPlaybackSpeed else 1f)
            }
            controller.load(request)
        }
        focusRequester.requestFocus()
    }

    LaunchedEffect(lastInteraction, state.isPlaying, activePanel, isScrubbing, controlsTimeoutMs) {
        showHud = true
        if (state.isPlaying && activePanel == null && !isScrubbing && controlsTimeoutMs > 0L) {
            delay(controlsTimeoutMs)
            showHud = false
        }
    }

    LaunchedEffect(
        state.activeSegment,
        syncPlaySummary,
        autoSkipIntro,
        autoSkipOutro,
        autoSkipRecap,
        autoSkipPreview,
        autoSkipCommercial,
    ) {
        val seg = state.activeSegment ?: return@LaunchedEffect
        if (
            state.currentRequest?.streamUrl == request.streamUrl &&
                syncPlaySummary == null &&
                shouldAutoSkipSegment(seg.type) &&
                lastAutoSkippedSegment != seg
        ) {
            lastAutoSkippedSegment = seg
            controller.skipActiveSegment()
        }
    }

    LaunchedEffect(
        state.status,
        state.positionMs,
        state.durationMs,
        state.isPlaying,
        autoplayNext,
        hasNextItem,
        nextEpisodeThresholdSeconds,
        onNextItem,
    ) {
        if (
            autoAdvanceTriggered ||
                !autoplayNext ||
                !hasNextItem ||
                onNextItem == null ||
                state.currentRequest?.streamUrl != request.streamUrl
        ) {
            return@LaunchedEffect
        }
        val thresholdMs = nextEpisodeThresholdSeconds.coerceAtLeast(0) * 1000L
        val reachedThreshold =
            thresholdMs > 0L &&
                state.isPlaying &&
                state.status == PlaybackStatus.READY &&
                state.durationMs > thresholdMs &&
                state.positionMs > 0L &&
                (state.durationMs - state.positionMs) <= thresholdMs
        if (state.status == PlaybackStatus.ENDED || reachedThreshold) {
            autoAdvanceTriggered = true
            onNextItem()
        }
    }

    val isPanelOpen = activePanel != null
    val panelProgress by
        animateFloatAsState(
            targetValue = if (isPanelOpen) 1f else 0f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "desktopPanelProgress",
        )
    val effectiveFullscreen = isFullscreen || state.isFullscreen

    Box(
        modifier =
            Modifier.fillMaxSize()
                .background(Color.Black)
                .focusRequester(focusRequester)
                .focusable()
                .onPointerEvent(PointerEventType.Move) { lastInteraction++ }
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    if (!currentGesturesEnabled) return@onPointerEvent
                    val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (deltaY != 0f) {
                        val step = if (deltaY < 0f) 5 else -5
                        val nextVol = (currentState.volume + step).coerceIn(0, 150)
                        controller.setVolume(nextVol)
                        if (nextVol > 0 && currentState.isMuted) {
                            controller.setMuted(false)
                        }
                        lastInteraction++
                    }
                }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    lastInteraction++
                    when (event.key) {
                        Key.Spacebar,
                        Key.K -> {
                            controller.togglePlayPause()
                            true
                        }
                        Key.DirectionLeft -> {
                            controller.seekBy(-seekBackMs)
                            true
                        }
                        Key.DirectionRight -> {
                            controller.seekBy(seekForwardMs)
                            true
                        }
                        Key.J -> {
                            controller.seekBy(-seekBackMs)
                            true
                        }
                        Key.L -> {
                            controller.seekBy(seekForwardMs)
                            true
                        }
                        Key.DirectionUp -> {
                            controller.setVolume(state.volume + 5)
                            if (state.isMuted) controller.setMuted(false)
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
                            openPanel(DesktopPlayerSidePanelType.CHAPTERS, direct = true)
                            true
                        }
                        Key.LeftBracket -> {
                            if (syncPlaySummary == null) {
                                controller.setSpeed(state.speed - 0.25f)
                            }
                            true
                        }
                        Key.RightBracket -> {
                            if (syncPlaySummary == null) {
                                controller.setSpeed(state.speed + 0.25f)
                            }
                            true
                        }
                        Key.Escape -> {
                            handleBackAction()
                            true
                        }
                        else -> false
                    }
                },
    ) {
        // Video region smoothly shrinks with 16.dp inset and 24.dp rounded corners when panel opens
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .padding(
                        start = 16.dp * panelProgress,
                        top = 16.dp * panelProgress,
                        bottom = 16.dp * panelProgress,
                        end = (SidePanelWidth + 16.dp) * panelProgress,
                    )
                    .clip(RoundedCornerShape(24.dp * panelProgress))
                    .background(Color.Black)
                    .onSizeChanged { containerWidthPx = it.width.coerceAtLeast(1) },
        ) {
            if (!state.isPipActive) {
                DesktopMpvVideoSurface(
                    controller = controller,
                    aspectRatioMode = state.aspectRatioMode,
                    modifier =
                        Modifier.fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        if (showHud && activePanel == null && state.isPlaying) {
                                            showHud = false
                                        } else {
                                            showHud = true
                                            lastInteraction++
                                        }
                                    },
                                    onDoubleTap = { offset ->
                                        if (!currentGesturesEnabled) return@detectTapGestures
                                        val w = containerWidthPx.toFloat().coerceAtLeast(1f)
                                        when {
                                            offset.x < w / 3f ->
                                                controller.seekBy(-currentSeekBackMs)
                                            offset.x > w * 2f / 3f ->
                                                controller.seekBy(currentSeekForwardMs)
                                            else -> currentOnToggleFullscreen()
                                        }
                                        lastInteraction++
                                    },
                                )
                            }
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = { volumeDragRemainder = 0f },
                                    onVerticalDrag = { change, dragAmount ->
                                        if (!currentGesturesEnabled) {
                                            return@detectVerticalDragGestures
                                        }
                                        if (change.position.x > containerWidthPx / 2f) {
                                            change.consume()
                                            volumeDragRemainder += (-dragAmount / 3.5f)
                                            val delta = volumeDragRemainder.toInt()
                                            if (delta != 0) {
                                                volumeDragRemainder -= delta
                                                val nextVol =
                                                    (currentState.volume + delta).coerceIn(0, 150)
                                                controller.setVolume(nextVol)
                                                if (nextVol > 0 && currentState.isMuted) {
                                                    controller.setMuted(false)
                                                }
                                                lastInteraction++
                                            }
                                        }
                                    },
                                )
                            },
                )
            }

            // Error overlay card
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

            // Auto-hiding Tablet-Parity HUD
            DesktopPlayerHudContent(
                title = request.title,
                subtitle = request.subtitle,
                state = state,
                isVisible = showHud || !state.isPlaying || isPanelOpen,
                isFullscreen = effectiveFullscreen,
                isScrubbing = isScrubbing,
                scrubPositionMs = scrubPositionMs,
                showChapterMarkers = showChapterMarkers,
                seekBackMs = seekBackMs,
                seekForwardMs = seekForwardMs,
                syncPlaySummary = syncPlaySummary,
                hasPreviousItem = hasPreviousItem,
                hasNextItem = hasNextItem,
                onBack = ::handleBackAction,
                onTogglePlayPause = {
                    controller.togglePlayPause()
                    lastInteraction++
                },
                onSeekBy = { delta ->
                    controller.seekBy(delta)
                    lastInteraction++
                },
                onSeekProgress = { fraction ->
                    val target = (fraction * state.durationMs.coerceAtLeast(1L)).toLong()
                    controller.seekTo(target)
                    lastInteraction++
                },
                onScrubbingChanged = { scrubbing, posMs ->
                    isScrubbing = scrubbing
                    scrubPositionMs = posMs
                    lastInteraction++
                },
                onVolumeChange = { ratio ->
                    val volPercent = (ratio * 100f).roundToInt().coerceIn(0, 150)
                    controller.setVolume(volPercent)
                    if (volPercent > 0 && state.isMuted) {
                        controller.setMuted(false)
                    }
                    lastInteraction++
                },
                onToggleMute = {
                    controller.toggleMute()
                    lastInteraction++
                },
                onToggleFullscreen = onToggleFullscreen,
                onEnterPip = onEnterPip,
                onOpenAudio = { openPanel(DesktopPlayerSidePanelType.AUDIO, direct = true) },
                onOpenSubtitles = {
                    openPanel(DesktopPlayerSidePanelType.SUBTITLES, direct = true)
                },
                onOpenChapters = {
                    openPanel(DesktopPlayerSidePanelType.CHAPTERS, direct = true)
                },
                onOpenSettings = {
                    openPanel(DesktopPlayerSidePanelType.SETTINGS, direct = false)
                },
                onOpenSpeed = { openPanel(DesktopPlayerSidePanelType.SPEED, direct = true) },
                onOpenAspectRatio = {
                    openPanel(DesktopPlayerSidePanelType.ASPECT_RATIO, direct = true)
                },
                onOpenDialogueBoost = {
                    openPanel(DesktopPlayerSidePanelType.DIALOGUE_BOOST, direct = true)
                },
                onOpenInfo = {
                    openPanel(DesktopPlayerSidePanelType.PLAYBACK_INFO, direct = true)
                },
                onOpenSyncPlay = {
                    if (onOpenSyncPlayPanel != null) {
                        onOpenSyncPlayPanel()
                    } else {
                        openPanel(DesktopPlayerSidePanelType.SYNC_PLAY, direct = true)
                    }
                },
                onPreviousItem = onPreviousItem,
                onNextItem = onNextItem,
            )

            // Floating Skip Intro / Outro / Recap / Preview / Commercial pill
            val skipBottomPadding by
                animateDpAsState(
                    targetValue = if (showHud || !state.isPlaying || isPanelOpen) 168.dp else 28.dp,
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "skipPillBottom",
                )
            val visibleSkipSegment =
                state.activeSegment?.takeIf { seg ->
                    !shouldAutoSkipSegment(seg.type) && shouldShowSkipButton(seg.type)
                }
            AnimatedVisibility(
                visible = visibleSkipSegment != null && !isPanelOpen && !isScrubbing,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .padding(end = 28.dp, bottom = skipBottomPadding),
            ) {
                visibleSkipSegment?.let { seg ->
                    val label =
                        when (seg.type) {
                            FindroidSegmentType.INTRO ->
                                stringResource(Res.string.player_skip_intro)
                            FindroidSegmentType.OUTRO ->
                                stringResource(Res.string.player_skip_outro)
                            FindroidSegmentType.RECAP ->
                                stringResource(Res.string.player_skip_recap)
                            FindroidSegmentType.PREVIEW ->
                                stringResource(Res.string.player_skip_preview)
                            else -> stringResource(Res.string.player_skip_commercial)
                        }
                    Surface(
                        onClick = { controller.skipActiveSegment() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shadowElevation = 6.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_fast_forward),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Sliding 432.dp Tablet Side Panel
        AnimatedVisibility(
            visible = isPanelOpen,
            enter =
                slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it } +
                    fadeIn(tween(240)),
            exit =
                slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { it } +
                    fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.CenterEnd).width(SidePanelWidth).fillMaxHeight(),
        ) {
            val panelType = activePanel ?: DesktopPlayerSidePanelType.SETTINGS
            DesktopPlayerSidePanel(
                panelType = panelType,
                openedDirectly = openedPanelDirectly,
                state = state,
                syncPlaySummary = syncPlaySummary,
                onBack = { activePanel = DesktopPlayerSidePanelType.SETTINGS },
                onClose = {
                    activePanel = null
                    openedPanelDirectly = false
                },
                onNavigate = { target ->
                    activePanel = target
                    openedPanelDirectly = false
                },
                onSelectAudio = { id -> controller.selectAudioTrack(id) },
                onSelectSubtitle = { id -> controller.selectSubtitleTrack(id) },
                onSelectSpeed = { speed -> controller.setSpeed(speed) },
                onSelectAspectRatio = { mode -> controller.setAspectRatioMode(mode) },
                onSelectDialogueBoost = { level -> controller.setDialogueBoostLevel(level) },
                onSeekChapter = { posMs ->
                    controller.seekTo(posMs)
                    activePanel = null
                    openedPanelDirectly = false
                },
                onOpenSyncPlayExternal = onOpenSyncPlayPanel,
            )
        }
    }
}

@Composable
private fun DesktopPlayerHudContent(
    title: String,
    subtitle: String?,
    state: PlayerState,
    isVisible: Boolean,
    isFullscreen: Boolean,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    showChapterMarkers: Boolean = true,
    seekBackMs: Long = 10_000L,
    seekForwardMs: Long = 15_000L,
    syncPlaySummary: String?,
    hasPreviousItem: Boolean,
    hasNextItem: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekProgress: (Float) -> Unit,
    onScrubbingChanged: (Boolean, Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenChapters: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAspectRatio: () -> Unit,
    onOpenDialogueBoost: () -> Unit,
    onOpenInfo: () -> Unit,
    onOpenSyncPlay: () -> Unit,
    onPreviousItem: (() -> Unit)?,
    onNextItem: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isBuffering = state.isBuffering || state.status == PlaybackStatus.LOADING
    val centerAlpha by
        animateFloatAsState(
            targetValue = if (isScrubbing) 0f else 1f,
            animationSpec = tween(180),
            label = "centerAlpha",
        )

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(220)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle top & bottom gradient scrims
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(140.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                            ),
                        ),
            )
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(210.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                            ),
                        ),
            )

            // Top Bar (Android tablet PlayerTopBar parity)
            DesktopPlayerTopBar(
                title = title,
                subtitle = subtitle,
                syncPlaySummary = syncPlaySummary,
                onBack = onBack,
                onOpenSyncPlay = onOpenSyncPlay,
                onEnterPip = onEnterPip,
                onOpenSubtitles = onOpenSubtitles,
                onOpenAudio = onOpenAudio,
                onOpenSettings = onOpenSettings,
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .padding(horizontal = 24.dp, vertical = 20.dp),
            )

            // Center Playback Controls (PlayerCenterControls parity)
            if (centerAlpha > 0.01f) {
                DesktopPlayerCenterControls(
                    isPlaying = state.isPlaying,
                    isBuffering = isBuffering,
                    seekBackMs = seekBackMs,
                    seekForwardMs = seekForwardMs,
                    hasPreviousItem = hasPreviousItem,
                    hasNextItem = hasNextItem,
                    onPlayPause = onTogglePlayPause,
                    onSeekRelative = onSeekBy,
                    onPreviousItem = onPreviousItem,
                    onNextItem = onNextItem,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // Bottom Seeker + Expressive Volume Slider & Quick Actions directly BELOW seekbar
            Column(
                modifier =
                    Modifier.fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DesktopVideoPlayerSeeker(
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    bufferedPositionMs = state.bufferedPositionMs,
                    chapters = state.chapters,
                    showChapterMarkers = showChapterMarkers,
                    segments = state.segments,
                    isBuffering = isBuffering,
                    isScrubbing = isScrubbing,
                    scrubPositionMs = scrubPositionMs,
                    onSeek = onSeekProgress,
                    onScrubbingChanged = { scrubbing, posMs, _ ->
                        onScrubbingChanged(scrubbing, posMs)
                    },
                    onOpenChapters = onOpenChapters,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Left: Expressive Volume Slider (0f..1.5f) directly BELOW seekbar
                    DesktopVolumeSlider(
                        volume = if (state.isMuted) 0f else state.volume / 100f,
                        onValueChange = onVolumeChange,
                        maxVolume = 1.5f,
                        isMuted = state.isMuted,
                        inactiveTrackColor = SeekerPillBackgroundColor,
                        inactiveIconColor = Color.White,
                        onToggleMute = onToggleMute,
                        modifier = Modifier.width(260.dp),
                    )

                    // Middle: Quick Aspect Ratio, Speed, Dialogue Boost, and Info chips
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickGlassChip(
                            label = aspectRatioLabel(state.aspectRatioMode),
                            onClick = onOpenAspectRatio,
                        )
                        QuickGlassChip(
                            label =
                                stringResource(
                                    Res.string.player_speed_format,
                                    formatSpeed(state.speed),
                                ),
                            onClick = onOpenSpeed,
                        )
                        QuickGlassChip(
                            label =
                                if (state.dialogueBoostLevel == 0) {
                                    stringResource(Res.string.player_dialogue_boost_off)
                                } else {
                                    stringResource(
                                        Res.string.player_dialogue_boost_level,
                                        state.dialogueBoostLevel,
                                    )
                                },
                            icon = Res.drawable.ic_dialog_boost,
                            highlighted = state.dialogueBoostLevel > 0,
                            onClick = onOpenDialogueBoost,
                        )
                        GlassCircleButton(
                            icon = Res.drawable.ic_info,
                            contentDescription = stringResource(Res.string.player_info),
                            buttonSize = 36.dp,
                            iconSize = 18.dp,
                            onClick = onOpenInfo,
                        )
                    }

                    // Right: Fullscreen toggle button
                    GlassCircleButton(
                        icon =
                            if (isFullscreen) Res.drawable.ic_window_restore
                            else Res.drawable.ic_window_maximize,
                        contentDescription =
                            stringResource(
                                if (isFullscreen) Res.string.player_exit_fullscreen
                                else Res.string.player_fullscreen,
                            ),
                        buttonSize = 40.dp,
                        iconSize = 20.dp,
                        onClick = onToggleFullscreen,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopPlayerTopBar(
    title: String,
    subtitle: String?,
    syncPlaySummary: String?,
    onBack: () -> Unit,
    onOpenSyncPlay: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left: circular 44.dp glass back pill + Title & Subtitle
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassCircleButton(
                icon = Res.drawable.ic_arrow_left,
                contentDescription = stringResource(Res.string.nav_back),
                buttonSize = 44.dp,
                iconSize = 24.dp,
                onClick = onBack,
            )
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Right: optional SyncPlay pill + unified translucent glass pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!syncPlaySummary.isNullOrBlank()) {
                Surface(
                    onClick = onOpenSyncPlay,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_syncplay),
                            contentDescription = stringResource(Res.string.syncplay_title),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = syncPlaySummary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier =
                    Modifier.clip(CircleShape)
                        .background(GlassBackgroundColor)
                        .border(GlassBorderStroke, CircleShape)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                TopPillActionIcon(
                    icon = Res.drawable.ic_picture_in_picture,
                    contentDescription = stringResource(Res.string.player_pip),
                    onClick = onEnterPip,
                )
                TopPillActionIcon(
                    icon = Res.drawable.ic_closed_caption,
                    contentDescription = stringResource(Res.string.player_subtitles),
                    onClick = onOpenSubtitles,
                )
                TopPillActionIcon(
                    icon = Res.drawable.ic_audio,
                    contentDescription = stringResource(Res.string.player_audio),
                    onClick = onOpenAudio,
                )
                TopPillActionIcon(
                    icon = Res.drawable.ic_settings,
                    contentDescription = stringResource(Res.string.player_settings),
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@Composable
private fun DesktopPlayerCenterControls(
    isPlaying: Boolean,
    isBuffering: Boolean,
    seekBackMs: Long = 10_000L,
    seekForwardMs: Long = 15_000L,
    hasPreviousItem: Boolean,
    hasNextItem: Boolean,
    onPlayPause: () -> Unit,
    onSeekRelative: (Long) -> Unit,
    onPreviousItem: (() -> Unit)?,
    onNextItem: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        if (onPreviousItem != null) {
            Box(
                modifier =
                    Modifier.size(48.dp)
                        .clip(CircleShape)
                        .background(
                            PlayerOverlayBackground.copy(
                                alpha = if (hasPreviousItem) 0.6f else 0.25f,
                            ),
                        )
                        .then(
                            if (hasPreviousItem) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true, radius = 24.dp),
                                    onClick = onPreviousItem,
                                )
                            } else Modifier,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_skip_back),
                    contentDescription = stringResource(Res.string.player_previous),
                    tint = Color.White.copy(alpha = if (hasPreviousItem) 1f else 0.38f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        // Rewind (52.dp glass circle)
        Box(
            modifier =
                Modifier.size(52.dp)
                    .clip(CircleShape)
                    .background(GlassBackgroundColor)
                    .border(GlassBorderStroke, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, radius = 26.dp),
                        onClick = { onSeekRelative(-seekBackMs) },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_rewind),
                contentDescription = stringResource(Res.string.player_back_10),
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }

        // Primary Play / Pause / Buffering (68.dp)
        Box(
            modifier =
                Modifier.size(68.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, radius = 34.dp),
                        onClick = onPlayPause,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 5.dp,
                    modifier = Modifier.size(36.dp),
                )
            } else {
                Icon(
                    painter =
                        painterResource(
                            if (isPlaying) Res.drawable.ic_pause else Res.drawable.ic_play,
                        ),
                    contentDescription =
                        stringResource(
                            if (isPlaying) Res.string.player_pause else Res.string.player_play,
                        ),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        // Fast-Forward (52.dp glass circle)
        Box(
            modifier =
                Modifier.size(52.dp)
                    .clip(CircleShape)
                    .background(GlassBackgroundColor)
                    .border(GlassBorderStroke, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, radius = 26.dp),
                        onClick = { onSeekRelative(seekForwardMs) },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_fast_forward),
                contentDescription = stringResource(Res.string.player_forward_10),
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }

        if (onNextItem != null) {
            Box(
                modifier =
                    Modifier.size(48.dp)
                        .clip(CircleShape)
                        .background(
                            PlayerOverlayBackground.copy(
                                alpha = if (hasNextItem) 0.6f else 0.25f,
                            ),
                        )
                        .then(
                            if (hasNextItem) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true, radius = 24.dp),
                                    onClick = onNextItem,
                                )
                            } else Modifier,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_skip_forward),
                    contentDescription = stringResource(Res.string.player_next),
                    tint = Color.White.copy(alpha = if (hasNextItem) 1f else 0.38f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun DesktopVideoPlayerSeeker(
    positionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    chapters: List<PlayerChapterInfo>,
    showChapterMarkers: Boolean = true,
    segments: List<PlayerSegmentInfo>,
    isBuffering: Boolean,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    onSeek: (Float) -> Unit,
    onScrubbingChanged: (Boolean, Long, Float) -> Unit,
    onOpenChapters: () -> Unit,
) {
    val safeDuration = durationMs.coerceAtLeast(0L)
    val displayedMs =
        if (isScrubbing) scrubPositionMs.coerceAtLeast(0L) else positionMs.coerceAtLeast(0L)
    val activeChapterTitle =
        remember(displayedMs, chapters) {
            chapters.lastOrNull { it.startPositionMs <= displayedMs }?.title
        }
    val remainingMs = if (safeDuration > 0L) (safeDuration - displayedMs).coerceAtLeast(0L) else 0L
    val endsAtText =
        remember(remainingMs, safeDuration > 0L) {
            if (safeDuration > 0L) {
                val formatter = DateFormat.getTimeInstance(DateFormat.SHORT)
                formatter.format(Date(System.currentTimeMillis() + remainingMs))
            } else {
                null
            }
        }

    val progressFraction =
        if (safeDuration > 0L) (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        else 0f
    val bufferedFraction =
        if (safeDuration > 0L) {
            (bufferedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Pill 1: Progress • Duration
                Box(
                    modifier =
                        Modifier.clip(CircleShape)
                            .background(SeekerPillBackgroundColor)
                            .border(GlassBorderStroke, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = formatDurationMs(displayedMs),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isScrubbing) FontWeight.Bold else FontWeight.SemiBold,
                            color =
                                if (isScrubbing) MaterialTheme.colorScheme.primary else Color.White,
                        )
                        SeekerDotSeparator()
                        Text(
                            text = formatDurationMs(safeDuration),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }

                // Pill 2: Current Chapter / Chapters clickable pill
                Box(
                    modifier =
                        Modifier.clip(CircleShape)
                            .background(SeekerPillBackgroundColor)
                            .border(GlassBorderStroke, CircleShape)
                            .clickable(onClick = onOpenChapters)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_chapters),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(14.dp),
                        )
                        SeekerDotSeparator()
                        Text(
                            text =
                                if (!activeChapterTitle.isNullOrBlank()) activeChapterTitle
                                else stringResource(Res.string.player_chapters),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_right),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }

            // Pill 3: Ends at HH:mm
            if (endsAtText != null) {
                Box(
                    modifier =
                        Modifier.clip(CircleShape)
                            .background(SeekerPillBackgroundColor)
                            .border(GlassBorderStroke, CircleShape)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.player_ends_at, endsAtText),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        DesktopVideoSeekBar(
            progress = progressFraction,
            bufferedProgress = bufferedFraction,
            durationMs = safeDuration,
            chapters = if (showChapterMarkers) chapters else emptyList(),
            segments = segments,
            isScrubbing = isScrubbing,
            isBuffering = isBuffering,
            onSeek = onSeek,
            onScrubbingChanged = onScrubbingChanged,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DesktopPlayerSidePanel(
    panelType: DesktopPlayerSidePanelType,
    openedDirectly: Boolean,
    state: PlayerState,
    syncPlaySummary: String?,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onNavigate: (DesktopPlayerSidePanelType) -> Unit,
    onSelectAudio: (Int) -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onSelectDialogueBoost: (Int) -> Unit,
    onSeekChapter: (Long) -> Unit,
    onOpenSyncPlayExternal: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = PlayerSheetContainer,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .padding(top = 24.dp, bottom = 24.dp),
        ) {
            // Header
            val showBack = panelType != DesktopPlayerSidePanelType.SETTINGS && !openedDirectly
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showBack) {
                    Box(
                        modifier =
                            Modifier.size(36.dp)
                                .clip(CircleShape)
                                .background(PlayerSheetBackground)
                                .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_left),
                            contentDescription = stringResource(Res.string.nav_back),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text =
                        stringResource(
                            when (panelType) {
                                DesktopPlayerSidePanelType.SETTINGS -> Res.string.player_settings
                                DesktopPlayerSidePanelType.AUDIO -> Res.string.player_audio
                                DesktopPlayerSidePanelType.SUBTITLES -> Res.string.player_subtitles
                                DesktopPlayerSidePanelType.SPEED -> Res.string.player_speed
                                DesktopPlayerSidePanelType.ASPECT_RATIO ->
                                    Res.string.player_aspect_ratio
                                DesktopPlayerSidePanelType.CHAPTERS -> Res.string.player_chapters
                                DesktopPlayerSidePanelType.DIALOGUE_BOOST ->
                                    Res.string.player_dialogue_boost
                                DesktopPlayerSidePanelType.PLAYBACK_INFO -> Res.string.player_info
                                DesktopPlayerSidePanelType.SYNC_PLAY -> Res.string.syncplay_title
                            },
                        ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier =
                        Modifier.size(36.dp)
                            .clip(CircleShape)
                            .background(PlayerSheetBackground)
                            .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_x),
                        contentDescription = stringResource(Res.string.close),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (panelType) {
                    DesktopPlayerSidePanelType.SETTINGS -> {
                        val selectedAudio =
                            state.audioTracks.firstOrNull { it.id == state.selectedAudioTrackId }
                        val selectedSub =
                            state.subtitleTracks.firstOrNull {
                                it.id == state.selectedSubtitleTrackId
                            }
                        SidePanelSettingRow(
                            icon = Res.drawable.ic_audio,
                            title = stringResource(Res.string.player_audio),
                            value = selectedAudio?.title ?: stringResource(Res.string.player_none),
                            onClick = { onNavigate(DesktopPlayerSidePanelType.AUDIO) },
                        )
                        SidePanelSettingRow(
                            icon = Res.drawable.ic_closed_caption,
                            title = stringResource(Res.string.player_subtitles),
                            value = selectedSub?.title ?: stringResource(Res.string.player_none),
                            onClick = { onNavigate(DesktopPlayerSidePanelType.SUBTITLES) },
                        )
                        SidePanelSettingRow(
                            icon = Res.drawable.ic_fast_forward,
                            title = stringResource(Res.string.player_speed),
                            value =
                                stringResource(
                                    Res.string.player_speed_format,
                                    formatSpeed(state.speed),
                                ),
                            onClick = { onNavigate(DesktopPlayerSidePanelType.SPEED) },
                        )
                        SidePanelSettingRow(
                            icon = Res.drawable.ic_window_maximize,
                            title = stringResource(Res.string.player_aspect_ratio),
                            value = aspectRatioLabel(state.aspectRatioMode),
                            onClick = { onNavigate(DesktopPlayerSidePanelType.ASPECT_RATIO) },
                        )
                        SidePanelSettingRow(
                            icon = Res.drawable.ic_dialog_boost,
                            title = stringResource(Res.string.player_dialogue_boost),
                            value =
                                if (state.dialogueBoostLevel == 0) {
                                    stringResource(Res.string.player_dialogue_boost_off)
                                } else {
                                    stringResource(
                                        Res.string.player_dialogue_boost_level,
                                        state.dialogueBoostLevel,
                                    )
                                },
                            onClick = { onNavigate(DesktopPlayerSidePanelType.DIALOGUE_BOOST) },
                        )
                        SidePanelSettingRow(
                            icon = Res.drawable.ic_chapters,
                            title = stringResource(Res.string.player_chapters),
                            value = state.chapters.size.toString(),
                            onClick = { onNavigate(DesktopPlayerSidePanelType.CHAPTERS) },
                        )
                        SidePanelSettingRow(
                            icon = Res.drawable.ic_info,
                            title = stringResource(Res.string.player_info),
                            value = state.stats.hwdec ?: state.stats.backendName,
                            onClick = { onNavigate(DesktopPlayerSidePanelType.PLAYBACK_INFO) },
                        )
                        if (!syncPlaySummary.isNullOrBlank()) {
                            SidePanelSettingRow(
                                icon = Res.drawable.ic_syncplay,
                                title = stringResource(Res.string.syncplay_title),
                                value = syncPlaySummary,
                                onClick = {
                                    if (onOpenSyncPlayExternal != null) {
                                        onOpenSyncPlayExternal()
                                    } else {
                                        onNavigate(DesktopPlayerSidePanelType.SYNC_PLAY)
                                    }
                                },
                            )
                        }
                    }

                    DesktopPlayerSidePanelType.AUDIO -> {
                        if (state.audioTracks.isEmpty()) {
                            EmptyPanelMessage(stringResource(Res.string.player_no_tracks))
                        } else {
                            state.audioTracks.forEach { track ->
                                SelectableTrackCard(
                                    title = track.title,
                                    meta = trackMetaLine(track),
                                    isSelected = track.isSelected,
                                    onClick = { onSelectAudio(track.id) },
                                )
                            }
                        }
                    }

                    DesktopPlayerSidePanelType.SUBTITLES -> {
                        SelectableTrackCard(
                            title = stringResource(Res.string.player_none),
                            meta = null,
                            isSelected = state.selectedSubtitleTrackId == null,
                            onClick = { onSelectSubtitle(null) },
                        )
                        state.subtitleTracks.forEach { track ->
                            SelectableTrackCard(
                                title = track.title,
                                meta = trackMetaLine(track),
                                isSelected = track.isSelected,
                                onClick = { onSelectSubtitle(track.id) },
                            )
                        }
                    }

                    DesktopPlayerSidePanelType.SPEED -> {
                        val isLocked = !syncPlaySummary.isNullOrBlank()
                        if (isLocked) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(Res.string.syncplay_speed_locked),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        SpeedPresets.forEach { speed ->
                            val selected = kotlin.math.abs(state.speed - speed) < 0.01f
                            SelectableTrackCard(
                                title =
                                    stringResource(
                                        Res.string.player_speed_format,
                                        formatSpeed(speed),
                                    ),
                                meta = null,
                                isSelected = selected,
                                enabled = !isLocked,
                                onClick = { onSelectSpeed(speed) },
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text =
                                stringResource(
                                    Res.string.player_speed_format,
                                    formatSpeed(state.speed),
                                ),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Slider(
                            value = state.speed,
                            onValueChange = { onSelectSpeed((it * 20f).roundToInt() / 20f) },
                            valueRange = 0.25f..4.0f,
                            enabled = !isLocked,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    DesktopPlayerSidePanelType.ASPECT_RATIO -> {
                        AspectRatioMode.entries.forEach { mode ->
                            SelectableTrackCard(
                                title = aspectRatioLabel(mode),
                                meta = null,
                                isSelected = state.aspectRatioMode == mode,
                                onClick = { onSelectAspectRatio(mode) },
                            )
                        }
                    }

                    DesktopPlayerSidePanelType.DIALOGUE_BOOST -> {
                        for (level in 0..3) {
                            SelectableTrackCard(
                                title =
                                    if (level == 0) {
                                        stringResource(Res.string.player_dialogue_boost_off)
                                    } else {
                                        stringResource(
                                            Res.string.player_dialogue_boost_level,
                                            level,
                                        )
                                    },
                                meta = null,
                                isSelected = state.dialogueBoostLevel == level,
                                onClick = { onSelectDialogueBoost(level) },
                            )
                        }
                    }

                    DesktopPlayerSidePanelType.CHAPTERS -> {
                        if (state.chapters.isEmpty()) {
                            EmptyPanelMessage(stringResource(Res.string.player_no_chapters))
                        } else {
                            val activeChapterIdx =
                                state.chapters.indexOfLast {
                                    it.startPositionMs <= state.positionMs
                                }
                            state.chapters.forEachIndexed { idx, ch ->
                                val isCurrent = idx == activeChapterIdx
                                Surface(
                                    onClick = { onSeekChapter(ch.startPositionMs) },
                                    shape = RoundedCornerShape(14.dp),
                                    color =
                                        if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                        else PlayerSheetBackground,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier =
                                            Modifier.fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = ch.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight =
                                                if (isCurrent) FontWeight.Bold
                                                else FontWeight.Medium,
                                            color =
                                                if (isCurrent)
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                else Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = formatDurationMs(ch.startPositionMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            color =
                                                if (isCurrent)
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                else Color.White.copy(alpha = 0.7f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DesktopPlayerSidePanelType.PLAYBACK_INFO -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = PlayerSheetBackground,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                InfoRow(
                                    stringResource(Res.string.player_info_engine),
                                    state.stats.backendName.ifBlank { "-" },
                                )
                                InfoRow(
                                    stringResource(Res.string.player_info_method),
                                    state.stats.playMethod.name,
                                )
                                InfoRow(
                                    stringResource(Res.string.player_info_hwdec),
                                    state.stats.hwdec ?: "-",
                                )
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

                    DesktopPlayerSidePanelType.SYNC_PLAY -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = PlayerSheetBackground,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(Res.string.syncplay_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                                Text(
                                    text = syncPlaySummary.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassCircleButton(
    icon: DrawableResource,
    contentDescription: String,
    buttonSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(buttonSize)
                .clip(CircleShape)
                .background(GlassBackgroundColor)
                .border(GlassBorderStroke, CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, radius = buttonSize / 2),
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun TopPillActionIcon(
    icon: DrawableResource,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier.size(44.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, radius = 22.dp),
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun QuickGlassChip(
    label: String,
    onClick: () -> Unit,
    icon: DrawableResource? = null,
    highlighted: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlighted) MaterialTheme.colorScheme.primary else GlassBackgroundColor,
        contentColor = if (highlighted) MaterialTheme.colorScheme.onPrimary else Color.White,
        border = if (highlighted) null else GlassBorderStroke,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun SidePanelSettingRow(
    icon: DrawableResource,
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = PlayerSheetBackground,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painter = painterResource(Res.drawable.ic_chevron_right),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SelectableTrackCard(
    title: String,
    meta: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color =
            if (isSelected) MaterialTheme.colorScheme.primaryContainer else PlayerSheetBackground,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color =
                        if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else Color.White.copy(alpha = if (enabled) 1f else 0.45f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!meta.isNullOrBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (isSelected)
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            else Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isSelected) {
                Icon(
                    painter = painterResource(Res.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyPanelMessage(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f),
        )
    }
}

@Composable
private fun SeekerDotSeparator() {
    Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.6f)))
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.65f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

@Composable
private fun aspectRatioLabel(mode: AspectRatioMode): String =
    stringResource(
        when (mode) {
            AspectRatioMode.FIT -> Res.string.player_aspect_fit
            AspectRatioMode.CROP -> Res.string.player_aspect_crop
            AspectRatioMode.STRETCH -> Res.string.player_aspect_stretch
        },
    )

private fun trackMetaLine(track: PlayerTrackInfo): String? =
    listOfNotNull(track.language, track.codec?.uppercase(), track.channels?.let { "${it}ch" })
        .joinToString(" • ")
        .ifBlank { null }

private fun formatSpeed(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return if (rounded % 1f == 0f) {
        "${rounded.toInt()}.0"
    } else {
        rounded.toString().trimEnd('0')
    }
}

/**
 * Floating borderless, always-on-top 16:9 Picture-in-Picture window rendering the same pure Compose
 * `videoFrame` [org.jetbrains.skia.Image] stream with draggable window area and hover controls.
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
        icon = painterResource(Res.drawable.ic_launcher),
    ) {
        WindowDraggableArea(modifier = Modifier.fillMaxSize()) {
            DesktopPictureInPictureContent(
                state = state,
                isHovered = isHovered,
                onRestore = onRestore,
                onClose = onClose,
                onSeekBy = { delta -> controller.seekBy(delta) },
                onTogglePlayPause = { controller.togglePlayPause() },
                modifier = Modifier.fillMaxSize().hoverable(interactionSource),
            ) {
                DesktopMpvVideoSurface(
                    controller = controller,
                    aspectRatioMode = AspectRatioMode.FIT,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun DesktopPictureInPictureContent(
    state: PlayerState,
    isHovered: Boolean,
    onRestore: () -> Unit,
    onClose: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    videoContent: @Composable () -> Unit,
) {
    Box(modifier = modifier.background(Color.Black)) {
        videoContent()
        AnimatedVisibility(
            visible = isHovered || !state.isPlaying,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(0.38f))) {
                Row(
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GlassCircleButton(
                        icon = Res.drawable.ic_picture_in_picture,
                        contentDescription = stringResource(Res.string.player_pip_restore),
                        buttonSize = 34.dp,
                        iconSize = 18.dp,
                        onClick = onRestore,
                    )
                    GlassCircleButton(
                        icon = Res.drawable.ic_x,
                        contentDescription = stringResource(Res.string.player_close),
                        buttonSize = 34.dp,
                        iconSize = 18.dp,
                        onClick = onClose,
                    )
                }

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    GlassCircleButton(
                        icon = Res.drawable.ic_rewind,
                        contentDescription = stringResource(Res.string.player_back_10),
                        buttonSize = 40.dp,
                        iconSize = 20.dp,
                        onClick = { onSeekBy(-10_000L) },
                    )
                    Box(
                        modifier =
                            Modifier.size(52.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center,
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
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    GlassCircleButton(
                        icon = Res.drawable.ic_fast_forward,
                        contentDescription = stringResource(Res.string.player_forward_10),
                        buttonSize = 40.dp,
                        iconSize = 20.dp,
                        onClick = { onSeekBy(10_000L) },
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopPictureInPicturePreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopPictureInPictureContent(
            state = samplePreviewPlayerState(),
            isHovered = true,
            onRestore = {},
            onClose = {},
            onSeekBy = {},
            onTogglePlayPause = {},
            modifier = Modifier.size(480.dp, 270.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color(0xFF141821)))
        }
    }
}

private fun samplePreviewPlayerState(): PlayerState =
    PlayerState(
        status = PlaybackStatus.READY,
        isPlaying = true,
        positionMs = 840_000L,
        durationMs = 2_700_000L,
        bufferedPositionMs = 1_260_000L,
        speed = 1.0f,
        volume = 85,
        dialogueBoostLevel = 1,
        currentRequest =
            MediaPlaybackRequest(
                itemId = Uuid.random(),
                streamUrl = "https://example.invalid/sample.mkv",
                title = "S01E01 - Pilot",
                subtitle = "Breaking Bad",
            ),
        audioTracks =
            listOf(
                PlayerTrackInfo(
                    id = 1,
                    title = "English",
                    language = "eng",
                    codec = "eac3",
                    channels = 6,
                    isSelected = true,
                ),
                PlayerTrackInfo(
                    id = 2,
                    title = "Italian",
                    language = "ita",
                    codec = "aac",
                    channels = 2,
                ),
            ),
        subtitleTracks =
            listOf(
                PlayerTrackInfo(
                    id = 1,
                    title = "English (SDH)",
                    language = "eng",
                    codec = "subrip",
                    isSelected = true,
                ),
            ),
        chapters =
            listOf(
                PlayerChapterInfo("Cold Open", 0L),
                PlayerChapterInfo("Title Sequence", 240_000L),
                PlayerChapterInfo("Act I", 600_000L),
                PlayerChapterInfo("Act II", 1_650_000L),
            ),
        segments =
            listOf(
                PlayerSegmentInfo(FindroidSegmentType.INTRO, 240_000L, 330_000L),
                PlayerSegmentInfo(FindroidSegmentType.OUTRO, 2_520_000L, 2_700_000L),
            ),
    )

@Preview
@Composable
private fun DesktopTabletPlayerHudPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(1280.dp, 720.dp).background(Color(0xFF141821))) {
            DesktopPlayerHudContent(
                title = "S01E01 - Pilot",
                subtitle = "Breaking Bad",
                state = samplePreviewPlayerState(),
                isVisible = true,
                isFullscreen = false,
                isScrubbing = false,
                scrubPositionMs = 0L,
                syncPlaySummary = "Movie Night (3)",
                hasPreviousItem = true,
                hasNextItem = true,
                onBack = {},
                onTogglePlayPause = {},
                onSeekBy = {},
                onSeekProgress = {},
                onScrubbingChanged = { _, _ -> },
                onVolumeChange = {},
                onToggleMute = {},
                onToggleFullscreen = {},
                onEnterPip = {},
                onOpenAudio = {},
                onOpenSubtitles = {},
                onOpenChapters = {},
                onOpenSettings = {},
                onOpenSpeed = {},
                onOpenAspectRatio = {},
                onOpenDialogueBoost = {},
                onOpenInfo = {},
                onOpenSyncPlay = {},
                onPreviousItem = {},
                onNextItem = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerSidePanelSettingsPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.width(SidePanelWidth).height(720.dp)) {
            DesktopPlayerSidePanel(
                panelType = DesktopPlayerSidePanelType.SETTINGS,
                openedDirectly = false,
                state = samplePreviewPlayerState(),
                syncPlaySummary = "Movie Night (3)",
                onBack = {},
                onClose = {},
                onNavigate = {},
                onSelectAudio = {},
                onSelectSubtitle = {},
                onSelectSpeed = {},
                onSelectAspectRatio = {},
                onSelectDialogueBoost = {},
                onSeekChapter = {},
                onOpenSyncPlayExternal = null,
            )
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerSidePanelAudioPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.width(SidePanelWidth).height(520.dp)) {
            DesktopPlayerSidePanel(
                panelType = DesktopPlayerSidePanelType.AUDIO,
                openedDirectly = false,
                state = samplePreviewPlayerState(),
                syncPlaySummary = null,
                onBack = {},
                onClose = {},
                onNavigate = {},
                onSelectAudio = {},
                onSelectSubtitle = {},
                onSelectSpeed = {},
                onSelectAspectRatio = {},
                onSelectDialogueBoost = {},
                onSeekChapter = {},
                onOpenSyncPlayExternal = null,
            )
        }
    }
}

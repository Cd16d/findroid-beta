package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.rememberWindowState
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PaletteBlue
import dev.jdtech.jellyfin.core.presentation.theme.PaletteBrown
import dev.jdtech.jellyfin.core.presentation.theme.PaletteGreen
import dev.jdtech.jellyfin.core.presentation.theme.PaletteOrange
import dev.jdtech.jellyfin.core.presentation.theme.PalettePurple
import dev.jdtech.jellyfin.core.presentation.theme.PlayerOverlayBackground
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetBackground
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopAmbientPlayerBackground
import dev.jdtech.jellyfin.desktop.components.DesktopCenteredOffsetSliderSection
import dev.jdtech.jellyfin.desktop.components.DesktopPlaybackInfoView
import dev.jdtech.jellyfin.desktop.components.DesktopPlaybackSpeedPicker
import dev.jdtech.jellyfin.desktop.components.DesktopPlayerItemInfoContent
import dev.jdtech.jellyfin.desktop.components.DesktopVideoQualitySelectionContent
import dev.jdtech.jellyfin.desktop.components.DesktopVideoSeekBar
import dev.jdtech.jellyfin.desktop.components.DesktopVolumeSlider
import dev.jdtech.jellyfin.desktop.components.DesktopWindowControlButtons
import dev.jdtech.jellyfin.desktop.components.backdropImage
import dev.jdtech.jellyfin.desktop.components.computeDesktopAmbientBorderAlpha
import dev.jdtech.jellyfin.desktop.components.formatDurationMs
import dev.jdtech.jellyfin.desktop.components.hasDesktopAmbientBlackBars
import dev.jdtech.jellyfin.desktop.components.posterImage
import dev.jdtech.jellyfin.desktop.player.DesktopTrickplayCache
import dev.jdtech.jellyfin.desktop.player.DesktopTrickplayFrame
import dev.jdtech.jellyfin.desktop.player.DesktopVideoQualityOption
import dev.jdtech.jellyfin.desktop.player.calculateDesktopTrickplayCardWidth
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.close
import dev.jdtech.jellyfin.desktop.resources.ic_ambient_mode
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_aspect_ratio
import dev.jdtech.jellyfin.desktop.resources.ic_audio
import dev.jdtech.jellyfin.desktop.resources.ic_chart_line
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_right
import dev.jdtech.jellyfin.desktop.resources.ic_closed_caption
import dev.jdtech.jellyfin.desktop.resources.ic_dialog_boost
import dev.jdtech.jellyfin.desktop.resources.ic_fast_forward
import dev.jdtech.jellyfin.desktop.resources.ic_fullscreen
import dev.jdtech.jellyfin.desktop.resources.ic_fullscreen_exit
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_launcher
import dev.jdtech.jellyfin.desktop.resources.ic_pause
import dev.jdtech.jellyfin.desktop.resources.ic_picture_in_picture
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_playback_speed
import dev.jdtech.jellyfin.desktop.resources.ic_rewind
import dev.jdtech.jellyfin.desktop.resources.ic_settings
import dev.jdtech.jellyfin.desktop.resources.ic_skip_back
import dev.jdtech.jellyfin.desktop.resources.ic_skip_forward
import dev.jdtech.jellyfin.desktop.resources.ic_sleep_timer
import dev.jdtech.jellyfin.desktop.resources.ic_sleep_timer_pause
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_upload
import dev.jdtech.jellyfin.desktop.resources.ic_video_quality
import dev.jdtech.jellyfin.desktop.resources.ic_wrench
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.nav_back
import dev.jdtech.jellyfin.desktop.resources.player_ambient_mode
import dev.jdtech.jellyfin.desktop.resources.player_aspect_crop
import dev.jdtech.jellyfin.desktop.resources.player_aspect_fit
import dev.jdtech.jellyfin.desktop.resources.player_aspect_ratio
import dev.jdtech.jellyfin.desktop.resources.player_aspect_stretch
import dev.jdtech.jellyfin.desktop.resources.player_audio
import dev.jdtech.jellyfin.desktop.resources.player_back_10
import dev.jdtech.jellyfin.desktop.resources.player_chapters
import dev.jdtech.jellyfin.desktop.resources.player_close
import dev.jdtech.jellyfin.desktop.resources.player_dialogue_boost
import dev.jdtech.jellyfin.desktop.resources.player_dialogue_boost_off
import dev.jdtech.jellyfin.desktop.resources.player_ends_at
import dev.jdtech.jellyfin.desktop.resources.player_episode_short
import dev.jdtech.jellyfin.desktop.resources.player_episodes
import dev.jdtech.jellyfin.desktop.resources.player_error_title
import dev.jdtech.jellyfin.desktop.resources.player_exit_fullscreen
import dev.jdtech.jellyfin.desktop.resources.player_forward_10
import dev.jdtech.jellyfin.desktop.resources.player_fullscreen
import dev.jdtech.jellyfin.desktop.resources.player_info
import dev.jdtech.jellyfin.desktop.resources.player_load_external_subtitle
import dev.jdtech.jellyfin.desktop.resources.player_load_external_subtitle_summary
import dev.jdtech.jellyfin.desktop.resources.player_next
import dev.jdtech.jellyfin.desktop.resources.player_no_chapters
import dev.jdtech.jellyfin.desktop.resources.player_no_episodes
import dev.jdtech.jellyfin.desktop.resources.player_no_tracks
import dev.jdtech.jellyfin.desktop.resources.player_none
import dev.jdtech.jellyfin.desktop.resources.player_now_playing
import dev.jdtech.jellyfin.desktop.resources.player_osd_aspect
import dev.jdtech.jellyfin.desktop.resources.player_osd_audio_track
import dev.jdtech.jellyfin.desktop.resources.player_osd_frame_next
import dev.jdtech.jellyfin.desktop.resources.player_osd_frame_prev
import dev.jdtech.jellyfin.desktop.resources.player_osd_muted
import dev.jdtech.jellyfin.desktop.resources.player_osd_seek_percent
import dev.jdtech.jellyfin.desktop.resources.player_osd_speed
import dev.jdtech.jellyfin.desktop.resources.player_osd_subtitle_delay
import dev.jdtech.jellyfin.desktop.resources.player_osd_subtitle_track
import dev.jdtech.jellyfin.desktop.resources.player_osd_subtitles_off
import dev.jdtech.jellyfin.desktop.resources.player_osd_unmuted
import dev.jdtech.jellyfin.desktop.resources.player_osd_volume
import dev.jdtech.jellyfin.desktop.resources.player_pause
import dev.jdtech.jellyfin.desktop.resources.player_pip
import dev.jdtech.jellyfin.desktop.resources.player_pip_restore
import dev.jdtech.jellyfin.desktop.resources.player_play
import dev.jdtech.jellyfin.desktop.resources.player_previous
import dev.jdtech.jellyfin.desktop.resources.player_quality_auto
import dev.jdtech.jellyfin.desktop.resources.player_quality_original
import dev.jdtech.jellyfin.desktop.resources.player_quick_speed_badge
import dev.jdtech.jellyfin.desktop.resources.player_segment_commercial
import dev.jdtech.jellyfin.desktop.resources.player_segment_intro
import dev.jdtech.jellyfin.desktop.resources.player_segment_outro
import dev.jdtech.jellyfin.desktop.resources.player_segment_preview
import dev.jdtech.jellyfin.desktop.resources.player_segment_recap
import dev.jdtech.jellyfin.desktop.resources.player_settings
import dev.jdtech.jellyfin.desktop.resources.player_skip_commercial
import dev.jdtech.jellyfin.desktop.resources.player_skip_intro
import dev.jdtech.jellyfin.desktop.resources.player_skip_outro
import dev.jdtech.jellyfin.desktop.resources.player_skip_preview
import dev.jdtech.jellyfin.desktop.resources.player_skip_recap
import dev.jdtech.jellyfin.desktop.resources.player_sleep_timer
import dev.jdtech.jellyfin.desktop.resources.player_sleep_timer_end_of_episode
import dev.jdtech.jellyfin.desktop.resources.player_sleep_timer_end_of_media
import dev.jdtech.jellyfin.desktop.resources.player_sleep_timer_minutes
import dev.jdtech.jellyfin.desktop.resources.player_sleep_timer_off
import dev.jdtech.jellyfin.desktop.resources.player_speed
import dev.jdtech.jellyfin.desktop.resources.player_speed_format
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_delay_zero
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_options
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_reset
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_step_minus
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_step_plus
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_sync
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_sync_active
import dev.jdtech.jellyfin.desktop.resources.player_subtitles
import dev.jdtech.jellyfin.desktop.resources.player_tab_info
import dev.jdtech.jellyfin.desktop.resources.player_track_default
import dev.jdtech.jellyfin.desktop.resources.player_track_external
import dev.jdtech.jellyfin.desktop.resources.player_track_forced
import dev.jdtech.jellyfin.desktop.resources.player_up_next_in
import dev.jdtech.jellyfin.desktop.resources.player_up_next_label
import dev.jdtech.jellyfin.desktop.resources.player_up_next_play_now
import dev.jdtech.jellyfin.desktop.resources.player_video_quality
import dev.jdtech.jellyfin.desktop.resources.season_number
import dev.jdtech.jellyfin.desktop.resources.syncplay_speed_locked
import dev.jdtech.jellyfin.desktop.resources.syncplay_title
import dev.jdtech.jellyfin.desktop.window.DesktopWindowDragArea
import dev.jdtech.jellyfin.desktop.window.applyDesktopWindowIcon
import dev.jdtech.jellyfin.desktop.window.applyWindowsWindowAttributes
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSegmentType
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidTrickplayInfo
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerSegmentInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toOptimizedImageModel
import java.awt.Cursor
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.jetbrains.skia.Bitmap as SkiaBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

private val GlassBackgroundColor = PlayerOverlayBackground.copy(alpha = 0.6f)
private val SeekerPillBackgroundColor = PlayerOverlayBackground.copy(alpha = 0.75f)
private val GlassBorderStroke = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
private val PopupBorderStroke = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
private val SidePanelWidth: Dp = 432.dp
private val SpeedPresets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
private val SleepTimerMinutePresets = listOf(15, 30, 45, 60)

private enum class DesktopPlayerPopupType {
    AUDIO,
    SUBTITLES,
    SETTINGS,
}

private enum class DesktopSettingsSubPage {
    MAIN,
    QUALITY,
    SPEED,
    ASPECT_RATIO,
    SLEEP_TIMER,
}

private enum class DesktopSidePanelMode {
    CONTENT,
    PLAYBACK_INFO,
}

private enum class DesktopPlayerNavTab {
    CHAPTERS,
    EPISODES,
    INFO,
}

private sealed interface DesktopSleepTimerMode {
    data object Off : DesktopSleepTimerMode

    data class Duration(val minutes: Int) : DesktopSleepTimerMode

    data object EndOfMedia : DesktopSleepTimerMode
}

private data class DesktopSleepTimerStatus(
    val mode: DesktopSleepTimerMode = DesktopSleepTimerMode.Off,
    val remainingSeconds: Long = 0L,
) {
    val isActive: Boolean
        get() = mode != DesktopSleepTimerMode.Off
}

/**
 * Pure Compose video surface backed by `libmpv`'s Render API (`sw` + `bgra`) frames. Eliminates
 * heavyweight AWT airspace issues so translucent overlays, shrinking-video animations, and seamless
 * side panels compose cleanly over live video.
 */
private data class RenderedVideoFrame(
    val bitmap: ImageBitmap,
    val frameId: Long,
)

@Composable
fun DesktopMpvVideoSurface(
    controller: DesktopMpvPlayerController,
    aspectRatioMode: AspectRatioMode,
    modifier: Modifier = Modifier,
    manageViewportSize: Boolean = true,
    backgroundColor: Color = Color.Transparent,
) {
    var lastFrameErrorAtMs by remember { mutableLongStateOf(0L) }
    val ringLock = remember(controller) { Any() }
    val bitmapRing = remember(controller) { arrayOfNulls<SkiaBitmap>(3) }
    val composeRing = remember(controller) { arrayOfNulls<ImageBitmap>(3) }
    val surfaceHolder =
        remember(controller) {
            object {
                var disposed = false
                var activeFrame: RenderedVideoFrame? = null
            }
        }
    var frameRevision by remember(controller) { mutableLongStateOf(0L) }
    val uploadExecutor =
        remember(controller) {
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "FindroidVideoUpload").apply {
                    isDaemon = true
                    priority = Thread.MAX_PRIORITY
                }
            }
        }
    val uploadDispatcher = remember(uploadExecutor) { uploadExecutor.asCoroutineDispatcher() }

    DisposableEffect(controller, uploadExecutor) {
        onDispose {
            uploadExecutor.shutdownNow()
            synchronized(ringLock) {
                surfaceHolder.disposed = true
                surfaceHolder.activeFrame = null
                for (i in bitmapRing.indices) {
                    bitmapRing[i]?.close()
                    bitmapRing[i] = null
                    composeRing[i] = null
                }
            }
        }
    }

    LaunchedEffect(controller, uploadDispatcher) {
        var cachedW = 0
        var cachedH = 0
        var writeIdx = 0
        withContext(uploadDispatcher) {
            controller.videoFrame.collectLatest { f ->
                if (f == null) {
                    synchronized(ringLock) { surfaceHolder.activeFrame = null }
                    withContext(Dispatchers.Main.immediate) { frameRevision++ }
                    return@collectLatest
                }
                val uploaded = runCatching {
                    synchronized(ringLock) {
                        if (surfaceHolder.disposed) return@runCatching false
                        val info =
                            ImageInfo(
                                f.width,
                                f.height,
                                ColorType.BGRA_8888,
                                ColorAlphaType.OPAQUE,
                            )
                        if (cachedW != f.width || cachedH != f.height || bitmapRing[0] == null) {
                            for (i in bitmapRing.indices) {
                                bitmapRing[i]?.close()
                                val bmp = SkiaBitmap()
                                bmp.allocPixels(info)
                                bitmapRing[i] = bmp
                                composeRing[i] = bmp.asComposeImageBitmap()
                            }
                            cachedW = f.width
                            cachedH = f.height
                            writeIdx = 0
                        }
                        val targetBmp = bitmapRing[writeIdx] ?: return@runCatching false
                        val targetCompose = composeRing[writeIdx] ?: return@runCatching false
                        targetBmp.installPixels(info, f.bgraBytes, f.width * 4)
                        targetBmp.notifyPixelsChanged()
                        writeIdx = (writeIdx + 1) % bitmapRing.size
                        surfaceHolder.activeFrame =
                            RenderedVideoFrame(bitmap = targetCompose, frameId = f.frameId)
                        true
                    }
                }
                    .onFailure { err ->
                        val now = System.currentTimeMillis()
                        if (now - lastFrameErrorAtMs >= 5_000L) {
                            lastFrameErrorAtMs = now
                            Logger.w(
                                PLAYER_UI_LOG_TAG,
                                "Failed to upload video frame ${f.frameId} (${f.width}x${f.height}) to Skia bitmap",
                                err,
                            )
                        }
                    }
                    .getOrDefault(false)
                if (uploaded) {
                    withContext(Dispatchers.Main.immediate) { frameRevision++ }
                }
            }
        }
    }

    Canvas(
        modifier =
            modifier
                .background(backgroundColor)
                .then(
                    if (manageViewportSize) {
                        Modifier.onSizeChanged { size ->
                            if (size.width > 0 && size.height > 0) {
                                controller.setViewportSize(size.width, size.height)
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
    ) {
        if (frameRevision < 0L) return@Canvas
        // Hold ringLock across Skia drawImage so upload/resize/dispose cannot free or mutate the
        // backing native bitmap mid-draw (_nMakeFromBitmap).
        synchronized(ringLock) {
            if (surfaceHolder.disposed) return@synchronized
            val current = surfaceHolder.activeFrame ?: return@synchronized
            val bmp = current.bitmap
            val srcW = bmp.width.toFloat()
            val srcH = bmp.height.toFloat()
            val dstW = size.width
            val dstH = size.height
            if (srcW <= 0f || srcH <= 0f || dstW <= 0f || dstH <= 0f) return@synchronized
            val filter = if (srcW == dstW && srcH == dstH) FilterQuality.None else FilterQuality.Low

            when (aspectRatioMode) {
                AspectRatioMode.STRETCH -> {
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
                        filterQuality = filter,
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
                    val drawWInt = drawW.roundToInt()
                    val drawHInt = drawH.roundToInt()
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset(left, top),
                        dstSize = IntSize(drawWInt, drawHInt),
                        filterQuality =
                            if (srcW.roundToInt() == drawWInt && srcH.roundToInt() == drawHInt)
                                FilterQuality.None
                            else FilterQuality.Low,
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
                        filterQuality = filter,
                    )
                }
            }
        }
    }
}

/**
 * In-window `libmpv` video player matching Findroid's KMP tablet/touch-PC redesign:
 * - Unobstructed video center with fixed top-left back arrow.
 * - Bottom control deck with playback controls on the left, borderless Material 3 Expressive volume
 *   slider and 5-button options pill (Settings last) on the right.
 * - Google Drive-style bottom-right floating popups overlapping the seekbar (`Audio`, `Subtitles`,
 *   and 6-item `Settings`).
 * - Seamless `432.dp` right side panel dedicated solely to `Chapters | Episodes | Info`, sharing
 *   the exact screen background with zero dark scrim over the shrunk video card.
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
    ambientModeEnabled: Boolean = false,
    onAmbientModeToggle: (Boolean) -> Unit = {},
    autoplayNext: Boolean = true,
    autoSkipIntro: Boolean = false,
    autoSkipOutro: Boolean = false,
    autoSkipRecap: Boolean = false,
    autoSkipPreview: Boolean = false,
    autoSkipCommercial: Boolean = false,
    autoSkipOnlyInPip: Boolean = false,
    showSkipButtonIntro: Boolean = true,
    showSkipButtonOutro: Boolean = true,
    showSkipButtonRecap: Boolean = true,
    showSkipButtonPreview: Boolean = true,
    showSkipButtonCommercial: Boolean = true,
    nextEpisodeThresholdSeconds: Int = 0,
    syncPlaySummary: String? = null,
    syncPlayBannerMessage: String? = null,
    syncPlayTelemetrySummary: String? = null,
    onSyncPlayTogglePlayPause: (() -> Unit)? = null,
    onSyncPlaySeekTo: ((Long) -> Unit)? = null,
    onOpenSyncPlayPanel: (() -> Unit)? = null,
    currentItem: FindroidItem? = null,
    currentShow: FindroidShow? = null,
    activeMediaSource: FindroidSource? = null,
    isSyncPlayActive: Boolean = false,
    syncPlayTimeOffsetMs: Double? = null,
    syncPlayDriftMs: Double? = null,
    syncPlayIsCalibrated: Boolean = true,
    syncPlaySyncMethod: String? = null,
    repository: JellyfinRepository? = null,
    sourceWidth: Int? = null,
    sourceHeight: Int? = null,
    maxBitrateKbps: Int = 0,
    onOpenUrl: (String) -> Unit = {},
    onPlayItem: (FindroidItem) -> Unit = {},
    seasons: List<FindroidSeason> = emptyList(),
    selectedSeasonId: Uuid? = null,
    seasonEpisodes: List<FindroidEpisode> = emptyList(),
    onSelectSeason: (Uuid) -> Unit = {},
    onSelectEpisode: (FindroidEpisode) -> Unit = {},
    onPreviousItem: (() -> Unit)? = null,
    onNextItem: (() -> Unit)? = null,
    hasPreviousItem: Boolean = false,
    hasNextItem: Boolean = false,
    selectedQualityKey: String = "original",
    availableQualityKeys: List<String> =
        listOf("original", "auto", "1080p", "720p", "480p", "360p"),
    onSelectQuality: (String) -> Unit = {},
    trickplayInfo: FindroidTrickplayInfo? = null,
    trickplayCache: DesktopTrickplayCache? = null,
    onLoadTrickplayFrame: (suspend (Long) -> DesktopTrickplayFrame?)? = null,
    trickplayEnabled: Boolean = true,
    segmentColors: Map<FindroidSegmentType, Color> = emptyMap(),
    skipButtonDurationSeconds: Long = 5L,
    gestureVbEnabled: Boolean = true,
    gestureSeekEnabled: Boolean = true,
    gestureQuickSpeedEnabled: Boolean = true,
    nextEpisode: FindroidEpisode? = null,
    windowScope: WindowScope? = null,
    isWindowMaximized: Boolean = false,
    onMinimizeWindow: (() -> Unit)? = null,
    onToggleMaximizeWindow: (() -> Unit)? = null,
    onCloseWindow: (() -> Unit)? = null,
    onBeginDragFromMaximized: ((Int, Int) -> Point?)? = null,
    onSnapMaximize: (() -> Unit)? = null,
) {
    val hasWindowControls =
        onMinimizeWindow != null && onToggleMaximizeWindow != null && onCloseWindow != null
    val state by controller.state.collectAsState()
    val maxVolumePercent = controller.maxVolumePercent
    LaunchedEffect(controller) { controller.refreshSystemVolume() }
    val focusRequester = remember { FocusRequester() }
    var showHud by remember { mutableStateOf(true) }
    var lastInteraction by remember { mutableLongStateOf(0L) }
    var lastPointerPos by remember { mutableStateOf(Offset.Unspecified) }

    var activePopup by remember { mutableStateOf<DesktopPlayerPopupType?>(null) }
    var settingsSubPage by remember { mutableStateOf(DesktopSettingsSubPage.MAIN) }
    var isSidePanelOpen by remember { mutableStateOf(false) }
    var sidePanelMode by remember { mutableStateOf(DesktopSidePanelMode.CONTENT) }
    var selectedNavTab by remember { mutableStateOf(DesktopPlayerNavTab.CHAPTERS) }
    var isSubtitleOptionsExpanded by remember { mutableStateOf(false) }
    var sleepTimerStatus by remember { mutableStateOf(DesktopSleepTimerStatus()) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var scrubTouchX by remember { mutableFloatStateOf(0f) }
    var isHoveringSeekBar by remember { mutableStateOf(false) }
    var hoverPositionMs by remember { mutableLongStateOf(0L) }
    var hoverTouchX by remember { mutableFloatStateOf(0f) }
    var asyncTrickplayFrame by remember { mutableStateOf<DesktopTrickplayFrame?>(null) }
    val isPreviewing = isScrubbing || isHoveringSeekBar
    val previewPositionMs = if (isScrubbing) scrubPositionMs else hoverPositionMs
    val previewTouchX = if (isScrubbing) scrubTouchX else hoverTouchX
    var lastPreviewPosMs by remember { mutableLongStateOf(0L) }
    var lastPreviewTouchX by remember { mutableFloatStateOf(0f) }
    var lastTrickplayFrame by remember { mutableStateOf<DesktopTrickplayFrame?>(null) }
    val syncTrickplayFrame =
        if (isPreviewing && trickplayEnabled && trickplayInfo != null) {
            trickplayCache?.getCachedThumbnail(previewPositionMs)
        } else {
            null
        }
    val activeTrickplayFrame = syncTrickplayFrame ?: asyncTrickplayFrame
    if (isPreviewing) {
        lastPreviewPosMs = previewPositionMs
        lastPreviewTouchX = previewTouchX
        lastTrickplayFrame = activeTrickplayFrame
    }
    val displayedPreviewPosMs = if (isPreviewing) previewPositionMs else lastPreviewPosMs
    val displayedPreviewTouchX = if (isPreviewing) previewTouchX else lastPreviewTouchX
    val displayedTrickplayFrame = if (isPreviewing) activeTrickplayFrame else lastTrickplayFrame
    var containerWidthPx by remember { mutableIntStateOf(1) }
    var volumeDragRemainder by remember { mutableFloatStateOf(0f) }
    var isQuickSpeedActive by remember { mutableStateOf(false) }
    var preQuickSpeed by remember { mutableFloatStateOf(1f) }
    var skipButtonTimedOut by remember { mutableStateOf(false) }
    var upNextCountdownSeconds by
        remember(request.itemId, request.streamUrl) { mutableStateOf<Int?>(null) }
    var upNextCancelled by remember(request.itemId, request.streamUrl) { mutableStateOf(false) }
    var lastAutoSkippedSegment by
        remember(request.itemId, request.streamUrl) { mutableStateOf<PlayerSegmentInfo?>(null) }
    var autoAdvanceTriggered by
        remember(request.itemId, request.streamUrl) { mutableStateOf(false) }
    var shortcutFeedbackText by remember { mutableStateOf<String?>(null) }
    var lastNonBlankFeedback by remember { mutableStateOf("") }
    var shortcutFeedbackSeq by remember { mutableLongStateOf(0L) }
    val feedbackScope = androidx.compose.runtime.rememberCoroutineScope()

    fun showShortcutFeedback(message: String) {
        if (message.isNotBlank()) {
            lastNonBlankFeedback = message
        }
        shortcutFeedbackText = message
        shortcutFeedbackSeq++
    }

    LaunchedEffect(shortcutFeedbackSeq) {
        if (shortcutFeedbackSeq > 0L) {
            delay(1_200L)
            shortcutFeedbackText = null
        }
    }

    val isSeries = currentItem is FindroidEpisode || seasons.isNotEmpty() || onNextItem != null

    val currentState by rememberUpdatedState(state)
    val currentGesturesEnabled by rememberUpdatedState(gesturesEnabled)
    val currentGestureVbEnabled by rememberUpdatedState(gestureVbEnabled)
    val currentGestureSeekEnabled by rememberUpdatedState(gestureSeekEnabled)
    val currentGestureQuickSpeedEnabled by rememberUpdatedState(gestureQuickSpeedEnabled)
    val currentSyncPlaySummary by rememberUpdatedState(syncPlaySummary)
    val currentOnSyncPlaySeekTo by rememberUpdatedState(onSyncPlaySeekTo)
    val currentSeekBackMs by rememberUpdatedState(seekBackMs)
    val currentSeekForwardMs by rememberUpdatedState(seekForwardMs)
    val currentOnToggleFullscreen by rememberUpdatedState(onToggleFullscreen)

    fun shouldAutoSkipSegment(type: FindroidSegmentType): Boolean {
        if (autoSkipOnlyInPip) return false
        return when (type) {
            FindroidSegmentType.INTRO -> autoSkipIntro
            FindroidSegmentType.OUTRO -> autoSkipOutro
            FindroidSegmentType.RECAP -> autoSkipRecap
            FindroidSegmentType.PREVIEW -> autoSkipPreview
            FindroidSegmentType.COMMERCIAL -> autoSkipCommercial
            FindroidSegmentType.UNKNOWN -> false
        }
    }

    fun shouldShowSkipButton(type: FindroidSegmentType): Boolean {
        val rawAutoSkip =
            when (type) {
                FindroidSegmentType.INTRO -> autoSkipIntro
                FindroidSegmentType.OUTRO -> autoSkipOutro
                FindroidSegmentType.RECAP -> autoSkipRecap
                FindroidSegmentType.PREVIEW -> autoSkipPreview
                FindroidSegmentType.COMMERCIAL -> autoSkipCommercial
                FindroidSegmentType.UNKNOWN -> false
            }
        val rawShowButton =
            when (type) {
                FindroidSegmentType.INTRO -> showSkipButtonIntro
                FindroidSegmentType.OUTRO -> showSkipButtonOutro
                FindroidSegmentType.RECAP -> showSkipButtonRecap
                FindroidSegmentType.PREVIEW -> showSkipButtonPreview
                FindroidSegmentType.COMMERCIAL -> showSkipButtonCommercial
                FindroidSegmentType.UNKNOWN -> false
            }
        return rawShowButton || (autoSkipOnlyInPip && rawAutoSkip)
    }

    fun togglePopup(type: DesktopPlayerPopupType) {
        if (activePopup == type) {
            activePopup = null
        } else {
            isSidePanelOpen = false
            activePopup = type
            if (type == DesktopPlayerPopupType.SETTINGS) {
                settingsSubPage = DesktopSettingsSubPage.MAIN
            }
        }
        lastInteraction++
    }

    fun openSidePanel(tab: DesktopPlayerNavTab? = null) {
        activePopup = null
        sidePanelMode = DesktopSidePanelMode.CONTENT
        val targetTab = tab ?: selectedNavTab
        selectedNavTab =
            if (!isSeries && targetTab == DesktopPlayerNavTab.EPISODES) {
                DesktopPlayerNavTab.CHAPTERS
            } else {
                targetTab
            }
        isSidePanelOpen = true
        lastInteraction++
    }

    fun openPlaybackInfoPanel() {
        activePopup = null
        sidePanelMode = DesktopSidePanelMode.PLAYBACK_INFO
        isSidePanelOpen = true
        lastInteraction++
    }

    fun handleBackAction() {
        when {
            activePopup == DesktopPlayerPopupType.SETTINGS &&
                settingsSubPage != DesktopSettingsSubPage.MAIN -> {
                settingsSubPage = DesktopSettingsSubPage.MAIN
            }
            activePopup != null -> activePopup = null
            isSidePanelOpen -> isSidePanelOpen = false
            isFullscreen || state.isFullscreen -> onToggleFullscreen()
            else -> onClose()
        }
        lastInteraction++
    }

    fun applySleepTimer(mode: DesktopSleepTimerMode) {
        sleepTimerStatus =
            when (mode) {
                DesktopSleepTimerMode.Off -> DesktopSleepTimerStatus()
                is DesktopSleepTimerMode.Duration ->
                    DesktopSleepTimerStatus(
                        mode = mode,
                        remainingSeconds = mode.minutes * 60L,
                    )
                DesktopSleepTimerMode.EndOfMedia ->
                    DesktopSleepTimerStatus(
                        mode = mode,
                        remainingSeconds =
                            ((state.durationMs - state.positionMs).coerceAtLeast(0L)) / 1000L,
                    )
            }
        lastInteraction++
    }

    // Real sleep timer countdown pausing playback when it hits zero
    LaunchedEffect(sleepTimerStatus.mode, state.isPlaying, state.status) {
        when (val mode = sleepTimerStatus.mode) {
            DesktopSleepTimerMode.Off -> return@LaunchedEffect
            is DesktopSleepTimerMode.Duration -> {
                while (sleepTimerStatus.remainingSeconds > 0L) {
                    delay(1_000L)
                    sleepTimerStatus =
                        sleepTimerStatus.copy(
                            remainingSeconds =
                                (sleepTimerStatus.remainingSeconds - 1L).coerceAtLeast(0L),
                        )
                }
                controller.pause()
                sleepTimerStatus = DesktopSleepTimerStatus()
            }
            DesktopSleepTimerMode.EndOfMedia -> {
                if (state.status == PlaybackStatus.ENDED) {
                    controller.pause()
                    sleepTimerStatus = DesktopSleepTimerStatus()
                    return@LaunchedEffect
                }
                while (sleepTimerStatus.mode == mode) {
                    val remaining =
                        ((currentState.durationMs - currentState.positionMs).coerceAtLeast(0L)) /
                            1000L
                    sleepTimerStatus = sleepTimerStatus.copy(remainingSeconds = remaining)
                    if (
                        currentState.status == PlaybackStatus.ENDED ||
                            (currentState.durationMs > 0L &&
                                remaining == 0L &&
                                !currentState.isPlaying)
                    ) {
                        controller.pause()
                        sleepTimerStatus = DesktopSleepTimerStatus()
                        break
                    }
                    delay(1_000L)
                }
            }
        }
    }

    LaunchedEffect(isSeries) {
        if (!isSeries && selectedNavTab == DesktopPlayerNavTab.EPISODES) {
            selectedNavTab = DesktopPlayerNavTab.CHAPTERS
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

    LaunchedEffect(
        lastInteraction,
        state.isPlaying,
        activePopup,
        isSidePanelOpen,
        isScrubbing,
        isHoveringSeekBar,
        controlsTimeoutMs,
    ) {
        showHud = true
        if (
            state.isPlaying &&
                activePopup == null &&
                !isSidePanelOpen &&
                !isScrubbing &&
                !isHoveringSeekBar &&
                controlsTimeoutMs > 0L
        ) {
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
        autoSkipOnlyInPip,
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

    val playbackTrickplayBucket = state.positionMs / 10_000L
    LaunchedEffect(trickplayCache, playbackTrickplayBucket, trickplayEnabled) {
        if (trickplayEnabled) {
            trickplayCache?.updatePosition(state.positionMs)
        }
    }

    val trickplayBucketMs = trickplayInfo?.interval?.toLong()?.coerceAtLeast(500L) ?: 1000L
    val trickplayBucket = previewPositionMs / trickplayBucketMs
    LaunchedEffect(
        isPreviewing,
        trickplayBucket,
        trickplayEnabled,
        trickplayInfo,
        trickplayCache,
        onLoadTrickplayFrame,
    ) {
        if (
            !isPreviewing ||
                !trickplayEnabled ||
                trickplayInfo == null ||
                (trickplayCache == null && onLoadTrickplayFrame == null)
        ) {
            asyncTrickplayFrame = null
            return@LaunchedEffect
        }
        trickplayCache?.updatePosition(previewPositionMs)
        val cached = trickplayCache?.getCachedThumbnail(previewPositionMs)
        if (cached != null) {
            asyncTrickplayFrame = cached
        } else {
            val loaded =
                trickplayCache?.getThumbnail(previewPositionMs)
                    ?: onLoadTrickplayFrame?.invoke(previewPositionMs)
            if (loaded != null) {
                asyncTrickplayFrame = loaded
            }
        }
    }

    LaunchedEffect(state.activeSegment, showHud, skipButtonDurationSeconds, autoSkipOnlyInPip) {
        skipButtonTimedOut = false
        val seg = state.activeSegment ?: return@LaunchedEffect
        if (
            skipButtonDurationSeconds > 0L &&
                !showHud &&
                !shouldAutoSkipSegment(seg.type) &&
                shouldShowSkipButton(seg.type)
        ) {
            delay(skipButtonDurationSeconds * 1000L)
            skipButtonTimedOut = true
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
        upNextCancelled,
        onNextItem,
    ) {
        if (
            autoAdvanceTriggered ||
                upNextCancelled ||
                !autoplayNext ||
                !hasNextItem ||
                onNextItem == null ||
                state.currentRequest?.streamUrl != request.streamUrl
        ) {
            if (upNextCancelled) upNextCountdownSeconds = null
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
        if (state.status == PlaybackStatus.ENDED) {
            if (sleepTimerStatus.mode == DesktopSleepTimerMode.EndOfMedia) {
                controller.pause()
                sleepTimerStatus = DesktopSleepTimerStatus()
                return@LaunchedEffect
            }
            upNextCountdownSeconds = null
            autoAdvanceTriggered = true
            onNextItem()
        } else if (reachedThreshold && upNextCountdownSeconds == null) {
            if (sleepTimerStatus.mode == DesktopSleepTimerMode.EndOfMedia) {
                return@LaunchedEffect
            }
            val startSecs = ((state.durationMs - state.positionMs) / 1000L).toInt().coerceAtLeast(1)
            upNextCountdownSeconds = startSecs
        }
    }

    LaunchedEffect(upNextCountdownSeconds != null, upNextCancelled, onNextItem) {
        if (upNextCountdownSeconds == null || upNextCancelled || onNextItem == null) {
            return@LaunchedEffect
        }
        while (!upNextCancelled && (upNextCountdownSeconds ?: 0) > 0) {
            delay(1_000L)
            val next = (upNextCountdownSeconds ?: 1) - 1
            upNextCountdownSeconds = next
        }
        if (!upNextCancelled && !autoAdvanceTriggered && (upNextCountdownSeconds ?: 1) <= 0) {
            autoAdvanceTriggered = true
            upNextCountdownSeconds = null
            onNextItem()
        }
    }

    val panelProgress by
        animateFloatAsState(
            targetValue = if (isSidePanelOpen) 1f else 0f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "desktopPanelProgress",
        )
    val effectiveFullscreen = isFullscreen || state.isFullscreen
    val isShrunkOrAnimating = isSidePanelOpen || panelProgress > 0.001f
    val showWindowControls = showHud || !state.isPlaying || activePopup != null || isSidePanelOpen
    val isHudVisible =
        showHud || !state.isPlaying || activePopup != null || isSidePanelOpen || isHoveringSeekBar

    // Hide the mouse cursor while playback HUD controls are auto-hidden (windowed & fullscreen).
    val blankCursor = remember {
        runCatching {
            val img = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
            Toolkit.getDefaultToolkit().createCustomCursor(img, Point(0, 0), "blank")
        }
            .getOrNull()
    }
    val hostWindow = windowScope?.window
    DisposableEffect(hostWindow, isHudVisible, blankCursor) {
        if (hostWindow != null && blankCursor != null) {
            if (!isHudVisible) {
                hostWindow.cursor = blankCursor
            } else {
                hostWindow.cursor = Cursor.getDefaultCursor()
            }
        }
        onDispose {
            if (hostWindow != null) {
                hostWindow.cursor = Cursor.getDefaultCursor()
            }
        }
    }

    LaunchedEffect(activePopup, isSidePanelOpen) { runCatching { focusRequester.requestFocus() } }

    BoxWithConstraints(
        modifier =
            Modifier.fillMaxSize()
                .background(Color.Black)
                .then(
                    if (!isHudVisible && blankCursor != null) {
                        Modifier.pointerHoverIcon(
                            PointerIcon(blankCursor),
                            overrideDescendants = true,
                        )
                    } else {
                        Modifier
                    },
                )
                .focusRequester(focusRequester)
                .focusable()
                .onPointerEvent(PointerEventType.Move) { event ->
                    val pos = event.changes.firstOrNull()?.position ?: Offset.Unspecified
                    // Ignore synthetic stationary Move events emitted by Skiko so HUD auto-hides.
                    if (
                        pos != Offset.Unspecified &&
                            (lastPointerPos == Offset.Unspecified ||
                                (pos - lastPointerPos).getDistance() > 4f)
                    ) {
                        lastPointerPos = pos
                        lastInteraction++
                    }
                }
                .onPointerEvent(PointerEventType.Scroll) { event ->
                    if (!currentGesturesEnabled || activePopup != null || isSidePanelOpen) {
                        return@onPointerEvent
                    }
                    val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (deltaY != 0f) {
                        val step = if (deltaY < 0f) 5 else -5
                        val nextVol = (currentState.volume + step).coerceIn(0, maxVolumePercent)
                        controller.setVolume(nextVol)
                        if (nextVol > 0 && currentState.isMuted) {
                            controller.setMuted(false)
                        }
                        lastInteraction++
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    lastInteraction++
                    val shift = event.isShiftPressed
                    val ctrl = event.isCtrlPressed || event.isMetaPressed
                    val seekTargetAction: (Long) -> Unit = { targetMs ->
                        val maxDur = state.durationMs.coerceAtLeast(0L)
                        val clamped =
                            if (maxDur > 0L) targetMs.coerceIn(0L, maxDur)
                            else targetMs.coerceAtLeast(0L)
                        if (onSyncPlaySeekTo != null) {
                            onSyncPlaySeekTo(clamped)
                        } else {
                            controller.seekTo(clamped)
                        }
                    }
                    when (event.key) {
                        Key.Spacebar,
                        Key.K -> {
                            if (onSyncPlayTogglePlayPause != null) {
                                onSyncPlayTogglePlayPause()
                            } else {
                                controller.togglePlayPause()
                            }
                            true
                        }
                        Key.DirectionLeft,
                        Key.J -> {
                            val step =
                                when {
                                    ctrl -> 60_000L
                                    shift -> 5_000L
                                    else -> seekBackMs
                                }
                            seekTargetAction(state.positionMs - step)
                            true
                        }
                        Key.DirectionRight,
                        Key.L -> {
                            val step =
                                when {
                                    ctrl -> 60_000L
                                    shift -> 5_000L
                                    else -> seekForwardMs
                                }
                            seekTargetAction(state.positionMs + step)
                            true
                        }
                        Key.DirectionUp -> {
                            val nextVol = (state.volume + 5).coerceIn(0, maxVolumePercent)
                            controller.setVolume(nextVol)
                            if (state.isMuted) controller.setMuted(false)
                            feedbackScope.launch {
                                showShortcutFeedback(
                                    getString(Res.string.player_osd_volume, nextVol),
                                )
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            val nextVol = (state.volume - 5).coerceIn(0, maxVolumePercent)
                            controller.setVolume(nextVol)
                            feedbackScope.launch {
                                showShortcutFeedback(
                                    getString(Res.string.player_osd_volume, nextVol),
                                )
                            }
                            true
                        }
                        Key.M -> {
                            val nextMuted = !state.isMuted
                            controller.toggleMute()
                            feedbackScope.launch {
                                showShortcutFeedback(
                                    getString(
                                        if (nextMuted) Res.string.player_osd_muted
                                        else Res.string.player_osd_unmuted,
                                    ),
                                )
                            }
                            true
                        }
                        Key.F,
                        Key.F11 -> {
                            onToggleFullscreen()
                            true
                        }
                        Key.P -> {
                            if (shift || ctrl) {
                                onEnterPip()
                            } else if (hasPreviousItem && onPreviousItem != null) {
                                onPreviousItem()
                            } else {
                                findAdjacentChapterPositionMs(
                                        state.chapters,
                                        state.positionMs,
                                        forward = false,
                                    )
                                    ?.let { seekTargetAction(it) }
                            }
                            true
                        }
                        Key.PageUp -> {
                            if (hasPreviousItem && onPreviousItem != null) {
                                onPreviousItem()
                            } else {
                                findAdjacentChapterPositionMs(
                                        state.chapters,
                                        state.positionMs,
                                        forward = false,
                                    )
                                    ?.let { seekTargetAction(it) }
                            }
                            true
                        }
                        Key.N,
                        Key.PageDown -> {
                            if (hasNextItem && onNextItem != null) {
                                onNextItem()
                            } else {
                                findAdjacentChapterPositionMs(
                                        state.chapters,
                                        state.positionMs,
                                        forward = true,
                                    )
                                    ?.let { seekTargetAction(it) }
                            }
                            true
                        }
                        Key.V -> {
                            val nextId =
                                nextCycleSubtitleTrackId(
                                    state.subtitleTracks,
                                    state.selectedSubtitleTrackId,
                                )
                            controller.selectSubtitleTrack(nextId)
                            val label = state.subtitleTracks.firstOrNull { it.id == nextId }?.title
                            feedbackScope.launch {
                                showShortcutFeedback(
                                    if (nextId == null || label.isNullOrBlank()) {
                                        getString(Res.string.player_osd_subtitles_off)
                                    } else {
                                        getString(Res.string.player_osd_subtitle_track, label)
                                    },
                                )
                            }
                            true
                        }
                        Key.B -> {
                            val nextId =
                                nextCycleAudioTrackId(
                                    state.audioTracks,
                                    state.selectedAudioTrackId,
                                )
                            if (nextId != null) {
                                controller.selectAudioTrack(nextId)
                                val label =
                                    state.audioTracks.firstOrNull { it.id == nextId }?.title
                                        ?: "#$nextId"
                                feedbackScope.launch {
                                    showShortcutFeedback(
                                        getString(Res.string.player_osd_audio_track, label),
                                    )
                                }
                            }
                            true
                        }
                        Key.A -> {
                            val nextMode = controller.cycleAspectRatioMode()
                            feedbackScope.launch {
                                val modeName =
                                    getString(
                                        when (nextMode) {
                                            AspectRatioMode.FIT -> Res.string.player_aspect_fit
                                            AspectRatioMode.CROP -> Res.string.player_aspect_crop
                                            AspectRatioMode.STRETCH ->
                                                Res.string.player_aspect_stretch
                                        },
                                    )
                                showShortcutFeedback(
                                    getString(Res.string.player_osd_aspect, modeName),
                                )
                            }
                            true
                        }
                        Key.G -> {
                            val nextDelay =
                                if (shift) 0L
                                else (state.subtitleDelayMs - 100L).coerceIn(-10_000L, 10_000L)
                            controller.setSubtitleDelay(nextDelay)
                            feedbackScope.launch {
                                showShortcutFeedback(
                                    getString(
                                        Res.string.player_osd_subtitle_delay,
                                        formatOsdSubtitleDelay(nextDelay),
                                    ),
                                )
                            }
                            true
                        }
                        Key.H -> {
                            val nextDelay =
                                if (shift) 0L
                                else (state.subtitleDelayMs + 100L).coerceIn(-10_000L, 10_000L)
                            controller.setSubtitleDelay(nextDelay)
                            feedbackScope.launch {
                                showShortcutFeedback(
                                    getString(
                                        Res.string.player_osd_subtitle_delay,
                                        formatOsdSubtitleDelay(nextDelay),
                                    ),
                                )
                            }
                            true
                        }
                        Key.Comma -> {
                            controller.stepFrame(forward = false)
                            feedbackScope.launch {
                                showShortcutFeedback(getString(Res.string.player_osd_frame_prev))
                            }
                            true
                        }
                        Key.Period -> {
                            controller.stepFrame(forward = true)
                            feedbackScope.launch {
                                showShortcutFeedback(getString(Res.string.player_osd_frame_next))
                            }
                            true
                        }
                        Key.C -> {
                            if (
                                isSidePanelOpen &&
                                    sidePanelMode == DesktopSidePanelMode.CONTENT &&
                                    selectedNavTab == DesktopPlayerNavTab.CHAPTERS
                            ) {
                                isSidePanelOpen = false
                            } else {
                                openSidePanel(DesktopPlayerNavTab.CHAPTERS)
                            }
                            true
                        }
                        Key.E -> {
                            if (!isSeries) {
                                false
                            } else if (
                                isSidePanelOpen &&
                                    sidePanelMode == DesktopSidePanelMode.CONTENT &&
                                    selectedNavTab == DesktopPlayerNavTab.EPISODES
                            ) {
                                isSidePanelOpen = false
                                true
                            } else {
                                openSidePanel(DesktopPlayerNavTab.EPISODES)
                                true
                            }
                        }
                        Key.I -> {
                            if (
                                isSidePanelOpen &&
                                    sidePanelMode == DesktopSidePanelMode.CONTENT &&
                                    selectedNavTab == DesktopPlayerNavTab.INFO
                            ) {
                                isSidePanelOpen = false
                            } else {
                                openSidePanel(DesktopPlayerNavTab.INFO)
                            }
                            true
                        }
                        Key.D -> {
                            if (
                                isSidePanelOpen &&
                                    sidePanelMode == DesktopSidePanelMode.PLAYBACK_INFO
                            ) {
                                isSidePanelOpen = false
                            } else {
                                openPlaybackInfoPanel()
                            }
                            true
                        }
                        Key.LeftBracket,
                        Key.Minus -> {
                            if (syncPlaySummary == null) {
                                val nextSpeed = (state.speed - 0.25f).coerceIn(0.25f, 4.0f)
                                controller.setSpeed(nextSpeed)
                                feedbackScope.launch {
                                    showShortcutFeedback(
                                        getString(
                                            Res.string.player_osd_speed,
                                            nextSpeed.toString(),
                                        ),
                                    )
                                }
                            }
                            true
                        }
                        Key.RightBracket,
                        Key.Equals -> {
                            if (syncPlaySummary == null) {
                                val nextSpeed = (state.speed + 0.25f).coerceIn(0.25f, 4.0f)
                                controller.setSpeed(nextSpeed)
                                feedbackScope.launch {
                                    showShortcutFeedback(
                                        getString(
                                            Res.string.player_osd_speed,
                                            nextSpeed.toString(),
                                        ),
                                    )
                                }
                            }
                            true
                        }
                        Key.Backspace -> {
                            if (shift) {
                                controller.setSubtitleDelay(0L)
                                feedbackScope.launch {
                                    showShortcutFeedback(
                                        getString(
                                            Res.string.player_osd_subtitle_delay,
                                            formatOsdSubtitleDelay(0L),
                                        ),
                                    )
                                }
                            } else if (syncPlaySummary == null) {
                                controller.setSpeed(1.0f)
                                feedbackScope.launch {
                                    showShortcutFeedback(
                                        getString(Res.string.player_osd_speed, "1.0"),
                                    )
                                }
                            }
                            true
                        }
                        Key.S -> {
                            if (syncPlaySummary == null && state.activeSegment != null) {
                                controller.skipActiveSegment()
                                true
                            } else {
                                false
                            }
                        }
                        Key.Zero,
                        Key.One,
                        Key.Two,
                        Key.Three,
                        Key.Four,
                        Key.Five,
                        Key.Six,
                        Key.Seven,
                        Key.Eight,
                        Key.Nine -> {
                            val digit =
                                when (event.key) {
                                    Key.Zero -> 0
                                    Key.One -> 1
                                    Key.Two -> 2
                                    Key.Three -> 3
                                    Key.Four -> 4
                                    Key.Five -> 5
                                    Key.Six -> 6
                                    Key.Seven -> 7
                                    Key.Eight -> 8
                                    else -> 9
                                }
                            computePercentageSeekPositionMs(state.durationMs, digit)?.let { target
                                ->
                                seekTargetAction(target)
                                feedbackScope.launch {
                                    showShortcutFeedback(
                                        getString(Res.string.player_osd_seek_percent, digit * 10),
                                    )
                                }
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
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val density = LocalDensity.current
        val screenWidthPx = with(density) { screenWidth.roundToPx() }.coerceAtLeast(1)
        val screenHeightPx = with(density) { screenHeight.roundToPx() }.coerceAtLeast(1)
        val effectiveSidePanelWidth =
            minOf(SidePanelWidth, (screenWidth * 0.48f).coerceAtLeast(300.dp))
        val isCompactWidth = screenWidth < 760.dp

        // Drive libmpv software buffer strictly from stable outer viewport dimensions so opening,
        // closing, or switching tabs inside the side panel never reallocates video buffers.
        LaunchedEffect(screenWidthPx, screenHeightPx) {
            containerWidthPx = screenWidthPx
            controller.setViewportSize(screenWidthPx, screenHeightPx)
        }

        val effectiveSourceW = sourceWidth?.takeIf { it > 0 } ?: state.stats.width
        val effectiveSourceH = sourceHeight?.takeIf { it > 0 } ?: state.stats.height
        val videoAspectRatio =
            remember(effectiveSourceW, effectiveSourceH) {
                if (effectiveSourceW != null && effectiveSourceH != null && effectiveSourceH > 0) {
                    (effectiveSourceW.toFloat() / effectiveSourceH.toFloat()).coerceIn(0.5f, 3.5f)
                } else {
                    16f / 9f
                }
            }

        val minTitleTopPadding = if (hasWindowControls) 48.dp else 24.dp
        val titleContentHeight = if (!request.subtitle.isNullOrBlank()) 52.dp else 32.dp
        val reservedTopHeight = minTitleTopPadding + titleContentHeight + 16.dp
        val bottomControllerPadding = 20.dp
        val controllerContentHeight = 112.dp
        val reservedBottomHeight = bottomControllerPadding + controllerContentHeight + 32.dp

        val (shrunkVideoWidth, shrunkVideoHeight) =
            remember(
                screenWidth,
                screenHeight,
                videoAspectRatio,
                reservedTopHeight,
                reservedBottomHeight,
            ) {
                val maxW = (screenWidth - effectiveSidePanelWidth - 32.dp).coerceAtLeast(0.dp)
                val maxH =
                    (screenHeight - reservedTopHeight - reservedBottomHeight).coerceAtLeast(0.dp)
                if (videoAspectRatio > 0f && maxW.value > 0f && maxH.value > 0f) {
                    val containerRatio = maxW.value / maxH.value
                    if (containerRatio > videoAspectRatio) {
                        (maxH * videoAspectRatio) to maxH
                    } else {
                        maxW to (maxW / videoAspectRatio)
                    }
                } else {
                    maxW to maxH
                }
            }

        val (fullVideoWidth, fullVideoHeight) =
            remember(screenWidth, screenHeight, videoAspectRatio, state.aspectRatioMode) {
                when (state.aspectRatioMode) {
                    AspectRatioMode.STRETCH -> screenWidth to screenHeight
                    AspectRatioMode.CROP -> {
                        val containerRatio =
                            screenWidth.value / screenHeight.value.coerceAtLeast(1f)
                        if (containerRatio > videoAspectRatio) {
                            screenWidth to (screenWidth / videoAspectRatio)
                        } else {
                            (screenHeight * videoAspectRatio) to screenHeight
                        }
                    }
                    AspectRatioMode.FIT -> {
                        val containerRatio =
                            screenWidth.value / screenHeight.value.coerceAtLeast(1f)
                        if (containerRatio > videoAspectRatio) {
                            (screenHeight * videoAspectRatio) to screenHeight
                        } else {
                            screenWidth to (screenWidth / videoAspectRatio)
                        }
                    }
                }
            }

        val targetWidth = if (isShrunkOrAnimating) shrunkVideoWidth else screenWidth
        val targetHeight = if (isShrunkOrAnimating) shrunkVideoHeight else screenHeight

        val shrunkCenterX = (screenWidth - effectiveSidePanelWidth) / 2
        val shrunkCenterY =
            reservedTopHeight +
                ((screenHeight - reservedTopHeight - reservedBottomHeight).coerceAtLeast(0.dp) / 2)
        val fullCenterX = screenWidth / 2
        val fullCenterY = screenHeight / 2

        val targetCenterX = if (isShrunkOrAnimating) shrunkCenterX else fullCenterX
        val targetCenterY = if (isShrunkOrAnimating) shrunkCenterY else fullCenterY

        val videoTop = targetCenterY - (targetHeight / 2)
        val titleTopPadding = maxOf(minTitleTopPadding, (videoTop - titleContentHeight) / 2)

        val ambientWidth = if (isShrunkOrAnimating) targetWidth + 600.dp else screenWidth
        val ambientHeight = if (isShrunkOrAnimating) targetHeight + 600.dp else screenHeight
        val ambientVideoMargin = if (isShrunkOrAnimating) 300.dp else 0.dp

        val hasBlackBars =
            hasDesktopAmbientBlackBars(
                containerWidthDp = screenWidth.value,
                containerHeightDp = screenHeight.value,
                videoAspectRatio = videoAspectRatio,
                isFitMode = state.aspectRatioMode == AspectRatioMode.FIT,
                isShrunkOrAnimating = isShrunkOrAnimating,
            )
        val isAmbientActive = ambientModeEnabled && !state.isPipActive && hasBlackBars

        val startScaleX =
            if (shrunkVideoWidth.value > 0f) fullVideoWidth.value / shrunkVideoWidth.value else 1f
        val startScaleY =
            if (shrunkVideoHeight.value > 0f) fullVideoHeight.value / shrunkVideoHeight.value
            else 1f
        val startTransX = with(density) { (fullCenterX - shrunkCenterX).toPx() }
        val startTransY = with(density) { (fullCenterY - shrunkCenterY).toPx() }

        // 1. Live Ambient Mode layer sampling libmpv frames (matching Android Tablet PlayerScreen)
        if (!state.isPipActive) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier.requiredSize(ambientWidth, ambientHeight)
                            .offset(
                                x = targetCenterX - fullCenterX,
                                y = targetCenterY - fullCenterY,
                            )
                            .graphicsLayer {
                                val p = panelProgress
                                if (isShrunkOrAnimating) {
                                    scaleX = startScaleX + (1f - startScaleX) * p
                                    scaleY = startScaleY + (1f - startScaleY) * p
                                    translationX = startTransX * (1f - p)
                                    translationY = startTransY * (1f - p)
                                }
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    val videoFrameRate =
                        remember(state.stats.fps, activeMediaSource) {
                            state.stats.fps?.toFloat()?.takeIf { it > 0f }
                                ?: activeMediaSource
                                    ?.mediaStreams
                                    ?.firstOrNull { it.type == FindroidMediaStreamType.VIDEO }
                                    ?.frameRate
                                    ?.takeIf { it > 0f }
                        }
                    DesktopAmbientPlayerBackground(
                        controller = controller,
                        isPlaying = state.isPlaying,
                        enabled = isAmbientActive,
                        blackBorderAlpha = computeDesktopAmbientBorderAlpha(panelProgress),
                        videoMargin = ambientVideoMargin,
                        videoFrameRate = videoFrameRate,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // 2. Single persistent libmpv video surface transformed smoothly via graphicsLayer
        if (!state.isPipActive) {
            val videoCornerRadius = 24.dp * panelProgress
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier.size(targetWidth, targetHeight)
                            .offset(
                                x = targetCenterX - fullCenterX,
                                y = targetCenterY - fullCenterY,
                            )
                            .graphicsLayer {
                                val p = panelProgress
                                if (isShrunkOrAnimating) {
                                    scaleX = startScaleX + (1f - startScaleX) * p
                                    scaleY = startScaleY + (1f - startScaleY) * p
                                    translationX = startTransX * (1f - p)
                                    translationY = startTransY * (1f - p)
                                }
                            }
                            .then(
                                if (videoCornerRadius > 0.dp) {
                                    Modifier.clip(RoundedCornerShape(videoCornerRadius))
                                } else {
                                    Modifier
                                },
                            ),
                ) {
                    DesktopMpvVideoSurface(
                        controller = controller,
                        aspectRatioMode =
                            if (isShrunkOrAnimating) AspectRatioMode.FIT else state.aspectRatioMode,
                        manageViewportSize = false,
                        modifier =
                            Modifier.fillMaxSize()
                                .pointerInput(activePopup, isSidePanelOpen) {
                                    detectTapGestures(
                                        onTap = {
                                            when {
                                                isSidePanelOpen -> isSidePanelOpen = false
                                                activePopup != null -> activePopup = null
                                                showHud && state.isPlaying -> showHud = false
                                                else -> showHud = true
                                            }
                                            lastInteraction++
                                        },
                                        onPress = {
                                            if (
                                                isSidePanelOpen ||
                                                    !currentGesturesEnabled ||
                                                    !currentGestureQuickSpeedEnabled ||
                                                    !currentSyncPlaySummary.isNullOrBlank() ||
                                                    activePopup != null
                                            ) {
                                                return@detectTapGestures
                                            }
                                            var activated = false
                                            try {
                                                val releasedEarly =
                                                    withTimeoutOrNull(350L) {
                                                        tryAwaitRelease()
                                                    }
                                                if (releasedEarly == null) {
                                                    activated = true
                                                    preQuickSpeed = currentState.speed
                                                    isQuickSpeedActive = true
                                                    controller.setSpeed(2.0f)
                                                    tryAwaitRelease()
                                                }
                                            } finally {
                                                if (activated) {
                                                    isQuickSpeedActive = false
                                                    controller.setSpeed(preQuickSpeed)
                                                }
                                            }
                                        },
                                        onDoubleTap = { offset ->
                                            if (
                                                isSidePanelOpen ||
                                                    !currentGesturesEnabled ||
                                                    !currentGestureSeekEnabled ||
                                                    activePopup != null
                                            ) {
                                                return@detectTapGestures
                                            }
                                            val w = containerWidthPx.toFloat().coerceAtLeast(1f)
                                            val seekCb = currentOnSyncPlaySeekTo
                                            when {
                                                offset.x < w / 3f -> {
                                                    if (seekCb != null) {
                                                        seekCb(
                                                            (currentState.positionMs -
                                                                    currentSeekBackMs)
                                                                .coerceAtLeast(0L),
                                                        )
                                                    } else {
                                                        controller.seekBy(-currentSeekBackMs)
                                                    }
                                                }
                                                offset.x > w * 2f / 3f -> {
                                                    if (seekCb != null) {
                                                        val maxDur =
                                                            currentState.durationMs.coerceAtLeast(
                                                                0L,
                                                            )
                                                        val raw =
                                                            currentState.positionMs +
                                                                currentSeekForwardMs
                                                        seekCb(
                                                            if (maxDur > 0L) {
                                                                raw.coerceAtMost(maxDur)
                                                            } else {
                                                                raw
                                                            },
                                                        )
                                                    } else {
                                                        controller.seekBy(currentSeekForwardMs)
                                                    }
                                                }
                                                else -> currentOnToggleFullscreen()
                                            }
                                            lastInteraction++
                                        },
                                    )
                                }
                                .pointerInput(activePopup, isSidePanelOpen) {
                                    detectVerticalDragGestures(
                                        onDragStart = { volumeDragRemainder = 0f },
                                        onVerticalDrag = { change, dragAmount ->
                                            if (
                                                isSidePanelOpen ||
                                                    !currentGesturesEnabled ||
                                                    !currentGestureVbEnabled ||
                                                    activePopup != null
                                            ) {
                                                return@detectVerticalDragGestures
                                            }
                                            if (
                                                change.type == PointerType.Touch &&
                                                    change.position.x > containerWidthPx / 2f
                                            ) {
                                                change.consume()
                                                volumeDragRemainder += (-dragAmount / 3.5f)
                                                val delta = volumeDragRemainder.toInt()
                                                if (delta != 0) {
                                                    volumeDragRemainder -= delta
                                                    val nextVol =
                                                        (currentState.volume + delta).coerceIn(
                                                            0,
                                                            maxVolumePercent,
                                                        )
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
            }
        }

        // Non-blocking top drag strip sits behind HUD, Back button, and window controls.
        if (onMinimizeWindow != null && onToggleMaximizeWindow != null && onCloseWindow != null) {
            DesktopWindowDragArea(
                window = windowScope?.window,
                isDraggable = !effectiveFullscreen,
                onDoubleClick = onToggleMaximizeWindow,
                onBeginDragFromMaximized = onBeginDragFromMaximized,
                onSnapMaximize = onSnapMaximize,
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(start = 88.dp, end = 152.dp)
                        .height(52.dp),
            ) {}
        }

        // 3. Shrunk-mode chrome (centered title above video + seeker & 5 playback controls below)
        AnimatedVisibility(
            visible = isSidePanelOpen,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize().padding(end = effectiveSidePanelWidth),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier =
                        Modifier.align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = titleTopPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = request.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    if (!request.subtitle.isNullOrBlank()) {
                        Text(
                            text = request.subtitle.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isPreviewing,
                    enter =
                        fadeIn(tween(180)) +
                            scaleIn(initialScale = 0.9f, animationSpec = tween(180)),
                    exit =
                        fadeOut(tween(150)) +
                            scaleOut(targetScale = 0.9f, animationSpec = tween(150)),
                    modifier =
                        Modifier.align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(
                                start = 24.dp,
                                end = 24.dp,
                                bottom = bottomControllerPadding + 92.dp,
                            ),
                ) {
                    DesktopSeekPreviewCard(
                        positionMs = displayedPreviewPosMs,
                        anchorX = displayedPreviewTouchX,
                        chapters = state.chapters,
                        segments = state.segments,
                        segmentColors = segmentColors,
                        trickplayInfo = if (trickplayEnabled) trickplayInfo else null,
                        trickplayFrame = if (trickplayEnabled) displayedTrickplayFrame else null,
                        showThumbnail =
                            trickplayEnabled &&
                                trickplayCache?.hasThumbnails != false &&
                                trickplayInfo != null &&
                                trickplayInfo.thumbnailCount > 0,
                        videoAspectRatio = videoAspectRatio,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Column(
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(
                                start = 24.dp,
                                end = 24.dp,
                                bottom = bottomControllerPadding,
                            ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DesktopVideoPlayerSeeker(
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        bufferedPositionMs = state.bufferedPositionMs,
                        chapters = state.chapters,
                        showChapterMarkers = showChapterMarkers,
                        segments = state.segments,
                        segmentColors = segmentColors,
                        isBuffering = state.isBuffering || state.status == PlaybackStatus.LOADING,
                        isScrubbing = isScrubbing,
                        isPreviewing = isPreviewing,
                        scrubPositionMs = scrubPositionMs,
                        isSeries = isSeries,
                        onSeek = { fraction ->
                            val target = (fraction * state.durationMs.coerceAtLeast(1L)).toLong()
                            if (onSyncPlaySeekTo != null) {
                                onSyncPlaySeekTo(target)
                            } else {
                                controller.seekTo(target)
                            }
                            lastInteraction++
                        },
                        onScrubbingChanged = { scrubbing, posMs, touchX ->
                            isScrubbing = scrubbing
                            scrubPositionMs = posMs
                            scrubTouchX = touchX
                            lastInteraction++
                        },
                        onHoverChanged = { hovering, posMs, hoverX ->
                            isHoveringSeekBar = hovering
                            if (hovering) {
                                hoverPositionMs = posMs
                                hoverTouchX = hoverX
                                lastInteraction++
                            }
                        },
                        onOpenChapters = { selectedNavTab = DesktopPlayerNavTab.CHAPTERS },
                    )
                    DesktopPlaybackControlsRow(
                        isPlaying = state.isPlaying,
                        isBuffering = state.isBuffering || state.status == PlaybackStatus.LOADING,
                        seekBackMs = seekBackMs,
                        seekForwardMs = seekForwardMs,
                        hasPreviousItem = hasPreviousItem,
                        hasNextItem = hasNextItem,
                        onPlayPause = {
                            if (onSyncPlayTogglePlayPause != null) {
                                onSyncPlayTogglePlayPause()
                            } else {
                                controller.togglePlayPause()
                            }
                            lastInteraction++
                        },
                        onSeekRelative = { delta ->
                            if (onSyncPlaySeekTo != null) {
                                val maxDur = state.durationMs.coerceAtLeast(0L)
                                val target =
                                    (state.positionMs + delta).coerceAtLeast(0L).let {
                                        if (maxDur > 0L) it.coerceAtMost(maxDur) else it
                                    }
                                onSyncPlaySeekTo(target)
                            } else {
                                controller.seekBy(delta)
                            }
                            lastInteraction++
                        },
                        onPreviousItem = onPreviousItem,
                        onNextItem = onNextItem,
                        playButtonSize = 56.dp,
                        secondaryButtonSize = 44.dp,
                    )
                }
            }
        }

        // 4. Normal fullscreen overlays (hidden while Side Panel is open)
        if (!isSidePanelOpen) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Error overlay card
                if (state.status == PlaybackStatus.ERROR) {
                    Surface(
                        shape = CentralShapes.LargeCard,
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

                // Auto-hiding v4 HUD (unobstructed center!)
                DesktopPlayerHudContent(
                    title = request.title,
                    subtitle = request.subtitle,
                    state = state,
                    isVisible =
                        showHud || !state.isPlaying || activePopup != null || isHoveringSeekBar,
                    isFullscreen = effectiveFullscreen,
                    isScrubbing = isScrubbing,
                    scrubPositionMs = scrubPositionMs,
                    scrubTouchX = scrubTouchX,
                    isHoveringSeekBar = isHoveringSeekBar,
                    hoverPositionMs = hoverPositionMs,
                    hoverTouchX = hoverTouchX,
                    previewPositionMs = displayedPreviewPosMs,
                    previewTouchX = displayedPreviewTouchX,
                    trickplayInfo = if (trickplayEnabled) trickplayInfo else null,
                    trickplayFrame = if (trickplayEnabled) displayedTrickplayFrame else null,
                    showTrickplayThumbnail =
                        trickplayEnabled &&
                            trickplayCache?.hasThumbnails != false &&
                            trickplayInfo != null &&
                            trickplayInfo.thumbnailCount > 0,
                    videoAspectRatio = videoAspectRatio,
                    showChapterMarkers = showChapterMarkers,
                    segmentColors = segmentColors,
                    seekBackMs = seekBackMs,
                    seekForwardMs = seekForwardMs,
                    selectedQualityKey = selectedQualityKey,
                    availableQualityKeys = availableQualityKeys,
                    sourceWidth = effectiveSourceW,
                    sourceHeight = effectiveSourceH,
                    maxBitrateKbps = maxBitrateKbps,
                    onSelectQuality = { key -> onSelectQuality(key) },
                    isSeries = isSeries,
                    activePopup = activePopup,
                    settingsSubPage = settingsSubPage,
                    isAmbientModeEnabled = ambientModeEnabled,
                    isSubtitleOptionsExpanded = isSubtitleOptionsExpanded,
                    sleepTimerStatus = sleepTimerStatus,
                    syncPlaySummary = syncPlaySummary,
                    syncPlayTelemetrySummary = syncPlayTelemetrySummary,
                    hasPreviousItem = hasPreviousItem,
                    hasNextItem = hasNextItem,
                    onBack = ::handleBackAction,
                    onTogglePlayPause = {
                        if (onSyncPlayTogglePlayPause != null) {
                            onSyncPlayTogglePlayPause()
                        } else {
                            controller.togglePlayPause()
                        }
                        lastInteraction++
                    },
                    onSeekBy = { delta ->
                        if (onSyncPlaySeekTo != null) {
                            val maxDur = state.durationMs.coerceAtLeast(0L)
                            val target =
                                (state.positionMs + delta).coerceAtLeast(0L).let {
                                    if (maxDur > 0L) it.coerceAtMost(maxDur) else it
                                }
                            onSyncPlaySeekTo(target)
                        } else {
                            controller.seekBy(delta)
                        }
                        lastInteraction++
                    },
                    onSeekProgress = { fraction ->
                        val target = (fraction * state.durationMs.coerceAtLeast(1L)).toLong()
                        if (onSyncPlaySeekTo != null) {
                            onSyncPlaySeekTo(target)
                        } else {
                            controller.seekTo(target)
                        }
                        lastInteraction++
                    },
                    onScrubbingChanged = { scrubbing, posMs, touchX ->
                        isScrubbing = scrubbing
                        scrubPositionMs = posMs
                        scrubTouchX = touchX
                        lastInteraction++
                    },
                    onHoverChanged = { hovering, posMs, hoverX ->
                        isHoveringSeekBar = hovering
                        if (hovering) {
                            hoverPositionMs = posMs
                            hoverTouchX = hoverX
                            lastInteraction++
                        }
                    },
                    onVolumeChange = { ratio ->
                        val volPercent = (ratio * 100f).roundToInt().coerceIn(0, maxVolumePercent)
                        controller.setVolume(volPercent)
                        if (volPercent > 0 && state.isMuted) {
                            controller.setMuted(false)
                        }
                        lastInteraction++
                    },
                    maxVolume = maxVolumePercent / 100f,
                    onToggleMute = {
                        controller.toggleMute()
                        lastInteraction++
                    },
                    onToggleFullscreen = onToggleFullscreen,
                    onEnterPip = onEnterPip,
                    onTogglePopup = ::togglePopup,
                    onDismissPopup = { activePopup = null },
                    onSettingsSubPageChange = { settingsSubPage = it },
                    onOpenChapters = { openSidePanel(DesktopPlayerNavTab.CHAPTERS) },
                    onOpenInfo = { openSidePanel(DesktopPlayerNavTab.INFO) },
                    onOpenPlaybackInfo = ::openPlaybackInfoPanel,
                    onSelectAudio = { id -> controller.selectAudioTrack(id) },
                    onSelectSubtitle = { id -> controller.selectSubtitleTrack(id) },
                    onToggleSubtitleOptions = {
                        isSubtitleOptionsExpanded = !isSubtitleOptionsExpanded
                    },
                    onSubtitleDelayChange = { controller.setSubtitleDelay(it) },
                    onLoadExternalSubtitle = {
                        val file = pickExternalSubtitleFile()
                        if (file != null) {
                            controller.addExternalSubtitle(file.absolutePath)
                        }
                    },
                    onSelectDialogueBoost = { level -> controller.setDialogueBoostLevel(level) },
                    onSelectSpeed = { speed -> controller.setSpeed(speed) },
                    onSelectAspectRatio = { mode -> controller.setAspectRatioMode(mode) },
                    onAmbientModeToggle = onAmbientModeToggle,
                    onSelectSleepTimer = ::applySleepTimer,
                    onOpenSleepTimer = {
                        isSidePanelOpen = false
                        activePopup = DesktopPlayerPopupType.SETTINGS
                        settingsSubPage = DesktopSettingsSubPage.SLEEP_TIMER
                        lastInteraction++
                    },
                    onOpenSyncPlay = {
                        if (onOpenSyncPlayPanel != null) {
                            onOpenSyncPlayPanel()
                        }
                    },
                    onPreviousItem = onPreviousItem,
                    onNextItem = onNextItem,
                    reserveWindowControlsSpace = hasWindowControls && !effectiveFullscreen,
                    isCompactWidth = isCompactWidth,
                )

                // SyncPlay status / notification glass banner pill
                AnimatedVisibility(
                    visible = !syncPlayBannerMessage.isNullOrBlank() && !isQuickSpeedActive,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = GlassBackgroundColor,
                        border = GlassBorderStroke,
                        contentColor = Color.White,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_syncplay),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = syncPlayBannerMessage.orEmpty(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Quick speed 2.0x indicator pill
                AnimatedVisibility(
                    visible = isQuickSpeedActive,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        contentColor = Color.White,
                    ) {
                        Text(
                            text = stringResource(Res.string.player_quick_speed_badge),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                // Floating Skip Intro / Outro / Recap / Preview / Commercial pill
                val skipBottomPadding by
                    animateDpAsState(
                        targetValue =
                            if (showHud || !state.isPlaying || activePopup != null) 148.dp
                            else 28.dp,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "skipPillBottom",
                    )
                val visibleSkipSegment =
                    state.activeSegment?.takeIf { seg ->
                        !shouldAutoSkipSegment(seg.type) &&
                            shouldShowSkipButton(seg.type) &&
                            (showHud || !skipButtonTimedOut)
                    }
                AnimatedVisibility(
                    visible =
                        visibleSkipSegment != null &&
                            activePopup == null &&
                            !isScrubbing &&
                            upNextCountdownSeconds == null,
                    enter =
                        fadeIn(tween(200)) +
                            scaleIn(initialScale = 0.9f, animationSpec = tween(200)),
                    exit =
                        fadeOut(tween(200)) +
                            scaleOut(targetScale = 0.9f, animationSpec = tween(200)),
                    modifier =
                        Modifier.align(Alignment.BottomEnd)
                            .padding(end = 24.dp, bottom = skipBottomPadding),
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
                        Button(
                            onClick = { controller.skipActiveSegment() },
                            shape = CircleShape,
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black,
                                ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Icon(
                                    painter = painterResource(Res.drawable.ic_skip_forward),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // Up Next countdown card
                AnimatedVisibility(
                    visible =
                        upNextCountdownSeconds != null &&
                            nextEpisode != null &&
                            activePopup == null &&
                            !isScrubbing,
                    enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.95f),
                    exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.95f),
                    modifier =
                        Modifier.align(Alignment.BottomEnd)
                            .padding(end = 28.dp, bottom = skipBottomPadding),
                ) {
                    val upcoming = nextEpisode
                    val remainingSecs = upNextCountdownSeconds ?: 0
                    if (upcoming != null) {
                        DesktopUpNextCard(
                            episode = upcoming,
                            secondsRemaining = remainingSecs,
                            onPlayNow = {
                                autoAdvanceTriggered = true
                                upNextCountdownSeconds = null
                                onNextItem?.invoke()
                            },
                            onCancel = {
                                upNextCancelled = true
                                upNextCountdownSeconds = null
                            },
                        )
                    }
                }
            }
        }

        // 5. Seamless 432.dp right SidePanel (transparent over live Ambient Mode, zero seam)
        AnimatedVisibility(
            visible = isSidePanelOpen,
            enter =
                slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it } +
                    fadeIn(tween(240)),
            exit =
                slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { it } +
                    fadeOut(tween(200)),
            modifier =
                Modifier.align(Alignment.CenterEnd)
                    .width(effectiveSidePanelWidth)
                    .fillMaxHeight()
                    .padding(
                        top = if (hasWindowControls && !effectiveFullscreen) 38.dp else 0.dp,
                    ),
        ) {
            when (sidePanelMode) {
                DesktopSidePanelMode.CONTENT ->
                    DesktopContentSidePanel(
                        isSeries = isSeries,
                        selectedTab = selectedNavTab,
                        onTabSelected = { selectedNavTab = it },
                        state = state,
                        currentItem = currentItem,
                        currentShow = currentShow,
                        repository = repository,
                        seasons = seasons,
                        selectedSeasonId = selectedSeasonId,
                        seasonEpisodes = seasonEpisodes,
                        onSelectSeason = onSelectSeason,
                        onSelectEpisode = { ep ->
                            isSidePanelOpen = false
                            onSelectEpisode(ep)
                        },
                        onPlayItem = { item ->
                            isSidePanelOpen = false
                            onPlayItem(item)
                        },
                        onOpenUrl = onOpenUrl,
                        onSeekChapter = { posMs ->
                            controller.seekTo(posMs)
                            isSidePanelOpen = false
                        },
                        onClose = { isSidePanelOpen = false },
                    )

                DesktopSidePanelMode.PLAYBACK_INFO ->
                    DesktopPlaybackInfoSidePanel(
                        state = state,
                        activeMediaSource = activeMediaSource,
                        isSyncPlayActive = isSyncPlayActive || !syncPlaySummary.isNullOrBlank(),
                        syncPlayTimeOffsetMs = syncPlayTimeOffsetMs,
                        syncPlayDriftMs = syncPlayDriftMs,
                        syncPlayIsCalibrated = syncPlayIsCalibrated,
                        syncPlaySyncMethod = syncPlaySyncMethod,
                        onClose = { isSidePanelOpen = false },
                    )
            }
        }

        // Transient keyboard shortcut OSD feedback pill
        AnimatedVisibility(
            visible = !shortcutFeedbackText.isNullOrBlank() && !isQuickSpeedActive,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 72.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = GlassBackgroundColor,
                border = GlassBorderStroke,
                contentColor = Color.White,
            ) {
                Text(
                    text = lastNonBlankFeedback,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        // Top-right window controls auto-hide with the player HUD (both windowed & fullscreen),
        // keeping an edge-flush corner hit proxy for the Close (×) button when visible.
        if (onMinimizeWindow != null && onToggleMaximizeWindow != null && onCloseWindow != null) {
            val cornerCloseInteractionSource = remember { MutableInteractionSource() }
            val isCornerCloseHovered by cornerCloseInteractionSource.collectIsHoveredAsState()
            AnimatedVisibility(
                visible = showWindowControls && !effectiveFullscreen,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Box {
                    // Transparent hit proxy reaching exact pixel (width-1, 0) so slamming the
                    // cursor
                    // into the top-end corner highlights and activates the inset × button.
                    Box(
                        modifier =
                            Modifier.align(Alignment.TopEnd)
                                .size(width = 54.dp, height = 50.dp)
                                .hoverable(cornerCloseInteractionSource)
                                .clickable(
                                    interactionSource = cornerCloseInteractionSource,
                                    indication = null,
                                    onClick = onCloseWindow,
                                ),
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = GlassBackgroundColor,
                        border = GlassBorderStroke,
                        modifier = Modifier.padding(top = 12.dp, end = 12.dp),
                    ) {
                        DesktopWindowControlButtons(
                            isMaximized = isWindowMaximized || effectiveFullscreen,
                            onMinimize = onMinimizeWindow,
                            onToggleMaximize = onToggleMaximizeWindow,
                            onCloseWindow = onCloseWindow,
                            lightContent = true,
                            externalCloseHovered = isCornerCloseHovered,
                            modifier = Modifier.padding(2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Cycles subtitle track selection: Off -> track 0 -> ... -> last -> Off. */
internal fun nextCycleSubtitleTrackId(tracks: List<PlayerTrackInfo>, currentId: Int?): Int? {
    if (tracks.isEmpty()) return null
    if (currentId == null) return tracks.first().id
    val idx = tracks.indexOfFirst { it.id == currentId }
    return if (idx < 0 || idx == tracks.lastIndex) null else tracks[idx + 1].id
}

/** Cycles audio track selection wrapping around to the first track. */
internal fun nextCycleAudioTrackId(tracks: List<PlayerTrackInfo>, currentId: Int?): Int? {
    if (tracks.isEmpty()) return null
    val idx = tracks.indexOfFirst { it.id == currentId }
    return if (idx < 0) tracks.first().id else tracks[(idx + 1) % tracks.size].id
}

/** Returns the previous or next chapter start timestamp in ms relative to [positionMs]. */
internal fun findAdjacentChapterPositionMs(
    chapters: List<PlayerChapterInfo>,
    positionMs: Long,
    forward: Boolean,
): Long? {
    if (chapters.isEmpty()) return null
    val sorted = chapters.map { it.startPositionMs }.sorted()
    return if (forward) {
        sorted.firstOrNull { it > positionMs + 500L }
    } else {
        sorted.lastOrNull { it < positionMs - 2_000L } ?: sorted.first()
    }
}

/** Computes target seek timestamp in ms for a `0`..`9` percentage jump shortcut. */
internal fun computePercentageSeekPositionMs(durationMs: Long, digit: Int): Long? {
    if (durationMs <= 0L || digit !in 0..9) return null
    return (durationMs * (digit * 10L)) / 100L
}

private fun formatOsdSubtitleDelay(delayMs: Long): String =
    if (delayMs == 0L) "0.00s" else String.format(Locale.ROOT, "%+.2fs", delayMs / 1000f)

private const val PLAYER_UI_LOG_TAG = "DesktopPlayerUI"

private fun pickExternalSubtitleFile(): File? = runCatching {
    val dialog = FileDialog(null as Frame?, "Select Subtitle File", FileDialog.LOAD)
    dialog.setFilenameFilter { _, name ->
        val lower = name.lowercase(Locale.ROOT)
        lower.endsWith(".srt") ||
            lower.endsWith(".vtt") ||
            lower.endsWith(".ass") ||
            lower.endsWith(".ssa") ||
            lower.endsWith(".sub")
    }
    dialog.isVisible = true
    val fileName = dialog.file ?: return@runCatching null
    val dir = dialog.directory ?: return@runCatching null
    File(dir, fileName)
        .takeIf { it.isFile }
        ?.also {
            Logger.i(PLAYER_UI_LOG_TAG, "Selected external subtitle file: ${it.name}")
        }
}
    .onFailure { Logger.w(PLAYER_UI_LOG_TAG, "Failed to open external subtitle picker", it) }
    .getOrNull()

@Composable
private fun DesktopPlayerHudContent(
    title: String,
    subtitle: String?,
    state: PlayerState,
    isVisible: Boolean,
    isFullscreen: Boolean,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    scrubTouchX: Float = 0f,
    isHoveringSeekBar: Boolean = false,
    hoverPositionMs: Long = 0L,
    hoverTouchX: Float = 0f,
    previewPositionMs: Long = if (isScrubbing) scrubPositionMs else hoverPositionMs,
    previewTouchX: Float = if (isScrubbing) scrubTouchX else hoverTouchX,
    trickplayInfo: FindroidTrickplayInfo? = null,
    trickplayFrame: DesktopTrickplayFrame? = null,
    showTrickplayThumbnail: Boolean = trickplayFrame != null,
    videoAspectRatio: Float? = null,
    showChapterMarkers: Boolean,
    segmentColors: Map<FindroidSegmentType, Color> = emptyMap(),
    seekBackMs: Long = 10_000L,
    seekForwardMs: Long = 15_000L,
    selectedQualityKey: String = "original",
    availableQualityKeys: List<String> =
        listOf("original", "auto", "1080p", "720p", "480p", "360p"),
    sourceWidth: Int? = null,
    sourceHeight: Int? = null,
    maxBitrateKbps: Int = 0,
    onSelectQuality: (String) -> Unit = {},
    isSeries: Boolean,
    activePopup: DesktopPlayerPopupType?,
    settingsSubPage: DesktopSettingsSubPage,
    isAmbientModeEnabled: Boolean,
    isSubtitleOptionsExpanded: Boolean,
    sleepTimerStatus: DesktopSleepTimerStatus,
    syncPlaySummary: String?,
    syncPlayTelemetrySummary: String? = null,
    hasPreviousItem: Boolean,
    hasNextItem: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekProgress: (Float) -> Unit,
    onScrubbingChanged: (Boolean, Long, Float) -> Unit,
    onHoverChanged: (Boolean, Long, Float) -> Unit = { _, _, _ -> },
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    maxVolume: Float = 1f,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onTogglePopup: (DesktopPlayerPopupType) -> Unit,
    onDismissPopup: () -> Unit,
    onSettingsSubPageChange: (DesktopSettingsSubPage) -> Unit,
    onOpenChapters: () -> Unit,
    onOpenInfo: () -> Unit = {},
    onOpenPlaybackInfo: () -> Unit = {},
    onSelectAudio: (Int) -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onToggleSubtitleOptions: () -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    onSelectDialogueBoost: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onAmbientModeToggle: (Boolean) -> Unit,
    onSelectSleepTimer: (DesktopSleepTimerMode) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenSyncPlay: () -> Unit,
    onPreviousItem: (() -> Unit)?,
    onNextItem: (() -> Unit)?,
    reserveWindowControlsSpace: Boolean = false,
    isCompactWidth: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isBuffering = state.isBuffering || state.status == PlaybackStatus.LOADING

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(220)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Vertical scrim gradients (ONLY in normal overlay mode; never over shrunk video)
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
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                            ),
                        ),
            )

            // Clean Top Bar: fixed top-left ← Back + Title; right side empty unless timer/SyncPlay
            DesktopPlayerTopBar(
                title = title,
                subtitle = subtitle,
                sleepTimerStatus = sleepTimerStatus,
                isPlaying = state.isPlaying,
                isBuffering = isBuffering,
                syncPlaySummary = syncPlaySummary,
                syncPlayTelemetrySummary = syncPlayTelemetrySummary,
                onBack = onBack,
                onOpenSleepTimer = onOpenSleepTimer,
                onOpenSyncPlay = onOpenSyncPlay,
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .padding(
                            start = 24.dp,
                            end = if (reserveWindowControlsSpace) 140.dp else 24.dp,
                            top = 20.dp,
                        ),
            )

            val isPreviewing = isScrubbing || isHoveringSeekBar

            // Floating Trickplay Preview Card directly above the seekbar (zero layout shift)
            AnimatedVisibility(
                visible = isPreviewing,
                enter =
                    fadeIn(tween(180)) + scaleIn(initialScale = 0.9f, animationSpec = tween(180)),
                exit =
                    fadeOut(tween(150)) + scaleOut(targetScale = 0.9f, animationSpec = tween(150)),
                modifier =
                    Modifier.align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 112.dp),
            ) {
                DesktopSeekPreviewCard(
                    positionMs = previewPositionMs,
                    anchorX = previewTouchX,
                    chapters = state.chapters,
                    segments = state.segments,
                    segmentColors = segmentColors,
                    trickplayInfo = trickplayInfo,
                    trickplayFrame = trickplayFrame,
                    showThumbnail = showTrickplayThumbnail,
                    videoAspectRatio = videoAspectRatio,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Bottom Control Deck: Seeker + Row(LEFT: Playback, RIGHT: Volume + Options pill)
            Column(
                modifier =
                    Modifier.fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DesktopVideoPlayerSeeker(
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    bufferedPositionMs = state.bufferedPositionMs,
                    chapters = state.chapters,
                    showChapterMarkers = showChapterMarkers,
                    segments = state.segments,
                    segmentColors = segmentColors,
                    isBuffering = isBuffering,
                    isScrubbing = isScrubbing,
                    isPreviewing = isPreviewing,
                    scrubPositionMs = scrubPositionMs,
                    isSeries = isSeries,
                    onSeek = onSeekProgress,
                    onScrubbingChanged = onScrubbingChanged,
                    onHoverChanged = onHoverChanged,
                    onOpenChapters = onOpenChapters,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Bottom-Left: 5 Playback Controls
                    DesktopPlaybackControlsRow(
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
                        playButtonSize = if (isCompactWidth) 42.dp else 48.dp,
                        secondaryButtonSize = if (isCompactWidth) 34.dp else 40.dp,
                    )

                    // Bottom-Right: Borderless M3 Expressive Volume Slider + 5-button pill
                    // (Settings LAST, no SidePanel button)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement =
                            Arrangement.spacedBy(if (isCompactWidth) 6.dp else 12.dp),
                    ) {
                        DesktopVolumeSlider(
                            volume = if (state.isMuted) 0f else state.volume / 100f,
                            onValueChange = onVolumeChange,
                            maxVolume = maxVolume,
                            isMuted = state.isMuted,
                            inactiveTrackColor =
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                            inactiveIconColor = Color.White.copy(alpha = 0.9f),
                            showExternalMuteButton = false,
                            onToggleMute = onToggleMute,
                            modifier = Modifier.width(if (isCompactWidth) 112.dp else 200.dp),
                        )

                        Row(
                            modifier =
                                Modifier.clip(CircleShape)
                                    .background(GlassBackgroundColor)
                                    .border(GlassBorderStroke, CircleShape)
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            BottomPillActionIcon(
                                icon =
                                    if (isFullscreen) Res.drawable.ic_fullscreen_exit
                                    else Res.drawable.ic_fullscreen,
                                contentDescription =
                                    stringResource(
                                        if (isFullscreen) Res.string.player_exit_fullscreen
                                        else Res.string.player_fullscreen,
                                    ),
                                active = false,
                                onClick = onToggleFullscreen,
                            )
                            BottomPillActionIcon(
                                icon = Res.drawable.ic_picture_in_picture,
                                contentDescription = stringResource(Res.string.player_pip),
                                active = false,
                                onClick = onEnterPip,
                            )
                            BottomPillActionIcon(
                                icon = Res.drawable.ic_closed_caption,
                                contentDescription = stringResource(Res.string.player_subtitles),
                                active = activePopup == DesktopPlayerPopupType.SUBTITLES,
                                onClick = { onTogglePopup(DesktopPlayerPopupType.SUBTITLES) },
                            )
                            BottomPillActionIcon(
                                icon = Res.drawable.ic_audio,
                                contentDescription = stringResource(Res.string.player_audio),
                                active = activePopup == DesktopPlayerPopupType.AUDIO,
                                onClick = { onTogglePopup(DesktopPlayerPopupType.AUDIO) },
                            )
                            // Settings MUST be last
                            BottomPillActionIcon(
                                icon = Res.drawable.ic_settings,
                                contentDescription = stringResource(Res.string.player_settings),
                                active = activePopup == DesktopPlayerPopupType.SETTINGS,
                                onClick = { onTogglePopup(DesktopPlayerPopupType.SETTINGS) },
                            )
                        }
                    }
                }
            }

            // Google Drive-style bottom-right floating popup overlapping the right side of the
            // seekbar and end-time pill
            AnimatedVisibility(
                visible = activePopup != null,
                enter =
                    fadeIn(tween(150)) + scaleIn(initialScale = 0.96f, animationSpec = tween(150)),
                exit =
                    fadeOut(tween(130)) + scaleOut(targetScale = 0.96f, animationSpec = tween(130)),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 76.dp),
            ) {
                activePopup?.let { popupType ->
                    DesktopPlayerPopupCard(
                        popupType = popupType,
                        settingsSubPage = settingsSubPage,
                        state = state,
                        isAmbientModeEnabled = isAmbientModeEnabled,
                        isSubtitleOptionsExpanded = isSubtitleOptionsExpanded,
                        sleepTimerStatus = sleepTimerStatus,
                        syncPlaySummary = syncPlaySummary,
                        isSeries = isSeries,
                        selectedQualityKey = selectedQualityKey,
                        availableQualityKeys = availableQualityKeys,
                        sourceWidth = sourceWidth,
                        sourceHeight = sourceHeight,
                        maxBitrateKbps = maxBitrateKbps,
                        onSelectQuality = onSelectQuality,
                        onBack = { onSettingsSubPageChange(DesktopSettingsSubPage.MAIN) },
                        onClose = onDismissPopup,
                        onNavigateSettings = onSettingsSubPageChange,
                        onOpenInfo = onOpenInfo,
                        onOpenPlaybackInfo = onOpenPlaybackInfo,
                        onOpenSyncPlay = onOpenSyncPlay,
                        onSelectAudio = onSelectAudio,
                        onSelectSubtitle = onSelectSubtitle,
                        onToggleSubtitleOptions = onToggleSubtitleOptions,
                        onSubtitleDelayChange = onSubtitleDelayChange,
                        onLoadExternalSubtitle = onLoadExternalSubtitle,
                        onSelectDialogueBoost = onSelectDialogueBoost,
                        onSelectSpeed = onSelectSpeed,
                        onSelectAspectRatio = onSelectAspectRatio,
                        onAmbientModeToggle = onAmbientModeToggle,
                        onSelectSleepTimer = onSelectSleepTimer,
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
    sleepTimerStatus: DesktopSleepTimerStatus,
    isPlaying: Boolean,
    isBuffering: Boolean,
    syncPlaySummary: String?,
    syncPlayTelemetrySummary: String? = null,
    onBack: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenSyncPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left: fixed circular 44.dp glass back arrow + Title & Subtitle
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

        // Right: empty by default; shows only active Sleep Timer and/or SyncPlay status pills
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sleepTimerStatus.isActive) {
                val isTimerPaused =
                    sleepTimerStatus.mode == DesktopSleepTimerMode.EndOfMedia &&
                        !isPlaying &&
                        !isBuffering
                val timerBg by
                    animateColorAsState(
                        targetValue =
                            if (isTimerPaused) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        label = "desktopSleepTimerBg",
                    )
                Surface(
                    onClick = onOpenSleepTimer,
                    shape = CircleShape,
                    color = timerBg,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter =
                                painterResource(
                                    if (isTimerPaused) Res.drawable.ic_sleep_timer_pause
                                    else Res.drawable.ic_sleep_timer,
                                ),
                            contentDescription = stringResource(Res.string.player_sleep_timer),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text =
                                if (
                                    sleepTimerStatus.remainingSeconds <= 0L &&
                                        sleepTimerStatus.mode == DesktopSleepTimerMode.EndOfMedia
                                ) {
                                    "--:--"
                                } else {
                                    formatDurationMs(sleepTimerStatus.remainingSeconds * 1000L)
                                },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (!syncPlaySummary.isNullOrBlank()) {
                Surface(
                    onClick = onOpenSyncPlay,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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
        }
    }
}

@Composable
private fun DesktopPlaybackControlsRow(
    isPlaying: Boolean,
    isBuffering: Boolean,
    seekBackMs: Long,
    seekForwardMs: Long,
    hasPreviousItem: Boolean,
    hasNextItem: Boolean,
    onPlayPause: () -> Unit,
    onSeekRelative: (Long) -> Unit,
    onPreviousItem: (() -> Unit)?,
    onNextItem: (() -> Unit)?,
    modifier: Modifier = Modifier,
    playButtonSize: Dp = 48.dp,
    secondaryButtonSize: Dp = 40.dp,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (onPreviousItem != null) {
            Box(
                modifier =
                    Modifier.size(secondaryButtonSize)
                        .clip(CircleShape)
                        .background(
                            PlayerOverlayBackground.copy(
                                alpha = if (hasPreviousItem) 0.6f else 0.25f,
                            ),
                        )
                        .border(GlassBorderStroke, CircleShape)
                        .then(
                            if (hasPreviousItem) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication =
                                        ripple(bounded = true, radius = secondaryButtonSize / 2),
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
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        GlassCircleButton(
            icon = Res.drawable.ic_rewind,
            contentDescription = stringResource(Res.string.player_back_10),
            buttonSize = secondaryButtonSize,
            iconSize = 22.dp,
            onClick = { onSeekRelative(-seekBackMs) },
        )

        Box(
            modifier =
                Modifier.size(playButtonSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, radius = playButtonSize / 2),
                        onClick = onPlayPause,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 3.5.dp,
                    modifier = Modifier.size(playButtonSize * 0.52f),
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
                    modifier = Modifier.size(playButtonSize * 0.54f),
                )
            }
        }

        GlassCircleButton(
            icon = Res.drawable.ic_fast_forward,
            contentDescription = stringResource(Res.string.player_forward_10),
            buttonSize = secondaryButtonSize,
            iconSize = 22.dp,
            onClick = { onSeekRelative(seekForwardMs) },
        )

        if (onNextItem != null) {
            Box(
                modifier =
                    Modifier.size(secondaryButtonSize)
                        .clip(CircleShape)
                        .background(
                            PlayerOverlayBackground.copy(
                                alpha = if (hasNextItem) 0.6f else 0.25f,
                            ),
                        )
                        .border(GlassBorderStroke, CircleShape)
                        .then(
                            if (hasNextItem) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication =
                                        ripple(bounded = true, radius = secondaryButtonSize / 2),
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
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun resolveDesktopSegmentColor(
    type: FindroidSegmentType?,
    segmentColors: Map<FindroidSegmentType, Color>,
): Color? {
    if (type == null) return null
    val custom = segmentColors[type]
    if (custom != null) return if (custom == Color.Transparent) null else custom
    return when (type) {
        FindroidSegmentType.INTRO -> PaletteGreen
        FindroidSegmentType.OUTRO -> PaletteOrange
        FindroidSegmentType.RECAP -> PaletteBlue
        FindroidSegmentType.PREVIEW -> PalettePurple
        FindroidSegmentType.COMMERCIAL -> PaletteBrown
        FindroidSegmentType.UNKNOWN -> null
    }
}

@Composable
private fun rememberDesktopSegmentLabels(): Map<FindroidSegmentType, String> {
    val intro = stringResource(Res.string.player_segment_intro)
    val outro = stringResource(Res.string.player_segment_outro)
    val recap = stringResource(Res.string.player_segment_recap)
    val preview = stringResource(Res.string.player_segment_preview)
    val commercial = stringResource(Res.string.player_segment_commercial)
    return remember(intro, outro, recap, preview, commercial) {
        mapOf(
            FindroidSegmentType.INTRO to intro,
            FindroidSegmentType.OUTRO to outro,
            FindroidSegmentType.RECAP to recap,
            FindroidSegmentType.PREVIEW to preview,
            FindroidSegmentType.COMMERCIAL to commercial,
        )
    }
}

private fun formatDesktopSectionTitle(
    posMs: Long,
    chapters: List<PlayerChapterInfo>,
    segments: List<PlayerSegmentInfo>,
    segmentLabels: Map<FindroidSegmentType, String>,
): String? {
    val chapter = chapters.lastOrNull { posMs >= it.startPositionMs }
    val segment = segments.firstOrNull { posMs in it.startMs..it.endMs }
    val segmentLabel = segment?.type?.let { segmentLabels[it] }
    val chapterLabel = chapter?.title?.takeIf { it.isNotBlank() }

    return when {
        chapterLabel != null && segmentLabel != null -> {
            if (chapterLabel.equals(segmentLabel, ignoreCase = true)) {
                chapterLabel
            } else if (chapterLabel.contains(segmentLabel, ignoreCase = true)) {
                chapterLabel
            } else {
                "$chapterLabel • $segmentLabel"
            }
        }
        chapterLabel != null -> chapterLabel
        segmentLabel != null -> segmentLabel
        else -> null
    }
}

/**
 * Desktop trickplay scrubber overlay matching Android's `TrickplayScrubber` (tablet/phone): top
 * chapter/segment pill, center dynamic-aspect-ratio `110.dp` thumbnail card with `3.dp`
 * segment/primary border and GPU-clipped Canvas, and bottom timestamp pill.
 */
@Composable
private fun DesktopSeekPreviewCard(
    positionMs: Long,
    anchorX: Float,
    chapters: List<PlayerChapterInfo>,
    segments: List<PlayerSegmentInfo>,
    segmentColors: Map<FindroidSegmentType, Color>,
    trickplayInfo: FindroidTrickplayInfo?,
    trickplayFrame: DesktopTrickplayFrame?,
    showThumbnail: Boolean,
    videoAspectRatio: Float?,
    modifier: Modifier = Modifier,
    seekDeltaMs: Long = 0L,
    cardHeight: Dp = 110.dp,
) {
    val density = LocalDensity.current
    val safePosMs = positionMs.coerceAtLeast(0L)
    val segmentLabels = rememberDesktopSegmentLabels()
    val cardWidth =
        remember(trickplayInfo, videoAspectRatio, cardHeight) {
            calculateDesktopTrickplayCardWidth(trickplayInfo, videoAspectRatio, cardHeight)
        }

    val matchingSegment =
        remember(safePosMs, segments) {
            segments.firstOrNull { seg -> safePosMs in seg.startMs..seg.endMs }
        }
    val sectionTitle =
        remember(safePosMs, chapters, segments, segmentLabels) {
            formatDesktopSectionTitle(safePosMs, chapters, segments, segmentLabels)
        }
    val segmentColor = resolveDesktopSegmentColor(matchingSegment?.type, segmentColors)
    val cardBorderColor = segmentColor ?: MaterialTheme.colorScheme.primary

    val deltaSeconds = (seekDeltaMs.toFloat() / 1000f).roundToInt()
    val deltaString =
        remember(deltaSeconds) {
            if (deltaSeconds == 0) null
            else if (deltaSeconds > 0) "+${deltaSeconds}s" else "${deltaSeconds}s"
        }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val cardWidthPx = with(density) { cardWidth.toPx() }
        val clampedOffsetDp =
            with(density) {
                (anchorX - cardWidthPx / 2f)
                    .coerceIn(0f, (maxWidthPx - cardWidthPx).coerceAtLeast(0f))
                    .toDp()
            }

        Column(
            modifier = Modifier.offset(x = clampedOffsetDp).width(cardWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Chapter / Segment pill (if available)
            if (!sectionTitle.isNullOrBlank()) {
                Box(
                    modifier =
                        Modifier.clip(CircleShape)
                            .background(PlayerOverlayBackground.copy(alpha = 0.85f))
                            .border(
                                BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                                CircleShape,
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = segmentColor ?: Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Center Trickplay Thumbnail Card
            if (showThumbnail) {
                Box(
                    modifier =
                        Modifier.width(cardWidth)
                            .height(cardHeight)
                            .clip(CentralShapes.MediumCard)
                            .background(Color.Black)
                            .border(
                                width = 3.dp,
                                color = cardBorderColor,
                                shape = CentralShapes.MediumCard,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (trickplayFrame != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawImage(
                                image = trickplayFrame.sheet,
                                srcOffset = trickplayFrame.srcOffset,
                                srcSize = trickplayFrame.srcSize,
                                dstOffset = IntOffset.Zero,
                                dstSize =
                                    IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Bottom Pill: [ 14:30  (+10s) ]
            Box(
                modifier =
                    Modifier.clip(CircleShape)
                        .background(PlayerOverlayBackground.copy(alpha = 0.85f))
                        .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = formatDurationMs(safePosMs),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    if (deltaString != null) {
                        Text(
                            text = "($deltaString)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = segmentColor ?: MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopSeekPreviewCardPillPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.width(480.dp).background(Color(0xFF14161A)).padding(16.dp)) {
            DesktopSeekPreviewCard(
                positionMs = 125_000L,
                anchorX = 240f,
                chapters = listOf(PlayerChapterInfo(title = "Intro", startPositionMs = 0L)),
                segments = emptyList(),
                segmentColors = emptyMap(),
                trickplayInfo = null,
                trickplayFrame = null,
                showThumbnail = false,
                videoAspectRatio = 16f / 9f,
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSeekPreviewCardTilePreview() {
    val sampleBitmap = remember { ImageBitmap(320, 180) }
    val sampleFrame =
        remember(sampleBitmap) {
            DesktopTrickplayFrame(
                sheet = sampleBitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(320, 180),
            )
        }
    val sampleInfo = remember {
        FindroidTrickplayInfo(
            width = 320,
            height = 180,
            tileWidth = 10,
            tileHeight = 10,
            thumbnailCount = 100,
            interval = 10_000,
            bandwidth = 0,
        )
    }
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.width(480.dp).background(Color(0xFF14161A)).padding(16.dp)) {
            DesktopSeekPreviewCard(
                positionMs = 342_000L,
                anchorX = 300f,
                chapters = listOf(PlayerChapterInfo(title = "Act II", startPositionMs = 0L)),
                segments = listOf(PlayerSegmentInfo(FindroidSegmentType.INTRO, 300_000L, 380_000L)),
                segmentColors = emptyMap(),
                trickplayInfo = sampleInfo,
                trickplayFrame = sampleFrame,
                showThumbnail = true,
                videoAspectRatio = 16f / 9f,
            )
        }
    }
}

@Composable
private fun DesktopVideoPlayerSeeker(
    positionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    chapters: List<PlayerChapterInfo>,
    showChapterMarkers: Boolean,
    segments: List<PlayerSegmentInfo>,
    segmentColors: Map<FindroidSegmentType, Color> = emptyMap(),
    isBuffering: Boolean,
    isScrubbing: Boolean,
    isPreviewing: Boolean = isScrubbing,
    scrubPositionMs: Long,
    isSeries: Boolean,
    onSeek: (Float) -> Unit,
    onScrubbingChanged: (Boolean, Long, Float) -> Unit,
    onHoverChanged: (Boolean, Long, Float) -> Unit = { _, _, _ -> },
    onOpenChapters: () -> Unit,
) {
    val safeDuration = durationMs.coerceAtLeast(0L)
    val displayedMs =
        if (isScrubbing) scrubPositionMs.coerceAtLeast(0L) else positionMs.coerceAtLeast(0L)
    val segmentLabels = rememberDesktopSegmentLabels()
    val sectionTitle =
        remember(displayedMs, chapters, segments, segmentLabels) {
            formatDesktopSectionTitle(displayedMs, chapters, segments, segmentLabels)
        }
    val infoLabel = stringResource(Res.string.player_tab_info)
    val displayedSectionTitle = if (!sectionTitle.isNullOrBlank()) sectionTitle else infoLabel
    val pillsAlpha by
        animateFloatAsState(
            targetValue = if (isPreviewing) 0f else 1f,
            animationSpec = tween(durationMillis = 180),
            label = "desktopSeekerPillsAlpha",
        )
    val remainingMs = if (safeDuration > 0L) (safeDuration - displayedMs).coerceAtLeast(0L) else 0L
    val endsAtText =
        remember(remainingMs, safeDuration > 0L) {
            if (safeDuration > 0L) {
                DateFormat.getTimeInstance(DateFormat.SHORT)
                    .format(Date(System.currentTimeMillis() + remainingMs))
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
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = pillsAlpha },
        ) {
            val showEndsAtPill = endsAtText != null && maxWidth >= 380.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                                fontWeight =
                                    if (isScrubbing) FontWeight.Bold else FontWeight.SemiBold,
                                color =
                                    if (isScrubbing) MaterialTheme.colorScheme.primary
                                    else Color.White,
                                maxLines = 1,
                                softWrap = false,
                            )
                            SeekerDotSeparator()
                            Text(
                                text = formatDurationMs(safeDuration),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    // Sole trigger for opening the right content SidePanel
                    Box(
                        modifier =
                            Modifier.clip(CircleShape)
                                .background(SeekerPillBackgroundColor)
                                .border(GlassBorderStroke, CircleShape)
                                .clickable(onClick = onOpenChapters)
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = displayedSectionTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (showEndsAtPill && endsAtText != null) {
                    Spacer(modifier = Modifier.width(8.dp))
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
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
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
            segmentColors = segmentColors,
            isScrubbing = isScrubbing,
            isBuffering = isBuffering,
            onSeek = onSeek,
            onScrubbingChanged = onScrubbingChanged,
            onHoverChanged = onHoverChanged,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Google Drive-style floating popup card anchored directly above the bottom-right options pill,
 * reusing Android Findroid `CentralShapes.ExtraLargeCard`, `CentralShapes.GroupSingle`, and exact
 * Android vector icons.
 */
@Composable
private fun DesktopPlayerPopupCard(
    popupType: DesktopPlayerPopupType,
    settingsSubPage: DesktopSettingsSubPage,
    state: PlayerState,
    isAmbientModeEnabled: Boolean,
    isSubtitleOptionsExpanded: Boolean,
    sleepTimerStatus: DesktopSleepTimerStatus,
    syncPlaySummary: String?,
    isSeries: Boolean,
    selectedQualityKey: String = "original",
    availableQualityKeys: List<String> =
        listOf("original", "auto", "1080p", "720p", "480p", "360p"),
    sourceWidth: Int? = null,
    sourceHeight: Int? = null,
    maxBitrateKbps: Int = 0,
    onSelectQuality: (String) -> Unit = {},
    onBack: () -> Unit,
    onClose: () -> Unit,
    onNavigateSettings: (DesktopSettingsSubPage) -> Unit,
    onOpenInfo: () -> Unit = {},
    onOpenPlaybackInfo: () -> Unit = {},
    onOpenSyncPlay: () -> Unit = {},
    onSelectAudio: (Int) -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onToggleSubtitleOptions: () -> Unit,
    onSubtitleDelayChange: (Long) -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    onSelectDialogueBoost: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onAmbientModeToggle: (Boolean) -> Unit,
    onSelectSleepTimer: (DesktopSleepTimerMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val showBack =
        popupType == DesktopPlayerPopupType.SETTINGS &&
            settingsSubPage != DesktopSettingsSubPage.MAIN
    val headerTitle =
        stringResource(
            when (popupType) {
                DesktopPlayerPopupType.AUDIO -> Res.string.player_audio
                DesktopPlayerPopupType.SUBTITLES -> Res.string.player_subtitles
                DesktopPlayerPopupType.SETTINGS ->
                    when (settingsSubPage) {
                        DesktopSettingsSubPage.MAIN -> Res.string.player_settings
                        DesktopSettingsSubPage.QUALITY -> Res.string.player_video_quality
                        DesktopSettingsSubPage.SPEED -> Res.string.player_speed
                        DesktopSettingsSubPage.ASPECT_RATIO -> Res.string.player_aspect_ratio
                        DesktopSettingsSubPage.SLEEP_TIMER -> Res.string.player_sleep_timer
                    }
            },
        )

    Surface(
        shape = CentralShapes.ExtraLargeCard,
        color = PlayerSheetBackground.copy(alpha = 0.96f),
        border = PopupBorderStroke,
        shadowElevation = 16.dp,
        modifier = modifier.width(356.dp).heightIn(max = 536.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showBack) {
                    Box(
                        modifier =
                            Modifier.size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_left),
                            contentDescription = stringResource(Res.string.nav_back),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_x),
                        contentDescription = stringResource(Res.string.close),
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (popupType) {
                    DesktopPlayerPopupType.AUDIO -> {
                        DesktopDialogueBoostCard(
                            currentLevel = state.dialogueBoostLevel,
                            onSelectLevel = onSelectDialogueBoost,
                        )
                        if (state.audioTracks.isEmpty()) {
                            EmptyPanelMessage(stringResource(Res.string.player_no_tracks))
                        } else {
                            state.audioTracks.forEach { track ->
                                AndroidStyleSelectableTrackItem(
                                    title = track.title,
                                    chips = buildTrackChips(track),
                                    isSelected = track.isSelected,
                                    onClick = { onSelectAudio(track.id) },
                                )
                            }
                        }
                    }

                    DesktopPlayerPopupType.SUBTITLES -> {
                        DesktopSubtitleOptionsCard(
                            subtitleDelayMs = state.subtitleDelayMs,
                            isExpanded = isSubtitleOptionsExpanded,
                            onToggleExpanded = onToggleSubtitleOptions,
                            onDelayChange = onSubtitleDelayChange,
                            onLoadExternalSubtitle = onLoadExternalSubtitle,
                        )
                        AndroidStyleSelectableTrackItem(
                            title = stringResource(Res.string.player_none),
                            chips = emptyList(),
                            isSelected = state.selectedSubtitleTrackId == null,
                            onClick = { onSelectSubtitle(null) },
                        )
                        state.subtitleTracks.forEach { track ->
                            AndroidStyleSelectableTrackItem(
                                title = track.title,
                                chips = buildTrackChips(track),
                                isSelected = track.isSelected,
                                onClick = { onSelectSubtitle(track.id) },
                            )
                        }
                    }

                    DesktopPlayerPopupType.SETTINGS ->
                        when (settingsSubPage) {
                            DesktopSettingsSubPage.MAIN -> {
                                val sleepLabel =
                                    when (val mode = sleepTimerStatus.mode) {
                                        DesktopSleepTimerMode.Off ->
                                            stringResource(Res.string.player_sleep_timer_off)
                                        is DesktopSleepTimerMode.Duration ->
                                            stringResource(
                                                Res.string.player_sleep_timer_minutes,
                                                mode.minutes,
                                            )
                                        DesktopSleepTimerMode.EndOfMedia ->
                                            stringResource(
                                                if (isSeries)
                                                    Res.string.player_sleep_timer_end_of_episode
                                                else Res.string.player_sleep_timer_end_of_media,
                                            )
                                    }
                                if (!syncPlaySummary.isNullOrBlank()) {
                                    AndroidStyleNavigationItem(
                                        title = stringResource(Res.string.syncplay_title),
                                        subtitle = syncPlaySummary,
                                        icon = Res.drawable.ic_syncplay,
                                        onClick = {
                                            onClose()
                                            onOpenSyncPlay()
                                        },
                                    )
                                }
                                AndroidStyleNavigationItem(
                                    title = stringResource(Res.string.player_video_quality),
                                    subtitle = desktopQualitySummaryLabel(selectedQualityKey),
                                    icon = Res.drawable.ic_video_quality,
                                    onClick = {
                                        onNavigateSettings(DesktopSettingsSubPage.QUALITY)
                                    },
                                )
                                AndroidStyleNavigationItem(
                                    title = stringResource(Res.string.player_speed),
                                    subtitle =
                                        stringResource(
                                            Res.string.player_speed_format,
                                            formatSpeed(state.speed),
                                        ),
                                    icon = Res.drawable.ic_playback_speed,
                                    onClick = {
                                        onNavigateSettings(DesktopSettingsSubPage.SPEED)
                                    },
                                )
                                AndroidStyleNavigationItem(
                                    title = stringResource(Res.string.player_aspect_ratio),
                                    subtitle = aspectRatioLabel(state.aspectRatioMode),
                                    icon = Res.drawable.ic_aspect_ratio,
                                    onClick = {
                                        onNavigateSettings(DesktopSettingsSubPage.ASPECT_RATIO)
                                    },
                                )
                                AndroidStyleNavigationItem(
                                    title = stringResource(Res.string.player_ambient_mode),
                                    icon = Res.drawable.ic_ambient_mode,
                                    showChevron = false,
                                    trailingContent = {
                                        DesktopPlayerSwitch(checked = isAmbientModeEnabled)
                                    },
                                    onClick = { onAmbientModeToggle(!isAmbientModeEnabled) },
                                )
                                AndroidStyleNavigationItem(
                                    title = stringResource(Res.string.player_sleep_timer),
                                    subtitle = sleepLabel,
                                    icon = Res.drawable.ic_sleep_timer,
                                    onClick = {
                                        onNavigateSettings(DesktopSettingsSubPage.SLEEP_TIMER)
                                    },
                                )
                                AndroidStyleNavigationItem(
                                    title = stringResource(Res.string.player_tab_info),
                                    icon = Res.drawable.ic_info,
                                    onClick = {
                                        onClose()
                                        onOpenInfo()
                                    },
                                )
                                AndroidStyleNavigationItem(
                                    title = stringResource(Res.string.player_info),
                                    icon = Res.drawable.ic_chart_line,
                                    onClick = {
                                        onClose()
                                        onOpenPlaybackInfo()
                                    },
                                )
                            }

                            DesktopSettingsSubPage.QUALITY -> {
                                DesktopVideoQualitySelectionContent(
                                    selectedQualityKey = selectedQualityKey,
                                    sourceWidth = sourceWidth ?: state.stats.width,
                                    sourceHeight = sourceHeight ?: state.stats.height,
                                    maxBitrateKbps = maxBitrateKbps,
                                    onSelectQuality = onSelectQuality,
                                )
                            }

                            DesktopSettingsSubPage.SPEED -> {
                                val isLocked = !syncPlaySummary.isNullOrBlank()
                                if (isLocked) {
                                    Surface(
                                        shape = CentralShapes.MediumCard,
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.syncplay_speed_locked),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                                Box(modifier = Modifier.alpha(if (isLocked) 0.45f else 1f)) {
                                    DesktopPlaybackSpeedPicker(
                                        currentSpeed = state.speed,
                                        onSpeedChange = { speed ->
                                            if (!isLocked) onSelectSpeed(speed)
                                        },
                                    )
                                }
                            }

                            DesktopSettingsSubPage.ASPECT_RATIO -> {
                                AspectRatioMode.entries.forEach { mode ->
                                    AndroidStyleSelectableTrackItem(
                                        title = aspectRatioLabel(mode),
                                        chips = emptyList(),
                                        isSelected = state.aspectRatioMode == mode,
                                        onClick = { onSelectAspectRatio(mode) },
                                    )
                                }
                            }

                            DesktopSettingsSubPage.SLEEP_TIMER -> {
                                AndroidStyleSelectableTrackItem(
                                    title = stringResource(Res.string.player_sleep_timer_off),
                                    chips = emptyList(),
                                    isSelected = sleepTimerStatus.mode == DesktopSleepTimerMode.Off,
                                    onClick = { onSelectSleepTimer(DesktopSleepTimerMode.Off) },
                                )
                                SleepTimerMinutePresets.forEach { minutes ->
                                    val mode = DesktopSleepTimerMode.Duration(minutes)
                                    AndroidStyleSelectableTrackItem(
                                        title =
                                            stringResource(
                                                Res.string.player_sleep_timer_minutes,
                                                minutes,
                                            ),
                                        chips = emptyList(),
                                        isSelected = sleepTimerStatus.mode == mode,
                                        onClick = { onSelectSleepTimer(mode) },
                                    )
                                }
                                AndroidStyleSelectableTrackItem(
                                    title =
                                        stringResource(
                                            if (isSeries)
                                                Res.string.player_sleep_timer_end_of_episode
                                            else Res.string.player_sleep_timer_end_of_media,
                                        ),
                                    chips = emptyList(),
                                    isSelected =
                                        sleepTimerStatus.mode == DesktopSleepTimerMode.EndOfMedia,
                                    onClick = {
                                        onSelectSleepTimer(DesktopSleepTimerMode.EndOfMedia)
                                    },
                                )
                            }
                        }
                }
            }
        }
    }
}

@Composable
private fun DesktopDialogueBoostCard(
    currentLevel: Int,
    onSelectLevel: (Int) -> Unit,
) {
    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_dialog_boost),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(Res.string.player_dialogue_boost),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (level in 0..3) {
                    val selected = currentLevel == level
                    Surface(
                        onClick = { onSelectLevel(level) },
                        shape = CircleShape,
                        color =
                            if (selected) MaterialTheme.colorScheme.primary
                            else PlayerOverlayBackground,
                        contentColor =
                            if (selected) MaterialTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text =
                                    if (level == 0) {
                                        stringResource(Res.string.player_dialogue_boost_off)
                                    } else {
                                        "$level"
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSubtitleOptionsCard(
    subtitleDelayMs: Long,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onDelayChange: (Long) -> Unit,
    onLoadExternalSubtitle: () -> Unit,
) {
    val chevronRotation by
        animateFloatAsState(
            targetValue = if (isExpanded) 180f else 0f,
            label = "desktopSubOptsChevron",
        )
    val delayText = formatSubtitleDelayText(subtitleDelayMs)

    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable(onClick = onToggleExpanded)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_wrench),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(Res.string.player_subtitle_options),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitleDelayMs != 0L && !isExpanded) {
                        Text(
                            text =
                                stringResource(Res.string.player_subtitle_sync_active, delayText),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Icon(
                    painter = painterResource(Res.drawable.ic_chevron_down),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).rotate(chevronRotation),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isExpanded) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = CentralShapes.SmallCard,
                        color = PlayerOverlayBackground.copy(alpha = 0.6f),
                        border =
                            BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        DesktopCenteredOffsetSliderSection(
                            title = stringResource(Res.string.player_subtitle_sync),
                            valueMs = subtitleDelayMs,
                            formattedValue = delayText,
                            minValueMs = -5000L,
                            maxValueMs = 5000L,
                            sliderSnapStepMs = 50L,
                            buttonStepMs = 100L,
                            minusStepLabel = stringResource(Res.string.player_subtitle_step_minus),
                            plusStepLabel = stringResource(Res.string.player_subtitle_step_plus),
                            resetLabel = stringResource(Res.string.player_subtitle_reset),
                            onValueChange = { onDelayChange(it.coerceIn(-5000L, 5000L)) },
                            modifier = Modifier.padding(12.dp),
                        )
                    }

                    Surface(
                        shape = CentralShapes.SmallCard,
                        color = PlayerOverlayBackground.copy(alpha = 0.6f),
                        border =
                            BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            ),
                        onClick = onLoadExternalSubtitle,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_upload),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(Res.string.player_load_external_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                )
                                Text(
                                    text =
                                        stringResource(
                                            Res.string.player_load_external_subtitle_summary,
                                        ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Seamless right side panel (transparent background, no divider seam) strictly dedicated to
 * `Chapters | Episodes | Info` using a unified capsule track with a sliding active pill indicator.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopContentSidePanel(
    isSeries: Boolean,
    selectedTab: DesktopPlayerNavTab,
    onTabSelected: (DesktopPlayerNavTab) -> Unit,
    state: PlayerState,
    currentItem: FindroidItem?,
    currentShow: FindroidShow? = null,
    repository: JellyfinRepository? = null,
    seasons: List<FindroidSeason>,
    selectedSeasonId: Uuid?,
    seasonEpisodes: List<FindroidEpisode>,
    onSelectSeason: (Uuid) -> Unit,
    onSelectEpisode: (FindroidEpisode) -> Unit,
    onPlayItem: (FindroidItem) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onSeekChapter: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs =
        remember(isSeries) {
            if (isSeries) {
                listOf(
                    DesktopPlayerNavTab.CHAPTERS,
                    DesktopPlayerNavTab.EPISODES,
                    DesktopPlayerNavTab.INFO,
                )
            } else {
                listOf(DesktopPlayerNavTab.CHAPTERS, DesktopPlayerNavTab.INFO)
            }
        }
    val resolvedTab =
        if (!isSeries && selectedTab == DesktopPlayerNavTab.EPISODES) {
            DesktopPlayerNavTab.CHAPTERS
        } else selectedTab

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DesktopUnifiedSlidingTabSelector(
                tabs = tabs,
                selectedTab = resolvedTab,
                onTabSelected = onTabSelected,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier =
                    Modifier.size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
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

        when (resolvedTab) {
            DesktopPlayerNavTab.CHAPTERS -> {
                if (state.chapters.isEmpty()) {
                    EmptyPanelMessage(stringResource(Res.string.player_no_chapters))
                } else {
                    val activeChapterIdx =
                        remember(state.positionMs, state.chapters) {
                            state.chapters.indexOfLast { it.startPositionMs <= state.positionMs }
                        }
                    val chapterListState = rememberLazyListState()
                    LaunchedEffect(activeChapterIdx) {
                        if (activeChapterIdx >= 0) {
                            chapterListState.animateScrollToItem(activeChapterIdx)
                        }
                    }
                    LazyColumn(
                        state = chapterListState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        itemsIndexed(state.chapters) { idx, ch ->
                            DesktopPlayerChapterCard(
                                chapter = ch,
                                index = idx,
                                isCurrent = idx == activeChapterIdx,
                                onClick = { onSeekChapter(ch.startPositionMs) },
                            )
                        }
                    }
                }
            }

            DesktopPlayerNavTab.EPISODES -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (seasons.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp),
                        ) {
                            items(seasons, key = { it.id }) { season ->
                                val isSelected = season.id == selectedSeasonId
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { onSelectSeason(season.id) },
                                    label = {
                                        Text(
                                            text =
                                                season.name.ifBlank {
                                                    stringResource(
                                                        Res.string.season_number,
                                                        season.indexNumber,
                                                    )
                                                },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight =
                                                if (isSelected) FontWeight.Bold
                                                else FontWeight.Medium,
                                        )
                                    },
                                    colors =
                                        FilterChipDefaults.filterChipColors(
                                            selectedContainerColor =
                                                MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor =
                                                MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                )
                            }
                        }
                    }

                    if (seasonEpisodes.isEmpty()) {
                        EmptyPanelMessage(stringResource(Res.string.player_no_episodes))
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 16.dp),
                        ) {
                            items(seasonEpisodes, key = { it.id }) { ep ->
                                DesktopPlayerEpisodeCard(
                                    episode = ep,
                                    isCurrent = ep.id == state.currentRequest?.itemId,
                                    onClick = { onSelectEpisode(ep) },
                                )
                            }
                        }
                    }
                }
            }

            DesktopPlayerNavTab.INFO -> {
                DesktopPlayerItemInfoContent(
                    currentItem = currentItem,
                    fallbackTitle = state.currentRequest?.title.orEmpty(),
                    fallbackSubtitle = state.currentRequest?.subtitle,
                    currentShow = currentShow,
                    repository = repository,
                    onPlayItem = onPlayItem,
                    onOpenUrl = onOpenUrl,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun DesktopPlayerChapterCard(
    chapter: PlayerChapterInfo,
    index: Int,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbShape = RoundedCornerShape(16.dp)
    var isImageError by remember(chapter.imageUrl) { mutableStateOf(false) }
    val thumbUrl = chapter.imageUrl.toOptimizedImageModel(widthDp = 114.dp, heightDp = 64.dp)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CentralShapes.GroupSingle,
        color =
            if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surfaceContainerLowest,
        border =
            if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            else BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        onClick = onClick,
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val hasServerImage = thumbUrl != null && !isImageError
            Box(
                modifier =
                    Modifier.height(64.dp)
                        .aspectRatio(16f / 9f)
                        .clip(thumbShape)
                        .border(0.5.dp, Color.White.copy(alpha = 0.15f), thumbShape)
                        .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (hasServerImage) {
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = { isImageError = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color =
                            if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            else
                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                                    alpha = 0.7f,
                                ),
                    ) {
                        Text(
                            text = formatDurationMs(chapter.startPositionMs),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color =
                                if (isCurrent) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (isCurrent) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = stringResource(Res.string.player_now_playing),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Connected pill button selector matching Android Tablet's `PlayerNavigationHeaderSelector`: outer
 * edges stay rounded (`50.dp`), inner edges stay `6.dp`, and the selected tab morphs to a full pill
 * (`50.dp`).
 */
@Composable
private fun DesktopUnifiedSlidingTabSelector(
    tabs: List<DesktopPlayerNavTab>,
    selectedTab: DesktopPlayerNavTab,
    onTabSelected: (DesktopPlayerNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = tabs.size
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = tab == selectedTab
            val startRadius by
                animateDpAsState(
                    targetValue = if (isSelected || index == 0) 50.dp else 6.dp,
                    animationSpec = tween(durationMillis = 200),
                    label = "desktopTabStartRadius_$index",
                )
            val endRadius by
                animateDpAsState(
                    targetValue = if (isSelected || index == count - 1) 50.dp else 6.dp,
                    animationSpec = tween(durationMillis = 200),
                    label = "desktopTabEndRadius_$index",
                )
            val shape =
                RoundedCornerShape(
                    topStart = startRadius,
                    bottomStart = startRadius,
                    topEnd = endRadius,
                    bottomEnd = endRadius,
                )

            Surface(
                modifier = Modifier.weight(1f).height(44.dp),
                shape = shape,
                color =
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor =
                    if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onTabSelected(tab) },
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text =
                            stringResource(
                                when (tab) {
                                    DesktopPlayerNavTab.CHAPTERS -> Res.string.player_chapters
                                    DesktopPlayerNavTab.EPISODES -> Res.string.player_episodes
                                    DesktopPlayerNavTab.INFO -> Res.string.player_tab_info
                                },
                            ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopPlayerEpisodeCard(
    episode: FindroidEpisode,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val isUnavailable = episode.missing || !episode.canPlay
    Surface(
        modifier = Modifier.fillMaxWidth().alpha(if (isUnavailable) 0.6f else 1f),
        shape = CentralShapes.GroupSingle,
        color =
            if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surfaceVariant,
        border =
            if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
        onClick = onClick,
        enabled = !isUnavailable,
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier.height(64.dp)
                        .aspectRatio(16f / 9f)
                        .clip(CentralShapes.MediumCard)
                        .border(0.5.dp, Color.White.copy(alpha = 0.15f), CentralShapes.MediumCard)
                        .background(Color.Black),
            ) {
                val epImage = episode.backdropImage() ?: episode.posterImage()
                val epUrl = epImage?.uri.toOptimizedImageModel(widthDp = 114.dp, heightDp = 64.dp)
                val epBlur =
                    remember(epImage?.blurHash) {
                        epImage?.blurHash.toBlurHashPainter(width = 64, height = 36)
                    }
                AsyncImage(
                    model = epUrl,
                    contentDescription = episode.name,
                    placeholder = epBlur,
                    error = epBlur,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (
                    episode.playbackPositionTicks > 0 && episode.runtimeTicks > 0 && !episode.played
                ) {
                    val progress =
                        (episode.playbackPositionTicks.toFloat() / episode.runtimeTicks.toFloat())
                            .coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier =
                            Modifier.align(Alignment.BottomCenter)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Black.copy(alpha = 0.6f),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = episode.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (episode.indexNumber > 0) {
                        Surface(
                            shape = CentralShapes.Chip,
                            color =
                                if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                else
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                                        alpha = 0.7f,
                                    ),
                        ) {
                            Text(
                                text =
                                    stringResource(
                                        Res.string.player_episode_short,
                                        episode.indexNumber,
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color =
                                    if (isCurrent) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (isCurrent) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = stringResource(Res.string.player_now_playing),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopPlayerSwitch(checked: Boolean) {
    Box(
        modifier = Modifier.size(width = 39.dp, height = 24.dp).scale(0.75f),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun AndroidStyleNavigationItem(
    title: String,
    icon: DrawableResource,
    onClick: () -> Unit,
    subtitle: String? = null,
    showChevron: Boolean = true,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, onSurface.copy(alpha = 0.08f)),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = onSurface.copy(alpha = 0.85f),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = onSurface,
            )
            Spacer(modifier = Modifier.weight(1f))
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = onSurface.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailingContent != null) {
                trailingContent()
            } else if (showChevron) {
                Icon(
                    painter = painterResource(Res.drawable.ic_chevron_right),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = onSurface.copy(alpha = 0.6f),
                )
            }
        }
    }
}

@Composable
private fun AndroidStyleSelectableTrackItem(
    title: String,
    chips: List<String>,
    isSelected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val containerColor =
        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        else MaterialTheme.colorScheme.surfaceVariant
    val borderColor =
        if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val contentColor =
        if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface

    Surface(
        shape = CentralShapes.GroupSingle,
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).alpha(if (enabled) 1f else 0.45f),
        onClick = onClick,
        enabled = enabled,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isSelected) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Spacer(modifier = Modifier.size(20.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (chips.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    chips.forEach { chipText ->
                        Box(
                            modifier =
                                Modifier.clip(CentralShapes.Chip)
                                    .background(
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                        },
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color =
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerMetaChip(
    text: String,
    highlighted: Boolean = false,
) {
    Box(
        modifier =
            Modifier.clip(CentralShapes.Chip)
                .background(
                    if (highlighted) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f),
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color =
                if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
private fun BottomPillActionIcon(
    icon: DrawableResource,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier.size(40.dp)
                .clip(CircleShape)
                .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, radius = 20.dp),
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
            modifier = Modifier.size(20.dp),
        )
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun formatSubtitleDelayText(delayMs: Long): String =
    if (delayMs == 0L) {
        stringResource(Res.string.player_subtitle_delay_zero)
    } else {
        String.format(Locale.ROOT, "%+.2fs", delayMs / 1000f)
    }

@Composable
private fun buildTrackChips(track: PlayerTrackInfo): List<String> = buildList {
    track.codec?.takeIf { it.isNotBlank() }?.let { add(it.uppercase(Locale.ROOT)) }
    track.channels?.let { ch -> add(if (ch == 6) "5.1" else if (ch == 8) "7.1" else "${ch}ch") }
    if (track.isDefault) add(stringResource(Res.string.player_track_default))
    if (track.isForced) add(stringResource(Res.string.player_track_forced))
    if (track.isExternal) add(stringResource(Res.string.player_track_external))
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
        LaunchedEffect(window) {
            applyWindowsWindowAttributes(
                window = window,
                rounded = true,
                isDarkTheme = true,
                smallCorners = true,
            )
            runCatching { Res.readBytes("drawable/ic_launcher.png") }
                .onSuccess { applyDesktopWindowIcon(window, it) }
        }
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
                    backgroundColor = Color.Black,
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

private fun samplePreviewPlayerState(): PlayerState =
    PlayerState(
        status = PlaybackStatus.READY,
        isPlaying = true,
        positionMs = 840_000L,
        durationMs = 2_700_000L,
        bufferedPositionMs = 1_260_000L,
        speed = 1.0f,
        volume = 68,
        dialogueBoostLevel = 1,
        subtitleDelayMs = 250L,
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
                    title = "Italiano",
                    language = "ita",
                    codec = "eac3",
                    channels = 6,
                    isDefault = true,
                    isSelected = true,
                ),
                PlayerTrackInfo(
                    id = 2,
                    title = "English",
                    language = "eng",
                    codec = "truehd",
                    channels = 8,
                ),
            ),
        subtitleTracks =
            listOf(
                PlayerTrackInfo(
                    id = 1,
                    title = "Italiano [CC]",
                    language = "ita",
                    codec = "subrip",
                    isDefault = true,
                    isSelected = true,
                ),
            ),
        chapters =
            listOf(
                PlayerChapterInfo("Cold Open", 0L),
                PlayerChapterInfo("Title Sequence", 240_000L),
                PlayerChapterInfo("Chapter 2: Discovery", 600_000L),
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

@Preview
@Composable
private fun DesktopPlayerV4SettingsPopupPreview() {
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
                showChapterMarkers = true,
                isSeries = true,
                activePopup = DesktopPlayerPopupType.SETTINGS,
                settingsSubPage = DesktopSettingsSubPage.MAIN,
                isAmbientModeEnabled = true,
                isSubtitleOptionsExpanded = false,
                sleepTimerStatus = DesktopSleepTimerStatus(),
                syncPlaySummary = null,
                hasPreviousItem = true,
                hasNextItem = true,
                onBack = {},
                onTogglePlayPause = {},
                onSeekBy = {},
                onSeekProgress = {},
                onScrubbingChanged = { _, _, _ -> },
                onVolumeChange = {},
                onToggleMute = {},
                onToggleFullscreen = {},
                onEnterPip = {},
                onTogglePopup = {},
                onDismissPopup = {},
                onSettingsSubPageChange = {},
                onOpenChapters = {},
                onSelectAudio = {},
                onSelectSubtitle = {},
                onToggleSubtitleOptions = {},
                onSubtitleDelayChange = {},
                onLoadExternalSubtitle = {},
                onSelectDialogueBoost = {},
                onSelectSpeed = {},
                onSelectAspectRatio = {},
                onAmbientModeToggle = {},
                onSelectSleepTimer = {},
                onOpenSleepTimer = {},
                onOpenSyncPlay = {},
                onPreviousItem = {},
                onNextItem = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerSyncPlayHudPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.width(1100.dp).height(640.dp).background(Color(0xFF141820))) {
            DesktopPlayerHudContent(
                title = "S01E01 - Pilot",
                subtitle = "Breaking Bad",
                state = samplePreviewPlayerState(),
                isVisible = true,
                isFullscreen = false,
                isScrubbing = false,
                scrubPositionMs = 0L,
                showChapterMarkers = true,
                isSeries = true,
                activePopup = null,
                settingsSubPage = DesktopSettingsSubPage.MAIN,
                isAmbientModeEnabled = true,
                isSubtitleOptionsExpanded = false,
                sleepTimerStatus = DesktopSleepTimerStatus(),
                syncPlaySummary = "Movie Night (3)",
                syncPlayTelemetrySummary = "RTT 34 ms · Drift +12 ms",
                hasPreviousItem = true,
                hasNextItem = true,
                onBack = {},
                onTogglePlayPause = {},
                onSeekBy = {},
                onSeekProgress = {},
                onScrubbingChanged = { _, _, _ -> },
                onVolumeChange = {},
                onToggleMute = {},
                onToggleFullscreen = {},
                onEnterPip = {},
                onTogglePopup = {},
                onDismissPopup = {},
                onSettingsSubPageChange = {},
                onOpenChapters = {},
                onSelectAudio = {},
                onSelectSubtitle = {},
                onToggleSubtitleOptions = {},
                onSubtitleDelayChange = {},
                onLoadExternalSubtitle = {},
                onSelectDialogueBoost = {},
                onSelectSpeed = {},
                onSelectAspectRatio = {},
                onAmbientModeToggle = {},
                onSelectSleepTimer = {},
                onOpenSleepTimer = {},
                onOpenSyncPlay = {},
                onPreviousItem = {},
                onNextItem = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerUnifiedTabSelectorPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Column(
            modifier = Modifier.background(Color.Black).padding(16.dp).width(380.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DesktopUnifiedSlidingTabSelector(
                tabs =
                    listOf(
                        DesktopPlayerNavTab.CHAPTERS,
                        DesktopPlayerNavTab.EPISODES,
                        DesktopPlayerNavTab.INFO,
                    ),
                selectedTab = DesktopPlayerNavTab.EPISODES,
                onTabSelected = {},
            )
            DesktopUnifiedSlidingTabSelector(
                tabs = listOf(DesktopPlayerNavTab.CHAPTERS, DesktopPlayerNavTab.INFO),
                selectedTab = DesktopPlayerNavTab.INFO,
                onTabSelected = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerSubtitlesPopupPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.background(Color.Black).padding(16.dp)) {
            DesktopPlayerPopupCard(
                popupType = DesktopPlayerPopupType.SUBTITLES,
                settingsSubPage = DesktopSettingsSubPage.MAIN,
                state = samplePreviewPlayerState(),
                isAmbientModeEnabled = true,
                isSubtitleOptionsExpanded = true,
                sleepTimerStatus = DesktopSleepTimerStatus(),
                syncPlaySummary = null,
                isSeries = true,
                onBack = {},
                onClose = {},
                onNavigateSettings = {},
                onSelectAudio = {},
                onSelectSubtitle = {},
                onToggleSubtitleOptions = {},
                onSubtitleDelayChange = {},
                onLoadExternalSubtitle = {},
                onSelectDialogueBoost = {},
                onSelectSpeed = {},
                onSelectAspectRatio = {},
                onAmbientModeToggle = {},
                onSelectSleepTimer = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerAudioPopupPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.background(Color.Black).padding(16.dp)) {
            DesktopPlayerPopupCard(
                popupType = DesktopPlayerPopupType.AUDIO,
                settingsSubPage = DesktopSettingsSubPage.MAIN,
                state = samplePreviewPlayerState(),
                isAmbientModeEnabled = true,
                isSubtitleOptionsExpanded = false,
                sleepTimerStatus = DesktopSleepTimerStatus(),
                syncPlaySummary = null,
                isSeries = true,
                onBack = {},
                onClose = {},
                onNavigateSettings = {},
                onSelectAudio = {},
                onSelectSubtitle = {},
                onToggleSubtitleOptions = {},
                onSubtitleDelayChange = {},
                onLoadExternalSubtitle = {},
                onSelectDialogueBoost = {},
                onSelectSpeed = {},
                onSelectAspectRatio = {},
                onAmbientModeToggle = {},
                onSelectSleepTimer = {},
            )
        }
    }
}

@Composable
private fun desktopQualitySummaryLabel(key: String): String {
    val opt = DesktopVideoQualityOption.fromKey(key)
    return when {
        opt.isOriginal -> stringResource(Res.string.player_quality_original)
        opt.isAuto -> stringResource(Res.string.player_quality_auto)
        else -> opt.displayLabel
    }
}

@Composable
private fun DesktopUpNextCard(
    episode: FindroidEpisode,
    secondsRemaining: Int,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CentralShapes.LargeCard,
        color = PlayerSheetBackground,
        border = GlassBorderStroke,
        shadowElevation = 10.dp,
        modifier = modifier.width(300.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.player_up_next_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(Res.string.player_up_next_in, secondsRemaining),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                )
            }
            Text(
                text = episode.name,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "S${episode.parentIndexNumber} • E${episode.indexNumber}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                Surface(
                    onClick = onCancel,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                ) {
                    Text(
                        text = stringResource(Res.string.cancel),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
                Button(onClick = onPlayNow, shape = CircleShape) {
                    Text(stringResource(Res.string.player_up_next_play_now))
                }
            }
        }
    }
}

@Composable
private fun DesktopPlaybackInfoSidePanel(
    state: PlayerState,
    activeMediaSource: FindroidSource?,
    isSyncPlayActive: Boolean,
    syncPlayTimeOffsetMs: Double?,
    syncPlayDriftMs: Double?,
    syncPlayIsCalibrated: Boolean = true,
    syncPlaySyncMethod: String? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(Res.string.player_info),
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
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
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
        DesktopPlaybackInfoView(
            state = state,
            source = activeMediaSource,
            isSyncPlayActive = isSyncPlayActive,
            syncPlayTimeOffsetMs = syncPlayTimeOffsetMs,
            syncPlayDriftMs = syncPlayDriftMs,
            syncPlayIsCalibrated = syncPlayIsCalibrated,
            syncPlaySyncMethod = syncPlaySyncMethod,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
    }
}

@Preview
@Composable
private fun DesktopPlaybackInfoSidePanelPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.width(SidePanelWidth).height(640.dp).background(Color.Black)) {
            DesktopPlaybackInfoSidePanel(
                state = samplePreviewPlayerState(),
                activeMediaSource = null,
                isSyncPlayActive = false,
                syncPlayTimeOffsetMs = null,
                syncPlayDriftMs = null,
                onClose = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopContentSidePanelPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.width(SidePanelWidth).height(640.dp).background(Color.Black)) {
            DesktopContentSidePanel(
                isSeries = true,
                selectedTab = DesktopPlayerNavTab.CHAPTERS,
                onTabSelected = {},
                state = samplePreviewPlayerState(),
                currentItem = null,
                seasons = emptyList(),
                selectedSeasonId = null,
                seasonEpisodes = emptyList(),
                onSelectSeason = {},
                onSelectEpisode = {},
                onSeekChapter = {},
                onClose = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerWindowControlsOverlayPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(
            modifier = Modifier.width(360.dp).height(76.dp).background(Color(0xFF141820)),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = GlassBackgroundColor,
                border = GlassBorderStroke,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 16.dp),
            ) {
                DesktopWindowControlButtons(
                    isMaximized = false,
                    onMinimize = {},
                    onToggleMaximize = {},
                    onCloseWindow = {},
                    lightContent = true,
                    modifier = Modifier.padding(2.dp),
                )
            }
        }
    }
}

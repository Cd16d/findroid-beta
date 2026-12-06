package dev.jdtech.jellyfin.core.presentation.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Half
import android.view.Display
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

private const val GRID_WIDTH = 16
private const val GRID_HEIGHT = 9
private const val PIXEL_COUNT = GRID_WIDTH * GRID_HEIGHT
private const val SAMPLE_INTERVAL_MS = 250L
private const val FRAME_TIMEOUT_MS = 1000L
private const val MORPH_TIME_CONSTANT_SECONDS = 1f
private const val MIN_FRAME_INTERVAL_NANOS = 16_000_000L
private const val HDR_MORPH_EPSILON = 0.0005f
private const val HDR_PIXEL_COPY_MAX_FAILURES = 5
private const val PIXEL_COPY_SKIPPED = -1
private const val PIXEL_COPY_TIMED_OUT = -2
private const val COPY_STATE_PENDING = 0
private const val COPY_STATE_COMPLETED = 1
private const val COPY_STATE_ORPHANED = 2
private val PAUSED_SEEK_SETTLE_DELAYS_MS = longArrayOf(300L, 550L, 800L)

/**
 * Maps a linear side-panel transition progress (`0f` fullscreen .. `1f` shrunk) to a smooth
 * black-border strength that stays strong while outer margins remain on-screen and dissolves
 * seamlessly as the video reaches fullscreen.
 */
fun computeAmbientBorderAlpha(panelProgress: Float): Float {
    val p = panelProgress.coerceIn(0f, 1f)
    return 1f - (1f - p) * (1f - p)
}

/**
 * Returns `true` when ambient background regions are actually visible around the video, avoiding
 * unnecessary frame sampling and rendering when the video fills the available screen.
 */
fun hasAmbientBlackBars(
    containerWidthDp: Float,
    containerHeightDp: Float,
    videoAspectRatio: Float,
    isFitMode: Boolean,
    isShrunkOrAnimating: Boolean,
    toleranceDp: Float = 1f,
): Boolean {
    if (isShrunkOrAnimating) return true
    if (!isFitMode || videoAspectRatio <= 0f || containerWidthDp <= 0f || containerHeightDp <= 0f) {
        return false
    }
    val containerRatio = containerWidthDp / containerHeightDp
    val (fittedWidth, fittedHeight) =
        if (containerRatio > videoAspectRatio) {
            (containerHeightDp * videoAspectRatio) to containerHeightDp
        } else {
            containerWidthDp to (containerWidthDp / videoAspectRatio)
        }
    return fittedWidth < containerWidthDp - toleranceDp ||
        fittedHeight < containerHeightDp - toleranceDp
}

/**
 * Ambient background component that renders a diffused edge glow around the video surface using
 * 9-slice edge extrusion and continuous pixel-level color morphing.
 *
 * When [isHdrContent] is `true` on an HDR-capable display, HDR frames are captured as `RGBA_F16`
 * (`BT2020_PQ` on API 34+, `LINEAR_EXTENDED_SRGB` on API 28–33) and rendered into a
 * `LINEAR_EXTENDED_SRGB` `RGBA_F16` bitmap onto the Compose `Canvas` while the hosting window uses
 * [ActivityInfo.COLOR_MODE_HDR], preserving rounded-corner clipping and [Modifier.blur].
 *
 * @param playerView Active [View] containing the rendering [SurfaceView].
 * @param isPlaying Whether media is currently actively playing.
 * @param enabled Whether ambient mode is enabled.
 * @param modifier [Modifier] applied to the ambient background container.
 * @param ambientAlpha Alpha multiplier for the ambient glow overlay.
 * @param currentPositionMs Current playback position to trigger immediate capture on seek.
 * @param isBuffering Whether playback is currently buffering or seeking.
 * @param isPanelOpen Whether the side panel is currently open.
 * @param applyBlackBorder Whether to apply edge falloff towards dark borders when shrunk.
 * @param videoMargin Margin surrounding the active video rect to extrude edges into.
 * @param isHdrContent Whether active video output uses HDR (PQ or HLG).
 * @param isHdrPq Whether active HDR output uses ST.2084 PQ (`true`) rather than HLG (`false`).
 * @param isExternalCodecSurface Whether video frames are written by an out-of-process codec (such
 *   as ExoPlayer `MediaCodec`) rather than in-process EGL (MPV).
 * @param blackBorderAlpha Optional explicit alpha (`0f..1f`) driving the black-border vignette.
 */
@Composable
fun AmbientPlayerBackground(
    playerView: View?,
    isPlaying: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    ambientAlpha: Float = 0.65f,
    currentPositionMs: Long = 0L,
    isBuffering: Boolean = false,
    isPanelOpen: Boolean = false,
    applyBlackBorder: Boolean = false,
    videoMargin: Dp = 300.dp,
    isHdrContent: Boolean = false,
    isHdrPq: Boolean = false,
    isExternalCodecSurface: Boolean = false,
    blackBorderAlpha: Float? = null,
) {
    val enabledAlpha by
        animateFloatAsState(
            targetValue = if (enabled) ambientAlpha else 0f,
            animationSpec = tween(durationMillis = 400, easing = LinearEasing),
            label = "ambientEnabledAlpha",
        )
    val animatedBorderAlpha by
        animateFloatAsState(
            targetValue = if (applyBlackBorder) 1f else 0f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            label = "ambientBlackBorderAlpha",
        )
    val resolvedBlackBorderAlpha = (blackBorderAlpha ?: animatedBorderAlpha).coerceIn(0f, 1f)

    val context = LocalContext.current
    var hdrFallbackTriggered by remember(playerView, isHdrContent) { mutableStateOf(false) }
    val isDisplayHdr = remember(context) { context.isHdrDisplayCapable() }
    val canUseHdrCanvas = isHdrContent && !hdrFallbackTriggered && isDisplayHdr
    val activity = remember(context) { context.findActivity() }
    val shouldRequestHdrWindow =
        canUseHdrCanvas && playerView != null && (enabled || enabledAlpha > 0f)

    DisposableEffect(activity, shouldRequestHdrWindow) {
        val window = activity?.window
        if (!shouldRequestHdrWindow || window == null) {
            return@DisposableEffect onDispose {}
        }
        val previousColorMode = window.colorMode
        if (previousColorMode != ActivityInfo.COLOR_MODE_HDR) {
            runCatching { window.colorMode = ActivityInfo.COLOR_MODE_HDR }
        }
        onDispose {
            if (previousColorMode != ActivityInfo.COLOR_MODE_HDR) {
                runCatching { window.colorMode = previousColorMode }
            }
        }
    }

    if (playerView == null || (enabledAlpha <= 0f && !enabled)) return

    if (canUseHdrCanvas) {
        HdrAmbientPlayerBackground(
            playerView = playerView,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            enabled = enabled,
            enabledAlpha = enabledAlpha,
            modifier = modifier,
            currentPositionMs = currentPositionMs,
            blackBorderAlpha = resolvedBlackBorderAlpha,
            videoMargin = videoMargin,
            isHdrPq = isHdrPq,
            isExternalCodecSurface = isExternalCodecSurface,
            onFallbackToSdr = { hdrFallbackTriggered = true },
        )
    } else {
        SdrAmbientPlayerBackground(
            playerView = playerView,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            enabled = enabled,
            enabledAlpha = enabledAlpha,
            modifier = modifier,
            currentPositionMs = currentPositionMs,
            blackBorderAlpha = resolvedBlackBorderAlpha,
            videoMargin = videoMargin,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private fun Context.isHdrDisplayCapable(): Boolean {
    val resolvedDisplay =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { display }.getOrNull()
        } else {
            null
        } ?: getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    return resolvedDisplay?.isHdr == true
}

@Composable
private fun AmbientCanvasBox(
    modifier: Modifier,
    hasDrawnFirstFrame: Boolean,
    enabledAlpha: Float,
    frameRevision: Long,
    blackBorderAlpha: Float,
    videoMargin: Dp,
    displayBitmap: Bitmap,
    displayImageBitmap: ImageBitmap,
) {
    val currentBlackBorderAlpha by rememberUpdatedState(blackBorderAlpha)
    Box(modifier = modifier) {
        if (hasDrawnFirstFrame) {
            Canvas(
                modifier =
                    Modifier.matchParentSize()
                        .alpha(enabledAlpha)
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(64.dp)
                            } else {
                                Modifier
                            },
                        ),
            ) {
                // Read revision and border states to trigger redraw when buffers or border fade
                // change
                val rev = frameRevision
                val borderAlpha = currentBlackBorderAlpha
                if (rev >= 0L && !displayBitmap.isRecycled) {
                    drawAmbientCanvasContent(
                        image = displayImageBitmap,
                        videoMarginPx = videoMargin.toPx(),
                        blackBorderAlpha = borderAlpha,
                    )
                }
            }
        }
    }
}

@Composable
private fun SdrAmbientPlayerBackground(
    playerView: View,
    isPlaying: Boolean,
    isBuffering: Boolean,
    enabled: Boolean,
    enabledAlpha: Float,
    modifier: Modifier,
    currentPositionMs: Long,
    blackBorderAlpha: Float,
    videoMargin: Dp,
) {
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentIsBuffering by rememberUpdatedState(isBuffering)
    val currentPositionState by rememberUpdatedState(currentPositionMs)
    val captureMutex = remember { Mutex() }

    val copySlot = remember { PixelCopySlot { createBitmap(GRID_WIDTH, GRID_HEIGHT) } }
    val displayBitmap = remember { createBitmap(GRID_WIDTH, GRID_HEIGHT) }
    val displayImageBitmap = remember(displayBitmap) { displayBitmap.asImageBitmap() }

    // Working pixel buffers
    val capturePixels = remember { IntArray(PIXEL_COUNT) }
    val blurredTargetPixels = remember { IntArray(PIXEL_COUNT) }
    val tempPixels = remember { IntArray(PIXEL_COUNT) }
    val displayPixels = remember { IntArray(PIXEL_COUNT) }

    // Target color channel values set by periodic sampling
    val targetR = remember { FloatArray(PIXEL_COUNT) }
    val targetG = remember { FloatArray(PIXEL_COUNT) }
    val targetB = remember { FloatArray(PIXEL_COUNT) }

    // Current displayed color channel values interpolated on each display frame
    val currentR = remember { FloatArray(PIXEL_COUNT) }
    val currentG = remember { FloatArray(PIXEL_COUNT) }
    val currentB = remember { FloatArray(PIXEL_COUNT) }

    var hasDrawnFirstFrame by remember { mutableStateOf(false) }
    var frameRevision by remember { mutableLongStateOf(0L) }

    var copyHandler by remember { mutableStateOf<Handler?>(null) }

    DisposableEffect(Unit) {
        val copyThread = HandlerThread("FindroidAmbientPixelCopy").apply { start() }
        val localHandler = Handler(copyThread.looper)
        copyHandler = localHandler
        onDispose {
            copySlot.dispose(localHandler)
            copyThread.quitSafely()
            copyHandler = null
            if (!displayBitmap.isRecycled) displayBitmap.recycle()
        }
    }

    suspend fun captureAndSetTarget(immediate: Boolean = false) {
        if (!captureMutex.tryLock()) return
        try {
            val handler = copyHandler ?: return
            val surfaceView = findSurfaceView(playerView)
            if (
                surfaceView != null &&
                    surfaceView.holder.surface.isValid &&
                    surfaceView.width > 0 &&
                    surfaceView.height > 0
            ) {
                var captured = false
                copySlot.capture(surfaceView, handler) { bitmap ->
                    withContext(Dispatchers.Default) {
                        bitmap.getPixels(
                            capturePixels,
                            0,
                            GRID_WIDTH,
                            0,
                            0,
                            GRID_WIDTH,
                            GRID_HEIGHT,
                        )

                        // Apply separable blur to the captured frame
                        applyFastSeparableBlur(
                            src = capturePixels,
                            dst = blurredTargetPixels,
                            temp = tempPixels,
                        )
                    }
                    captured = true
                }

                if (captured) {
                    // Publish target and snap channels on Main thread to avoid racing the VSync
                    // loop
                    withContext(Dispatchers.Main.immediate) {
                        val snap = immediate || !hasDrawnFirstFrame
                        for (i in 0 until PIXEL_COUNT) {
                            val c = blurredTargetPixels[i]
                            val r = (c ushr 16 and 0xFF).toFloat()
                            val g = (c ushr 8 and 0xFF).toFloat()
                            val b = (c and 0xFF).toFloat()

                            targetR[i] = r
                            targetG[i] = g
                            targetB[i] = b

                            if (snap) {
                                currentR[i] = r
                                currentG[i] = g
                                currentB[i] = b
                                displayPixels[i] =
                                    (0xFF shl 24) or
                                        (r.toInt().coerceIn(0, 255) shl 16) or
                                        (g.toInt().coerceIn(0, 255) shl 8) or
                                        b.toInt().coerceIn(0, 255)
                            }
                        }

                        if (snap && !displayBitmap.isRecycled) {
                            displayBitmap.setPixels(
                                displayPixels,
                                0,
                                GRID_WIDTH,
                                0,
                                0,
                                GRID_WIDTH,
                                GRID_HEIGHT,
                            )
                            hasDrawnFirstFrame = true
                            frameRevision++
                        }
                    }
                }
            }
        } finally {
            captureMutex.unlock()
        }
    }

    // Continuous pixel interpolation loop running on display VSync (capped at 60 FPS)
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var lastDrawnNanos = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (lastDrawnNanos == 0L) {
                    lastDrawnNanos = now
                    return@withFrameNanos
                }

                val dtNanos = now - lastDrawnNanos
                if (dtNanos < MIN_FRAME_INTERVAL_NANOS) {
                    return@withFrameNanos
                }

                val dt = (dtNanos / 1_000_000_000f).coerceIn(0.001f, 0.1f)
                lastDrawnNanos = now

                if (!hasDrawnFirstFrame) return@withFrameNanos

                val factor = 1f - exp(-dt / MORPH_TIME_CONSTANT_SECONDS)
                var hasChanges = false

                for (i in 0 until PIXEL_COUNT) {
                    val tR = targetR[i]
                    val tG = targetG[i]
                    val tB = targetB[i]

                    val cR = currentR[i]
                    val cG = currentG[i]
                    val cB = currentB[i]

                    val diffR = tR - cR
                    val diffG = tG - cG
                    val diffB = tB - cB

                    if (abs(diffR) > 0.25f || abs(diffG) > 0.25f || abs(diffB) > 0.25f) {
                        hasChanges = true
                        val nR = cR + diffR * factor
                        val nG = cG + diffG * factor
                        val nB = cB + diffB * factor

                        currentR[i] = nR
                        currentG[i] = nG
                        currentB[i] = nB

                        displayPixels[i] =
                            (0xFF shl 24) or
                                (nR.toInt().coerceIn(0, 255) shl 16) or
                                (nG.toInt().coerceIn(0, 255) shl 8) or
                                nB.toInt().coerceIn(0, 255)
                    }
                }

                if (hasChanges && !displayBitmap.isRecycled) {
                    displayBitmap.setPixels(
                        displayPixels,
                        0,
                        GRID_WIDTH,
                        0,
                        0,
                        GRID_WIDTH,
                        GRID_HEIGHT,
                    )
                    frameRevision++
                }
            }
        }
    }

    // Sampling loop capturing frames at regular intervals, seeks, and buffering transitions
    LaunchedEffect(playerView, enabled) {
        if (!enabled) return@LaunchedEffect
        runAmbientSamplingLoop(
            isPlaying = { currentIsPlaying },
            isBuffering = { currentIsBuffering },
            positionMs = { currentPositionState },
            hasDrawnFirstFrame = { hasDrawnFirstFrame },
            capture = { immediate -> captureAndSetTarget(immediate) },
        )
    }

    AmbientCanvasBox(
        modifier = modifier,
        hasDrawnFirstFrame = hasDrawnFirstFrame,
        enabledAlpha = enabledAlpha,
        frameRevision = frameRevision,
        blackBorderAlpha = blackBorderAlpha,
        videoMargin = videoMargin,
        displayBitmap = displayBitmap,
        displayImageBitmap = displayImageBitmap,
    )
}

@Composable
private fun HdrAmbientPlayerBackground(
    playerView: View,
    isPlaying: Boolean,
    isBuffering: Boolean,
    enabled: Boolean,
    enabledAlpha: Float,
    modifier: Modifier,
    currentPositionMs: Long,
    blackBorderAlpha: Float,
    videoMargin: Dp,
    isHdrPq: Boolean,
    isExternalCodecSurface: Boolean,
    onFallbackToSdr: () -> Unit,
) {
    val captureMode =
        remember(isExternalCodecSurface) {
            resolveHdrCaptureMode(Build.VERSION.SDK_INT, isExternalCodecSurface)
        }
    val useHdrWindowRange = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val captureColorSpace =
        remember(captureMode) {
            when (captureMode) {
                HdrCaptureMode.DIRECT_BT2020_PQ ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        ColorSpace.get(ColorSpace.Named.BT2020_PQ)
                    } else {
                        ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB)
                    }
                HdrCaptureMode.TAGGED_LINEAR_SCRGB ->
                    ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB)
                HdrCaptureMode.RAW_UNTAGGED_BT2020 -> ColorSpace.get(ColorSpace.Named.EXTENDED_SRGB)
            }
        }
    val displayColorSpace = remember { ColorSpace.get(ColorSpace.Named.LINEAR_EXTENDED_SRGB) }
    val bitmapsResult =
        remember(captureColorSpace, displayColorSpace) {
            var captureBmp: Bitmap? = null
            runCatching {
                captureBmp =
                    createBitmap(
                        GRID_WIDTH,
                        GRID_HEIGHT,
                        Bitmap.Config.RGBA_F16,
                        true,
                        captureColorSpace,
                    )
                val displayBmp =
                    createBitmap(
                        GRID_WIDTH,
                        GRID_HEIGHT,
                        Bitmap.Config.RGBA_F16,
                        true,
                        displayColorSpace,
                    )
                captureBmp!! to displayBmp
            }
                .onFailure { captureBmp?.let { bmp -> if (!bmp.isRecycled) bmp.recycle() } }
        }
    val bitmaps = bitmapsResult.getOrNull()
    if (bitmaps == null) {
        LaunchedEffect(Unit) {
            Timber.w(
                bitmapsResult.exceptionOrNull(),
                "HDR ambient: failed to allocate %s RGBA_F16 bitmaps, falling back to SDR",
                captureColorSpace.name,
            )
            onFallbackToSdr()
        }
        return
    }
    val (initialCaptureBitmap, displayBitmap) = bitmaps
    val displayImageBitmap = remember(displayBitmap) { displayBitmap.asImageBitmap() }

    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentIsBuffering by rememberUpdatedState(isBuffering)
    val currentPositionState by rememberUpdatedState(currentPositionMs)
    val currentIsHdrPq by rememberUpdatedState(isHdrPq)
    val currentOnFallback by rememberUpdatedState(onFallbackToSdr)
    val captureMutex = remember { Mutex() }

    val copySlot =
        remember(initialCaptureBitmap, captureColorSpace) {
            PixelCopySlot(initialCaptureBitmap) {
                createBitmap(
                    GRID_WIDTH,
                    GRID_HEIGHT,
                    Bitmap.Config.RGBA_F16,
                    true,
                    captureColorSpace,
                )
            }
        }

    val captureShortBuffer = remember {
        ByteBuffer.allocateDirect(PIXEL_COUNT * 4 * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
    }
    val displayShortBuffer = remember {
        ByteBuffer.allocateDirect(PIXEL_COUNT * 4 * 2)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
    }
    val rawR = remember { FloatArray(PIXEL_COUNT) }
    val rawG = remember { FloatArray(PIXEL_COUNT) }
    val rawB = remember { FloatArray(PIXEL_COUNT) }
    val blurredR = remember { FloatArray(PIXEL_COUNT) }
    val blurredG = remember { FloatArray(PIXEL_COUNT) }
    val blurredB = remember { FloatArray(PIXEL_COUNT) }
    val tempBlur = remember { FloatArray(PIXEL_COUNT) }

    val targetR = remember { FloatArray(PIXEL_COUNT) }
    val targetG = remember { FloatArray(PIXEL_COUNT) }
    val targetB = remember { FloatArray(PIXEL_COUNT) }

    val currentR = remember { FloatArray(PIXEL_COUNT) }
    val currentG = remember { FloatArray(PIXEL_COUNT) }
    val currentB = remember { FloatArray(PIXEL_COUNT) }

    var hasDrawnFirstFrame by remember { mutableStateOf(false) }
    var frameRevision by remember { mutableLongStateOf(0L) }
    var consecutiveCopyFailures by remember { mutableIntStateOf(0) }
    var loggedFirstCapture by remember(playerView, captureMode, isHdrPq) { mutableStateOf(false) }
    var loggedFirstCopyError by remember(playerView, captureMode, isHdrPq) { mutableStateOf(false) }
    var copyHandler by remember { mutableStateOf<Handler?>(null) }

    @SuppressLint("HalfFloat") val halfOne = remember { Half.toHalf(1f) }

    @SuppressLint("HalfFloat")
    fun publishDisplayPixels() {
        if (displayBitmap.isRecycled) return
        displayShortBuffer.rewind()
        for (i in 0 until PIXEL_COUNT) {
            displayShortBuffer.put(Half.toHalf(currentR[i]))
            displayShortBuffer.put(Half.toHalf(currentG[i]))
            displayShortBuffer.put(Half.toHalf(currentB[i]))
            displayShortBuffer.put(halfOne)
        }
        displayShortBuffer.rewind()
        displayBitmap.copyPixelsFromBuffer(displayShortBuffer)
        frameRevision++
    }

    DisposableEffect(copySlot, displayBitmap) {
        val copyThread = HandlerThread("FindroidAmbientHdrPixelCopy").apply { start() }
        val localHandler = Handler(copyThread.looper)
        copyHandler = localHandler
        onDispose {
            copySlot.dispose(localHandler)
            copyThread.quitSafely()
            copyHandler = null
            if (!displayBitmap.isRecycled) displayBitmap.recycle()
        }
    }

    suspend fun captureAndSetTarget(immediate: Boolean = false) {
        if (!captureMutex.tryLock()) return
        try {
            val handler = copyHandler ?: return
            val surfaceView = findSurfaceView(playerView)
            if (
                surfaceView != null &&
                    surfaceView.holder.surface.isValid &&
                    surfaceView.width > 0 &&
                    surfaceView.height > 0
            ) {
                var captured = false
                val isPq = currentIsHdrPq
                val pqScale =
                    if (captureMode == HdrCaptureMode.TAGGED_LINEAR_SCRGB && isPq) {
                        PQ_LINEAR_TO_SCRGB
                    } else {
                        1f
                    }
                var rawMax = 0f
                var outMax = 0f
                val copyResult =
                    copySlot.capture(surfaceView, handler) { bitmap ->
                        withContext(Dispatchers.Default) {
                            captureShortBuffer.clear()
                            bitmap.copyPixelsToBuffer(captureShortBuffer)
                            captureShortBuffer.rewind()

                            // Decode captured pixels into linear scRGB before blurring and soft
                            // highlight compression
                            for (i in 0 until PIXEL_COUNT) {
                                val base = i * 4
                                when (captureMode) {
                                    HdrCaptureMode.DIRECT_BT2020_PQ -> {
                                        bt2020LinearToScRgb(
                                            r2020 =
                                                pqToLinearChannel(
                                                    readNormalizedHalfChannel(
                                                        captureShortBuffer.get(base),
                                                    ),
                                                ),
                                            g2020 =
                                                pqToLinearChannel(
                                                    readNormalizedHalfChannel(
                                                        captureShortBuffer.get(base + 1),
                                                    ),
                                                ),
                                            b2020 =
                                                pqToLinearChannel(
                                                    readNormalizedHalfChannel(
                                                        captureShortBuffer.get(base + 2),
                                                    ),
                                                ),
                                            outR = rawR,
                                            outG = rawG,
                                            outB = rawB,
                                            index = i,
                                        )
                                        rawMax = maxOf(rawMax, rawR[i], rawG[i], rawB[i])
                                    }
                                    HdrCaptureMode.TAGGED_LINEAR_SCRGB -> {
                                        val r =
                                            readExtendedHalfChannel(captureShortBuffer.get(base))
                                        val g =
                                            readExtendedHalfChannel(
                                                captureShortBuffer.get(base + 1),
                                            )
                                        val b =
                                            readExtendedHalfChannel(
                                                captureShortBuffer.get(base + 2),
                                            )
                                        rawMax = maxOf(rawMax, r, g, b)
                                        rawR[i] = r * pqScale
                                        rawG[i] = g * pqScale
                                        rawB[i] = b * pqScale
                                    }
                                    HdrCaptureMode.RAW_UNTAGGED_BT2020 -> {
                                        val rCode =
                                            readNormalizedHalfChannel(
                                                captureShortBuffer.get(base),
                                            )
                                        val gCode =
                                            readNormalizedHalfChannel(
                                                captureShortBuffer.get(base + 1),
                                            )
                                        val bCode =
                                            readNormalizedHalfChannel(
                                                captureShortBuffer.get(base + 2),
                                            )
                                        rawMax = maxOf(rawMax, rCode, gCode, bCode)
                                        if (isPq) {
                                            bt2020LinearToScRgb(
                                                r2020 = pqToLinearChannel(rCode),
                                                g2020 = pqToLinearChannel(gCode),
                                                b2020 = pqToLinearChannel(bCode),
                                                outR = rawR,
                                                outG = rawG,
                                                outB = rawB,
                                                index = i,
                                            )
                                        } else {
                                            hlgBt2020ToScRgb(
                                                rHlg = rCode,
                                                gHlg = gCode,
                                                bHlg = bCode,
                                                outR = rawR,
                                                outG = rawG,
                                                outB = rawB,
                                                index = i,
                                            )
                                        }
                                    }
                                }
                            }

                            val blurPasses =
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 1 else 2
                            applySeparableBlurFloat(
                                src = rawR,
                                dst = blurredR,
                                temp = tempBlur,
                                width = GRID_WIDTH,
                                height = GRID_HEIGHT,
                                passes = blurPasses,
                            )
                            applySeparableBlurFloat(
                                src = rawG,
                                dst = blurredG,
                                temp = tempBlur,
                                width = GRID_WIDTH,
                                height = GRID_HEIGHT,
                                passes = blurPasses,
                            )
                            applySeparableBlurFloat(
                                src = rawB,
                                dst = blurredB,
                                temp = tempBlur,
                                width = GRID_WIDTH,
                                height = GRID_HEIGHT,
                                passes = blurPasses,
                            )

                            val softKnee =
                                if (useHdrWindowRange) SCRGB_SOFT_KNEE
                                else SCRGB_SDR_WINDOW_SOFT_KNEE
                            val peakCeiling =
                                if (useHdrWindowRange) SCRGB_PEAK_CEILING
                                else SCRGB_SDR_WINDOW_PEAK_CEILING
                            for (i in 0 until PIXEL_COUNT) {
                                softLimitScRgbPixel(
                                    r = blurredR[i],
                                    g = blurredG[i],
                                    b = blurredB[i],
                                    outR = blurredR,
                                    outG = blurredG,
                                    outB = blurredB,
                                    index = i,
                                    softKnee = softKnee,
                                    peakCeiling = peakCeiling,
                                )
                                outMax = maxOf(outMax, blurredR[i], blurredG[i], blurredB[i])
                            }
                        }
                        captured = true
                    }

                if (
                    copyResult != PixelCopy.SUCCESS &&
                        copyResult != PIXEL_COPY_SKIPPED &&
                        !loggedFirstCopyError
                ) {
                    loggedFirstCopyError = true
                    Timber.d(
                        "HDR ambient capture error: api=%d mode=%s cs=%s isPq=%b code=%d",
                        Build.VERSION.SDK_INT,
                        captureMode.name,
                        captureColorSpace.name,
                        isPq,
                        copyResult,
                    )
                }

                when (copyResult) {
                    PixelCopy.SUCCESS -> {
                        consecutiveCopyFailures = 0
                        if (!loggedFirstCapture) {
                            loggedFirstCapture = true
                            Timber.d(
                                "HDR ambient first capture: api=%d mode=%s cs=%s isPq=%b rawMax=%.4f outMax=%.4f",
                                Build.VERSION.SDK_INT,
                                captureMode.name,
                                captureColorSpace.name,
                                isPq,
                                rawMax,
                                outMax,
                            )
                        }
                    }
                    PIXEL_COPY_SKIPPED,
                    PIXEL_COPY_TIMED_OUT,
                    PixelCopy.ERROR_SOURCE_NO_DATA,
                    PixelCopy.ERROR_SOURCE_INVALID -> return
                    PixelCopy.ERROR_DESTINATION_INVALID -> {
                        Timber.w(
                            "HDR ambient: PixelCopy destination format unsupported, falling back to SDR",
                        )
                        currentOnFallback()
                        return
                    }
                    else -> {
                        if (!hasDrawnFirstFrame) {
                            consecutiveCopyFailures++
                            if (consecutiveCopyFailures >= HDR_PIXEL_COPY_MAX_FAILURES) {
                                Timber.w(
                                    "HDR ambient: PixelCopy failed %d times on startup (code=%d), falling back to SDR",
                                    consecutiveCopyFailures,
                                    copyResult,
                                )
                                currentOnFallback()
                            }
                        }
                        return
                    }
                }

                if (captured) {
                    // Publish target and snap channels on Main thread to avoid racing the VSync
                    // loop
                    withContext(Dispatchers.Main.immediate) {
                        val snap = immediate || !hasDrawnFirstFrame
                        for (i in 0 until PIXEL_COUNT) {
                            targetR[i] = blurredR[i]
                            targetG[i] = blurredG[i]
                            targetB[i] = blurredB[i]
                            if (snap) {
                                currentR[i] = blurredR[i]
                                currentG[i] = blurredG[i]
                                currentB[i] = blurredB[i]
                            }
                        }

                        if (snap) {
                            hasDrawnFirstFrame = true
                            publishDisplayPixels()
                        }
                    }
                }
            }
        } finally {
            captureMutex.unlock()
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var lastDrawnNanos = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (lastDrawnNanos == 0L) {
                    lastDrawnNanos = now
                    return@withFrameNanos
                }

                val dtNanos = now - lastDrawnNanos
                if (dtNanos < MIN_FRAME_INTERVAL_NANOS) {
                    return@withFrameNanos
                }

                val dt = (dtNanos / 1_000_000_000f).coerceIn(0.001f, 0.1f)
                lastDrawnNanos = now

                if (!hasDrawnFirstFrame) return@withFrameNanos

                val factor = 1f - exp(-dt / MORPH_TIME_CONSTANT_SECONDS)
                var hasChanges = false

                for (i in 0 until PIXEL_COUNT) {
                    val diffR = targetR[i] - currentR[i]
                    val diffG = targetG[i] - currentG[i]
                    val diffB = targetB[i] - currentB[i]

                    if (
                        abs(diffR) > HDR_MORPH_EPSILON ||
                            abs(diffG) > HDR_MORPH_EPSILON ||
                            abs(diffB) > HDR_MORPH_EPSILON
                    ) {
                        hasChanges = true
                        currentR[i] = currentR[i] + diffR * factor
                        currentG[i] = currentG[i] + diffG * factor
                        currentB[i] = currentB[i] + diffB * factor
                    }
                }

                if (hasChanges) {
                    publishDisplayPixels()
                }
            }
        }
    }

    LaunchedEffect(playerView, enabled) {
        if (!enabled) return@LaunchedEffect
        runAmbientSamplingLoop(
            isPlaying = { currentIsPlaying },
            isBuffering = { currentIsBuffering },
            positionMs = { currentPositionState },
            hasDrawnFirstFrame = { hasDrawnFirstFrame },
            capture = { immediate -> captureAndSetTarget(immediate) },
        )
    }

    AmbientCanvasBox(
        modifier = modifier,
        hasDrawnFirstFrame = hasDrawnFirstFrame,
        enabledAlpha = enabledAlpha,
        frameRevision = frameRevision,
        blackBorderAlpha = blackBorderAlpha,
        videoMargin = videoMargin,
        displayBitmap = displayBitmap,
        displayImageBitmap = displayImageBitmap,
    )
}

@SuppressLint("HalfFloat")
private fun readNormalizedHalfChannel(halfBits: Short): Float {
    val value = Half.toFloat(halfBits)
    return if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
}

@SuppressLint("HalfFloat")
private fun readExtendedHalfChannel(halfBits: Short): Float {
    val value = Half.toFloat(halfBits)
    return if (value.isFinite()) value else 0f
}

private fun DrawScope.drawAmbientCanvasContent(
    image: ImageBitmap,
    videoMarginPx: Float,
    blackBorderAlpha: Float,
) {
    val marginXPx = videoMarginPx.coerceAtMost(size.width * 0.4f)
    val marginYPx = videoMarginPx.coerceAtMost(size.height * 0.4f)
    val videoWidthPx = (size.width - 2 * marginXPx).coerceAtLeast(1f)
    val videoHeightPx = (size.height - 2 * marginYPx).coerceAtLeast(1f)

    drawExtrudedAmbient(
        image = image,
        alpha = 1f,
        marginX = marginXPx,
        marginY = marginYPx,
        videoWidth = videoWidthPx,
        videoHeight = videoHeightPx,
    )

    val borderAlpha = blackBorderAlpha.coerceIn(0f, 1f)
    if (borderAlpha > 0.001f) {
        val borderColor = Color.Black.copy(alpha = borderAlpha)
        if (marginYPx > 0f) {
            drawRect(
                brush =
                    Brush.verticalGradient(
                        colors = listOf(borderColor, Color.Transparent),
                        startY = 0f,
                        endY = marginYPx,
                    ),
                topLeft = Offset.Zero,
                size = Size(size.width, marginYPx),
            )
        }
        val bottomY = marginYPx + videoHeightPx
        val bottomH = size.height - bottomY
        if (bottomH > 0f) {
            drawRect(
                brush =
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, borderColor),
                        startY = bottomY,
                        endY = size.height,
                    ),
                topLeft = Offset(0f, bottomY),
                size = Size(size.width, bottomH),
            )
        }
        if (marginXPx > 0f) {
            drawRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(borderColor, Color.Transparent),
                        startX = 0f,
                        endX = marginXPx,
                    ),
                topLeft = Offset.Zero,
                size = Size(marginXPx, size.height),
            )
        }
        val rightX = marginXPx + videoWidthPx
        val rightW = size.width - rightX
        if (rightW > 0f) {
            drawRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, borderColor),
                        startX = rightX,
                        endX = size.width,
                    ),
                topLeft = Offset(rightX, 0f),
                size = Size(rightW, size.height),
            )
        }
    }
}

/**
 * Renders the ambient texture using 9-slice edge extrusion:
 * - Center is mapped 1:1 behind the video.
 * - Top, bottom, left, and right outer margins are filled by stretching only the respective outer
 *   edge pixel slices.
 */
private fun DrawScope.drawExtrudedAmbient(
    image: ImageBitmap,
    alpha: Float,
    marginX: Float,
    marginY: Float,
    videoWidth: Float,
    videoHeight: Float,
) {
    val srcW = image.width
    val srcH = image.height
    if (srcW <= 0 || srcH <= 0) return

    val mX = marginX.toInt()
    val mY = marginY.toInt()
    val vW = videoWidth.toInt()
    val vH = videoHeight.toInt()

    val totalW = size.width.toInt()
    val totalH = size.height.toInt()

    val rightEdgeX = mX + vW
    val bottomEdgeY = mY + vH

    val rightMarginW = (totalW - rightEdgeX).coerceAtLeast(0)
    val bottomMarginH = (totalH - bottomEdgeY).coerceAtLeast(0)

    // 1. Center
    drawImage(
        image = image,
        srcOffset = IntOffset(0, 0),
        srcSize = IntSize(srcW, srcH),
        dstOffset = IntOffset(mX, mY),
        dstSize = IntSize(vW, vH),
        alpha = alpha,
        filterQuality = FilterQuality.Medium,
    )

    // 2. Top Edge Extrusion
    if (mY > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(0, 0),
            srcSize = IntSize(srcW, 1),
            dstOffset = IntOffset(mX, 0),
            dstSize = IntSize(vW, mY),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }

    // 3. Bottom Edge Extrusion
    if (bottomMarginH > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(0, srcH - 1),
            srcSize = IntSize(srcW, 1),
            dstOffset = IntOffset(mX, bottomEdgeY),
            dstSize = IntSize(vW, bottomMarginH),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }

    // 4. Left Edge Extrusion
    if (mX > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(0, 0),
            srcSize = IntSize(1, srcH),
            dstOffset = IntOffset(0, mY),
            dstSize = IntSize(mX, vH),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }

    // 5. Right Edge Extrusion
    if (rightMarginW > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(srcW - 1, 0),
            srcSize = IntSize(1, srcH),
            dstOffset = IntOffset(rightEdgeX, mY),
            dstSize = IntSize(rightMarginW, vH),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }

    // 6. Top-Left Corner
    if (mX > 0 && mY > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(0, 0),
            srcSize = IntSize(1, 1),
            dstOffset = IntOffset(0, 0),
            dstSize = IntSize(mX, mY),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }

    // 7. Top-Right Corner
    if (rightMarginW > 0 && mY > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(srcW - 1, 0),
            srcSize = IntSize(1, 1),
            dstOffset = IntOffset(rightEdgeX, 0),
            dstSize = IntSize(rightMarginW, mY),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }

    // 8. Bottom-Left Corner
    if (mX > 0 && bottomMarginH > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(0, srcH - 1),
            srcSize = IntSize(1, 1),
            dstOffset = IntOffset(0, bottomEdgeY),
            dstSize = IntSize(mX, bottomMarginH),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }

    // 9. Bottom-Right Corner
    if (rightMarginW > 0 && bottomMarginH > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(srcW - 1, srcH - 1),
            srcSize = IntSize(1, 1),
            dstOffset = IntOffset(rightEdgeX, bottomEdgeY),
            dstSize = IntSize(rightMarginW, bottomMarginH),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** Recursively inspects the view hierarchy to locate the rendering [SurfaceView]. */
private fun findSurfaceView(view: View): SurfaceView? {
    if (view is SurfaceView) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) {
            val found = findSurfaceView(view.getChildAt(i))
            if (found != null) return found
        }
    }
    return null
}

private suspend fun runAmbientSamplingLoop(
    isPlaying: () -> Boolean,
    isBuffering: () -> Boolean,
    positionMs: () -> Long,
    hasDrawnFirstFrame: () -> Boolean,
    capture: suspend (immediate: Boolean) -> Unit,
) {
    capture(!hasDrawnFirstFrame())

    coroutineScope {
        var settleJob: Job? = null

        fun scheduleCaptureBurst(pausedSeek: Boolean) {
            settleJob?.cancel()
            settleJob = launch {
                delay(120.milliseconds)
                capture(false)
                if (pausedSeek && !isPlaying()) {
                    for (waitMs in PAUSED_SEEK_SETTLE_DELAYS_MS) {
                        delay(waitMs.milliseconds)
                        if (isPlaying()) break
                        capture(false)
                    }
                }
            }
        }

        // Capture smoothly on seeks even while paused (running a short bounded settle burst for
        // slow remote/4K keyframe decodes), without sleeping-away battery when idle.
        launch {
            var lastPos = positionMs()
            snapshotFlow(positionMs).collect { pos ->
                val delta = abs(pos - lastPos)
                val shouldTrigger =
                    if (isPlaying()) {
                        delta > 1500L
                    } else {
                        pos != lastPos
                    }
                lastPos = pos
                if (shouldTrigger) {
                    scheduleCaptureBurst(pausedSeek = !isPlaying())
                }
            }
        }

        // Re-capture when buffering/seeking finishes so long remote paused seeks settle accurately.
        launch {
            var previousBuffering = isBuffering()
            snapshotFlow(isBuffering).collect { buffering ->
                val finishedBuffering = previousBuffering && !buffering
                previousBuffering = buffering
                if (finishedBuffering) {
                    settleJob?.cancel()
                    settleJob = launch {
                        capture(false)
                        delay(250.milliseconds)
                        capture(false)
                    }
                }
            }
        }

        // Smoothly morph towards the paused or resumed frame instead of jumping.
        launch {
            var previousPlaying = isPlaying()
            snapshotFlow(isPlaying).collect { playing ->
                if (playing != previousPlaying) {
                    previousPlaying = playing
                    capture(false)
                }
            }
        }

        while (isActive) {
            delay(SAMPLE_INTERVAL_MS.milliseconds)
            if (isPlaying() || !hasDrawnFirstFrame()) {
                capture(false)
            }
        }
    }
}

private class PixelCopySlot(
    initialBitmap: Bitmap? = null,
    private val allocateBitmap: () -> Bitmap,
) {
    private val bitmapRef = AtomicReference<Bitmap?>(initialBitmap)
    private val inFlight = AtomicBoolean(false)
    private val disposed = AtomicBoolean(false)

    suspend fun capture(
        surfaceView: SurfaceView,
        handler: Handler,
        onBitmapReady: suspend (Bitmap) -> Unit,
    ): Int {
        if (disposed.get() || !inFlight.compareAndSet(false, true)) {
            return PIXEL_COPY_SKIPPED
        }

        var reqCompleted = false
        val reqState = AtomicInteger(COPY_STATE_PENDING)
        var bitmap: Bitmap? = null

        try {
            bitmap = bitmapRef.get()
            if (bitmap == null || bitmap.isRecycled) {
                bitmap = runCatching { allocateBitmap() }.getOrNull()
                if (bitmap == null) {
                    inFlight.set(false)
                    return PixelCopy.ERROR_UNKNOWN
                }
                bitmapRef.set(bitmap)
            }

            val activeBitmap = bitmap
            val result =
                withTimeoutOrNull(FRAME_TIMEOUT_MS.milliseconds) {
                    suspendCancellableCoroutine { cont ->
                        if (disposed.get() || activeBitmap.isRecycled) {
                            if (reqState.compareAndSet(COPY_STATE_PENDING, COPY_STATE_COMPLETED)) {
                                inFlight.set(false)
                            }
                            cont.resume(PIXEL_COPY_SKIPPED)
                            return@suspendCancellableCoroutine
                        }
                        try {
                            PixelCopy.request(
                                surfaceView,
                                activeBitmap,
                                { copyResult ->
                                    if (
                                        reqState.compareAndSet(
                                            COPY_STATE_PENDING,
                                            COPY_STATE_COMPLETED,
                                        )
                                    ) {
                                        inFlight.set(false)
                                        if (cont.isActive) {
                                            cont.resume(copyResult)
                                        }
                                    } else if (!activeBitmap.isRecycled) {
                                        // Orphaned after timeout or cancellation: retire cleanly.
                                        activeBitmap.recycle()
                                    }
                                },
                                handler,
                            )
                        } catch (_: Exception) {
                            if (reqState.compareAndSet(COPY_STATE_PENDING, COPY_STATE_COMPLETED)) {
                                inFlight.set(false)
                                if (cont.isActive) {
                                    cont.resume(PixelCopy.ERROR_UNKNOWN)
                                }
                            }
                        }
                    }
                }

            if (result == null) {
                if (reqState.compareAndSet(COPY_STATE_PENDING, COPY_STATE_ORPHANED)) {
                    bitmapRef.compareAndSet(activeBitmap, null)
                    inFlight.set(false)
                }
                return PIXEL_COPY_TIMED_OUT
            }

            reqCompleted = true
            if (result == PixelCopy.SUCCESS && !disposed.get() && !activeBitmap.isRecycled) {
                onBitmapReady(activeBitmap)
            }
            return result
        } catch (t: Throwable) {
            if (!reqCompleted && reqState.compareAndSet(COPY_STATE_PENDING, COPY_STATE_ORPHANED)) {
                if (bitmap != null) {
                    bitmapRef.compareAndSet(bitmap, null)
                }
                inFlight.set(false)
            }
            throw t
        }
    }

    fun dispose(handler: Handler?) {
        if (!disposed.compareAndSet(false, true)) return
        val stale = bitmapRef.getAndSet(null) ?: return
        val posted =
            handler?.post {
                if (!stale.isRecycled) stale.recycle()
            } == true
        if (!posted && !inFlight.get() && !stale.isRecycled) {
            stale.recycle()
        }
    }
}

/** Two-pass separable box blur applied to the working pixel array. */
private fun applyFastSeparableBlur(
    src: IntArray,
    dst: IntArray,
    temp: IntArray,
) {
    val passes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 1 else 2
    var input = src
    val output = dst

    repeat(passes) { pass ->
        // Horizontal blur pass
        for (y in 0 until GRID_HEIGHT) {
            val rowOffset = y * GRID_WIDTH
            for (x in 0 until GRID_WIDTH) {
                val x0 = if (x > 0) x - 1 else 0
                val x1 = x
                val x2 = if (x < GRID_WIDTH - 1) x + 1 else GRID_WIDTH - 1

                val c0 = input[rowOffset + x0]
                val c1 = input[rowOffset + x1]
                val c2 = input[rowOffset + x2]

                val a =
                    (((c0 ushr 24) and 0xFF) + ((c1 ushr 24) and 0xFF) + ((c2 ushr 24) and 0xFF)) /
                        3
                val r =
                    (((c0 ushr 16) and 0xFF) + ((c1 ushr 16) and 0xFF) + ((c2 ushr 16) and 0xFF)) /
                        3
                val g =
                    (((c0 ushr 8) and 0xFF) + ((c1 ushr 8) and 0xFF) + ((c2 ushr 8) and 0xFF)) / 3
                val b = ((c0 and 0xFF) + (c1 and 0xFF) + (c2 and 0xFF)) / 3

                temp[rowOffset + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        // Vertical blur pass
        for (x in 0 until GRID_WIDTH) {
            for (y in 0 until GRID_HEIGHT) {
                val y0 = if (y > 0) y - 1 else 0
                val y1 = y
                val y2 = if (y < GRID_HEIGHT - 1) y + 1 else GRID_HEIGHT - 1

                val c0 = temp[y0 * GRID_WIDTH + x]
                val c1 = temp[y1 * GRID_WIDTH + x]
                val c2 = temp[y2 * GRID_WIDTH + x]

                val a =
                    (((c0 ushr 24) and 0xFF) + ((c1 ushr 24) and 0xFF) + ((c2 ushr 24) and 0xFF)) /
                        3
                val r =
                    (((c0 ushr 16) and 0xFF) + ((c1 ushr 16) and 0xFF) + ((c2 ushr 16) and 0xFF)) /
                        3
                val g =
                    (((c0 ushr 8) and 0xFF) + ((c1 ushr 8) and 0xFF) + ((c2 ushr 8) and 0xFF)) / 3
                val b = ((c0 and 0xFF) + (c1 and 0xFF) + (c2 and 0xFF)) / 3

                output[y * GRID_WIDTH + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        if (pass == 0 && passes > 1) {
            input = output
        }
    }
}

@Composable
private fun AmbientGlowPreviewContent(
    applyBlackBorder: Boolean,
    videoMargin: Dp,
) {
    val previewImage = remember {
        val pixels =
            IntArray(PIXEL_COUNT) { index ->
                val x = index % GRID_WIDTH
                val y = index / GRID_WIDTH
                val r = (40 + x * 14).coerceIn(0, 255)
                val g = (30 + y * 22).coerceIn(0, 255)
                val b = (220 - x * 8).coerceIn(0, 255)
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        createBitmap(GRID_WIDTH, GRID_HEIGHT)
            .apply {
                setPixels(pixels, 0, GRID_WIDTH, 0, 0, GRID_WIDTH, GRID_HEIGHT)
            }
            .asImageBitmap()
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Canvas(
                modifier =
                    Modifier.fillMaxSize()
                        .alpha(0.65f)
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(64.dp)
                            } else {
                                Modifier
                            },
                        ),
            ) {
                drawAmbientCanvasContent(
                    image = previewImage,
                    videoMarginPx = videoMargin.toPx(),
                    blackBorderAlpha = if (applyBlackBorder) 1f else 0f,
                )
            }
        }
    }
}

@Preview(
    name = "Ambient Glow - Fullscreen",
    showBackground = true,
    backgroundColor = 0xFF000000,
    widthDp = 360,
    heightDp = 200,
)
@Composable
private fun AmbientPlayerBackgroundFullscreenPreview() {
    AmbientGlowPreviewContent(
        applyBlackBorder = false,
        videoMargin = 0.dp,
    )
}

@Preview(
    name = "Ambient Glow - Shrunk with Black Border",
    showBackground = true,
    backgroundColor = 0xFF000000,
    widthDp = 360,
    heightDp = 200,
)
@Composable
private fun AmbientPlayerBackgroundShrunkPreview() {
    AmbientGlowPreviewContent(
        applyBlackBorder = true,
        videoMargin = 48.dp,
    )
}

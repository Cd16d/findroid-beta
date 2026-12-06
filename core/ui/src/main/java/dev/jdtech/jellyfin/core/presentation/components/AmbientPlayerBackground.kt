package dev.jdtech.jellyfin.core.presentation.components

import android.annotation.SuppressLint
import android.content.Context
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
import androidx.annotation.RequiresApi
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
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
private const val HDR_MORPH_EPSILON = 0.0008f
private const val HDR_PIXEL_COPY_MAX_FAILURES = 3
private const val PIXEL_COPY_SKIPPED = -1
private const val PIXEL_COPY_TIMED_OUT = -2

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
 * When [isHdrContent] is `true` on an HDR-capable Android 14+ display, sampling and rendering stay
 * in BT.2020 PQ via a dedicated HDR [SurfaceView] behind the video layer so HDR gamut and luminance
 * match the video without triggering SDR dimming.
 *
 * @param playerView Active [View] containing the rendering [SurfaceView].
 * @param isPlaying Whether media is currently actively playing.
 * @param enabled Whether ambient mode is enabled.
 * @param modifier [Modifier] applied to the ambient background container.
 * @param ambientAlpha Alpha multiplier for the ambient glow overlay.
 * @param currentPositionMs Current playback position to trigger immediate capture on seek.
 * @param isPanelOpen Whether the side panel is currently open.
 * @param applyBlackBorder Whether to apply edge falloff towards dark borders when shrunk.
 * @param videoMargin Margin surrounding the active video rect to extrude edges into.
 * @param isHdrContent Whether active video output uses HDR (PQ or HLG).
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
    isPanelOpen: Boolean = false,
    applyBlackBorder: Boolean = false,
    videoMargin: Dp = 300.dp,
    isHdrContent: Boolean = false,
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

    if (playerView == null || (enabledAlpha <= 0f && !enabled)) return

    val context = LocalContext.current
    var hdrFallbackTriggered by remember(playerView, isHdrContent) { mutableStateOf(false) }
    val isDisplayHdr = remember(context) { context.isHdrDisplayCapable() }
    val canUseHdrSurface =
        isHdrContent &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !hdrFallbackTriggered &&
            isDisplayHdr

    if (canUseHdrSurface) {
        HdrAmbientPlayerBackground(
            playerView = playerView,
            isPlaying = isPlaying,
            enabled = enabled,
            enabledAlpha = enabledAlpha,
            modifier = modifier,
            currentPositionMs = currentPositionMs,
            blackBorderAlpha = resolvedBlackBorderAlpha,
            videoMargin = videoMargin,
            onFallbackToSdr = { hdrFallbackTriggered = true },
        )
    } else {
        SdrAmbientPlayerBackground(
            playerView = playerView,
            isPlaying = isPlaying,
            enabled = enabled,
            enabledAlpha = enabledAlpha,
            modifier = modifier,
            currentPositionMs = currentPositionMs,
            blackBorderAlpha = resolvedBlackBorderAlpha,
            videoMargin = videoMargin,
        )
    }
}

private fun Context.isHdrDisplayCapable(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        return false
    }
    val resolvedDisplay =
        runCatching { display }.getOrNull()
            ?: getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    return resolvedDisplay?.isHdr == true
}

@Composable
private fun SdrAmbientPlayerBackground(
    playerView: View,
    isPlaying: Boolean,
    enabled: Boolean,
    enabledAlpha: Float,
    modifier: Modifier,
    currentPositionMs: Long,
    blackBorderAlpha: Float,
    videoMargin: Dp,
) {
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentPositionState by rememberUpdatedState(currentPositionMs)
    val currentBlackBorderAlpha by rememberUpdatedState(blackBorderAlpha)
    val captureMutex = remember { Mutex() }

    // Persistent bitmaps for capture and display
    val captureBitmap = remember { createBitmap(GRID_WIDTH, GRID_HEIGHT) }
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
    val copyInFlight = remember { AtomicBoolean(false) }

    var copyHandler by remember { mutableStateOf<Handler?>(null) }

    DisposableEffect(Unit) {
        val copyThread = HandlerThread("FindroidAmbientPixelCopy").apply { start() }
        val localHandler = Handler(copyThread.looper)
        copyHandler = localHandler
        onDispose {
            val posted = localHandler.post {
                if (!captureBitmap.isRecycled) captureBitmap.recycle()
            }
            if (!posted && !captureBitmap.isRecycled) {
                captureBitmap.recycle()
            }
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
                val copyResult = requestTinyFrame(surfaceView, captureBitmap, handler, copyInFlight)
                if (copyResult == PixelCopy.SUCCESS && !captureBitmap.isRecycled) {
                    withContext(Dispatchers.Default) {
                        captureBitmap.getPixels(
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

    // Sampling loop capturing frames at regular intervals
    LaunchedEffect(playerView, enabled) {
        if (!enabled) return@LaunchedEffect

        captureAndSetTarget(immediate = !hasDrawnFirstFrame)

        coroutineScope {
            // Capture smoothly on seeks without restarting or snapping already-rendered colors
            launch {
                var lastPos = currentPositionState
                var seekCaptureJob: Job? = null
                snapshotFlow { currentPositionState }
                    .collect { pos ->
                        val delta = abs(pos - lastPos)
                        lastPos = pos
                        if (delta > 1500L) {
                            seekCaptureJob?.cancel()
                            seekCaptureJob = launch {
                                delay(100.milliseconds)
                                captureAndSetTarget(immediate = false)
                            }
                        }
                    }
            }

            // Smoothly morph towards the paused or resumed frame instead of jumping
            launch {
                var previousPlaying = currentIsPlaying
                snapshotFlow { currentIsPlaying }
                    .collect { playing ->
                        if (playing != previousPlaying) {
                            previousPlaying = playing
                            captureAndSetTarget(immediate = false)
                        }
                    }
            }

            // Periodic sampling loop
            while (isActive) {
                delay(SAMPLE_INTERVAL_MS.milliseconds)
                if (currentIsPlaying) {
                    captureAndSetTarget(immediate = false)
                }
            }
        }
    }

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

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@Composable
private fun HdrAmbientPlayerBackground(
    playerView: View,
    isPlaying: Boolean,
    enabled: Boolean,
    enabledAlpha: Float,
    modifier: Modifier,
    currentPositionMs: Long,
    blackBorderAlpha: Float,
    videoMargin: Dp,
    onFallbackToSdr: () -> Unit,
) {
    val captureBitmapResult = remember {
        runCatching {
            createBitmap(
                GRID_WIDTH,
                GRID_HEIGHT,
                Bitmap.Config.RGBA_F16,
                true,
                ColorSpace.get(ColorSpace.Named.BT2020_PQ),
            )
        }
    }
    val captureBitmapF16 = captureBitmapResult.getOrNull()
    if (captureBitmapF16 == null) {
        LaunchedEffect(Unit) {
            Timber.w(
                captureBitmapResult.exceptionOrNull(),
                "HDR ambient: failed to allocate BT2020_PQ RGBA_F16 bitmap, falling back to SDR",
            )
            onFallbackToSdr()
        }
        return
    }

    val density = LocalDensity.current
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentPositionState by rememberUpdatedState(currentPositionMs)
    val currentBlackBorderAlpha by rememberUpdatedState(blackBorderAlpha)
    val currentOnFallback by rememberUpdatedState(onFallbackToSdr)
    val captureMutex = remember { Mutex() }

    val captureShortBuffer = remember {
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
    var consecutiveCopyFailures by remember { mutableIntStateOf(0) }
    var containerSizePx by remember { mutableStateOf(IntSize.Zero) }
    var copyHandler by remember { mutableStateOf<Handler?>(null) }
    val copyInFlight = remember { AtomicBoolean(false) }

    val hdrController = remember {
        HdrAmbientSurfaceController(
            gridWidth = GRID_WIDTH,
            gridHeight = GRID_HEIGHT,
            onHdrUnsupported = { currentOnFallback() },
        )
    }

    fun buildRenderParams(hasFrame: Boolean = hasDrawnFirstFrame): HdrAmbientRenderParams {
        val w = containerSizePx.width.toFloat()
        val h = containerSizePx.height.toFloat()
        if (w <= 0f || h <= 0f) {
            return HdrAmbientRenderParams(
                alpha = enabledAlpha,
                blackBorderAlpha = currentBlackBorderAlpha,
                hasFrame = hasFrame,
            )
        }
        val marginPx = with(density) { videoMargin.toPx() }
        val marginNormX = (marginPx.coerceAtMost(w * 0.4f) / w).coerceIn(0f, 0.4f)
        val marginNormY = (marginPx.coerceAtMost(h * 0.4f) / h).coerceIn(0f, 0.4f)
        val blurPx = with(density) { 64.dp.toPx() }
        val blurNormX = (blurPx / w).coerceIn(0f, 0.25f)
        val blurNormY = (blurPx / h).coerceIn(0f, 0.25f)
        return HdrAmbientRenderParams(
            alpha = enabledAlpha,
            blackBorderAlpha = currentBlackBorderAlpha,
            marginNormX = marginNormX,
            marginNormY = marginNormY,
            blurRadiusNormX = blurNormX,
            blurRadiusNormY = blurNormY,
            hasFrame = hasFrame,
        )
    }

    val currentBuildParams by rememberUpdatedState(::buildRenderParams)

    DisposableEffect(Unit) {
        val copyThread = HandlerThread("FindroidAmbientHdrPixelCopy").apply { start() }
        val localHandler = Handler(copyThread.looper)
        copyHandler = localHandler
        onDispose {
            val posted = localHandler.post {
                if (!captureBitmapF16.isRecycled) captureBitmapF16.recycle()
            }
            if (!posted && !captureBitmapF16.isRecycled) {
                captureBitmapF16.recycle()
            }
            copyThread.quitSafely()
            copyHandler = null
            hdrController.release()
        }
    }

    LaunchedEffect(
        enabledAlpha,
        blackBorderAlpha,
        videoMargin,
        containerSizePx,
        hasDrawnFirstFrame,
    ) {
        hdrController.updateParams(buildRenderParams(hasDrawnFirstFrame))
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
                val copyResult =
                    requestTinyFrame(surfaceView, captureBitmapF16, handler, copyInFlight)
                when (copyResult) {
                    PixelCopy.SUCCESS -> consecutiveCopyFailures = 0
                    PIXEL_COPY_SKIPPED,
                    PixelCopy.ERROR_SOURCE_NO_DATA -> return
                    else -> {
                        consecutiveCopyFailures++
                        if (consecutiveCopyFailures >= HDR_PIXEL_COPY_MAX_FAILURES) {
                            Timber.w(
                                "HDR ambient: PixelCopy failed %d times (code=%d), falling back to SDR",
                                consecutiveCopyFailures,
                                copyResult,
                            )
                            currentOnFallback()
                        }
                        return
                    }
                }

                if (!captureBitmapF16.isRecycled) {
                    withContext(Dispatchers.Default) {
                        captureShortBuffer.clear()
                        captureBitmapF16.copyPixelsToBuffer(captureShortBuffer)
                        captureShortBuffer.rewind()

                        // Decode captured PQ values into linear light before blurring
                        for (i in 0 until PIXEL_COUNT) {
                            val base = i * 4
                            rawR[i] =
                                pqToLinearChannel(readPqHalfChannel(captureShortBuffer.get(base)))
                            rawG[i] =
                                pqToLinearChannel(
                                    readPqHalfChannel(captureShortBuffer.get(base + 1)),
                                )
                            rawB[i] =
                                pqToLinearChannel(
                                    readPqHalfChannel(captureShortBuffer.get(base + 2)),
                                )
                        }

                        applySeparableBlurFloat(
                            src = rawR,
                            dst = blurredR,
                            temp = tempBlur,
                            width = GRID_WIDTH,
                            height = GRID_HEIGHT,
                            passes = 2,
                        )
                        applySeparableBlurFloat(
                            src = rawG,
                            dst = blurredG,
                            temp = tempBlur,
                            width = GRID_WIDTH,
                            height = GRID_HEIGHT,
                            passes = 2,
                        )
                        applySeparableBlurFloat(
                            src = rawB,
                            dst = blurredB,
                            temp = tempBlur,
                            width = GRID_WIDTH,
                            height = GRID_HEIGHT,
                            passes = 2,
                        )

                        for (i in 0 until PIXEL_COUNT) {
                            blurredR[i] = linearToPqChannel(blurredR[i])
                            blurredG[i] = linearToPqChannel(blurredG[i])
                            blurredB[i] = linearToPqChannel(blurredB[i])
                        }
                    }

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
                            hdrController.updateFrame(
                                currentR,
                                currentG,
                                currentB,
                                currentBuildParams(true),
                            )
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
                    hdrController.updateFrame(
                        currentR,
                        currentG,
                        currentB,
                        currentBuildParams(true),
                    )
                }
            }
        }
    }

    LaunchedEffect(playerView, enabled) {
        if (!enabled) return@LaunchedEffect

        captureAndSetTarget(immediate = !hasDrawnFirstFrame)

        coroutineScope {
            launch {
                var lastPos = currentPositionState
                var seekCaptureJob: Job? = null
                snapshotFlow { currentPositionState }
                    .collect { pos ->
                        val delta = abs(pos - lastPos)
                        lastPos = pos
                        if (delta > 1500L) {
                            seekCaptureJob?.cancel()
                            seekCaptureJob = launch {
                                delay(100.milliseconds)
                                captureAndSetTarget(immediate = false)
                            }
                        }
                    }
            }

            launch {
                var previousPlaying = currentIsPlaying
                snapshotFlow { currentIsPlaying }
                    .collect { playing ->
                        if (playing != previousPlaying) {
                            previousPlaying = playing
                            captureAndSetTarget(immediate = false)
                        }
                    }
            }

            while (isActive) {
                delay(SAMPLE_INTERVAL_MS.milliseconds)
                if (currentIsPlaying) {
                    captureAndSetTarget(immediate = false)
                }
            }
        }
    }

    Box(modifier = modifier.onSizeChanged { containerSizePx = it }) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { hdrController.attachTo(it) } },
            modifier = Modifier.matchParentSize(),
        )
    }
}

@SuppressLint("HalfFloat")
private fun readPqHalfChannel(halfBits: Short): Float {
    val value = Half.toFloat(halfBits)
    return if (value.isFinite()) value.coerceIn(0f, 1f) else 0f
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

private suspend fun requestTinyFrame(
    surfaceView: SurfaceView,
    destination: Bitmap,
    handler: Handler,
    copyInFlight: AtomicBoolean,
): Int {
    if (destination.isRecycled || !copyInFlight.compareAndSet(false, true)) {
        return PIXEL_COPY_SKIPPED
    }
    return withTimeoutOrNull(FRAME_TIMEOUT_MS.milliseconds) {
        suspendCancellableCoroutine { cont ->
            if (destination.isRecycled) {
                copyInFlight.set(false)
                cont.resume(PIXEL_COPY_SKIPPED)
                return@suspendCancellableCoroutine
            }
            try {
                PixelCopy.request(
                    surfaceView,
                    destination,
                    { result ->
                        copyInFlight.set(false)
                        if (cont.isActive) {
                            cont.resume(result)
                        }
                    },
                    handler,
                )
            } catch (_: Exception) {
                copyInFlight.set(false)
                if (cont.isActive) {
                    cont.resume(PixelCopy.ERROR_UNKNOWN)
                }
            }
        }
    } ?: PIXEL_COPY_TIMED_OUT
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

package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.components.AMBIENT_DEFAULT_ALPHA
import dev.jdtech.jellyfin.core.presentation.components.AMBIENT_GRID_HEIGHT
import dev.jdtech.jellyfin.core.presentation.components.AMBIENT_GRID_WIDTH
import dev.jdtech.jellyfin.core.presentation.components.AMBIENT_MORPH_EPSILON
import dev.jdtech.jellyfin.core.presentation.components.AMBIENT_MORPH_TIME_CONSTANT_SECONDS
import dev.jdtech.jellyfin.core.presentation.components.AMBIENT_PIXEL_COUNT
import dev.jdtech.jellyfin.core.presentation.components.AMBIENT_SAMPLE_INTERVAL_MS
import dev.jdtech.jellyfin.core.presentation.components.SharedAmbientCanvasBox
import dev.jdtech.jellyfin.core.presentation.components.applyAmbientSeparableBlur
import dev.jdtech.jellyfin.core.presentation.components.computeAmbientBorderAlpha
import dev.jdtech.jellyfin.core.presentation.components.computeAmbientFrameIntervalNanos
import dev.jdtech.jellyfin.core.presentation.components.computeAmbientInterFrameDelayMs
import dev.jdtech.jellyfin.core.presentation.components.computeAmbientMinIntervalWithToleranceNanos
import dev.jdtech.jellyfin.core.presentation.components.hasAmbientBlackBars
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.jetbrains.skia.Bitmap as SkiaBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

/**
 * Maps a linear side-panel transition progress (`0f` fullscreen .. `1f` shrunk) to a smooth
 * black-border strength matching Android's `computeAmbientBorderAlpha`.
 */
fun computeDesktopAmbientBorderAlpha(panelProgress: Float): Float =
    computeAmbientBorderAlpha(panelProgress)

/**
 * Returns `true` when ambient glow regions are visible around the video surface (letterbox /
 * pillarbox bars in Fit mode, or shrunk / animating with the side panel open).
 */
fun hasDesktopAmbientBlackBars(
    containerWidthDp: Float,
    containerHeightDp: Float,
    videoAspectRatio: Float,
    isFitMode: Boolean,
    isShrunkOrAnimating: Boolean,
    toleranceDp: Float = 1f,
): Boolean =
    hasAmbientBlackBars(
        containerWidthDp = containerWidthDp,
        containerHeightDp = containerHeightDp,
        videoAspectRatio = videoAspectRatio,
        isFitMode = isFitMode,
        isShrunkOrAnimating = isShrunkOrAnimating,
        toleranceDp = toleranceDp,
    )

/**
 * Downsamples a live `libmpv` BGRA software frame into a packed `0xFFRRGGBB` grid array (`gridW *
 * gridH`). Reads BGRA byte order (`B, G, R, A`).
 */
fun sampleBgraFrameToGrid(
    bgraBytes: ByteArray,
    srcWidth: Int,
    srcHeight: Int,
    dstRgbOut: IntArray,
    gridW: Int = AMBIENT_GRID_WIDTH,
    gridH: Int = AMBIENT_GRID_HEIGHT,
): Boolean {
    if (
        srcWidth <= 0 ||
            srcHeight <= 0 ||
            gridW <= 0 ||
            gridH <= 0 ||
            bgraBytes.size < srcWidth * srcHeight * 4 ||
            dstRgbOut.size < gridW * gridH
    ) {
        return false
    }

    val stride = srcWidth * 4
    var outIdx = 0
    for (gy in 0 until gridH) {
        val y0 = (gy * srcHeight) / gridH
        val y1 = (((gy + 1) * srcHeight) / gridH).coerceAtLeast(y0 + 1).coerceAtMost(srcHeight)
        for (gx in 0 until gridW) {
            val x0 = (gx * srcWidth) / gridW
            val x1 = (((gx + 1) * srcWidth) / gridW).coerceAtLeast(x0 + 1).coerceAtMost(srcWidth)
            // Sample up to a 3x3 sparse stencil inside each cell for <0.05ms execution
            val stepY = ((y1 - y0) / 3).coerceAtLeast(1)
            val stepX = ((x1 - x0) / 3).coerceAtLeast(1)
            var sumR = 0
            var sumG = 0
            var sumB = 0
            var count = 0
            var y = y0
            while (y < y1) {
                val rowOff = y * stride
                var x = x0
                while (x < x1) {
                    val idx = rowOff + x * 4
                    sumB += bgraBytes[idx].toInt() and 0xFF
                    sumG += bgraBytes[idx + 1].toInt() and 0xFF
                    sumR += bgraBytes[idx + 2].toInt() and 0xFF
                    count++
                    x += stepX
                }
                y += stepY
            }
            if (count > 0) {
                val r = (sumR / count).coerceIn(0, 255)
                val g = (sumG / count).coerceIn(0, 255)
                val b = (sumB / count).coerceIn(0, 255)
                dstRgbOut[outIdx++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            } else {
                dstRgbOut[outIdx++] = 0xFF000000.toInt()
            }
        }
    }
    return true
}

/**
 * Live Desktop Ambient Mode background sampling `libmpv` video frames into a `16x9` blurred color
 * grid, smoothly morphing, and delegating rendering to the shared KMP [SharedAmbientCanvasBox].
 */
@Composable
fun DesktopAmbientPlayerBackground(
    controller: DesktopMpvPlayerController,
    isPlaying: Boolean,
    enabled: Boolean,
    blackBorderAlpha: Float,
    videoMargin: Dp,
    modifier: Modifier = Modifier,
    ambientAlpha: Float = AMBIENT_DEFAULT_ALPHA,
    videoFrameRate: Float? = null,
) {
    val enabledAlpha by
        animateFloatAsState(
            targetValue = if (enabled) ambientAlpha else 0f,
            animationSpec = tween(durationMillis = 400, easing = LinearEasing),
            label = "desktopAmbientEnabledAlpha",
        )
    if (enabledAlpha <= 0f && !enabled) return

    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentBlackBorderAlpha by rememberUpdatedState(blackBorderAlpha.coerceIn(0f, 1f))
    val currentVideoFrameRate by rememberUpdatedState(videoFrameRate)

    val rawGrid = remember { IntArray(AMBIENT_PIXEL_COUNT) }
    val blurredGrid = remember { IntArray(AMBIENT_PIXEL_COUNT) }
    val tempGrid = remember { IntArray(AMBIENT_PIXEL_COUNT) }
    val rgbaBytes = remember { ByteArray(AMBIENT_PIXEL_COUNT * 4) }
    val ambientImageInfo = remember {
        ImageInfo(
            AMBIENT_GRID_WIDTH,
            AMBIENT_GRID_HEIGHT,
            ColorType.RGBA_8888,
            ColorAlphaType.OPAQUE,
        )
    }
    val skiaBitmap = remember { SkiaBitmap().apply { allocPixels(ambientImageInfo) } }
    val displayBitmap = remember(skiaBitmap) { skiaBitmap.asComposeImageBitmap() }

    val targetR = remember { FloatArray(AMBIENT_PIXEL_COUNT) }
    val targetG = remember { FloatArray(AMBIENT_PIXEL_COUNT) }
    val targetB = remember { FloatArray(AMBIENT_PIXEL_COUNT) }

    val currentR = remember { FloatArray(AMBIENT_PIXEL_COUNT) }
    val currentG = remember { FloatArray(AMBIENT_PIXEL_COUNT) }
    val currentB = remember { FloatArray(AMBIENT_PIXEL_COUNT) }

    var hasFirstFrame by remember { mutableStateOf(false) }
    var lastSampledFrameId by remember { mutableLongStateOf(-1L) }
    var frameRevision by remember { mutableLongStateOf(0L) }
    val morphWake = remember { Channel<Unit>(Channel.CONFLATED) }

    // Sample live libmpv frames strictly off the UI thread
    LaunchedEffect(controller, enabled) {
        if (!enabled) return@LaunchedEffect
        var wasPlaying = currentIsPlaying
        while (isActive) {
            val frame = controller.videoFrame.value
            val playingChanged = currentIsPlaying != wasPlaying
            wasPlaying = currentIsPlaying
            if (
                frame != null &&
                    (frame.frameId != lastSampledFrameId || !hasFirstFrame || playingChanged)
            ) {
                val ok =
                    withContext(Dispatchers.Default) {
                        val sampled =
                            sampleBgraFrameToGrid(
                                bgraBytes = frame.bgraBytes,
                                srcWidth = frame.width,
                                srcHeight = frame.height,
                                dstRgbOut = rawGrid,
                            )
                        if (sampled) {
                            applyAmbientSeparableBlur(
                                src = rawGrid,
                                dst = blurredGrid,
                                temp = tempGrid,
                                passes = 1,
                            )
                        }
                        sampled
                    }
                if (ok) {
                    lastSampledFrameId = frame.frameId
                    if (!hasFirstFrame) {
                        for (i in 0 until AMBIENT_PIXEL_COUNT) {
                            val c = blurredGrid[i]
                            val r = ((c ushr 16) and 0xFF).toFloat()
                            val g = ((c ushr 8) and 0xFF).toFloat()
                            val b = (c and 0xFF).toFloat()
                            targetR[i] = r
                            targetG[i] = g
                            targetB[i] = b
                            currentR[i] = r
                            currentG[i] = g
                            currentB[i] = b
                            rgbaBytes[i * 4] = r.roundToInt().toByte()
                            rgbaBytes[i * 4 + 1] = g.roundToInt().toByte()
                            rgbaBytes[i * 4 + 2] = b.roundToInt().toByte()
                            rgbaBytes[i * 4 + 3] = 0xFF.toByte()
                        }
                        skiaBitmap.installPixels(
                            ambientImageInfo,
                            rgbaBytes,
                            AMBIENT_GRID_WIDTH * 4,
                        )
                        skiaBitmap.notifyPixelsChanged()
                        hasFirstFrame = true
                        frameRevision++
                    } else {
                        for (i in 0 until AMBIENT_PIXEL_COUNT) {
                            val c = blurredGrid[i]
                            targetR[i] = ((c ushr 16) and 0xFF).toFloat()
                            targetG[i] = ((c ushr 8) and 0xFF).toFloat()
                            targetB[i] = (c and 0xFF).toFloat()
                        }
                        morphWake.trySend(Unit)
                    }
                }
            }
            delay(AMBIENT_SAMPLE_INTERVAL_MS.milliseconds)
        }
    }

    // Video-framerate-matched exponential color morphing; parks when converged
    LaunchedEffect(enabled, hasFirstFrame) {
        if (!enabled || !hasFirstFrame) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (isActive) {
            val frameIntervalNanos = computeAmbientFrameIntervalNanos(currentVideoFrameRate)
            val minIntervalNanos = computeAmbientMinIntervalWithToleranceNanos(frameIntervalNanos)
            val interFrameDelayMs = computeAmbientInterFrameDelayMs(frameIntervalNanos)
            var stillMorphing = false
            var drewFrame = false
            withFrameNanos { nowNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = nowNanos
                    stillMorphing = true
                    return@withFrameNanos
                }
                val dtNanos = nowNanos - lastFrameNanos
                if (dtNanos < minIntervalNanos) {
                    stillMorphing = true
                    return@withFrameNanos
                }
                lastFrameNanos = nowNanos
                val dtSec = (dtNanos / 1_000_000_000f).coerceIn(0.001f, 0.1f)
                val alphaFactor = 1f - exp(-dtSec / AMBIENT_MORPH_TIME_CONSTANT_SECONDS)

                var changed = false
                for (i in 0 until AMBIENT_PIXEL_COUNT) {
                    val dr = targetR[i] - currentR[i]
                    val dg = targetG[i] - currentG[i]
                    val db = targetB[i] - currentB[i]
                    if (
                        kotlin.math.abs(dr) > AMBIENT_MORPH_EPSILON ||
                            kotlin.math.abs(dg) > AMBIENT_MORPH_EPSILON ||
                            kotlin.math.abs(db) > AMBIENT_MORPH_EPSILON
                    ) {
                        currentR[i] += dr * alphaFactor
                        currentG[i] += dg * alphaFactor
                        currentB[i] += db * alphaFactor
                        rgbaBytes[i * 4] = currentR[i].roundToInt().coerceIn(0, 255).toByte()
                        rgbaBytes[i * 4 + 1] = currentG[i].roundToInt().coerceIn(0, 255).toByte()
                        rgbaBytes[i * 4 + 2] = currentB[i].roundToInt().coerceIn(0, 255).toByte()
                        rgbaBytes[i * 4 + 3] = 0xFF.toByte()
                        changed = true
                    }
                }
                if (changed) {
                    stillMorphing = true
                    drewFrame = true
                    skiaBitmap.installPixels(
                        ambientImageInfo,
                        rgbaBytes,
                        AMBIENT_GRID_WIDTH * 4,
                    )
                    skiaBitmap.notifyPixelsChanged()
                    frameRevision++
                }
            }
            if (!stillMorphing) {
                morphWake.receive()
                lastFrameNanos = 0L
            } else if (drewFrame && interFrameDelayMs > 0L) {
                delay(interFrameDelayMs.milliseconds)
            }
        }
    }

    SharedAmbientCanvasBox(
        bitmap = if (hasFirstFrame) displayBitmap else null,
        enabledAlpha = enabledAlpha,
        frameRevision = frameRevision,
        blackBorderAlpha = currentBlackBorderAlpha,
        videoMargin = videoMargin,
        modifier = modifier,
        applyPlatformBlur = true,
    )
}

@Composable
private fun rememberDesktopAmbientPreviewBitmap() = remember {
    val bytes = ByteArray(AMBIENT_PIXEL_COUNT * 4)
    for (y in 0 until AMBIENT_GRID_HEIGHT) {
        for (x in 0 until AMBIENT_GRID_WIDTH) {
            val i = (y * AMBIENT_GRID_WIDTH + x) * 4
            bytes[i] = (40 + x * 12).coerceIn(0, 255).toByte()
            bytes[i + 1] = (80 + y * 15).coerceIn(0, 255).toByte()
            bytes[i + 2] = (180 - x * 6).coerceIn(0, 255).toByte()
            bytes[i + 3] = 0xFF.toByte()
        }
    }
    val info =
        ImageInfo(
            AMBIENT_GRID_WIDTH,
            AMBIENT_GRID_HEIGHT,
            ColorType.RGBA_8888,
            ColorAlphaType.OPAQUE,
        )
    SkiaBitmap()
        .apply {
            allocPixels(info)
            installPixels(info, bytes, AMBIENT_GRID_WIDTH * 4)
            notifyPixelsChanged()
        }
        .asComposeImageBitmap()
}

@Preview
@Composable
private fun DesktopAmbientPlayerBackgroundFullscreenPreview() {
    val sampleBitmap = rememberDesktopAmbientPreviewBitmap()
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(640.dp, 360.dp).background(Color.Black)) {
            SharedAmbientCanvasBox(
                bitmap = sampleBitmap,
                enabledAlpha = AMBIENT_DEFAULT_ALPHA,
                frameRevision = 1L,
                blackBorderAlpha = 0f,
                videoMargin = 0.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Preview
@Composable
private fun DesktopAmbientPlayerBackgroundShrunkPreview() {
    val sampleBitmap = rememberDesktopAmbientPreviewBitmap()
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(640.dp, 360.dp).background(Color.Black)) {
            SharedAmbientCanvasBox(
                bitmap = sampleBitmap,
                enabledAlpha = AMBIENT_DEFAULT_ALPHA,
                frameRevision = 1L,
                blackBorderAlpha = 1f,
                videoMargin = 64.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

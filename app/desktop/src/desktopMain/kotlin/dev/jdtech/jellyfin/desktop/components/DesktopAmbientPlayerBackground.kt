package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo

private const val AMBIENT_GRID_WIDTH = 16
private const val AMBIENT_GRID_HEIGHT = 9
private const val AMBIENT_PIXEL_COUNT = AMBIENT_GRID_WIDTH * AMBIENT_GRID_HEIGHT
private const val AMBIENT_SAMPLE_INTERVAL_MS = 250L
private const val AMBIENT_MORPH_TIME_CONSTANT_SEC = 1.0f
private const val AMBIENT_MIN_FRAME_INTERVAL_NANOS = 16_000_000L

/**
 * Maps a linear side-panel transition progress (`0f` fullscreen .. `1f` shrunk) to a smooth
 * black-border strength matching Android's `computeAmbientBorderAlpha`.
 */
fun computeDesktopAmbientBorderAlpha(panelProgress: Float): Float {
    val p = panelProgress.coerceIn(0f, 1f)
    return 1f - (1f - p) * (1f - p)
}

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

/** Two-pass separable box blur matching Android's `applyFastSeparableBlur`. */
private fun applySeparableBoxBlur(
    src: IntArray,
    dst: IntArray,
    temp: IntArray,
) {
    var input = src
    repeat(2) { pass ->
        for (y in 0 until AMBIENT_GRID_HEIGHT) {
            val rowOffset = y * AMBIENT_GRID_WIDTH
            for (x in 0 until AMBIENT_GRID_WIDTH) {
                val x0 = (x - 1).coerceAtLeast(0)
                val x2 = (x + 1).coerceAtMost(AMBIENT_GRID_WIDTH - 1)
                val c0 = input[rowOffset + x0]
                val c1 = input[rowOffset + x]
                val c2 = input[rowOffset + x2]
                val r =
                    (((c0 ushr 16) and 0xFF) + ((c1 ushr 16) and 0xFF) + ((c2 ushr 16) and 0xFF)) /
                        3
                val g =
                    (((c0 ushr 8) and 0xFF) + ((c1 ushr 8) and 0xFF) + ((c2 ushr 8) and 0xFF)) / 3
                val b = ((c0 and 0xFF) + (c1 and 0xFF) + (c2 and 0xFF)) / 3
                temp[rowOffset + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        for (x in 0 until AMBIENT_GRID_WIDTH) {
            for (y in 0 until AMBIENT_GRID_HEIGHT) {
                val y0 = (y - 1).coerceAtLeast(0)
                val y2 = (y + 1).coerceAtMost(AMBIENT_GRID_HEIGHT - 1)
                val c0 = temp[y0 * AMBIENT_GRID_WIDTH + x]
                val c1 = temp[y * AMBIENT_GRID_WIDTH + x]
                val c2 = temp[y2 * AMBIENT_GRID_WIDTH + x]
                val r =
                    (((c0 ushr 16) and 0xFF) + ((c1 ushr 16) and 0xFF) + ((c2 ushr 16) and 0xFF)) /
                        3
                val g =
                    (((c0 ushr 8) and 0xFF) + ((c1 ushr 8) and 0xFF) + ((c2 ushr 8) and 0xFF)) / 3
                val b = ((c0 and 0xFF) + (c1 and 0xFF) + (c2 and 0xFF)) / 3
                dst[y * AMBIENT_GRID_WIDTH + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        if (pass == 0) {
            input = dst
        }
    }
}

/**
 * Live Desktop Ambient Mode background sampling `libmpv` video frames into a `16x9` blurred color
 * grid, smoothly morphing at 60fps, and rendering Android's 9-slice edge extrusion.
 */
@Composable
fun DesktopAmbientPlayerBackground(
    controller: DesktopMpvPlayerController,
    isPlaying: Boolean,
    enabled: Boolean,
    blackBorderAlpha: Float,
    videoMargin: Dp,
    modifier: Modifier = Modifier,
    ambientAlpha: Float = 0.72f,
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

    val rawGrid = remember { IntArray(AMBIENT_PIXEL_COUNT) }
    val blurredGrid = remember { IntArray(AMBIENT_PIXEL_COUNT) }
    val tempGrid = remember { IntArray(AMBIENT_PIXEL_COUNT) }
    val rgbaBytes = remember { ByteArray(AMBIENT_PIXEL_COUNT * 4) }

    val targetR = remember { FloatArray(AMBIENT_PIXEL_COUNT) }
    val targetG = remember { FloatArray(AMBIENT_PIXEL_COUNT) }
    val targetB = remember { FloatArray(AMBIENT_PIXEL_COUNT) }

    val currentR = remember { FloatArray(AMBIENT_PIXEL_COUNT) }
    val currentG = remember { FloatArray(AMBIENT_PIXEL_COUNT) }
    val currentB = remember { FloatArray(AMBIENT_PIXEL_COUNT) }

    var hasFirstFrame by remember { mutableStateOf(false) }
    var lastSampledFrameId by remember { mutableLongStateOf(-1L) }
    var displayBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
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
                            applySeparableBoxBlur(rawGrid, blurredGrid, tempGrid)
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
                        displayBitmap =
                            SkiaImage.makeRaster(
                                    ImageInfo(
                                        AMBIENT_GRID_WIDTH,
                                        AMBIENT_GRID_HEIGHT,
                                        ColorType.RGBA_8888,
                                        ColorAlphaType.OPAQUE,
                                    ),
                                    rgbaBytes,
                                    AMBIENT_GRID_WIDTH * 4,
                                )
                                .use { it.toComposeImageBitmap() }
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

    // Smooth exponential color morphing synchronized to display frames; parks when converged
    LaunchedEffect(enabled, hasFirstFrame) {
        if (!enabled || !hasFirstFrame) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (isActive) {
            var stillMorphing = false
            withFrameNanos { nowNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = nowNanos
                    stillMorphing = true
                    return@withFrameNanos
                }
                val dtNanos = nowNanos - lastFrameNanos
                if (dtNanos < AMBIENT_MIN_FRAME_INTERVAL_NANOS) {
                    stillMorphing = true
                    return@withFrameNanos
                }
                lastFrameNanos = nowNanos
                val dtSec = (dtNanos / 1_000_000_000f).coerceIn(0f, 0.1f)
                val alphaFactor = 1f - exp(-dtSec / AMBIENT_MORPH_TIME_CONSTANT_SEC)

                var changed = false
                for (i in 0 until AMBIENT_PIXEL_COUNT) {
                    val dr = targetR[i] - currentR[i]
                    val dg = targetG[i] - currentG[i]
                    val db = targetB[i] - currentB[i]
                    if (
                        kotlin.math.abs(dr) > 0.5f ||
                            kotlin.math.abs(dg) > 0.5f ||
                            kotlin.math.abs(db) > 0.5f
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
                    displayBitmap =
                        SkiaImage.makeRaster(
                                ImageInfo(
                                    AMBIENT_GRID_WIDTH,
                                    AMBIENT_GRID_HEIGHT,
                                    ColorType.RGBA_8888,
                                    ColorAlphaType.OPAQUE,
                                ),
                                rgbaBytes,
                                AMBIENT_GRID_WIDTH * 4,
                            )
                            .use { it.toComposeImageBitmap() }
                    frameRevision++
                }
            }
            if (!stillMorphing) {
                morphWake.receive()
                lastFrameNanos = 0L
            }
        }
    }

    DesktopAmbientCanvasBox(
        bitmap = displayBitmap,
        enabledAlpha = enabledAlpha,
        frameRevision = frameRevision,
        blackBorderAlpha = currentBlackBorderAlpha,
        videoMargin = videoMargin,
        modifier = modifier,
    )
}

@Composable
private fun DesktopAmbientCanvasBox(
    bitmap: ImageBitmap?,
    enabledAlpha: Float,
    frameRevision: Long,
    blackBorderAlpha: Float,
    videoMargin: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        if (bitmap != null) {
            Canvas(
                modifier =
                    Modifier.matchParentSize()
                        .alpha(enabledAlpha)
                        .blur(64.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
            ) {
                val rev = frameRevision
                if (rev >= 0L) {
                    drawDesktopAmbientNineSlice(
                        image = bitmap,
                        videoMarginPx = videoMargin.toPx(),
                        blackBorderAlpha = blackBorderAlpha,
                    )
                }
            }
        }
    }
}

/** 9-slice edge extrusion matching Android's `drawAmbientCanvasContent`. */
private fun DrawScope.drawDesktopAmbientNineSlice(
    image: ImageBitmap,
    videoMarginPx: Float,
    blackBorderAlpha: Float,
) {
    val dstW = size.width.roundToInt().coerceAtLeast(1)
    val dstH = size.height.roundToInt().coerceAtLeast(1)
    val mX = videoMarginPx.roundToInt().coerceIn(0, dstW / 2)
    val mY = videoMarginPx.roundToInt().coerceIn(0, dstH / 2)
    val innerW = (dstW - mX * 2).coerceAtLeast(1)
    val innerH = (dstH - mY * 2).coerceAtLeast(1)
    val srcW = image.width
    val srcH = image.height

    val rightEdgeX = mX + innerW
    val rightMarginW = (dstW - rightEdgeX).coerceAtLeast(0)
    val bottomEdgeY = mY + innerH
    val bottomMarginH = (dstH - bottomEdgeY).coerceAtLeast(0)

    // 1. Center video projection
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(srcW, srcH),
        dstOffset = IntOffset(mX, mY),
        dstSize = IntSize(innerW, innerH),
        filterQuality = FilterQuality.Medium,
    )

    // 2. Top edge
    if (mY > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(0, 0),
            srcSize = IntSize(srcW, 1),
            dstOffset = IntOffset(mX, 0),
            dstSize = IntSize(innerW, mY),
            filterQuality = FilterQuality.Medium,
        )
    }
    // 3. Bottom edge
    if (bottomMarginH > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(0, srcH - 1),
            srcSize = IntSize(srcW, 1),
            dstOffset = IntOffset(mX, bottomEdgeY),
            dstSize = IntSize(innerW, bottomMarginH),
            filterQuality = FilterQuality.Medium,
        )
    }
    // 4. Left edge
    if (mX > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(0, 0),
            srcSize = IntSize(1, srcH),
            dstOffset = IntOffset(0, mY),
            dstSize = IntSize(mX, innerH),
            filterQuality = FilterQuality.Medium,
        )
    }
    // 5. Right edge
    if (rightMarginW > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset(srcW - 1, 0),
            srcSize = IntSize(1, srcH),
            dstOffset = IntOffset(rightEdgeX, mY),
            dstSize = IntSize(rightMarginW, innerH),
            filterQuality = FilterQuality.Medium,
        )
    }
    // 6-9. Corners
    if (mX > 0 && mY > 0) {
        drawImage(image, IntOffset(0, 0), IntSize(1, 1), IntOffset(0, 0), IntSize(mX, mY))
    }
    if (rightMarginW > 0 && mY > 0) {
        drawImage(
            image,
            IntOffset(srcW - 1, 0),
            IntSize(1, 1),
            IntOffset(rightEdgeX, 0),
            IntSize(rightMarginW, mY),
        )
    }
    if (mX > 0 && bottomMarginH > 0) {
        drawImage(
            image,
            IntOffset(0, srcH - 1),
            IntSize(1, 1),
            IntOffset(0, bottomEdgeY),
            IntSize(mX, bottomMarginH),
        )
    }
    if (rightMarginW > 0 && bottomMarginH > 0) {
        drawImage(
            image,
            IntOffset(srcW - 1, srcH - 1),
            IntSize(1, 1),
            IntOffset(rightEdgeX, bottomEdgeY),
            IntSize(rightMarginW, bottomMarginH),
        )
    }

    // Linear 4-edge fade matching Android's drawAmbientCanvasContent
    val borderAlpha = blackBorderAlpha.coerceIn(0f, 1f)
    if (borderAlpha > 0.001f) {
        val borderColor = Color.Black.copy(alpha = borderAlpha)
        if (mY > 0) {
            val marginYF = mY.toFloat()
            drawRect(
                brush =
                    Brush.verticalGradient(
                        colors = listOf(borderColor, Color.Transparent),
                        startY = 0f,
                        endY = marginYF,
                    ),
                topLeft = Offset.Zero,
                size = Size(size.width, marginYF),
            )
        }
        if (bottomMarginH > 0) {
            val bottomYF = bottomEdgeY.toFloat()
            drawRect(
                brush =
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, borderColor),
                        startY = bottomYF,
                        endY = size.height,
                    ),
                topLeft = Offset(0f, bottomYF),
                size = Size(size.width, (size.height - bottomYF).coerceAtLeast(0f)),
            )
        }
        if (mX > 0) {
            val marginXF = mX.toFloat()
            drawRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(borderColor, Color.Transparent),
                        startX = 0f,
                        endX = marginXF,
                    ),
                topLeft = Offset.Zero,
                size = Size(marginXF, size.height),
            )
        }
        if (rightMarginW > 0) {
            val rightXF = rightEdgeX.toFloat()
            drawRect(
                brush =
                    Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, borderColor),
                        startX = rightXF,
                        endX = size.width,
                    ),
                topLeft = Offset(rightXF, 0f),
                size = Size((size.width - rightXF).coerceAtLeast(0f), size.height),
            )
        }
    }
}

@Preview
@Composable
private fun DesktopAmbientPlayerBackgroundPreview() {
    val sampleBitmap = remember {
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
        SkiaImage.makeRaster(
                ImageInfo(
                    AMBIENT_GRID_WIDTH,
                    AMBIENT_GRID_HEIGHT,
                    ColorType.RGBA_8888,
                    ColorAlphaType.OPAQUE,
                ),
                bytes,
                AMBIENT_GRID_WIDTH * 4,
            )
            .use { it.toComposeImageBitmap() }
    }
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(640.dp, 360.dp).background(Color.Black)) {
            DesktopAmbientCanvasBox(
                bitmap = sampleBitmap,
                enabledAlpha = 0.72f,
                frameRevision = 1L,
                blackBorderAlpha = 0.8f,
                videoMargin = 64.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

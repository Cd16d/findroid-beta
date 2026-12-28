package dev.jdtech.jellyfin.core.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import org.jetbrains.compose.ui.tooling.preview.Preview

const val AMBIENT_GRID_WIDTH = 16
const val AMBIENT_GRID_HEIGHT = 9
const val AMBIENT_PIXEL_COUNT = AMBIENT_GRID_WIDTH * AMBIENT_GRID_HEIGHT
const val AMBIENT_SAMPLE_INTERVAL_MS = 250L
const val AMBIENT_MORPH_TIME_CONSTANT_SECONDS = 1f
const val AMBIENT_MORPH_EPSILON = 0.25f
const val AMBIENT_DEFAULT_ALPHA = 0.65f
const val AMBIENT_DEFAULT_FRAME_RATE = 60f
const val AMBIENT_MIN_FRAME_RATE = 15f
const val AMBIENT_MAX_FRAME_RATE = 60f
val AMBIENT_BLUR_RADIUS: Dp = 64.dp

/**
 * Computes the target morph frame interval in nanoseconds matching [videoFrameRate] (clamped to
 * `15..60 fps`, defaulting to `60 fps` when unknown) so LTPO displays lock to the video cadence.
 */
fun computeAmbientFrameIntervalNanos(videoFrameRate: Float?): Long {
    val resolvedFps =
        videoFrameRate
            ?.takeIf { it.isFinite() && it > 0f }
            ?.coerceIn(AMBIENT_MIN_FRAME_RATE, AMBIENT_MAX_FRAME_RATE) ?: AMBIENT_DEFAULT_FRAME_RATE
    return (1_000_000_000.0 / resolvedFps.toDouble()).toLong().coerceAtLeast(16_000_000L)
}

/** Applies a 10% tolerance so minor VSync jitter never halves the effective morph framerate. */
fun computeAmbientMinIntervalWithToleranceNanos(frameIntervalNanos: Long): Long =
    (frameIntervalNanos * 0.90).toLong().coerceAtLeast(1L)

/**
 * Returns the sleep duration before waking the frame scheduler for low-framerate videos so 60/120
 * Hz LTPO displays avoid unnecessary intermediate VSync wakeups.
 */
fun computeAmbientInterFrameDelayMs(frameIntervalNanos: Long): Long =
    if (frameIntervalNanos > 18_000_000L) {
        ((frameIntervalNanos / 1_000_000L) - 5L).coerceAtLeast(0L)
    } else {
        0L
    }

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

/** Separable 3x3 box blur applied to the working ARGB pixel array. */
fun applyAmbientSeparableBlur(
    src: IntArray,
    dst: IntArray,
    temp: IntArray,
    passes: Int = 1,
) {
    if (passes <= 0) return
    var input = src
    val output = dst

    repeat(passes) { pass ->
        // Horizontal blur pass
        for (y in 0 until AMBIENT_GRID_HEIGHT) {
            val rowOffset = y * AMBIENT_GRID_WIDTH
            for (x in 0 until AMBIENT_GRID_WIDTH) {
                val x0 = if (x > 0) x - 1 else 0
                val x1 = x
                val x2 = if (x < AMBIENT_GRID_WIDTH - 1) x + 1 else AMBIENT_GRID_WIDTH - 1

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
        for (x in 0 until AMBIENT_GRID_WIDTH) {
            for (y in 0 until AMBIENT_GRID_HEIGHT) {
                val y0 = if (y > 0) y - 1 else 0
                val y1 = y
                val y2 = if (y < AMBIENT_GRID_HEIGHT - 1) y + 1 else AMBIENT_GRID_HEIGHT - 1

                val c0 = temp[y0 * AMBIENT_GRID_WIDTH + x]
                val c1 = temp[y1 * AMBIENT_GRID_WIDTH + x]
                val c2 = temp[y2 * AMBIENT_GRID_WIDTH + x]

                val a =
                    (((c0 ushr 24) and 0xFF) + ((c1 ushr 24) and 0xFF) + ((c2 ushr 24) and 0xFF)) /
                        3
                val r =
                    (((c0 ushr 16) and 0xFF) + ((c1 ushr 16) and 0xFF) + ((c2 ushr 16) and 0xFF)) /
                        3
                val g =
                    (((c0 ushr 8) and 0xFF) + ((c1 ushr 8) and 0xFF) + ((c2 ushr 8) and 0xFF)) / 3
                val b = ((c0 and 0xFF) + (c1 and 0xFF) + (c2 and 0xFF)) / 3

                output[y * AMBIENT_GRID_WIDTH + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        if (pass == 0 && passes > 1) {
            input = output
        }
    }
}

/**
 * Shared Compose Multiplatform ambient background surface rendering 9-slice edge extrusion with
 * clamped platform blur (`BlurredEdgeTreatment.Rectangle`) so outer edges never darken against
 * transparent canvas bounds when the side panel is closed.
 */
@Composable
fun SharedAmbientCanvasBox(
    bitmap: ImageBitmap?,
    enabledAlpha: Float,
    frameRevision: Long,
    blackBorderAlpha: Float,
    videoMargin: Dp,
    modifier: Modifier = Modifier,
    applyPlatformBlur: Boolean = true,
    isBitmapValid: () -> Boolean = { true },
) {
    val currentBlackBorderAlpha by rememberUpdatedState(blackBorderAlpha)
    Box(modifier = modifier) {
        if (bitmap != null) {
            Canvas(
                modifier =
                    Modifier.matchParentSize()
                        .alpha(enabledAlpha)
                        .then(
                            if (applyPlatformBlur) {
                                Modifier.blur(AMBIENT_BLUR_RADIUS)
                            } else {
                                Modifier
                            },
                        ),
            ) {
                // Read revision and border states to trigger redraw when buffers or border fade
                // change
                val rev = frameRevision
                val borderAlpha = currentBlackBorderAlpha
                if (rev >= 0L && isBitmapValid()) {
                    drawAmbientCanvasContent(
                        image = bitmap,
                        videoMarginPx = videoMargin.toPx(),
                        blackBorderAlpha = borderAlpha,
                    )
                }
            }
        }
    }
}

fun DrawScope.drawAmbientCanvasContent(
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

@Composable
private fun rememberSampleAmbientBitmap(): ImageBitmap = remember {
    val bitmap = ImageBitmap(AMBIENT_GRID_WIDTH, AMBIENT_GRID_HEIGHT)
    val canvas = ComposeCanvas(bitmap)
    val paint = Paint()
    for (y in 0 until AMBIENT_GRID_HEIGHT) {
        for (x in 0 until AMBIENT_GRID_WIDTH) {
            paint.color =
                Color(
                    red = (40 + x * 14).coerceIn(0, 255) / 255f,
                    green = (30 + y * 22).coerceIn(0, 255) / 255f,
                    blue = (220 - x * 8).coerceIn(0, 255) / 255f,
                    alpha = 1f,
                )
            canvas.drawRect(
                left = x.toFloat(),
                top = y.toFloat(),
                right = (x + 1).toFloat(),
                bottom = (y + 1).toFloat(),
                paint = paint,
            )
        }
    }
    bitmap
}

@Preview
@Composable
private fun SharedAmbientCanvasFullscreenPreview() {
    val sampleBitmap = rememberSampleAmbientBitmap()
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(360.dp, 200.dp).background(Color.Black)) {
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
private fun SharedAmbientCanvasShrunkPreview() {
    val sampleBitmap = rememberSampleAmbientBitmap()
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.size(360.dp, 200.dp).background(Color.Black)) {
            SharedAmbientCanvasBox(
                bitmap = sampleBitmap,
                enabledAlpha = AMBIENT_DEFAULT_ALPHA,
                frameRevision = 1L,
                blackBorderAlpha = 1f,
                videoMargin = 48.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

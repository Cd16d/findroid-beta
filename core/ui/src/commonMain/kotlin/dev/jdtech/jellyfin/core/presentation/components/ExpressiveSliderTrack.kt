package dev.jdtech.jellyfin.core.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import org.jetbrains.compose.ui.tooling.preview.Preview

/** Adaptive corner radii (in pixels) for a single slider track segment. */
data class AdaptiveCornerRadii(val outerRadiusPx: Float, val innerRadiusPx: Float)

/**
 * Scales outer and inner corner radii proportionally whenever a slider track segment becomes
 * narrower than `outer + inner`, preventing the rounded cap from disappearing or collapsing
 * abruptly on tall tracks (such as `40.dp` volume sliders).
 */
fun computeAdaptiveTrackCornerRadii(
    segmentWidthPx: Float,
    trackHeightPx: Float,
    desiredOuterRadiusPx: Float = trackHeightPx / 2f,
    desiredInnerRadiusPx: Float = 0f,
): AdaptiveCornerRadii {
    if (segmentWidthPx <= 0f || trackHeightPx <= 0f) return AdaptiveCornerRadii(0f, 0f)
    val halfH = trackHeightPx / 2f
    val outer = desiredOuterRadiusPx.coerceIn(0f, halfH)
    val inner = desiredInnerRadiusPx.coerceIn(0f, halfH)
    val sum = outer + inner
    if (sum <= 0f || segmentWidthPx >= sum) {
        return AdaptiveCornerRadii(outer, inner)
    }
    val scale = (segmentWidthPx / sum).coerceIn(0f, 1f)
    return AdaptiveCornerRadii(outer * scale, inner * scale)
}

private fun DrawScope.drawAdaptiveRoundedSegment(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    color: Color,
    leftRadiusPx: Float,
    rightRadiusPx: Float,
) {
    if (width <= 0.5f || height <= 0f) return
    val leftR = CornerRadius(leftRadiusPx, leftRadiusPx)
    val rightR = CornerRadius(rightRadiusPx, rightRadiusPx)
    val path =
        Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(left, top, left + width, top + height),
                    topLeft = leftR,
                    bottomLeft = leftR,
                    topRight = rightR,
                    bottomRight = rightR,
                ),
            )
        }
    drawPath(path = path, color = color)
}

/**
 * Shared Compose Multiplatform Expressive Material 3 slider track that preserves visible rounded
 * end caps at extreme slider values (0%..100%) by adaptively scaling corner radii instead of hiding
 * narrow segments.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveSliderTrack(
    sliderState: SliderState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SliderColors = SliderDefaults.colors(),
    trackHeight: Dp = 16.dp,
    thumbWidth: Dp = 4.dp,
    thumbTrackGapSize: Dp = 6.dp,
    trackInsideCornerSize: Dp = 2.dp,
    drawStopIndicator: Boolean = true,
    drawTicks: Boolean = false,
    onDrawOverlay: (DrawScope.(activeEndPx: Float, inactiveStartPx: Float) -> Unit)? = null,
) {
    val layoutDirection = LocalLayoutDirection.current
    val activeTrackColor = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor
    val inactiveTrackColor =
        if (enabled) colors.inactiveTrackColor else colors.disabledInactiveTrackColor
    val activeTickColor = if (enabled) colors.activeTickColor else colors.disabledActiveTickColor
    val inactiveTickColor =
        if (enabled) colors.inactiveTickColor else colors.disabledInactiveTickColor
    val stopIndicatorColor =
        if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor

    Canvas(modifier = modifier.fillMaxWidth().height(trackHeight)) {
        val totalW = size.width
        val totalH = size.height
        if (totalW <= 0f || totalH <= 0f) return@Canvas

        val isRtl = layoutDirection == LayoutDirection.Rtl
        val fraction = sliderState.coercedValueAsFraction.coerceIn(0f, 1f)
        val thumbHalf = thumbWidth.toPx() / 2f
        val usableW = (totalW - thumbHalf * 2f).coerceAtLeast(0f)
        val thumbCenterX =
            if (isRtl) totalW - (thumbHalf + usableW * fraction) else thumbHalf + usableW * fraction
        val gapHalf = thumbHalf + thumbTrackGapSize.toPx()
        val desiredOuter = totalH / 2f
        val desiredInner = trackInsideCornerSize.toPx()

        val activeEndPx: Float
        val inactiveStartPx: Float

        if (!isRtl) {
            activeEndPx = (thumbCenterX - gapHalf).coerceIn(0f, totalW)
            inactiveStartPx = (thumbCenterX + gapHalf).coerceIn(0f, totalW)
            val activeW = activeEndPx
            val inactiveW = (totalW - inactiveStartPx).coerceAtLeast(0f)

            if (activeW > 0.5f) {
                val radii =
                    computeAdaptiveTrackCornerRadii(activeW, totalH, desiredOuter, desiredInner)
                drawAdaptiveRoundedSegment(
                    left = 0f,
                    top = 0f,
                    width = activeW,
                    height = totalH,
                    color = activeTrackColor,
                    leftRadiusPx = radii.outerRadiusPx,
                    rightRadiusPx = radii.innerRadiusPx,
                )
            }
            if (inactiveW > 0.5f) {
                val radii =
                    computeAdaptiveTrackCornerRadii(inactiveW, totalH, desiredOuter, desiredInner)
                drawAdaptiveRoundedSegment(
                    left = inactiveStartPx,
                    top = 0f,
                    width = inactiveW,
                    height = totalH,
                    color = inactiveTrackColor,
                    leftRadiusPx = radii.innerRadiusPx,
                    rightRadiusPx = radii.outerRadiusPx,
                )
            }
            if (drawStopIndicator && inactiveW > 4.dp.toPx()) {
                val stopRadius = 2.dp.toPx()
                val stopX =
                    (totalW - (desiredOuter / 2f).coerceAtLeast(4.dp.toPx())).coerceIn(
                        inactiveStartPx + stopRadius,
                        totalW - stopRadius,
                    )
                drawCircle(
                    color = stopIndicatorColor,
                    radius = stopRadius,
                    center = Offset(stopX, totalH / 2f),
                )
            }
        } else {
            activeEndPx = (thumbCenterX + gapHalf).coerceIn(0f, totalW)
            inactiveStartPx = (thumbCenterX - gapHalf).coerceIn(0f, totalW)
            val activeW = (totalW - activeEndPx).coerceAtLeast(0f)
            val inactiveW = inactiveStartPx

            if (activeW > 0.5f) {
                val radii =
                    computeAdaptiveTrackCornerRadii(activeW, totalH, desiredOuter, desiredInner)
                drawAdaptiveRoundedSegment(
                    left = activeEndPx,
                    top = 0f,
                    width = activeW,
                    height = totalH,
                    color = activeTrackColor,
                    leftRadiusPx = radii.innerRadiusPx,
                    rightRadiusPx = radii.outerRadiusPx,
                )
            }
            if (inactiveW > 0.5f) {
                val radii =
                    computeAdaptiveTrackCornerRadii(inactiveW, totalH, desiredOuter, desiredInner)
                drawAdaptiveRoundedSegment(
                    left = 0f,
                    top = 0f,
                    width = inactiveW,
                    height = totalH,
                    color = inactiveTrackColor,
                    leftRadiusPx = radii.outerRadiusPx,
                    rightRadiusPx = radii.innerRadiusPx,
                )
            }
            if (drawStopIndicator && inactiveW > 4.dp.toPx()) {
                val stopRadius = 2.dp.toPx()
                val stopX =
                    (desiredOuter / 2f)
                        .coerceAtLeast(4.dp.toPx())
                        .coerceIn(
                            stopRadius,
                            (inactiveStartPx - stopRadius).coerceAtLeast(stopRadius),
                        )
                drawCircle(
                    color = stopIndicatorColor,
                    radius = stopRadius,
                    center = Offset(stopX, totalH / 2f),
                )
            }
        }

        if (drawTicks && sliderState.steps > 0) {
            val tickRadius = SliderDefaults.TickSize.toPx() / 2f
            val totalTicks = sliderState.steps + 1
            for (i in 0..totalTicks) {
                val tickFraction = i.toFloat() / totalTicks.toFloat()
                if (fraction == 0f && i == 0) continue
                val tickX =
                    if (isRtl) {
                        totalW - (thumbHalf + usableW * tickFraction)
                    } else {
                        thumbHalf + usableW * tickFraction
                    }
                val inThumbGap =
                    if (isRtl) {
                        tickX in inactiveStartPx..activeEndPx
                    } else {
                        tickX in activeEndPx..inactiveStartPx
                    }
                if (inThumbGap) continue
                val isActiveTick = tickFraction <= fraction
                drawCircle(
                    color = if (isActiveTick) inactiveTickColor else activeTickColor,
                    radius = tickRadius,
                    center = Offset(tickX, totalH / 2f),
                )
            }
        }

        onDrawOverlay?.invoke(this, activeEndPx, inactiveStartPx)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview
@Composable
private fun ExpressiveSliderTrackVolumeLevelsPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0f, 0.06f, 0.14f, 0.5f, 0.88f, 0.95f, 1f).forEach { level ->
                    val state = remember { SliderState(value = level, trackRange = 0f..1f) }
                    Slider(
                        state = state,
                        onValueChange = {},
                        track = {
                            ExpressiveSliderTrack(
                                sliderState = it,
                                trackHeight = 40.dp,
                                thumbTrackGapSize = 6.dp,
                                drawStopIndicator = false,
                            )
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview
@Composable
private fun ExpressiveSliderTrackSteppedPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            val state = remember { SliderState(value = 2f, steps = 3, trackRange = 0f..4f) }
            Slider(
                state = state,
                onValueChange = {},
                track = {
                    ExpressiveSliderTrack(
                        sliderState = it,
                        drawStopIndicator = true,
                        drawTicks = true,
                    )
                },
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

package dev.jdtech.jellyfin.core.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI

internal data class CircularProgressArcs(
    val activeSweep: Float,
    val trackStartAngle: Float,
    val trackSweep: Float,
    val trackAlpha: Float,
)

/**
 * Computes active and background track arc geometry without Material 3's negative-sweep track
 * inversion bug near `progress -> 1f` (where `360 - sweep - 2 * gapSweep` becomes negative and
 * draws an inverted circle dot at the top).
 */
internal fun computeCircularProgressArcs(
    progress: Float,
    arcDiameterPx: Float,
    strokeWidthPx: Float,
    gapSizePx: Float,
    isRoundCap: Boolean,
): CircularProgressArcs {
    val coerced = progress.takeUnless { it.isNaN() }?.coerceIn(0f, 1f) ?: 0f
    if (coerced <= 0.001f) {
        return CircularProgressArcs(
            activeSweep = 0f,
            trackStartAngle = 0f,
            trackSweep = 360f,
            trackAlpha = 1f,
        )
    }
    if (coerced >= 0.999f) {
        return CircularProgressArcs(
            activeSweep = 360f,
            trackStartAngle = 0f,
            trackSweep = 0f,
            trackAlpha = 0f,
        )
    }

    val sweep = coerced * 360f
    val adjustedGapPx = if (isRoundCap) gapSizePx + strokeWidthPx else gapSizePx
    val gapSweep =
        if (arcDiameterPx > 0f) {
            (adjustedGapPx / (PI.toFloat() * arcDiameterPx)) * 360f
        } else {
            0f
        }
    val effectiveGap = minOf(sweep, gapSweep)
    val rawTrackSweep = 360f - sweep - effectiveGap * 2f
    if (rawTrackSweep <= 0f) {
        return CircularProgressArcs(
            activeSweep = sweep,
            trackStartAngle = 0f,
            trackSweep = 0f,
            trackAlpha = 0f,
        )
    }

    val fadeWindow = maxOf(gapSweep, 14f)
    val trackAlpha = (rawTrackSweep / fadeWindow).coerceIn(0f, 1f)
    return CircularProgressArcs(
        activeSweep = sweep,
        trackStartAngle = 270f + sweep + effectiveGap,
        trackSweep = rawTrackSweep,
        trackAlpha = trackAlpha,
    )
}

/**
 * Material 3 determinate circular progress indicator that cleanly fades out and omits the
 * background track when the active arc approaches 100%, avoiding Material 3 1.5.0's negative sweep
 * angle bug.
 */
@Composable
fun FindroidCircularProgressIndicator(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = ProgressIndicatorDefaults.circularColor,
    strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth,
    trackColor: Color = ProgressIndicatorDefaults.circularDeterminateTrackColor,
    strokeCap: StrokeCap = ProgressIndicatorDefaults.CircularDeterminateStrokeCap,
    gapSize: Dp = ProgressIndicatorDefaults.CircularIndicatorTrackGapSize,
) {
    val coercedProgress = {
        val raw = progress()
        if (raw.isNaN()) 0f else raw.coerceIn(0f, 1f)
    }
    val stroke = with(LocalDensity.current) { Stroke(width = strokeWidth.toPx(), cap = strokeCap) }
    val gapSizePx = with(LocalDensity.current) { gapSize.toPx() }
    val isRoundCap = strokeCap != StrokeCap.Butt

    Canvas(
        modifier =
            modifier
                .semantics(mergeDescendants = true) {
                    progressBarRangeInfo = ProgressBarRangeInfo(coercedProgress(), 0f..1f)
                }
                .size(40.dp),
    ) {
        val diameterOffset = stroke.width / 2f
        val arcDimen = (size.minDimension - 2f * diameterOffset).coerceAtLeast(1f)
        val arcs =
            computeCircularProgressArcs(
                progress = coercedProgress(),
                arcDiameterPx = arcDimen,
                strokeWidthPx = stroke.width,
                gapSizePx = gapSizePx,
                isRoundCap = isRoundCap,
            )
        val topLeft = Offset(diameterOffset, diameterOffset)
        val arcSize = Size(arcDimen, arcDimen)

        if (arcs.trackSweep > 0f && arcs.trackAlpha > 0.001f) {
            drawArc(
                color = trackColor.copy(alpha = trackColor.alpha * arcs.trackAlpha),
                startAngle = arcs.trackStartAngle,
                sweepAngle = arcs.trackSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
        }

        if (arcs.activeSweep > 0f) {
            drawArc(
                color = color,
                startAngle = 270f,
                sweepAngle = arcs.activeSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF141720)
@Composable
private fun FindroidCircularProgressIndicatorDarkPreview() {
    MaterialTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(0f, 0.35f, 0.85f, 0.94f, 1f).forEach { value ->
                FindroidCircularProgressIndicator(
                    progress = { value },
                    modifier = Modifier.size(28.dp),
                    color = Color(0xFFE6ECFF),
                    trackColor = Color(0xFFE6ECFF).copy(alpha = 0.24f),
                    strokeWidth = 3.5.dp,
                    gapSize = 3.dp,
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
private fun FindroidCircularProgressIndicatorLightPreview() {
    MaterialTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(0f, 0.35f, 0.85f, 0.94f, 1f).forEach { value ->
                FindroidCircularProgressIndicator(
                    progress = { value },
                    modifier = Modifier.size(32.dp),
                    color = Color(0xFF1E5AA8),
                    trackColor = Color(0xFF1E5AA8).copy(alpha = 0.22f),
                    strokeWidth = 3.dp,
                )
            }
        }
    }
}

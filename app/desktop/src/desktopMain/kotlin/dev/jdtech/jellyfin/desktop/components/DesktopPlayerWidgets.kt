package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.theme.PaletteAmber
import dev.jdtech.jellyfin.core.presentation.theme.PaletteBlue
import dev.jdtech.jellyfin.core.presentation.theme.PaletteBrown
import dev.jdtech.jellyfin.core.presentation.theme.PaletteGreen
import dev.jdtech.jellyfin.core.presentation.theme.PalettePurple
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.ic_volume_0
import dev.jdtech.jellyfin.desktop.resources.ic_volume_100
import dev.jdtech.jellyfin.desktop.resources.ic_volume_33
import dev.jdtech.jellyfin.desktop.resources.ic_volume_66
import dev.jdtech.jellyfin.desktop.resources.player_mute
import dev.jdtech.jellyfin.desktop.resources.player_unmute
import dev.jdtech.jellyfin.models.FindroidSegmentType
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerSegmentInfo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private data class DesktopSeekSlice(val startMs: Long, val endMs: Long)

private fun segmentTintColor(type: FindroidSegmentType): Color =
    when (type) {
        FindroidSegmentType.INTRO -> PaletteGreen
        FindroidSegmentType.OUTRO -> PaletteAmber
        FindroidSegmentType.RECAP -> PaletteBlue
        FindroidSegmentType.PREVIEW -> PalettePurple
        FindroidSegmentType.COMMERCIAL -> PaletteBrown
        FindroidSegmentType.UNKNOWN -> PaletteGreen
    }

/**
 * Pure Compose Multiplatform port of Findroid's Material 3 Expressive `VideoPlayerSeekBar`:
 * chapter-sliced `10.dp` rounded track, media segment color accents, buffered indicator, animated
 * `3.dp × 22.dp` scrubber thumb with gap, and buffering shimmer.
 */
@Composable
fun DesktopVideoSeekBar(
    progress: Float,
    onSeek: (seekProgress: Float) -> Unit,
    modifier: Modifier = Modifier,
    bufferedProgress: Float = 0f,
    durationMs: Long = 0L,
    chapters: List<PlayerChapterInfo> = emptyList(),
    segments: List<PlayerSegmentInfo> = emptyList(),
    segmentColors: Map<FindroidSegmentType, Color> = emptyMap(),
    isScrubbing: Boolean = false,
    onScrubbingChanged: (isScrubbing: Boolean, scrubPositionMs: Long, touchX: Float) -> Unit =
        { _, _, _ ->
        },
    onHoverChanged: (isHovering: Boolean, hoverPositionMs: Long, hoverX: Float) -> Unit =
        { _, _, _ ->
        },
    isBuffering: Boolean = false,
    enabled: Boolean = true,
    inactiveTrackColor: Color = Color.White.copy(alpha = 0.20f),
    activeTrackColor: Color? = null,
    thumbColor: Color? = null,
    disabledThumbColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
    trackHeight: Dp = 10.dp,
    highlightTrackHeight: Dp = 10.dp,
    thumbWidth: Dp = 3.dp,
    highlightThumbWidth: Dp = 1.5.dp,
    thumbHeight: Dp = 22.dp,
    highlightThumbHeight: Dp = 22.dp,
    canvasHeight: Dp = 36.dp,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    var isHovering by remember { mutableStateOf(false) }
    var hoverProgress by remember { mutableFloatStateOf(0f) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val resolvedActiveTrackColor = activeTrackColor ?: primaryColor

    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    val currentOnHoverChanged by rememberUpdatedState(onHoverChanged)
    val currentDurationMs by rememberUpdatedState(durationMs.coerceAtLeast(0L))

    val isHighlight = isDragging || isScrubbing || isHovering
    val animatedTrackHeight by
        animateDpAsState(if (isHighlight) highlightTrackHeight else trackHeight, tween(150))
    val animatedThumbHeight by
        animateDpAsState(if (isHighlight) highlightThumbHeight else thumbHeight, tween(150))
    val animatedThumbWidth by
        animateDpAsState(if (isHighlight) highlightThumbWidth else thumbWidth, tween(150))
    val animatedThumbGap by
        animateDpAsState(if (isBuffering) 0.dp else if (isHighlight) 5.dp else 4.dp, tween(150))
    val thumbAlpha by animateFloatAsState(if (isBuffering) 0f else 1f, tween(200))

    val infiniteTransition = rememberInfiniteTransition(label = "desktopSeekShimmer")
    val bufferPhase by
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
            label = "bufferPhase",
        )

    val safeDuration = durationMs.coerceAtLeast(0L)
    val chapterSlices =
        remember(chapters, safeDuration) {
            if (safeDuration <= 0L || chapters.isEmpty()) {
                listOf(DesktopSeekSlice(0L, safeDuration.coerceAtLeast(1L)))
            } else {
                val sorted =
                    chapters
                        .map { it.startPositionMs.coerceIn(0L, safeDuration) }
                        .distinct()
                        .sorted()
                val starts = if (sorted.first() > 0L) listOf(0L) + sorted else sorted
                starts
                    .mapIndexed { idx, start ->
                        val end = if (idx < starts.lastIndex) starts[idx + 1] else safeDuration
                        DesktopSeekSlice(start, end.coerceAtLeast(start))
                    }
                    .filter { it.endMs > it.startMs }
            }
        }

    val displayProgress =
        (if (isDragging) dragProgress else progress).takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            ?: 0f
    val slicePath = remember { Path() }

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(canvasHeight)
                .then(
                    if (enabled) {
                        Modifier.pointerInput(safeDuration) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: continue
                                        val width = size.width.toFloat().coerceAtLeast(1f)
                                        val clampedX = change.position.x.coerceIn(0f, width)
                                        val fraction = (clampedX / width).coerceIn(0f, 1f)
                                        when (event.type) {
                                            PointerEventType.Enter,
                                            PointerEventType.Move -> {
                                                isHovering = true
                                                hoverProgress = fraction
                                                currentOnHoverChanged(
                                                    true,
                                                    (fraction * currentDurationMs).toLong(),
                                                    clampedX,
                                                )
                                            }
                                            PointerEventType.Exit -> {
                                                isHovering = false
                                                currentOnHoverChanged(false, 0L, 0f)
                                            }
                                            else -> Unit
                                        }
                                    }
                                }
                            }
                            .pointerInput(safeDuration) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val width = size.width.toFloat().coerceAtLeast(1f)
                                    isDragging = true
                                    dragProgress = (down.position.x / width).coerceIn(0f, 1f)
                                    currentOnScrubbingChanged(
                                        true,
                                        (dragProgress * currentDurationMs).toLong(),
                                        down.position.x.coerceIn(0f, width),
                                    )
                                    down.consume()
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change =
                                            event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            val finalProgress =
                                                (change.position.x / width).coerceIn(0f, 1f)
                                            isDragging = false
                                            dragProgress = finalProgress
                                            currentOnScrubbingChanged(
                                                false,
                                                (finalProgress * currentDurationMs).toLong(),
                                                change.position.x.coerceIn(0f, width),
                                            )
                                            currentOnSeek(finalProgress)
                                            change.consume()
                                            break
                                        }
                                        dragProgress = (change.position.x / width).coerceIn(0f, 1f)
                                        currentOnScrubbingChanged(
                                            true,
                                            (dragProgress * currentDurationMs).toLong(),
                                            change.position.x.coerceIn(0f, width),
                                        )
                                        change.consume()
                                    }
                                }
                            }
                    } else Modifier,
                ),
    ) {
        val barWidth = size.width
        val centerY = size.height / 2f
        val tHeight = animatedTrackHeight.toPx()
        val trackTop = centerY - tHeight / 2f
        val trackBottom = centerY + tHeight / 2f
        val fullCorner = CornerRadius(tHeight / 2f, tHeight / 2f)
        val innerCorner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        val gapPx = 2.dp.toPx()
        val thumbGapPx = animatedThumbGap.toPx()
        val thumbW = animatedThumbWidth.toPx()
        val thumbH = animatedThumbHeight.toPx()
        val thumbX = (displayProgress * barWidth).coerceIn(thumbW / 2f, barWidth - thumbW / 2f)
        val totalMs = safeDuration.coerceAtLeast(1L)

        // Draw each chapter slice with Android VideoPlayerSeekBar radii (5.dp outer, 2.dp inner)
        // and bilateral transparent cutout gaps around the vertical scrubber thumb.
        for ((idx, slice) in chapterSlices.withIndex()) {
            val isFirstSlice = idx == 0
            val isLastSlice = idx == chapterSlices.lastIndex
            val rawStartX = (slice.startMs.toFloat() / totalMs) * barWidth
            val rawEndX = (slice.endMs.toFloat() / totalMs) * barWidth
            val left = if (isFirstSlice) 0f else rawStartX + gapPx / 2f
            val right = if (isLastSlice) barWidth else rawEndX - gapPx / 2f
            if (right <= left + 1f) continue

            val segParts = mutableListOf<Pair<Float, Float>>()
            if (thumbGapPx > 0f && !isBuffering) {
                val holeL = thumbX - thumbW / 2f - thumbGapPx
                val holeR = thumbX + thumbW / 2f + thumbGapPx
                if (left < holeL) segParts.add(left to minOf(right, holeL))
                if (right > holeR) segParts.add(maxOf(left, holeR) to right)
            } else {
                segParts.add(left to right)
            }

            for ((pLeft, pRight) in segParts) {
                if (pRight <= pLeft + 0.5f) continue
                val leftRadius = if (isFirstSlice && pLeft <= 0.5f) fullCorner else innerCorner
                val rightRadius =
                    if (isLastSlice && pRight >= barWidth - 0.5f) fullCorner else innerCorner
                val roundRect =
                    RoundRect(
                        left = pLeft,
                        top = trackTop,
                        right = pRight,
                        bottom = trackBottom,
                        topLeftCornerRadius = leftRadius,
                        bottomLeftCornerRadius = leftRadius,
                        topRightCornerRadius = rightRadius,
                        bottomRightCornerRadius = rightRadius,
                    )
                slicePath.reset()
                slicePath.addRoundRect(roundRect)

                clipPath(slicePath) {
                    // Inactive base
                    drawRect(
                        color = inactiveTrackColor,
                        topLeft = Offset(pLeft, trackTop),
                        size = Size(pRight - pLeft, tHeight),
                    )

                    // Buffered fill
                    val bufX =
                        (bufferedProgress.coerceIn(0f, 1f) * barWidth).coerceIn(pLeft, pRight)
                    if (bufX > pLeft) {
                        drawRect(
                            color = Color.White.copy(alpha = 0.25f),
                            topLeft = Offset(pLeft, trackTop),
                            size = Size(bufX - pLeft, tHeight),
                        )
                    }

                    // Unplayed segment color highlights
                    for (seg in segments) {
                        val sL =
                            ((seg.startMs.toFloat() / totalMs) * barWidth).coerceIn(pLeft, pRight)
                        val sR =
                            ((seg.endMs.toFloat() / totalMs) * barWidth).coerceIn(pLeft, pRight)
                        if (sR > sL) {
                            val baseSegColor =
                                segmentColors[seg.type]?.takeIf { it.alpha > 0f }
                                    ?: segmentTintColor(seg.type)
                            drawRect(
                                color = baseSegColor.copy(alpha = 0.50f),
                                topLeft = Offset(sL, trackTop),
                                size = Size(sR - sL, tHeight),
                            )
                        }
                    }

                    // Played active fill
                    val activeEnd = thumbX.coerceIn(pLeft, pRight)
                    if (activeEnd > pLeft) {
                        drawRect(
                            color =
                                if (enabled) resolvedActiveTrackColor
                                else resolvedActiveTrackColor.copy(alpha = 0.38f),
                            topLeft = Offset(pLeft, trackTop),
                            size = Size(activeEnd - pLeft, tHeight),
                        )

                        // Played segment overlays drawn on top of active fill for full visibility
                        val playedSegAlpha = if (enabled) 1f else 0.38f
                        for (seg in segments) {
                            val sL =
                                ((seg.startMs.toFloat() / totalMs) * barWidth).coerceIn(
                                    pLeft,
                                    activeEnd,
                                )
                            val sR =
                                ((seg.endMs.toFloat() / totalMs) * barWidth).coerceIn(
                                    pLeft,
                                    activeEnd,
                                )
                            if (sR > sL) {
                                val baseSegColor =
                                    segmentColors[seg.type]?.takeIf { it.alpha > 0f }
                                        ?: segmentTintColor(seg.type)
                                drawRect(
                                    color = baseSegColor.copy(alpha = playedSegAlpha),
                                    topLeft = Offset(sL, trackTop),
                                    size = Size(sR - sL, tHeight),
                                )
                            }
                        }
                    }

                    // Buffering shimmer wave
                    if (isBuffering) {
                        val head = FastOutSlowInEasing.transform(bufferPhase) * barWidth
                        val waveW = barWidth * 0.28f
                        val wL = (head - waveW / 2f).coerceIn(pLeft, pRight)
                        val wR = (head + waveW / 2f).coerceIn(pLeft, pRight)
                        if (wR > wL) {
                            drawRect(
                                color = resolvedActiveTrackColor.copy(alpha = 0.65f),
                                topLeft = Offset(wL, trackTop),
                                size = Size(wR - wL, tHeight),
                            )
                        }
                    }
                }
            }
        }

        // Independent mouse hover cursor indicator
        if (isHovering && !isDragging && enabled && !isBuffering) {
            val hoverCursorW = 2.dp.toPx()
            val hoverCursorH = (tHeight + 6.dp.toPx()).coerceAtMost(size.height)
            val hoverX =
                (hoverProgress.coerceIn(0f, 1f) * barWidth).coerceIn(
                    hoverCursorW / 2f,
                    barWidth - hoverCursorW / 2f,
                )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(hoverX - hoverCursorW / 2f, centerY - hoverCursorH / 2f),
                size = Size(hoverCursorW, hoverCursorH),
                cornerRadius = CornerRadius(hoverCursorW / 2f, hoverCursorW / 2f),
            )
        }

        // Scrubber thumb indicator
        if (thumbAlpha > 0.01f) {
            val resolvedThumbColor =
                (if (enabled) thumbColor ?: resolvedActiveTrackColor else disabledThumbColor).copy(
                    alpha = thumbAlpha,
                )
            drawRoundRect(
                color = resolvedThumbColor,
                topLeft = Offset(thumbX - thumbW / 2f, centerY - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f),
            )
        }
    }
}

private object DesktopVolumeSliderDefaults {
    val TrackHeight: Dp = 40.dp
    val InsetIconSize: Dp = 22.dp
    val InsetIconDpSize: DpSize = DpSize(InsetIconSize, InsetIconSize)
    val IconPadding: Dp = 10.dp
    val ThumbTrackGapSize: Dp = 6.dp
}

/**
 * Pure Compose Multiplatform port of Findroid's Expressive `VolumeSlider` (`40.dp` tall track with
 * inset dynamic volume icon drawn inside the active or inactive track). Supports `0f..maxVolume`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopVolumeSlider(
    volume: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    maxVolume: Float = 1f,
    enabled: Boolean = true,
    isMuted: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onAccentColor: Color = MaterialTheme.colorScheme.onPrimary,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    inactiveIconColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    showExternalMuteButton: Boolean = true,
    onToggleMute: (() -> Unit)? = null,
) {
    val safeMax = maxVolume.coerceAtLeast(0.1f)
    val safeVolume = if (volume.isFinite()) volume.coerceIn(0f, safeMax) else 0f
    var localVolume by remember { mutableFloatStateOf(safeVolume) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isDragged by interactionSource.collectIsDraggedAsState()

    LaunchedEffect(safeVolume, isPressed, isDragged) {
        if (!isPressed && !isDragged) {
            localVolume = safeVolume
        }
    }

    val effectiveRatio = if (isMuted) 0f else (localVolume / safeMax).coerceIn(0f, 1f)
    val iconRes =
        when {
            isMuted || localVolume <= 0f -> Res.drawable.ic_volume_0
            effectiveRatio < 0.33f -> Res.drawable.ic_volume_33
            effectiveRatio < 0.66f -> Res.drawable.ic_volume_66
            else -> Res.drawable.ic_volume_100
        }
    val volumeIcon = painterResource(iconRes)

    val colors =
        SliderDefaults.colors(
            activeTrackColor = accentColor,
            inactiveTrackColor = inactiveTrackColor,
            thumbColor = accentColor,
            disabledActiveTrackColor = accentColor.copy(alpha = 0.25f),
            disabledInactiveTrackColor = inactiveTrackColor.copy(alpha = 0.45f),
            disabledThumbColor = accentColor.copy(alpha = 0.38f),
        )

    val sliderState =
        remember(safeMax) { SliderState(value = localVolume, trackRange = 0f..safeMax) }
    LaunchedEffect(localVolume) {
        if (sliderState.value != localVolume) {
            sliderState.value = localVolume
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (onToggleMute != null && showExternalMuteButton) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription =
                    stringResource(
                        if (isMuted) Res.string.player_unmute else Res.string.player_mute,
                    ),
                tint = if (enabled) inactiveIconColor else inactiveIconColor.copy(alpha = 0.38f),
                modifier =
                    Modifier.size(32.dp)
                        .clip(CircleShape)
                        .clickable(enabled = enabled, onClick = onToggleMute)
                        .padding(6.dp),
            )
        }

        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            Slider(
                state = sliderState,
                onValueChange = {
                    val clamped = it.coerceIn(0f, safeMax)
                    localVolume = clamped
                    sliderState.value = clamped
                    onValueChange(clamped)
                },
                enabled = enabled,
                interactionSource = interactionSource,
                modifier = Modifier.fillMaxWidth(),
                colors = colors,
                track = { state ->
                    val iconSize = DesktopVolumeSliderDefaults.InsetIconDpSize
                    val activeTint =
                        if (enabled) onAccentColor else onAccentColor.copy(alpha = 0.38f)
                    val inactiveTint =
                        if (enabled) inactiveIconColor else inactiveIconColor.copy(alpha = 0.38f)

                    SliderDefaults.Track(
                        sliderState = state,
                        enabled = enabled,
                        colors = colors,
                        thumbTrackGapSize = DesktopVolumeSliderDefaults.ThumbTrackGapSize,
                        drawStopIndicator = null,
                        modifier =
                            Modifier.height(DesktopVolumeSliderDefaults.TrackHeight)
                                .drawWithContent {
                                    drawContent()
                                    val yOffset = size.height / 2f - iconSize.toSize().height / 2f
                                    val fraction = (state.value / safeMax).coerceIn(0f, 1f)
                                    val gapPx = DesktopVolumeSliderDefaults.ThumbTrackGapSize.toPx()
                                    val activeEnd = size.width * fraction - gapPx
                                    val inactiveStart = activeEnd + gapPx * 2f
                                    val inactiveWidth = size.width - inactiveStart
                                    drawInsetVolumeIcon(
                                        icon = volumeIcon,
                                        iconSize = iconSize,
                                        iconPadding = DesktopVolumeSliderDefaults.IconPadding,
                                        yOffset = yOffset,
                                        activeTrackWidth = activeEnd,
                                        inactiveTrackStart = inactiveStart,
                                        inactiveTrackWidth = inactiveWidth,
                                        activeIconColor = activeTint,
                                        inactiveIconColor = inactiveTint,
                                    )
                                },
                    )
                },
            )

            // Allow clicking the inset icon region directly to toggle mute when borderless.
            if (onToggleMute != null && !showExternalMuteButton && effectiveRatio >= 0.22f) {
                Box(
                    modifier =
                        Modifier.width(42.dp)
                            .height(DesktopVolumeSliderDefaults.TrackHeight)
                            .clip(CircleShape)
                            .clickable(
                                enabled = enabled,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onToggleMute,
                            ),
                )
            }
        }
    }
}

private fun DrawScope.drawInsetVolumeIcon(
    icon: Painter,
    iconSize: DpSize,
    iconPadding: Dp,
    yOffset: Float,
    activeTrackWidth: Float,
    inactiveTrackStart: Float,
    inactiveTrackWidth: Float,
    activeIconColor: Color,
    inactiveIconColor: Color,
) {
    val iconSizePx = iconSize.toSize()
    val iconPaddingPx = iconPadding.toPx()
    val minSpace = iconSizePx.width + iconPaddingPx * 2f
    if (activeTrackWidth >= minSpace) {
        translate(iconPaddingPx, yOffset) {
            with(icon) { draw(iconSizePx, colorFilter = ColorFilter.tint(activeIconColor)) }
        }
    } else if (inactiveTrackWidth >= minSpace) {
        translate(inactiveTrackStart + iconPaddingPx, yOffset) {
            with(icon) { draw(iconSizePx, colorFilter = ColorFilter.tint(inactiveIconColor)) }
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerWidgetsPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DesktopVideoSeekBar(
                    progress = 0.42f,
                    bufferedProgress = 0.65f,
                    durationMs = 600_000L,
                    chapters =
                        listOf(
                            PlayerChapterInfo("Intro", 0L),
                            PlayerChapterInfo("Act I", 120_000L),
                            PlayerChapterInfo("Act II", 360_000L),
                        ),
                    segments =
                        listOf(
                            PlayerSegmentInfo(FindroidSegmentType.INTRO, 20_000L, 90_000L),
                            PlayerSegmentInfo(FindroidSegmentType.OUTRO, 540_000L, 600_000L),
                        ),
                    onSeek = {},
                )
                DesktopVolumeSlider(
                    volume = 0.68f,
                    onValueChange = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

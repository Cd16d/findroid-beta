package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.components.SteppedSliderTrack
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PlayerOverlayBackground
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetContainer
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.player.DesktopResolutionTier
import dev.jdtech.jellyfin.desktop.player.DesktopVideoQualityOption
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_minus
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_rotate_ccw
import dev.jdtech.jellyfin.desktop.resources.ic_undo
import dev.jdtech.jellyfin.desktop.resources.player_quality_auto
import dev.jdtech.jellyfin.desktop.resources.player_quality_direct_play
import dev.jdtech.jellyfin.desktop.resources.player_quality_original
import dev.jdtech.jellyfin.desktop.resources.player_quality_rerun_speed_test
import dev.jdtech.jellyfin.desktop.resources.player_speed_normal
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_reset
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_step_minus
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_step_plus
import dev.jdtech.jellyfin.desktop.resources.player_subtitle_sync
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * Draws a rounded rectangle with independent corner radii matching Android M3 Expressive tracks.
 */
fun DrawScope.drawDesktopCustomRoundRect(
    color: Color,
    topLeft: Offset,
    size: Size,
    topLeftRadius: CornerRadius,
    topRightRadius: CornerRadius,
    bottomRightRadius: CornerRadius,
    bottomLeftRadius: CornerRadius,
) {
    val path =
        Path().apply {
            addRoundRect(
                RoundRect(
                    left = topLeft.x,
                    top = topLeft.y,
                    right = topLeft.x + size.width,
                    bottom = topLeft.y + size.height,
                    topLeftCornerRadius = topLeftRadius,
                    topRightCornerRadius = topRightRadius,
                    bottomRightCornerRadius = bottomRightRadius,
                    bottomLeftCornerRadius = bottomLeftRadius,
                ),
            )
        }
    drawPath(path = path, color = color)
}

/** Maps a timing offset in ms to `0f..1f` with `0L` anchored at exact center (`0.5f`). */
fun offsetToFraction(valueMs: Long, minValueMs: Long, maxValueMs: Long): Float {
    val clamped = valueMs.coerceIn(minValueMs, maxValueMs)
    return if (clamped <= 0L) {
        val span = (0L - minValueMs).coerceAtLeast(1L).toFloat()
        (0.5f * (clamped - minValueMs) / span).coerceIn(0f, 0.5f)
    } else {
        val span = (maxValueMs - 0L).coerceAtLeast(1L).toFloat()
        (0.5f + 0.5f * clamped / span).coerceIn(0.5f, 1f)
    }
}

/** Maps `0f..1f` slider fraction back to an offset in ms, snapping cleanly to [snapStepMs]. */
fun fractionToOffset(
    fraction: Float,
    minValueMs: Long,
    maxValueMs: Long,
    snapStepMs: Long,
): Long {
    val step = snapStepMs.coerceAtLeast(1L)
    val rawValue =
        if (fraction <= 0.5f) {
            val ratio = (fraction / 0.5f).coerceIn(0f, 1f)
            minValueMs + ratio * (0L - minValueMs)
        } else {
            val ratio = ((fraction - 0.5f) / 0.5f).coerceIn(0f, 1f)
            ratio * maxValueMs
        }
    val snapped =
        ((rawValue / step.toFloat()).roundToLong() * step).coerceIn(minValueMs, maxValueMs)
    return if (abs(snapped) < step) 0L else snapped
}

/** Maps playback speed to `0f..1f` with `1.0f` anchored at exact center (`0.5f`). */
fun speedToFraction(speed: Float, minSpeed: Float, maxSpeed: Float): Float =
    if (speed <= 1.0f) {
        val span = (1.0f - minSpeed).coerceAtLeast(0.01f)
        (0.5f * (speed - minSpeed) / span).coerceIn(0f, 0.5f)
    } else {
        val span = (maxSpeed - 1.0f).coerceAtLeast(0.01f)
        (0.5f + 0.5f * (speed - 1.0f) / span).coerceIn(0.5f, 1f)
    }

/** Maps `0f..1f` slider fraction back to playback speed snapped to `0.05×` steps. */
fun fractionToSpeed(fraction: Float, minSpeed: Float, maxSpeed: Float): Float {
    val rawSpeed =
        if (fraction <= 0.5f) {
            val ratio = (fraction / 0.5f).coerceIn(0f, 1f)
            minSpeed + ratio * (1.0f - minSpeed)
        } else {
            val ratio = ((fraction - 0.5f) / 0.5f).coerceIn(0f, 1f)
            1.0f + ratio * (maxSpeed - 1.0f)
        }
    return (round(rawSpeed * 20f) / 20f).coerceIn(0.05f, 4.0f)
}

@Composable
private fun Modifier.desktopRepeatingClickable(
    interactionSource: MutableInteractionSource,
    contentDescription: String,
    initialDelayMs: Long = 400L,
    repeatDelayMs: Long = 100L,
    onClick: () -> Unit,
): Modifier {
    val currentOnClick = rememberUpdatedState(onClick)
    val coroutineScope = rememberCoroutineScope()
    return this.semantics {
            role = Role.Button
            onClick(label = contentDescription) {
                currentOnClick.value()
                true
            }
        }
        .pointerInput(interactionSource) {
            detectTapGestures(
                onPress = { offset ->
                    val press = PressInteraction.Press(offset)
                    interactionSource.emit(press)
                    currentOnClick.value()
                    val job = coroutineScope.launch {
                        delay(initialDelayMs.milliseconds)
                        while (isActive) {
                            currentOnClick.value()
                            delay(repeatDelayMs.milliseconds)
                        }
                    }
                    try {
                        tryAwaitRelease()
                    } finally {
                        job.cancel()
                        interactionSource.emit(PressInteraction.Release(press))
                    }
                },
            )
        }
}

/**
 * Centered M3 Expressive timing-offset slider matching Android's `CenteredOffsetSliderSection`:
 * bold readout, hold-to-repeat `-0.1s`/`+0.1s` buttons, center-anchored active bar extending from
 * `0.0s`, and animated Reset pill when non-zero.
 */
@Composable
fun DesktopCenteredOffsetSliderSection(
    title: String,
    valueMs: Long,
    formattedValue: String,
    minValueMs: Long,
    maxValueMs: Long,
    sliderSnapStepMs: Long,
    buttonStepMs: Long,
    minusStepLabel: String,
    plusStepLabel: String,
    resetLabel: String,
    onValueChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestValueMs by rememberUpdatedState(valueMs)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val isOffsetActive = valueMs != 0L

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = formattedValue,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val minusInteractionSource = remember { MutableInteractionSource() }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier =
                        Modifier.size(40.dp)
                            .clip(CircleShape)
                            .background(PlayerOverlayBackground)
                            .indication(
                                minusInteractionSource,
                                ripple(bounded = true, radius = 20.dp),
                            )
                            .desktopRepeatingClickable(
                                interactionSource = minusInteractionSource,
                                contentDescription = minusStepLabel,
                                onClick = { latestOnValueChange(latestValueMs - buttonStepMs) },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_minus),
                        contentDescription = minusStepLabel,
                        modifier = Modifier.size(18.dp),
                        tint = Color.White,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = minusStepLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                )
            }

            DesktopCenteredTrackSlider(
                fraction = offsetToFraction(valueMs, minValueMs, maxValueMs),
                onFractionChange = { f ->
                    latestOnValueChange(
                        fractionToOffset(f, minValueMs, maxValueMs, sliderSnapStepMs),
                    )
                },
                modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
            )

            val plusInteractionSource = remember { MutableInteractionSource() }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier =
                        Modifier.size(40.dp)
                            .clip(CircleShape)
                            .background(PlayerOverlayBackground)
                            .indication(
                                plusInteractionSource,
                                ripple(bounded = true, radius = 20.dp),
                            )
                            .desktopRepeatingClickable(
                                interactionSource = plusInteractionSource,
                                contentDescription = plusStepLabel,
                                onClick = { latestOnValueChange(latestValueMs + buttonStepMs) },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_plus),
                        contentDescription = plusStepLabel,
                        modifier = Modifier.size(18.dp),
                        tint = Color.White,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = plusStepLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                )
            }
        }

        AnimatedVisibility(
            visible = isOffsetActive,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Surface(
                shape = CircleShape,
                color = PlayerOverlayBackground,
                border =
                    BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                onClick = { latestOnValueChange(0L) },
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_undo),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = resetLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopCenteredTrackSlider(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clampedFraction = fraction.coerceIn(0f, 1f)
    val sliderInteractionSource = remember { MutableInteractionSource() }
    val isPressed by sliderInteractionSource.collectIsPressedAsState()
    val isDragged by sliderInteractionSource.collectIsDraggedAsState()
    val isInteracting = isPressed || isDragged

    val animatedThumbWidth by
        animateDpAsState(
            targetValue = if (isInteracting) 2.dp else 4.dp,
            animationSpec = tween(150),
            label = "desktopCenteredThumbWidth",
        )
    val animatedThumbHeight by
        animateDpAsState(
            targetValue = if (isInteracting) 38.dp else 32.dp,
            animationSpec = tween(150),
            label = "desktopCenteredThumbHeight",
        )

    val sliderState = remember { SliderState(value = clampedFraction, trackRange = 0f..1f) }
    LaunchedEffect(clampedFraction) {
        if (sliderState.value != clampedFraction) {
            sliderState.value = clampedFraction
        }
    }

    Slider(
        state = sliderState,
        onValueChange = { f ->
            sliderState.value = f.coerceIn(0f, 1f)
            onFractionChange(f)
        },
        interactionSource = sliderInteractionSource,
        colors =
            SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
            ),
        thumb = {
            Box(
                modifier =
                    Modifier.size(width = animatedThumbWidth, height = animatedThumbHeight)
                        .clip(RoundedCornerShape(animatedThumbWidth / 2f))
                        .background(Color.White),
            )
        },
        track = { state ->
            val currentFraction = state.value
            Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                val trackHeight = 16.dp.toPx()
                val centerY = size.height / 2f
                val centerX = size.width * 0.5f
                val thumbX = size.width * currentFraction.coerceIn(0f, 1f)
                val thumbWidthPx = animatedThumbWidth.toPx()
                val thumbGapPx = 4.dp.toPx()
                val centerGapPx = 4.dp.toPx()
                val centerLeft = centerX - centerGapPx / 2f
                val centerRight = centerX + centerGapPx / 2f
                val halfTrack = trackHeight / 2f
                val fullCornerRadius = CornerRadius(halfTrack, halfTrack)
                val smallCornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())

                val clampedThumbX =
                    thumbX.coerceIn(thumbWidthPx / 2f, size.width - thumbWidthPx / 2f)
                val thumbLeft = clampedThumbX - thumbWidthPx / 2f
                val thumbRight = clampedThumbX + thumbWidthPx / 2f
                val gapStart = (thumbLeft - thumbGapPx).coerceAtLeast(0f)
                val gapEnd = (thumbRight + thumbGapPx).coerceAtMost(size.width)

                val inactiveColor = Color.White.copy(alpha = 0.20f)
                val activeColor = Color.White

                val leftEnd = minOf(centerLeft, gapStart)
                if (leftEnd > 0f) {
                    drawDesktopCustomRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(0f, centerY - halfTrack),
                        size = Size(leftEnd, trackHeight),
                        topLeftRadius = fullCornerRadius,
                        bottomLeftRadius = fullCornerRadius,
                        topRightRadius = smallCornerRadius,
                        bottomRightRadius = smallCornerRadius,
                    )
                }

                if (thumbX >= centerX) {
                    if (gapStart > centerRight) {
                        drawDesktopCustomRoundRect(
                            color = activeColor,
                            topLeft = Offset(centerRight, centerY - halfTrack),
                            size = Size(gapStart - centerRight, trackHeight),
                            topLeftRadius = smallCornerRadius,
                            bottomLeftRadius = smallCornerRadius,
                            topRightRadius = smallCornerRadius,
                            bottomRightRadius = smallCornerRadius,
                        )
                    }
                } else {
                    if (gapEnd < centerLeft) {
                        drawDesktopCustomRoundRect(
                            color = activeColor,
                            topLeft = Offset(gapEnd, centerY - halfTrack),
                            size = Size(centerLeft - gapEnd, trackHeight),
                            topLeftRadius = smallCornerRadius,
                            bottomLeftRadius = smallCornerRadius,
                            topRightRadius = smallCornerRadius,
                            bottomRightRadius = smallCornerRadius,
                        )
                    }
                }

                val rightStart = maxOf(centerRight, gapEnd)
                if (size.width > rightStart) {
                    drawDesktopCustomRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(rightStart, centerY - halfTrack),
                        size = Size(size.width - rightStart, trackHeight),
                        topLeftRadius = smallCornerRadius,
                        bottomLeftRadius = smallCornerRadius,
                        topRightRadius = fullCornerRadius,
                        bottomRightRadius = fullCornerRadius,
                    )
                }
            }
        },
        modifier = modifier,
    )
}

/**
 * Android tablet-parity playback speed picker: bold readout, `-0.05`/`+0.05` buttons, centered
 * `1.0×` M3 Expressive slider, and selectable preset list below.
 */
@Composable
fun DesktopPlaybackSpeedPicker(
    currentSpeed: Float,
    onSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var speedState by remember(currentSpeed) { mutableFloatStateOf(currentSpeed) }
    val minSpeed = minOf(0.25f, speedState)
    val maxSpeed = maxOf(2.0f, speedState)
    val speedOptions = remember { listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = String.format(Locale.ROOT, "%.2f×", speedState),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.size(40.dp)
                                .clip(CircleShape)
                                .background(PlayerOverlayBackground)
                                .clickable(enabled = speedState > 0.05f) {
                                    val next =
                                        (round((speedState - 0.05f) * 100f) / 100f).coerceAtLeast(
                                            0.05f,
                                        )
                                    speedState = next
                                    onSpeedChange(next)
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_minus),
                            contentDescription = "-",
                            modifier = Modifier.size(18.dp),
                            tint =
                                if (speedState > 0.05f) Color.White
                                else Color.White.copy(alpha = 0.3f),
                        )
                    }

                    DesktopCenteredTrackSlider(
                        fraction = speedToFraction(speedState, minSpeed, maxSpeed),
                        onFractionChange = { f ->
                            val snapped = fractionToSpeed(f, minSpeed, maxSpeed)
                            speedState = snapped
                            onSpeedChange(snapped)
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
                    )

                    Box(
                        modifier =
                            Modifier.size(40.dp)
                                .clip(CircleShape)
                                .background(PlayerOverlayBackground)
                                .clickable(enabled = speedState < 4.0f) {
                                    val next =
                                        (round((speedState + 0.05f) * 100f) / 100f).coerceAtMost(
                                            4.0f,
                                        )
                                    speedState = next
                                    onSpeedChange(next)
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_plus),
                            contentDescription = "+",
                            modifier = Modifier.size(18.dp),
                            tint =
                                if (speedState < 4.0f) Color.White
                                else Color.White.copy(alpha = 0.3f),
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            speedOptions.forEach { preset ->
                val isSelected = abs(speedState - preset) < 0.01f
                DesktopSelectableOptionCard(
                    title = "${preset}×",
                    chips =
                        if (preset == 1.0f) listOf(stringResource(Res.string.player_speed_normal))
                        else emptyList(),
                    isSelected = isSelected,
                    onClick = {
                        speedState = preset
                        onSpeedChange(preset)
                    },
                )
            }
        }
    }
}

/**
 * Android-parity Video Quality selector featuring Original (Direct Play), Auto (with speed test
 * refresh button), and expandable resolution tiers (`4K`, `1080p`, `720p`, `360p`, `240p`) with
 * stepped Material 3 bitrate sliders (`SteppedSliderTrack`).
 */
@Composable
fun DesktopVideoQualitySelectionContent(
    selectedQualityKey: String,
    sourceWidth: Int?,
    sourceHeight: Int?,
    maxBitrateKbps: Int,
    onSelectQuality: (String) -> Unit,
    onRefreshAutoQuality: () -> Unit = {},
    isSpeedTesting: Boolean = false,
    autoResolvedLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val selectedOption =
        remember(selectedQualityKey) { DesktopVideoQualityOption.fromKey(selectedQualityKey) }
    val availableTiers =
        remember(sourceWidth, sourceHeight, maxBitrateKbps) {
            DesktopVideoQualityOption.getAvailableResolutions(
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
                maxBitrateKbps = maxBitrateKbps,
            )
        }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1. Original (Direct Play)
        DesktopSelectableOptionCard(
            title = stringResource(Res.string.player_quality_original),
            chips = listOf(stringResource(Res.string.player_quality_direct_play)),
            isSelected = selectedOption.isOriginal,
            onClick = { onSelectQuality(DesktopVideoQualityOption.ORIGINAL.key) },
        )

        // 2. Auto
        DesktopAutoQualityCard(
            isSelected = selectedOption.isAuto,
            chips =
                if (selectedOption.isAuto && !autoResolvedLabel.isNullOrBlank()) {
                    listOf(autoResolvedLabel)
                } else {
                    emptyList()
                },
            isSpeedTesting = isSpeedTesting,
            onSelectAuto = { onSelectQuality(DesktopVideoQualityOption.AUTO.key) },
            onRefreshSpeedTest = onRefreshAutoQuality,
        )

        // 3. Fixed Resolution Tiers with Stepped Bitrate Slider
        availableTiers.forEach { tier ->
            val isTierSelected =
                selectedOption.isFixed &&
                    selectedOption.resolutionName.equals(tier.name, ignoreCase = true)
            val currentBitrate =
                if (isTierSelected) {
                    val bps = selectedOption.maxBitrateBps ?: tier.defaultBitrateBps
                    if (bps in tier.bitratesBps) bps else tier.defaultBitrateBps
                } else {
                    tier.defaultBitrateBps
                }

            DesktopResolutionQualityCard(
                tier = tier,
                isSelected = isTierSelected,
                selectedBitrateBps = currentBitrate,
                onSelectResolution = {
                    val opt = DesktopVideoQualityOption.createFixedOption(tier.name, currentBitrate)
                    onSelectQuality(opt.key)
                },
                onBitrateChanged = { newBps ->
                    val opt = DesktopVideoQualityOption.createFixedOption(tier.name, newBps)
                    onSelectQuality(opt.key)
                },
            )
        }
    }
}

@Composable
private fun DesktopSelectableOptionCard(
    title: String,
    chips: List<String>,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor =
        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        else MaterialTheme.colorScheme.surfaceContainerLowest
    val borderColor =
        if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Surface(
        shape = CentralShapes.GroupSingle,
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isSelected) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Spacer(modifier = Modifier.size(18.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (chips.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chips.forEach { label ->
                        Box(
                            modifier =
                                Modifier.clip(CentralShapes.Chip)
                                    .background(
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                        } else {
                                            Color.White.copy(alpha = 0.08f)
                                        },
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color =
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else Color.White.copy(alpha = 0.72f),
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
private fun DesktopAutoQualityCard(
    isSelected: Boolean,
    chips: List<String>,
    isSpeedTesting: Boolean,
    onSelectAuto: () -> Unit,
    onRefreshSpeedTest: () -> Unit,
) {
    val containerColor =
        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        else MaterialTheme.colorScheme.surfaceContainerLowest
    val borderColor =
        if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Surface(
        shape = CentralShapes.GroupSingle,
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        onClick = onSelectAuto,
        enabled = !isSelected,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Spacer(modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = stringResource(Res.string.player_quality_auto),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                chips.forEach { chip ->
                    Box(
                        modifier =
                            Modifier.clip(CentralShapes.Chip)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            AnimatedVisibility(visible = isSelected) {
                Button(
                    onClick = onRefreshSpeedTest,
                    enabled = !isSpeedTesting,
                    colors =
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = CentralShapes.ItemCard,
                    modifier =
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                ) {
                    if (isSpeedTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Icon(
                            painter = painterResource(Res.drawable.ic_rotate_ccw),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(Res.string.player_quality_rerun_speed_test),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopResolutionQualityCard(
    tier: DesktopResolutionTier,
    isSelected: Boolean,
    selectedBitrateBps: Int,
    onSelectResolution: () -> Unit,
    onBitrateChanged: (Int) -> Unit,
) {
    val bitrates = tier.bitratesBps
    val currentIndex = bitrates.indexOf(selectedBitrateBps).coerceAtLeast(0)
    var previewIndex by remember(bitrates, currentIndex) { mutableIntStateOf(currentIndex) }
    val containerColor =
        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        else MaterialTheme.colorScheme.surfaceContainerLowest
    val borderColor =
        if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Surface(
        shape = CentralShapes.GroupSingle,
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        onClick = onSelectResolution,
        enabled = !isSelected,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Spacer(modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = tier.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                if (isSelected) {
                    Box(
                        modifier =
                            Modifier.clip(CentralShapes.Chip)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = DesktopVideoQualityOption.formatBitrate(bitrates[previewIndex]),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isSelected) {
                val sliderState =
                    remember(bitrates) {
                        SliderState(
                            value = previewIndex.toFloat(),
                            steps = (bitrates.size - 2).coerceAtLeast(0),
                            trackRange = 0f..(bitrates.size - 1).toFloat(),
                        )
                    }
                LaunchedEffect(previewIndex, sliderState) {
                    val target = previewIndex.toFloat()
                    if (sliderState.value != target) {
                        sliderState.value = target
                    }
                }

                Column(
                    modifier =
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                ) {
                    Slider(
                        state = sliderState,
                        onValueChange = { floatVal ->
                            val idx = floatVal.roundToInt().coerceIn(0, bitrates.size - 1)
                            previewIndex = idx
                            sliderState.value = idx.toFloat()
                        },
                        onValueChangeFinished = {
                            if (previewIndex != currentIndex) {
                                onBitrateChanged(bitrates[previewIndex])
                            }
                        },
                        track = { state -> SteppedSliderTrack(sliderState = state) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = DesktopVideoQualityOption.formatBitrate(bitrates.first()),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f),
                        )
                        Text(
                            text = DesktopVideoQualityOption.formatBitrate(bitrates.last()),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.65f),
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopCenteredOffsetSliderPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp).width(320.dp)) {
                DesktopCenteredOffsetSliderSection(
                    title = stringResource(Res.string.player_subtitle_sync),
                    valueMs = 350L,
                    formattedValue = "+0.35s",
                    minValueMs = -5000L,
                    maxValueMs = 5000L,
                    sliderSnapStepMs = 50L,
                    buttonStepMs = 100L,
                    minusStepLabel = stringResource(Res.string.player_subtitle_step_minus),
                    plusStepLabel = stringResource(Res.string.player_subtitle_step_plus),
                    resetLabel = stringResource(Res.string.player_subtitle_reset),
                    onValueChange = {},
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopPlaybackSpeedPickerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp).width(320.dp)) {
                DesktopPlaybackSpeedPicker(currentSpeed = 1.25f, onSpeedChange = {})
            }
        }
    }
}

@Preview
@Composable
private fun DesktopVideoQualitySelectionPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp).width(340.dp)) {
                DesktopVideoQualitySelectionContent(
                    selectedQualityKey = "1080p_10000000",
                    sourceWidth = 3840,
                    sourceHeight = 2160,
                    maxBitrateKbps = 0,
                    onSelectQuality = {},
                )
            }
        }
    }
}

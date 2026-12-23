package dev.jdtech.jellyfin.presentation.cast.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.LocalVolumeKeyEvents
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.player.cast.presentation.CastPlayerViewModel
import dev.jdtech.jellyfin.player.core.domain.models.PlayerChapter
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.presentation.cast.MiniPlayerThemeColors
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Audio track, subtitle track, and volume control bar for expanded Google Cast player.
 *
 * @param uiState Cast player UI state model.
 * @param volume Current volume level (0.0 to 1.0).
 * @param onVolumeChange Callback when volume slider is adjusted.
 * @param onClickAudio Callback when audio track button is tapped.
 * @param onClickSubtitle Callback when subtitle track button is tapped.
 * @param modifier Modifier applied to layout. Defaults to [Modifier].
 */
@Composable
fun CastTrackVolumeControls(
    uiState: CastPlayerViewModel.UiState,
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    onClickAudio: () -> Unit,
    onClickSubtitle: () -> Unit,
    modifier: Modifier = Modifier,
    onClickChapters: (() -> Unit)? = null,
    themeColors: MiniPlayerThemeColors? = null,
) {
    val chaptersInteractionSource = remember { MutableInteractionSource() }
    val audioInteractionSource = remember { MutableInteractionSource() }
    val subtitlesInteractionSource = remember { MutableInteractionSource() }

    val isChaptersPressed by chaptersInteractionSource.collectIsPressedAsState()
    val isAudioPressed by audioInteractionSource.collectIsPressedAsState()
    val isSubtitlePressed by subtitlesInteractionSource.collectIsPressedAsState()

    val chaptersCornerShape by
        animateDpAsState(
            targetValue = if (isChaptersPressed) 50.dp else 3.dp,
            animationSpec = tween(durationMillis = 200),
            label = "chaptersShapeAnimation",
        )

    val audioCornerShape by
        animateDpAsState(
            targetValue = if (isAudioPressed) 50.dp else 3.dp,
            animationSpec = tween(durationMillis = 200),
            label = "audioShapeAnimation",
        )

    val subtitleCornerShape by
        animateDpAsState(
            targetValue = if (isSubtitlePressed) 50.dp else 3.dp,
            animationSpec = tween(durationMillis = 200),
            label = "subtitleShapeAnimation",
        )

    val buttonColors =
        IconButtonDefaults.filledIconButtonColors(
            containerColor = themeColors?.accentColor ?: MaterialTheme.colorScheme.primary,
            contentColor = themeColors?.onAccentColor ?: MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor =
                (themeColors?.accentColor ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.15f),
            disabledContentColor =
                (themeColors?.colorScheme?.onSurface ?: MaterialTheme.colorScheme.onSurface).copy(
                    alpha = 0.38f,
                ),
        )

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacings.large),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledIconButton(
                onClick = { onClickChapters?.invoke() },
                enabled = uiState.currentChapters.isNotEmpty() && onClickChapters != null,
                shape =
                    RoundedCornerShape(
                        topStart = 50.dp,
                        bottomStart = 50.dp,
                        topEnd = chaptersCornerShape,
                        bottomEnd = chaptersCornerShape,
                    ),
                interactionSource = chaptersInteractionSource,
                colors = buttonColors,
                modifier = Modifier.width(40.dp).height(40.dp),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_chapters),
                    contentDescription = stringResource(CoreR.string.chapters),
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(2.5.dp))

            FilledIconButton(
                onClick = onClickAudio,
                enabled = uiState.audioTracks.isNotEmpty(),
                shape =
                    RoundedCornerShape(
                        topStart = audioCornerShape,
                        bottomStart = audioCornerShape,
                        topEnd = audioCornerShape,
                        bottomEnd = audioCornerShape,
                    ),
                interactionSource = audioInteractionSource,
                colors = buttonColors,
                modifier = Modifier.width(40.dp).height(40.dp),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_audio),
                    contentDescription = stringResource(CoreR.string.audio),
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(2.5.dp))

            FilledIconButton(
                onClick = onClickSubtitle,
                enabled = uiState.subtitleTracks.isNotEmpty(),
                shape =
                    RoundedCornerShape(
                        topStart = subtitleCornerShape,
                        bottomStart = subtitleCornerShape,
                        topEnd = 50.dp,
                        bottomEnd = 50.dp,
                    ),
                interactionSource = subtitlesInteractionSource,
                colors = buttonColors,
                modifier = Modifier.width(40.dp).height(40.dp),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_closed_caption),
                    contentDescription = stringResource(CoreR.string.subtitle),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(MaterialTheme.spacings.medium))

        val isVolumeEnabled =
            uiState.isGoogleCast ||
                (uiState.fileLoaded &&
                    (uiState.supportedRemoteCommands.isEmpty() ||
                        FindroidRemoteCommand.SET_VOLUME in uiState.supportedRemoteCommands))

        VolumeSlider(
            volume = volume,
            onValueChange = onVolumeChange,
            modifier = Modifier.weight(1.5f),
            enabled = isVolumeEnabled,
            isMuted = uiState.playerState.isMuted,
            themeColors = themeColors,
        )
    }
}

private object VolumeSliderDefaults {
    val TrackHeight: Dp = 40.dp
    val InsetIconSize: Dp = 24.dp
    val InsetIconDpSize: DpSize = DpSize(InsetIconSize, InsetIconSize)
    val IconPadding: Dp = 10.dp
    val ThumbTrackGapSize: Dp = 6.dp
}

/**
 * Custom volume slider with inset icon and haptic feedback.
 *
 * @param volume Current volume fraction from 0.0 to 1.0.
 * @param onValueChange Callback when volume value changes.
 * @param modifier Modifier applied to slider. Defaults to [Modifier].
 * @param isMuted Whether audio is currently muted. Defaults to false.
 */
@Composable
fun VolumeSlider(
    volume: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isMuted: Boolean = false,
    themeColors: MiniPlayerThemeColors? = null,
) {
    val safeVolume = remember(volume) { if (volume.isFinite()) volume.coerceIn(0f, 1f) else 0f }
    var localVolume by remember { mutableFloatStateOf(safeVolume) }
    val sliderInteractionSource = remember { MutableInteractionSource() }
    val isPressed by sliderInteractionSource.collectIsPressedAsState()
    val isDragged by sliderInteractionSource.collectIsDraggedAsState()
    val hapticFeedback = LocalHapticFeedback.current
    val volumeKeyEvents = LocalVolumeKeyEvents.current

    LaunchedEffect(safeVolume) {
        if (!isPressed && !isDragged) {
            localVolume = safeVolume
        }
    }

    LaunchedEffect(volumeKeyEvents, enabled) {
        volumeKeyEvents.collect { event ->
            if (!enabled) return@collect
            val isUp = event.isUp
            val step = 0.05f
            val currentBase = localVolume
            val newLevel =
                if (isUp) {
                    val next = (floor((currentBase + 0.001f) / step) * step) + step
                    next.coerceIn(0f, 1f)
                } else {
                    val next = (ceil((currentBase - 0.001f) / step) * step) - step
                    next.coerceIn(0f, 1f)
                }
            val cleanLevel = (newLevel * 100f).roundToInt() / 100f
            localVolume = cleanLevel
            onValueChange(cleanLevel)
            if (cleanLevel == 0f || cleanLevel == 1f) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    val iconRes =
        when {
            isMuted || localVolume <= 0f -> CoreR.drawable.ic_volume_0
            localVolume < 0.33f -> CoreR.drawable.ic_volume_33
            localVolume < 0.66f -> CoreR.drawable.ic_volume_66
            else -> CoreR.drawable.ic_volume_100
        }
    val currentIcon = painterResource(iconRes)

    val sliderAccent = themeColors?.accentColor ?: MaterialTheme.colorScheme.primary
    val inactiveTrack =
        themeColors?.subtleContainerColor ?: MaterialTheme.colorScheme.surfaceVariant
    val colors =
        SliderDefaults.colors(
            activeTrackColor = sliderAccent,
            inactiveTrackColor = inactiveTrack,
            thumbColor = sliderAccent,
            disabledActiveTrackColor = sliderAccent.copy(alpha = 0.25f),
            disabledInactiveTrackColor = inactiveTrack.copy(alpha = 0.45f),
            disabledThumbColor = sliderAccent.copy(alpha = 0.38f),
        )

    val volumeContentDescription = stringResource(CoreR.string.audio)
    val sliderState = remember { SliderState(value = localVolume, trackRange = 0f..1f) }
    LaunchedEffect(localVolume) {
        if (sliderState.value != localVolume) {
            sliderState.value = localVolume
        }
    }

    Slider(
        state = sliderState,
        onValueChange = {
            localVolume = it.coerceIn(0f, 1f)
            sliderState.value = localVolume
        },
        enabled = enabled,
        onValueChangeFinished = {
            val clamped = localVolume.coerceIn(0f, 1f)
            onValueChange(clamped)
            if (clamped == 0f || clamped == 1f) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        },
        interactionSource = sliderInteractionSource,
        modifier = modifier.semantics { contentDescription = volumeContentDescription },
        colors = colors,
        track = { sliderState ->
            val iconSize = VolumeSliderDefaults.InsetIconDpSize
            val activeIconColor =
                (themeColors?.playButtonContentColor ?: MaterialTheme.colorScheme.onPrimary).let {
                    if (enabled) it else it.copy(alpha = 0.38f)
                }
            val inactiveIconColor =
                MaterialTheme.colorScheme.onSurfaceVariant.let {
                    if (enabled) it else it.copy(alpha = 0.38f)
                }

            SliderDefaults.Track(
                sliderState = sliderState,
                modifier =
                    Modifier.height(VolumeSliderDefaults.TrackHeight).drawWithContent {
                        drawContent()
                        val yOffset = size.height / 2 - iconSize.toSize().height / 2
                        val fraction = sliderState.value.coerceIn(0f, 1f)
                        val thumbGapPx = VolumeSliderDefaults.ThumbTrackGapSize.toPx()
                        val activeTrackEnd = size.width * fraction - thumbGapPx
                        val inactiveTrackStart = activeTrackEnd + thumbGapPx * 2
                        val inactiveTrackWidth = size.width - inactiveTrackStart

                        drawVolumeIcon(
                            icon = currentIcon,
                            iconSize = iconSize,
                            iconPadding = VolumeSliderDefaults.IconPadding,
                            yOffset = yOffset,
                            activeTrackWidth = activeTrackEnd,
                            inactiveTrackStart = inactiveTrackStart,
                            inactiveTrackWidth = inactiveTrackWidth,
                            activeIconColor = activeIconColor,
                            inactiveIconColor = inactiveIconColor,
                        )
                    },
                colors = colors,
                enabled = enabled,
                thumbTrackGapSize = VolumeSliderDefaults.ThumbTrackGapSize,
                drawStopIndicator = null,
            )
        },
    )
}

private fun DrawScope.drawVolumeIcon(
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
    val minSpaceForIcon = iconSizePx.width + iconPaddingPx * 2

    if (activeTrackWidth >= minSpaceForIcon) {
        translate(iconPaddingPx, yOffset) {
            with(icon) { draw(iconSizePx, colorFilter = ColorFilter.tint(activeIconColor)) }
        }
    } else if (inactiveTrackWidth >= minSpaceForIcon) {
        translate(inactiveTrackStart + iconPaddingPx, yOffset) {
            with(icon) { draw(iconSizePx, colorFilter = ColorFilter.tint(inactiveIconColor)) }
        }
    }
}

@Preview
@Composable
private fun CastTrackVolumeControlsPreview() {
    FindroidTheme {
        CastTrackVolumeControls(
            uiState = mockUiStateEpisode(),
            volume = 0.5f,
            onVolumeChange = {},
            onClickAudio = {},
            onClickSubtitle = {},
            onClickChapters = {},
        )
    }
}

@Preview
@Composable
private fun CastTrackVolumeControlsNoChaptersPreview() {
    FindroidTheme {
        CastTrackVolumeControls(
            uiState = mockUiStateEpisode().copy(currentChapters = emptyList()),
            volume = 0.5f,
            onVolumeChange = {},
            onClickAudio = {},
            onClickSubtitle = {},
            onClickChapters = null,
        )
    }
}

@Preview
@Composable
private fun CastTrackVolumeControlsIdleJellyfinPreview() {
    FindroidTheme {
        CastTrackVolumeControls(
            uiState =
                mockUiStateEpisode()
                    .copy(
                        connectedDevice =
                            dev.jdtech.jellyfin.player.cast.models.Device(
                                id = "jf:s1",
                                name = "Shield TV",
                                source =
                                    dev.jdtech.jellyfin.player.cast.models.DeviceSource
                                        .JELLYFIN_SESSION,
                            ),
                        fileLoaded = false,
                        currentChapters = emptyList(),
                        audioTracks = emptyList(),
                        subtitleTracks = emptyList(),
                    ),
            volume = 0.6f,
            onVolumeChange = {},
            onClickAudio = {},
            onClickSubtitle = {},
            onClickChapters = null,
        )
    }
}

private fun mockUiStateEpisode() =
    CastPlayerViewModel.UiState(
        currentItemTitle =
            CastPlayerViewModel.CurrentItemTitle(
                seriesName = "Series Name",
                episodeInfo = "S01E01",
                title = "Episode Title",
            ),
        currentItemPoster = null,
        isMovie = false,
        defaultAspectRatio = 16f / 9f,
        trickplayAspectRatio = null,
        currentSegment = null,
        currentSkipButtonStringRes = 0,
        currentTrickplay = null,
        currentChapters = listOf(PlayerChapter(0L, "Intro"), PlayerChapter(60000L, "Story")),
        fileLoaded = true,
        audioTracks =
            listOf(
                Track(
                    0,
                    "English (AAC)",
                    "eng",
                    codec = "aac",
                    selected = true,
                    supported = true,
                ),
            ),
        subtitleTracks =
            listOf(
                Track(
                    1,
                    "English (SRT)",
                    "eng",
                    codec = "srt",
                    selected = false,
                    supported = true,
                ),
            ),
    )

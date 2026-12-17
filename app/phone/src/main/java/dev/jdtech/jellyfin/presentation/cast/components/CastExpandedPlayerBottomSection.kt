package dev.jdtech.jellyfin.presentation.cast.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.models.FindroidSegment
import dev.jdtech.jellyfin.player.cast.models.CastPlaybackStatus
import dev.jdtech.jellyfin.player.cast.presentation.CastPlayerViewModel
import dev.jdtech.jellyfin.presentation.cast.MiniPlayerThemeColors
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme

/**
 * Bottom control section of expanded Google Cast player.
 *
 * @param uiState Cast player UI state model.
 * @param isScrubbing Whether seeker bar is being dragged.
 * @param scrubPosition Current scrub drag position in ms.
 * @param onScrubStart Callback when scrub drag starts.
 * @param onScrubStop Callback when scrub drag stops.
 * @param onPlay Callback to resume playback.
 * @param onPause Callback to pause playback.
 * @param onPlayPreviousItem Callback to play previous item.
 * @param onPlayNextItem Callback to play next item.
 * @param onSkipSegment Callback to skip segment.
 * @param onVolumeChange Callback when volume slider moves.
 * @param onClickAudio Callback when audio track button is tapped.
 * @param onClickSubtitle Callback when subtitle track button is tapped.
 * @param modifier Modifier applied to column layout. Defaults to [Modifier].
 * @param onOpenChapters Optional callback to open chapter selector. Defaults to `null`.
 */
@Composable
fun CastExpandedPlayerBottomSection(
    uiState: CastPlayerViewModel.UiState,
    isScrubbing: Boolean,
    scrubPosition: Float,
    onScrubStart: (Float) -> Unit,
    onScrubStop: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onPlayPreviousItem: () -> Unit,
    onPlayNextItem: () -> Unit,
    onSkipSegment: (FindroidSegment) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onClickAudio: () -> Unit,
    onClickSubtitle: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenChapters: (() -> Unit)? = null,
    themeColors: MiniPlayerThemeColors? = null,
    isLandscapePhone: Boolean = false,
) {
    val playerState = uiState.playerState
    val segment = uiState.currentSegment
    val chapters = uiState.currentChapters

    val currentProgress = if (isScrubbing) scrubPosition else playerState.currentPosition.toFloat()
    val duration = playerState.duration.toFloat()
    val volume = playerState.volume

    val isItemLoaded =
        remember(
            uiState.fileLoaded,
            uiState.currentItemTitle.title,
            playerState.duration,
            playerState.status,
        ) {
            uiState.fileLoaded ||
                uiState.currentItemTitle.title.isNotBlank() ||
                playerState.duration > 0L ||
                playerState.status != CastPlaybackStatus.IDLE
        }

    val titleSpacer = if (isLandscapePhone) 10.dp else 24.dp
    val timelineSpacer = if (isLandscapePhone) 8.dp else 16.dp
    val playbackSpacer = if (isLandscapePhone) 10.dp else 24.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CastExpandedPlayerTitleAndTimeline(
            uiState = uiState,
            isScrubbing = isScrubbing,
            scrubPosition = scrubPosition,
            onScrubStart = onScrubStart,
            onScrubStop = onScrubStop,
            themeColors = themeColors,
            isLandscapePhone = isLandscapePhone,
        )

        Spacer(modifier = Modifier.height(timelineSpacer))

        CastExpandedPlayerControlsDeck(
            uiState = uiState,
            onPlay = onPlay,
            onPause = onPause,
            onPlayPreviousItem = onPlayPreviousItem,
            onPlayNextItem = onPlayNextItem,
            onSkipSegment = onSkipSegment,
            onVolumeChange = onVolumeChange,
            onClickAudio = onClickAudio,
            onClickSubtitle = onClickSubtitle,
            onOpenChapters = onOpenChapters,
            themeColors = themeColors,
            isLandscapePhone = isLandscapePhone,
        )
    }
}

/** Title block and interactive scrubbing timeline shared in Player mode. */
@Composable
fun CastExpandedPlayerTitleAndTimeline(
    uiState: CastPlayerViewModel.UiState,
    isScrubbing: Boolean,
    scrubPosition: Float,
    onScrubStart: (Float) -> Unit,
    onScrubStop: () -> Unit,
    modifier: Modifier = Modifier,
    themeColors: MiniPlayerThemeColors? = null,
    isLandscapePhone: Boolean = false,
) {
    val playerState = uiState.playerState
    val segment = uiState.currentSegment
    val chapters = uiState.currentChapters
    val currentProgress = if (isScrubbing) scrubPosition else playerState.currentPosition.toFloat()
    val duration = playerState.duration.toFloat()
    val isItemLoaded =
        remember(
            uiState.fileLoaded,
            uiState.currentItemTitle.title,
            playerState.duration,
            playerState.status,
        ) {
            uiState.fileLoaded ||
                uiState.currentItemTitle.title.isNotBlank() ||
                playerState.duration > 0L ||
                playerState.status != CastPlaybackStatus.IDLE
        }
    val titleSpacer = if (isLandscapePhone) 10.dp else 24.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (isLandscapePhone) {
            Spacer(modifier = Modifier.height(4.dp))
        }

        CastPlayerTitles(uiState = uiState, isLandscapePhone = isLandscapePhone)

        Spacer(modifier = Modifier.height(titleSpacer))

        CastScrubbingTimeline(
            playerStatus = playerState.status,
            currentProgress = currentProgress,
            duration = duration,
            chapters = chapters,
            onScrubStart = onScrubStart,
            onScrubStop = onScrubStop,
            segments =
                uiState.segments.ifEmpty { if (segment != null) listOf(segment) else emptyList() },
            isItemLoaded = isItemLoaded,
            enabled = isItemLoaded && duration > 0f && playerState.canSeek,
            themeColors = themeColors,
        )
    }
}

/**
 * Unified transport buttons (Previous, Play/Pause, Next/Skip) and track/volume row shared between
 * Player and Remote views so playback controls stay consistent across modes.
 */
@Composable
fun CastExpandedPlayerControlsDeck(
    uiState: CastPlayerViewModel.UiState,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onPlayPreviousItem: () -> Unit,
    onPlayNextItem: () -> Unit,
    onSkipSegment: (FindroidSegment) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onClickAudio: () -> Unit,
    onClickSubtitle: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenChapters: (() -> Unit)? = null,
    themeColors: MiniPlayerThemeColors? = null,
    isLandscapePhone: Boolean = false,
) {
    val playerState = uiState.playerState
    val segment = uiState.currentSegment
    val isPlaying =
        remember(playerState.status) { playerState.status == CastPlaybackStatus.PLAYING }
    val playbackSpacer = if (isLandscapePhone) 10.dp else 24.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlaybackButtons(
            uiState = uiState,
            isPlaying = isPlaying,
            onPlay = onPlay,
            onPause = onPause,
            onSeekBack = onPlayPreviousItem,
            onSeekForward = onPlayNextItem,
            onSkipSegment = { if (segment != null) onSkipSegment(segment) },
            themeColors = themeColors,
        )

        Spacer(modifier = Modifier.height(playbackSpacer))

        CastTrackVolumeControls(
            uiState = uiState,
            volume = playerState.volume,
            onVolumeChange = onVolumeChange,
            onClickAudio = onClickAudio,
            onClickSubtitle = onClickSubtitle,
            onClickChapters = onOpenChapters,
            themeColors = themeColors,
        )
    }
}

@Composable
private fun CastPlayerTitles(
    uiState: CastPlayerViewModel.UiState,
    isLandscapePhone: Boolean = false,
) {
    val titleInfo = uiState.currentItemTitle

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (titleInfo.seriesName != null) {
            if (!isLandscapePhone) {
                Text(
                    text = titleInfo.seriesName!!,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = titleInfo.episodeInfo ?: "",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = titleInfo.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = titleInfo.seriesName!!,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = titleInfo.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = if (isLandscapePhone) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CastExpandedPlayerBottomSectionPreview() {
    FindroidTheme {
        CastExpandedPlayerBottomSection(
            uiState = CastPlayerViewModel.UiState(),
            isScrubbing = false,
            scrubPosition = 0f,
            onScrubStart = {},
            onScrubStop = {},
            onPlay = {},
            onPause = {},
            onPlayPreviousItem = {},
            onPlayNextItem = {},
            onSkipSegment = {},
            onVolumeChange = {},
            onClickAudio = {},
            onClickSubtitle = {},
        )
    }
}

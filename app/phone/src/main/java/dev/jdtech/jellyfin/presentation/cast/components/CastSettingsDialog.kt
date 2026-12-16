package dev.jdtech.jellyfin.presentation.cast.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.player.cast.models.Device
import dev.jdtech.jellyfin.player.cast.models.DeviceSource
import dev.jdtech.jellyfin.player.cast.presentation.CastPlayerViewModel
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.domain.models.AudioStreamInfo
import dev.jdtech.jellyfin.player.core.domain.models.MediaContentInfo
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackSessionInfo
import dev.jdtech.jellyfin.player.core.domain.models.TranscodePlaybackInfo
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import dev.jdtech.jellyfin.player.core.domain.models.VideoStreamInfo
import dev.jdtech.jellyfin.presentation.player.components.PlaybackInfoView
import dev.jdtech.jellyfin.presentation.player.components.PlayerNavigationItem
import dev.jdtech.jellyfin.presentation.player.components.VideoQualityList
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class CastSettingsPage {
    ROOT,
    QUALITY,
    PLAYBACK_INFO,
}

/**
 * Overlay sheet inside the expanded Cast player presenting Chromecast video quality selection,
 * remote playback telemetry, and explicit Stop Playback control.
 */
@Composable
fun CastSettingsDialog(
    visible: Boolean,
    uiState: CastPlayerViewModel.UiState,
    onQualitySelected: (VideoQualityOption) -> Unit,
    onRefreshSpeedTest: () -> Unit,
    onStopPlayback: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CastSettingsDialogContent(
        visible = visible,
        uiState = uiState,
        onQualitySelected = onQualitySelected,
        onRefreshSpeedTest = onRefreshSpeedTest,
        onStopPlayback = onStopPlayback,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

@Composable
private fun CastSettingsDialogContent(
    visible: Boolean,
    uiState: CastPlayerViewModel.UiState,
    onQualitySelected: (VideoQualityOption) -> Unit,
    onRefreshSpeedTest: () -> Unit,
    onStopPlayback: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialPage: CastSettingsPage = CastSettingsPage.ROOT,
) {
    var currentPage by remember { mutableStateOf(initialPage) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(targetValue = offsetY, label = "castSettingsOffset")

    LaunchedEffect(visible) {
        if (visible) {
            offsetY = 0f
            currentPage = initialPage
        }
    }

    BackHandler(enabled = visible) {
        if (currentPage != CastSettingsPage.ROOT) {
            currentPage = CastSettingsPage.ROOT
        } else {
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it }),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = true)
                        var isDragging = false
                        var dragY = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (change.isConsumed) break

                            if (change.changedToUp()) {
                                if (!isDragging || offsetY > 150f) {
                                    onDismiss()
                                }
                                offsetY = 0f
                                break
                            }

                            val deltaY = change.position.y - change.previousPosition.y
                            val deltaX = change.position.x - change.previousPosition.x
                            dragY += deltaY
                            if (
                                !isDragging &&
                                    (abs(dragY) > viewConfiguration.touchSlop ||
                                        abs(deltaX) > viewConfiguration.touchSlop)
                            ) {
                                isDragging = true
                            }

                            if (isDragging) {
                                offsetY = dragY.coerceAtLeast(0f)
                            }
                            change.consume()
                        }
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val configuration = LocalConfiguration.current
            val density = LocalDensity.current
            val windowInfo = LocalWindowInfo.current
            val containerHeightDp = with(density) { windowInfo.containerSize.height.toDp() }
            val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val screenMaxHeight =
                if (isLandscape) containerHeightDp * 0.85f else containerHeightDp * 0.68f

            Surface(
                modifier =
                    modifier
                        .padding(MaterialTheme.spacings.small)
                        .widthIn(max = 500.dp)
                        .fillMaxWidth()
                        .heightIn(max = screenMaxHeight)
                        .wrapContentHeight()
                        .statusBarsPadding()
                        .offset { IntOffset(0, animatedOffset.roundToInt()) }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = MaterialTheme.shapes.large,
                tonalElevation = 8.dp,
            ) {
                Column(
                    modifier =
                        Modifier.padding(
                                start = MaterialTheme.spacings.medium,
                                end = MaterialTheme.spacings.medium,
                                top = MaterialTheme.spacings.medium,
                                bottom = MaterialTheme.spacings.small,
                            )
                            .wrapContentHeight(),
                ) {
                    Column(
                        modifier =
                            Modifier.fillMaxWidth().pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        offsetY = (offsetY + dragAmount).coerceAtLeast(0f)
                                    },
                                    onDragEnd = {
                                        if (offsetY > 150f) {
                                            onDismiss()
                                        }
                                        offsetY = 0f
                                    },
                                    onDragCancel = { offsetY = 0f },
                                )
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier =
                                Modifier.width(32.dp)
                                    .height(4.dp)
                                    .background(
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.4f,
                                        ),
                                        CircleShape,
                                    ),
                        )

                        Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))

                        val titleRes =
                            when (currentPage) {
                                CastSettingsPage.ROOT -> CoreR.string.cast_settings
                                CastSettingsPage.QUALITY -> PlayerR.string.video_quality
                                CastSettingsPage.PLAYBACK_INFO -> PlayerR.string.playback_info
                            }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (currentPage != CastSettingsPage.ROOT) {
                                Box(
                                    modifier =
                                        Modifier.size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable(
                                                interactionSource =
                                                    remember { MutableInteractionSource() },
                                                indication = ripple(bounded = true, radius = 18.dp),
                                                onClick = { currentPage = CastSettingsPage.ROOT },
                                            ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(CoreR.drawable.ic_arrow_left),
                                        contentDescription =
                                            stringResource(CoreR.string.remote_back),
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Text(
                                text = stringResource(titleRes),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = currentPage,
                        transitionSpec = {
                            fadeIn(tween(180))
                                .togetherWith(fadeOut(tween(120)))
                                .using(
                                    SizeTransform(
                                        clip = false,
                                        sizeAnimationSpec = { _, _ ->
                                            tween(
                                                durationMillis = 250,
                                                easing = FastOutSlowInEasing,
                                            )
                                        },
                                    ),
                                )
                        },
                        label = "CastSettingsPageTransition",
                    ) { page ->
                        when (page) {
                            CastSettingsPage.ROOT -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(bottom = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (uiState.isGoogleCast) {
                                        item {
                                            PlayerNavigationItem(
                                                title =
                                                    stringResource(PlayerR.string.video_quality),
                                                subtitle = uiState.selectedQuality.label,
                                                iconRes = PlayerR.drawable.ic_video_quality,
                                                onClick = {
                                                    currentPage = CastSettingsPage.QUALITY
                                                },
                                            )
                                        }
                                    }

                                    if (
                                        uiState.displayExtraInfo && uiState.playbackInfoData != null
                                    ) {
                                        item {
                                            PlayerNavigationItem(
                                                title =
                                                    stringResource(PlayerR.string.playback_info),
                                                iconRes = CoreR.drawable.ic_chart_line,
                                                onClick = {
                                                    currentPage = CastSettingsPage.PLAYBACK_INFO
                                                },
                                            )
                                        }
                                    }

                                    if (uiState.fileLoaded) {
                                        item {
                                            PlayerNavigationItem(
                                                title =
                                                    stringResource(CoreR.string.cast_stop_playback),
                                                iconRes = CoreR.drawable.ic_stop,
                                                showChevron = false,
                                                onClick = {
                                                    onStopPlayback()
                                                    onDismiss()
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            CastSettingsPage.QUALITY -> {
                                val availableTiers =
                                    remember(
                                        uiState.sourceVideoWidth,
                                        uiState.sourceVideoHeight,
                                        uiState.deviceMaxWidth,
                                        uiState.deviceMaxHeight,
                                        uiState.deviceMaxBitrateBps,
                                    ) {
                                        VideoQualityOption.getAvailableResolutions(
                                            sourceWidth = uiState.sourceVideoWidth,
                                            sourceHeight = uiState.sourceVideoHeight,
                                            maxDeviceWidth = uiState.deviceMaxWidth,
                                            maxDeviceHeight = uiState.deviceMaxHeight,
                                            maxDeviceBitrateBps = uiState.deviceMaxBitrateBps,
                                        )
                                    }
                                val autoChips =
                                    remember(
                                        uiState.displayExtraInfo,
                                        uiState.selectedQuality,
                                        uiState.autoResolvedQualityLabel,
                                    ) {
                                        if (
                                            uiState.displayExtraInfo &&
                                                uiState.selectedQuality.isAuto &&
                                                !uiState.autoResolvedQualityLabel.isNullOrBlank()
                                        ) {
                                            listOf(uiState.autoResolvedQualityLabel!!)
                                        } else {
                                            emptyList()
                                        }
                                    }

                                VideoQualityList(
                                    selectedQuality = uiState.selectedQuality,
                                    availableTiers = availableTiers,
                                    autoChips = autoChips,
                                    isSpeedTesting = uiState.isSpeedTesting,
                                    onQualitySelected = onQualitySelected,
                                    onRefreshSpeedTest = onRefreshSpeedTest,
                                    contentPadding = PaddingValues(bottom = 4.dp),
                                )
                            }

                            CastSettingsPage.PLAYBACK_INFO -> {
                                val infoData = uiState.playbackInfoData
                                if (infoData != null) {
                                    PlaybackInfoView(
                                        infoData = infoData,
                                        contentPadding = PaddingValues(bottom = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun mockPlaybackInfo(): PlaybackInfoData =
    PlaybackInfoData(
        playback =
            PlaybackSessionInfo(
                playerBackend = "Google Cast",
                streamType = "HLS",
                playerResolution = "1920x1080",
                videoResolution = "1920x1080",
            ),
        transcode =
            TranscodePlaybackInfo(
                videoCodec = "H264",
                audioCodec = "AAC",
                resolution = "1920x1080",
                bitrate = "8.0 Mbps",
                reasons = listOf("VideoCodecNotSupported"),
            ),
        media =
            MediaContentInfo(
                container = "mkv",
                sizeText = "4.2 GB",
                bitrateText = "15.4 Mbps",
                video = VideoStreamInfo(codec = "HEVC", profile = "Main 10"),
                audio = AudioStreamInfo(codec = "EAC3", channels = "6 Ch", sampleRate = "48000 Hz"),
            ),
    )

@Preview(name = "Cast Settings - Chromecast Root", heightDp = 420)
@Composable
private fun CastSettingsDialogChromecastRootPreview() {
    FindroidTheme(darkTheme = true) {
        CastSettingsDialogContent(
            visible = true,
            uiState =
                CastPlayerViewModel.UiState(
                    connectedDevice =
                        Device(
                            id = "cast1",
                            name = "Living Room Chromecast",
                            source = DeviceSource.GOOGLE_CAST,
                            supportsH265 = false,
                        ),
                    fileLoaded = true,
                    displayExtraInfo = true,
                    selectedQuality = VideoQualityOption.AUTO,
                    playbackInfoData = mockPlaybackInfo(),
                ),
            onQualitySelected = {},
            onRefreshSpeedTest = {},
            onStopPlayback = {},
            onDismiss = {},
            initialPage = CastSettingsPage.ROOT,
        )
    }
}

@Preview(name = "Cast Settings - Jellyfin Session Root", heightDp = 360)
@Composable
private fun CastSettingsDialogJellyfinRootPreview() {
    FindroidTheme(darkTheme = true) {
        CastSettingsDialogContent(
            visible = true,
            uiState =
                CastPlayerViewModel.UiState(
                    connectedDevice =
                        Device(
                            id = "jf:s1",
                            name = "Shield TV",
                            source = DeviceSource.JELLYFIN_SESSION,
                        ),
                    fileLoaded = true,
                    displayExtraInfo = true,
                    playbackInfoData = mockPlaybackInfo(),
                ),
            onQualitySelected = {},
            onRefreshSpeedTest = {},
            onStopPlayback = {},
            onDismiss = {},
            initialPage = CastSettingsPage.ROOT,
        )
    }
}

@Preview(name = "Cast Settings - Quality Page", heightDp = 520)
@Composable
private fun CastSettingsDialogQualityPreview() {
    FindroidTheme(darkTheme = true) {
        CastSettingsDialogContent(
            visible = true,
            uiState =
                CastPlayerViewModel.UiState(
                    connectedDevice =
                        Device(
                            id = "cast1",
                            name = "Living Room Chromecast",
                            source = DeviceSource.GOOGLE_CAST,
                            supportsH265 = false,
                        ),
                    fileLoaded = true,
                    displayExtraInfo = true,
                    selectedQuality = VideoQualityOption.AUTO,
                    autoResolvedQualityLabel = "1080p",
                    sourceVideoWidth = 3840,
                    sourceVideoHeight = 2160,
                ),
            onQualitySelected = {},
            onRefreshSpeedTest = {},
            onStopPlayback = {},
            onDismiss = {},
            initialPage = CastSettingsPage.QUALITY,
        )
    }
}

@Preview(name = "Cast Settings - Playback Info Page", heightDp = 540)
@Composable
private fun CastSettingsDialogPlaybackInfoPreview() {
    FindroidTheme(darkTheme = true) {
        CastSettingsDialogContent(
            visible = true,
            uiState =
                CastPlayerViewModel.UiState(
                    connectedDevice =
                        Device(
                            id = "cast1",
                            name = "Living Room Chromecast",
                            source = DeviceSource.GOOGLE_CAST,
                        ),
                    fileLoaded = true,
                    displayExtraInfo = true,
                    playbackInfoData = mockPlaybackInfo(),
                ),
            onQualitySelected = {},
            onRefreshSpeedTest = {},
            onStopPlayback = {},
            onDismiss = {},
            initialPage = CastSettingsPage.PLAYBACK_INFO,
        )
    }
}

package dev.jdtech.jellyfin.presentation.cast

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.window.core.layout.WindowSizeClass
import dev.jdtech.jellyfin.core.presentation.dummy.dummyEpisode
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.models.FindroidSegment
import dev.jdtech.jellyfin.player.cast.models.Device
import dev.jdtech.jellyfin.player.cast.models.DeviceSource
import dev.jdtech.jellyfin.player.cast.presentation.CastPlayerViewModel
import dev.jdtech.jellyfin.player.core.R as PlayerCoreR
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import dev.jdtech.jellyfin.presentation.cast.components.CastChaptersDialog
import dev.jdtech.jellyfin.presentation.cast.components.CastExpandedPlayerControlsDeck
import dev.jdtech.jellyfin.presentation.cast.components.CastExpandedPlayerHeader
import dev.jdtech.jellyfin.presentation.cast.components.CastExpandedPlayerTitleAndTimeline
import dev.jdtech.jellyfin.presentation.cast.components.CastRemoteControlView
import dev.jdtech.jellyfin.presentation.cast.components.CastSettingsDialog
import dev.jdtech.jellyfin.presentation.cast.components.CastTrackSelectionDialog
import dev.jdtech.jellyfin.presentation.cast.components.PlayerTopSection
import dev.jdtech.jellyfin.presentation.cast.components.RemoteDpadControl
import dev.jdtech.jellyfin.presentation.cast.components.RemoteNavigationBar
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding
import kotlinx.coroutines.flow.distinctUntilChanged
import org.koin.compose.viewmodel.koinViewModel

/**
 * Main Composable for the expanded Google Cast player sheet/panel.
 *
 * @param onDeviceClick Callback when the connected device button is clicked.
 * @param onClose Callback when the expanded player is closed.
 * @param modifier Modifier applied to the outer layout. Defaults to [Modifier].
 * @param onDismissStarted Callback when bottom sheet dismiss animation starts.
 * @param onDismissCanceled Callback when bottom sheet dismiss animation is canceled.
 * @param viewModel ViewModel backing the Cast player state. Defaults to koinViewModel().
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CastExpandedPlayer(
    onDeviceClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissStarted: () -> Unit = {},
    onDismissCanceled: () -> Unit = {},
    viewModel: CastPlayerViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()
    val isExpandedScreen =
        remember(windowAdaptiveInfo) {
            windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
                WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
            )
        }

    val actions =
        remember(viewModel, onDeviceClick, onClose) {
            CastPlayerActions(
                onPlay = { viewModel.play() },
                onPause = { viewModel.pause() },
                onSeek = { viewModel.seekTo(it) },
                onPlayPreviousItem = { viewModel.rewindOrPlayPreviousItem() },
                onPlayNextItem = { viewModel.playNextItem() },
                onSkipSegment = { viewModel.skipSegment(it) },
                onVolumeChange = { viewModel.setVolume(it) },
                onAudioTrackSelected = { viewModel.onAudioTrackSelected(it) },
                onSubtitleTrackSelected = { viewModel.onSubtitleTrackSelected(it) },
                onDeviceClick = onDeviceClick,
                onClose = onClose,
                onSetVideoQuality = { viewModel.setVideoQuality(it) },
                onRefreshAutoQuality = { viewModel.refreshAutoQuality() },
                onSendRemoteCommand = { viewModel.sendRemoteCommand(it) },
                onStopPlayback = { viewModel.stopPlayback() },
                onDisconnect = { viewModel.disconnect() },
            )
        }

    if (!isExpandedScreen) {
        val currentOnDismissStarted by rememberUpdatedState(onDismissStarted)
        val currentOnDismissCanceled by rememberUpdatedState(onDismissCanceled)

        val sheetState =
            rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                confirmValueChange = { targetValue ->
                    if (targetValue == SheetValue.Hidden) {
                        currentOnDismissStarted()
                    } else if (targetValue == SheetValue.Expanded) {
                        currentOnDismissCanceled()
                    }
                    true
                },
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            )

        LaunchedEffect(sheetState) {
            snapshotFlow { sheetState.targetValue }
                .distinctUntilChanged()
                .collect { targetValue ->
                    if (targetValue == SheetValue.Hidden) {
                        currentOnDismissStarted()
                    } else if (targetValue == SheetValue.Expanded) {
                        currentOnDismissCanceled()
                    }
                }
        }

        val themeColors = rememberMiniPlayerThemeColors(uiState.currentItemPoster?.blurHash)

        ModalBottomSheet(
            onDismissRequest = onClose,
            modifier = modifier,
            sheetState = sheetState,
            dragHandle = null,
            containerColor = themeColors.containerColor,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            shape = RectangleShape,
            sheetMaxWidth = Dp.Unspecified,
        ) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(300)),
                exit = fadeOut(tween(300)),
            ) {
                CastExpandedPlayerLayout(
                    isExpandedScreen = false,
                    uiState = uiState,
                    actions = actions,
                    themeColors = themeColors,
                )
            }
        }
    } else {
        val themeColors = rememberMiniPlayerThemeColors(uiState.currentItemPoster?.blurHash)
        Surface(
            modifier = modifier.fillMaxHeight().width(400.dp),
            shadowElevation = 8.dp,
            color = themeColors.containerColor,
        ) {
            CastExpandedPlayerLayout(
                isExpandedScreen = true,
                uiState = uiState,
                actions = actions,
                themeColors = themeColors,
            )
        }
    }
}

@Immutable
data class CastPlayerActions(
    val onPlay: () -> Unit,
    val onPause: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onPlayPreviousItem: () -> Unit,
    val onPlayNextItem: () -> Unit,
    val onSkipSegment: (FindroidSegment) -> Unit,
    val onVolumeChange: (Float) -> Unit,
    val onAudioTrackSelected: (Track) -> Unit,
    val onSubtitleTrackSelected: (Track?) -> Unit,
    val onDeviceClick: () -> Unit,
    val onClose: () -> Unit,
    val onDragCollapse: ((Float) -> Unit)? = null,
    val onDragCollapseEnd: ((Float) -> Unit)? = null,
    val onSetVideoQuality: (VideoQualityOption) -> Unit = {},
    val onRefreshAutoQuality: () -> Unit = {},
    val onSendRemoteCommand: (FindroidRemoteCommand) -> Unit = {},
    val onStopPlayback: () -> Unit = {},
    val onDisconnect: () -> Unit = {},
)

/**
 * Internal layout container for the expanded Cast player, supporting both vertical phone bottom
 * sheets and expanded side-sheets.
 */
@Composable
internal fun CastExpandedPlayerLayout(
    isExpandedScreen: Boolean,
    uiState: CastPlayerViewModel.UiState,
    actions: CastPlayerActions,
    modifier: Modifier = Modifier,
    expansionFraction: Float = 1f,
    themeColors: MiniPlayerThemeColors? = null,
) {
    val activeThemeColors =
        themeColors ?: rememberMiniPlayerThemeColors(uiState.currentItemPoster?.blurHash)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    var showTrackSelection by remember { mutableStateOf(false) }
    var showChaptersSelection by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var trackType by remember { mutableIntStateOf(C.TRACK_TYPE_AUDIO) }
    var isRemoteMode by
        remember(uiState.connectedDevice?.id) {
            mutableStateOf(uiState.supportsRemoteNavigation && !uiState.fileLoaded)
        }

    LaunchedEffect(
        uiState.connectedDevice?.id,
        uiState.supportsRemoteNavigation,
        uiState.fileLoaded,
    ) {
        isRemoteMode = uiState.supportsRemoteNavigation && !uiState.fileLoaded
    }

    val configuration = LocalConfiguration.current
    val isLandscape =
        remember(configuration.orientation) {
            configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
    val safePadding = rememberSafePadding()

    val onScrubStart: (Float) -> Unit = remember {
        { position ->
            isScrubbing = true
            scrubPosition = position
        }
    }
    val onScrubStop: () -> Unit =
        remember(actions) {
            {
                isScrubbing = false
                actions.onSeek(scrubPosition.toLong())
            }
        }
    val onClickAudio: () -> Unit = remember {
        {
            showTrackSelection = true
            trackType = C.TRACK_TYPE_AUDIO
        }
    }
    val onClickSubtitle: () -> Unit = remember {
        {
            showTrackSelection = true
            trackType = C.TRACK_TYPE_TEXT
        }
    }
    val onOpenChapters: () -> Unit = remember { { showChaptersSelection = true } }
    val onDismissTrackSelection: () -> Unit = remember { { showTrackSelection = false } }
    val onDismissChaptersSelection: () -> Unit = remember { { showChaptersSelection = false } }
    val onSetTrack: (Track?) -> Unit =
        remember(actions) {
            { track ->
                if (trackType == C.TRACK_TYPE_AUDIO) {
                    track?.let { actions.onAudioTrackSelected(it) }
                } else {
                    actions.onSubtitleTrackSelected(track)
                }
            }
        }
    val currentTracks =
        remember(trackType, uiState.audioTracks, uiState.subtitleTracks) {
            if (trackType == C.TRACK_TYPE_AUDIO) uiState.audioTracks else uiState.subtitleTracks
        }

    val topPadding = safePadding.top

    val isLandscapePhone = isLandscape && !isExpandedScreen

    MaterialTheme(colorScheme = activeThemeColors.colorScheme) {
        Box(modifier = modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier.fillMaxSize()
                        .padding(
                            top = topPadding,
                            bottom = safePadding.bottom,
                            start = if (isExpandedScreen) 0.dp else safePadding.start,
                            end = safePadding.end,
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CastExpandedPlayerHeader(
                    deviceName = uiState.connectedDevice?.name,
                    onClose = actions.onClose,
                    onDeviceClick = actions.onDeviceClick,
                    deviceSource = uiState.deviceSource,
                    supportsRemoteNavigation = uiState.supportsRemoteNavigation,
                    isRemoteMode = isRemoteMode,
                    onSelectRemoteMode = { isRemoteMode = it },
                    onDisconnect = actions.onDisconnect,
                    showSettingsButton = uiState.hasSettingsOptions,
                    onSettingsClick = { showSettingsDialog = true },
                    isExpandedScreen = isExpandedScreen,
                    themeColors = activeThemeColors,
                )

                val showRemote = isRemoteMode && uiState.supportsRemoteNavigation
                if (isLandscapePhone) {
                    Row(
                        modifier =
                            Modifier.weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedContent(
                            targetState = showRemote,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(220)) togetherWith
                                    fadeOut(animationSpec = tween(180))
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            label = "castLandscapeLeftSwitch",
                        ) { remoteActive ->
                            if (remoteActive) {
                                BoxWithConstraints(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val dpadSize =
                                        minOf(maxWidth, maxHeight, 224.dp).coerceAtLeast(160.dp)
                                    RemoteDpadControl(
                                        dpadSize = dpadSize,
                                        supportedCommands = uiState.supportedRemoteCommands,
                                        supportsRemoteNavigation = uiState.supportsRemoteNavigation,
                                        onSendCommand = actions.onSendRemoteCommand,
                                        themeColors = activeThemeColors,
                                    )
                                }
                            } else {
                                PlayerTopSection(
                                    uiState = uiState,
                                    isScrubbing = isScrubbing,
                                    scrubPosition = scrubPosition,
                                    modifier = Modifier.fillMaxSize(),
                                    onDragCollapse = actions.onDragCollapse,
                                    onDragCollapseEnd = actions.onDragCollapseEnd,
                                    isExpandedScreen = isExpandedScreen,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1.25f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            AnimatedContent(
                                targetState = showRemote,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(220)) togetherWith
                                        fadeOut(animationSpec = tween(180))
                                },
                                label = "castLandscapeRightTopSwitch",
                            ) { remoteActive ->
                                if (remoteActive) {
                                    RemoteNavigationBar(
                                        supportedCommands = uiState.supportedRemoteCommands,
                                        supportsRemoteNavigation = uiState.supportsRemoteNavigation,
                                        onSendCommand = actions.onSendRemoteCommand,
                                        themeColors = activeThemeColors,
                                    )
                                } else {
                                    CastExpandedPlayerTitleAndTimeline(
                                        uiState = uiState,
                                        isScrubbing = isScrubbing,
                                        scrubPosition = scrubPosition,
                                        onScrubStart = onScrubStart,
                                        onScrubStop = onScrubStop,
                                        themeColors = activeThemeColors,
                                        isLandscapePhone = true,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            CastExpandedPlayerControlsDeck(
                                uiState = uiState,
                                onPlay = actions.onPlay,
                                onPause = actions.onPause,
                                onPlayPreviousItem = actions.onPlayPreviousItem,
                                onPlayNextItem = actions.onPlayNextItem,
                                onSkipSegment = actions.onSkipSegment,
                                onVolumeChange = actions.onVolumeChange,
                                onClickAudio = onClickAudio,
                                onClickSubtitle = onClickSubtitle,
                                onOpenChapters = onOpenChapters,
                                themeColors = activeThemeColors,
                                isLandscapePhone = true,
                            )
                        }
                    }
                } else {
                    AnimatedContent(
                        targetState = showRemote,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(180))
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        label = "castPlayerRemoteSwitch",
                    ) { remoteActive ->
                        if (remoteActive) {
                            CastRemoteControlView(
                                uiState = uiState,
                                onSendCommand = actions.onSendRemoteCommand,
                                themeColors = activeThemeColors,
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                PlayerTopSection(
                                    uiState = uiState,
                                    isScrubbing = isScrubbing,
                                    scrubPosition = scrubPosition,
                                    modifier = Modifier.weight(1f),
                                    onDragCollapse = actions.onDragCollapse,
                                    onDragCollapseEnd = actions.onDragCollapseEnd,
                                    isExpandedScreen = isExpandedScreen,
                                )

                                Spacer(modifier = Modifier.height(24.dp))

                                CastExpandedPlayerTitleAndTimeline(
                                    uiState = uiState,
                                    isScrubbing = isScrubbing,
                                    scrubPosition = scrubPosition,
                                    onScrubStart = onScrubStart,
                                    onScrubStop = onScrubStop,
                                    themeColors = activeThemeColors,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    CastExpandedPlayerControlsDeck(
                        uiState = uiState,
                        onPlay = actions.onPlay,
                        onPause = actions.onPause,
                        onPlayPreviousItem = actions.onPlayPreviousItem,
                        onPlayNextItem = actions.onPlayNextItem,
                        onSkipSegment = actions.onSkipSegment,
                        onVolumeChange = actions.onVolumeChange,
                        onClickAudio = onClickAudio,
                        onClickSubtitle = onClickSubtitle,
                        onOpenChapters = onOpenChapters,
                        themeColors = activeThemeColors,
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            CastTrackSelectionDialog(
                visible = showTrackSelection,
                type = trackType,
                tracks = currentTracks,
                onSetTrack = onSetTrack,
                onDismiss = onDismissTrackSelection,
                displayExtraInfo = uiState.displayExtraInfo,
                modifier = Modifier.padding(bottom = safePadding.bottom),
            )

            CastChaptersDialog(
                visible = showChaptersSelection,
                chapters = uiState.currentChapters,
                currentPositionMs = uiState.playerState.currentPosition,
                durationMs = uiState.playerState.duration,
                segments = uiState.segments,
                onChapterSelected = { startTimeMs -> actions.onSeek(startTimeMs) },
                onDismiss = onDismissChaptersSelection,
                modifier = Modifier.padding(bottom = safePadding.bottom),
            )

            CastSettingsDialog(
                visible = showSettingsDialog,
                uiState = uiState,
                onQualitySelected = actions.onSetVideoQuality,
                onRefreshSpeedTest = actions.onRefreshAutoQuality,
                onStopPlayback = actions.onStopPlayback,
                onDismiss = { showSettingsDialog = false },
                modifier = Modifier.padding(bottom = safePadding.bottom),
            )
        }
    }
}

@Preview(name = "Vertical", showBackground = true)
@Composable
private fun CastExpandedPlayerPhoneVerticalPreview() {
    FindroidTheme {
        CastExpandedPlayerLayout(
            isExpandedScreen = false,
            uiState = mockUiStateEpisode(),
            actions = mockActions(),
        )
    }
}

@Preview(name = "Vertical Light", showBackground = true)
@Composable
private fun CastExpandedPlayerPhoneVerticalLightPreview() {
    FindroidTheme(darkTheme = false) {
        CastExpandedPlayerLayout(
            isExpandedScreen = false,
            uiState = mockUiStateEpisode(),
            actions = mockActions(),
        )
    }
}

@Preview(name = "Horizontal", showBackground = true, widthDp = 800, heightDp = 400)
@Composable
private fun CastExpandedPlayerPhoneHorizontalPreview() {
    FindroidTheme {
        CastExpandedPlayerLayout(
            isExpandedScreen = false,
            uiState = mockUiStateEpisode(),
            actions = mockActions(),
        )
    }
}

@Preview(name = "Vertical Movie", showBackground = true)
@Composable
private fun CastExpandedPlayerMoviePhoneVerticalPreview() {
    FindroidTheme {
        CastExpandedPlayerLayout(
            isExpandedScreen = false,
            uiState = mockUiStateMovie(),
            actions = mockActions(),
        )
    }
}

@Preview(name = "Horizontal Movie", showBackground = true, widthDp = 800, heightDp = 400)
@Composable
private fun CastExpandedPlayerMoviePhoneHorizontalPreview() {
    FindroidTheme {
        CastExpandedPlayerLayout(
            isExpandedScreen = false,
            uiState = mockUiStateMovie(),
            actions = mockActions(),
        )
    }
}

@Preview(name = "Expanded Side Sheet", showBackground = true, widthDp = 400, heightDp = 800)
@Composable
private fun CastExpandedPlayerExpandedPreview() {
    FindroidTheme {
        CastExpandedPlayerLayout(
            isExpandedScreen = true,
            uiState = mockUiStateEpisode(),
            actions = mockActions(),
        )
    }
}

@Preview(name = "Jellyfin TV Remote - Portrait", showBackground = true)
@Composable
private fun CastExpandedPlayerTvRemotePortraitPreview() {
    FindroidTheme(darkTheme = true) {
        CastExpandedPlayerLayout(
            isExpandedScreen = false,
            uiState = mockUiStateTvRemote(),
            actions = mockActions(),
        )
    }
}

@Preview(
    name = "Jellyfin TV Remote - Landscape",
    showBackground = true,
    widthDp = 800,
    heightDp = 400,
)
@Composable
private fun CastExpandedPlayerTvRemoteLandscapePreview() {
    FindroidTheme(darkTheme = true) {
        CastExpandedPlayerLayout(
            isExpandedScreen = false,
            uiState = mockUiStateTvRemote(),
            actions = mockActions(),
        )
    }
}

private fun mockActions() =
    CastPlayerActions(
        onPlay = {},
        onPause = {},
        onSeek = {},
        onPlayPreviousItem = {},
        onPlayNextItem = {},
        onSkipSegment = {},
        onVolumeChange = {},
        onAudioTrackSelected = {},
        onSubtitleTrackSelected = {},
        onDeviceClick = {},
        onClose = {},
    )

private fun mockUiStateEpisode() =
    CastPlayerViewModel.UiState(
        currentItemTitle =
            CastPlayerViewModel.CurrentItemTitle(
                seriesName = dummyEpisode.seriesName,
                episodeInfo = "S01E01",
                title = dummyEpisode.name,
            ),
        currentItemPoster = null,
        isMovie = false,
        defaultAspectRatio = 16f / 9f,
        trickplayAspectRatio = null,
        currentSegment = null,
        currentSkipButtonStringRes = PlayerCoreR.string.player_controls_skip_intro,
        currentTrickplay = null,
        currentChapters = emptyList(),
        fileLoaded = true,
    )

private fun mockUiStateMovie() =
    CastPlayerViewModel.UiState(
        currentItemTitle = CastPlayerViewModel.CurrentItemTitle(title = dummyMovie.name),
        currentItemPoster = null,
        isMovie = true,
        defaultAspectRatio = 2f / 3f,
        trickplayAspectRatio = null,
        currentSegment = null,
        currentSkipButtonStringRes = PlayerCoreR.string.player_controls_skip_intro,
        currentTrickplay = null,
        currentChapters = emptyList(),
        fileLoaded = true,
    )

private fun mockUiStateTvRemote() =
    CastPlayerViewModel.UiState(
        connectedDevice =
            Device(
                id = "jf:tv1",
                name = "Shield TV",
                source = DeviceSource.JELLYFIN_SESSION,
                clientName = "Findroid TV",
                supportedCommands =
                    setOf(
                        FindroidRemoteCommand.MOVE_UP,
                        FindroidRemoteCommand.MOVE_DOWN,
                        FindroidRemoteCommand.MOVE_LEFT,
                        FindroidRemoteCommand.MOVE_RIGHT,
                        FindroidRemoteCommand.SELECT,
                        FindroidRemoteCommand.BACK,
                        FindroidRemoteCommand.GO_HOME,
                        FindroidRemoteCommand.GO_TO_SETTINGS,
                        FindroidRemoteCommand.SET_VOLUME,
                        FindroidRemoteCommand.TOGGLE_MUTE,
                    ),
            ),
        fileLoaded = false,
    )

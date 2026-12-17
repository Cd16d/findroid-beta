package dev.jdtech.jellyfin.player.local.presentation

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Looper
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.di.ApplicationScope
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemPerson
import dev.jdtech.jellyfin.models.FindroidMediaStream
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidPerson
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSegment
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.player.core.R as CoreR
import dev.jdtech.jellyfin.player.core.domain.PlayMethodHelper
import dev.jdtech.jellyfin.player.core.domain.PlaybackManager
import dev.jdtech.jellyfin.player.core.domain.PlaylistManager
import dev.jdtech.jellyfin.player.core.domain.models.AudioStreamInfo
import dev.jdtech.jellyfin.player.core.domain.models.ExternalSubtitle
import dev.jdtech.jellyfin.player.core.domain.models.MediaContentInfo
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackNerdStats
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackSessionInfo
import dev.jdtech.jellyfin.player.core.domain.models.PlayerChapter
import dev.jdtech.jellyfin.player.core.domain.models.PlayerImages
import dev.jdtech.jellyfin.player.core.domain.models.PlayerItem
import dev.jdtech.jellyfin.player.core.domain.models.PlayerMediaType
import dev.jdtech.jellyfin.player.core.domain.models.SleepTimerMode
import dev.jdtech.jellyfin.player.core.domain.models.SleepTimerStatus
import dev.jdtech.jellyfin.player.core.domain.models.SyncPlayPlaybackInfo
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.player.core.domain.models.TranscodePlaybackInfo
import dev.jdtech.jellyfin.player.core.domain.models.Trickplay
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import dev.jdtech.jellyfin.player.core.domain.models.VideoStreamInfo
import dev.jdtech.jellyfin.player.core.domain.utils.NetworkSpeedUtils
import dev.jdtech.jellyfin.player.core.domain.utils.SegmentUtils
import dev.jdtech.jellyfin.player.core.domain.utils.SegmentUtils.getSegments
import dev.jdtech.jellyfin.player.core.domain.utils.SegmentUtils.getSkipButtonTextStringId
import dev.jdtech.jellyfin.player.core.domain.utils.StreamUtils
import dev.jdtech.jellyfin.player.core.domain.utils.TrackFormatter
import dev.jdtech.jellyfin.player.core.domain.utils.fetchTrickplay
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.core.remote.RemotePlaybackTarget
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCorrectionMode
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNotification
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeSync
import dev.jdtech.jellyfin.player.local.audio.DialogueAudioProcessor
import dev.jdtech.jellyfin.player.local.mpv.MPVPlayer
import dev.jdtech.jellyfin.player.local.mpv.MpvHdrOutputMode
import dev.jdtech.jellyfin.player.local.mpv.MpvVideoOutputState
import dev.jdtech.jellyfin.player.local.syncplay.SyncPlayForwardingPlayer
import dev.jdtech.jellyfin.player.local.syncplay.SyncPlayPlaybackBridge
import dev.jdtech.jellyfin.player.local.syncplay.SyncPlayPlayerCallbacks
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerBackend
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMediaSegmentsAutoSkip
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMpvAo
import dev.jdtech.jellyfin.utils.DeviceCodecCapabilities
import dev.jdtech.jellyfin.utils.NetworkConnectivity
import dev.jdtech.jellyfin.utils.getTranslatablePartName
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaystateCommand
import timber.log.Timber

data class PlayerCollectionSection(
    val id: UUID,
    val name: String,
    val items: List<FindroidItem>,
)

sealed interface PlayerInfoDestination {
    data class Person(
        val person: FindroidPerson,
        val items: List<FindroidItem>,
    ) : PlayerInfoDestination

    data class MediaItem(
        val item: FindroidItem,
        val people: List<FindroidItemPerson>,
        val collections: List<PlayerCollectionSection>,
    ) : PlayerInfoDestination
}

@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@OptIn(UnstableApi::class)
@HiltViewModel
class PlayerViewModel
@Inject
constructor(
    private val application: Application,
    private val playlistManager: PlaylistManager,
    private val playbackManager: PlaybackManager,
    private val repository: JellyfinRepository,
    private val jellyfinApi: JellyfinApi,
    private val appPreferences: AppPreferences,
    private val savedStateHandle: SavedStateHandle,
    private val syncPlayManager: SyncPlayManager,
    private val syncPlayTimeSync: SyncPlayTimeSync,
    private val networkConnectivity: NetworkConnectivity,
    private val jellyfinRemoteReceiver: JellyfinRemoteReceiver,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel(), Player.Listener {
    val player: Player
    val mediaSessionPlayer: Player
    private val syncPlayBridge: SyncPlayPlaybackBridge

    val syncPlayState: StateFlow<SyncPlayState> = syncPlayManager.state
    val syncPlayNotifications: SharedFlow<SyncPlayNotification> = syncPlayManager.notifications

    private val _uiState =
        MutableStateFlow(
            UiState(
                currentItemTitle = "",
                currentSegment = null,
                currentSkipButtonStringRes = CoreR.string.player_controls_skip_intro,
                currentTrickplay = null,
                currentChapters = emptyList(),
                fileLoaded = false,
                isScreensaverEnabled = appPreferences.getValue(appPreferences.tvScreensaver),
                hideEpisodeSpoilers = appPreferences.getValue(appPreferences.hideEpisodeSpoilers),
                showChapterMarkers = appPreferences.getValue(appPreferences.playerChapterMarkers),
                maxTranscodeBitrateBps =
                    (appPreferences.getValue(appPreferences.castMaxBitrateKbps) * 1_000L)
                        .coerceAtMost(
                            Int.MAX_VALUE.toLong(),
                        )
                        .toInt(),
            ),
        )
    val uiState = _uiState.asStateFlow()

    private val eventsChannel = Channel<PlayerEvents>(Channel.BUFFERED)
    val eventsChannelFlow = eventsChannel.receiveAsFlow()

    data class UiState(
        val currentItemTitle: String,
        val currentItemSubtitle: String? = null,
        val currentSegment: FindroidSegment?,
        val currentSkipButtonStringRes: Int,
        val currentTrickplay: Trickplay?,
        val currentChapters: List<PlayerChapter>,
        val fileLoaded: Boolean,
        val isFavorite: Boolean = false,
        val seasons: List<FindroidSeason> = emptyList(),
        val selectedSeasonId: UUID? = null,
        val seasonEpisodes: List<FindroidEpisode> = emptyList(),
        val isLoadingEpisodes: Boolean = false,
        val currentEpisodeId: UUID? = null,
        val seriesId: UUID? = null,
        val segments: List<FindroidSegment> = emptyList(),
        val currentImages: PlayerImages? = null,
        val mediaStreams: List<FindroidMediaStream> = emptyList(),
        val suggestions: List<FindroidItem> = emptyList(),
        val isScreensaverEnabled: Boolean = true,
        val hideEpisodeSpoilers: Boolean = false,
        val playbackSpeed: Float = 1f,
        val showChapterMarkers: Boolean = true,
        val sleepTimerStatus: SleepTimerStatus = SleepTimerStatus(),
        val selectedQuality: VideoQualityOption = VideoQualityOption.ORIGINAL,
        val isSpeedTesting: Boolean = false,
        val autoResolvedQualityLabel: String? = null,
        val selectedAudioStreamIndex: Int? = null,
        val selectedExternalAudioStreamIndex: Int? = null,
        val availableAudioTracks: List<Track> = emptyList(),
        val playbackInfoData: PlaybackInfoData = PlaybackInfoData(),
        val currentItem: FindroidItem? = null,
        val currentItemPeople: List<FindroidItemPerson> = emptyList(),
        val currentShow: FindroidShow? = null,
        val currentItemCollections: List<PlayerCollectionSection> = emptyList(),
        val infoBackStack: List<PlayerInfoDestination> = emptyList(),
        val isLoadingInfoDestination: Boolean = false,
        val isSeasonLoadError: Boolean = false,
        val isSeasonEpisodesError: Boolean = false,
        val maxTranscodeBitrateBps: Int = 120_000_000,
        val isDialogueBoostEnabled: Boolean = false,
        val subtitleDelayMs: Long = 0L,
        val isExternalSubtitleLoaded: Boolean = false,
        val hasPreviousItem: Boolean = false,
        val hasNextItem: Boolean = false,
        val isHdrContent: Boolean = false,
        val isHdrPq: Boolean = false,
    )

    private var items: MutableList<PlayerItem> = mutableListOf()
    private var sleepTimerJob: Job? = null
    private var playbackProgressJob: Job? = null
    private var initializePlayerJob: Job? = null
    private var loadMetadataJob: Job? = null
    private var loadCollectionsJob: Job? = null
    private var mediaItemTransitionJob: Job? = null
    private var infoNavigationJob: Job? = null
    private var queueRunwayJob: Job? = null
    var selectedAudioStreamIndex: Int? = null
        private set

    val selectedExternalAudioStreamIndex: Int?
        get() = selectedAudioStreamIndex

    private var currentSource: FindroidSource? = null
    private var currentSourceItemId: UUID? = null
    private var playSessionId: String? = null
    private var currentMediaSourceId: String? = null
    private var currentPlayMethod: PlayMethod = PlayMethod.DIRECT_PLAY

    private val trackSelector = DefaultTrackSelector(application)
    var playWhenReady = true
    val subtitleOffsetUs = AtomicLong(0L)
    private val itemDurationUs = AtomicLong(C.TIME_UNSET)
    private val dialogueAudioProcessor = DialogueAudioProcessor()
    private var pendingExternalSubtitleId: String? = null
    private var pendingExternalSubtitleFileName: String? = null
    private val externalSubtitleCacheFiles = mutableListOf<File>()

    private data class LoadedExternalSubtitle(
        val id: String,
        val file: File,
        val displayName: String,
        val mimeType: String,
        val sourceUri: Uri,
    )

    private val loadedExternalSubtitles = mutableListOf<LoadedExternalSubtitle>()
    private var currentPlayingMediaId: String? = null
    private var suppressSameItemTransitionForMediaId: String? = null
    private var endedReportedForMediaId: String? = null
    private var hasAttemptedDefaultSubtitleSelection = false
    private var pendingInitialSubtitleStreamIndex: Int? = null

    private fun updateItemDuration() {
        val durationMs = player.duration
        if (durationMs > 0L) {
            lastKnownDurationMs = durationMs
        }
        itemDurationUs.set(if (durationMs == C.TIME_UNSET) C.TIME_UNSET else durationMs * 1000)
    }

    private fun captureCurrentPlaybackMetrics() {
        val pos = player.currentPosition
        if (pos >= 0L) {
            lastKnownPositionMs = pos
            savedStateHandle["position"] = pos
        }
        val dur = player.duration
        if (dur > 0L) {
            lastKnownDurationMs = dur
        }
    }

    private fun resolveDurationForItem(itemId: UUID, fallbackDurationMs: Long): Long {
        if (fallbackDurationMs > 0L) return fallbackDurationMs
        val currentRuntimeMs =
            _uiState.value.currentItem
                ?.takeIf { it.id == itemId }
                ?.runtimeTicks
                ?.takeIf { it > 0L }
                ?.div(10_000L)
        if (currentRuntimeMs != null && currentRuntimeMs > 0L) return currentRuntimeMs
        return C.TIME_UNSET
    }

    private var currentMediaItemIndex = savedStateHandle["mediaItemIndex"] ?: 0
    private var playbackPosition: Long = savedStateHandle["position"] ?: 0
    private var lastKnownPositionMs: Long = savedStateHandle["position"] ?: 0L
    private var lastKnownDurationMs: Long = 0L
    private var reloadStreamJob: Job? = null
    private var reloadStreamGeneration: Long = 0L
    private var syncQueueJob: Job? = null
    private var sessionMeasuredSpeedBps: Int? = null
    private var currentMediaItemSegments: List<FindroidSegment> = emptyList()
    private var savedPreSyncPlaySpeed: Float? = null
    private var activeInitializeItemId: UUID? = null
    private var hasStartedInitialLoad: Boolean = false

    // Segments preferences
    var segmentsSkipButton: Boolean = false
    private var segmentsSkipButtonTypes: Set<String> = emptySet()
    var segmentsSkipButtonDuration: Long = 0L
    var segmentsAutoSkip: Boolean = false
    private var segmentsAutoSkipTypes: Set<String> = emptySet()
    private var segmentsAutoSkipMode: String = PlayerMediaSegmentsAutoSkip.ALWAYS.name.lowercase()

    private var activeSegment: FindroidSegment? = null

    val playbackSpeed: Float
        get() = _uiState.value.playbackSpeed

    var isInPictureInPictureMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                activeSegment = null
                updateCurrentSegment()
            }
        }

    val displayExtraInfo: Boolean
        get() = appPreferences.getValue(appPreferences.displayExtraInfo)

    private val currentItem = MutableStateFlow<PlayerItem?>(null)

    init {
        viewModelScope.launch {
            appPreferences.observe(appPreferences.castMaxBitrateKbps).collect { kbps ->
                val bps = (kbps * 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                _uiState.update { it.copy(maxTranscodeBitrateBps = bps) }
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.tvScreensaver).collect { enabled ->
                _uiState.update { it.copy(isScreensaverEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.hideEpisodeSpoilers).collect { hideSpoilers ->
                _uiState.update { it.copy(hideEpisodeSpoilers = hideSpoilers) }
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.playerMediaSegmentsSkipButtonDuration).collect {
                duration ->
                segmentsSkipButtonDuration = duration
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.playerMediaSegmentsSkipButton).collect { enabled
                ->
                segmentsSkipButton = enabled
                updateCurrentSegment()
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.playerMediaSegmentsSkipButtonType).collect { types
                ->
                segmentsSkipButtonTypes = types
                updateCurrentSegment()
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.playerMediaSegmentsAutoSkip).collect { enabled ->
                segmentsAutoSkip = enabled
                updateCurrentSegment()
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.playerMediaSegmentsAutoSkipType).collect { types
                ->
                segmentsAutoSkipTypes = types
                updateCurrentSegment()
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.playerMediaSegmentsAutoSkipMode).collect { mode ->
                segmentsAutoSkipMode = mode
                updateCurrentSegment()
            }
        }

        val audioAttributes =
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build()

        trackSelector.setParameters(
            trackSelector
                .buildUponParameters()
                .setPreferredAudioLanguage(
                    appPreferences.getValue(appPreferences.preferredAudioLanguage),
                )
                .setPreferredTextLanguage(
                    appPreferences.getValue(appPreferences.preferredSubtitleLanguage),
                ),
        )

        combine(
                currentItem,
                appPreferences.observe(appPreferences.playerTrickplay),
            ) { item, isTrickplayEnabled ->
                if (isTrickplayEnabled && (item != null)) item else null
            }
            .distinctUntilChanged()
            .flatMapLatest { item ->
                flow {
                    if (item != null) {
                        val trickplay =
                            fetchTrickplay(
                                repository = repository,
                                item = item,
                                cacheDir = application.cacheDir,
                                coroutineScope = viewModelScope,
                            )
                        emit(trickplay)
                    } else {
                        emit(null)
                    }
                }
            }
            .onEach { trickplay ->
                val oldTrickplay = _uiState.value.currentTrickplay
                if (oldTrickplay != trickplay) {
                    oldTrickplay?.release()
                    _uiState.update { it.copy(currentTrickplay = trickplay) }
                }
            }
            .launchIn(viewModelScope)

        val playerBackend = appPreferences.getPlayerBackend()
        player =
            when (playerBackend) {
                PlayerBackend.EXOPLAYER -> {
                    val renderersFactory =
                        object : DefaultRenderersFactory(application) {
                                override fun buildAudioSink(
                                    context: Context,
                                    enableFloatOutput: Boolean,
                                    enableAudioTrackPlaybackParams: Boolean,
                                ): AudioSink {
                                    return DefaultAudioSink.Builder(context)
                                        .setEnableFloatOutput(enableFloatOutput)
                                        .setEnableAudioOutputPlaybackParameters(
                                            enableAudioTrackPlaybackParams,
                                        )
                                        .setAudioProcessors(arrayOf(dialogueAudioProcessor))
                                        .build()
                                }

                                override fun buildTextRenderers(
                                    context: Context,
                                    output: TextOutput,
                                    outputLooper: Looper,
                                    extensionRendererMode: Int,
                                    out: ArrayList<Renderer>,
                                ) {
                                    val startIndex = out.size
                                    super.buildTextRenderers(
                                        context,
                                        output,
                                        outputLooper,
                                        extensionRendererMode,
                                        out,
                                    )
                                    for (index in startIndex until out.size) {
                                        out[index] =
                                            SubtitleOffsetRenderer(
                                                baseRenderer = out[index],
                                                subtitleDelayUsProvider = subtitleOffsetUs::get,
                                                itemDurationUsProvider = itemDurationUs::get,
                                            )
                                    }
                                }
                            }
                            .setExtensionRendererMode(
                                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
                            )
                    val loadControl =
                        DefaultLoadControl.Builder()
                            .setBufferDurationsMs(
                                20_000,
                                60_000,
                                2_500,
                                5_000,
                            )
                            .setPrioritizeTimeOverSizeThresholds(true)
                            .build()
                    ExoPlayer.Builder(application, renderersFactory)
                        .setLoadControl(loadControl)
                        .setAudioAttributes(audioAttributes, true)
                        .setTrackSelector(trackSelector)
                        .setSeekBackIncrementMs(
                            appPreferences.getValue(appPreferences.playerSeekBackInc),
                        )
                        .setSeekForwardIncrementMs(
                            appPreferences.getValue(appPreferences.playerSeekForwardInc),
                        )
                        .setPauseAtEndOfMediaItems(true)
                        .build()
                }

                PlayerBackend.MPV -> {
                    MPVPlayer.Builder(application)
                        .setAudioAttributes(audioAttributes, handleAudioFocus = true)
                        .setTrackSelectionParameters(trackSelector.parameters)
                        .setSeekBackIncrementMs(
                            appPreferences.getValue(appPreferences.playerSeekBackInc),
                        )
                        .setSeekForwardIncrementMs(
                            appPreferences.getValue(appPreferences.playerSeekForwardInc),
                        )
                        .setPauseAtEndOfMediaItems(pauseAtEndOfMediaItems = true)
                        .setVideoOutput(appPreferences.getPlayerMpvVo().value)
                        .setAudioOutput(appPreferences.getPlayerMpvAo().value)
                        .setHwDec(appPreferences.getPlayerMpvHwdec().value)
                        .build()
                }
            }

        syncPlayBridge =
            SyncPlayPlaybackBridge(
                player = player,
                syncPlayManager = syncPlayManager,
                timeSync = syncPlayTimeSync,
                scope = viewModelScope,
                callbacks =
                    object : SyncPlayPlayerCallbacks {
                        override fun loadSyncPlayMediaItem(
                            itemId: UUID,
                            startPositionMs: Long,
                            autoPlay: Boolean,
                        ) {
                            if (
                                activeInitializeItemId == itemId &&
                                    initializePlayerJob?.isActive == true
                            ) {
                                return
                            }
                            initializePlayer(
                                itemId = itemId,
                                itemKind = "",
                                startFromBeginning = true,
                                initialPositionOverrideMs = startPositionMs,
                                autoPlay = autoPlay,
                            )
                        }

                        override fun hasInitializedPlayback(): Boolean = hasStartedInitialLoad

                        override fun isTranscodingStream(): Boolean =
                            currentPlayMethod != PlayMethod.DIRECT_PLAY

                        override fun onSyncPlaySessionEntered() {
                            if (savedPreSyncPlaySpeed == null) {
                                savedPreSyncPlaySpeed = _uiState.value.playbackSpeed
                            }
                            queueRunwayJob?.cancel()
                            player.setPlaybackSpeed(1f)
                            _uiState.update { it.copy(playbackSpeed = 1f) }
                        }

                        override fun onSyncPlaySessionExited() {
                            val restoreSpeed =
                                savedPreSyncPlaySpeed
                                    ?: if (
                                        appPreferences.getValue(
                                            appPreferences.playerPlaybackSpeedRemember,
                                        )
                                    ) {
                                        appPreferences.getValue(appPreferences.playerPlaybackSpeed)
                                    } else {
                                        1f
                                    }
                            savedPreSyncPlaySpeed = null
                            player.setPlaybackSpeed(restoreSpeed)
                            _uiState.update { it.copy(playbackSpeed = restoreSpeed) }
                            updateQueueAvailability()
                        }

                        override fun onSyncPlayQueueChanged(
                            hasPrevious: Boolean,
                            hasNext: Boolean,
                        ) {
                            _uiState.update {
                                it.copy(hasPreviousItem = hasPrevious, hasNextItem = hasNext)
                            }
                        }
                    },
            )

        mediaSessionPlayer =
            SyncPlayForwardingPlayer(
                player = player,
                isSyncPlayActive = { syncPlayManager.state.value.isActive },
                onPlay = ::onUserPlay,
                onPause = ::onUserPause,
                onSeekTo = ::onUserSeekTo,
                onSeekBack = {
                    val backInc = player.seekBackIncrement.takeIf { it > 0L } ?: 10_000L
                    onUserSeekRelativeDebounced(-backInc)
                },
                onSeekForward = {
                    val forwardInc = player.seekForwardIncrement.takeIf { it > 0L } ?: 10_000L
                    onUserSeekRelativeDebounced(forwardInc)
                },
                onNextItem = ::skipToNextItem,
                onPreviousItem = ::skipToPreviousItem,
            )

        syncPlayBridge.start()

        (player as? MPVPlayer)?.let { mpvPlayer ->
            mpvPlayer.videoOutputState
                .onEach { outputState ->
                    val formatted = formatMpvVideoOutput(outputState)
                    val hdrActive = outputState.isNativeHdrActive
                    val hdrPq = outputState.outputMode == MpvHdrOutputMode.HDR10
                    _uiState.update { state ->
                        val cur = state.playbackInfoData
                        val curNerd = cur.nerdStats ?: PlaybackNerdStats()
                        if (
                            curNerd.videoOutput == formatted &&
                                state.isHdrContent == hdrActive &&
                                state.isHdrPq == hdrPq
                        ) {
                            state
                        } else {
                            state.copy(
                                isHdrContent = hdrActive,
                                isHdrPq = hdrPq,
                                playbackInfoData =
                                    cur.copy(
                                        nerdStats = curNerd.copy(videoOutput = formatted),
                                    ),
                            )
                        }
                    }
                }
                .launchIn(viewModelScope)
        }
    }

    val isMpv: Boolean
        get() = player is MPVPlayer

    private fun activeQualityPreference() =
        if (networkConnectivity.isMobileNetwork()) {
            appPreferences.playerDefaultQualityMobile
        } else {
            appPreferences.playerDefaultQuality
        }

    fun initializePlayer(
        itemId: UUID,
        itemKind: String,
        startFromBeginning: Boolean,
        initialPositionOverrideMs: Long? = null,
        autoPlay: Boolean = true,
        initialMediaSourceId: String? = null,
        initialAudioStreamIndex: Int? = null,
        initialSubtitleStreamIndex: Int? = null,
    ) {
        val syncStateBeforeInit = syncPlayManager.state.value
        val activeSyncMedia = syncStateBeforeInit.activeGroupMedia
        val effectiveItemId =
            if (
                syncStateBeforeInit.isActive &&
                    itemKind.isBlank() &&
                    activeSyncMedia != null &&
                    activeSyncMedia.itemId != itemId &&
                    !syncPlayManager.isQueueStartInFlightFor(
                        itemId,
                    )
            ) {
                activeSyncMedia.itemId
            } else {
                itemId
            }
        if (activeInitializeItemId == effectiveItemId && initializePlayerJob?.isActive == true) {
            return
        }
        val activeReportedItemId = playbackManager.currentItemId
        if (
            playbackManager.isReporting &&
                activeReportedItemId != null &&
                activeReportedItemId != effectiveItemId
        ) {
            captureCurrentPlaybackMetrics()
            val prevPositionMs = lastKnownPositionMs
            val prevDurationMs = resolveDurationForItem(activeReportedItemId, lastKnownDurationMs)
            appScope.launch {
                playbackManager.stopSession(
                    positionMs = prevPositionMs,
                    durationMs = prevDurationMs,
                    expectedItemId = activeReportedItemId,
                )
            }
        }
        hasStartedInitialLoad = true
        activeInitializeItemId = effectiveItemId
        mediaItemTransitionJob?.cancel()
        loadMetadataJob?.cancel()
        loadCollectionsJob?.cancel()
        infoNavigationJob?.cancel()
        currentMediaSourceId = initialMediaSourceId
        currentSource = null
        currentSourceItemId = null
        currentPlayingMediaId = null
        suppressSameItemTransitionForMediaId = null
        endedReportedForMediaId = null
        hasAttemptedDefaultSubtitleSelection = false
        selectedAudioStreamIndex = initialAudioStreamIndex
        pendingInitialSubtitleStreamIndex = initialSubtitleStreamIndex
        pendingExternalSubtitleId = null
        pendingExternalSubtitleFileName = null
        externalSubtitleCacheFiles.forEach { runCatching { it.delete() } }
        externalSubtitleCacheFiles.clear()
        loadedExternalSubtitles.clear()
        _uiState.update { it.copy(fileLoaded = false, isExternalSubtitleLoaded = false) }
        player.addListener(this)

        val initialDialogueBoost =
            appPreferences.getValue(appPreferences.playerDialogueClarityDefault)
        dialogueAudioProcessor.isEnabled = initialDialogueBoost
        if (isMpv) {
            (player as? MPVPlayer)?.setDialogueBoost(initialDialogueBoost)
        }
        _uiState.update { it.copy(isDialogueBoostEnabled = initialDialogueBoost) }

        if (appPreferences.getValue(appPreferences.playerPlaybackSpeedRemember)) {
            val savedSpeed = appPreferences.getValue(appPreferences.playerPlaybackSpeed)
            if (syncPlayManager.state.value.isActive) {
                if (savedPreSyncPlaySpeed == null) {
                    savedPreSyncPlaySpeed = savedSpeed
                }
                player.setPlaybackSpeed(1f)
                _uiState.update { it.copy(playbackSpeed = 1f) }
            } else {
                player.setPlaybackSpeed(savedSpeed)
                _uiState.update { it.copy(playbackSpeed = savedSpeed) }
            }
        }

        val rememberedQuality =
            VideoQualityOption.fromPreferenceKey(
                appPreferences.getValue(activeQualityPreference()),
            )
        _uiState.update { it.copy(selectedQuality = rememberedQuality) }

        queueRunwayJob?.cancel()
        initializePlayerJob?.cancel()
        initializePlayerJob = viewModelScope.launch {
            try {
                val selectedOption = _uiState.value.selectedQuality

                // If Auto, measure network speed
                val autoMeasuredBitrate =
                    if (selectedOption.isAuto) {
                        _uiState.update { it.copy(isSpeedTesting = true) }
                        try {
                            NetworkSpeedUtils.measureNetworkSpeed(jellyfinApi)
                        } finally {
                            _uiState.update { it.copy(isSpeedTesting = false) }
                        }
                    } else null
                sessionMeasuredSpeedBps = autoMeasuredBitrate

                val maxTranscodeBitrateKbps =
                    appPreferences.getValue(appPreferences.castMaxBitrateKbps)
                val maxTranscodeBitrateBps =
                    (maxTranscodeBitrateKbps * 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

                val speedBps = autoMeasuredBitrate ?: 15_000_000
                val effectiveSpeedBps =
                    if (maxTranscodeBitrateBps > 0) minOf(speedBps, maxTranscodeBitrateBps)
                    else speedBps

                val isExternalAudio =
                    selectedAudioStreamIndex?.let { idx ->
                        currentSource?.mediaStreams?.firstOrNull { it.index == idx }?.isExternal ==
                            true
                    } ?: false

                val enableDirectPlay =
                    (selectedOption.isOriginal || selectedOption.isAuto) && !isExternalAudio

                val bitrates =
                    StreamUtils.computePlaybackBitrates(
                        selectedQuality = selectedOption,
                        settingMaxBitrateKbps = maxTranscodeBitrateKbps,
                        measuredSpeedBps = autoMeasuredBitrate,
                    )
                val requestMaxStreamingBitrate =
                    if (enableDirectPlay) null else bitrates.maxStreamingBitrate

                val deviceProfile =
                    DeviceCodecCapabilities.createDeviceProfile(
                        maxBitrate = bitrates.maxStreamingBitrate,
                        maxStaticBitrate = bitrates.maxStaticBitrate,
                        maxWidth = selectedOption.maxWidth,
                        maxHeight = selectedOption.maxHeight,
                    )

                val window =
                    try {
                        val resolvedKind =
                            BaseItemKind.fromNameOrNull(itemKind)
                                ?: BaseItemKind.entries.firstOrNull {
                                    it.name.equals(itemKind, ignoreCase = true) ||
                                        it.serialName.equals(
                                            itemKind,
                                            ignoreCase = true,
                                        )
                                }
                                ?: repository.getItem(effectiveItemId)?.let { item ->
                                    when (item) {
                                        is FindroidMovie -> BaseItemKind.MOVIE
                                        is FindroidEpisode -> BaseItemKind.EPISODE
                                        is FindroidShow -> BaseItemKind.SERIES
                                        is FindroidSeason -> BaseItemKind.SEASON
                                        else -> null
                                    }
                                }
                                ?: if (itemKind.isBlank()) {
                                    BaseItemKind.VIDEO
                                } else {
                                    BaseItemKind.fromName(itemKind)
                                }

                        playlistManager.getInitialWindow(
                            itemId = effectiveItemId,
                            itemKind = resolvedKind,
                            mediaSourceIndex = null,
                            startFromBeginning = startFromBeginning,
                            maxStreamingBitrate = requestMaxStreamingBitrate,
                            deviceProfile = deviceProfile,
                            enableDirectPlay = enableDirectPlay,
                        )
                    } catch (e: Exception) {
                        if (e !is CancellationException) {
                            Timber.e(e)
                            Toast.makeText(application, e.localizedMessage, Toast.LENGTH_LONG)
                                .show()
                        }
                        null
                    }

                if (window == null) {
                    Timber.e("No start item window, stopping player initialization")
                    return@launch
                }
                val startItem = window.currentItem
                if (currentMediaSourceId.isNullOrBlank()) {
                    currentMediaSourceId = startItem.mediaSourceId
                }

                if (syncPlayManager.state.value.isActive) {
                    syncPlayTimeSync.awaitInitialCalibration(timeoutMs = 2_500L)
                    val postCalibrationState = syncPlayManager.state.value
                    if (postCalibrationState.isActive) {
                        val isGroupItem =
                            postCalibrationState.activeGroupMedia?.itemId == startItem.itemId ||
                                syncPlayManager.isQueueStartInFlightFor(
                                    startItem.itemId,
                                )
                        if (!isGroupItem) {
                            val localStartPos =
                                initialPositionOverrideMs
                                    ?: if (playbackPosition == 0L) {
                                        startItem.playbackPosition
                                    } else {
                                        playbackPosition
                                    }
                            appScope.launch {
                                syncPlayManager.startPlaybackForItem(
                                    itemId = startItem.itemId,
                                    startPositionMs = localStartPos,
                                )
                            }
                        }
                    }
                }

                val sources =
                    try {
                        repository.getMediaSources(
                            itemId = effectiveItemId,
                            includePath = true,
                            maxStreamingBitrate = requestMaxStreamingBitrate,
                            audioStreamIndex = selectedAudioStreamIndex,
                            mediaSourceId = currentMediaSourceId ?: currentSource?.id,
                            deviceProfile = deviceProfile,
                            enableDirectPlay = enableDirectPlay,
                        )
                    } catch (e: Exception) {
                        Timber.e(e, "Error fetching media sources in initializePlayer")
                        emptyList()
                    }

                val firstSource = sources.firstOrNull()
                currentSource = firstSource
                currentSourceItemId = if (firstSource != null) effectiveItemId else null
                playSessionId = firstSource?.playSessionId ?: startItem.playSessionId
                currentMediaSourceId = firstSource?.id ?: startItem.mediaSourceId

                val isDirectPlay = (firstSource?.supportsDirectPlay == true) && enableDirectPlay
                currentPlayMethod =
                    PlayMethodHelper.determinePlayMethod(
                        supportsDirectPlay = firstSource?.supportsDirectPlay == true,
                        enableDirectPlay = enableDirectPlay,
                        transcodingUrl = firstSource?.transcodingUrl,
                    )

                val effectiveAutoLabel =
                    if (selectedOption.isAuto) {
                        resolveAutoLabel(
                            source = firstSource,
                            effectiveSpeedBps = effectiveSpeedBps,
                            isDirectPlay = isDirectPlay,
                        )
                    } else null

                val targetUri =
                    firstSource?.let { source ->
                        if (
                            currentPlayMethod != PlayMethod.DIRECT_PLAY ||
                                !source.transcodingUrl.isNullOrBlank()
                        ) {
                            StreamUtils.buildStreamUrl(
                                baseUrl = repository.getBaseUrl(),
                                itemId = effectiveItemId,
                                mediaSourceId = source.id,
                                transcodingUrl = source.transcodingUrl,
                                audioStreamIndex = selectedAudioStreamIndex,
                            )
                        } else {
                            source.path.takeIf { it.isNotBlank() }
                        }
                    } ?: startItem.mediaSourceUri
                val initialSubtitles =
                    if ((currentPlayMethod != PlayMethod.DIRECT_PLAY) && (firstSource != null)) {
                        firstSource.mediaStreams
                            .asSequence()
                            .filter {
                                (it.type == org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE) &&
                                    (!it.path.isNullOrBlank())
                            }
                            .map { mediaStream ->
                                ExternalSubtitle(
                                    title = mediaStream.title,
                                    language = mediaStream.language,
                                    uri = mediaStream.path!!.toUri(),
                                    mimeType =
                                        when (mediaStream.codec.lowercase()) {
                                            "subrip",
                                            "srt" -> MimeTypes.APPLICATION_SUBRIP

                                            "webvtt",
                                            "vtt" -> MimeTypes.TEXT_VTT

                                            "ass",
                                            "ssa" -> MimeTypes.TEXT_SSA

                                            else -> MimeTypes.TEXT_VTT
                                        },
                                    isForced = mediaStream.isForced ?: false,
                                    isHearingImpaired = mediaStream.isHearingImpaired ?: false,
                                    isDefault = mediaStream.isDefault ?: false,
                                    codec = mediaStream.codec,
                                    displayTitle = mediaStream.displayTitle,
                                    index = mediaStream.index,
                                )
                            }
                            .toList()
                    } else {
                        startItem.externalSubtitles
                    }
                val updatedStartItem =
                    startItem.copy(
                        mediaSourceId = currentMediaSourceId ?: startItem.mediaSourceId,
                        mediaSourceUri = targetUri,
                        externalSubtitles = initialSubtitles,
                        playSessionId = playSessionId ?: startItem.playSessionId,
                    )

                val streams = firstSource?.mediaStreams ?: emptyList()
                val infoData =
                    firstSource?.let { buildPlaybackInfoData(it, streams) } ?: PlaybackInfoData()

                _uiState.update {
                    it.copy(
                        autoResolvedQualityLabel = effectiveAutoLabel,
                        mediaStreams = streams,
                        playbackInfoData = infoData,
                    )
                }
                updateAvailableAudioTracks()

                val currentSyncState = syncPlayManager.state.value
                val isSyncPlayActive = currentSyncState.isActive
                val initialQueue = mutableListOf<PlayerItem>()
                var activeIndex = 0
                if (!isSyncPlayActive) {
                    window.previousItem?.let { prev ->
                        initialQueue.add(prev)
                        activeIndex = 1
                    }
                }
                initialQueue.add(updatedStartItem)
                if (!isSyncPlayActive) {
                    window.nextItem?.let { next -> initialQueue.add(next) }
                }

                items = initialQueue.toMutableList()
                currentMediaItemIndex = activeIndex

                val isGroupItem =
                    isSyncPlayActive &&
                        (currentSyncState.activeGroupMedia?.itemId == updatedStartItem.itemId ||
                            syncPlayManager.isQueueStartInFlightFor(
                                updatedStartItem.itemId,
                            ))
                if (isGroupItem) {
                    syncPlayBridge.prepareForGroupItemAttach(updatedStartItem.itemId)
                }
                val liveSyncPos =
                    if (isGroupItem) {
                        syncPlayBridge.getLiveExpectedPositionMs()
                            ?: syncPlayManager.getLiveActiveGroupPositionMs(updatedStartItem.itemId)
                    } else null
                val startPosition =
                    liveSyncPos
                        ?: initialPositionOverrideMs
                        ?: if (playbackPosition == 0L) {
                            updatedStartItem.playbackPosition
                        } else {
                            playbackPosition
                        }
                val effectiveAutoPlay =
                    when {
                        isSyncPlayActive && isGroupItem -> syncPlayBridge.shouldBePlaying()
                        isSyncPlayActive -> false
                        else -> autoPlay
                    }
                lastKnownPositionMs = startPosition

                (player as? MPVPlayer)?.setInitialSeekExact(isSyncPlayActive)
                (player as? ExoPlayer)?.setSeekParameters(
                    if (isSyncPlayActive) SeekParameters.EXACT else SeekParameters.DEFAULT,
                )

                player.setMediaItems(
                    initialQueue.map { it.toMediaItem() },
                    activeIndex,
                    startPosition,
                )
                currentPlayingMediaId = updatedStartItem.itemId.toString()
                updateQueueAvailability(updatedStartItem.itemId)
                player.prepare()
                if (effectiveAutoPlay) {
                    player.play()
                } else {
                    player.playWhenReady = false
                }
                if (
                    currentItem.value?.itemId != updatedStartItem.itemId ||
                        loadMetadataJob?.isActive != true
                ) {
                    loadItemMetadata(updatedStartItem.itemId)
                }
                if (
                    !isSyncPlayActive &&
                        updatedStartItem.mediaType == PlayerMediaType.EPISODE &&
                        (currentItem.value?.itemId != updatedStartItem.itemId ||
                            queueRunwayJob == null)
                ) {
                    ensureQueueRunway(updatedStartItem.itemId)
                }
            } finally {
                if (activeInitializeItemId == effectiveItemId) {
                    activeInitializeItemId = null
                }
            }
        }
    }

    fun loadItemMetadata(itemId: UUID) {
        loadMetadataJob?.cancel()
        loadCollectionsJob?.cancel()
        infoNavigationJob?.cancel()
        loadMetadataJob = viewModelScope.launch {
            try {
                val item = repository.getItem(itemId)
                if (item != null) {
                    val isFav = item.favorite
                    var isSeasonsError = false
                    val seasons: List<FindroidSeason> =
                        if (item is FindroidEpisode) {
                            try {
                                repository.getSeasons(seriesId = item.seriesId).also {
                                    playlistManager.cacheSeasons(it)
                                    updateQueueAvailability()
                                }
                            } catch (e: Exception) {
                                if (e !is CancellationException) {
                                    Timber.e(e, "Error loading seasons for series ${item.seriesId}")
                                    isSeasonsError = true
                                }
                                emptyList()
                            }
                        } else {
                            emptyList()
                        }
                    var isEpisodesError = false
                    val episodes: List<FindroidEpisode> =
                        if (item is FindroidEpisode) {
                            try {
                                repository.getEpisodes(
                                    seriesId = item.seriesId,
                                    seasonId = item.seasonId,
                                )
                            } catch (e: Exception) {
                                if (e !is CancellationException) {
                                    Timber.e(
                                        e,
                                        "Error loading episodes for season ${item.seasonId}",
                                    )
                                    isEpisodesError = true
                                }
                                emptyList()
                            }
                        } else {
                            emptyList()
                        }
                    val selectedOption = _uiState.value.selectedQuality
                    val itemSource = currentSource?.takeIf { currentSourceItemId == itemId }
                    val isExternalAudio =
                        selectedAudioStreamIndex?.let { idx ->
                            itemSource?.mediaStreams?.firstOrNull { it.index == idx }?.isExternal ==
                                true
                        } ?: false
                    val enableDirectPlay =
                        (selectedOption.isOriginal || selectedOption.isAuto) && !isExternalAudio
                    val bitrates =
                        StreamUtils.computePlaybackBitrates(
                            selectedQuality = selectedOption,
                            settingMaxBitrateKbps =
                                appPreferences.getValue(appPreferences.castMaxBitrateKbps),
                            measuredSpeedBps = sessionMeasuredSpeedBps,
                        )
                    val requestMaxStreamingBitrate =
                        if (enableDirectPlay) null else bitrates.maxStreamingBitrate
                    val activeSource =
                        itemSource
                            ?: run {
                                val deviceProfile =
                                    DeviceCodecCapabilities.createDeviceProfile(
                                        maxBitrate = bitrates.maxStreamingBitrate,
                                        maxStaticBitrate = bitrates.maxStaticBitrate,
                                        maxWidth = selectedOption.maxWidth,
                                        maxHeight = selectedOption.maxHeight,
                                    )
                                val mediaSources =
                                    try {
                                        repository.getMediaSources(
                                            itemId = itemId,
                                            includePath = true,
                                            maxStreamingBitrate = requestMaxStreamingBitrate,
                                            audioStreamIndex = selectedAudioStreamIndex,
                                            mediaSourceId = currentMediaSourceId,
                                            deviceProfile = deviceProfile,
                                            enableDirectPlay = enableDirectPlay,
                                        )
                                    } catch (_: Exception) {
                                        emptyList()
                                    }
                                val firstSource = mediaSources.firstOrNull()
                                currentSource = firstSource
                                currentSourceItemId = if (firstSource != null) itemId else null
                                playSessionId = firstSource?.playSessionId
                                currentMediaSourceId = firstSource?.id
                                currentPlayMethod =
                                    PlayMethodHelper.determinePlayMethod(
                                        supportsDirectPlay =
                                            firstSource?.supportsDirectPlay == true,
                                        enableDirectPlay = enableDirectPlay,
                                        transcodingUrl = firstSource?.transcodingUrl,
                                    )
                                if (
                                    playbackManager.isReporting &&
                                        playbackManager.currentItemId == itemId
                                ) {
                                    playbackManager.updateActiveSessionParameters(
                                        playSessionId = playSessionId,
                                        mediaSourceId = currentMediaSourceId,
                                        playMethod = currentPlayMethod,
                                        itemId = itemId,
                                    )
                                }
                                firstSource
                            }

                    if (
                        reloadStreamJob?.isActive != true &&
                            currentPlayMethod != PlayMethod.DIRECT_PLAY &&
                            activeSource != null &&
                            !activeSource.transcodingUrl.isNullOrBlank()
                    ) {
                        val currentItemObj = items.firstOrNull { it.itemId == itemId }
                        val expectedStreamUrl =
                            StreamUtils.buildStreamUrl(
                                baseUrl = repository.getBaseUrl(),
                                itemId = itemId,
                                mediaSourceId = activeSource.id,
                                transcodingUrl = activeSource.transcodingUrl,
                                audioStreamIndex = selectedAudioStreamIndex,
                            )
                        if (
                            currentItemObj != null &&
                                expectedStreamUrl.isNotBlank() &&
                                streamUrlsDifferIgnoringSession(
                                    currentItemObj.mediaSourceUri,
                                    expectedStreamUrl,
                                )
                        ) {
                            reloadMediaStream()
                        }
                    }

                    val suggestions =
                        try {
                            repository.getSuggestions(forceRefresh = false)
                        } catch (_: Exception) {
                            emptyList()
                        }
                    val show: FindroidShow? =
                        if (item is FindroidEpisode) {
                            try {
                                repository.getShow(item.seriesId)
                            } catch (_: Exception) {
                                null
                            }
                        } else {
                            null
                        }
                    val collectionTargetId =
                        when (item) {
                            is FindroidEpisode -> item.seriesId
                            is FindroidMovie -> item.id
                            else -> null
                        }
                    val people: List<FindroidItemPerson> =
                        when (item) {
                            is FindroidMovie -> item.people
                            is FindroidEpisode -> {
                                item.people.ifEmpty { show?.people ?: emptyList() }
                            }

                            else -> emptyList()
                        }
                    val streams = activeSource?.mediaStreams ?: emptyList()
                    val infoData =
                        activeSource?.let { buildPlaybackInfoData(it, streams) }
                            ?: _uiState.value.playbackInfoData
                    _uiState.update {
                        it.copy(
                            isFavorite = isFav,
                            seasons = seasons,
                            selectedSeasonId = (item as? FindroidEpisode)?.seasonId,
                            seasonEpisodes = episodes,
                            isLoadingEpisodes = false,
                            isSeasonLoadError = isSeasonsError,
                            isSeasonEpisodesError = isEpisodesError,
                            currentEpisodeId = (item as? FindroidEpisode)?.id,
                            seriesId = (item as? FindroidEpisode)?.seriesId,
                            mediaStreams = streams,
                            playbackInfoData = infoData,
                            suggestions = suggestions,
                            currentItem = item,
                            currentItemPeople = people,
                            currentShow = show,
                            currentItemCollections = emptyList(),
                            infoBackStack = emptyList(),
                            isLoadingInfoDestination = false,
                        )
                    }
                    updateAvailableAudioTracks()
                    autoSelectDefaultSubtitleIfNeeded(player.currentTracks)
                    if (collectionTargetId != null) {
                        loadCollectionsJob = viewModelScope.launch {
                            val collections = loadCollectionsForItem(collectionTargetId)
                            _uiState.update { state ->
                                if (state.currentItem?.id == item.id) {
                                    state.copy(currentItemCollections = collections)
                                } else {
                                    state
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Timber.e(e, "Error loading item metadata for player")
                }
            }
        }
    }

    /** Retries loading seasons and initial episodes for the current TV series. */
    fun retryLoadSeasons() {
        val series = _uiState.value.seriesId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingEpisodes = true, isSeasonLoadError = false) }
            try {
                val seasons = repository.getSeasons(seriesId = series)
                val activeSeasonId = _uiState.value.selectedSeasonId ?: seasons.firstOrNull()?.id
                _uiState.update {
                    it.copy(
                        seasons = seasons,
                        selectedSeasonId = activeSeasonId,
                        isSeasonLoadError = false,
                    )
                }
                if (activeSeasonId != null) {
                    selectSeason(activeSeasonId)
                } else {
                    _uiState.update { it.copy(isLoadingEpisodes = false) }
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Timber.e(e, "Error retrying seasons load for series $series")
                    _uiState.update { it.copy(isLoadingEpisodes = false, isSeasonLoadError = true) }
                }
            }
        }
    }

    private suspend fun loadCollectionsForItem(itemId: UUID): List<PlayerCollectionSection> {
        return try {
            val boxSets = repository.getItemCollections(itemId)
            if (boxSets.isEmpty()) return emptyList()
            coroutineScope {
                boxSets
                    .map { boxSet ->
                        async {
                            val sectionItems =
                                try {
                                    repository
                                        .getItems(
                                            parentId = boxSet.id,
                                            sortBy = SortBy.RELEASE_DATE,
                                        )
                                        .filter {
                                            it is FindroidMovie ||
                                                it is FindroidShow ||
                                                it is FindroidEpisode
                                        }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    emptyList()
                                }
                            if (sectionItems.isEmpty()) {
                                null
                            } else {
                                PlayerCollectionSection(
                                    id = boxSet.id,
                                    name = boxSet.name,
                                    items = sectionItems,
                                )
                            }
                        }
                    }
                    .awaitAll()
                    .filterNotNull()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "Error loading collections for item $itemId")
            emptyList()
        }
    }

    /**
     * Loads the details and server-available media items for a selected cast or crew member.
     *
     * @param personId Unique [UUID] of the person to inspect.
     */
    fun selectPerson(personId: UUID) {
        infoNavigationJob?.cancel()
        infoNavigationJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingInfoDestination = true) }
            try {
                val (person, personItems) =
                    coroutineScope {
                        val personDeferred = async { repository.getPerson(personId) }
                        val itemsDeferred = async {
                            repository.getPersonItems(
                                personIds = listOf(personId),
                                includeTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                                recursive = true,
                            )
                        }
                        personDeferred.await() to itemsDeferred.await()
                    }
                _uiState.update { state ->
                    state.copy(
                        infoBackStack =
                            state.infoBackStack +
                                PlayerInfoDestination.Person(
                                    person = person,
                                    items = personItems,
                                ),
                        isLoadingInfoDestination = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error loading person $personId")
                _uiState.update { it.copy(isLoadingInfoDestination = false) }
            }
        }
    }

    /** Loads and pushes an in-player media info view for [item] onto [UiState.infoBackStack]. */
    fun selectInfoItem(item: FindroidItem) {
        val stateSnapshot = _uiState.value
        val currentDisplayedMediaId =
            if (stateSnapshot.infoBackStack.isEmpty()) {
                stateSnapshot.currentItem?.id
            } else {
                (stateSnapshot.infoBackStack.lastOrNull() as? PlayerInfoDestination.MediaItem)
                    ?.item
                    ?.id
            }
        if (item.id == currentDisplayedMediaId) return

        infoNavigationJob?.cancel()
        infoNavigationJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingInfoDestination = true) }
            try {
                val hydrated =
                    try {
                        when (item) {
                            is FindroidMovie -> repository.getMovie(item.id)
                            is FindroidShow -> repository.getShow(item.id)
                            is FindroidEpisode -> repository.getEpisode(item.id)
                            else -> repository.getItem(item.id) ?: item
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        item
                    }
                val collectionTargetId =
                    when (hydrated) {
                        is FindroidEpisode -> hydrated.seriesId
                        else -> hydrated.id
                    }
                val collections = loadCollectionsForItem(collectionTargetId)
                val people =
                    when (hydrated) {
                        is FindroidMovie -> hydrated.people
                        is FindroidShow -> hydrated.people
                        is FindroidEpisode -> hydrated.people
                        else -> emptyList()
                    }
                _uiState.update { state ->
                    state.copy(
                        infoBackStack =
                            state.infoBackStack +
                                PlayerInfoDestination.MediaItem(
                                    item = hydrated,
                                    people = people,
                                    collections = collections,
                                ),
                        isLoadingInfoDestination = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error loading info item ${item.id}")
                _uiState.update { it.copy(isLoadingInfoDestination = false) }
            }
        }
    }

    /** Pops the active destination from [UiState.infoBackStack]. */
    fun popInfoDestination() {
        infoNavigationJob?.cancel()
        _uiState.update { state ->
            state.copy(
                infoBackStack =
                    if (state.infoBackStack.isNotEmpty()) state.infoBackStack.dropLast(1)
                    else emptyList(),
                isLoadingInfoDestination = false,
            )
        }
    }

    /** Starts playback of an item inspected inside the player info sheet. */
    fun playInfoItem(item: FindroidItem) {
        infoNavigationJob?.cancel()
        _uiState.update { it.copy(infoBackStack = emptyList(), isLoadingInfoDestination = false) }
        if (item is FindroidEpisode) {
            playEpisode(item)
            return
        }
        val syncState = syncPlayManager.state.value
        if (syncState.isActive) {
            viewModelScope.launch {
                val targetItemId =
                    when (item) {
                        is FindroidShow -> {
                            val nextUpId = runCatching {
                                repository
                                    .getNextUp(item.id)
                                    .firstOrNull { !it.missing && it.canPlay }
                                    ?.id
                            }
                                .getOrNull()
                            nextUpId
                                ?: runCatching {
                                    val seasons =
                                        repository
                                            .getSeasons(item.id)
                                            .sortedWith(
                                                compareBy<FindroidSeason> {
                                                        it.indexNumber == 0
                                                    }
                                                    .thenBy { it.indexNumber },
                                            )
                                    var firstEpisodeId: UUID? = null
                                    for (season in seasons) {
                                        val episode =
                                            repository
                                                .getEpisodes(
                                                    seriesId = item.id,
                                                    seasonId = season.id,
                                                )
                                                .firstOrNull { !it.missing && it.canPlay }
                                        if (episode != null) {
                                            firstEpisodeId = episode.id
                                            break
                                        }
                                    }
                                    firstEpisodeId
                                }
                                    .getOrNull()
                        }

                        else -> item.id
                    } ?: return@launch
                val existingEntry = syncState.queue.firstOrNull { it.itemId == targetItemId }
                if (existingEntry != null) {
                    syncPlayManager.requestSetPlaylistItem(existingEntry.playlistItemId)
                } else {
                    syncPlayManager.startPlaybackForItem(
                        itemId = targetItemId,
                        startPositionMs = 0L,
                    )
                }
            }
            return
        }
        val itemKind =
            when (item) {
                is FindroidMovie -> BaseItemKind.MOVIE.serialName
                is FindroidShow -> BaseItemKind.SERIES.serialName
                else -> ""
            }
        initializePlayer(
            itemId = item.id,
            itemKind = itemKind,
            startFromBeginning = false,
        )
    }

    /**
     * Updates the requested video quality preset and reloads the active playback stream.
     *
     * @param quality Selected [VideoQualityOption].
     */
    fun selectVideoQuality(quality: VideoQualityOption) {
        _uiState.update { it.copy(selectedQuality = quality) }
        reloadMediaStream()
        syncQueueMediaItemsWithQuality(quality)
    }

    /**
     * Refreshes auto quality by re-running the network speed test and adapting playback bitrate.
     */
    fun refreshAutoQuality() {
        if (_uiState.value.isSpeedTesting) return
        reloadMediaStream()
        syncQueueMediaItemsWithQuality(_uiState.value.selectedQuality)
    }

    /**
     * Selects an audio track by Jellyfin stream index. If in Direct Play and the track is internal,
     * switches tracks at player level. Otherwise, requests a new transcoded or direct stream from
     * Jellyfin.
     *
     * @param streamIndex The audio stream index from Jellyfin media streams.
     */
    fun selectAudioTrack(streamIndex: Int) {
        val streams = currentSource?.mediaStreams?.ifEmpty { null } ?: _uiState.value.mediaStreams
        val targetStream = streams.firstOrNull {
            it.type == org.jellyfin.sdk.model.api.MediaStreamType.AUDIO && it.index == streamIndex
        }

        val isDirectPlay = currentPlayMethod == PlayMethod.DIRECT_PLAY
        val internalStreams = streams.filter {
            it.type == org.jellyfin.sdk.model.api.MediaStreamType.AUDIO && !it.isExternal
        }
        val targetInternalIndex = internalStreams.indexOfFirst { it.index == streamIndex }

        if (isDirectPlay && targetStream?.isExternal != true && targetInternalIndex >= 0) {
            selectedAudioStreamIndex = streamIndex
            switchToTrack(C.TRACK_TYPE_AUDIO, targetInternalIndex)
            updateAvailableAudioTracks()
            autoSelectDefaultSubtitleIfNeeded(player.currentTracks)
        } else {
            selectedAudioStreamIndex = streamIndex
            _uiState.update {
                it.copy(
                    selectedAudioStreamIndex = streamIndex,
                    selectedExternalAudioStreamIndex = streamIndex,
                )
            }
            reloadMediaStream()
        }
    }

    fun updateAvailableAudioTracks() {
        val streams = currentSource?.mediaStreams?.ifEmpty { null } ?: _uiState.value.mediaStreams
        val audioStreams = streams.filter {
            it.type == org.jellyfin.sdk.model.api.MediaStreamType.AUDIO
        }

        if (audioStreams.isNotEmpty()) {
            val isDirect = currentPlayMethod == PlayMethod.DIRECT_PLAY
            val currentActiveIndex: Int? =
                selectedAudioStreamIndex
                    ?: if (!isDirect) {
                        currentSource?.transcodingUrl?.let { url ->
                            url.toUri().let { uri ->
                                uri.queryParameterNames
                                    .firstOrNull {
                                        it.equals("AudioStreamIndex", ignoreCase = true)
                                    }
                                    ?.let { uri.getQueryParameter(it)?.toIntOrNull() }
                            }
                        }
                    } else {
                        val internalSelectedIdx =
                            player.currentTracks.groups
                                .asSequence()
                                .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
                                .indexOfFirst { it.isSelected }
                        if (internalSelectedIdx >= 0) {
                            val internalStreams = audioStreams.filter { !it.isExternal }
                            internalStreams.getOrNull(internalSelectedIdx)?.index
                        } else null
                    }
                    ?: audioStreams.firstOrNull { it.isDefault == true }?.index
                    ?: audioStreams.firstOrNull()?.index

            if (selectedAudioStreamIndex == null && currentActiveIndex != null) {
                selectedAudioStreamIndex = currentActiveIndex
            }

            val tracks = audioStreams.mapIndexed { idx, stream ->
                val streamIdx = stream.index ?: idx
                val isSelected = streamIdx == currentActiveIndex
                val isDefault =
                    stream.isDefault == true ||
                        stream.title.contains(
                            "default",
                            ignoreCase = true,
                        ) ||
                        stream.displayTitle?.contains("default", ignoreCase = true) == true
                Track(
                    id = streamIdx,
                    label = stream.title.takeIf { it.isNotBlank() } ?: stream.displayTitle,
                    language = stream.language,
                    codec = stream.codec,
                    selected = isSelected,
                    supported = true,
                    isExternal = stream.isExternal,
                    isForced = stream.isForced,
                    isHearingImpaired = stream.isHearingImpaired,
                    isDefault = isDefault,
                    channelLayout = stream.channelLayout,
                    channelCount = stream.channels,
                    type = C.TRACK_TYPE_AUDIO,
                )
            }
            _uiState.update {
                it.copy(
                    availableAudioTracks = tracks,
                    selectedAudioStreamIndex = currentActiveIndex,
                    selectedExternalAudioStreamIndex = currentActiveIndex,
                )
            }
        } else {
            val exoplayerAudioTracks =
                player.currentTracks.groups
                    .asSequence()
                    .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
                    .mapIndexed { idx, group -> TrackFormatter.toTrack(group, idx + 1) }
                    .toList()
            _uiState.update { it.copy(availableAudioTracks = exoplayerAudioTracks) }
        }
    }

    private fun resolveVideoHdrFlags(tracks: Tracks): Pair<Boolean, Boolean> {
        if (isMpv) {
            val mode = (player as? MPVPlayer)?.videoOutputState?.value?.outputMode
            val isHdr = mode == MpvHdrOutputMode.HDR10 || mode == MpvHdrOutputMode.HLG
            val isPq = mode == MpvHdrOutputMode.HDR10
            return isHdr to isPq
        }
        var isHdr = false
        var isPq = false
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO || !group.isSelected) continue
            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSelected(trackIndex)) continue
                val transfer =
                    group.getTrackFormat(trackIndex).colorInfo?.colorTransfer ?: Format.NO_VALUE
                if (isHdrColorTransfer(transfer)) {
                    isHdr = true
                    if (transfer == C.COLOR_TRANSFER_ST2084) {
                        isPq = true
                    }
                }
            }
        }
        return isHdr to isPq
    }

    override fun onTracksChanged(tracks: Tracks) {
        val (hdrActive, hdrPq) = resolveVideoHdrFlags(tracks)
        _uiState.update { state ->
            if (state.isHdrContent == hdrActive && state.isHdrPq == hdrPq) {
                state
            } else {
                state.copy(isHdrContent = hdrActive, isHdrPq = hdrPq)
            }
        }
        updateAvailableAudioTracks()
        if (playbackManager.isReporting) {
            updatePlaybackProgress()
        }
        val pendingId = pendingExternalSubtitleId
        val pendingName = pendingExternalSubtitleFileName
        if (pendingId != null || pendingName != null) {
            val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
            val targetIndex = textGroups.indexOfFirst { group ->
                val format = group.mediaTrackGroup.getFormat(0)
                (pendingId != null && format.id == pendingId) ||
                    (pendingName != null && format.label == pendingName)
            }
            if (targetIndex != -1) {
                pendingExternalSubtitleId = null
                pendingExternalSubtitleFileName = null
                Timber.i("Selecting newly loaded external subtitle track at index $targetIndex")
                switchToTrack(C.TRACK_TYPE_TEXT, targetIndex)
                return
            }
        }
        autoSelectDefaultSubtitleIfNeeded(tracks)
    }

    private fun autoSelectDefaultSubtitleIfNeeded(tracks: Tracks) {
        val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
        val pendingSubtitleIndex = pendingInitialSubtitleStreamIndex
        if (pendingSubtitleIndex != null && (textGroups.isNotEmpty() || pendingSubtitleIndex < 0)) {
            pendingInitialSubtitleStreamIndex = null
            hasAttemptedDefaultSubtitleSelection = true
            applySubtitleStreamIndex(pendingSubtitleIndex)
            return
        }

        if (hasAttemptedDefaultSubtitleSelection) return
        if (textGroups.isEmpty()) return

        if (textGroups.any { it.isSelected }) {
            hasAttemptedDefaultSubtitleSelection = true
            return
        }

        val subtitleStreams =
            _uiState.value.mediaStreams.filter {
                it.type == org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE
            }

        val defaultIndex =
            textGroups
                .indexOfFirst { group ->
                    val format = group.mediaTrackGroup.getFormat(0)
                    val isExoDefault = (format.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0
                    val isExoForced = (format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0
                    isExoDefault || isExoForced
                }
                .takeIf { it != -1 }
                ?: textGroups.indices.firstOrNull { idx ->
                    val matchedStream = subtitleStreams.getOrNull(idx)
                    matchedStream?.isDefault == true || matchedStream?.isForced == true
                }

        if (defaultIndex != null && defaultIndex in textGroups.indices) {
            hasAttemptedDefaultSubtitleSelection = true
            Timber.i("Auto-selecting default subtitle track at index $defaultIndex")
            switchToTrack(C.TRACK_TYPE_TEXT, defaultIndex)
        }
    }

    private fun reloadMediaStream(targetInternalTrackIndex: Int? = null) {
        val currentMediaId = player.currentMediaItem?.mediaId ?: return
        val itemId = UUID.fromString(currentMediaId)

        val playerPos = player.currentPosition
        val currentPositionMs =
            when {
                playerPos > 0L -> playerPos
                lastKnownPositionMs > 0L -> lastKnownPositionMs
                else -> playerPos.coerceAtLeast(0L)
            }
        lastKnownPositionMs = currentPositionMs

        val playerDuration = player.duration
        val durationMs =
            when {
                playerDuration > 0L -> playerDuration
                lastKnownDurationMs > 0L -> lastKnownDurationMs
                else -> playerDuration
            }
        if (durationMs > 0L) {
            lastKnownDurationMs = durationMs
        }

        val currentReloadGen = ++reloadStreamGeneration
        reloadStreamJob?.cancel()
        if (syncPlayManager.state.value.isActive) {
            syncPlayBridge.onLocalStreamReloadStarted(currentPositionMs)
        }
        reloadStreamJob = viewModelScope.launch {
            if (_uiState.value.selectedQuality.isAuto) {
                _uiState.update { it.copy(isSpeedTesting = true) }
            }
            var streamSwapDispatched = false
            try {
                val selectedOption = _uiState.value.selectedQuality

                // Save quality preference if "remember quality" is enabled
                if (appPreferences.getValue(appPreferences.playerRememberQuality)) {
                    appPreferences.setValue(
                        activeQualityPreference(),
                        selectedOption.toPreferenceKey(),
                    )
                }

                // If AUTO, run speedtest to measure network bitrate
                val autoMeasuredBitrate =
                    if (selectedOption.isAuto) {
                        NetworkSpeedUtils.measureNetworkSpeed(jellyfinApi)
                    } else null
                if (autoMeasuredBitrate != null) {
                    sessionMeasuredSpeedBps = autoMeasuredBitrate
                }

                val speedBps = autoMeasuredBitrate ?: 15_000_000
                val settingMaxBitrateKbps =
                    appPreferences.getValue(appPreferences.castMaxBitrateKbps)
                val maxTranscodeBitrateBps =
                    (settingMaxBitrateKbps * 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                val effectiveSpeedBps =
                    if (maxTranscodeBitrateBps > 0) minOf(speedBps, maxTranscodeBitrateBps)
                    else speedBps

                val isExternalAudio =
                    selectedAudioStreamIndex?.let { idx ->
                        currentSource?.mediaStreams?.firstOrNull { it.index == idx }?.isExternal ==
                            true
                    } ?: false

                val enableDirectPlay =
                    (selectedOption.isOriginal || selectedOption.isAuto) && !isExternalAudio

                val bitrates =
                    StreamUtils.computePlaybackBitrates(
                        selectedQuality = selectedOption,
                        settingMaxBitrateKbps = settingMaxBitrateKbps,
                        measuredSpeedBps = autoMeasuredBitrate ?: sessionMeasuredSpeedBps,
                    )
                val requestMaxStreamingBitrate =
                    if (enableDirectPlay) null else bitrates.maxStreamingBitrate

                val deviceProfile =
                    DeviceCodecCapabilities.createDeviceProfile(
                        maxBitrate = bitrates.maxStreamingBitrate,
                        maxStaticBitrate = bitrates.maxStaticBitrate,
                        maxWidth = selectedOption.maxWidth,
                        maxHeight = selectedOption.maxHeight,
                    )

                val previousPlaySessionId = playSessionId
                val previousMediaSourceId = currentMediaSourceId

                val sources =
                    repository.getMediaSources(
                        itemId = itemId,
                        includePath = true,
                        maxStreamingBitrate = requestMaxStreamingBitrate,
                        audioStreamIndex = selectedAudioStreamIndex,
                        mediaSourceId = currentMediaSourceId ?: currentSource?.id,
                        deviceProfile = deviceProfile,
                        enableDirectPlay = enableDirectPlay,
                    )
                val newSource = sources.firstOrNull() ?: return@launch
                currentSource = newSource
                currentSourceItemId = itemId
                playSessionId = newSource.playSessionId
                currentMediaSourceId = newSource.id

                resetPlaybackStatsHistory()
                val isDirectPlay = newSource.supportsDirectPlay && enableDirectPlay
                currentPlayMethod =
                    PlayMethodHelper.determinePlayMethod(
                        supportsDirectPlay = newSource.supportsDirectPlay,
                        enableDirectPlay = enableDirectPlay,
                        transcodingUrl = newSource.transcodingUrl,
                    )

                val newStreamUrl =
                    if (
                        currentPlayMethod != PlayMethod.DIRECT_PLAY ||
                            !newSource.transcodingUrl.isNullOrBlank()
                    ) {
                        StreamUtils.buildStreamUrl(
                            baseUrl = repository.getBaseUrl(),
                            itemId = itemId,
                            mediaSourceId = newSource.id,
                            transcodingUrl = newSource.transcodingUrl,
                            audioStreamIndex = selectedAudioStreamIndex,
                        )
                    } else {
                        newSource.path
                    }
                if (newStreamUrl.isBlank()) return@launch

                val effectiveAutoLabel =
                    if (selectedOption.isAuto) {
                        resolveAutoLabel(
                            source = newSource,
                            effectiveSpeedBps = effectiveSpeedBps,
                            isDirectPlay = isDirectPlay,
                        )
                    } else null

                val streams = newSource.mediaStreams
                val infoData = buildPlaybackInfoData(newSource, streams)

                _uiState.update {
                    it.copy(
                        autoResolvedQualityLabel = effectiveAutoLabel,
                        mediaStreams = streams,
                        playbackInfoData = infoData,
                    )
                }
                updateAvailableAudioTracks()

                val currentItemObj = items.firstOrNull { it.itemId == itemId } ?: return@launch
                val updatedSubtitles =
                    if (currentPlayMethod != PlayMethod.DIRECT_PLAY) {
                        newSource.mediaStreams
                            .asSequence()
                            .filter {
                                it.type == org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE &&
                                    !it.path.isNullOrBlank()
                            }
                            .map { mediaStream ->
                                ExternalSubtitle(
                                    title = mediaStream.title,
                                    language = mediaStream.language,
                                    uri = mediaStream.path!!.toUri(),
                                    mimeType =
                                        when (mediaStream.codec.lowercase()) {
                                            "subrip",
                                            "srt" -> MimeTypes.APPLICATION_SUBRIP

                                            "webvtt",
                                            "vtt" -> MimeTypes.TEXT_VTT

                                            "ass",
                                            "ssa" -> MimeTypes.TEXT_SSA

                                            else -> MimeTypes.TEXT_VTT
                                        },
                                    isForced = mediaStream.isForced ?: false,
                                    isHearingImpaired = mediaStream.isHearingImpaired ?: false,
                                    isDefault = mediaStream.isDefault ?: false,
                                    codec = mediaStream.codec,
                                    displayTitle = mediaStream.displayTitle,
                                    index = mediaStream.index,
                                )
                            }
                            .toList()
                    } else {
                        currentItemObj.externalSubtitles
                    }
                val updatedItem =
                    currentItemObj.copy(
                        mediaSourceId = newSource.id,
                        mediaSourceUri = newStreamUrl,
                        externalSubtitles = updatedSubtitles,
                        playSessionId = newSource.playSessionId,
                    )

                val currentItemIndex = items.indexOf(currentItemObj)
                if (currentItemIndex >= 0) {
                    items[currentItemIndex] = updatedItem
                }
                currentItem.value = updatedItem

                // Preserve currently active subtitle track across stream reload
                val currentTextGroups =
                    player.currentTracks.groups.filter {
                        it.type == C.TRACK_TYPE_TEXT && it.isSupported
                    }
                val selectedTextGroup = currentTextGroups.firstOrNull { it.isSelected }
                val selectedSubFormat = selectedTextGroup?.mediaTrackGroup?.getFormat(0)
                if (selectedSubFormat != null) {
                    pendingExternalSubtitleId = selectedSubFormat.id
                    pendingExternalSubtitleFileName = selectedSubFormat.label
                }

                val baseMediaItem = updatedItem.toMediaItem()
                val finalMediaItem =
                    if (loadedExternalSubtitles.isNotEmpty()) {
                        val currentConfigs =
                            baseMediaItem.localConfiguration?.subtitleConfigurations ?: emptyList()
                        val externalConfigs = loadedExternalSubtitles.map { sub ->
                            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(sub.file))
                                .setId(sub.id)
                                .setMimeType(sub.mimeType)
                                .setLabel(sub.displayName)
                                .setLanguage("und")
                                .build()
                        }
                        baseMediaItem
                            .buildUpon()
                            .setSubtitleConfigurations(currentConfigs + externalConfigs)
                            .build()
                    } else {
                        baseMediaItem
                    }

                val isSyncPlayActive = syncPlayManager.state.value.isActive
                val waitingForReloadHandshake =
                    isSyncPlayActive && syncPlayBridge.isWaitingForReloadReady()
                val targetResumePosMs =
                    if (isSyncPlayActive) {
                        syncPlayBridge.getReloadTargetPositionMs(currentPositionMs)
                    } else {
                        currentPositionMs
                    }
                val shouldResumePlay =
                    when {
                        waitingForReloadHandshake -> false
                        isSyncPlayActive -> syncPlayBridge.shouldBePlaying()
                        else -> playWhenReady
                    }

                (player as? MPVPlayer)?.setInitialSeekExact(isSyncPlayActive)
                (player as? ExoPlayer)?.setSeekParameters(
                    if (isSyncPlayActive) SeekParameters.EXACT else SeekParameters.DEFAULT,
                )

                streamSwapDispatched = true
                suppressSameItemTransitionForMediaId = itemId.toString()
                syncPlayBridge.onLocalStreamSwapDispatched()
                player.setMediaItem(finalMediaItem, targetResumePosMs)
                player.prepare()
                if (shouldResumePlay) player.play() else player.playWhenReady = false

                targetInternalTrackIndex?.let { switchToTrack(C.TRACK_TYPE_AUDIO, it) }

                if (!playbackManager.isReporting || playbackManager.currentItemId != itemId) {
                    playbackManager.startSession(
                        itemId = itemId,
                        positionMs = targetResumePosMs,
                        playMethod = currentPlayMethod,
                        mediaSourceId = currentMediaSourceId,
                        playSessionId = playSessionId,
                        previousDurationMs = durationMs,
                        previousPositionMs = currentPositionMs,
                    )
                } else {
                    playbackManager.switchStreamSession(
                        itemId = itemId,
                        positionMs = targetResumePosMs,
                        newPlaySessionId = playSessionId,
                        newMediaSourceId = currentMediaSourceId,
                        newPlayMethod = currentPlayMethod,
                        oldPlaySessionId = previousPlaySessionId,
                        oldMediaSourceId = previousMediaSourceId,
                    )
                    updatePlaybackProgress()
                }
                if (player.isPlaying) {
                    startPlaybackProgressJob()
                }
            } catch (e: Exception) {
                Timber.e(e, "Error reloading media stream")
            } finally {
                if (!streamSwapDispatched && currentReloadGen == reloadStreamGeneration) {
                    syncPlayBridge.onLocalStreamReloadAborted()
                }
                _uiState.update { it.copy(isSpeedTesting = false) }
            }
        }
    }

    private fun syncQueueMediaItemsWithQuality(targetQuality: VideoQualityOption) {
        syncQueueJob?.cancel()
        syncQueueJob = viewModelScope.launch {
            try {
                val settingMaxBitrateKbps =
                    appPreferences.getValue(appPreferences.castMaxBitrateKbps)
                val enableDirectPlay = targetQuality.isOriginal || targetQuality.isAuto
                val bitrates =
                    StreamUtils.computePlaybackBitrates(
                        selectedQuality = targetQuality,
                        settingMaxBitrateKbps = settingMaxBitrateKbps,
                        measuredSpeedBps = sessionMeasuredSpeedBps,
                    )
                val requestMaxStreamingBitrate =
                    if (enableDirectPlay) null else bitrates.maxStreamingBitrate
                val deviceProfile =
                    DeviceCodecCapabilities.createDeviceProfile(
                        maxBitrate = bitrates.maxStreamingBitrate,
                        maxStaticBitrate = bitrates.maxStaticBitrate,
                        maxWidth = targetQuality.maxWidth,
                        maxHeight = targetQuality.maxHeight,
                    )

                val currentIndex = player.currentMediaItemIndex
                val queueIndices =
                    items.indices
                        .filter { it != currentIndex }
                        .sortedWith { a, b ->
                            when {
                                a == currentIndex + 1 -> -1
                                b == currentIndex + 1 -> 1
                                a > currentIndex && b < currentIndex -> -1
                                a < currentIndex && b > currentIndex -> 1
                                a > currentIndex -> a.compareTo(b)
                                else -> b.compareTo(a)
                            }
                        }

                for (idx in queueIndices) {
                    val currentItemAtIndex = items.getOrNull(idx) ?: continue
                    val oldSessionId = currentItemAtIndex.playSessionId
                    val resolvedItem =
                        playlistManager.resolvePlayerItem(
                            itemId = currentItemAtIndex.itemId,
                            playbackPosition = currentItemAtIndex.playbackPosition,
                            maxStreamingBitrate = requestMaxStreamingBitrate,
                            deviceProfile = deviceProfile,
                            enableDirectPlay = enableDirectPlay,
                        ) ?: continue

                    if (idx in items.indices) {
                        items[idx] = resolvedItem
                        try {
                            player.replaceMediaItem(idx, resolvedItem.toMediaItem())
                        } catch (e: Exception) {
                            Timber.e(e, "Error replacing media item in player at index $idx")
                        }
                        if (oldSessionId != null && oldSessionId != resolvedItem.playSessionId) {
                            playbackManager.stopStreamSession(
                                itemId = currentItemAtIndex.itemId,
                                positionMs = 0L,
                                mediaSourceId = currentItemAtIndex.mediaSourceId,
                                playSessionId = oldSessionId,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Error syncing queue media items with quality")
            }
        }
    }

    private fun streamUrlsDifferIgnoringSession(urlA: String, urlB: String): Boolean {
        if (urlA == urlB) return false
        return try {
            val uriA = urlA.toUri()
            val uriB = urlB.toUri()
            if (
                uriA.scheme != uriB.scheme ||
                    uriA.authority != uriB.authority ||
                    uriA.path != uriB.path
            ) {
                return true
            }
            fun normalizedQuery(uri: Uri): List<Pair<String, String?>> =
                uri.queryParameterNames
                    .asSequence()
                    .mapNotNull { key ->
                        key.lowercase().takeUnless { it == "playsessionid" || it == "api_key" }
                    }
                    .distinct()
                    .sorted()
                    .map { lowerKey ->
                        val origKey =
                            uri.queryParameterNames.first { it.equals(lowerKey, ignoreCase = true) }
                        lowerKey to uri.getQueryParameter(origKey)
                    }
                    .toList()
            normalizedQuery(uriA) != normalizedQuery(uriB)
        } catch (_: Exception) {
            true
        }
    }

    private fun resolveAutoLabel(
        source: FindroidSource?,
        effectiveSpeedBps: Int,
        isDirectPlay: Boolean,
    ): String {
        if (isDirectPlay)
            return application.getString(CoreR.string.quality_auto_original_direct_play)
        val videoStream =
            source?.mediaStreams?.firstOrNull {
                it.type == org.jellyfin.sdk.model.api.MediaStreamType.VIDEO
            }
        val availableTiers =
            VideoQualityOption.getAvailableResolutions(
                videoStream?.width ?: 1920,
                videoStream?.height ?: 1080,
            )
        val chosenTier =
            availableTiers.firstOrNull { tier ->
                effectiveSpeedBps >= (tier.bitratesBps.minOrNull() ?: tier.defaultBitrateBps)
            } ?: availableTiers.lastOrNull() ?: VideoQualityOption.RESOLUTION_TIERS.last()
        val chosenBitrate =
            chosenTier.bitratesBps.asSequence().filter { it <= effectiveSpeedBps }.maxOrNull()
                ?: chosenTier.bitratesBps.minOrNull()
                ?: chosenTier.defaultBitrateBps
        return application.getString(
            CoreR.string.quality_auto_tier_format,
            chosenTier.name,
            VideoQualityOption.formatBitrate(chosenBitrate),
        )
    }

    private fun buildPlaybackInfoData(
        source: FindroidSource,
        streams: List<FindroidMediaStream>,
    ): PlaybackInfoData {
        val backendName = if (isMpv) "MPV" else "ExoPlayer"
        val videoStream = streams.firstOrNull {
            it.type == org.jellyfin.sdk.model.api.MediaStreamType.VIDEO
        }
        val audioStream =
            streams.firstOrNull {
                it.type == org.jellyfin.sdk.model.api.MediaStreamType.AUDIO &&
                    (it.index == selectedExternalAudioStreamIndex || it.isDefault == true)
            } ?: streams.firstOrNull { it.type == org.jellyfin.sdk.model.api.MediaStreamType.AUDIO }

        val playMethodStr =
            when (currentPlayMethod) {
                PlayMethod.DIRECT_PLAY -> application.getString(CoreR.string.quality_direct_play)
                PlayMethod.DIRECT_STREAM ->
                    application.getString(CoreR.string.play_method_direct_stream)
                PlayMethod.TRANSCODE -> application.getString(CoreR.string.play_method_transcode)
            }
        val isTranscoding = currentPlayMethod == PlayMethod.TRANSCODE

        val containerExt =
            source.container?.uppercase() ?: source.name.substringAfterLast('.', "MKV").uppercase()
        val sizeText = formatFileSize(source.size)

        val durationSecs = (player.duration.takeIf { it > 0 } ?: 1000L) / 1000.0
        val actualBitrateBps =
            source.bitrate
                ?: videoStream?.bitRate
                ?: if (source.size > 0 && durationSecs > 10)
                    ((source.size * 8.0) / durationSecs).toInt()
                else null
        val bitrateText = actualBitrateBps?.let { VideoQualityOption.formatBitrate(it) } ?: ""

        val videoRes =
            if (videoStream?.width != null && videoStream.height != null) {
                "${videoStream.width}x${videoStream.height}"
            } else ""

        val frameRateText =
            videoStream?.frameRate?.let {
                application.getString(CoreR.string.playback_info_framerate_format, it)
            }

        val rangeType = videoStream?.videoRangeType
        val dynamicRange =
            when {
                !videoStream?.videoDoViTitle.isNullOrBlank() -> videoStream.videoDoViTitle
                rangeType != null -> rangeType.serialName
                else -> "SDR"
            }

        val audioChannels =
            when {
                !audioStream?.channelLayout.isNullOrBlank() -> audioStream.channelLayout
                audioStream?.channels != null ->
                    application.getString(
                        CoreR.string.playback_info_channels_format,
                        audioStream.channels,
                    )

                else -> null
            }

        val audioSampleRateText =
            audioStream?.sampleRate?.let {
                application.getString(CoreR.string.playback_info_sample_rate_format, it)
            }

        val videoProfile =
            listOfNotNull(
                    videoStream?.profile,
                    videoStream?.level?.let {
                        application.getString(
                            CoreR.string.playback_info_level_format,
                            it.toString(),
                        )
                    },
                )
                .asSequence()
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .ifBlank { null }

        val transcodeReasons =
            if (currentPlayMethod == PlayMethod.DIRECT_PLAY) emptyList()
            else parseTranscodeReasons(source.transcodingUrl)

        val uri = runCatching { source.transcodingUrl?.toUri() }.getOrNull()

        val transcodeVideoCodec =
            when (currentPlayMethod) {
                PlayMethod.TRANSCODE -> uri?.getQueryParameter("VideoCodec")?.uppercase() ?: "H264"
                PlayMethod.DIRECT_STREAM ->
                    application.getString(CoreR.string.playback_info_codec_copy)

                PlayMethod.DIRECT_PLAY -> null
            }

        val transcodeAudioCodec =
            when (currentPlayMethod) {
                PlayMethod.TRANSCODE -> {
                    val aCodec = uri?.getQueryParameter("AudioCodec")?.uppercase() ?: "AAC"
                    val aChannels = uri?.getQueryParameter("AudioChannels")
                    if (aChannels != null) {
                        application.getString(
                            CoreR.string.playback_info_audio_codec_channels_format,
                            aCodec,
                            aChannels,
                        )
                    } else {
                        aCodec
                    }
                }

                PlayMethod.DIRECT_STREAM -> {
                    val aCodec = uri?.getQueryParameter("AudioCodec")
                    if (aCodec != null && !aCodec.equals("copy", ignoreCase = true)) {
                        aCodec.uppercase()
                    } else {
                        application.getString(CoreR.string.playback_info_codec_copy)
                    }
                }

                PlayMethod.DIRECT_PLAY -> null
            }

        val transcodeResolution =
            if (currentPlayMethod == PlayMethod.TRANSCODE) {
                val maxHeight = uri?.getQueryParameter("MaxHeight")?.toIntOrNull()
                val maxWidth = uri?.getQueryParameter("MaxWidth")?.toIntOrNull()
                val origW = videoStream?.width
                val origH = videoStream?.height
                if (maxHeight != null && maxWidth != null) {
                    "${maxWidth}x$maxHeight"
                } else if (maxHeight != null && origW != null && origH != null && origH > 0) {
                    val scaledW = (origW * maxHeight.toDouble() / origH).toInt()
                    "${scaledW}x$maxHeight"
                } else {
                    videoRes.ifBlank { null }
                }
            } else null

        val transcodeBitrate =
            if (currentPlayMethod == PlayMethod.TRANSCODE) {
                val vBitrate =
                    uri?.getQueryParameter("VideoBitRate")?.toIntOrNull()
                        ?: uri?.getQueryParameter("videoBitRate")?.toIntOrNull()
                val aBitrate =
                    uri?.getQueryParameter("AudioBitRate")?.toIntOrNull()
                        ?: uri?.getQueryParameter("audioBitRate")?.toIntOrNull()
                val total = (vBitrate ?: 0) + (aBitrate ?: 0)
                if (total > 0) VideoQualityOption.formatBitrate(total) else null
            } else null

        val currentMpvVideoOutput =
            (player as? MPVPlayer)?.let { formatMpvVideoOutput(it.videoOutputState.value) }

        return applySyncPlayInfo(
            PlaybackInfoData(
                playback =
                    PlaybackSessionInfo(
                        playerBackend = backendName,
                        streamType = playMethodStr,
                        playerResolution = videoRes,
                        videoResolution = videoRes,
                    ),
                nerdStats = PlaybackNerdStats(videoOutput = currentMpvVideoOutput),
                transcode =
                    if (isTranscoding || currentPlayMethod == PlayMethod.DIRECT_STREAM) {
                        TranscodePlaybackInfo(
                            videoCodec = transcodeVideoCodec,
                            audioCodec = transcodeAudioCodec,
                            resolution = transcodeResolution,
                            bitrate = transcodeBitrate,
                            reasons = transcodeReasons,
                        )
                    } else {
                        null
                    },
                media =
                    MediaContentInfo(
                        container = containerExt,
                        sizeText = sizeText.takeIf { it.isNotBlank() },
                        bitrateText = bitrateText.takeIf { it.isNotBlank() },
                        video =
                            videoStream?.let { stream ->
                                VideoStreamInfo(
                                    codec = stream.codec.uppercase(),
                                    profile = videoProfile,
                                    frameRate = frameRateText,
                                    bitDepth =
                                        application.getString(
                                            CoreR.string.playback_info_bit_depth_format,
                                            stream.bitDepth ?: 8,
                                        ),
                                    dynamicRange = dynamicRange,
                                )
                            },
                        audio =
                            audioStream?.let { stream ->
                                AudioStreamInfo(
                                    codec = stream.codec.uppercase(),
                                    channels = audioChannels,
                                    sampleRate = audioSampleRateText,
                                )
                            },
                    ),
            ),
        )
    }

    private fun parseTranscodeReasons(transcodingUrl: String?): List<String> {
        if (transcodingUrl.isNullOrBlank()) return emptyList()
        val uri =
            try {
                transcodingUrl.toUri()
            } catch (_: Exception) {
                return emptyList()
            }
        val reasonsParam = uri.getQueryParameter("TranscodeReasons") ?: return emptyList()
        return parseTranscodeReasonKeys(reasonsParam.split(",").map { it.trim() })
    }

    private fun parseTranscodeReasonKeys(reasons: List<String>): List<String> {
        return reasons.mapNotNull { reason ->
            val resId =
                when (reason) {
                    "ContainerNotSupported" -> CoreR.string.transcode_reason_container_not_supported
                    "VideoCodecNotSupported" ->
                        CoreR.string.transcode_reason_video_codec_not_supported

                    "AudioCodecNotSupported" ->
                        CoreR.string.transcode_reason_audio_codec_not_supported

                    "SubtitleCodecNotSupported" ->
                        CoreR.string.transcode_reason_subtitle_codec_not_supported

                    "AudioProfileNotSupported" ->
                        CoreR.string.transcode_reason_audio_profile_not_supported

                    "AudioChannelsNotSupported" ->
                        CoreR.string.transcode_reason_audio_channels_not_supported

                    "AudioBitrateExceedsLimit" ->
                        CoreR.string.transcode_reason_audio_bitrate_exceeds_limit

                    "AudioSampleRateNotSupported" ->
                        CoreR.string.transcode_reason_audio_sample_rate_not_supported

                    "AudioBitDepthNotSupported" ->
                        CoreR.string.transcode_reason_audio_bit_depth_not_supported

                    "VideoProfileNotSupported" ->
                        CoreR.string.transcode_reason_video_profile_not_supported

                    "VideoLevelNotSupported" ->
                        CoreR.string.transcode_reason_video_level_not_supported

                    "VideoResolutionNotSupported" ->
                        CoreR.string.transcode_reason_video_resolution_not_supported

                    "VideoBitrateExceedsLimit" ->
                        CoreR.string.transcode_reason_video_bitrate_exceeds_limit

                    "VideoFramerateExceedsLimit" ->
                        CoreR.string.transcode_reason_video_framerate_exceeds_limit

                    "RefFramesNotSupported" ->
                        CoreR.string.transcode_reason_ref_frames_not_supported

                    "AnamorphicVideoNotSupported" ->
                        CoreR.string.transcode_reason_anamorphic_video_not_supported

                    "InterlacedVideoNotSupported" ->
                        CoreR.string.transcode_reason_interlaced_video_not_supported

                    "VideoRangeTypeNotSupported" ->
                        CoreR.string.transcode_reason_video_range_type_not_supported

                    "ContainerBitrateExceedsLimit" ->
                        CoreR.string.transcode_reason_container_bitrate_exceeds_limit

                    "DeviceProfileNotSatisfied" ->
                        CoreR.string.transcode_reason_device_profile_not_satisfied

                    "AudioIsExternal" -> CoreR.string.transcode_reason_audio_is_external
                    "SecondaryAudioNotSupported" ->
                        CoreR.string.transcode_reason_secondary_audio_not_supported

                    "DirectPlayError" -> CoreR.string.transcode_reason_direct_play_error
                    else -> null
                }
            if (resId != null) {
                application.getString(resId)
            } else if (reason.isNotBlank()) {
                reason
                    .replace("_", " ")
                    .replace(Regex("([a-z])([A-Z])"), "$1 $2")
                    .lowercase()
                    .replaceFirstChar { it.uppercase() }
            } else null
        }
    }

    fun resetPlaybackStatsHistory() {
        _uiState.update { state ->
            val currentInfo = state.playbackInfoData
            state.copy(
                playbackInfoData =
                    currentInfo.copy(
                        transcode = currentInfo.transcode?.copy(speedHistory = emptyList()),
                        nerdStats = currentInfo.nerdStats?.copy(bufferHealthHistory = emptyList()),
                    ),
            )
        }
    }

    fun onPlaybackInfoOpened() {
        resetPlaybackStatsHistory()
        currentSource?.let { src ->
            _uiState.update { state ->
                val updatedInfo = buildPlaybackInfoData(src, state.mediaStreams)
                state.copy(playbackInfoData = updatedInfo)
            }
        }
        refreshPlaybackStats()
    }

    fun refreshPlaybackStats() {
        val currentPlay = player.isPlaying
        val statusText =
            when (player.playbackState) {
                Player.STATE_BUFFERING ->
                    application.getString(CoreR.string.playback_status_buffering)

                Player.STATE_READY ->
                    if (currentPlay) application.getString(CoreR.string.playback_status_playing)
                    else application.getString(CoreR.string.playback_status_paused)

                Player.STATE_IDLE,
                Player.STATE_ENDED -> application.getString(CoreR.string.playback_status_idle)

                else -> application.getString(CoreR.string.playback_status_idle)
            }

        val droppedCount =
            when (player) {
                is MPVPlayer -> player.getDroppedFrames().toString()
                is ExoPlayer -> player.videoDecoderCounters?.droppedBufferCount?.toString() ?: "0"
                else -> "0"
            }

        val currentBufferSecs = (player.totalBufferedDuration / 1000f).coerceAtLeast(0f)
        val bufferHealthText =
            application.getString(
                CoreR.string.playback_info_buffer_health_format,
                currentBufferSecs,
            )
        val audioOutputText =
            if (isMpv) {
                when (appPreferences.getPlayerMpvAo()) {
                    PlayerMpvAo.AUDIOTRACK -> "AudioTrack"
                    PlayerMpvAo.OPENSLES -> "OpenSL ES"
                    PlayerMpvAo.AAUDIO -> "AAudio"
                }
            } else {
                null
            }
        val videoOutputText =
            (player as? MPVPlayer)?.let { mpvPlayer ->
                formatMpvVideoOutput(mpvPlayer.videoOutputState.value)
            }

        _uiState.update { state ->
            val cur = state.playbackInfoData
            val curNerd = cur.nerdStats ?: PlaybackNerdStats()
            val newBufHistory = (curNerd.bufferHealthHistory + currentBufferSecs).takeLast(60)
            state.copy(
                playbackInfoData =
                    applySyncPlayInfo(
                        cur.copy(
                            nerdStats =
                                curNerd.copy(
                                    droppedFrames = droppedCount,
                                    bufferHealth = bufferHealthText,
                                    playbackStatus = statusText,
                                    audioOutput = audioOutputText,
                                    videoOutput = videoOutputText,
                                    bufferHealthHistory = newBufHistory,
                                ),
                        ),
                    ),
            )
        }

        if (currentPlayMethod != PlayMethod.DIRECT_PLAY) {
            viewModelScope.launch {
                val transInfo = repository.getActiveTranscodingInfo(playSessionId) ?: return@launch
                if (transInfo.isVideoDirect && currentPlayMethod == PlayMethod.TRANSCODE) {
                    currentPlayMethod = PlayMethod.DIRECT_STREAM
                } else if (
                    !transInfo.isVideoDirect && currentPlayMethod == PlayMethod.DIRECT_STREAM
                ) {
                    currentPlayMethod = PlayMethod.TRANSCODE
                }
                val playMethodStr =
                    when (currentPlayMethod) {
                        PlayMethod.DIRECT_PLAY ->
                            application.getString(CoreR.string.quality_direct_play)

                        PlayMethod.DIRECT_STREAM ->
                            application.getString(CoreR.string.play_method_direct_stream)

                        PlayMethod.TRANSCODE ->
                            application.getString(CoreR.string.play_method_transcode)
                    }
                val backendName = if (isMpv) "MPV" else "ExoPlayer"

                _uiState.update { state ->
                    val currentInfo = state.playbackInfoData
                    val existingTranscode = currentInfo.transcode ?: TranscodePlaybackInfo()
                    val completion = transInfo.completionPercentage
                    val fps = transInfo.framerate
                    val origFps =
                        state.mediaStreams
                            .firstOrNull {
                                it.type == org.jellyfin.sdk.model.api.MediaStreamType.VIDEO
                            }
                            ?.frameRate

                    val progressRatio =
                        completion?.let { (it / 100.0).toFloat().coerceIn(0f, 1f) }
                            ?: existingTranscode.progressRatio
                    val progressText =
                        completion?.let { String.format(Locale.US, "%.1f%%", it) }
                            ?: existingTranscode.progressText

                    val speedText =
                        if (fps != null && fps > 0) {
                            if (origFps != null && origFps > 0) {
                                val ratio = fps / origFps
                                String.format(Locale.US, "%.2f×", ratio)
                            } else null
                        } else existingTranscode.speed

                    val bitrateText =
                        transInfo.bitrate?.let { VideoQualityOption.formatBitrate(it) }
                            ?: existingTranscode.bitrate

                    val resText =
                        if (currentPlayMethod == PlayMethod.DIRECT_STREAM) {
                            currentInfo.playback.videoResolution
                        } else if (transInfo.width != null && transInfo.height != null) {
                            "${transInfo.width}x${transInfo.height}"
                        } else existingTranscode.resolution

                    val vCodec =
                        if (
                            currentPlayMethod == PlayMethod.DIRECT_STREAM || transInfo.isVideoDirect
                        ) {
                            application.getString(CoreR.string.playback_info_codec_copy)
                        } else {
                            transInfo.videoCodec?.uppercase() ?: existingTranscode.videoCodec
                        }

                    val aCodec =
                        if (transInfo.isAudioDirect) {
                            application.getString(CoreR.string.playback_info_codec_copy)
                        } else {
                            transInfo.audioCodec?.uppercase()?.let {
                                if (transInfo.audioChannels != null) {
                                    application.getString(
                                        CoreR.string.playback_info_audio_codec_channels_format,
                                        it,
                                        transInfo.audioChannels.toString(),
                                    )
                                } else {
                                    it
                                }
                            } ?: existingTranscode.audioCodec
                        }

                    val reasons =
                        if (transInfo.transcodeReasons.isNotEmpty()) {
                            parseTranscodeReasonKeys(transInfo.transcodeReasons.map { it.name })
                        } else existingTranscode.reasons

                    val newSpeedHistory =
                        if (fps != null && fps > 0) {
                            (existingTranscode.speedHistory + fps).takeLast(60)
                        } else existingTranscode.speedHistory

                    state.copy(
                        playbackInfoData =
                            currentInfo.copy(
                                playback =
                                    currentInfo.playback.copy(
                                        playerBackend = backendName,
                                        streamType = playMethodStr,
                                    ),
                                transcode =
                                    existingTranscode.copy(
                                        progressRatio = progressRatio,
                                        progressText = progressText,
                                        speed = speedText,
                                        bitrate = bitrateText,
                                        resolution = resText,
                                        videoCodec = vCodec,
                                        audioCodec = aCodec,
                                        reasons = reasons,
                                        speedHistory = newSpeedHistory,
                                    ),
                            ),
                    )
                }
            }
        }
    }

    private fun applySyncPlayInfo(info: PlaybackInfoData): PlaybackInfoData {
        val syncState = syncPlayManager.state.value
        if (!syncState.isActive) {
            return if (info.syncPlay == null) info else info.copy(syncPlay = null)
        }
        val telemetry = syncPlayManager.telemetry.value
        val syncedWith =
            application.getString(
                if (telemetry.isCalibrated) {
                    CoreR.string.playback_info_syncplay_synced_server
                } else {
                    CoreR.string.playback_info_syncplay_synced_device
                },
            )
        val timeOffset = String.format(Locale.US, "%.2f ms", telemetry.offsetMs)
        val timeDiff = String.format(Locale.US, "%.2f ms", telemetry.driftMs)
        val syncMethod =
            when (telemetry.correctionMode) {
                SyncPlayCorrectionMode.SPEED_TO_SYNC ->
                    "SpeedToSync (×${formatSyncPlaySpeed(telemetry.playbackSpeed)})"

                SyncPlayCorrectionMode.SKIP_TO_SYNC -> "SkipToSync"
                SyncPlayCorrectionMode.NONE -> application.getString(CoreR.string.none)
            }
        return info.copy(
            syncPlay =
                SyncPlayPlaybackInfo(
                    syncedWith = syncedWith,
                    timeOffset = timeOffset,
                    timeDiff = timeDiff,
                    syncMethod = syncMethod,
                ),
        )
    }

    private fun formatSyncPlaySpeed(speed: Float): String {
        val fixed = String.format(Locale.US, "%.3f", speed)
        return if (fixed.endsWith("0")) fixed.dropLast(1) else fixed
    }

    private fun formatFileSize(sizeBytes: Long): String {
        if (sizeBytes <= 0) return ""
        val gib = sizeBytes / (1024.0 * 1024.0 * 1024.0)
        if (gib >= 1.0) return String.format(Locale.US, "%.1f GiB", gib)
        val mib = sizeBytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MiB", mib)
    }

    fun toggleFavorite() {
        val currentMediaId = player.currentMediaItem?.mediaId ?: return
        val itemId = UUID.fromString(currentMediaId)
        val currentlyFavorite = _uiState.value.isFavorite
        viewModelScope.launch {
            try {
                if (currentlyFavorite) {
                    repository.unmarkAsFavorite(itemId)
                } else {
                    repository.markAsFavorite(itemId)
                }
                _uiState.update { it.copy(isFavorite = !currentlyFavorite) }
            } catch (e: Exception) {
                Timber.e(e, "Error toggling favorite")
            }
        }
    }

    fun playEpisode(episode: FindroidEpisode) {
        if (episode.missing || !episode.canPlay) return
        val syncState = syncPlayManager.state.value
        if (syncState.isActive) {
            viewModelScope.launch {
                val existingEntry = syncState.queue.firstOrNull { it.itemId == episode.id }
                if (existingEntry != null) {
                    syncPlayManager.requestSetPlaylistItem(existingEntry.playlistItemId)
                } else {
                    syncPlayManager.startPlaybackForItem(
                        itemId = episode.id,
                        startPositionMs = 0L,
                    )
                }
            }
            return
        }
        initializePlayer(
            itemId = episode.id,
            itemKind = BaseItemKind.EPISODE.serialName,
            startFromBeginning = false,
        )
    }

    private var selectSeasonJob: Job? = null

    fun selectSeason(seasonId: UUID) {
        val series = _uiState.value.seriesId ?: return
        if (
            _uiState.value.selectedSeasonId == seasonId &&
                _uiState.value.seasonEpisodes.isNotEmpty() &&
                !_uiState.value.isSeasonEpisodesError
        ) {
            return
        }
        selectSeasonJob?.cancel()
        selectSeasonJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedSeasonId = seasonId,
                    isLoadingEpisodes = true,
                    isSeasonEpisodesError = false,
                    seasonEpisodes =
                        if (it.selectedSeasonId != seasonId) emptyList() else it.seasonEpisodes,
                )
            }
            try {
                val episodes = repository.getEpisodes(seriesId = series, seasonId = seasonId)
                if (_uiState.value.selectedSeasonId == seasonId) {
                    _uiState.update {
                        it.copy(
                            seasonEpisodes = episodes,
                            isLoadingEpisodes = false,
                            isSeasonEpisodesError = false,
                        )
                    }
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Timber.e(e, "Error loading episodes for season $seasonId")
                    if (_uiState.value.selectedSeasonId == seasonId) {
                        _uiState.update {
                            it.copy(
                                isLoadingEpisodes = false,
                                isSeasonEpisodesError = true,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun PlayerItem.toMediaItem(): MediaItem {
        val streamUrl = mediaSourceUri
        val mediaSubtitles = externalSubtitles.mapIndexed { idx, externalSubtitle ->
            var selectionFlags = 0
            if (externalSubtitle.isForced) {
                selectionFlags = selectionFlags or C.SELECTION_FLAG_FORCED
            }
            if (externalSubtitle.isDefault) {
                selectionFlags = selectionFlags or C.SELECTION_FLAG_DEFAULT
            }
            var roleFlags = 0
            if (externalSubtitle.isHearingImpaired) {
                roleFlags = 0 or C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND or C.ROLE_FLAG_CAPTION
            }
            MediaItem.SubtitleConfiguration.Builder(externalSubtitle.uri)
                .setId("external_${externalSubtitle.index ?: idx}")
                .setLabel(
                    externalSubtitle.title.ifBlank {
                        externalSubtitle.displayTitle?.ifBlank { null }
                            ?: application.getString(
                                CoreR.string.external,
                            )
                    },
                )
                .setMimeType(externalSubtitle.mimeType)
                .setLanguage(externalSubtitle.language)
                .setSelectionFlags(selectionFlags)
                .setRoleFlags(roleFlags)
                .build()
        }

        val partName = this.partName
        val title =
            if (partName != null) {
                "$name - ${partName.getTranslatablePartName(application)}"
            } else {
                name
            }
        val mediaItem =
            MediaItem.Builder()
                .setMediaId(itemId.toString())
                .setUri(streamUrl)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                .setSubtitleConfigurations(mediaSubtitles)
                .build()

        return mediaItem
    }

    private fun releasePlayer() {
        stopPlaybackProgressJob()
        if (player.currentMediaItem?.mediaId != null || playbackManager.isReporting) {
            val rawPos = player.currentPosition
            val position = if (rawPos >= 0L) rawPos else lastKnownPositionMs
            val expectedId =
                (player.currentMediaItem?.mediaId ?: currentPlayingMediaId)?.let {
                    runCatching { UUID.fromString(it) }.getOrNull()
                }
            val rawDur = player.duration
            val duration =
                if (rawDur > 0L) {
                    rawDur
                } else {
                    expectedId?.let { resolveDurationForItem(it, lastKnownDurationMs) }
                        ?: lastKnownDurationMs
                }

            appScope.launch {
                playbackManager.stopSession(
                    positionMs = position,
                    durationMs = duration,
                    expectedItemId = expectedId,
                )
            }
        }

        _uiState.value.currentTrickplay?.release()
        _uiState.update { it.copy(currentTrickplay = null) }
        playWhenReady = false
        playbackPosition = 0L
        lastKnownPositionMs = 0L
        lastKnownDurationMs = 0L
        sessionMeasuredSpeedBps = null
        reloadStreamJob?.cancel()
        reloadStreamJob = null
        syncQueueJob?.cancel()
        syncQueueJob = null
        currentMediaItemIndex = 0
        player.removeListener(this)
        player.release()
    }

    private fun startPlaybackProgressJob() {
        playbackProgressJob?.cancel()
        playbackProgressJob = viewModelScope.launch {
            var progressTick = 0
            while (player.isPlaying) {
                delay(1_000L.milliseconds)
                if (player.isPlaying) {
                    val pos = player.currentPosition
                    if (pos > 0L) {
                        lastKnownPositionMs = pos
                        savedStateHandle["position"] = pos
                    }
                    val dur = player.duration
                    if (dur > 0L) {
                        lastKnownDurationMs = dur
                    }
                    updateCurrentSegment()
                    _uiState.value.currentTrickplay?.updatePosition(player.currentPosition)
                    progressTick++
                    if (progressTick >= 10) {
                        progressTick = 0
                        if (playbackManager.isReporting) {
                            updatePlaybackProgress()
                        }
                    }
                }
            }
        }
    }

    private fun stopPlaybackProgressJob() {
        playbackProgressJob?.cancel()
        playbackProgressJob = null
    }

    fun updatePlaybackProgress() {
        val currentPos = player.currentPosition
        if (currentPos < 0L) {
            return
        }
        val mediaUuid =
            (player.currentMediaItem?.mediaId ?: currentPlayingMediaId)?.let {
                runCatching { UUID.fromString(it) }.getOrNull()
            } ?: return
        lastKnownPositionMs = currentPos
        savedStateHandle["position"] = currentPos
        Timber.d("Updating playback progress")
        viewModelScope.launch(Dispatchers.Main) {
            if (player.currentMediaItem != null && player.currentMediaItem!!.mediaId.isNotEmpty()) {
                val audioManager = application.getSystemService(AudioManager::class.java)
                val volumeLevel = audioManager?.let { manager ->
                    val maxVol = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    if (maxVol > 0) {
                        val currentVol = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        ((currentVol * 100f) / maxVol).roundToInt().coerceIn(0, 100)
                    } else null
                }
                val isMuted = audioManager?.isStreamMute(AudioManager.STREAM_MUSIC) == true
                val activeAudioIndex =
                    selectedAudioStreamIndex
                        ?: _uiState.value.availableAudioTracks.firstOrNull { it.selected }?.id
                val activeSubtitleIndex = resolveActiveSubtitleStreamIndex()

                playbackManager.reportProgress(
                    positionMs = currentPos,
                    isPaused = !player.isPlaying,
                    playSessionId = playSessionId,
                    expectedItemId = mediaUuid,
                    volumeLevel = volumeLevel,
                    isMuted = isMuted,
                    audioStreamIndex = activeAudioIndex,
                    subtitleStreamIndex = activeSubtitleIndex,
                )
            }
        }
    }

    private fun resolveActiveSubtitleStreamIndex(): Int {
        if (player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) {
            return -1
        }
        val textGroups =
            player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
        val overrides = player.trackSelectionParameters.overrides
        val selectedTextIdx =
            textGroups.indexOfFirst { overrides.containsKey(it.mediaTrackGroup) }.takeIf { it >= 0 }
                ?: textGroups.indexOfFirst { it.isSelected }
        if (selectedTextIdx < 0) return -1
        val subtitleStreams =
            (currentSource?.mediaStreams?.ifEmpty { null } ?: _uiState.value.mediaStreams).filter {
                it.type == org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE
            }
        return subtitleStreams.getOrNull(selectedTextIdx)?.index ?: selectedTextIdx
    }

    fun updateCurrentSegment() {
        Timber.d("Updating current segment")
        viewModelScope.launch(Dispatchers.Main) {
            if (currentMediaItemSegments.isEmpty()) {
                activeSegment = null
                return@launch
            }

            val milliSeconds = player.currentPosition

            // Get current segment, - 100 milliseconds to avoid showing button after segment ends
            val currentSegment = currentMediaItemSegments.find { segment ->
                milliSeconds in segment.startTicks..<(segment.endTicks - 100L)
            }

            if (currentSegment == null) {
                // Remove button if not pressed and there is no current segment
                if (_uiState.value.currentSegment != null) {
                    _uiState.update { it.copy(currentSegment = null) }
                }
                activeSegment = null
                return@launch
            }

            if (currentSegment == activeSegment) {
                return@launch
            }

            activeSegment = currentSegment

            Timber.tag("SegmentInfo").d("currentSegment: %s", currentSegment)

            val isAutoSkipConfigured =
                segmentsAutoSkip &&
                    !syncPlayManager.state.value.isActive &&
                    segmentsAutoSkipTypes.contains(
                        currentSegment.type.toString(),
                    )
            val isSkipButtonConfigured =
                segmentsSkipButton &&
                    segmentsSkipButtonTypes.contains(currentSegment.type.toString())

            val autoSkipMode = PlayerMediaSegmentsAutoSkip.fromValue(segmentsAutoSkipMode)
            if (
                isAutoSkipConfigured &&
                    (autoSkipMode == PlayerMediaSegmentsAutoSkip.ALWAYS ||
                        (autoSkipMode == PlayerMediaSegmentsAutoSkip.PIP &&
                            isInPictureInPictureMode))
            ) {
                // Auto Skip segment
                skipSegment(currentSegment)
            } else if (
                isSkipButtonConfigured ||
                    (isAutoSkipConfigured &&
                        autoSkipMode == PlayerMediaSegmentsAutoSkip.PIP &&
                        !isInPictureInPictureMode)
            ) {
                // Skip Button segment
                _uiState.update {
                    it.copy(
                        currentSegment = currentSegment,
                        currentSkipButtonStringRes =
                            getSkipButtonTextStringId(
                                currentSegment,
                                shouldSkipToNextEpisode(currentSegment),
                            ),
                    )
                }
            } else {
                _uiState.update { it.copy(currentSegment = null) }
            }
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val newMediaId = mediaItem?.mediaId
        if (
            newMediaId != null &&
                newMediaId == suppressSameItemTransitionForMediaId &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
        ) {
            suppressSameItemTransitionForMediaId = null
            updateItemDuration()
            return
        }
        if (newMediaId != null && newMediaId != suppressSameItemTransitionForMediaId) {
            suppressSameItemTransitionForMediaId = null
        }

        val previousMediaId = currentPlayingMediaId
        val previousItemUuid = previousMediaId?.let {
            runCatching { UUID.fromString(it) }.getOrNull()
        }
        val previousPositionMs = lastKnownPositionMs
        val previousDurationMs =
            previousItemUuid?.let { resolveDurationForItem(it, lastKnownDurationMs) }
                ?: lastKnownDurationMs
        val activeReportedItemId = playbackManager.currentItemId
        val newItemUuid = newMediaId?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        val shouldStopPrevious =
            playbackManager.isReporting &&
                activeReportedItemId != null &&
                activeReportedItemId != newItemUuid

        if (newMediaId != null && newMediaId != previousMediaId) {
            currentPlayingMediaId = newMediaId
            endedReportedForMediaId = null
            val nextItem = items.firstOrNull { it.itemId.toString() == newMediaId }
            lastKnownPositionMs = nextItem?.playbackPosition ?: 0L
            lastKnownDurationMs = 0L
            playSessionId = nextItem?.playSessionId
            if (nextItem?.mediaSourceId != null) {
                currentMediaSourceId = nextItem.mediaSourceId
            }
            reloadStreamJob?.cancel()
            reloadStreamJob = null
            setSubtitleDelay(0L)
            externalSubtitleCacheFiles.forEach { runCatching { it.delete() } }
            externalSubtitleCacheFiles.clear()
            loadedExternalSubtitles.clear()
            _uiState.update { it.copy(isExternalSubtitleLoaded = false) }
            hasAttemptedDefaultSubtitleSelection = false
        }
        updateItemDuration()
        val currentSleepMode = _uiState.value.sleepTimerStatus.mode
        if (currentSleepMode is SleepTimerMode.EndOfMedia) {
            if (shouldStopPrevious && activeReportedItemId != null) {
                appScope.launch {
                    playbackManager.stopSession(
                        positionMs = previousPositionMs,
                        durationMs = previousDurationMs,
                        expectedItemId = activeReportedItemId,
                    )
                }
            }
            player.pause()
            setSleepTimer(SleepTimerMode.Off)
            eventsChannel.trySend(PlayerEvents.NavigateBack)
            return
        }
        if (
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                !syncPlayManager.state.value.isActive &&
                !appPreferences.getValue(
                    appPreferences.playerAutoplayNext,
                )
        ) {
            if (shouldStopPrevious && activeReportedItemId != null) {
                appScope.launch {
                    playbackManager.stopSession(
                        positionMs = previousPositionMs,
                        durationMs = previousDurationMs,
                        expectedItemId = activeReportedItemId,
                    )
                }
            }
            player.pause()
            eventsChannel.trySend(PlayerEvents.NavigateBack)
            return
        }
        val targetMediaId = newMediaId ?: player.currentMediaItem?.mediaId ?: return
        Timber.d("Playing MediaItem: $targetMediaId")
        savedStateHandle["mediaItemIndex"] = player.currentMediaItemIndex
        val item = items.firstOrNull { it.itemId.toString() == targetMediaId } ?: return
        if (currentSourceItemId != item.itemId) {
            currentMediaSourceId = item.mediaSourceId
            currentSource = null
            currentSourceItemId = null
            selectedAudioStreamIndex = null
            currentPlayMethod = PlayMethod.DIRECT_PLAY
        }
        val parentIndexNumber = item.parentIndexNumber
        val indexNumber = item.indexNumber
        val indexNumberEnd = item.indexNumberEnd
        val (itemTitle, itemSubtitle) =
            if (parentIndexNumber != null && indexNumber != null) {
                val epNumberStr =
                    if (indexNumberEnd == null || indexNumberEnd <= indexNumber) {
                        indexNumber.toString()
                    } else {
                        "$indexNumber-$indexNumberEnd"
                    }
                val baseStr = "S$parentIndexNumber:E$epNumberStr"
                val partName = item.partName
                val partSuffix =
                    if (partName != null) {
                        " - ${partName.getTranslatablePartName(application)}"
                    } else {
                        ""
                    }
                val epTitle =
                    application.getString(
                        CoreR.string.player_episode_title_format,
                        "$baseStr$partSuffix",
                        item.name,
                    )
                val seriesName = item.seriesName?.takeIf { it.isNotBlank() }
                if (seriesName != null) {
                    seriesName to epTitle
                } else {
                    item.name to "$baseStr$partSuffix"
                }
            } else {
                val partName = item.partName
                val title =
                    if (partName != null) {
                        "${item.name} - ${partName.getTranslatablePartName(application)}"
                    } else {
                        item.name
                    }
                title to null
            }
        activeSegment = null
        currentMediaItemSegments = emptyList()

        _uiState.update {
            it.copy(
                currentItemTitle = itemTitle,
                currentItemSubtitle = itemSubtitle,
                currentSegment = null,
                currentChapters = item.chapters,
                segments = emptyList(),
                currentImages = item.images,
                showChapterMarkers = appPreferences.getValue(appPreferences.playerChapterMarkers),
                fileLoaded = false,
            )
        }

        currentItem.value = item

        val resolvedNewUuid = newItemUuid ?: item.itemId
        val shouldStartNow =
            player.isPlaying &&
                (!playbackManager.isReporting || playbackManager.currentItemId != resolvedNewUuid)
        if (shouldStopPrevious || shouldStartNow) {
            val startPosMs =
                player.currentPosition.takeIf { it >= 0L }
                    ?: item.playbackPosition.coerceAtLeast(0L)
            val startPlayMethod = currentPlayMethod
            val startMediaSourceId = currentMediaSourceId
            val startPlaySessionId = playSessionId
            appScope.launch {
                if (shouldStopPrevious && activeReportedItemId != null) {
                    playbackManager.stopSession(
                        positionMs = previousPositionMs,
                        durationMs = previousDurationMs,
                        expectedItemId = activeReportedItemId,
                    )
                }
                if (shouldStartNow && currentPlayingMediaId == resolvedNewUuid.toString()) {
                    playbackManager.startSession(
                        itemId = resolvedNewUuid,
                        positionMs = startPosMs,
                        playMethod = startPlayMethod,
                        mediaSourceId = startMediaSourceId,
                        playSessionId = startPlaySessionId,
                    )
                }
            }
        }

        loadItemMetadata(item.itemId)
        playlistManager.setCurrentMediaItemIndex(item.itemId)
        updateQueueAvailability(item.itemId)
        if (!syncPlayManager.state.value.isActive && item.mediaType == PlayerMediaType.EPISODE) {
            ensureQueueRunway(item.itemId)
        }

        mediaItemTransitionJob?.cancel()
        mediaItemTransitionJob = viewModelScope.launch {
            try {
                val loadedSegments =
                    getSegments(item.itemId, repository) { appPreferences.getSegmentColor(it.name) }
                if (currentPlayingMediaId == targetMediaId) {
                    activeSegment = null
                    currentMediaItemSegments = loadedSegments
                    _uiState.update { it.copy(segments = loadedSegments) }
                    updateCurrentSegment()
                }
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    Timber.e(e)
                }
            }
        }
    }

    private fun updateQueueAvailability(currentItemId: UUID? = null) {
        val syncState = syncPlayManager.state.value
        if (syncState.isActive) {
            val hasPrev = syncState.playingItemIndex > 0
            val hasNext = syncState.playingItemIndex in 0 until (syncState.queue.size - 1)
            _uiState.update { it.copy(hasPreviousItem = hasPrev, hasNextItem = hasNext) }
            return
        }
        val activeId =
            currentItemId
                ?: currentPlayingMediaId?.let {
                    runCatching {
                        UUID.fromString(
                            it,
                        )
                    }
                        .getOrNull()
                }
        val hasPrev =
            player.hasPreviousMediaItem() || playlistManager.hasPreviousInPlaylist(activeId)
        val hasNext = player.hasNextMediaItem() || playlistManager.hasNextInPlaylist(activeId)
        _uiState.update { it.copy(hasPreviousItem = hasPrev, hasNextItem = hasNext) }
    }

    /**
     * Maintains a background ±[QUEUE_RUNWAY] episode buffer ([N-2, N-1, N, N+1, N+2]) around
     * [anchorItemId] without blocking playback startup or transitions.
     */
    private fun ensureQueueRunway(anchorItemId: UUID): Job {
        queueRunwayJob?.cancel()
        if (syncPlayManager.state.value.isActive) {
            val completedJob = Job().apply { complete() }
            queueRunwayJob = completedJob
            return completedJob
        }
        val job = viewModelScope.launch {
            try {
                val selectedOption = _uiState.value.selectedQuality
                val enableDirectPlay = selectedOption.isOriginal || selectedOption.isAuto
                val bitrates =
                    StreamUtils.computePlaybackBitrates(
                        selectedQuality = selectedOption,
                        settingMaxBitrateKbps =
                            appPreferences.getValue(appPreferences.castMaxBitrateKbps),
                        measuredSpeedBps = sessionMeasuredSpeedBps,
                    )
                val requestMaxStreamingBitrate =
                    if (enableDirectPlay) null else bitrates.maxStreamingBitrate
                val deviceProfile =
                    DeviceCodecCapabilities.createDeviceProfile(
                        maxBitrate = bitrates.maxStreamingBitrate,
                        maxStaticBitrate = bitrates.maxStaticBitrate,
                        maxWidth = selectedOption.maxWidth,
                        maxHeight = selectedOption.maxHeight,
                    )

                var reachedStart = false
                var reachedEnd = false

                repeat(QUEUE_RUNWAY) {
                    val currentIdx = items.indexOfFirst { it.itemId == anchorItemId }
                    if (currentIdx < 0) return@launch

                    val needPrev = !reachedStart && currentIdx < QUEUE_RUNWAY
                    val needNext = !reachedEnd && (items.lastIndex - currentIdx) < QUEUE_RUNWAY
                    if (!needPrev && !needNext) return@repeat

                    val headId = if (needPrev) items.firstOrNull()?.itemId else null
                    val tailId = if (needNext) items.lastOrNull()?.itemId else null

                    val (prevItem, nextItem) =
                        coroutineScope {
                            val prevDeferred = headId?.let { id ->
                                async {
                                    playlistManager.getPreviousPlayerItemBefore(
                                        anchorItemId = id,
                                        maxStreamingBitrate = requestMaxStreamingBitrate,
                                        deviceProfile = deviceProfile,
                                        enableDirectPlay = enableDirectPlay,
                                    )
                                }
                            }
                            val nextDeferred = tailId?.let { id ->
                                async {
                                    playlistManager.getNextPlayerItemAfter(
                                        anchorItemId = id,
                                        maxStreamingBitrate = requestMaxStreamingBitrate,
                                        deviceProfile = deviceProfile,
                                        enableDirectPlay = enableDirectPlay,
                                    )
                                }
                            }
                            prevDeferred?.await() to nextDeferred?.await()
                        }

                    if (needPrev) {
                        if (prevItem == null) {
                            reachedStart = true
                        } else if (items.none { it.itemId == prevItem.itemId }) {
                            items.add(0, prevItem)
                            player.addMediaItem(0, prevItem.toMediaItem())
                        } else {
                            reachedStart = true
                        }
                    }

                    if (needNext) {
                        if (nextItem == null) {
                            reachedEnd = true
                        } else if (items.none { it.itemId == nextItem.itemId }) {
                            items.add(nextItem)
                            player.addMediaItem(nextItem.toMediaItem())
                        } else {
                            reachedEnd = true
                        }
                    }

                    updateQueueAvailability(anchorItemId)
                }

                Timber.tag("PlayerItems").d(items.map { it.indexNumber }.toString())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to maintain ±$QUEUE_RUNWAY queue runway")
            }
        }
        queueRunwayJob = job
        return job
    }

    /** Seeks to the previous episode immediately, or awaits an in-flight backward runway fetch. */
    fun skipToPreviousItem() {
        if (syncPlayManager.state.value.isActive) {
            viewModelScope.launch { syncPlayManager.requestPreviousItem() }
            return
        }
        if (player.hasPreviousMediaItem()) {
            captureCurrentPlaybackMetrics()
            player.seekToPreviousMediaItem()
            return
        }
        val activeId =
            currentPlayingMediaId?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: return
        if (!playlistManager.hasPreviousInPlaylist(activeId)) {
            updateQueueAvailability(activeId)
            return
        }
        viewModelScope.launch {
            queueRunwayJob?.join()
            if (player.hasPreviousMediaItem()) {
                captureCurrentPlaybackMetrics()
                player.seekToPreviousMediaItem()
            } else {
                ensureQueueRunway(activeId).join()
                if (player.hasPreviousMediaItem()) {
                    captureCurrentPlaybackMetrics()
                    player.seekToPreviousMediaItem()
                } else {
                    updateQueueAvailability(activeId)
                }
            }
        }
    }

    /** Seeks to the next episode immediately, or awaits an in-flight forward runway fetch. */
    fun skipToNextItem() {
        if (syncPlayManager.state.value.isActive) {
            viewModelScope.launch { syncPlayManager.requestNextItem() }
            return
        }
        if (player.hasNextMediaItem()) {
            captureCurrentPlaybackMetrics()
            player.seekToNextMediaItem()
            return
        }
        val activeId =
            currentPlayingMediaId?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: return
        if (!playlistManager.hasNextInPlaylist(activeId)) {
            updateQueueAvailability(activeId)
            return
        }
        viewModelScope.launch {
            queueRunwayJob?.join()
            if (player.hasNextMediaItem()) {
                captureCurrentPlaybackMetrics()
                player.seekToNextMediaItem()
            } else {
                ensureQueueRunway(activeId).join()
                if (player.hasNextMediaItem()) {
                    captureCurrentPlaybackMetrics()
                    player.seekToNextMediaItem()
                } else {
                    updateQueueAvailability(activeId)
                }
            }
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        syncPlayBridge.onPlayWhenReadyChanged(playWhenReady, reason)
        // Report playback stopped for current item and transition to the next one
        if (
            !playWhenReady &&
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                player.playbackState == Player.STATE_READY
        ) {
            handleMediaItemEnded(
                navigateBackOnLastItem =
                    !appPreferences.getValue(appPreferences.playerAutoplayNext),
            )
        }
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        syncPlayBridge.onPlaybackSuppressionReasonChanged(playbackSuppressionReason)
    }

    override fun onPlaybackStateChanged(state: Int) {
        when (state) {
            Player.STATE_READY -> {
                updateItemDuration()
                _uiState.update { it.copy(fileLoaded = true) }
            }

            Player.STATE_BUFFERING -> {}
            Player.STATE_IDLE -> {}
            Player.STATE_ENDED -> handleMediaItemEnded(navigateBackOnLastItem = true)
        }
        syncPlayBridge.onPlaybackStateChanged(state)
        Timber.d("Changed player state to $state")
    }

    private fun handleMediaItemEnded(navigateBackOnLastItem: Boolean) {
        val mediaId = player.currentMediaItem?.mediaId ?: currentPlayingMediaId ?: return
        if (endedReportedForMediaId == mediaId) return
        endedReportedForMediaId = mediaId

        val rawPos = player.currentPosition
        val position = if (rawPos >= 0L) rawPos else lastKnownPositionMs
        val rawDur = player.duration
        val duration = if (rawDur > 0L) rawDur else lastKnownDurationMs
        val itemUuid = runCatching { UUID.fromString(mediaId) }.getOrNull()

        viewModelScope.launch {
            if (itemUuid != null) {
                val stoppedActive =
                    playbackManager.stopSession(
                        positionMs = position,
                        durationMs = duration,
                        expectedItemId = itemUuid,
                    )
                if (!stoppedActive) {
                    playbackManager.reportStop(
                        itemId = itemUuid,
                        positionMs = position,
                        durationMs = duration,
                        mediaSourceId = currentMediaSourceId,
                        playSessionId = playSessionId,
                    )
                }
            }
            val isEndOfMediaSleepTimer =
                _uiState.value.sleepTimerStatus.mode is SleepTimerMode.EndOfMedia
            if (isEndOfMediaSleepTimer) {
                setSleepTimer(SleepTimerMode.Off)
            }
            val syncState = syncPlayManager.state.value
            if (syncState.isActive) {
                when {
                    isEndOfMediaSleepTimer -> {
                        leaveSyncPlayGroup()
                        player.pause()
                        eventsChannel.send(PlayerEvents.NavigateBack)
                    }

                    syncState.playingItemIndex in 0 until (syncState.queue.size - 1) -> {
                        syncPlayManager.requestNextItem()
                    }

                    else -> {
                        syncPlayManager.detachPlayer()
                        player.pause()
                        eventsChannel.send(PlayerEvents.NavigateBack)
                    }
                }
            } else if (!navigateBackOnLastItem) {
                skipToNextItem()
                player.play()
            } else {
                eventsChannel.send(PlayerEvents.NavigateBack)
            }
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        syncPlayBridge.onPositionDiscontinuity(reason)
        if (
            oldPosition.mediaItemIndex != newPosition.mediaItemIndex && oldPosition.positionMs >= 0L
        ) {
            lastKnownPositionMs = oldPosition.positionMs
        }
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            if (newPosition.positionMs > 0L) {
                lastKnownPositionMs = newPosition.positionMs
                savedStateHandle["position"] = newPosition.positionMs
            }
            _uiState.value.currentTrickplay?.updatePosition(newPosition.positionMs)
            updatePlaybackProgress()
            updateCurrentSegment()
        }
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) {}

    override fun onCleared() {
        jellyfinRemoteReceiver.unregisterPlaybackTarget(remotePlaybackTarget)
        syncPlayBridge.release()
        mediaItemTransitionJob?.cancel()
        loadMetadataJob?.cancel()
        loadCollectionsJob?.cancel()
        infoNavigationJob?.cancel()
        queueRunwayJob?.cancel()
        stopPlaybackProgressJob()
        Timber.d("Clearing Player ViewModel")
        externalSubtitleCacheFiles.forEach { runCatching { it.delete() } }
        externalSubtitleCacheFiles.clear()
        loadedExternalSubtitles.clear()
        releasePlayer()
    }

    private fun applySubtitleStreamIndex(streamIndex: Int) {
        if (streamIndex < 0) {
            switchToTrack(C.TRACK_TYPE_TEXT, -1)
            return
        }
        val subtitleStreams =
            (currentSource?.mediaStreams?.ifEmpty { null } ?: _uiState.value.mediaStreams).filter {
                it.type == org.jellyfin.sdk.model.api.MediaStreamType.SUBTITLE
            }
        val streamListIdx = subtitleStreams.indexOfFirst { it.index == streamIndex }
        val textGroups =
            player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
        if (streamListIdx in textGroups.indices) {
            switchToTrack(C.TRACK_TYPE_TEXT, streamListIdx)
        }
    }

    private val remotePlaybackTarget =
        object : RemotePlaybackTarget {
            override fun onRemotePlay(
                itemIds: List<UUID>,
                startIndex: Int,
                startPositionMs: Long?,
                playCommand: PlayCommand,
                mediaSourceId: String?,
                audioStreamIndex: Int?,
                subtitleStreamIndex: Int?,
            ) {
                if (itemIds.isEmpty()) return
                viewModelScope.launch(Dispatchers.Main.immediate) {
                    when (playCommand) {
                        PlayCommand.PLAY_NOW -> {
                            val primaryId = itemIds[startIndex.coerceIn(0, itemIds.lastIndex)]
                            initializePlayer(
                                itemId = primaryId,
                                itemKind = "",
                                startFromBeginning = startPositionMs == 0L,
                                initialPositionOverrideMs = startPositionMs,
                                autoPlay = true,
                                initialMediaSourceId = mediaSourceId,
                                initialAudioStreamIndex = audioStreamIndex,
                                initialSubtitleStreamIndex = subtitleStreamIndex,
                            )
                        }
                        PlayCommand.PLAY_NEXT,
                        PlayCommand.PLAY_LAST -> {
                            val selectedOption = _uiState.value.selectedQuality
                            val enableDirectPlay =
                                selectedOption.isOriginal || selectedOption.isAuto
                            val bitrates =
                                StreamUtils.computePlaybackBitrates(
                                    selectedQuality = selectedOption,
                                    settingMaxBitrateKbps =
                                        appPreferences.getValue(appPreferences.castMaxBitrateKbps),
                                    measuredSpeedBps = sessionMeasuredSpeedBps,
                                )
                            val requestMaxStreamingBitrate =
                                if (enableDirectPlay) null else bitrates.maxStreamingBitrate
                            val deviceProfile =
                                DeviceCodecCapabilities.createDeviceProfile(
                                    maxBitrate = bitrates.maxStreamingBitrate,
                                    maxStaticBitrate = bitrates.maxStaticBitrate,
                                    maxWidth = selectedOption.maxWidth,
                                    maxHeight = selectedOption.maxHeight,
                                )
                            var insertIdx =
                                (player.currentMediaItemIndex + 1).coerceIn(0, items.size)
                            for (id in itemIds) {
                                val resolved =
                                    playlistManager.resolvePlayerItem(
                                        itemId = id,
                                        maxStreamingBitrate = requestMaxStreamingBitrate,
                                        deviceProfile = deviceProfile,
                                        enableDirectPlay = enableDirectPlay,
                                    ) ?: continue
                                if (playCommand == PlayCommand.PLAY_NEXT) {
                                    items.add(insertIdx, resolved)
                                    player.addMediaItem(insertIdx, resolved.toMediaItem())
                                    insertIdx++
                                } else {
                                    items.add(resolved)
                                    player.addMediaItem(resolved.toMediaItem())
                                }
                            }
                            updateQueueAvailability()
                        }
                        else -> Unit
                    }
                }
            }

            override fun onRemotePlaystate(command: PlaystateCommand, seekPositionMs: Long?) {
                viewModelScope.launch(Dispatchers.Main.immediate) {
                    when (command) {
                        PlaystateCommand.PAUSE -> onUserPause()
                        PlaystateCommand.UNPAUSE -> onUserPlay()
                        PlaystateCommand.PLAY_PAUSE -> onUserTogglePlayPause()
                        PlaystateCommand.STOP -> {
                            eventsChannel.send(PlayerEvents.NavigateBack)
                            return@launch
                        }
                        PlaystateCommand.SEEK -> seekPositionMs?.let { onUserSeekTo(it) }
                        PlaystateCommand.NEXT_TRACK -> skipToNextItem()
                        PlaystateCommand.PREVIOUS_TRACK -> skipToPreviousItem()
                        PlaystateCommand.REWIND -> {
                            val backInc = player.seekBackIncrement.takeIf { it > 0L } ?: 10_000L
                            onUserSeekRelative(-backInc)
                        }
                        PlaystateCommand.FAST_FORWARD -> {
                            val forwardInc =
                                player.seekForwardIncrement.takeIf { it > 0L } ?: 10_000L
                            onUserSeekRelative(forwardInc)
                        }
                    }
                    updatePlaybackProgress()
                }
            }

            override fun onRemoteAudioTrackSelected(streamIndex: Int) {
                viewModelScope.launch(Dispatchers.Main.immediate) {
                    selectAudioTrack(streamIndex)
                    updatePlaybackProgress()
                }
            }

            override fun onRemoteSubtitleTrackSelected(streamIndex: Int) {
                viewModelScope.launch(Dispatchers.Main.immediate) {
                    applySubtitleStreamIndex(streamIndex)
                    updatePlaybackProgress()
                }
            }

            override fun onRemoteVolumeChanged() {
                updatePlaybackProgress()
            }
        }

    init {
        jellyfinRemoteReceiver.registerPlaybackTarget(remotePlaybackTarget)
    }

    fun switchToTrack(trackType: @C.TrackType Int, index: Int) {
        // Index -1 equals disable track
        if (index == -1) {
            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .clearOverridesOfType(trackType)
                    .setTrackTypeDisabled(trackType, true)
                    .build()
        } else {
            player.trackSelectionParameters =
                player.trackSelectionParameters
                    .buildUpon()
                    .clearOverridesOfType(trackType)
                    .setOverrideForType(
                        TrackSelectionOverride(
                            player.currentTracks.groups
                                .filter { it.type == trackType && it.isSupported }[index]
                                .mediaTrackGroup,
                            0,
                        ),
                    )
                    .setTrackTypeDisabled(trackType, false)
                    .build()
        }
    }

    fun setDialogueBoost(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDialogueBoostEnabled = enabled) }
            dialogueAudioProcessor.isEnabled = enabled
            if (isMpv) {
                (player as? MPVPlayer)?.setDialogueBoost(enabled)
            }
            appPreferences.setValue(appPreferences.playerDialogueClarityDefault, enabled)
        }
    }

    fun setSubtitleDelay(delayMs: Long) {
        if (isMpv) {
            (player as? MPVPlayer)?.setSubtitleDelayMs(delayMs.toInt())
        } else {
            subtitleOffsetUs.set(delayMs * 1000L)
            if (!player.isPlaying && player.playbackState == Player.STATE_READY) {
                val currentPos = player.currentPosition
                player.seekTo(currentPos)
            }
        }
        _uiState.update { it.copy(subtitleDelayMs = delayMs) }
    }

    fun loadExternalSubtitle(uri: Uri, context: Context) {
        val targetMediaId = player.currentMediaItem?.mediaId
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val rawFileName =
                    runCatching {
                        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (cursor.moveToFirst() && nameIndex >= 0) cursor.getString(nameIndex)
                            else null
                        }
                    }
                        .getOrNull()
                        ?: uri.lastPathSegment
                        ?: application.getString(CoreR.string.external_subtitle_default_name)

                val supportedExtensions = setOf(".srt", ".vtt", ".ass", ".ssa", ".sub")
                if (supportedExtensions.none { rawFileName.endsWith(it, ignoreCase = true) }) {
                    throw IOException("Unsupported external subtitle format")
                }

                val displayName = File(rawFileName).nameWithoutExtension.ifEmpty { rawFileName }

                // Check if this subtitle file is already loaded to prevent duplicate tracks
                val existing = loadedExternalSubtitles.firstOrNull {
                    it.sourceUri == uri || it.displayName == displayName
                }
                if (existing != null) {
                    withContext(Dispatchers.Main) {
                        val textGroups =
                            player.currentTracks.groups.filter {
                                it.type == C.TRACK_TYPE_TEXT && it.isSupported
                            }
                        val existingIndex = textGroups.indexOfFirst { group ->
                            val format = group.mediaTrackGroup.getFormat(0)
                            format.id == existing.id || format.label == existing.displayName
                        }
                        if (existingIndex != -1) {
                            Timber.i(
                                "External subtitle already loaded, selecting track at index $existingIndex",
                            )
                            switchToTrack(C.TRACK_TYPE_TEXT, existingIndex)
                        }
                    }
                    return@launch
                }

                val safeFileName = File(rawFileName).name.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
                val cacheFile =
                    File(
                        context.cacheDir,
                        "external_sub_${System.currentTimeMillis()}_$safeFileName",
                    )
                if (!cacheFile.canonicalPath.startsWith(context.cacheDir.canonicalPath)) {
                    throw SecurityException("Invalid subtitle destination path")
                }

                val maxBytes = 10L * 1024 * 1024
                var totalBytes = 0L
                val buffer = ByteArray(8192)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    cacheFile.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            totalBytes += read
                            if (totalBytes > maxBytes) {
                                cacheFile.delete()
                                throw IOException(
                                    "Subtitle file exceeds maximum allowed size (10MB)",
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: throw IOException("Could not open input stream for $uri")

                externalSubtitleCacheFiles.add(cacheFile)

                val mimeType =
                    when {
                        rawFileName.endsWith(".vtt", ignoreCase = true) -> MimeTypes.TEXT_VTT
                        rawFileName.endsWith(".ass", ignoreCase = true) ||
                            rawFileName.endsWith(
                                ".ssa",
                                ignoreCase = true,
                            ) -> MimeTypes.TEXT_SSA

                        rawFileName.endsWith(".sub", ignoreCase = true) ->
                            MimeTypes.APPLICATION_SUBRIP

                        else -> MimeTypes.APPLICATION_SUBRIP
                    }
                val externalId = "external_${cacheFile.name}"

                val loadedTrack =
                    LoadedExternalSubtitle(
                        id = externalId,
                        file = cacheFile,
                        displayName = displayName,
                        mimeType = mimeType,
                        sourceUri = uri,
                    )
                loadedExternalSubtitles.add(loadedTrack)

                withContext(Dispatchers.Main) {
                    pendingExternalSubtitleId = externalId
                    pendingExternalSubtitleFileName = displayName
                    if (isMpv) {
                        (player as? MPVPlayer)?.addSubtitle(
                            cacheFile.absolutePath,
                            displayName,
                            "und",
                            true,
                        )
                    } else {
                        val subConfig =
                            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(cacheFile))
                                .setId(externalId)
                                .setMimeType(mimeType)
                                .setLabel(displayName)
                                .setLanguage("und")
                                .build()
                        val currentItem = player.currentMediaItem
                        if (currentItem != null && currentItem.mediaId == targetMediaId) {
                            val currentSubs =
                                currentItem.localConfiguration?.subtitleConfigurations
                                    ?: emptyList()
                            val updatedConfigs =
                                currentSubs.filterNot { it.id == externalId } + subConfig
                            val updatedMediaItem =
                                currentItem
                                    .buildUpon()
                                    .setSubtitleConfigurations(updatedConfigs)
                                    .build()
                            val currentPos = player.currentPosition
                            val wasPlayWhenReady = player.playWhenReady
                            val isSyncPlayActive = syncPlayManager.state.value.isActive
                            suppressSameItemTransitionForMediaId = targetMediaId
                            if (isSyncPlayActive) {
                                syncPlayBridge.onLocalStreamReloadStarted(currentPos)
                            }
                            val targetResumePosMs =
                                if (isSyncPlayActive) {
                                    syncPlayBridge.getReloadTargetPositionMs(currentPos)
                                } else {
                                    currentPos
                                }
                            val waitingForReloadHandshake =
                                isSyncPlayActive && syncPlayBridge.isWaitingForReloadReady()
                            if (isSyncPlayActive) {
                                syncPlayBridge.onLocalStreamSwapDispatched()
                            }
                            player.replaceMediaItem(player.currentMediaItemIndex, updatedMediaItem)
                            player.seekTo(player.currentMediaItemIndex, targetResumePosMs)
                            player.prepare()
                            player.playWhenReady = !waitingForReloadHandshake && wasPlayWhenReady
                        }
                    }
                    _uiState.update { it.copy(isExternalSubtitleLoaded = true) }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to load external subtitle from $uri")
            }
        }
    }

    fun selectSpeed(speed: Float) {
        if (syncPlayManager.state.value.isActive) return
        player.setPlaybackSpeed(speed)
        _uiState.update { it.copy(playbackSpeed = speed) }
        if (appPreferences.getValue(appPreferences.playerPlaybackSpeedRemember)) {
            appPreferences.setValue(appPreferences.playerPlaybackSpeed, speed)
        }
    }

    fun setSleepTimer(mode: SleepTimerMode) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null

        when (mode) {
            is SleepTimerMode.Off -> {
                _uiState.update {
                    it.copy(sleepTimerStatus = SleepTimerStatus(SleepTimerMode.Off, 0L))
                }
            }

            is SleepTimerMode.EndOfMedia -> {
                val initialDuration = if (player.duration > 0) player.duration else 0L
                val initialPosition = maxOf(0L, player.currentPosition)
                val initialRemaining = maxOf(0L, initialDuration - initialPosition) / 1000L
                _uiState.update {
                    it.copy(
                        sleepTimerStatus =
                            SleepTimerStatus(
                                SleepTimerMode.EndOfMedia,
                                initialRemaining,
                            ),
                    )
                }
                sleepTimerJob = viewModelScope.launch {
                    while (true) {
                        delay(1000L.milliseconds)
                        val duration = if (player.duration > 0) player.duration else 0L
                        val position = maxOf(0L, player.currentPosition)
                        val remaining = maxOf(0L, duration - position) / 1000L
                        _uiState.update {
                            it.copy(
                                sleepTimerStatus =
                                    SleepTimerStatus(
                                        SleepTimerMode.EndOfMedia,
                                        remaining,
                                    ),
                            )
                        }
                    }
                }
            }

            is SleepTimerMode.Duration -> {
                val totalSeconds = mode.totalMinutes * 60L
                _uiState.update { it.copy(sleepTimerStatus = SleepTimerStatus(mode, totalSeconds)) }
                sleepTimerJob = viewModelScope.launch {
                    var remaining = totalSeconds
                    while (remaining > 0) {
                        delay(1000L.milliseconds)
                        remaining--
                        _uiState.update {
                            it.copy(sleepTimerStatus = SleepTimerStatus(mode, remaining))
                        }
                    }
                    _uiState.update {
                        it.copy(sleepTimerStatus = SleepTimerStatus(SleepTimerMode.Off, 0L))
                    }
                    if (syncPlayManager.state.value.isActive) {
                        leaveSyncPlayGroup()
                        player.pause()
                        eventsChannel.trySend(PlayerEvents.NavigateBack)
                    } else {
                        player.pause()
                    }
                }
            }
        }
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        if (syncPlayManager.state.value.isActive || syncPlayBridge.isSyncSpeedOverrideActive) {
            return
        }
        _uiState.update { it.copy(playbackSpeed = playbackParameters.speed) }
        if (appPreferences.getValue(appPreferences.playerPlaybackSpeedRemember)) {
            appPreferences.setValue(appPreferences.playerPlaybackSpeed, playbackParameters.speed)
        }
    }

    fun skipSegment(segment: FindroidSegment) {
        if (shouldSkipToNextEpisode(segment)) {
            skipToNextItem()
        } else {
            onUserSeekTo(segment.endTicks)
        }
        activeSegment = null
        _uiState.update { it.copy(currentSegment = null) }
    }

    private fun shouldSkipToNextEpisode(segment: FindroidSegment): Boolean {
        return appPreferences.getValue(appPreferences.playerAutoplayNext) &&
            SegmentUtils.shouldSkipToNextEpisode(
                segment = segment,
                hasNextMediaItem = _uiState.value.hasNextItem || player.hasNextMediaItem(),
                playerDurationMillis = player.duration,
                nextEpisodeThreshold =
                    appPreferences.getValue(appPreferences.playerMediaSegmentsNextEpisodeThreshold),
            )
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        super.onIsPlayingChanged(isPlaying)
        syncPlayBridge.onIsPlayingChanged(isPlaying)
        eventsChannel.trySend(PlayerEvents.IsPlayingChanged(isPlaying))

        if (isPlaying) {
            startPlaybackProgressJob()
            val mediaId = player.currentMediaItem?.mediaId ?: currentPlayingMediaId
            val mediaUuid = mediaId?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            if (
                mediaUuid != null &&
                    (!playbackManager.isReporting || playbackManager.currentItemId != mediaUuid)
            ) {
                val prevItemId = playbackManager.currentItemId
                val prevPositionMs = lastKnownPositionMs
                val prevDurationMs =
                    prevItemId?.let { resolveDurationForItem(it, lastKnownDurationMs) }
                        ?: C.TIME_UNSET
                val startPositionMs = player.currentPosition.coerceAtLeast(0L)
                val startPlayMethod = currentPlayMethod
                val startMediaSourceId = currentMediaSourceId
                val startPlaySessionId = playSessionId
                viewModelScope.launch {
                    playbackManager.startSession(
                        itemId = mediaUuid,
                        positionMs = startPositionMs,
                        playMethod = startPlayMethod,
                        mediaSourceId = startMediaSourceId,
                        playSessionId = startPlaySessionId,
                        previousDurationMs = prevDurationMs,
                        previousPositionMs = prevPositionMs,
                    )
                }
            } else {
                updatePlaybackProgress()
            }
        } else {
            stopPlaybackProgressJob()
            if (playbackManager.isReporting) {
                updatePlaybackProgress()
            }
        }
    }

    fun onUserPlay() {
        if (syncPlayManager.state.value.isActive) {
            syncPlayBridge.onUserPlay()
        } else {
            player.play()
        }
    }

    fun onUserPause() {
        if (syncPlayManager.state.value.isActive) {
            syncPlayBridge.onUserPause()
        } else {
            player.pause()
        }
    }

    fun onUserTogglePlayPause() {
        val syncState = syncPlayManager.state.value
        if (syncState.isActive) {
            when {
                syncState.activeGroup?.state == GroupStateType.WAITING ->
                    syncPlayBridge.onUserPlay()

                player.playWhenReady -> syncPlayBridge.onUserPause()
                else -> syncPlayBridge.onUserPlay()
            }
        } else {
            if (player.playWhenReady) player.pause() else player.play()
        }
    }

    fun onUserSeekTo(positionMs: Long) {
        val duration = player.duration
        val clampedMs =
            if (duration > 0L) {
                positionMs.coerceIn(0L, duration)
            } else {
                positionMs.coerceAtLeast(0L)
            }
        if (syncPlayManager.state.value.isActive) {
            syncPlayBridge.onUserSeekImmediate(clampedMs)
        } else {
            player.seekTo(clampedMs)
        }
    }

    fun onUserSeekRelative(deltaMs: Long): Long {
        if (syncPlayManager.state.value.isActive) {
            return onUserSeekRelativeDebounced(deltaMs)
        }
        val currentPos = player.currentPosition.takeIf { it >= 0L } ?: 0L
        val duration = player.duration
        val targetMs =
            if (duration > 0L) {
                (currentPos + deltaMs).coerceIn(0L, duration)
            } else {
                (currentPos + deltaMs).coerceAtLeast(0L)
            }
        onUserSeekTo(targetMs)
        return targetMs
    }

    fun onUserSeekDebounced(positionMs: Long) {
        val duration = player.duration
        val clampedMs =
            if (duration > 0L) {
                positionMs.coerceIn(0L, duration)
            } else {
                positionMs.coerceAtLeast(0L)
            }
        if (syncPlayManager.state.value.isActive) {
            syncPlayBridge.onUserSeekDebounced(clampedMs)
        } else {
            player.seekTo(clampedMs)
        }
    }

    fun onUserSeekRelativeDebounced(deltaMs: Long): Long {
        val basePos =
            if (syncPlayManager.state.value.isActive) {
                syncPlayBridge.getEffectiveSeekBasePositionMs()
            } else {
                player.currentPosition.takeIf { it >= 0L } ?: 0L
            }
        val duration = player.duration
        val targetMs =
            if (duration > 0L) {
                (basePos + deltaMs).coerceIn(0L, duration)
            } else {
                (basePos + deltaMs).coerceAtLeast(0L)
            }
        onUserSeekDebounced(targetMs)
        return targetMs
    }

    fun onUserScrubbingChanged(isScrubbing: Boolean) {
        syncPlayBridge.onUserScrubbingChanged(isScrubbing)
    }

    fun onActivityBackgrounded() {
        if (syncPlayManager.state.value.isActive) {
            syncPlayBridge.onActivityBackgrounded()
        } else {
            playWhenReady = player.playWhenReady
            player.playWhenReady = false
        }
        updatePlaybackProgress()
    }

    fun onActivityForegrounded() {
        if (syncPlayManager.state.value.isActive) {
            syncPlayBridge.onActivityForegrounded()
        } else {
            player.playWhenReady = playWhenReady
        }
    }

    fun onPlaybackFinishing() {
        player.pause()
        if (syncPlayManager.state.value.isActive) {
            syncPlayManager.detachPlayer()
        }
    }

    fun onPipTransitionStarted() {
        syncPlayBridge.onPipTransitionStarted()
    }

    fun leaveSyncPlayGroup() {
        appScope.launch { syncPlayManager.leaveGroup() }
    }

    fun refreshSyncPlayGroup() {
        viewModelScope.launch { syncPlayManager.refreshActiveGroup() }
    }

    fun updateSyncPlayExtraTimeOffsetMs(offsetMs: Long) {
        syncPlayManager.updateExtraTimeOffsetMs(offsetMs)
    }

    fun reconnectSyncPlay() {
        syncPlayManager.reconnectNow()
    }

    private fun formatMpvVideoOutput(state: MpvVideoOutputState): String {
        val modeLabelRes =
            when (state.outputMode) {
                MpvHdrOutputMode.SDR -> CoreR.string.playback_info_video_output_sdr
                MpvHdrOutputMode.HDR10 -> CoreR.string.playback_info_video_output_hdr10
                MpvHdrOutputMode.HLG -> CoreR.string.playback_info_video_output_hlg
                MpvHdrOutputMode.TONE_MAPPED_SDR ->
                    CoreR.string.playback_info_video_output_tone_mapped_sdr
            }
        return application.getString(
            CoreR.string.playback_info_video_output_format,
            state.activeVo,
            application.getString(modeLabelRes),
        )
    }

    private companion object {
        const val QUEUE_RUNWAY = 2
    }
}

sealed interface PlayerEvents {
    data object NavigateBack : PlayerEvents

    data class IsPlayingChanged(val isPlaying: Boolean) : PlayerEvents
}

internal fun isHdrColorTransfer(colorTransfer: Int): Boolean =
    colorTransfer == C.COLOR_TRANSFER_ST2084 || colorTransfer == C.COLOR_TRANSFER_HLG

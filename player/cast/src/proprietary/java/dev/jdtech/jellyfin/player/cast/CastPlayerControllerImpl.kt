package dev.jdtech.jellyfin.player.cast

import android.content.Context
import android.net.Uri
import com.google.android.gms.cast.Cast
import com.google.android.gms.cast.MediaError
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.MediaTrack
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.player.cast.devices.Chromecast
import dev.jdtech.jellyfin.player.cast.devices.ChromecastH265
import dev.jdtech.jellyfin.player.cast.models.CastConnectionState
import dev.jdtech.jellyfin.player.cast.models.CastMediaItem
import dev.jdtech.jellyfin.player.cast.models.CastPlaybackStatus
import dev.jdtech.jellyfin.player.cast.models.CastPlayerState
import dev.jdtech.jellyfin.player.core.domain.PlayMethodHelper
import dev.jdtech.jellyfin.player.core.domain.PlaybackManager
import dev.jdtech.jellyfin.player.core.domain.PlaylistManager
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.PlayerItem
import dev.jdtech.jellyfin.player.core.domain.models.PlayerMediaType
import dev.jdtech.jellyfin.player.core.domain.models.Track
import dev.jdtech.jellyfin.player.core.domain.models.VideoQualityOption
import dev.jdtech.jellyfin.player.core.domain.utils.NetworkSpeedUtils.measureNetworkSpeed
import dev.jdtech.jellyfin.player.core.domain.utils.StreamUtils
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.getTranslatablePartName
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CodecType
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.jellyfin.sdk.model.api.ProfileCondition
import org.jellyfin.sdk.model.api.ProfileConditionType
import org.jellyfin.sdk.model.api.ProfileConditionValue
import org.jellyfin.sdk.model.serializer.toUUID
import org.json.JSONObject
import timber.log.Timber

class CastPlayerControllerImpl
constructor(
    private val context: Context,
    private val jellyfinApi: JellyfinApi,
    private val sessionManager: GoogleCastSessionDelegate,
    private val playbackManager: PlaybackManager,
    private val playlistManager: PlaylistManager,
    private val appPreferences: AppPreferences,
) : GoogleCastPlayerDelegate {

    internal var mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    private val _currentItem = MutableStateFlow<CastMediaItem?>(null)
    override val currentItem: StateFlow<CastMediaItem?> = _currentItem.asStateFlow()

    private val _playerState = MutableStateFlow(CastPlayerState())
    override val playerState: StateFlow<CastPlayerState> = _playerState.asStateFlow()

    private val _playbackInfoData = MutableStateFlow<PlaybackInfoData?>(null)
    override val playbackInfoData: StateFlow<PlaybackInfoData?> = _playbackInfoData.asStateFlow()

    private val _selectedQuality =
        MutableStateFlow(
            VideoQualityOption.fromPreferenceKey(
                appPreferences.getValue(appPreferences.playerDefaultQuality),
            ),
        )
    override val selectedQuality: StateFlow<VideoQualityOption> = _selectedQuality.asStateFlow()

    private val _isSpeedTesting = MutableStateFlow(false)
    override val isSpeedTesting: StateFlow<Boolean> = _isSpeedTesting.asStateFlow()

    private val _autoResolvedQualityLabel = MutableStateFlow<String?>(null)
    override val autoResolvedQualityLabel: StateFlow<String?> =
        _autoResolvedQualityLabel.asStateFlow()

    private var _castContext: CastContext? = null
    private val castContext: CastContext?
        get() {
            if (_castContext != null) return _castContext
            return try {
                CastContext.getSharedInstance(context).also { _castContext = it }
            } catch (e: Exception) {
                Timber.e(e, "Failed to get CastContext")
                null
            }
        }

    private var remoteMediaClient: RemoteMediaClient? = null
    private var castSession: CastSession? = null

    private val json = Json { ignoreUnknownKeys = true }

    private val queueMutex = Mutex()

    private val scope = CoroutineScope(mainDispatcher + SupervisorJob())

    private var playJob: Job? = null
    private var audioTrackJob: Job? = null
    private var queueJob: Job? = null

    @Volatile private var isSessionRestored = false
    @Volatile private var isReporting = false
    @Volatile private var lastActiveItemId: Int = MediaQueueItem.INVALID_ITEM_ID
    @Volatile private var lastActiveItemUuid: Uuid? = null

    @Volatile private var measuredSpeedBps: Int? = null
    @Volatile private var playMethod: FindroidPlayMethod = FindroidPlayMethod.DIRECT_PLAY
    @Volatile private var audioStreamIndex: Int? = null
    @Volatile private var subtitleStreamIndex: Int? = null

    private data class BuildMediaResult(
        val mediaInfo: MediaInfo,
        val playbackInfo: PlaybackInfoResponse,
        val subtitleTracks: List<Track>,
        val audioTracks: List<Track>,
        val videoWidth: Int?,
        val videoHeight: Int?,
    )

    private val itemCache = ConcurrentHashMap<Uuid, CastMediaItem>()
    private val itemDuration = ConcurrentHashMap<Uuid, Long>()

    private val remoteMediaClientCallback =
        object : RemoteMediaClient.Callback() {
            override fun onStatusUpdated() {
                updatePlaybackStatus()

                if (!isSessionRestored && remoteMediaClient?.mediaStatus != null) {
                    restoreSession()
                }
            }

            override fun onMetadataUpdated() {
                super.onMetadataUpdated()
                val client = remoteMediaClient ?: return
                val itemIdStr = client.currentItem?.media?.customData?.optString("itemId") ?: return
                val itemId =
                    try {
                        itemIdStr.toUUID()
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to parse itemId in onMetadataUpdated: $itemIdStr")
                        return
                    }

                val cachedItem = itemCache[itemId.toKotlinUuid()]
                if (cachedItem != null) {
                    _currentItem.value = cachedItem
                    updatePlaybackInfoData(cachedItem)
                    itemDuration[itemId.toKotlinUuid()] = client.streamDuration
                    manageQueue(itemId.toKotlinUuid())
                } else {
                    val playbackInfoStr =
                        client.currentItem?.media?.customData?.optString("playbackInfo")
                    val playbackInfo =
                        if (!playbackInfoStr.isNullOrEmpty()) {
                            try {
                                json.decodeFromString<PlaybackInfoResponse>(playbackInfoStr)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to decode playbackInfo in onMetadataUpdated")
                                null
                            }
                        } else null
                    restoreRemoteItem(
                        itemIdStr = itemIdStr,
                        playbackInfo = playbackInfo,
                        isCurrent = true,
                    )
                }
            }

            override fun onQueueStatusUpdated() {
                val client = remoteMediaClient ?: return
                val currentActiveItemId = client.mediaStatus?.currentItemId ?: return

                if (currentActiveItemId != lastActiveItemId) {
                    if (lastActiveItemId != MediaQueueItem.INVALID_ITEM_ID) {
                        val previousItem = client.mediaStatus?.getQueueItemById(lastActiveItemId)
                        val previousItemIdStr = previousItem?.media?.customData?.optString("itemId")
                        val previousUuid =
                            try {
                                previousItemIdStr?.toUUID()?.toKotlinUuid()
                            } catch (_: Exception) {
                                null
                            } ?: lastActiveItemUuid

                        if (previousUuid != null) {
                            stopReporting(previousUuid)
                        }
                        if (currentActiveItemId != MediaQueueItem.INVALID_ITEM_ID) {
                            startReporting()
                        }
                    }

                    lastActiveItemId = currentActiveItemId
                    val currentItem = client.mediaStatus?.getQueueItemById(currentActiveItemId)
                    val currentItemIdStr = currentItem?.media?.customData?.optString("itemId")
                    lastActiveItemUuid =
                        try {
                            currentItemIdStr?.toUUID()?.toKotlinUuid()
                        } catch (_: Exception) {
                            null
                        }
                }
            }

            override fun onMediaError(p0: MediaError) {
                super.onMediaError(p0)
                Timber.e("Media Error: $p0")
                _playerState.update { it.copy(status = CastPlaybackStatus.ERROR) }
            }
        }

    private val playbackReportingCallback = RemoteMediaClient.ProgressListener { progressMs, _ ->
        reportPlaybackProgressAndState(progressMs)
    }

    private val remoteMediaClientProgressListener =
        RemoteMediaClient.ProgressListener { progressMs, durationMs ->
            val safeProgress = progressMs.coerceAtLeast(0L)
            val currentItemId = _currentItem.value?.item?.itemId
            val cachedDuration =
                currentItemId?.let { itemDuration[it] }?.takeIf { it > 0L }
                    ?: _playerState.value.duration.takeIf { it > 0L }
                    ?: 0L
            val safeDuration = if (durationMs > 0L) durationMs else cachedDuration
            _playerState.update {
                it.copy(
                    currentPosition = safeProgress,
                    duration = safeDuration,
                )
            }
            if (currentItemId != null && safeDuration > 0L) {
                itemDuration[currentItemId] = safeDuration
            }
        }

    private val castSessionListener =
        object : Cast.Listener() {
            override fun onVolumeChanged() {
                val session = castSession ?: return
                try {
                    val volume = session.volume.toFloat()
                    val isMuted = session.isMute
                    _playerState.update {
                        it.copy(
                            volume = volume,
                            isMuted = isMuted,
                        )
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Failed to update volume from CastSession")
                }
            }

            override fun onStandbyStateChanged(standbyState: Int) {
                if (standbyState == Cast.STANDBY_STATE_YES) {
                    stop()
                }
            }
        }

    init {
        scope.launch {
            sessionManager.connectionState.collect { state ->
                val session =
                    if (state == CastConnectionState.CONNECTED) {
                        try {
                            castContext?.sessionManager?.currentCastSession
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to get currentCastSession")
                            null
                        }
                    } else {
                        null
                    }

                if (state == CastConnectionState.CONNECTED && session != null) {
                    if (session != castSession) {
                        // Cleanup previous session
                        if (castSession != null) {
                            try {
                                castSession?.removeCastListener(castSessionListener)
                                remoteMediaClient?.unregisterCallback(remoteMediaClientCallback)
                                remoteMediaClient?.removeProgressListener(
                                    remoteMediaClientProgressListener,
                                )
                                remoteMediaClient?.removeProgressListener(playbackReportingCallback)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to clean up previous CastSession")
                            }
                        }

                        // Setup new session
                        castSession = session
                        try {
                            castSession?.addCastListener(castSessionListener)
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to add cast listener")
                        }

                        remoteMediaClient = session.remoteMediaClient
                        remoteMediaClient?.let { client ->
                            try {
                                client.registerCallback(remoteMediaClientCallback)
                            } catch (e: Exception) {
                                Timber.e(e, "Failed to register callback on RemoteMediaClient")
                            }
                            isSessionRestored = false
                            restoreSession()
                        }

                        try {
                            _playerState.update {
                                it.copy(
                                    volume = session.volume.toFloat(),
                                    isMuted = session.isMute,
                                )
                            }
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to read initial volume/mute state")
                        }
                    }
                } else if (state == CastConnectionState.DISCONNECTED) {
                    clearSession()
                }
            }
        }
    }

    private fun clearSession() {
        Timber.d("Clear session")

        stopReporting()

        try {
            remoteMediaClient?.unregisterCallback(remoteMediaClientCallback)
            remoteMediaClient?.removeProgressListener(remoteMediaClientProgressListener)
            remoteMediaClient?.removeProgressListener(playbackReportingCallback)
        } catch (e: Exception) {
            Timber.e(e, "Failed to unregister remote media client listeners")
        }
        remoteMediaClient = null

        try {
            castSession?.removeCastListener(castSessionListener)
        } catch (e: Exception) {
            Timber.e(e, "Failed to remove cast listener")
        }
        castSession = null

        _currentItem.value = null
        _playbackInfoData.value = null
        _playerState.update { CastPlayerState() }
        isSessionRestored = false
        lastActiveItemId = MediaQueueItem.INVALID_ITEM_ID
        lastActiveItemUuid = null
        itemCache.clear()
        itemDuration.clear()
    }

    private fun mapPlaybackStatus(client: RemoteMediaClient): CastPlaybackStatus {
        return when (client.playerState) {
            MediaStatus.PLAYER_STATE_BUFFERING,
            MediaStatus.PLAYER_STATE_LOADING -> CastPlaybackStatus.BUFFERING

            MediaStatus.PLAYER_STATE_PLAYING -> CastPlaybackStatus.PLAYING
            MediaStatus.PLAYER_STATE_PAUSED -> CastPlaybackStatus.PAUSED
            MediaStatus.PLAYER_STATE_IDLE -> {
                when (client.idleReason) {
                    MediaStatus.IDLE_REASON_FINISHED -> CastPlaybackStatus.ENDED
                    MediaStatus.IDLE_REASON_ERROR -> CastPlaybackStatus.ERROR
                    else -> CastPlaybackStatus.IDLE
                }
            }

            else -> CastPlaybackStatus.IDLE
        }
    }

    private fun updatePlaybackStatus() {
        val client = remoteMediaClient ?: return
        val playbackStatus = mapPlaybackStatus(client)

        _playerState.update { it.copy(status = playbackStatus) }

        when (playbackStatus) {
            CastPlaybackStatus.ENDED,
            CastPlaybackStatus.IDLE -> {
                val itemId = _currentItem.value?.item?.itemId
                stopReporting(itemId)
                _currentItem.value = null
                try {
                    remoteMediaClient?.removeProgressListener(remoteMediaClientProgressListener)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to remove progress listener")
                }
            }

            CastPlaybackStatus.PLAYING -> {
                startReporting()
                try {
                    remoteMediaClient?.removeProgressListener(remoteMediaClientProgressListener)
                    remoteMediaClient?.addProgressListener(remoteMediaClientProgressListener, 1000L)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to add progress listener")
                }
            }

            CastPlaybackStatus.PAUSED -> {
                if (isReporting) {
                    reportPlaybackProgressAndState()
                    try {
                        remoteMediaClient?.removeProgressListener(playbackReportingCallback)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to remove playback reporting listener")
                    }
                }
                try {
                    remoteMediaClient?.removeProgressListener(remoteMediaClientProgressListener)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to remove progress listener")
                }
            }

            else -> {
                if (isReporting) {
                    reportPlaybackProgressAndState()
                }
            }
        }
    }

    private fun reportPlaybackProgressAndState(positionMs: Long? = null) {
        val client = remoteMediaClient ?: return
        val currentItem = _currentItem.value ?: return
        val playbackInfo = currentItem.playbackInfo
        val safePosition = (positionMs ?: client.approximateStreamPosition).coerceAtLeast(0L)

        scope.launch {
            try {
                playbackManager.reportProgress(
                    itemId = currentItem.item.itemId,
                    positionMs = safePosition,
                    isPaused = !client.isPlaying,
                    playMethod = playMethod,
                    mediaSourceId = playbackInfo?.mediaSources?.firstOrNull()?.id,
                    playSessionId = playbackInfo?.playSessionId,
                )
            } catch (e: Exception) {
                Timber.e(
                    e,
                    "Failed to report playback progress for item: ${currentItem.item.itemId}",
                )
            }
        }
    }

    private fun startReporting() {
        if (!isReporting) {
            val client = remoteMediaClient ?: return
            val currentItem = _currentItem.value ?: return
            val playbackInfo = currentItem.playbackInfo
            val mediaSource = playbackInfo?.mediaSources?.firstOrNull()
            val startPositionMs =
                if (client.approximateStreamPosition <= 0L) {
                    currentItem.item.playbackPosition.coerceAtLeast(0L)
                } else {
                    client.approximateStreamPosition
                }

            playMethod =
                PlayMethodHelper.determinePlayMethod(
                    supportsDirectPlay = mediaSource?.supportsDirectPlay ?: false,
                    enableDirectPlay = true,
                    transcodingUrl = mediaSource?.transcodingUrl,
                )

            scope.launch {
                try {
                    playbackManager.reportStart(
                        itemId = currentItem.item.itemId,
                        positionMs = startPositionMs,
                        playMethod = playMethod,
                        mediaSourceId = mediaSource?.id,
                        playSessionId = playbackInfo?.playSessionId,
                    )
                } catch (e: Exception) {
                    Timber.e(e, "Failed to report start for item: ${currentItem.item.itemId}")
                }
            }

            isReporting = true
        } else {
            reportPlaybackProgressAndState()
        }

        try {
            remoteMediaClient?.removeProgressListener(playbackReportingCallback)
            remoteMediaClient?.addProgressListener(playbackReportingCallback, 10000L)
        } catch (e: Exception) {
            Timber.e(e, "Failed to add playback reporting progress listener")
        }
    }

    private fun stopReporting(itemId: Uuid? = null) {
        if (!isReporting) return

        val targetItemId = itemId ?: _currentItem.value?.item?.itemId
        if (targetItemId != null) {
            val currentItem =
                itemCache[targetItemId]
                    ?: _currentItem.value?.takeIf { it.item.itemId == targetItemId }
            val playbackInfo = currentItem?.playbackInfo
            val playerState = _playerState.value
            val client = remoteMediaClient
            val duration =
                itemDuration[targetItemId]?.takeIf { it > 0L }
                    ?: playerState.duration.takeIf { it > 0L }
                    ?: client?.streamDuration?.takeIf { it > 0L }
                    ?: 0L

            scope.launch {
                try {
                    playbackManager.reportStop(
                        itemId = targetItemId,
                        positionMs = playerState.currentPosition.coerceAtLeast(0L),
                        durationMs = duration.coerceAtLeast(1L),
                        mediaSourceId = playbackInfo?.mediaSources?.firstOrNull()?.id,
                        playSessionId = playbackInfo?.playSessionId,
                    )
                } catch (e: Exception) {
                    Timber.e(e, "Failed to report playback stop for item: $targetItemId")
                }
            }
        }

        if (itemId != null) {
            itemCache.remove(itemId)
            itemDuration.remove(itemId)
        } else {
            itemCache.clear()
            itemDuration.clear()
        }

        try {
            remoteMediaClient?.removeProgressListener(playbackReportingCallback)
        } catch (e: Exception) {
            Timber.e(e, "Failed to remove playback reporting progress listener")
        }
        isReporting = false
    }

    private fun restoreSession() {
        val client = remoteMediaClient ?: return
        val status = client.mediaStatus ?: return

        if (status.playerState == MediaStatus.PLAYER_STATE_IDLE || isSessionRestored) return

        Timber.d("Restoring Session")
        isSessionRestored = true

        val currentItemId = status.currentItemId

        val currentQueueItem = status.getQueueItemById(currentItemId)
        val streamUrl = currentQueueItem?.media?.contentId
        Timber.d("Stream Url: $streamUrl")
        audioStreamIndex = streamUrl?.let { url ->
            Uri.parse(url).let { uri ->
                uri.queryParameterNames
                    .firstOrNull { it.equals("AudioStreamIndex", ignoreCase = true) }
                    ?.let { uri.getQueryParameter(it)?.toIntOrNull() }
            }
        }
        subtitleStreamIndex = status.activeTrackIds?.firstOrNull()?.toInt()

        status.queueItems.forEach { queueItem ->
            val customData = queueItem.media?.customData ?: return@forEach
            val itemIdStr = customData.optString("itemId") ?: return@forEach
            val playbackInfoStr = customData.optString("playbackInfo")
            val playbackInfo =
                if (!playbackInfoStr.isNullOrEmpty()) {
                    try {
                        json.decodeFromString<PlaybackInfoResponse>(playbackInfoStr)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to decode playbackInfo")
                        null
                    }
                } else null

            val uuid =
                try {
                    itemIdStr.toUUID()
                } catch (_: Exception) {
                    null
                }
            if (uuid != null && !itemCache.containsKey(uuid.toKotlinUuid())) {
                restoreRemoteItem(
                    itemIdStr = itemIdStr,
                    playbackInfo = playbackInfo,
                    isCurrent = (queueItem.itemId == currentItemId),
                )
            }
        }

        updatePlaybackStatus()

        currentQueueItem?.media?.customData?.optString("itemId")?.let { idStr ->
            try {
                val uuid = idStr.toUUID().toKotlinUuid()
                Timber.d("Managing queue")
                manageQueue(uuid)
            } catch (e: Exception) {
                Timber.e(e, "Failed to parse UUID for queue management: $idStr")
            }
        }

        Timber.d("Restored Session")
        Timber.d("Audio stream index: $audioStreamIndex")
        Timber.d("Subtitle stream index: $subtitleStreamIndex")
    }

    private fun restoreRemoteItem(
        itemIdStr: String,
        playbackInfo: PlaybackInfoResponse?,
        isCurrent: Boolean = false,
    ) {
        scope.launch {
            try {
                val itemId = Uuid.parse(itemIdStr)
                val userId = jellyfinApi.userId
                val findroidItem =
                    withContext(ioDispatcher) {
                        jellyfinApi.libraryApi
                            .getItem(itemId.toJavaUuid(), userId?.toJavaUuid())
                            .content
                    }
                val itemKind =
                    when (findroidItem.type) {
                        BaseItemKind.MOVIE -> FindroidItemKind.MOVIE
                        BaseItemKind.EPISODE -> FindroidItemKind.EPISODE
                        else -> return@launch
                    }
                val playerItem =
                    playlistManager.getInitialItem(
                        itemId = itemId,
                        itemKind = itemKind,
                        mediaSourceIndex = null,
                        startFromBeginning = false,
                    )
                if (playerItem != null) {
                    val mediaSource = playbackInfo?.mediaSources?.firstOrNull()

                    val (_, subtitles, audio) =
                        if (mediaSource != null) {
                            getTracks(mediaSource)
                        } else {
                            Triple(emptyList(), emptyList(), emptyList())
                        }
                    val videoStream =
                        mediaSource?.mediaStreams?.firstOrNull {
                            it.type == MediaStreamType.VIDEO
                        }

                    val castItem =
                        CastMediaItem(
                            item = playerItem,
                            playbackInfo = playbackInfo,
                            subtitleTracks = subtitles,
                            audioTracks = audio,
                            videoWidth = videoStream?.width,
                            videoHeight = videoStream?.height,
                        )

                    itemCache[playerItem.itemId] = castItem

                    if (isCurrent) {
                        _currentItem.value = castItem
                        updatePlaybackInfoData(castItem)
                        manageQueue(itemId)
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to restore item $itemIdStr")
            }
        }
    }

    private suspend fun getPlaybackInfo(
        item: PlayerItem,
        audioStreamIndex: Int?,
        forceSpeedTest: Boolean = false,
    ): PlaybackInfoResponse? =
        withContext(ioDispatcher) {
            val userId = jellyfinApi.userId
            val connectedDevice = sessionManager.connectedDevice.value
            val supportsH265 = connectedDevice?.supportsH265 == true
            val baseProfile =
                if (supportsH265) ChromecastH265.deviceProfile else Chromecast.deviceProfile
            val deviceMaxBitrate =
                baseProfile.maxStaticBitrate ?: baseProfile.maxStreamingBitrate ?: 12_000_000

            val quality = _selectedQuality.value
            val speedBps =
                if (quality.isAuto && (forceSpeedTest || measuredSpeedBps == null)) {
                    _isSpeedTesting.value = true
                    try {
                        measureNetworkSpeed(jellyfinApi).also { measured ->
                            if (measured != null) measuredSpeedBps = measured
                        }
                    } finally {
                        _isSpeedTesting.value = false
                    }
                } else {
                    measuredSpeedBps
                }

            val bitrates =
                StreamUtils.computePlaybackBitrates(
                    selectedQuality = quality,
                    settingMaxBitrateKbps =
                        appPreferences.getValue(appPreferences.castMaxBitrateKbps),
                    measuredSpeedBps = speedBps,
                    deviceMaxBitrateBps = deviceMaxBitrate,
                )

            _autoResolvedQualityLabel.value =
                if (quality.isAuto) {
                    VideoQualityOption.formatBitrate(bitrates.maxStreamingBitrate)
                } else {
                    null
                }

            val profile =
                baseProfile.withQualityConstraints(
                    maxStreamingBitrate = bitrates.maxStreamingBitrate,
                    maxStaticBitrate = bitrates.maxStaticBitrate,
                    maxWidth = quality.maxWidth,
                    maxHeight = quality.maxHeight,
                )

            val enableDirectPlay =
                (quality.isOriginal || quality.isAuto) && audioStreamIndex == null
            val requestMaxStreamingBitrate =
                if (enableDirectPlay) null else bitrates.maxStreamingBitrate

            try {
                jellyfinApi.mediaInfoApi
                    .getPostedPlaybackInfo(
                        item.itemId.toJavaUuid(),
                        PlaybackInfoDto(
                            userId = userId?.toJavaUuid(),
                            mediaSourceId = item.mediaSourceId,
                            deviceProfile = profile,
                            maxStreamingBitrate = requestMaxStreamingBitrate,
                            audioStreamIndex = audioStreamIndex,
                            enableDirectPlay = enableDirectPlay,
                            enableDirectStream = true,
                            enableTranscoding = true,
                            allowAudioStreamCopy = true,
                            allowVideoStreamCopy = true,
                        ),
                    )
                    .content
            } catch (e: Exception) {
                Timber.e(e, "Failed to get playback info")
                null
            }
        }

    private fun Uri.toCastOptimizeImageUri(
        mediaType: PlayerMediaType = PlayerMediaType.MOVIE,
        isBackdrop: Boolean = false,
    ): Uri {
        val quality = 70

        val (targetWidthPx, targetHeightPx) =
            if (mediaType == PlayerMediaType.EPISODE || isBackdrop) {
                1280 to 720
            } else {
                480 to 720
            }

        return this.buildUpon()
            .appendQueryParameter("fillWidth", targetWidthPx.toString())
            .appendQueryParameter("fillHeight", targetHeightPx.toString())
            .appendQueryParameter("quality", quality.toString())
            .build()
    }

    private suspend fun buildMediaInfo(item: PlayerItem): BuildMediaResult? =
        withContext(ioDispatcher) {
            val apiBaseUrl = jellyfinApi.api.baseUrl?.removeSuffix("/").orEmpty()
            val baseUrl =
                sessionManager.resolveCastBaseUrl()?.removeSuffix("/").orEmpty().ifEmpty {
                    apiBaseUrl
                }
            if (baseUrl.isEmpty()) {
                Timber.e("Base URL is empty, cannot build MediaInfo")
                return@withContext null
            }

            val mediaType =
                if (item.mediaType == PlayerMediaType.EPISODE) MediaMetadata.MEDIA_TYPE_TV_SHOW
                else MediaMetadata.MEDIA_TYPE_MOVIE
            val partName = item.partName
            val itemTitle =
                if (partName != null) {
                    "${item.name} - ${partName.getTranslatablePartName(context)}"
                } else {
                    item.name
                }

            val mediaMetadata =
                MediaMetadata(mediaType).apply {
                    putString(MediaMetadata.KEY_TITLE, itemTitle)
                    item.seriesName?.let { putString(MediaMetadata.KEY_SERIES_TITLE, it) }

                    item.indexNumber?.let { putInt(MediaMetadata.KEY_EPISODE_NUMBER, it) }
                    item.parentIndexNumber?.let { putInt(MediaMetadata.KEY_SEASON_NUMBER, it) }

                    item.images.showPrimary?.uri?.let {
                        addImage(
                            WebImage(
                                it.withCastBaseUrl(apiBaseUrl, baseUrl).toCastOptimizeImageUri(),
                            ),
                        )
                    }
                    item.images.showBackdrop?.uri?.let {
                        addImage(
                            WebImage(
                                it.withCastBaseUrl(apiBaseUrl, baseUrl)
                                    .toCastOptimizeImageUri(isBackdrop = true),
                            ),
                        )
                    }

                    item.images.primary?.uri?.let {
                        addImage(
                            WebImage(
                                it.withCastBaseUrl(apiBaseUrl, baseUrl)
                                    .toCastOptimizeImageUri(item.mediaType),
                            ),
                        )
                    }
                    item.images.backdrop?.uri?.let {
                        addImage(
                            WebImage(
                                it.withCastBaseUrl(apiBaseUrl, baseUrl)
                                    .toCastOptimizeImageUri(
                                        item.mediaType,
                                        isBackdrop = true,
                                    ),
                            ),
                        )
                    }
                }

            val playbackInfo = getPlaybackInfo(item, audioStreamIndex) ?: return@withContext null

            val customData =
                JSONObject().apply {
                    put("itemId", item.itemId.toString())
                    put("playbackInfo", json.encodeToString(playbackInfo))
                }

            val mediaSource = playbackInfo.mediaSources.firstOrNull() ?: return@withContext null

            val streamUrl =
                StreamUtils.buildStreamUrl(
                    baseUrl = baseUrl,
                    itemId = item.itemId,
                    mediaSourceId = mediaSource.id,
                    transcodingUrl = mediaSource.transcodingUrl,
                    audioStreamIndex = audioStreamIndex,
                )
            val contentType =
                if (mediaSource.supportsDirectPlay && mediaSource.transcodingUrl.isNullOrBlank()) {
                    mediaSource.container?.let { if (it.contains("/")) it else "video/$it" }
                        ?: "video/mp4"
                } else {
                    "application/x-mpegurl"
                }

            Timber.d("Video url: $streamUrl")

            val mediaInfoBuilder =
                MediaInfo.Builder(streamUrl)
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                    .setContentType(contentType)
                    .setMetadata(mediaMetadata)
                    .setCustomData(customData)

            mediaSource.runTimeTicks?.let { ticks ->
                val durationMs = ticks / 10_000
                if (durationMs > 0L) {
                    mediaInfoBuilder.setStreamDuration(durationMs)
                    itemDuration[item.itemId] = durationMs
                }
            }

            val (castTracks, subtitles, audio) = getTracks(mediaSource, apiBaseUrl, baseUrl)

            if (castTracks.isNotEmpty()) {
                mediaInfoBuilder.setMediaTracks(castTracks)
            }

            val videoStream =
                mediaSource.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }

            BuildMediaResult(
                mediaInfo = mediaInfoBuilder.build(),
                playbackInfo = playbackInfo,
                subtitleTracks = subtitles,
                audioTracks = audio,
                videoWidth = videoStream?.width,
                videoHeight = videoStream?.height,
            )
        }

    private fun Uri.withCastBaseUrl(apiBaseUrl: String, castBaseUrl: String): Uri {
        if (apiBaseUrl.isEmpty() || apiBaseUrl.equals(castBaseUrl, ignoreCase = true)) return this
        val raw = toString()
        return if (raw.startsWith(apiBaseUrl, ignoreCase = true)) {
            Uri.parse(castBaseUrl + raw.substring(apiBaseUrl.length))
        } else {
            this
        }
    }

    private fun getTracks(
        mediaSource: MediaSourceInfo,
        apiBaseUrl: String = jellyfinApi.api.baseUrl?.removeSuffix("/").orEmpty(),
        castBaseUrl: String =
            sessionManager.resolveCastBaseUrl()?.removeSuffix("/").orEmpty().ifEmpty { apiBaseUrl },
    ): Triple<List<MediaTrack>, List<Track>, List<Track>> {
        val castTracks = mutableListOf<MediaTrack>()
        val subtitles = mutableListOf<Track>()
        val audio = mutableListOf<Track>()

        mediaSource.mediaStreams?.forEach { stream ->
            // Subtitle
            if (stream.type == MediaStreamType.SUBTITLE) {
                val trackId = (stream.index + 100)
                val deliveryUrl = stream.deliveryUrl

                if (subtitleStreamIndex == null && stream.isDefault) {
                    subtitleStreamIndex = trackId
                }

                if (!deliveryUrl.isNullOrEmpty()) {
                    val trackUrl =
                        if (
                            deliveryUrl.startsWith("http://") || deliveryUrl.startsWith("https://")
                        ) {
                            if (
                                apiBaseUrl.isNotEmpty() &&
                                    !apiBaseUrl.equals(castBaseUrl, ignoreCase = true) &&
                                    deliveryUrl.startsWith(apiBaseUrl, ignoreCase = true)
                            ) {
                                castBaseUrl + deliveryUrl.substring(apiBaseUrl.length)
                            } else {
                                deliveryUrl
                            }
                        } else {
                            val path =
                                if (deliveryUrl.startsWith("/")) deliveryUrl else "/$deliveryUrl"
                            "$castBaseUrl$path"
                        }

                    val builder =
                        MediaTrack.Builder(trackId.toLong(), MediaTrack.TYPE_TEXT)
                            .setContentId(trackUrl)
                            .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                            .setContentType("text/vtt")
                            .setLanguage(stream.language)
                            .setName(stream.title ?: stream.displayTitle ?: "Track ${stream.index}")

                    castTracks.add(builder.build())
                }

                val track =
                    Track(
                        id = trackId,
                        label = stream.title ?: stream.displayTitle,
                        language = stream.language,
                        codec = stream.codec,
                        selected =
                            if (subtitleStreamIndex != null) trackId == subtitleStreamIndex
                            else stream.isDefault,
                        supported = !deliveryUrl.isNullOrEmpty(),
                        isExternal = stream.isExternal,
                        isForced = stream.isForced,
                        isHearingImpaired = stream.isHearingImpaired,
                    )

                subtitles.add(track)
                Timber.d("Subtitle track: $stream")
            }
            // Audio
            else if (stream.type == MediaStreamType.AUDIO) {
                if (audioStreamIndex == null && stream.isDefault) {
                    audioStreamIndex = stream.index
                }

                val track =
                    Track(
                        id = stream.index,
                        label = stream.title ?: stream.displayTitle,
                        language = stream.language,
                        codec = stream.codec,
                        selected = audioStreamIndex != null && stream.index == audioStreamIndex,
                        supported = true,
                        isExternal = stream.isExternal,
                        isForced = stream.isForced,
                        isHearingImpaired = stream.isHearingImpaired,
                        channelLayout = stream.channelLayout,
                    )

                audio.add(track)
                Timber.d("Audio track: $stream")
            }
        }

        if (audioStreamIndex == null && audio.isNotEmpty()) {
            audioStreamIndex = audio.first().id
            audio[0] = audio[0].copy(selected = true)
        }

        return Triple(castTracks, subtitles, audio)
    }

    override fun playItem(itemId: Uuid, itemKind: String, startFromBeginning: Boolean) {
        stopReporting()

        audioStreamIndex = null
        subtitleStreamIndex = null
        isSessionRestored = true
        isReporting = false
        itemCache.clear()
        itemDuration.clear()

        playJob?.cancel()
        playJob = scope.launch {
            val initialItem =
                playlistManager.getInitialItem(
                    itemId = itemId,
                    itemKind = FindroidItemKind.fromName(itemKind),
                    mediaSourceIndex = null,
                    startFromBeginning = startFromBeginning,
                )

            if (initialItem != null) {
                val client = remoteMediaClient ?: return@launch
                val result = buildMediaInfo(initialItem) ?: return@launch

                val castItem =
                    CastMediaItem(
                        item = initialItem,
                        playbackInfo = result.playbackInfo,
                        subtitleTracks = result.subtitleTracks,
                        audioTracks = result.audioTracks,
                        videoWidth = result.videoWidth,
                        videoHeight = result.videoHeight,
                    )

                val startPositionMs = initialItem.playbackPosition.coerceAtLeast(0L)
                val loadRequest =
                    MediaLoadRequestData.Builder()
                        .setMediaInfo(result.mediaInfo)
                        .setAutoplay(true)
                        .setCurrentTime(startPositionMs)
                        .build()

                val initialDuration = itemDuration[initialItem.itemId] ?: 0L
                _playerState.update {
                    it.copy(
                        currentPosition = startPositionMs,
                        duration = initialDuration,
                        status = CastPlaybackStatus.BUFFERING,
                    )
                }

                itemCache[initialItem.itemId] = castItem
                _currentItem.value = castItem
                updatePlaybackInfoData(castItem)

                client.load(loadRequest).setResultCallback { callbackResult ->
                    if (callbackResult.status.isSuccess) {
                        subtitleStreamIndex?.let { subId ->
                            client.setActiveMediaTracks(longArrayOf(subId.toLong()))
                        }
                    } else {
                        Timber.e("Error loading media: ${callbackResult.status.statusMessage}")
                        _currentItem.value = null
                    }
                }
            }
        }
    }

    private fun manageQueue(itemId: Uuid) {
        queueJob?.cancel()
        queueJob = scope.launch {
            val status = remoteMediaClient?.mediaStatus ?: return@launch
            val queueItems = status.queueItems

            playlistManager.setCurrentMediaItemIndex(itemId)

            val nextItem = playlistManager.getNextPlayerItem()
            val prevItem = playlistManager.getPreviousPlayerItem()

            val queuedItemIds =
                queueItems
                    .mapNotNull {
                        it.media?.customData?.optString("itemId")?.takeIf { id -> id.isNotEmpty() }
                    }
                    .toSet()

            nextItem?.let { next ->
                if (next.itemId.toString() !in queuedItemIds) {
                    queueNextItem(next)
                } else {
                    Timber.d("Item ${next.name} already in Cast queue.")
                }
            }

            prevItem?.let { prev ->
                if (prev.itemId.toString() !in queuedItemIds) {
                    queuePreviousItem(prev)
                } else {
                    Timber.d("Item ${prev.name} already in Cast queue.")
                }
            }

            _playerState.update {
                it.copy(
                    hasNextItem = nextItem != null,
                    hasPreviousItem = prevItem != null,
                )
            }
        }
    }

    private suspend fun queueNextItem(item: PlayerItem) {
        val result = buildMediaInfo(item) ?: return
        itemCache[item.itemId] =
            CastMediaItem(
                item = item,
                playbackInfo = result.playbackInfo,
                subtitleTracks = result.subtitleTracks,
                audioTracks = result.audioTracks,
                videoWidth = result.videoWidth,
                videoHeight = result.videoHeight,
            )

        queueMutex.withLock {
            val client = remoteMediaClient ?: return@withLock
            val status = client.mediaStatus ?: return@withLock

            val queueItem =
                MediaQueueItem.Builder(result.mediaInfo)
                    .setAutoplay(true)
                    .setPreloadTime(20.0)
                    .build()

            val currentItemId = status.currentItemId
            val queueItems = status.queueItems
            val currentIndex = queueItems.indexOfFirst { it.itemId == currentItemId }

            val nextItemId =
                if (currentIndex != -1 && currentIndex < queueItems.size - 1) {
                    queueItems[currentIndex + 1].itemId
                } else {
                    MediaQueueItem.INVALID_ITEM_ID
                }

            try {
                client.queueInsertItems(arrayOf(queueItem), nextItemId, null)
            } catch (e: Exception) {
                Timber.e(e, "Failed to insert next queue item")
            }
        }
    }

    private suspend fun queuePreviousItem(item: PlayerItem) {
        val result = buildMediaInfo(item) ?: return
        itemCache[item.itemId] =
            CastMediaItem(
                item = item,
                playbackInfo = result.playbackInfo,
                subtitleTracks = result.subtitleTracks,
                audioTracks = result.audioTracks,
                videoWidth = result.videoWidth,
                videoHeight = result.videoHeight,
            )

        queueMutex.withLock {
            val client = remoteMediaClient ?: return@withLock
            val status = client.mediaStatus ?: return@withLock

            val queueItem =
                MediaQueueItem.Builder(result.mediaInfo)
                    .setAutoplay(true)
                    .setPreloadTime(20.0)
                    .build()

            val currentItemId = status.currentItemId

            try {
                client.queueInsertItems(arrayOf(queueItem), currentItemId, null)
            } catch (e: Exception) {
                Timber.e(e, "Failed to insert previous queue item")
            }
        }
    }

    override fun play() {
        try {
            remoteMediaClient?.play()
        } catch (e: Exception) {
            Timber.e(e, "Failed to play")
        }
    }

    override fun pause() {
        try {
            remoteMediaClient?.pause()
        } catch (e: Exception) {
            Timber.e(e, "Failed to pause")
        }
    }

    override fun seekTo(position: Long) {
        val safePosition = position.coerceAtLeast(0L)
        _playerState.update { it.copy(currentPosition = safePosition) }
        try {
            val options =
                MediaSeekOptions.Builder()
                    .setPosition(safePosition)
                    .setResumeState(MediaSeekOptions.RESUME_STATE_UNCHANGED)
                    .build()
            remoteMediaClient?.seek(options)
        } catch (e: Exception) {
            Timber.e(e, "Failed to seek to $safePosition")
        }
    }

    override fun seekToNext() {
        try {
            remoteMediaClient?.queueNext(null)
        } catch (e: Exception) {
            Timber.e(e, "Failed to seek to next item")
        }
    }

    override fun seekToPrevious() {
        try {
            remoteMediaClient?.queuePrev(null)
        } catch (e: Exception) {
            Timber.e(e, "Failed to seek to previous item")
        }
    }

    override fun setVolume(volume: Float) {
        try {
            castSession?.volume = volume.toDouble().coerceIn(0.0, 1.0)
        } catch (e: Exception) {
            Timber.e(e, "Failed to set volume on CastSession")
        }
    }

    override fun setSubtitleTrack(track: Track?) {
        val client = remoteMediaClient ?: return
        val activeIds = client.mediaStatus?.activeTrackIds?.toMutableList() ?: mutableListOf()

        activeIds.remove(subtitleStreamIndex?.toLong())

        if (track != null) activeIds.add(track.id.toLong())
        subtitleStreamIndex = track?.id

        _currentItem.update { item ->
            val subtitleTracks =
                item?.subtitleTracks?.map { it.copy(selected = track != null && it.id == track.id) }
                    ?: emptyList()

            item?.copy(subtitleTracks = subtitleTracks)
        }

        val targetIds = activeIds.distinct().toLongArray()
        client.setActiveMediaTracks(targetIds).setResultCallback { result ->
            if (result.status.isSuccess) {
                val activeTrackIds = client.mediaStatus?.activeTrackIds?.toList() ?: emptyList()

                _currentItem.update { item ->
                    val subtitleTracks =
                        item?.subtitleTracks?.map {
                            it.copy(selected = activeTrackIds.contains(it.id.toLong()))
                        } ?: emptyList()

                    item?.copy(subtitleTracks = subtitleTracks)
                }

                Timber.d("Selected subtitle track: $track")
            } else {
                Timber.e("Failed to set subtitle track: ${result.status.statusMessage}")
            }
        }
    }

    override fun setAudioTrack(track: Track?, itemId: Uuid?) {
        if (itemId == null || track == null) return
        if (audioStreamIndex == track.id) return
        audioStreamIndex = track.id

        // Update to avoid UI glitches
        _currentItem.update { item ->
            val audioTracks =
                item?.audioTracks?.map { it.copy(selected = it.id == track.id) } ?: emptyList()

            item?.copy(audioTracks = audioTracks)
        }

        reloadCurrentStream(itemId, "Selected audio track: $track")
    }

    override fun setVideoQuality(option: VideoQualityOption) {
        if (_selectedQuality.value == option) return
        _selectedQuality.value = option
        if (appPreferences.getValue(appPreferences.playerRememberQuality)) {
            appPreferences.setValue(appPreferences.playerDefaultQuality, option.toPreferenceKey())
        }
        val activeItemId = _currentItem.value?.item?.itemId ?: return
        reloadCurrentStream(activeItemId, "Selected Cast video quality: ${option.label}")
    }

    override fun refreshAutoQuality() {
        measuredSpeedBps = null
        val activeItemId = _currentItem.value?.item?.itemId
        if (activeItemId != null && _selectedQuality.value.isAuto) {
            reloadCurrentStream(activeItemId, "Refreshed Cast Auto quality")
        }
    }

    private fun reloadCurrentStream(itemId: Uuid, logMessage: String) {
        audioTrackJob?.cancel()
        audioTrackJob = scope.launch {
            val client = remoteMediaClient ?: return@launch
            val cachedMedia =
                itemCache[itemId]
                    ?: _currentItem.value?.takeIf { it.item.itemId == itemId }
                    ?: return@launch
            val currentPositionMs = client.approximateStreamPosition.coerceAtLeast(0L)
            val oldPlaySessionId = cachedMedia.playbackInfo?.playSessionId
            val oldMediaSourceId = cachedMedia.playbackInfo?.mediaSources?.firstOrNull()?.id

            val result = buildMediaInfo(cachedMedia.item) ?: return@launch
            val newPlaySessionId = result.playbackInfo.playSessionId

            val loadRequest =
                MediaLoadRequestData.Builder()
                    .setMediaInfo(result.mediaInfo)
                    .setCurrentTime(currentPositionMs)
                    .setAutoplay(true)
                    .build()

            client.load(loadRequest).setResultCallback { callbackResult ->
                if (callbackResult.status.isSuccess) {
                    if (oldPlaySessionId != null && oldPlaySessionId != newPlaySessionId) {
                        scope.launch {
                            playbackManager.stopStreamSession(
                                itemId = itemId,
                                positionMs = currentPositionMs,
                                mediaSourceId = oldMediaSourceId,
                                playSessionId = oldPlaySessionId,
                            )
                        }
                    }

                    itemCache.clear()

                    val updatedMedia =
                        cachedMedia.copy(
                            playbackInfo = result.playbackInfo,
                            audioTracks = result.audioTracks,
                            subtitleTracks = result.subtitleTracks,
                            videoWidth = result.videoWidth,
                            videoHeight = result.videoHeight,
                        )

                    itemCache[itemId] = updatedMedia
                    _currentItem.value = updatedMedia
                    updatePlaybackInfoData(updatedMedia)

                    subtitleStreamIndex?.let { subId ->
                        client.setActiveMediaTracks(longArrayOf(subId.toLong()))
                    }

                    Timber.d(logMessage)
                } else {
                    Timber.e("Failed to reload Cast stream: ${callbackResult.status.statusMessage}")
                }
            }
        }
    }

    private fun updatePlaybackInfoData(castItem: CastMediaItem) {
        val mediaSource = castItem.playbackInfo?.mediaSources?.firstOrNull()
        val quality = _selectedQuality.value
        val enableDirectPlay = (quality.isOriginal || quality.isAuto) && audioStreamIndex == null
        val method =
            PlayMethodHelper.determinePlayMethod(
                supportsDirectPlay = mediaSource?.supportsDirectPlay == true,
                enableDirectPlay = enableDirectPlay,
                transcodingUrl = mediaSource?.transcodingUrl,
            )
        val backendName =
            if (sessionManager.connectedDevice.value?.supportsH265 == true) {
                "Chromecast (HEVC)"
            } else {
                "Chromecast"
            }
        _playbackInfoData.value =
            CastPlaybackInfoMapper.fromMediaSource(
                context = context,
                playerBackend = backendName,
                playMethod = method,
                mediaSource = mediaSource,
                selectedAudioStreamIndex = audioStreamIndex,
            )
    }

    override fun stop() {
        try {
            remoteMediaClient?.stop()
        } catch (e: Exception) {
            Timber.e(e, "Failed to stop remote media client")
        } finally {
            clearSession()
        }
    }
}

/**
 * Derives a per-request [DeviceProfile] copy from an immutable base hardware profile, clamping
 * streaming/static bitrates and video resolution constraints to the requested quality without
 * exceeding hardware limits or mutating the shared profile singleton.
 */
internal fun DeviceProfile.withQualityConstraints(
    maxStreamingBitrate: Int,
    maxStaticBitrate: Int,
    maxWidth: Int?,
    maxHeight: Int?,
): DeviceProfile {
    val effectiveStreaming =
        this.maxStreamingBitrate?.let { minOf(it, maxStreamingBitrate) } ?: maxStreamingBitrate
    val effectiveStatic =
        this.maxStaticBitrate?.let { minOf(it, maxStaticBitrate) } ?: maxStaticBitrate
    val targetWidth = maxWidth?.takeIf { it > 0 }
    val targetHeight = maxHeight?.takeIf { it > 0 }

    val updatedCodecProfiles =
        if (targetWidth == null && targetHeight == null) {
            this.codecProfiles
        } else {
            this.codecProfiles.map { codecProfile ->
                if (codecProfile.type != CodecType.VIDEO) {
                    codecProfile
                } else {
                    var hasWidthCondition = false
                    var hasHeightCondition = false
                    val updatedConditions =
                        codecProfile.conditions
                            .map { condition ->
                                when (condition.property) {
                                    ProfileConditionValue.WIDTH -> {
                                        hasWidthCondition = true
                                        val existing = condition.value?.toIntOrNull()
                                        val clamped =
                                            if (targetWidth != null && existing != null) {
                                                minOf(existing, targetWidth)
                                            } else {
                                                targetWidth ?: existing
                                            }
                                        if (
                                            clamped != null && clamped.toString() != condition.value
                                        ) {
                                            condition.copy(value = clamped.toString())
                                        } else {
                                            condition
                                        }
                                    }
                                    ProfileConditionValue.HEIGHT -> {
                                        hasHeightCondition = true
                                        val existing = condition.value?.toIntOrNull()
                                        val clamped =
                                            if (targetHeight != null && existing != null) {
                                                minOf(existing, targetHeight)
                                            } else {
                                                targetHeight ?: existing
                                            }
                                        if (
                                            clamped != null && clamped.toString() != condition.value
                                        ) {
                                            condition.copy(value = clamped.toString())
                                        } else {
                                            condition
                                        }
                                    }
                                    else -> condition
                                }
                            }
                            .toMutableList()

                    if (!hasWidthCondition && targetWidth != null) {
                        updatedConditions.add(
                            ProfileCondition(
                                condition = ProfileConditionType.LESS_THAN_EQUAL,
                                property = ProfileConditionValue.WIDTH,
                                value = targetWidth.toString(),
                                isRequired = false,
                            ),
                        )
                    }
                    if (!hasHeightCondition && targetHeight != null) {
                        updatedConditions.add(
                            ProfileCondition(
                                condition = ProfileConditionType.LESS_THAN_EQUAL,
                                property = ProfileConditionValue.HEIGHT,
                                value = targetHeight.toString(),
                                isRequired = false,
                            ),
                        )
                    }

                    if (updatedConditions == codecProfile.conditions) {
                        codecProfile
                    } else {
                        codecProfile.copy(conditions = updatedConditions)
                    }
                }
            }
        }

    val bitratesUnchanged =
        this.maxStreamingBitrate == effectiveStreaming && this.maxStaticBitrate == effectiveStatic
    val codecsUnchanged = updatedCodecProfiles == this.codecProfiles

    if (bitratesUnchanged && codecsUnchanged) {
        return this
    }

    return copy(
        maxStreamingBitrate = effectiveStreaming,
        maxStaticBitrate = effectiveStatic,
        codecProfiles = updatedCodecProfiles,
    )
}

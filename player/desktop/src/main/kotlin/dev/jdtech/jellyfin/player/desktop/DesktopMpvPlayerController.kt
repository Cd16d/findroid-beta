package dev.jdtech.jellyfin.player.desktop

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import dev.jdtech.jellyfin.platform.LogSanitizer
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.DialogueBoostFilter
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.controller.PlayerStatsInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Pure JVM snapshot of a rendered BGRA software frame emitted by `libmpv`'s Render API so Compose
 * Desktop can paint video purely inside Compose without heavyweight AWT/Swing airspace issues.
 */
data class VideoFrameBuffer(
    val width: Int,
    val height: Int,
    val bgraBytes: ByteArray,
    val frameId: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VideoFrameBuffer) return false
        return frameId == other.frameId && width == other.width && height == other.height
    }

    override fun hashCode(): Int {
        var result = frameId.hashCode()
        result = 31 * result + width
        result = 31 * result + height
        return result
    }
}

/**
 * Pure Kotlin/JNA `libmpv` implementation of [PlayerController] for Windows and Linux desktop.
 *
 * Uses the `libmpv` Render API (`"sw"` + `"bgra"`) so video frames are published as [videoFrame]
 * snapshots and rendered inside pure Compose `Canvas`, enabling translucent overlays, animated
 * shrinking-video + sliding side panels, and seamless Picture-in-Picture window transitions.
 */
class DesktopMpvPlayerController(
    private val repository: JellyfinRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val libraryLoader: () -> Result<MpvNativeLibrary> = { MpvNativeLoader.load() },
    private val mpvConfigDir: File? = null,
    private val systemVolumeController: SystemVolumeController =
        SystemVolumeController.createDefault(),
) : PlayerController {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    val isSystemVolumeSynced: Boolean
        get() = systemVolumeController.isSupported

    val maxVolumePercent: Int
        get() = if (isSystemVolumeSynced) 100 else 150

    private val _videoFrame = MutableStateFlow<VideoFrameBuffer?>(null)
    val videoFrame: StateFlow<VideoFrameBuffer?> = _videoFrame.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }
    private val mpvLifecycleLock = Any()
    private val renderLock = Any()
    private val framePending = AtomicBoolean(false)
    private val frameSemaphore = Semaphore(0)
    private val timerResolution = WindowsTimerResolution()
    @Volatile private var renderRunning: Boolean = false
    @Volatile private var renderThread: Thread? = null

    @Volatile private var released: Boolean = false
    @Volatile
    internal var desiredHwdec: String = DEFAULT_HWDEC
        private set

    @Volatile private var preferredAudioLang: String? = null
    @Volatile private var preferredSubtitleLang: String? = null

    @Volatile private var mpvLib: MpvNativeLibrary? = null
    @Volatile private var mpvHandle: Pointer? = null
    @Volatile private var renderCtx: Pointer? = null
    @Volatile private var renderApiTypeMem: Memory? = null
    @Volatile private var viewportWidth: Int = DEFAULT_RENDER_WIDTH
    @Volatile private var viewportHeight: Int = DEFAULT_RENDER_HEIGHT
    @Volatile private var videoSourceWidth: Int = 0
    @Volatile private var videoSourceHeight: Int = 0
    @Volatile private var targetWidth: Int = DEFAULT_RENDER_WIDTH
    @Volatile private var targetHeight: Int = DEFAULT_RENDER_HEIGHT
    @Volatile private var lastVideoGamma: String? = null
    @Volatile private var lastVideoPrimaries: String? = null
    @Volatile private var lastTimePosEmitMs: Long = 0L
    @Volatile private var lastTimePosMs: Long = -1L
    @Volatile private var lastCacheTimeEmitMs: Long = 0L
    @Volatile private var lastCacheDurationEmitMs: Long = 0L
    @Volatile private var lastFpsEmitMs: Long = 0L
    @Volatile private var lastVideoBitrateEmitMs: Long = 0L
    @Volatile private var lastAudioBitrateEmitMs: Long = 0L
    @Volatile private var eventLoopDone: CountDownLatch? = null
    @Volatile private var eventLoopThread: Thread? = null

    // Retained as a strong field reference so the GC never collects the native callback.
    private val renderUpdateCallback =
        object : MpvNativeLibrary.MpvRenderUpdateCallback {
            override fun invoke(ctx: Pointer?) {
                signalRenderFrame()
            }
        }

    private var loadJob: Job? = null
    private var progressReportJob: Job? = null
    private var systemVolumeSyncJob: Job? = null
    private var systemVolumeWriteJob: Job? = null
    private val pendingSystemVolume = Channel<Int>(Channel.CONFLATED)
    @Volatile private var lastLocalVolumeWriteMs: Long = 0L
    @Volatile private var lastReportedItemId: String? = null

    /** Refreshes the player volume state immediately from the OS master output volume. */
    fun refreshSystemVolume() {
        if (!isSystemVolumeSynced || released) return
        ensureSystemVolumeSyncStarted()
        scope.launch(Dispatchers.IO) {
            if (System.currentTimeMillis() - lastLocalVolumeWriteMs < SYSTEM_VOLUME_ECHO_GUARD_MS) {
                return@launch
            }
            val snapshot = systemVolumeController.read() ?: return@launch
            if (System.currentTimeMillis() - lastLocalVolumeWriteMs < SYSTEM_VOLUME_ECHO_GUARD_MS) {
                return@launch
            }
            applySystemVolumeSnapshot(snapshot)
        }
    }

    private fun ensureSystemVolumeSyncStarted() {
        if (!isSystemVolumeSynced || released) return
        synchronized(mpvLifecycleLock) {
            if (systemVolumeSyncJob == null) {
                startSystemVolumeSync()
            }
        }
    }

    private fun startSystemVolumeSync() {
        systemVolumeWriteJob?.cancel()
        systemVolumeWriteJob =
            scope.launch(Dispatchers.IO) {
                for (targetPercent in pendingSystemVolume) {
                    if (!isActive || released) break
                    systemVolumeController.setVolume(targetPercent)
                }
            }

        systemVolumeSyncJob?.cancel()
        systemVolumeSyncJob =
            scope.launch(Dispatchers.IO) {
                while (isActive && !released) {
                    if (
                        System.currentTimeMillis() - lastLocalVolumeWriteMs >=
                            SYSTEM_VOLUME_ECHO_GUARD_MS
                    ) {
                        systemVolumeController.read()?.let { snapshot ->
                            if (
                                System.currentTimeMillis() - lastLocalVolumeWriteMs >=
                                    SYSTEM_VOLUME_ECHO_GUARD_MS
                            ) {
                                applySystemVolumeSnapshot(snapshot)
                            }
                        }
                    }
                    val intervalMs =
                        if (_state.value.hasActiveMedia) SYSTEM_VOLUME_POLL_ACTIVE_MS
                        else SYSTEM_VOLUME_POLL_IDLE_MS
                    delay(intervalMs)
                }
            }
    }

    private fun applySystemVolumeSnapshot(snapshot: SystemVolumeSnapshot) {
        val current = _state.value
        if (current.volume != snapshot.volumePercent || current.isMuted != snapshot.isMuted) {
            _state.update {
                if (it.volume == snapshot.volumePercent && it.isMuted == snapshot.isMuted) {
                    it
                } else {
                    it.copy(volume = snapshot.volumePercent, isMuted = snapshot.isMuted)
                }
            }
        }
    }

    /**
     * Updates the viewport pixel bounds used to compute the native video aspect-ratio software
     * render buffer dimensions, capped at `1920x1080` and source resolution.
     */
    fun setViewportSize(widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) return
        viewportWidth = widthPx
        viewportHeight = heightPx
        updateTargetRenderSize()
    }

    private fun signalRenderFrame() {
        if (framePending.compareAndSet(false, true)) {
            frameSemaphore.release()
        }
    }

    private fun updateTargetRenderSize() {
        val (w, h) =
            computeRenderDimensions(
                viewportW = viewportWidth,
                viewportH = viewportHeight,
                sourceW = videoSourceWidth,
                sourceH = videoSourceHeight,
            )
        if (w != targetWidth || h != targetHeight) {
            targetWidth = w
            targetHeight = h
            signalRenderFrame()
        }
    }

    /** Updates `libmpv`'s `hwdec` mode dynamically (e.g. `auto-copy`, `auto-safe`, `no`). */
    fun setHwdec(mode: String) {
        val sanitized = mode.trim().ifEmpty { DEFAULT_HWDEC }
        desiredHwdec = sanitized
        Logger.i(TAG, "Setting mpv hwdec mode to '$sanitized'")
        withMpv { lib, handle -> setStringProperty(lib, handle, "hwdec", sanitized) }
    }

    /** Updates `libmpv` preferred audio/subtitle languages (`alang` / `slang`). */
    fun setPreferredLanguages(audioLang: String?, subtitleLang: String?) {
        preferredAudioLang = audioLang?.trim()?.takeIf { it.isNotEmpty() }
        preferredSubtitleLang = subtitleLang?.trim()?.takeIf { it.isNotEmpty() }
        Logger.d(
            TAG,
            "Updated preferred languages (alang=${preferredAudioLang ?: "default"}, slang=${preferredSubtitleLang ?: "default"})",
        )
        withMpv { lib, handle ->
            setStringProperty(lib, handle, "alang", preferredAudioLang.orEmpty())
            setStringProperty(lib, handle, "slang", preferredSubtitleLang.orEmpty())
        }
    }

    private fun ensureInitialized(): Boolean =
        synchronized(mpvLifecycleLock) {
            if (released) return false
            if (mpvHandle != null && mpvLib != null && renderCtx != null) return true

            val lib =
                libraryLoader().getOrElse { err ->
                    Logger.e(TAG, "libmpv initialization failed", err)
                    _state.update {
                        it.copy(
                            status = PlaybackStatus.ERROR,
                            errorMessage = err.message ?: "libmpv is not available",
                        )
                    }
                    return false
                }

            val handle =
                lib.mpv_create()
                    ?: run {
                        Logger.e(TAG, "mpv_create() returned null")
                        _state.update {
                            it.copy(
                                status = PlaybackStatus.ERROR,
                                errorMessage = "mpv_create() returned null",
                            )
                        }
                        return false
                    }

            for ((key, value) in DEFAULT_OPTIONS) {
                val rc = lib.mpv_set_option_string(handle, key, value)
                if (rc < 0) {
                    Logger.w(
                        TAG,
                        "mpv_set_option_string($key=$value) failed: ${lib.mpv_error_string(rc) ?: rc}",
                    )
                }
            }
            val hwdecRc = lib.mpv_set_option_string(handle, "hwdec", desiredHwdec)
            if (hwdecRc < 0) {
                Logger.w(
                    TAG,
                    "mpv_set_option_string(hwdec=$desiredHwdec) failed: ${lib.mpv_error_string(hwdecRc) ?: hwdecRc}",
                )
            }
            preferredAudioLang?.let { lang ->
                lib.mpv_set_option_string(handle, "alang", lang)
            }
            preferredSubtitleLang?.let { lang ->
                lib.mpv_set_option_string(handle, "slang", lang)
            }
            val configOpts = resolveMpvConfigOptions(mpvConfigDir)
            if (configOpts.isNotEmpty()) {
                for ((key, value) in configOpts) {
                    val rc = lib.mpv_set_option_string(handle, key, value)
                    if (rc < 0) {
                        Logger.w(
                            TAG,
                            "mpv_set_option_string($key=$value) failed: ${lib.mpv_error_string(rc) ?: rc}",
                        )
                    }
                }
                Logger.i(TAG, "Loaded user mpv config directory: ${mpvConfigDir?.absolutePath}")
            }

            val initCode = lib.mpv_initialize(handle)
            if (initCode < 0) {
                val errStr = lib.mpv_error_string(initCode) ?: "error $initCode"
                Logger.e(TAG, "mpv_initialize failed: $errStr")
                lib.mpv_terminate_destroy(handle)
                _state.update {
                    it.copy(
                        status = PlaybackStatus.ERROR,
                        errorMessage = "mpv_initialize failed: $errStr",
                    )
                }
                return false
            }

            val isDebug = isDebugLoggingEnabled()
            val minLogLevel = if (isDebug) "info" else "warn"
            runCatching {
                val logRc = lib.mpv_request_log_messages(handle, minLogLevel)
                if (logRc < 0) {
                    Logger.w(
                        TAG,
                        "mpv_request_log_messages($minLogLevel) failed: ${lib.mpv_error_string(logRc) ?: logRc}",
                    )
                } else {
                    Logger.d(TAG, "Subscribed to libmpv log messages (minLevel=$minLogLevel)")
                }
            }
                .onFailure {
                    Logger.w(TAG, "Unable to subscribe to libmpv log messages", it)
                }

            val apiTypeMem = Memory(3L).apply { setString(0, "sw") }
            @Suppress("UNCHECKED_CAST")
            val createParams =
                MpvNativeLibrary.MpvRenderParam().toArray(2)
                    as Array<MpvNativeLibrary.MpvRenderParam>
            createParams[0].type = MpvNativeLibrary.MPV_RENDER_PARAM_API_TYPE
            createParams[0].data = apiTypeMem
            createParams[0].write()
            createParams[1].type = MpvNativeLibrary.MPV_RENDER_PARAM_INVALID
            createParams[1].data = null
            createParams[1].write()

            val ctxRef = PointerByReference()
            val renderInitCode =
                lib.mpv_render_context_create(ctxRef, handle, createParams[0].pointer)
            val ctx = ctxRef.value
            if (renderInitCode < 0 || ctx == null) {
                val errStr = lib.mpv_error_string(renderInitCode) ?: "error $renderInitCode"
                Logger.e(TAG, "mpv_render_context_create failed: $errStr")
                lib.mpv_terminate_destroy(handle)
                _state.update {
                    it.copy(
                        status = PlaybackStatus.ERROR,
                        errorMessage = "mpv_render_context_create failed: $errStr",
                    )
                }
                return false
            }
            Logger.i(
                TAG,
                "Initialized libmpv and software render context (hwdec=$desiredHwdec, debug=$isDebug)",
            )

            lib.mpv_render_context_set_update_callback(ctx, renderUpdateCallback, null)

            lib.mpv_observe_property(handle, 1L, "time-pos", MpvNativeLibrary.MPV_FORMAT_DOUBLE)
            lib.mpv_observe_property(handle, 2L, "duration", MpvNativeLibrary.MPV_FORMAT_DOUBLE)
            lib.mpv_observe_property(handle, 3L, "pause", MpvNativeLibrary.MPV_FORMAT_FLAG)
            lib.mpv_observe_property(handle, 4L, "core-idle", MpvNativeLibrary.MPV_FORMAT_FLAG)
            lib.mpv_observe_property(
                handle,
                5L,
                "paused-for-cache",
                MpvNativeLibrary.MPV_FORMAT_FLAG,
            )
            if (!isSystemVolumeSynced) {
                lib.mpv_observe_property(handle, 6L, "volume", MpvNativeLibrary.MPV_FORMAT_DOUBLE)
                lib.mpv_observe_property(handle, 7L, "mute", MpvNativeLibrary.MPV_FORMAT_FLAG)
            }
            lib.mpv_observe_property(handle, 8L, "track-list", MpvNativeLibrary.MPV_FORMAT_STRING)
            lib.mpv_observe_property(
                handle,
                9L,
                "hwdec-current",
                MpvNativeLibrary.MPV_FORMAT_STRING,
            )
            lib.mpv_observe_property(
                handle,
                10L,
                "demuxer-cache-time",
                MpvNativeLibrary.MPV_FORMAT_DOUBLE,
            )
            lib.mpv_observe_property(handle, 11L, "video-codec", MpvNativeLibrary.MPV_FORMAT_STRING)
            lib.mpv_observe_property(handle, 12L, "audio-codec", MpvNativeLibrary.MPV_FORMAT_STRING)
            lib.mpv_observe_property(handle, 13L, "file-format", MpvNativeLibrary.MPV_FORMAT_STRING)
            lib.mpv_observe_property(handle, 14L, "width", MpvNativeLibrary.MPV_FORMAT_INT64)
            lib.mpv_observe_property(handle, 15L, "height", MpvNativeLibrary.MPV_FORMAT_INT64)
            lib.mpv_observe_property(
                handle,
                16L,
                "estimated-vf-fps",
                MpvNativeLibrary.MPV_FORMAT_DOUBLE,
            )
            lib.mpv_observe_property(
                handle,
                17L,
                "frame-drop-count",
                MpvNativeLibrary.MPV_FORMAT_INT64,
            )
            lib.mpv_observe_property(
                handle,
                18L,
                "decoder-frame-drop-count",
                MpvNativeLibrary.MPV_FORMAT_INT64,
            )
            lib.mpv_observe_property(handle, 19L, "current-ao", MpvNativeLibrary.MPV_FORMAT_STRING)
            lib.mpv_observe_property(
                handle,
                20L,
                "video-bitrate",
                MpvNativeLibrary.MPV_FORMAT_DOUBLE,
            )
            lib.mpv_observe_property(
                handle,
                21L,
                "audio-bitrate",
                MpvNativeLibrary.MPV_FORMAT_DOUBLE,
            )
            lib.mpv_observe_property(
                handle,
                22L,
                "demuxer-cache-duration",
                MpvNativeLibrary.MPV_FORMAT_DOUBLE,
            )
            lib.mpv_observe_property(
                handle,
                23L,
                "video-params/gamma",
                MpvNativeLibrary.MPV_FORMAT_STRING,
            )
            lib.mpv_observe_property(
                handle,
                24L,
                "video-params/primaries",
                MpvNativeLibrary.MPV_FORMAT_STRING,
            )
            lib.mpv_observe_property(
                handle,
                25L,
                "video-params/pixelformat",
                MpvNativeLibrary.MPV_FORMAT_STRING,
            )
            lib.mpv_observe_property(
                handle,
                26L,
                "audio-params/samplerate",
                MpvNativeLibrary.MPV_FORMAT_INT64,
            )
            lib.mpv_observe_property(
                handle,
                27L,
                "audio-params/channel-count",
                MpvNativeLibrary.MPV_FORMAT_INT64,
            )

            val doneLatch = CountDownLatch(1)
            renderApiTypeMem = apiTypeMem
            mpvLib = lib
            mpvHandle = handle
            renderCtx = ctx
            eventLoopDone = doneLatch
            startRenderLoop(lib, ctx)
            startEventLoop(lib, handle, doneLatch)
            startProgressReporter()
            return true
        }

    override fun load(request: MediaPlaybackRequest) {
        ensureSystemVolumeSyncStarted()
        videoSourceWidth = 0
        videoSourceHeight = 0
        lastVideoGamma = null
        lastVideoPrimaries = null
        _state.update { current ->
            val sameItem = current.currentRequest?.itemId == request.itemId
            val nextStats =
                if (sameItem) {
                    current.stats.copy(
                        backendName = "libmpv",
                        playMethod = request.playMethod,
                        videoOutput = current.stats.videoOutput ?: "libmpv-sw",
                    )
                } else {
                    PlayerStatsInfo(
                        backendName = "libmpv",
                        playMethod = request.playMethod,
                        videoOutput = "libmpv-sw",
                    )
                }
            current.copy(
                status = PlaybackStatus.LOADING,
                isBuffering = true,
                currentRequest = request,
                chapters = request.chapters,
                segments = request.segments,
                activeSegment = null,
                subtitleDelayMs = 0L,
                positionMs = request.startPositionMs,
                errorMessage = null,
                stats = nextStats,
            )
        }
        val sanitizedUrl = LogSanitizer.sanitizeUrl(request.streamUrl)
        Logger.i(
            TAG,
            "Loading playback item=${request.itemId} ('${request.title}', method=${request.playMethod}, startMs=${request.startPositionMs}, local=${request.isLocalFile}, url=$sanitizedUrl)",
        )

        // Initialize libmpv and dispatch loadfile off the caller thread so AWT/Compose stays
        // responsive during startup and quality switches.
        val previousLoad: Job?
        val currentJob: Job
        synchronized(mpvLifecycleLock) {
            if (released) return
            previousLoad = loadJob
            currentJob =
                scope.launch(Dispatchers.IO) {
                    val myJob = coroutineContext[Job]
                    if (!ensureInitialized()) return@launch
                    if (!isActive || released) return@launch

                    var commandSubmitted = false
                    withMpv { lib, handle ->
                        if (!isActive || released || loadJob !== myJob) return@withMpv
                        applyAspectRatio(lib, handle, _state.value.aspectRatioMode)
                        applyDialogueBoost(lib, handle, _state.value.dialogueBoostLevel)

                        val options = buildList {
                            if (request.startPositionMs > 0L) {
                                add("start=${request.startPositionMs / 1000.0}")
                            }
                            request.initialAudioStreamIndex?.let { add("aid=$it") }
                            request.initialSubtitleStreamIndex?.let { idx ->
                                add(if (idx < 0) "sid=no" else "sid=$idx")
                            }
                        }
                        val args =
                            if (options.isEmpty()) {
                                arrayOf<String?>("loadfile", request.streamUrl, "replace", null)
                            } else {
                                arrayOf<String?>(
                                    "loadfile",
                                    request.streamUrl,
                                    "replace",
                                    "-1",
                                    options.joinToString(","),
                                    null,
                                )
                            }
                        setFlagProperty(lib, handle, "pause", false)
                        val loadRc = lib.mpv_command_async(handle, 0L, args)
                        if (loadRc < 0) {
                            Logger.w(
                                TAG,
                                "mpv loadfile command failed: ${lib.mpv_error_string(loadRc) ?: loadRc}",
                            )
                        }
                        request.externalSubtitleUrls.forEach { (url, _) ->
                            val subRc =
                                lib.mpv_command_async(
                                    handle,
                                    0L,
                                    arrayOf<String?>("sub-add", url, "auto", null),
                                )
                            if (subRc < 0) {
                                Logger.w(
                                    TAG,
                                    "mpv sub-add failed for ${LogSanitizer.sanitizeUrl(url)}: ${lib.mpv_error_string(subRc) ?: subRc}",
                                )
                            }
                        }
                        lastReportedItemId = request.itemId.toString()
                        commandSubmitted = true
                    }
                    if (!commandSubmitted || !isActive || released) return@launch

                    runCatching {
                        repository.postPlaybackStart(
                            itemId = request.itemId,
                            positionTicks = request.startPositionMs * TICKS_PER_MS,
                            playMethod = request.playMethod,
                            mediaSourceId = request.mediaSourceId,
                            playSessionId = request.playSessionId,
                        )
                    }
                        .onFailure {
                            Logger.w(
                                TAG,
                                "Failed to post playback start for item=${request.itemId}",
                                it,
                            )
                        }
                }
            loadJob = currentJob
        }
        previousLoad?.cancel()
    }

    override fun play() {
        _state.update { it.copy(isPlaying = true) }
        withMpv { lib, handle -> setFlagProperty(lib, handle, "pause", false) }
    }

    override fun pause() {
        _state.update { it.copy(isPlaying = false) }
        withMpv { lib, handle -> setFlagProperty(lib, handle, "pause", true) }
    }

    override fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    override fun stop() {
        val activeLoad: Job?
        synchronized(mpvLifecycleLock) {
            activeLoad = loadJob
            loadJob = null
        }
        activeLoad?.cancel()
        videoSourceWidth = 0
        videoSourceHeight = 0
        lastVideoGamma = null
        lastVideoPrimaries = null

        val prev = _state.value
        val req = prev.currentRequest
        if (req != null) {
            Logger.i(TAG, "Stopping playback for item=${req.itemId} at posMs=${prev.positionMs}")
        }
        if (req != null && lastReportedItemId != null) {
            val pct =
                if (prev.durationMs > 0L) ((prev.positionMs * 100L) / prev.durationMs).toInt()
                else 0
            scope.launch {
                runCatching {
                    repository.postPlaybackStop(
                        itemId = req.itemId,
                        positionTicks = prev.positionMs * TICKS_PER_MS,
                        playedPercentage = pct.coerceIn(0, 100),
                        mediaSourceId = req.mediaSourceId,
                        playSessionId = req.playSessionId,
                    )
                }
                    .onFailure {
                        Logger.w(TAG, "Failed to post playback stop for item=${req.itemId}", it)
                    }
            }
            lastReportedItemId = null
        }
        withMpv { lib, handle ->
            runCatching { setFlagProperty(lib, handle, "pause", true) }
            val rc = lib.mpv_command_async(handle, 0L, arrayOf<String?>("stop", null))
            if (rc < 0) {
                Logger.w(TAG, "mpv stop command failed: ${lib.mpv_error_string(rc) ?: rc}")
            }
        }
        _videoFrame.value = null
        timerResolution.release()
        _state.update {
            PlayerState(
                volume = it.volume,
                isMuted = it.isMuted,
                aspectRatioMode = it.aspectRatioMode,
                dialogueBoostLevel = it.dialogueBoostLevel,
            )
        }
    }

    override fun seekTo(positionMs: Long) {
        val duration = _state.value.durationMs
        val clamped =
            if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        _state.update { it.copy(positionMs = clamped) }
        withMpv { lib, handle ->
            lib.mpv_command_async(
                handle,
                0L,
                arrayOf<String?>("seek", (clamped / 1000.0).toString(), "absolute", null),
            )
        }
    }

    override fun seekBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    /** Steps playback by a single frame forward or backward (automatically pauses in mpv). */
    fun stepFrame(forward: Boolean) {
        val cmd = if (forward) "frame-step" else "frame-back-step"
        withMpv { lib, handle -> lib.mpv_command_async(handle, 0L, arrayOf<String?>(cmd, null)) }
    }

    override fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _state.update { it.copy(speed = clamped) }
        withMpv { lib, handle -> setStringProperty(lib, handle, "speed", clamped.toString()) }
    }

    override fun setVolume(volumePercent: Int) {
        if (isSystemVolumeSynced) {
            val clamped = volumePercent.coerceIn(0, 100)
            val shouldUnmute = clamped > 0 && _state.value.isMuted
            lastLocalVolumeWriteMs = System.currentTimeMillis()
            _state.update {
                it.copy(volume = clamped, isMuted = if (shouldUnmute) false else it.isMuted)
            }
            pendingSystemVolume.trySend(clamped)
            if (shouldUnmute) {
                scope.launch(Dispatchers.IO) { systemVolumeController.setMuted(false) }
            }
            return
        }
        val clamped = volumePercent.coerceIn(0, 150)
        _state.update {
            it.copy(volume = clamped, isMuted = if (clamped == 0) true else it.isMuted)
        }
        withMpv { lib, handle -> setStringProperty(lib, handle, "volume", clamped.toString()) }
    }

    override fun setMuted(muted: Boolean) {
        if (isSystemVolumeSynced) {
            lastLocalVolumeWriteMs = System.currentTimeMillis()
            _state.update { it.copy(isMuted = muted) }
            scope.launch(Dispatchers.IO) { systemVolumeController.setMuted(muted) }
            return
        }
        _state.update { it.copy(isMuted = muted) }
        withMpv { lib, handle -> setFlagProperty(lib, handle, "mute", muted) }
    }

    override fun toggleMute() {
        setMuted(!_state.value.isMuted)
    }

    override fun selectAudioTrack(trackId: Int) {
        Logger.d(TAG, "Selecting audio track id=$trackId")
        _state.update { state ->
            state.copy(
                selectedAudioTrackId = trackId,
                audioTracks = state.audioTracks.map { it.copy(isSelected = it.id == trackId) },
            )
        }
        withMpv { lib, handle -> setStringProperty(lib, handle, "aid", trackId.toString()) }
    }

    override fun selectSubtitleTrack(trackId: Int?) {
        Logger.d(TAG, "Selecting subtitle track id=${trackId ?: "none"}")
        _state.update { state ->
            state.copy(
                selectedSubtitleTrackId = trackId,
                subtitleTracks =
                    state.subtitleTracks.map {
                        it.copy(isSelected = trackId != null && it.id == trackId)
                    },
            )
        }
        withMpv { lib, handle ->
            setStringProperty(
                lib,
                handle,
                "sid",
                if (trackId == null || trackId < 0) "no" else trackId.toString(),
            )
        }
    }

    override fun setAspectRatioMode(mode: AspectRatioMode) {
        _state.update { it.copy(aspectRatioMode = mode) }
        withMpv { lib, handle -> applyAspectRatio(lib, handle, mode) }
    }

    override fun cycleAspectRatioMode(): AspectRatioMode {
        val next =
            when (_state.value.aspectRatioMode) {
                AspectRatioMode.FIT -> AspectRatioMode.CROP
                AspectRatioMode.CROP -> AspectRatioMode.STRETCH
                AspectRatioMode.STRETCH -> AspectRatioMode.FIT
            }
        setAspectRatioMode(next)
        return next
    }

    override fun setDialogueBoostLevel(level: Int) {
        val clamped = level.coerceIn(0, 3)
        _state.update { it.copy(dialogueBoostLevel = clamped) }
        withMpv { lib, handle -> applyDialogueBoost(lib, handle, clamped) }
    }

    override fun setSubtitleDelay(delayMs: Long) {
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        Logger.d(TAG, "Setting subtitle delay to ${clamped}ms")
        _state.update { it.copy(subtitleDelayMs = clamped) }
        withMpv { lib, handle ->
            setStringProperty(lib, handle, "sub-delay", (clamped / 1000.0).toString())
        }
    }

    override fun addExternalSubtitle(path: String) {
        if (path.isBlank()) return
        Logger.i(TAG, "Adding external subtitle: ${LogSanitizer.sanitizeUrl(path)}")
        withMpv { lib, handle ->
            val rc =
                lib.mpv_command_async(handle, 0L, arrayOf<String?>("sub-add", path, "select", null))
            if (rc < 0) {
                Logger.w(
                    TAG,
                    "mpv sub-add failed for ${LogSanitizer.sanitizeUrl(path)}: ${lib.mpv_error_string(rc) ?: rc}",
                )
            }
        }
    }

    override fun skipActiveSegment() {
        val seg = _state.value.activeSegment ?: return
        seekTo(seg.endMs)
    }

    override fun setPipActive(active: Boolean) {
        _state.update { it.copy(isPipActive = active) }
    }

    override fun setFullscreen(fullscreen: Boolean) {
        _state.update { it.copy(isFullscreen = fullscreen) }
    }

    override fun release() {
        val ctx: Pointer?
        val handle: Pointer?
        val lib: MpvNativeLibrary?
        val activeLoad: Job?
        val activeRenderThread: Thread?
        val activeEventThread: Thread?
        val progressJob: Job?
        val eventDone: CountDownLatch?
        synchronized(mpvLifecycleLock) {
            if (released) return
            released = true
            renderRunning = false
            Logger.i(TAG, "Releasing DesktopMpvPlayerController")
            ctx = renderCtx
            handle = mpvHandle
            lib = mpvLib
            activeLoad = loadJob
            activeRenderThread = renderThread
            activeEventThread = eventLoopThread
            progressJob = progressReportJob
            eventDone = eventLoopDone
            renderCtx = null
            mpvHandle = null
            mpvLib = null
            loadJob = null
            renderThread = null
            eventLoopThread = null
            progressReportJob = null
            eventLoopDone = null
            framePending.set(false)
            frameSemaphore.release()
            activeRenderThread?.interrupt()
            if (handle != null && lib != null) {
                // Immediately silence and stop native audio output before waiting for threads.
                runCatching { setFlagProperty(lib, handle, "mute", true) }
                runCatching { setFlagProperty(lib, handle, "pause", true) }
                runCatching { lib.mpv_command_async(handle, 0L, arrayOf<String?>("stop", null)) }
                runCatching { lib.mpv_command_async(handle, 0L, arrayOf<String?>("quit", null)) }
                runCatching { lib.mpv_wakeup(handle) }
            }
        }
        timerResolution.release()
        activeLoad?.cancel()
        progressJob?.cancel()
        systemVolumeSyncJob?.cancel()
        systemVolumeWriteJob?.cancel()
        systemVolumeSyncJob = null
        systemVolumeWriteJob = null
        pendingSystemVolume.close()
        runCatching { systemVolumeController.close() }
        if (activeRenderThread != null && Thread.currentThread() !== activeRenderThread) {
            runCatching { activeRenderThread.join(EVENT_LOOP_SHUTDOWN_TIMEOUT_MS) }
        }
        val eventLoopExited =
            if (eventDone != null && Thread.currentThread() !== activeEventThread) {
                eventDone.await(EVENT_LOOP_SHUTDOWN_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } else {
                true
            }
        synchronized(renderLock) {
            renderApiTypeMem = null
            if (ctx != null && lib != null) {
                runCatching { lib.mpv_render_context_set_update_callback(ctx, null, null) }
                runCatching { lib.mpv_render_context_free(ctx) }
            }
        }
        if (handle != null && lib != null) {
            if (eventLoopExited) {
                runCatching { lib.mpv_terminate_destroy(handle) }
            } else {
                Logger.w(
                    TAG,
                    "Event loop did not exit within timeout; skipping mpv_terminate_destroy",
                )
            }
        }
        _videoFrame.value = null
    }

    private fun startRenderLoop(lib: MpvNativeLibrary, ctx: Pointer) {
        renderRunning = false
        renderThread?.interrupt()
        renderRunning = true
        framePending.set(false)
        frameSemaphore.drainPermits()
        val thread =
            Thread(
                {
                    var cachedW = 0
                    var cachedH = 0
                    var pixelMem: Memory? = null
                    var frameBuffers: Array<ByteArray>? = null
                    var writeBufferIndex = 0
                    var frameSeq = 0L
                    val formatMem = Memory(5L).apply { setString(0, "bgra") }
                    val sizeMem = Memory(8L)
                    val strideMem = Memory(Native.SIZE_T_SIZE.toLong())
                    @Suppress("UNCHECKED_CAST")
                    val renderParams =
                        MpvNativeLibrary.MpvRenderParam().toArray(5)
                            as Array<MpvNativeLibrary.MpvRenderParam>

                    while (renderRunning && !released && renderCtx === ctx) {
                        try {
                            frameSemaphore.acquire()
                        } catch (_: InterruptedException) {
                            break
                        }
                        framePending.set(false)
                        if (!renderRunning || released || renderCtx !== ctx) break
                        val flags =
                            synchronized(renderLock) {
                                if (released || renderCtx !== ctx) {
                                    0L
                                } else {
                                    lib.mpv_render_context_update(ctx)
                                }
                            }
                        val hasUpdate = (flags and MpvNativeLibrary.MPV_RENDER_UPDATE_FRAME) != 0L
                        val sizeChanged = cachedW != targetWidth || cachedH != targetHeight
                        val shouldRender = hasUpdate || (sizeChanged && _videoFrame.value != null)
                        if (!shouldRender) continue

                        val w = targetWidth
                        val h = targetHeight
                        val stride = w * 4L
                        val byteCount = stride * h
                        val byteCountInt = byteCount.toInt()
                        if (
                            pixelMem == null || frameBuffers == null || cachedW != w || cachedH != h
                        ) {
                            pixelMem = Memory(byteCount)
                            frameBuffers = Array(3) { ByteArray(byteCountInt) }
                            writeBufferIndex = 0
                            cachedW = w
                            cachedH = h
                            sizeMem.setInt(0, w)
                            sizeMem.setInt(4, h)
                            if (Native.SIZE_T_SIZE == 8) {
                                strideMem.setLong(0, stride)
                            } else {
                                strideMem.setInt(0, stride.toInt())
                            }
                            renderParams[0].type = MpvNativeLibrary.MPV_RENDER_PARAM_SW_SIZE
                            renderParams[0].data = sizeMem
                            renderParams[0].write()
                            renderParams[1].type = MpvNativeLibrary.MPV_RENDER_PARAM_SW_FORMAT
                            renderParams[1].data = formatMem
                            renderParams[1].write()
                            renderParams[2].type = MpvNativeLibrary.MPV_RENDER_PARAM_SW_STRIDE
                            renderParams[2].data = strideMem
                            renderParams[2].write()
                            renderParams[3].type = MpvNativeLibrary.MPV_RENDER_PARAM_SW_POINTER
                            renderParams[3].data = pixelMem
                            renderParams[3].write()
                            renderParams[4].type = MpvNativeLibrary.MPV_RENDER_PARAM_INVALID
                            renderParams[4].data = null
                            renderParams[4].write()
                        }

                        val activeMem = pixelMem ?: continue
                        val buffers = frameBuffers ?: continue
                        // Write into the back buffer so Compose reads the previously published
                        // buffer with zero torn frames and zero per-frame allocation churn.
                        val targetBuffer = buffers[writeBufferIndex]
                        val rendered =
                            synchronized(renderLock) {
                                if (released || renderCtx !== ctx) {
                                    false
                                } else {
                                    val rc =
                                        lib.mpv_render_context_render(ctx, renderParams[0].pointer)
                                    if (rc >= 0) {
                                        activeMem.read(0L, targetBuffer, 0, byteCountInt)
                                        lib.mpv_render_context_report_swap(ctx)
                                        true
                                    } else {
                                        false
                                    }
                                }
                            }

                        if (rendered) {
                            writeBufferIndex = (writeBufferIndex + 1) % 3
                            _videoFrame.value =
                                VideoFrameBuffer(
                                    width = w,
                                    height = h,
                                    bgraBytes = targetBuffer,
                                    frameId = ++frameSeq,
                                )
                        }
                    }
                },
                "FindroidMpvRender",
            )
        thread.isDaemon = true
        thread.priority = Thread.MAX_PRIORITY
        renderThread = thread
        thread.start()
    }

    private fun startEventLoop(
        lib: MpvNativeLibrary,
        handle: Pointer,
        doneLatch: CountDownLatch,
    ) {
        val thread =
            Thread(
                {
                    try {
                        while (!released && mpvHandle === handle) {
                            val event = lib.mpv_wait_event(handle, 0.25) ?: continue
                            when (event.event_id) {
                                MpvNativeLibrary.MPV_EVENT_NONE -> continue
                                MpvNativeLibrary.MPV_EVENT_SHUTDOWN -> {
                                    Logger.d(TAG, "Received MPV_EVENT_SHUTDOWN")
                                    break
                                }
                                MpvNativeLibrary.MPV_EVENT_LOG_MESSAGE -> {
                                    val logPtr = event.data ?: continue
                                    runCatching {
                                        val msg = MpvNativeLibrary.MpvEventLogMessage(logPtr)
                                        forwardMpvLogMessage(msg)
                                    }
                                }
                                MpvNativeLibrary.MPV_EVENT_START_FILE -> {
                                    Logger.d(TAG, "libmpv started loading file")
                                    _state.update {
                                        it.copy(status = PlaybackStatus.LOADING, isBuffering = true)
                                    }
                                }
                                MpvNativeLibrary.MPV_EVENT_FILE_LOADED,
                                MpvNativeLibrary.MPV_EVENT_PLAYBACK_RESTART -> {
                                    if (event.event_id == MpvNativeLibrary.MPV_EVENT_FILE_LOADED) {
                                        Logger.i(TAG, "libmpv file loaded successfully")
                                    }
                                    val pausedRef = IntByReference()
                                    val rc =
                                        lib.mpv_get_property(
                                            handle,
                                            "pause",
                                            MpvNativeLibrary.MPV_FORMAT_FLAG,
                                            pausedRef,
                                        )
                                    val isNowPlaying = if (rc >= 0) pausedRef.value == 0 else true
                                    if (isNowPlaying) {
                                        timerResolution.acquire()
                                    } else {
                                        timerResolution.release()
                                    }
                                    _state.update {
                                        it.copy(
                                            status = PlaybackStatus.READY,
                                            isBuffering = false,
                                            isPlaying = isNowPlaying,
                                        )
                                    }
                                    signalRenderFrame()
                                }
                                MpvNativeLibrary.MPV_EVENT_END_FILE -> {
                                    val endData = event.data?.let(MpvNativeLibrary::MpvEventEndFile)
                                    when (endData?.reason) {
                                        MpvNativeLibrary.MPV_END_FILE_REASON_ERROR -> {
                                            timerResolution.release()
                                            val errText = lib.mpv_error_string(endData.error)
                                            Logger.e(
                                                TAG,
                                                "libmpv playback ended with error: ${errText ?: endData.error}",
                                            )
                                            _state.update {
                                                it.copy(
                                                    status = PlaybackStatus.ERROR,
                                                    isPlaying = false,
                                                    isBuffering = false,
                                                    errorMessage = errText,
                                                )
                                            }
                                        }
                                        MpvNativeLibrary.MPV_END_FILE_REASON_EOF -> {
                                            timerResolution.release()
                                            Logger.i(TAG, "libmpv reached end of file (EOF)")
                                            _state.update {
                                                it.copy(
                                                    status = PlaybackStatus.ENDED,
                                                    isPlaying = false,
                                                    isBuffering = false,
                                                )
                                            }
                                        }
                                    }
                                }
                                MpvNativeLibrary.MPV_EVENT_PROPERTY_CHANGE -> {
                                    val propPtr = event.data ?: continue
                                    val prop = MpvNativeLibrary.MpvEventProperty(propPtr)
                                    handlePropertyChange(prop)
                                }
                            }
                        }
                    } finally {
                        eventLoopThread = null
                        doneLatch.countDown()
                    }
                },
                "FindroidMpvEvents",
            )
        thread.isDaemon = true
        thread.priority = (Thread.NORM_PRIORITY + 2).coerceAtMost(Thread.MAX_PRIORITY)
        eventLoopThread = thread
        thread.start()
    }

    private fun handlePropertyChange(prop: MpvNativeLibrary.MpvEventProperty) {
        val name = prop.name ?: return
        val ptr = prop.data ?: return
        when (name) {
            "time-pos" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val posMs = (ptr.getDouble(0) * 1000.0).toLong().coerceAtLeast(0L)
                    val now = System.currentTimeMillis()
                    val current = _state.value
                    val activeSeg =
                        current.segments.firstOrNull { posMs in it.startMs until it.endMs }
                    val isSeekJump =
                        lastTimePosMs < 0L || kotlin.math.abs(posMs - lastTimePosMs) > 1_000L
                    val segChanged = activeSeg != current.activeSegment
                    if (
                        isSeekJump || segChanged || now - lastTimePosEmitMs >= TIME_POS_THROTTLE_MS
                    ) {
                        lastTimePosEmitMs = now
                        lastTimePosMs = posMs
                        _state.update { s ->
                            s.copy(
                                positionMs = posMs,
                                activeSegment =
                                    s.segments.firstOrNull { posMs in it.startMs until it.endMs },
                            )
                        }
                    }
                }
            "duration" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val durMs = (ptr.getDouble(0) * 1000.0).toLong().coerceAtLeast(0L)
                    _state.update { it.copy(durationMs = durMs) }
                }
            "demuxer-cache-time" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val now = System.currentTimeMillis()
                    if (now - lastCacheTimeEmitMs >= TELEMETRY_THROTTLE_MS) {
                        lastCacheTimeEmitMs = now
                        val bufMs = (ptr.getDouble(0) * 1000.0).toLong().coerceAtLeast(0L)
                        _state.update { it.copy(bufferedPositionMs = bufMs) }
                    }
                }
            "pause" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_FLAG) {
                    val paused = ptr.getInt(0) != 0
                    if (paused) {
                        timerResolution.release()
                    } else {
                        timerResolution.acquire()
                    }
                    _state.update { it.copy(isPlaying = !paused) }
                }
            "paused-for-cache" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_FLAG) {
                    val buffering = ptr.getInt(0) != 0
                    _state.update { it.copy(isBuffering = buffering) }
                }
            "volume" ->
                if (!isSystemVolumeSynced && prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val vol = ptr.getDouble(0).toInt().coerceIn(0, 150)
                    _state.update { it.copy(volume = vol) }
                }
            "mute" ->
                if (!isSystemVolumeSynced && prop.format == MpvNativeLibrary.MPV_FORMAT_FLAG) {
                    val muted = ptr.getInt(0) != 0
                    _state.update { it.copy(isMuted = muted) }
                }
            "hwdec-current" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    val strPtr = ptr.getPointer(0)
                    val hwdec = strPtr?.getString(0)
                    val hwdecLabel = hwdec?.ifBlank { "sw" } ?: "sw"
                    _state.update {
                        it.copy(
                            stats =
                                it.stats.copy(
                                    hwdec = hwdec,
                                    videoOutput = "libmpv-sw ($hwdecLabel)",
                                ),
                        )
                    }
                }
            "video-codec" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    val codec = ptr.getPointer(0)?.getString(0)
                    _state.update { it.copy(stats = it.stats.copy(videoCodec = codec)) }
                }
            "audio-codec" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    val codec = ptr.getPointer(0)?.getString(0)
                    _state.update { it.copy(stats = it.stats.copy(audioCodec = codec)) }
                }
            "file-format" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    val container = ptr.getPointer(0)?.getString(0)
                    _state.update { it.copy(stats = it.stats.copy(container = container)) }
                }
            "width" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_INT64) {
                    val w = ptr.getLong(0).toInt().takeIf { it > 0 }
                    if (w != null) {
                        videoSourceWidth = w
                        updateTargetRenderSize()
                    }
                    _state.update { it.copy(stats = it.stats.copy(width = w)) }
                }
            "height" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_INT64) {
                    val h = ptr.getLong(0).toInt().takeIf { it > 0 }
                    if (h != null) {
                        videoSourceHeight = h
                        updateTargetRenderSize()
                    }
                    _state.update { it.copy(stats = it.stats.copy(height = h)) }
                }
            "estimated-vf-fps" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val now = System.currentTimeMillis()
                    if (now - lastFpsEmitMs >= TELEMETRY_THROTTLE_MS) {
                        lastFpsEmitMs = now
                        val fps = ptr.getDouble(0).takeIf { it > 0.0 && it.isFinite() }
                        _state.update { it.copy(stats = it.stats.copy(fps = fps)) }
                    }
                }
            "frame-drop-count" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_INT64) {
                    val dropped = ptr.getLong(0).coerceAtLeast(0L)
                    _state.update { it.copy(stats = it.stats.copy(droppedFrames = dropped)) }
                }
            "decoder-frame-drop-count" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_INT64) {
                    val dropped = ptr.getLong(0).coerceAtLeast(0L)
                    _state.update { it.copy(stats = it.stats.copy(decoderDroppedFrames = dropped)) }
                }
            "current-ao" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    val ao = ptr.getPointer(0)?.getString(0)?.takeIf { it.isNotBlank() }
                    _state.update { it.copy(stats = it.stats.copy(audioOutput = ao)) }
                }
            "video-bitrate" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val now = System.currentTimeMillis()
                    if (now - lastVideoBitrateEmitMs >= TELEMETRY_THROTTLE_MS) {
                        lastVideoBitrateEmitMs = now
                        val bps = ptr.getDouble(0).takeIf { it > 0.0 && it.isFinite() }?.toLong()
                        _state.update { it.copy(stats = it.stats.copy(videoBitrateBps = bps)) }
                    }
                }
            "audio-bitrate" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val now = System.currentTimeMillis()
                    if (now - lastAudioBitrateEmitMs >= TELEMETRY_THROTTLE_MS) {
                        lastAudioBitrateEmitMs = now
                        val bps = ptr.getDouble(0).takeIf { it > 0.0 && it.isFinite() }?.toLong()
                        _state.update { it.copy(stats = it.stats.copy(audioBitrateBps = bps)) }
                    }
                }
            "demuxer-cache-duration" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val now = System.currentTimeMillis()
                    if (now - lastCacheDurationEmitMs >= TELEMETRY_THROTTLE_MS) {
                        lastCacheDurationEmitMs = now
                        val seconds =
                            ptr.getDouble(0).takeIf { it >= 0.0 && it.isFinite() }?.toFloat()
                        _state.update {
                            it.copy(stats = it.stats.copy(bufferHealthSeconds = seconds))
                        }
                    }
                }
            "video-params/gamma" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    lastVideoGamma = ptr.getPointer(0)?.getString(0)
                    val dynamicRange = inferDynamicRange(lastVideoGamma, lastVideoPrimaries)
                    _state.update { it.copy(stats = it.stats.copy(dynamicRange = dynamicRange)) }
                }
            "video-params/primaries" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    lastVideoPrimaries = ptr.getPointer(0)?.getString(0)
                    val dynamicRange = inferDynamicRange(lastVideoGamma, lastVideoPrimaries)
                    _state.update { it.copy(stats = it.stats.copy(dynamicRange = dynamicRange)) }
                }
            "video-params/pixelformat" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    val pixFmt = ptr.getPointer(0)?.getString(0)
                    val bitDepth = inferBitDepth(pixFmt)
                    _state.update { it.copy(stats = it.stats.copy(bitDepth = bitDepth)) }
                }
            "audio-params/samplerate" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_INT64) {
                    val sampleRate = ptr.getLong(0).toInt().takeIf { it > 0 }
                    _state.update { it.copy(stats = it.stats.copy(audioSampleRate = sampleRate)) }
                }
            "audio-params/channel-count" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_INT64) {
                    val channels = ptr.getLong(0).toInt().takeIf { it > 0 }
                    _state.update { it.copy(stats = it.stats.copy(audioChannels = channels)) }
                }
            "track-list" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    val strPtr = ptr.getPointer(0)
                    val rawJson = strPtr?.getString(0)
                    if (!rawJson.isNullOrBlank()) {
                        parseTrackList(rawJson)
                    }
                }
        }
    }

    private fun parseTrackList(rawJson: String) {
        runCatching {
            val array = json.parseToJsonElement(rawJson).jsonArray
            val video = mutableListOf<PlayerTrackInfo>()
            val audio = mutableListOf<PlayerTrackInfo>()
            val subs = mutableListOf<PlayerTrackInfo>()
            var selAudio: Int? = null
            var selSub: Int? = null

            for (elem in array) {
                val obj = elem.jsonObject
                val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: continue
                val id = obj["id"]?.jsonPrimitive?.intOrNull ?: continue
                val lang = obj["lang"]?.jsonPrimitive?.contentOrNull
                val title =
                    obj["title"]?.jsonPrimitive?.contentOrNull
                        ?: lang
                        ?: "${type.replaceFirstChar { it.uppercase() }} $id"
                val codec = obj["codec"]?.jsonPrimitive?.contentOrNull
                val selected = obj["selected"]?.jsonPrimitive?.booleanOrNull == true
                val info =
                    PlayerTrackInfo(
                        id = id,
                        title = title,
                        language = lang,
                        codec = codec,
                        isDefault = obj["default"]?.jsonPrimitive?.booleanOrNull == true,
                        isForced = obj["forced"]?.jsonPrimitive?.booleanOrNull == true,
                        isExternal = obj["external"]?.jsonPrimitive?.booleanOrNull == true,
                        isSelected = selected,
                        channels = obj["demux-channel-count"]?.jsonPrimitive?.intOrNull,
                    )
                when (type) {
                    "video" -> video.add(info)
                    "audio" -> {
                        audio.add(info)
                        if (selected) selAudio = id
                    }
                    "sub" -> {
                        subs.add(info)
                        if (selected) selSub = id
                    }
                }
            }

            _state.update {
                it.copy(
                    videoTracks = video,
                    audioTracks = audio,
                    subtitleTracks = subs,
                    selectedAudioTrackId = selAudio,
                    selectedSubtitleTrackId = selSub,
                )
            }
        }
    }

    private fun startProgressReporter() {
        progressReportJob?.cancel()
        progressReportJob = scope.launch {
            while (isActive && !released) {
                delay(PROGRESS_REPORT_INTERVAL_MS)
                val s = _state.value
                val req = s.currentRequest ?: continue
                if (s.status != PlaybackStatus.READY && s.status != PlaybackStatus.BUFFERING)
                    continue
                runCatching {
                    repository.postPlaybackProgress(
                        itemId = req.itemId,
                        positionTicks = s.positionMs * TICKS_PER_MS,
                        isPaused = !s.isPlaying,
                        playMethod = req.playMethod,
                        mediaSourceId = req.mediaSourceId,
                        playSessionId = req.playSessionId,
                        volumeLevel = s.volume.coerceIn(0, 100),
                        isMuted = s.isMuted,
                        audioStreamIndex = s.selectedAudioTrackId,
                        subtitleStreamIndex = s.selectedSubtitleTrackId,
                    )
                }
                    .onFailure {
                        Logger.d(
                            TAG,
                            "Failed to post playback progress for item=${req.itemId}: ${it.message ?: it::class.simpleName}",
                        )
                    }
            }
        }
    }

    private inline fun withMpv(block: (MpvNativeLibrary, Pointer) -> Unit) {
        synchronized(mpvLifecycleLock) {
            if (released) return
            val lib = mpvLib ?: return
            val handle = mpvHandle ?: return
            block(lib, handle)
        }
    }

    private fun setStringProperty(
        lib: MpvNativeLibrary,
        handle: Pointer,
        name: String,
        value: String,
    ) {
        val rc = lib.mpv_set_property_string(handle, name, value)
        if (rc < 0) {
            Logger.w(
                TAG,
                "mpv_set_property_string($name) failed: ${lib.mpv_error_string(rc) ?: rc}",
            )
        }
    }

    private fun setFlagProperty(
        lib: MpvNativeLibrary,
        handle: Pointer,
        name: String,
        value: Boolean,
    ) {
        val mem = Memory(4)
        mem.setInt(0, if (value) 1 else 0)
        val rc = lib.mpv_set_property(handle, name, MpvNativeLibrary.MPV_FORMAT_FLAG, mem)
        if (rc < 0) {
            Logger.w(TAG, "mpv_set_property($name) failed: ${lib.mpv_error_string(rc) ?: rc}")
        }
    }

    private fun forwardMpvLogMessage(msg: MpvNativeLibrary.MpvEventLogMessage) {
        val text = msg.text?.trim().orEmpty()
        if (text.isEmpty()) return
        val prefix = msg.prefix?.takeIf { it.isNotBlank() } ?: "mpv"
        val formatted = "[$prefix] ${LogSanitizer.sanitizeMessage(text)}"
        when (msg.level?.lowercase()) {
            "fatal",
            "error" -> Logger.e(MPV_LOG_TAG, formatted)
            "warn" -> Logger.w(MPV_LOG_TAG, formatted)
            "info",
            "v" -> Logger.d(MPV_LOG_TAG, formatted)
            else -> Unit
        }
    }

    private fun isDebugLoggingEnabled(): Boolean {
        val sys = System.getProperty("findroid.debug")
        val env = System.getenv("FINDROID_DEBUG")
        val raw = sys?.takeIf { it.isNotBlank() } ?: env?.takeIf { it.isNotBlank() }
        return raw.equals("true", ignoreCase = true) || raw == "1"
    }

    private fun applyAspectRatio(
        lib: MpvNativeLibrary,
        handle: Pointer,
        @Suppress("UNUSED_PARAMETER") mode: AspectRatioMode,
    ) {
        // Keep libmpv rendering at the native video aspect ratio with no panscan crop so Compose
        // owns FIT/CROP/STRETCH without double-cropping or baked-in black bars.
        for ((k, v) in aspectRatioProperties(AspectRatioMode.FIT)) {
            setStringProperty(lib, handle, k, v)
        }
    }

    private fun applyDialogueBoost(lib: MpvNativeLibrary, handle: Pointer, level: Int) {
        val chain = DialogueBoostFilter.buildFilterChain(level)
        setStringProperty(lib, handle, "af", chain)
    }

    companion object {
        private const val TAG = "DesktopMpvPlayer"
        private const val MPV_LOG_TAG = "libmpv"
        private const val TICKS_PER_MS = 10_000L
        private const val PROGRESS_REPORT_INTERVAL_MS = 10_000L
        private const val TIME_POS_THROTTLE_MS = 250L
        private const val TELEMETRY_THROTTLE_MS = 500L
        private const val SYSTEM_VOLUME_POLL_ACTIVE_MS = 500L
        private const val SYSTEM_VOLUME_POLL_IDLE_MS = 1000L
        private const val SYSTEM_VOLUME_ECHO_GUARD_MS = 250L
        private const val EVENT_LOOP_SHUTDOWN_TIMEOUT_MS = 500L
        private const val DEFAULT_HWDEC = "auto-copy"
        private const val DEFAULT_RENDER_WIDTH = 1280
        private const val DEFAULT_RENDER_HEIGHT = 720
        private const val MAX_RENDER_WIDTH = 1920
        private const val MAX_RENDER_HEIGHT = 1080
        private const val MIN_RENDER_DIM = 16

        /** Default `libmpv` options configured for the pure Compose Render API (`sw` + `bgra`). */
        val DEFAULT_OPTIONS: List<Pair<String, String>> =
            listOf(
                "vo" to "libmpv",
                "hwdec" to DEFAULT_HWDEC,
                "sws-fast" to "yes",
                "sws-scaler" to "fast-bilinear",
                "vd-lavc-threads" to "0",
                "framedrop" to "vo",
                "cache" to "yes",
                "demuxer-thread" to "yes",
                "demuxer-max-bytes" to "64MiB",
                "demuxer-max-back-bytes" to "16MiB",
                "demuxer-readahead-secs" to "20",
                "audio-buffer" to "0.5",
                "keep-open" to "yes",
                "osc" to "no",
                "osd-level" to "0",
                "audio-display" to "no",
                "sub-auto" to "fuzzy",
                "sub-use-margins" to "no",
                "ytdl" to "no",
            )

        /**
         * Returns `libmpv` options enabling user `mpv.conf` / `input.conf` loading when [dir]
         * contains at least one non-empty config file.
         */
        fun resolveMpvConfigOptions(dir: File?): List<Pair<String, String>> {
            if (dir == null || !dir.isDirectory) return emptyList()
            val mpvConf = File(dir, "mpv.conf")
            val inputConf = File(dir, "input.conf")
            val hasConfig =
                (mpvConf.isFile && mpvConf.length() > 0L) ||
                    (inputConf.isFile && inputConf.length() > 0L)
            return if (hasConfig) {
                listOf("config" to "yes", "config-dir" to dir.absolutePath)
            } else {
                emptyList()
            }
        }

        /**
         * Clamps viewport pixel dimensions cleanly up to `1920x1080` preserving aspect ratio and
         * rounding to even dimensions `>= 16`.
         */
        fun clampRenderSize(
            widthPx: Int,
            heightPx: Int,
            maxWidth: Int = MAX_RENDER_WIDTH,
            maxHeight: Int = MAX_RENDER_HEIGHT,
        ): Pair<Int, Int> {
            if (widthPx <= 0 || heightPx <= 0) {
                return DEFAULT_RENDER_WIDTH to DEFAULT_RENDER_HEIGHT
            }
            val scale =
                minOf(
                    1.0,
                    maxWidth.toDouble() / widthPx.toDouble(),
                    maxHeight.toDouble() / heightPx.toDouble(),
                )
            val scaledW = (widthPx * scale).toInt().coerceAtLeast(MIN_RENDER_DIM)
            val scaledH = (heightPx * scale).toInt().coerceAtLeast(MIN_RENDER_DIM)
            val evenW = (scaledW and 1.inv()).coerceAtLeast(MIN_RENDER_DIM)
            val evenH = (scaledH and 1.inv()).coerceAtLeast(MIN_RENDER_DIM)
            return evenW to evenH
        }

        /**
         * Computes software render buffer dimensions matching the source video's native aspect
         * ratio inside the viewport, `[maxWidth] x [maxHeight]`, and source bounds without
         * upscaling above the source resolution. Falls back to [clampRenderSize] when source
         * dimensions are unknown or non-positive.
         */
        fun computeRenderDimensions(
            viewportW: Int,
            viewportH: Int,
            sourceW: Int,
            sourceH: Int,
            maxWidth: Int = MAX_RENDER_WIDTH,
            maxHeight: Int = MAX_RENDER_HEIGHT,
        ): Pair<Int, Int> {
            if (sourceW <= 0 || sourceH <= 0) {
                return clampRenderSize(viewportW, viewportH, maxWidth, maxHeight)
            }
            val boundW =
                minOf(viewportW.coerceAtLeast(MIN_RENDER_DIM), maxWidth, sourceW)
                    .coerceAtLeast(MIN_RENDER_DIM)
            val boundH =
                minOf(viewportH.coerceAtLeast(MIN_RENDER_DIM), maxHeight, sourceH)
                    .coerceAtLeast(MIN_RENDER_DIM)
            val scale =
                minOf(
                    boundW.toDouble() / sourceW.toDouble(),
                    boundH.toDouble() / sourceH.toDouble(),
                )
            val scaledW = (sourceW * scale).roundToInt().coerceIn(MIN_RENDER_DIM, boundW)
            val scaledH = (sourceH * scale).roundToInt().coerceIn(MIN_RENDER_DIM, boundH)
            val evenW = (scaledW and 1.inv()).coerceAtLeast(MIN_RENDER_DIM)
            val evenH = (scaledH and 1.inv()).coerceAtLeast(MIN_RENDER_DIM)
            return evenW to evenH
        }

        /** Infers a display-friendly dynamic range label from `libmpv` gamma and primaries. */
        fun inferDynamicRange(gamma: String?, primaries: String?): String? {
            val g = gamma?.trim()?.lowercase().orEmpty()
            val p = primaries?.trim()?.lowercase().orEmpty()
            if (g.isEmpty() && p.isEmpty()) return null
            return when {
                g == "pq" || (p == "bt.2020" && g == "pq") -> "HDR10"
                g == "hlg" || (p == "bt.2020" && g == "hlg") -> "HLG"
                else -> "SDR"
            }
        }

        /**
         * Infers video bit depth from a `libmpv` pixel format string (e.g. `p010`, `yuv420p12`).
         */
        fun inferBitDepth(pixelFormat: String?): Int? {
            val fmt = pixelFormat?.trim()?.lowercase().orEmpty()
            if (fmt.isEmpty()) return null
            return when {
                fmt.contains("p010") || fmt.contains("10") -> 10
                !fmt.contains("nv12") && fmt.contains("12") -> 12
                else -> 8
            }
        }

        fun aspectRatioProperties(mode: AspectRatioMode): List<Pair<String, String>> =
            when (mode) {
                AspectRatioMode.FIT ->
                    listOf(
                        "keepaspect" to "yes",
                        "panscan" to "0.0",
                        "video-aspect-override" to "no",
                    )
                AspectRatioMode.CROP ->
                    listOf(
                        "keepaspect" to "yes",
                        "panscan" to "1.0",
                        "video-aspect-override" to "no",
                    )
                AspectRatioMode.STRETCH ->
                    listOf(
                        "keepaspect" to "no",
                        "panscan" to "0.0",
                        "video-aspect-override" to "no",
                    )
            }
    }
}

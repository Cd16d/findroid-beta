package dev.jdtech.jellyfin.player.desktop

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.DialogueBoostFilter
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
) : PlayerController {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _videoFrame = MutableStateFlow<VideoFrameBuffer?>(null)
    val videoFrame: StateFlow<VideoFrameBuffer?> = _videoFrame.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }
    private val mpvLifecycleLock = Any()
    private val renderLock = Any()
    private val frameSignal = Channel<Unit>(Channel.CONFLATED)

    @Volatile private var released: Boolean = false
    @Volatile
    internal var desiredHwdec: String = DEFAULT_HWDEC
        private set

    @Volatile private var mpvLib: MpvNativeLibrary? = null
    @Volatile private var mpvHandle: Pointer? = null
    @Volatile private var renderCtx: Pointer? = null
    @Volatile private var renderApiTypeMem: Memory? = null
    @Volatile private var targetWidth: Int = DEFAULT_RENDER_WIDTH
    @Volatile private var targetHeight: Int = DEFAULT_RENDER_HEIGHT
    @Volatile private var eventLoopDone: CountDownLatch? = null
    @Volatile private var eventLoopThread: Thread? = null

    // Retained as a strong field reference so the GC never collects the native callback.
    private val renderUpdateCallback =
        object : MpvNativeLibrary.MpvRenderUpdateCallback {
            override fun invoke(ctx: Pointer?) {
                frameSignal.trySend(Unit)
            }
        }

    private var renderLoopJob: Job? = null
    private var eventLoopJob: Job? = null
    private var progressReportJob: Job? = null
    private var lastReportedItemId: String? = null

    /**
     * Updates the desired software render buffer dimensions, clamping cleanly to `1920x1080` while
     * preserving aspect ratio and ensuring even dimensions `>= 16`.
     */
    fun setViewportSize(widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) return
        val (clampedW, clampedH) = clampRenderSize(widthPx, heightPx)
        if (clampedW != targetWidth || clampedH != targetHeight) {
            targetWidth = clampedW
            targetHeight = clampedH
            frameSignal.trySend(Unit)
        }
    }

    /** Updates `libmpv`'s `hwdec` mode dynamically (e.g. `auto-copy`, `auto-safe`, `no`). */
    fun setHwdec(mode: String) {
        val sanitized = mode.trim().ifEmpty { DEFAULT_HWDEC }
        desiredHwdec = sanitized
        withMpv { lib, handle -> setStringProperty(lib, handle, "hwdec", sanitized) }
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
                        _state.update {
                            it.copy(
                                status = PlaybackStatus.ERROR,
                                errorMessage = "mpv_create() returned null",
                            )
                        }
                        return false
                    }

            for ((key, value) in DEFAULT_OPTIONS) {
                lib.mpv_set_option_string(handle, key, value)
            }
            lib.mpv_set_option_string(handle, "hwdec", desiredHwdec)

            val initCode = lib.mpv_initialize(handle)
            if (initCode < 0) {
                val errStr = lib.mpv_error_string(initCode) ?: "error $initCode"
                lib.mpv_terminate_destroy(handle)
                _state.update {
                    it.copy(
                        status = PlaybackStatus.ERROR,
                        errorMessage = "mpv_initialize failed: $errStr",
                    )
                }
                return false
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
                lib.mpv_terminate_destroy(handle)
                _state.update {
                    it.copy(
                        status = PlaybackStatus.ERROR,
                        errorMessage = "mpv_render_context_create failed: $errStr",
                    )
                }
                return false
            }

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
            lib.mpv_observe_property(handle, 6L, "volume", MpvNativeLibrary.MPV_FORMAT_DOUBLE)
            lib.mpv_observe_property(handle, 7L, "mute", MpvNativeLibrary.MPV_FORMAT_FLAG)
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
        _state.update {
            it.copy(
                status = PlaybackStatus.LOADING,
                isBuffering = true,
                currentRequest = request,
                chapters = request.chapters,
                segments = request.segments,
                activeSegment = null,
                subtitleDelayMs = 0L,
                positionMs = request.startPositionMs,
                errorMessage = null,
                stats = it.stats.copy(backendName = "libmpv", playMethod = request.playMethod),
            )
        }
        if (!ensureInitialized()) return

        var commandSubmitted = false
        withMpv { lib, handle ->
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
            lib.mpv_command_async(handle, 0L, args)
            request.externalSubtitleUrls.forEach { (url, _) ->
                lib.mpv_command_async(handle, 0L, arrayOf<String?>("sub-add", url, "auto", null))
            }
            commandSubmitted = true
        }
        if (!commandSubmitted) return

        lastReportedItemId = request.itemId.toString()
        scope.launch {
            runCatching {
                repository.postPlaybackStart(
                    itemId = request.itemId,
                    positionTicks = request.startPositionMs * TICKS_PER_MS,
                    playMethod = request.playMethod,
                    mediaSourceId = request.mediaSourceId,
                    playSessionId = request.playSessionId,
                )
            }
        }
    }

    override fun play() {
        withMpv { lib, handle -> setFlagProperty(lib, handle, "pause", false) }
    }

    override fun pause() {
        withMpv { lib, handle -> setFlagProperty(lib, handle, "pause", true) }
    }

    override fun togglePlayPause() {
        if (_state.value.isPlaying) pause() else play()
    }

    override fun stop() {
        val prev = _state.value
        val req = prev.currentRequest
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
            }
            lastReportedItemId = null
        }
        withMpv { lib, handle -> lib.mpv_command_async(handle, 0L, arrayOf<String?>("stop", null)) }
        _videoFrame.value = null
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

    override fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _state.update { it.copy(speed = clamped) }
        withMpv { lib, handle -> setStringProperty(lib, handle, "speed", clamped.toString()) }
    }

    override fun setVolume(volumePercent: Int) {
        val clamped = volumePercent.coerceIn(0, 150)
        _state.update {
            it.copy(volume = clamped, isMuted = if (clamped == 0) true else it.isMuted)
        }
        withMpv { lib, handle -> setStringProperty(lib, handle, "volume", clamped.toString()) }
    }

    override fun setMuted(muted: Boolean) {
        _state.update { it.copy(isMuted = muted) }
        withMpv { lib, handle -> setFlagProperty(lib, handle, "mute", muted) }
    }

    override fun toggleMute() {
        setMuted(!_state.value.isMuted)
    }

    override fun selectAudioTrack(trackId: Int) {
        _state.update { state ->
            state.copy(
                selectedAudioTrackId = trackId,
                audioTracks = state.audioTracks.map { it.copy(isSelected = it.id == trackId) },
            )
        }
        withMpv { lib, handle -> setStringProperty(lib, handle, "aid", trackId.toString()) }
    }

    override fun selectSubtitleTrack(trackId: Int?) {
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
        _state.update { it.copy(subtitleDelayMs = clamped) }
        withMpv { lib, handle ->
            setStringProperty(lib, handle, "sub-delay", (clamped / 1000.0).toString())
        }
    }

    override fun addExternalSubtitle(path: String) {
        if (path.isBlank()) return
        withMpv { lib, handle ->
            lib.mpv_command_async(handle, 0L, arrayOf<String?>("sub-add", path, "select", null))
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
        val renderJob: Job?
        val eventJob: Job?
        val progressJob: Job?
        val eventDone: CountDownLatch?
        synchronized(mpvLifecycleLock) {
            if (released) return
            released = true
            ctx = renderCtx
            handle = mpvHandle
            lib = mpvLib
            renderJob = renderLoopJob
            eventJob = eventLoopJob
            progressJob = progressReportJob
            eventDone = eventLoopDone
            renderCtx = null
            mpvHandle = null
            mpvLib = null
            renderLoopJob = null
            eventLoopJob = null
            progressReportJob = null
            eventLoopDone = null
            if (handle != null && lib != null) {
                runCatching { lib.mpv_wakeup(handle) }
            }
        }
        renderJob?.cancel()
        eventJob?.cancel()
        progressJob?.cancel()
        frameSignal.close()
        val eventLoopExited =
            if (eventDone != null && Thread.currentThread() !== eventLoopThread) {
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
        renderLoopJob?.cancel()
        renderLoopJob =
            scope.launch(Dispatchers.IO) {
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

                for (unused in frameSignal) {
                    if (!isActive || released || renderCtx !== ctx) break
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
                    if (pixelMem == null || frameBuffers == null || cachedW != w || cachedH != h) {
                        pixelMem = Memory(byteCount)
                        frameBuffers = arrayOf(ByteArray(byteCountInt), ByteArray(byteCountInt))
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

                    val activeMem = pixelMem ?: continue
                    val buffers = frameBuffers ?: continue
                    // Write into the back buffer so Compose reads the previously published buffer
                    // with zero torn frames and zero per-frame allocation churn.
                    val targetBuffer = buffers[writeBufferIndex]
                    val rendered =
                        synchronized(renderLock) {
                            if (released || renderCtx !== ctx) {
                                false
                            } else {
                                val rc = lib.mpv_render_context_render(ctx, renderParams[0].pointer)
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
                        writeBufferIndex = writeBufferIndex xor 1
                        _videoFrame.value =
                            VideoFrameBuffer(
                                width = w,
                                height = h,
                                bgraBytes = targetBuffer,
                                frameId = ++frameSeq,
                            )
                    }
                }
            }
    }

    private fun startEventLoop(
        lib: MpvNativeLibrary,
        handle: Pointer,
        doneLatch: CountDownLatch,
    ) {
        eventLoopJob?.cancel()
        val job =
            scope.launch(Dispatchers.IO) {
                eventLoopThread = Thread.currentThread()
                try {
                    while (isActive && !released && mpvHandle === handle) {
                        val event = lib.mpv_wait_event(handle, 0.25) ?: continue
                        when (event.event_id) {
                            MpvNativeLibrary.MPV_EVENT_NONE -> continue
                            MpvNativeLibrary.MPV_EVENT_SHUTDOWN -> break
                            MpvNativeLibrary.MPV_EVENT_START_FILE ->
                                _state.update {
                                    it.copy(status = PlaybackStatus.LOADING, isBuffering = true)
                                }
                            MpvNativeLibrary.MPV_EVENT_FILE_LOADED,
                            MpvNativeLibrary.MPV_EVENT_PLAYBACK_RESTART -> {
                                _state.update {
                                    it.copy(status = PlaybackStatus.READY, isBuffering = false)
                                }
                                frameSignal.trySend(Unit)
                            }
                            MpvNativeLibrary.MPV_EVENT_END_FILE -> {
                                val endData = event.data?.let(MpvNativeLibrary::MpvEventEndFile)
                                when (endData?.reason) {
                                    MpvNativeLibrary.MPV_END_FILE_REASON_ERROR ->
                                        _state.update {
                                            it.copy(
                                                status = PlaybackStatus.ERROR,
                                                isPlaying = false,
                                                isBuffering = false,
                                                errorMessage = lib.mpv_error_string(endData.error),
                                            )
                                        }
                                    MpvNativeLibrary.MPV_END_FILE_REASON_EOF ->
                                        _state.update {
                                            it.copy(
                                                status = PlaybackStatus.ENDED,
                                                isPlaying = false,
                                                isBuffering = false,
                                            )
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
            }
        job.invokeOnCompletion { doneLatch.countDown() }
        eventLoopJob = job
    }

    private fun handlePropertyChange(prop: MpvNativeLibrary.MpvEventProperty) {
        val name = prop.name ?: return
        val ptr = prop.data ?: return
        when (name) {
            "time-pos" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val posMs = (ptr.getDouble(0) * 1000.0).toLong().coerceAtLeast(0L)
                    _state.update { s ->
                        val activeSeg =
                            s.segments.firstOrNull { posMs in it.startMs until it.endMs }
                        s.copy(positionMs = posMs, activeSegment = activeSeg)
                    }
                }
            "duration" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val durMs = (ptr.getDouble(0) * 1000.0).toLong().coerceAtLeast(0L)
                    _state.update { it.copy(durationMs = durMs) }
                }
            "demuxer-cache-time" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val bufMs = (ptr.getDouble(0) * 1000.0).toLong().coerceAtLeast(0L)
                    _state.update { it.copy(bufferedPositionMs = bufMs) }
                }
            "pause" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_FLAG) {
                    val paused = ptr.getInt(0) != 0
                    _state.update { it.copy(isPlaying = !paused) }
                }
            "paused-for-cache" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_FLAG) {
                    val buffering = ptr.getInt(0) != 0
                    _state.update { it.copy(isBuffering = buffering) }
                }
            "volume" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_DOUBLE) {
                    val vol = ptr.getDouble(0).toInt().coerceIn(0, 150)
                    _state.update { it.copy(volume = vol) }
                }
            "mute" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_FLAG) {
                    val muted = ptr.getInt(0) != 0
                    _state.update { it.copy(isMuted = muted) }
                }
            "hwdec-current" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_STRING) {
                    val strPtr = ptr.getPointer(0)
                    val hwdec = strPtr?.getString(0)
                    _state.update { it.copy(stats = it.stats.copy(hwdec = hwdec)) }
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
                    _state.update { it.copy(stats = it.stats.copy(width = w)) }
                }
            "height" ->
                if (prop.format == MpvNativeLibrary.MPV_FORMAT_INT64) {
                    val h = ptr.getLong(0).toInt().takeIf { it > 0 }
                    _state.update { it.copy(stats = it.stats.copy(height = h)) }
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
        lib.mpv_set_property_string(handle, name, value)
    }

    private fun setFlagProperty(
        lib: MpvNativeLibrary,
        handle: Pointer,
        name: String,
        value: Boolean,
    ) {
        val mem = Memory(4)
        mem.setInt(0, if (value) 1 else 0)
        lib.mpv_set_property(handle, name, MpvNativeLibrary.MPV_FORMAT_FLAG, mem)
    }

    private fun applyAspectRatio(lib: MpvNativeLibrary, handle: Pointer, mode: AspectRatioMode) {
        for ((k, v) in aspectRatioProperties(mode)) {
            setStringProperty(lib, handle, k, v)
        }
    }

    private fun applyDialogueBoost(lib: MpvNativeLibrary, handle: Pointer, level: Int) {
        val chain = DialogueBoostFilter.buildFilterChain(level)
        setStringProperty(lib, handle, "af", chain)
    }

    companion object {
        private const val TAG = "DesktopMpvPlayer"
        private const val TICKS_PER_MS = 10_000L
        private const val PROGRESS_REPORT_INTERVAL_MS = 10_000L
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
                "keep-open" to "yes",
                "osc" to "no",
                "osd-level" to "0",
                "audio-display" to "no",
                "sub-auto" to "fuzzy",
                "ytdl" to "no",
            )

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

        fun aspectRatioProperties(mode: AspectRatioMode): List<Pair<String, String>> =
            when (mode) {
                AspectRatioMode.FIT ->
                    listOf(
                        "keepaspect" to "yes",
                        "panscan" to "0.0",
                        "video-aspect-override" to "-1",
                    )
                AspectRatioMode.CROP ->
                    listOf(
                        "keepaspect" to "yes",
                        "panscan" to "1.0",
                        "video-aspect-override" to "-1",
                    )
                AspectRatioMode.STRETCH ->
                    listOf(
                        "keepaspect" to "no",
                        "panscan" to "0.0",
                        "video-aspect-override" to "-1",
                    )
            }
    }
}

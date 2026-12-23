package dev.jdtech.jellyfin.player.desktop

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.DialogueBoostFilter
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerController
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.controller.PlayerTrackInfo
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.awt.Canvas
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
 * Pure Kotlin/JNA `libmpv` implementation of [PlayerController] for Windows and Linux desktop.
 *
 * Uses `--wid` embedding into an AWT [Canvas] (hosted inside Compose Desktop `SwingPanel`) so the
 * video surface can seamlessly re-attach between the in-window player and the floating Picture-in-
 * Picture window without restarting playback.
 */
class DesktopMpvPlayerController(
    private val repository: JellyfinRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val libraryLoader: () -> Result<MpvNativeLibrary> = { MpvNativeLoader.load() },
) : PlayerController {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }
    private val released = AtomicBoolean(false)

    @Volatile private var mpvLib: MpvNativeLibrary? = null
    @Volatile private var mpvHandle: Pointer? = null
    @Volatile private var pendingWid: Long? = null
    @Volatile private var attachedCanvas: Canvas? = null

    private var eventLoopJob: Job? = null
    private var progressReportJob: Job? = null
    private var lastReportedItemId: String? = null

    /** Attaches [canvas] as the native `--wid` rendering surface (in-window or PiP window). */
    fun attachCanvas(canvas: Canvas) {
        attachedCanvas = canvas
        if (!canvas.isDisplayable) {
            return
        }
        val wid = runCatching { Native.getComponentID(canvas) }.getOrDefault(0L)
        if (wid <= 0L) return
        pendingWid = wid
        val handle = mpvHandle
        val lib = mpvLib
        if (handle != null && lib != null) {
            setStringProperty(lib, handle, "wid", wid.toString())
            setStringProperty(lib, handle, "force-window", "yes")
        }
    }

    /** Detaches the current canvas without stopping playback so PiP transitions stay seamless. */
    fun detachCanvas(canvas: Canvas) {
        if (attachedCanvas === canvas) {
            attachedCanvas = null
            pendingWid = null
        }
    }

    private fun ensureInitialized(): Boolean {
        if (released.get()) return false
        if (mpvHandle != null && mpvLib != null) return true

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
        pendingWid?.let { wid ->
            if (wid > 0L) {
                lib.mpv_set_option_string(handle, "wid", wid.toString())
            }
        }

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

        lib.mpv_observe_property(handle, 1L, "time-pos", MpvNativeLibrary.MPV_FORMAT_DOUBLE)
        lib.mpv_observe_property(handle, 2L, "duration", MpvNativeLibrary.MPV_FORMAT_DOUBLE)
        lib.mpv_observe_property(handle, 3L, "pause", MpvNativeLibrary.MPV_FORMAT_FLAG)
        lib.mpv_observe_property(handle, 4L, "core-idle", MpvNativeLibrary.MPV_FORMAT_FLAG)
        lib.mpv_observe_property(handle, 5L, "paused-for-cache", MpvNativeLibrary.MPV_FORMAT_FLAG)
        lib.mpv_observe_property(handle, 6L, "volume", MpvNativeLibrary.MPV_FORMAT_DOUBLE)
        lib.mpv_observe_property(handle, 7L, "mute", MpvNativeLibrary.MPV_FORMAT_FLAG)
        lib.mpv_observe_property(handle, 8L, "track-list", MpvNativeLibrary.MPV_FORMAT_STRING)
        lib.mpv_observe_property(handle, 9L, "hwdec-current", MpvNativeLibrary.MPV_FORMAT_STRING)
        lib.mpv_observe_property(
            handle,
            10L,
            "demuxer-cache-time",
            MpvNativeLibrary.MPV_FORMAT_DOUBLE,
        )

        mpvLib = lib
        mpvHandle = handle
        startEventLoop(lib, handle)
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
                positionMs = request.startPositionMs,
                errorMessage = null,
                stats = it.stats.copy(backendName = "libmpv", playMethod = request.playMethod),
            )
        }
        if (!ensureInitialized()) return
        val lib = mpvLib ?: return
        val handle = mpvHandle ?: return

        pendingWid?.let { wid ->
            if (wid > 0L) setStringProperty(lib, handle, "wid", wid.toString())
        }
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
        lib.mpv_command(handle, args)
        request.externalSubtitleUrls.forEach { (url, _) ->
            lib.mpv_command(handle, arrayOf<String?>("sub-add", url, "auto", null))
        }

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
        withMpv { lib, handle -> lib.mpv_command(handle, arrayOf<String?>("stop", null)) }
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
            lib.mpv_command(
                handle,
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
        if (!released.compareAndSet(false, true)) return
        eventLoopJob?.cancel()
        progressReportJob?.cancel()
        val handle = mpvHandle
        val lib = mpvLib
        mpvHandle = null
        mpvLib = null
        if (handle != null && lib != null) {
            runCatching { lib.mpv_wakeup(handle) }
            runCatching { lib.mpv_terminate_destroy(handle) }
        }
    }

    private fun startEventLoop(lib: MpvNativeLibrary, handle: Pointer) {
        eventLoopJob?.cancel()
        eventLoopJob =
            scope.launch(Dispatchers.IO) {
                while (isActive && !released.get() && mpvHandle === handle) {
                    val event = lib.mpv_wait_event(handle, 0.25) ?: continue
                    when (event.event_id) {
                        MpvNativeLibrary.MPV_EVENT_NONE -> continue
                        MpvNativeLibrary.MPV_EVENT_SHUTDOWN -> break
                        MpvNativeLibrary.MPV_EVENT_START_FILE ->
                            _state.update {
                                it.copy(status = PlaybackStatus.LOADING, isBuffering = true)
                            }
                        MpvNativeLibrary.MPV_EVENT_FILE_LOADED,
                        MpvNativeLibrary.MPV_EVENT_PLAYBACK_RESTART ->
                            _state.update {
                                it.copy(status = PlaybackStatus.READY, isBuffering = false)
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
            }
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
            while (isActive && !released.get()) {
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
        val lib = mpvLib ?: return
        val handle = mpvHandle ?: return
        block(lib, handle)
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

        /** Default `libmpv` options matching Findroid's hardware decode + HDR pipeline. */
        val DEFAULT_OPTIONS: List<Pair<String, String>> =
            listOf(
                "vo" to "gpu-next",
                "hwdec" to "auto-safe",
                "target-colorspace-hint" to "yes",
                "keep-open" to "yes",
                "osc" to "no",
                "osd-level" to "0",
                "audio-display" to "no",
                "sub-auto" to "fuzzy",
                "ytdl" to "no",
            )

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

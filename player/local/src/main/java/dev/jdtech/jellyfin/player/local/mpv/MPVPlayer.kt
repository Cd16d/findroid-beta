package dev.jdtech.jellyfin.player.local.mpv

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import androidx.core.content.getSystemService
import androidx.media3.common.AdPlaybackState
import androidx.media3.common.AudioAttributes
import androidx.media3.common.BasePlayer
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.FlagSet
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.Commands
import androidx.media3.common.Timeline
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.audio.AudioFocusRequestCompat
import androidx.media3.common.audio.AudioManagerCompat
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.Clock
import androidx.media3.common.util.ListenerSet
import androidx.media3.common.util.Size
import androidx.media3.common.util.Util
import dev.jdtech.jellyfin.player.core.R as CoreR
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMpvAo
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMpvHwdec
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMpvVo
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerResizeMode
import dev.jdtech.mpv.MPVLib
import dev.jdtech.mpv.MPVLib.MpvEndFileReason
import dev.jdtech.mpv.MPVLib.MpvError
import dev.jdtech.mpv.MPVLib.MpvEvent
import dev.jdtech.mpv.MPVLib.MpvFormat
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber

class MPVPlayer
private constructor(
    private val context: Context,
    private val audioAttributes: AudioAttributes = AudioAttributes.DEFAULT,
    private val handleAudioFocus: Boolean = true,
    private var trackSelectionParameters: TrackSelectionParameters =
        TrackSelectionParameters.DEFAULT,
    private val seekBackIncrement: Long = C.DEFAULT_SEEK_BACK_INCREMENT_MS,
    private val seekForwardIncrement: Long = C.DEFAULT_SEEK_FORWARD_INCREMENT_MS,
    private val pauseAtEndOfMediaItems: Boolean = false,
    videoOutput: String = PlayerMpvVo.GPU_NEXT.value,
    audioOutput: String = PlayerMpvAo.AUDIOTRACK.value,
    hwDec: String = PlayerMpvHwdec.MEDIACODEC.value,
) : BasePlayer(), MPVLib.EventObserver, AudioManager.OnAudioFocusChangeListener {
    private val mpvLib: MPVLib

    /** Runs every libmpv call after init on a thread of its own, in order. */
    private val calls = MpvCallQueue()

    /**
     * Every [MPVLib] call after init goes through this, so the main thread never waits for mpv's
     * core: commands and setters are posted in order, getters wait a bounded time.
     */
    private val mpv = MpvCalls()

    private inner class MpvCalls {
        fun command(command: Array<String>) =
            calls.post("command ${command.firstOrNull()}") { mpvLib.command(command) }

        fun setOptionString(name: String, value: String) =
            calls.post("setOptionString $name=$value") { mpvLib.setOptionString(name, value) }

        fun setPropertyBoolean(name: String, value: Boolean) =
            calls.post("set $name=$value") { mpvLib.setPropertyBoolean(name, value) }

        fun setPropertyString(name: String, value: String) =
            calls.post("set $name=$value") { mpvLib.setPropertyString(name, value) }

        fun setPropertyDouble(name: String, value: Double) =
            calls.post("set $name=$value") { mpvLib.setPropertyDouble(name, value) }

        fun setPropertyInt(name: String, value: Int) =
            calls.post("set $name=$value") { mpvLib.setPropertyInt(name, value) }

        fun attachSurface(surface: Surface) =
            calls.post("attachSurface") { mpvLib.attachSurface(surface) }

        fun detachSurface() = calls.post("detachSurface") { mpvLib.detachSurface() }

        fun getPropertyBoolean(name: String): Boolean? =
            calls.read("get $name") { mpvLib.getPropertyBoolean(name) }

        fun getPropertyInt(name: String): Int? =
            calls.read("get $name") { mpvLib.getPropertyInt(name) }

        fun getPropertyDouble(name: String): Double? =
            calls.read("get $name") { mpvLib.getPropertyDouble(name) }

        fun getPropertyString(name: String): String? =
            calls.read("get $name") { mpvLib.getPropertyString(name) }
    }

    private val audioManager: AudioManager by lazy { context.getSystemService()!! }
    private lateinit var audioFocusRequest: AudioFocusRequestCompat
    private val handler: Handler = Handler(context.mainLooper)
    @Volatile private var isReleased = false
    var mpvAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
        private set

    private val configuredVideoOutput: String = videoOutput
    private var displayHdrSupport: DisplayHdrSupport = DisplayHdrSupport.fromContext(context)
    private var currentActiveVo: String = videoOutput
    private var currentSourceGamma: String? = null
    private var currentSourcePrimaries: String? = null
    private var currentSourceColormatrix: String? = null
    private var currentTargetGamma: String? = null
    private var lastAppliedTargetHint: String? = null
    private var lastAppliedTargetTrc: String? = null
    private var lastAppliedTargetPrim: String? = null
    private var eglHlgRejectedAtRuntime: Boolean = false
    private val videoOutputGeneration = AtomicLong(0L)
    private val _videoOutputState =
        MutableStateFlow(
            MpvVideoOutputState(
                activeVo = videoOutput,
                outputMode = MpvHdrOutputMode.SDR,
            ),
        )
    val videoOutputState: StateFlow<MpvVideoOutputState> = _videoOutputState.asStateFlow()
    private val refreshVideoOutputRunnable = Runnable { refreshVideoOutputState() }
    private val hlgFallbackCheckRunnable = Runnable { maybeFallbackHlgToPq() }

    private constructor(
        builder: Builder,
    ) : this(
        context = builder.context,
        audioAttributes = builder.audioAttributes,
        handleAudioFocus = builder.handleAudioFocus,
        trackSelectionParameters = builder.trackSelectionParameters,
        seekBackIncrement = builder.seekBackIncrementMs,
        seekForwardIncrement = builder.seekForwardIncrementMs,
        pauseAtEndOfMediaItems = builder.pauseAtEndOfMediaItems,
        videoOutput = builder.videoOutput,
        audioOutput = builder.audioOutput,
        hwDec = builder.hwDec,
    )

    class Builder(val context: Context) {
        var audioAttributes: AudioAttributes = AudioAttributes.DEFAULT
            private set

        var handleAudioFocus: Boolean = true
            private set

        var trackSelectionParameters: TrackSelectionParameters = TrackSelectionParameters.DEFAULT
            private set

        var seekBackIncrementMs: Long = C.DEFAULT_SEEK_BACK_INCREMENT_MS
            private set

        var seekForwardIncrementMs: Long = C.DEFAULT_SEEK_FORWARD_INCREMENT_MS
            private set

        var pauseAtEndOfMediaItems: Boolean = false
            private set

        var videoOutput: String = PlayerMpvVo.GPU_NEXT.value
            private set

        var audioOutput: String = PlayerMpvAo.AUDIOTRACK.value
            private set

        var hwDec: String = PlayerMpvHwdec.MEDIACODEC.value
            private set

        /**
         * Whether configurations known to be broken on this device are replaced with working ones.
         */
        var applyDeviceWorkarounds: Boolean = true
            private set

        fun setAudioAttributes(audioAttributes: AudioAttributes, handleAudioFocus: Boolean) =
            apply {
                this.audioAttributes = audioAttributes
                this.handleAudioFocus = handleAudioFocus
            }

        fun setTrackSelectionParameters(trackSelectionParameters: TrackSelectionParameters) =
            apply {
                this.trackSelectionParameters = trackSelectionParameters
            }

        fun setSeekBackIncrementMs(seekBackIncrementMs: Long) = apply {
            this.seekBackIncrementMs = seekBackIncrementMs
        }

        fun setSeekForwardIncrementMs(seekForwardIncrementMs: Long) = apply {
            this.seekForwardIncrementMs = seekForwardIncrementMs
        }

        fun setPauseAtEndOfMediaItems(pauseAtEndOfMediaItems: Boolean) = apply {
            this.pauseAtEndOfMediaItems = pauseAtEndOfMediaItems
        }

        fun setVideoOutput(videoOutput: String) = apply { this.videoOutput = videoOutput }

        fun setAudioOutput(audioOutput: String) = apply { this.audioOutput = audioOutput }

        fun setHwDec(hwDec: String) = apply { this.hwDec = hwDec }

        fun setApplyDeviceWorkarounds(applyDeviceWorkarounds: Boolean) = apply {
            this.applyDeviceWorkarounds = applyDeviceWorkarounds
        }

        fun build(): MPVPlayer {
            if (applyDeviceWorkarounds) {
                audioOutput = MPVDeviceWorkarounds.getWorkingAudioOutput(audioOutput)
                val (workingVideoOutput, workingHwDec) =
                    MPVDeviceWorkarounds.getWorkingVideoConfig(videoOutput, hwDec)
                videoOutput = workingVideoOutput
                hwDec = workingHwDec
            }
            return MPVPlayer(this)
        }
    }

    init {
        val configDir = File(context.filesDir, "mpv")
        val cacheDir = File(context.cacheDir, "mpv")

        setupDirectories(context, configDir, cacheDir)

        mpvLib =
            MPVLib.create(context) ?: throw IllegalStateException("MPVLib.create() returned null")

        // Limit mpv log messages to info/warn/error/fatal in all build types to avoid per-frame
        // verbose MediaCodec/FFmpeg logcat flooding while preserving playback diagnostics.
        mpvLib.requestLogMessages("info")

        // General
        mpvLib.setOptionString("config", "yes")
        mpvLib.setOptionString("config-dir", configDir.path)
        for (opt in arrayOf("gpu-shader-cache-dir", "icc-cache-dir")) mpvLib.setOptionString(
            opt,
            cacheDir.path,
        )
        mpvLib.setOptionString("profile", "fast")
        mpvLib.setOptionString("vo", videoOutput)
        mpvLib.setOptionString("ao", audioOutput)
        mpvLib.setOptionString("gpu-context", "android")
        mpvLib.setOptionString("opengl-es", "yes")
        mpvLib.setOptionString("image-subs-hdr-peak", "sdr")

        val enableHdrHint =
            videoOutput == PlayerMpvVo.GPU_NEXT.value && displayHdrSupport.isHdrSupported
        if (enableHdrHint) {
            mpvLib.setOptionString("target-colorspace-hint", "yes")
            mpvLib.setOptionString("target-colorspace-hint-mode", "source")
            mpvLib.setOptionString("target-peak", "auto")
        } else {
            mpvLib.setOptionString("target-colorspace-hint", "no")
        }
        lastAppliedTargetHint = if (enableHdrHint) "yes" else "no"
        lastAppliedTargetTrc = "auto"
        lastAppliedTargetPrim = "auto"

        // Hardware video decoding
        mpvLib.setOptionString("hwdec", hwDec)
        mpvLib.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")

        // TLS
        mpvLib.setOptionString("tls-verify", "no")

        // Network through ffmpeg, not mpv 0.42 libcurl backend
        mpvLib.setOptionString("curl-enabled", "no")

        // Cache
        mpvLib.setOptionString("cache", "yes")
        mpvLib.setOptionString("cache-pause-initial", "yes")
        mpvLib.setOptionString("cache-secs", "60")
        mpvLib.setOptionString("demuxer-readahead-secs", "60")
        mpvLib.setOptionString("demuxer-max-bytes", "150MiB")
        mpvLib.setOptionString("demuxer-max-back-bytes", "50MiB")

        // Subs
        mpvLib.setOptionString("sub-scale-with-window", "yes")
        mpvLib.setOptionString("sub-use-margins", "no")

        // Language
        // Split on "-" and use last part because media3 does some weird mapping
        // See
        // https://github.com/androidx/media/blob/1.4.0/libraries/common/src/main/java/androidx/media3/common/util/Util.java#L3742
        trackSelectionParameters.preferredAudioLanguages.firstOrNull()?.let {
            mpvLib.setOptionString("alang", it.split("-").last())
        }
        trackSelectionParameters.preferredTextLanguages.firstOrNull()?.let {
            mpvLib.setOptionString("slang", it.split("-").last())
        }

        // Other options
        mpvLib.setOptionString("force-window", "no")
        mpvLib.setOptionString("keep-open", "always")
        mpvLib.setOptionString("save-position-on-quit", "no")
        mpvLib.setOptionString("ytdl", "no")
        mpvLib.setOptionString("audio-set-media-role", "yes")
        mpvLib.setOptionString("pause", "yes")

        mpvLib.init()

        mpvLib.addObserver(this)

        // Observe properties
        data class Property(val name: String, val format: Int)
        arrayOf(
                Property("track-list", MpvFormat.MPV_FORMAT_STRING),
                Property("paused-for-cache", MpvFormat.MPV_FORMAT_FLAG),
                Property("core-idle", MpvFormat.MPV_FORMAT_FLAG),
                Property("eof-reached", MpvFormat.MPV_FORMAT_FLAG),
                Property("seekable", MpvFormat.MPV_FORMAT_FLAG),
                Property("time-pos", MpvFormat.MPV_FORMAT_DOUBLE),
                Property("duration", MpvFormat.MPV_FORMAT_INT64),
                Property("demuxer-cache-time", MpvFormat.MPV_FORMAT_INT64),
                Property("demuxer-cache-duration", MpvFormat.MPV_FORMAT_DOUBLE),
                Property("speed", MpvFormat.MPV_FORMAT_DOUBLE),
                Property("playlist-count", MpvFormat.MPV_FORMAT_INT64),
                Property("playlist-current-pos", MpvFormat.MPV_FORMAT_INT64),
                Property("dwidth", MpvFormat.MPV_FORMAT_INT64),
                Property("dheight", MpvFormat.MPV_FORMAT_INT64),
                Property("width", MpvFormat.MPV_FORMAT_INT64),
                Property("height", MpvFormat.MPV_FORMAT_INT64),
                Property("frame-drop-count", MpvFormat.MPV_FORMAT_INT64),
                Property("decoder-frame-drop-count", MpvFormat.MPV_FORMAT_INT64),
                Property("audio-params/channel-count", MpvFormat.MPV_FORMAT_INT64),
                Property("video-params/gamma", MpvFormat.MPV_FORMAT_STRING),
                Property("video-params/primaries", MpvFormat.MPV_FORMAT_STRING),
                Property("video-params/colormatrix", MpvFormat.MPV_FORMAT_STRING),
                Property("video-target-params/gamma", MpvFormat.MPV_FORMAT_STRING),
                Property("current-vo", MpvFormat.MPV_FORMAT_STRING),
            )
            .forEach { (name, format) -> mpvLib.observeProperty(name, format) }

        val sessionId = audioManager.generateAudioSessionId()
        if (sessionId != AudioManager.ERROR) {
            mpvAudioSessionId = sessionId
            mpvLib.setPropertyInt("audiotrack-session-id", sessionId)
            mpvLib.setPropertyInt("aaudio-session-id", sessionId)
        }

        if (handleAudioFocus) {
            audioFocusRequest =
                AudioFocusRequestCompat.Builder(AudioManagerCompat.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(audioAttributes)
                    .setOnAudioFocusChangeListener(this, handler)
                    .build()
            val res = AudioManagerCompat.requestAudioFocus(audioManager, audioFocusRequest)
            if (res != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                mpvLib.setPropertyBoolean("pause", true)
            }
        }
    }

    private fun setupDirectories(context: Context, configDir: File, cacheDir: File) {
        Timber.i("mpv config dir: $configDir")
        Timber.i("mpv cache dir: $cacheDir")

        if (!configDir.exists()) configDir.mkdirs()
        if (!cacheDir.exists()) cacheDir.mkdirs()

        writeFontsConf(context, configDir)
    }

    private fun writeFontsConf(context: Context, configDir: File) {
        val configFile = File(configDir, "fonts.conf")
        if (configFile.exists()) return

        val cacheDir = File(context.cacheDir, "fontconfig")
        if (!cacheDir.exists()) cacheDir.mkdirs()

        val config =
            """
            <fontconfig>
                <dir>/system/fonts/</dir>
                <dir>/product/fonts/</dir>

                <cachedir>${cacheDir.path}</cachedir>

                <alias>
                    <family>serif</family>
                    <prefer><family>Noto Serif</family></prefer>
                </alias>

                <alias>
                    <family>sans-serif</family>
                    <prefer>
                        <family>Roboto</family>
                        <family>Noto Sans</family>
                    </prefer>
                </alias>

                <alias>
                    <family>monospace</family>
                    <prefer><family>Droid Sans Mono</family></prefer>
                </alias>

            </fontconfig>
        """
                .trimIndent()

        try {
            configFile.writeText(config)
        } catch (e: IOException) {
            Timber.w("Failed to write fonts.conf: $e")
        }
    }

    // Listeners and notification.
    private val listeners: ListenerSet<Player.Listener> =
        ListenerSet(context.mainLooper, Clock.DEFAULT) { listener: Player.Listener, flags: FlagSet
            ->
            listener.onEvents(this, Player.Events(flags))
        }
    private val videoListeners = CopyOnWriteArraySet<Player.Listener>()

    // Internal state.
    private var internalMediaItems = mutableListOf<MediaItem>()

    @Player.State private var playbackState: Int = STATE_IDLE
    private var currentPlayWhenReady: Boolean = false
    @Player.PlaybackSuppressionReason
    private var playbackSuppressionReason: Int = PLAYBACK_SUPPRESSION_REASON_NONE
    private var isDuckedForAudioFocus: Boolean = false

    @Player.RepeatMode private var repeatMode: Int = REPEAT_MODE_OFF
    private var currentTracks: Tracks = Tracks.EMPTY
    private var playbackParameters: PlaybackParameters = PlaybackParameters.DEFAULT

    // MPV Custom
    private var isPlayerReady: Boolean = false
    private var currentSurfaceView: SurfaceView? = null
    private var currentSurfaceSize: Size = Size.UNKNOWN
    private var isSeekable: Boolean = false
    private var currentMediaItemIndex: Int = 0
    @Volatile private var currentPositionMs: Long? = null
    private var currentDurationMs: Long? = null
    private var currentCacheTimeMs: Long? = null
    private var currentDemuxerCacheDurationMs: Long? = null
    private var initialCommands = mutableListOf<Array<String>>()
    private val loadedSubtitlePaths = Collections.synchronizedSet(mutableSetOf<String>())
    private var initialIndex: Int = 0
    private var initialSeekTo: Long = 0L
    private var initialSeekExact: Boolean = false
    @Volatile private var useExactInitialSeek: Boolean = false
    private var oldMediaItem: MediaItem? = null
    private var pendingTargetMediaId: String? = null
    private var pendingTransitionReason: Int = MEDIA_ITEM_TRANSITION_REASON_AUTO
    private var currentResizeMode: PlayerResizeMode = PlayerResizeMode.FIT
    private var playerError: PlaybackException? = null
    private var isEofHandled = false
    private var isPausedForCache = false
    private var isCoreIdle = true
    @Volatile private var isSeekInProgress = false
    @Volatile private var observedDWidth: Int? = null
    @Volatile private var observedDHeight: Int? = null
    @Volatile private var observedWidth: Int? = null
    @Volatile private var observedHeight: Int? = null
    @Volatile private var observedFrameDropCount: Long = 0L
    @Volatile private var observedDecoderFrameDropCount: Long = 0L
    private var lastSeekOriginPositionMs: Long = 0L

    // mpv events
    override fun eventProperty(property: String) {
        handler.post {
            if (isReleased) return@post
            val activelyPlayingOrPaused =
                isPlayerReady && playbackState != STATE_IDLE && playbackState != STATE_ENDED
            when (property) {
                "video-params/gamma" -> {
                    if (activelyPlayingOrPaused) {
                        scheduleVideoOutputRefresh()
                    } else {
                        currentSourceGamma = null
                        updateDynamicHdrHints()
                        emitVideoOutputState()
                    }
                }
                "video-params/primaries" -> {
                    if (activelyPlayingOrPaused) {
                        scheduleVideoOutputRefresh()
                    } else {
                        currentSourcePrimaries = null
                        emitVideoOutputState()
                    }
                }
                "video-params/colormatrix" -> {
                    if (activelyPlayingOrPaused) {
                        scheduleVideoOutputRefresh()
                    } else {
                        currentSourceColormatrix = null
                        emitVideoOutputState()
                    }
                }
                "video-target-params/gamma" -> {
                    if (activelyPlayingOrPaused) {
                        scheduleVideoOutputRefresh()
                    } else {
                        currentTargetGamma = null
                        emitVideoOutputState()
                    }
                }
                "dwidth" -> if (!isPlayerReady) observedDWidth = null
                "dheight" -> if (!isPlayerReady) observedDHeight = null
                "width" -> if (!isPlayerReady) observedWidth = null
                "height" -> if (!isPlayerReady) observedHeight = null
            }
        }
    }

    override fun eventProperty(property: String, value: String) {
        handler.post {
            if (isReleased) return@post
            try {
                when (property) {
                    "track-list" -> {
                        val newTracks = getTracks(value)
                        currentTracks = newTracks
                        listeners.sendEvent(EVENT_TRACKS_CHANGED) { listener ->
                            listener.onTracksChanged(currentTracks)
                        }
                    }
                    "video-params/gamma" -> {
                        videoOutputGeneration.incrementAndGet()
                        if (currentSourceGamma != value) {
                            currentTargetGamma = null
                            handler.removeCallbacks(hlgFallbackCheckRunnable)
                        }
                        currentSourceGamma = value
                        updateDynamicHdrHints()
                        refreshVideoOutputState()
                        scheduleVideoOutputRefresh()
                    }
                    "video-params/primaries" -> {
                        currentSourcePrimaries = value
                        emitVideoOutputState()
                    }
                    "video-params/colormatrix" -> {
                        currentSourceColormatrix = value
                        refreshVideoOutputState()
                    }
                    "video-target-params/gamma" -> {
                        videoOutputGeneration.incrementAndGet()
                        currentTargetGamma = value
                        emitVideoOutputState()
                        scheduleHlgFallbackCheck()
                    }
                    "current-vo" -> {
                        if (value.isNotBlank() && value != "null") {
                            videoOutputGeneration.incrementAndGet()
                            currentActiveVo = value
                        }
                        refreshVideoOutputState()
                    }
                }
            } catch (_: Exception) {}
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        handler.post {
            if (isReleased) return@post
            try {
                when (property) {
                    "eof-reached" -> {
                        if (value && isPlayerReady && !isEofHandled) {
                            isEofHandled = true
                            if (currentMediaItemIndex < (internalMediaItems.size - 1)) {
                                if (pauseAtEndOfMediaItems) {
                                    setPlayerStateAndNotifyIfChanged(
                                        playWhenReady = false,
                                        playWhenReadyChangeReason =
                                            PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM,
                                        playbackState = STATE_READY,
                                    )
                                } else {
                                    prepareMediaItem(
                                        currentMediaItemIndex + 1,
                                        forcePlayIndex = true,
                                        transitionReason = MEDIA_ITEM_TRANSITION_REASON_AUTO,
                                    )
                                    play()
                                }
                            } else {
                                setPlayerStateAndNotifyIfChanged(
                                    playWhenReady = false,
                                    playWhenReadyChangeReason =
                                        PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM,
                                    playbackState = STATE_ENDED,
                                )
                                resetInternalState()
                            }
                        }
                    }
                    "paused-for-cache" -> {
                        isPausedForCache = value
                        updateBufferingState()
                    }
                    "core-idle" -> {
                        isCoreIdle = value
                        updateBufferingState()
                    }
                    "seekable" -> isSeekable = value
                }
            } catch (_: Exception) {}
        }
    }

    override fun eventProperty(property: String, value: Long) {
        handler.post {
            if (isReleased) return@post
            try {
                when (property) {
                    "duration" -> {
                        val newDuration = value * C.MILLIS_PER_SECOND
                        if (currentDurationMs != newDuration) {
                            currentDurationMs = newDuration
                        }
                    }
                    "demuxer-cache-time" -> currentCacheTimeMs = value * C.MILLIS_PER_SECOND
                    "dwidth" -> {
                        observedDWidth = value.toInt()
                        checkAndUpdateVideoSize()
                    }
                    "dheight" -> {
                        observedDHeight = value.toInt()
                        checkAndUpdateVideoSize()
                    }
                    "width" -> {
                        observedWidth = value.toInt()
                        checkAndUpdateVideoSize()
                    }
                    "height" -> {
                        observedHeight = value.toInt()
                        checkAndUpdateVideoSize()
                    }
                    "frame-drop-count" -> observedFrameDropCount = value.coerceAtLeast(0L)
                    "decoder-frame-drop-count" ->
                        observedDecoderFrameDropCount = value.coerceAtLeast(0L)
                    "audio-params/channel-count" -> {
                        val channels = value.toInt()
                        if (channels > 0 && channels != currentAudioChannelCount) {
                            currentAudioChannelCount = channels
                            if (
                                isDialogueBoostActive &&
                                    appliedDialogueBoostChannelCount != channels
                            ) {
                                applyDialogueBoostFilter(channels)
                            }
                        }
                    }
                    "playlist-count" -> {
                        listeners.sendEvent(EVENT_TIMELINE_CHANGED) { listener ->
                            listener.onTimelineChanged(
                                timeline,
                                TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED,
                            )
                        }
                    }
                    "playlist-current-pos" -> {
                        if (value < 0) {
                            return@post
                        }
                        val pos = value.toInt()
                        val itemAtPos = internalMediaItems.getOrNull(pos)
                        val targetId = pendingTargetMediaId
                        if (targetId != null) {
                            if (itemAtPos?.mediaId == targetId) {
                                currentMediaItemIndex = pos
                                pendingTargetMediaId = null
                                pendingTransitionReason = MEDIA_ITEM_TRANSITION_REASON_AUTO
                            } else {
                                return@post
                            }
                        } else {
                            currentMediaItemIndex = pos
                            val newMediaItem = currentMediaItem
                            if (oldMediaItem?.mediaId != newMediaItem?.mediaId) {
                                oldMediaItem = newMediaItem
                                val reason = pendingTransitionReason
                                pendingTransitionReason = MEDIA_ITEM_TRANSITION_REASON_AUTO
                                listeners.sendEvent(EVENT_MEDIA_ITEM_TRANSITION) { listener ->
                                    listener.onMediaItemTransition(
                                        newMediaItem,
                                        reason,
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    override fun eventProperty(property: String, value: Double) {
        if (property == "time-pos") {
            if (!isReleased && !isSeekInProgress && value.isFinite() && value >= 0.0) {
                currentPositionMs = (value * C.MILLIS_PER_SECOND).roundToLong()
            }
            return
        }
        handler.post {
            if (isReleased) return@post
            try {
                when (property) {
                    "speed" -> {
                        playbackParameters = playbackParameters.withSpeed(value.toFloat())
                        listeners.sendEvent(EVENT_PLAYBACK_PARAMETERS_CHANGED) { listener ->
                            listener.onPlaybackParametersChanged(playbackParameters)
                        }
                    }
                    "demuxer-cache-duration" -> {
                        currentDemuxerCacheDurationMs =
                            (value * C.MILLIS_PER_SECOND).toLong().coerceAtLeast(0L)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    override fun eventEndFile(reason: Int, error: Int) {
        handler.post {
            if (isReleased) return@post
            try {
                when (reason) {
                    MpvEndFileReason.MPV_END_FILE_REASON_ERROR -> {
                        val errorCode =
                            when (error) {
                                MpvError.MPV_ERROR_LOADING_FAILED ->
                                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
                                MpvError.MPV_ERROR_AO_INIT_FAILED ->
                                    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
                                MpvError.MPV_ERROR_VO_INIT_FAILED ->
                                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                                MpvError.MPV_ERROR_UNKNOWN_FORMAT,
                                MpvError.MPV_ERROR_UNSUPPORTED ->
                                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                                else -> PlaybackException.ERROR_CODE_UNSPECIFIED
                            }
                        val exception =
                            PlaybackException(
                                "mpv end file error: reason=$reason, error=$error",
                                null,
                                errorCode,
                            )
                        playerError = exception
                        listeners.sendEvent(EVENT_PLAYER_ERROR) { listener ->
                            listener.onPlayerError(exception)
                        }
                        setPlayerStateAndNotifyIfChanged(playbackState = STATE_IDLE)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    override fun event(eventId: Int) {
        handler.post {
            if (isReleased) return@post
            try {
                when (eventId) {
                    MpvEvent.MPV_EVENT_START_FILE -> {
                        isEofHandled = false
                        if (!isPlayerReady && initialCommands.isNotEmpty()) {
                            val commandsToRun = initialCommands.toList()
                            initialCommands.clear()
                            for (command in commandsToRun) {
                                mpv.command(command)
                            }
                        }
                    }
                    MpvEvent.MPV_EVENT_FILE_LOADED -> {
                        isSeekable = mpv.getPropertyBoolean("seekable") == true
                        currentDurationMs =
                            (mpv.getPropertyDouble("duration")?.times(C.MILLIS_PER_SECOND))
                                ?.toLong()
                        checkAndUpdateVideoSize()
                    }
                    MpvEvent.MPV_EVENT_VIDEO_RECONFIG -> {
                        checkAndUpdateVideoSize()
                        scheduleVideoOutputRefresh()
                    }
                    MpvEvent.MPV_EVENT_SEEK -> {
                        isSeekInProgress = true
                        currentCacheTimeMs = null
                        currentDemuxerCacheDurationMs = 0L
                        val oldPositionInfo = buildPositionInfo(lastSeekOriginPositionMs)
                        val newPositionInfo =
                            buildPositionInfo(currentPositionMs ?: lastSeekOriginPositionMs)
                        setPlayerStateAndNotifyIfChanged(playbackState = STATE_BUFFERING)
                        listeners.sendEvent(EVENT_POSITION_DISCONTINUITY) { listener ->
                            listener.onPositionDiscontinuity(
                                oldPositionInfo,
                                newPositionInfo,
                                DISCONTINUITY_REASON_SEEK,
                            )
                        }
                    }
                    MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                        checkAndUpdateVideoSize()
                        scheduleVideoOutputRefresh()
                        if (!isPlayerReady) {
                            if (initialSeekTo > 0L) {
                                val seekToMs = initialSeekTo
                                val seekFlags =
                                    if (initialSeekExact || useExactInitialSeek) {
                                        "absolute+exact"
                                    } else {
                                        "absolute"
                                    }
                                lastSeekOriginPositionMs = currentPositionMs ?: 0L
                                initialSeekTo = 0L
                                initialSeekExact = false
                                currentPositionMs = seekToMs
                                isSeekInProgress = true
                                setPlayerStateAndNotifyIfChanged(playbackState = STATE_BUFFERING)
                                mpv.command(
                                    arrayOf(
                                        "seek",
                                        "${seekToMs.toDouble().div(C.MILLIS_PER_SECOND)}",
                                        seekFlags,
                                    ),
                                )
                                return@post
                            }
                            isPlayerReady = true
                            val preciseReadySec = runCatching {
                                mpv.getPropertyDouble("time-pos")
                            }
                                .getOrNull()
                            if (
                                preciseReadySec != null &&
                                    preciseReadySec.isFinite() &&
                                    preciseReadySec >= 0.0
                            ) {
                                currentPositionMs =
                                    (preciseReadySec * C.MILLIS_PER_SECOND).roundToLong()
                            }
                            if (
                                playWhenReady &&
                                    playbackSuppressionReason == PLAYBACK_SUPPRESSION_REASON_NONE
                            ) {
                                Timber.d("Starting playback...")
                                if (handleAudioFocus) {
                                    val res =
                                        AudioManagerCompat.requestAudioFocus(
                                            audioManager,
                                            audioFocusRequest,
                                        )
                                    if (res != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                                        mpv.setPropertyBoolean("pause", true)
                                        setPlayerStateAndNotifyIfChanged(
                                            playWhenReady = false,
                                            playWhenReadyChangeReason =
                                                PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                                        )
                                    } else {
                                        mpv.setPropertyBoolean("pause", false)
                                    }
                                } else {
                                    mpv.setPropertyBoolean("pause", false)
                                }
                            } else {
                                mpv.setPropertyBoolean("pause", true)
                            }
                            isSeekInProgress = false
                            isPausedForCache = mpv.getPropertyBoolean("paused-for-cache") == true
                            isCoreIdle = mpv.getPropertyBoolean("core-idle") == true
                            setResizeMode(currentResizeMode)
                            updateBufferingState()
                            for (videoListener in videoListeners) {
                                videoListener.onRenderedFirstFrame()
                            }
                        } else {
                            val preciseSec = runCatching {
                                mpv.getPropertyDouble("time-pos")
                            }
                                .getOrNull()
                            if (preciseSec != null && preciseSec.isFinite() && preciseSec >= 0.0) {
                                currentPositionMs = (preciseSec * C.MILLIS_PER_SECOND).roundToLong()
                            }
                            isSeekInProgress = false
                            isPausedForCache = mpv.getPropertyBoolean("paused-for-cache") == true
                            isCoreIdle = mpv.getPropertyBoolean("core-idle") == true
                            updateBufferingState()
                        }
                    }
                    else -> Unit
                }
            } catch (_: Exception) {}
        }
    }

    private fun setPlayerStateAndNotifyIfChanged(
        playWhenReady: Boolean = getPlayWhenReady(),
        @Player.PlayWhenReadyChangeReason
        playWhenReadyChangeReason: Int = PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
        @Player.State playbackState: Int = getPlaybackState(),
        @Player.PlaybackSuppressionReason
        playbackSuppressionReason: Int = getPlaybackSuppressionReason(),
    ) {
        val wasPlaying = isPlaying
        if (playbackState != getPlaybackState()) {
            this.playbackState = playbackState
            listeners.queueEvent(EVENT_PLAYBACK_STATE_CHANGED) { listener ->
                listener.onPlaybackStateChanged(playbackState)
            }
        }
        if (playWhenReady != getPlayWhenReady()) {
            this.currentPlayWhenReady = playWhenReady
            listeners.queueEvent(EVENT_PLAY_WHEN_READY_CHANGED) { listener ->
                listener.onPlayWhenReadyChanged(playWhenReady, playWhenReadyChangeReason)
            }
        }
        if (playbackSuppressionReason != getPlaybackSuppressionReason()) {
            this.playbackSuppressionReason = playbackSuppressionReason
            listeners.queueEvent(EVENT_PLAYBACK_SUPPRESSION_REASON_CHANGED) { listener ->
                listener.onPlaybackSuppressionReasonChanged(playbackSuppressionReason)
            }
        }
        if (wasPlaying != isPlaying) {
            listeners.queueEvent(EVENT_IS_PLAYING_CHANGED) { listener ->
                listener.onIsPlayingChanged(isPlaying)
            }
        }
        listeners.flushEvents()
    }

    private fun updateBufferingState() {
        if (
            !isPlayerReady ||
                isEofHandled ||
                playbackState == STATE_IDLE ||
                playbackState == STATE_ENDED
        ) {
            return
        }
        val shouldBuffer =
            isSeekInProgress ||
                isPausedForCache ||
                (currentPlayWhenReady &&
                    playbackSuppressionReason == PLAYBACK_SUPPRESSION_REASON_NONE &&
                    isCoreIdle)
        setPlayerStateAndNotifyIfChanged(
            playbackState = if (shouldBuffer) STATE_BUFFERING else STATE_READY,
        )
        if (!shouldBuffer) {
            scheduleHlgFallbackCheck()
        }
    }

    /**
     * Select a Track or disable a [MPVTrackType] in the current player.
     *
     * @param trackType The [MPVTrackType]
     * @param id Id to select or [C.INDEX_UNSET] to disable [MPVTrackType]
     * @return true if the track is or was already selected
     */
    private fun selectTrack(trackType: MPVTrackType, id: String) {
        val cleanId = if (id.startsWith("external_")) id.removePrefix("external_") else id
        mpv.setPropertyString(trackType.type, cleanId)
    }

    // Timeline wrapper
    private val timeline: Timeline =
        object : Timeline() {
            /** Returns the number of windows in the timeline. */
            override fun getWindowCount(): Int {
                return internalMediaItems.size
            }

            /**
             * Populates a [Timeline.Window] with data for the window at the specified index.
             *
             * @param windowIndex The index of the window.
             * @param window The [Timeline.Window] to populate. Must not be null.
             * @param defaultPositionProjectionUs A duration into the future that the populated
             *   window's default start position should be projected.
             * @return The populated [Timeline.Window], for convenience.
             */
            override fun getWindow(
                windowIndex: Int,
                window: Window,
                defaultPositionProjectionUs: Long,
            ): Window {
                val currentMediaItem =
                    internalMediaItems.getOrNull(windowIndex) ?: MediaItem.Builder().build()
                return window.set(
                    /* uid = */ windowIndex,
                    /* mediaItem = */ currentMediaItem,
                    /* manifest = */ null,
                    /* presentationStartTimeMs = */ C.TIME_UNSET,
                    /* windowStartTimeMs = */ C.TIME_UNSET,
                    /* elapsedRealtimeEpochOffsetMs = */ C.TIME_UNSET,
                    /* isSeekable = */ isSeekable,
                    /* isDynamic = */ false,
                    /* liveConfiguration = */ currentMediaItem.liveConfiguration,
                    /* defaultPositionUs = */ 0,
                    /* durationUs = */ Util.msToUs(currentDurationMs ?: C.TIME_UNSET),
                    /* firstPeriodIndex = */ windowIndex,
                    /* lastPeriodIndex = */ windowIndex,
                    /* positionInFirstPeriodUs = */ 0,
                )
            }

            /** Returns the number of periods in the timeline. */
            override fun getPeriodCount(): Int {
                return internalMediaItems.size
            }

            /**
             * Populates a [Timeline.Period] with data for the period at the specified index.
             *
             * @param periodIndex The index of the period.
             * @param period The [Timeline.Period] to populate. Must not be null.
             * @param setIds Whether [Timeline.Period.id] and [Timeline.Period.uid] should be
             *   populated. If false, the fields will be set to null. The caller should pass false
             *   for efficiency reasons unless the fields are required.
             * @return The populated [Timeline.Period], for convenience.
             */
            override fun getPeriod(periodIndex: Int, period: Period, setIds: Boolean): Period {
                return period.set(
                    periodIndex,
                    periodIndex,
                    periodIndex,
                    Util.msToUs(currentDurationMs ?: C.TIME_UNSET),
                    0,
                    AdPlaybackState.NONE,
                    false,
                )
            }

            /**
             * Returns the index of the period identified by its unique [Timeline.Period.uid], or
             * [ ][C.INDEX_UNSET] if the period is not in the timeline.
             *
             * @param uid A unique identifier for a period.
             * @return The index of the period, or [C.INDEX_UNSET] if the period was not found.
             */
            override fun getIndexOfPeriod(uid: Any): Int {
                return uid as? Int ?: C.INDEX_UNSET
            }

            /**
             * Returns the unique id of the period at the specified index.
             *
             * @param periodIndex The index of the period.
             * @return The unique id of the period.
             */
            override fun getUidOfPeriod(periodIndex: Int): Any {
                return periodIndex
            }
        }

    // AudioFocus
    private fun restoreDuckedVolumeIfNeeded() {
        if (isDuckedForAudioFocus) {
            isDuckedForAudioFocus = false
            mpv.command(arrayOf("multiply", "volume", "${1f / AUDIO_FOCUS_DUCKING}"))
        }
    }

    override fun onAudioFocusChange(focusChange: Int) {
        if (isReleased) return
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                restoreDuckedVolumeIfNeeded()
                if (
                    currentPlayWhenReady ||
                        playbackSuppressionReason != PLAYBACK_SUPPRESSION_REASON_NONE
                ) {
                    setPlayerStateAndNotifyIfChanged(
                        playWhenReady = false,
                        playWhenReadyChangeReason = PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                        playbackSuppressionReason = PLAYBACK_SUPPRESSION_REASON_NONE,
                    )
                    mpv.setPropertyBoolean("pause", true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (currentPlayWhenReady) {
                    setPlayerStateAndNotifyIfChanged(
                        playbackSuppressionReason =
                            PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS,
                    )
                    mpv.setPropertyBoolean("pause", true)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (isPlaying && !isDuckedForAudioFocus) {
                    isDuckedForAudioFocus = true
                    mpv.command(arrayOf("multiply", "volume", "$AUDIO_FOCUS_DUCKING"))
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                restoreDuckedVolumeIfNeeded()
                if (
                    playbackSuppressionReason ==
                        PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
                ) {
                    setPlayerStateAndNotifyIfChanged(
                        playbackSuppressionReason = PLAYBACK_SUPPRESSION_REASON_NONE,
                    )
                    if (currentPlayWhenReady && isPlayerReady) {
                        mpv.setPropertyBoolean("pause", false)
                        updateBufferingState()
                    }
                }
            }
        }
    }

    // Player implementation.
    /**
     * Returns the [Looper] associated with the application thread that's used to access the player
     * and on which player events are received.
     */
    override fun getApplicationLooper(): Looper {
        return context.mainLooper
    }

    /**
     * Registers a listener to receive all events from the player.
     *
     * @param listener The listener to register.
     */
    override fun addListener(listener: Player.Listener) {
        listeners.add(listener)
        videoListeners.add(listener)
    }

    /**
     * Unregister a listener registered through [.addListener]. The listener will no longer receive
     * player events.
     *
     * @param listener The listener to unregister.
     */
    override fun removeListener(listener: Player.Listener) {
        listeners.remove(listener)
        videoListeners.remove(listener)
    }

    /**
     * Clears the playlist and adds the specified [MediaItems][MediaItem].
     *
     * @param mediaItems The new [MediaItems][MediaItem].
     * @param resetPosition Whether the playback position should be reset to the default position in
     *   the first [Timeline.Window]. If false, playback will start from the position defined by
     *   [.getCurrentWindowIndex] and [.getCurrentPosition].
     */
    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
        setMediaItems(
            mediaItems = mediaItems,
            startWindowIndex = if (resetPosition) 0 else currentMediaItemIndex,
            startPositionMs = if (resetPosition) 0L else C.TIME_UNSET,
        )
    }

    /**
     * Clears the playlist and adds the specified [MediaItems][MediaItem].
     *
     * @param mediaItems The new [MediaItems][MediaItem].
     * @param startWindowIndex The window index to start playback from. If [C.INDEX_UNSET] is
     *   passed, the current position is not reset.
     * @param startPositionMs The position in milliseconds to start playback from. If
     *   [ ][C.TIME_UNSET] is passed, the default position of the given window is used. In any case,
     *   if `startWindowIndex` is set to [C.INDEX_UNSET], this parameter is ignored and the position
     *   is not reset at all.
     * @throws androidx.media3.common.IllegalSeekPositionException If the provided
     *   `startWindowIndex` is not within the bounds of the list of media items.
     */
    override fun setMediaItems(
        mediaItems: MutableList<MediaItem>,
        startWindowIndex: Int,
        startPositionMs: Long,
    ) {
        mpv.command(arrayOf("stop"))
        internalMediaItems = mediaItems.toMutableList()
        val resolvedIndex =
            if (internalMediaItems.isEmpty()) {
                0
            } else {
                (if (startWindowIndex == C.INDEX_UNSET) 0 else startWindowIndex).coerceIn(
                    0,
                    internalMediaItems.lastIndex,
                )
            }
        initialIndex = resolvedIndex
        initialSeekTo =
            if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs.coerceAtLeast(0L)
        currentMediaItemIndex = resolvedIndex
        currentTracks = Tracks.EMPTY
        pendingTargetMediaId =
            internalMediaItems.getOrNull(resolvedIndex)?.mediaId?.takeIf { it.isNotEmpty() }
        pendingTransitionReason = MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED
        resetInternalState()
        listeners.sendEvent(EVENT_TIMELINE_CHANGED) { listener ->
            listener.onTimelineChanged(timeline, TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
        }
        val newMediaItem = currentMediaItem
        if (internalMediaItems.isNotEmpty()) {
            oldMediaItem = newMediaItem
            listeners.sendEvent(EVENT_MEDIA_ITEM_TRANSITION) { listener ->
                listener.onMediaItemTransition(
                    newMediaItem,
                    MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
                )
            }
        } else {
            oldMediaItem = null
        }
    }

    /**
     * Adds a list of media items at the given index of the playlist.
     *
     * @param index The index at which to add the media items. If the index is larger than the size
     *   of the playlist, the media items are added to the end of the playlist.
     * @param mediaItems The [MediaItems][MediaItem] to add.
     */
    override fun addMediaItems(index: Int, mediaItems: MutableList<MediaItem>) {
        if (isReleased) return
        val safeIndex = index.coerceIn(0, internalMediaItems.size)
        val isAppend = safeIndex >= internalMediaItems.size
        internalMediaItems.addAll(safeIndex, mediaItems)
        if (!isAppend && safeIndex <= currentMediaItemIndex) {
            currentMediaItemIndex += mediaItems.size
        }
        mediaItems.forEachIndexed { offset, mediaItem ->
            val uri = mediaItem.localConfiguration?.uri?.toString() ?: return@forEachIndexed
            val command =
                if (isAppend) {
                    arrayOf(
                        "loadfile",
                        uri,
                        "append",
                    )
                } else {
                    arrayOf(
                        "loadfile",
                        uri,
                        "insert-at",
                        (safeIndex + offset).toString(),
                    )
                }
            mpv.command(command)
        }
        listeners.sendEvent(EVENT_TIMELINE_CHANGED) { listener ->
            listener.onTimelineChanged(
                timeline,
                TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED,
            )
        }
    }

    /**
     * Moves the media item range to the new index.
     *
     * @param fromIndex The start of the range to move.
     * @param toIndex The first item not to be included in the range (exclusive).
     * @param newIndex The new index of the first media item of the range. If the new index is
     *   larger than the size of the remaining playlist after removing the range, the range is moved
     *   to the end of the playlist.
     */
    override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
        if (isReleased) return
        val safeFrom = fromIndex.coerceIn(0, internalMediaItems.size)
        val safeTo = toIndex.coerceIn(safeFrom, internalMediaItems.size)
        if (safeFrom >= safeTo) return
        val moving = mutableListOf<MediaItem>()
        for (i in (safeTo - 1) downTo safeFrom) {
            moving.add(0, internalMediaItems.removeAt(i))
            mpv.command(arrayOf("playlist-remove", i.toString()))
        }
        val safeNewIndex = newIndex.coerceIn(0, internalMediaItems.size)
        val isAppend = safeNewIndex >= internalMediaItems.size
        internalMediaItems.addAll(safeNewIndex, moving)
        moving.forEachIndexed { offset, mediaItem ->
            val command =
                if (isAppend) {
                    arrayOf(
                        "loadfile",
                        "${mediaItem.localConfiguration?.uri}",
                        "append",
                    )
                } else {
                    arrayOf(
                        "loadfile",
                        "${mediaItem.localConfiguration?.uri}",
                        "insert-at",
                        (safeNewIndex + offset).toString(),
                    )
                }
            mpv.command(command)
        }
        listeners.sendEvent(EVENT_TIMELINE_CHANGED) { listener ->
            listener.onTimelineChanged(
                timeline,
                TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED,
            )
        }
    }

    override fun replaceMediaItems(
        fromIndex: Int,
        toIndex: Int,
        mediaItems: MutableList<MediaItem>,
    ) {
        removeMediaItems(fromIndex, toIndex)
        addMediaItems(fromIndex, mediaItems)
    }

    /**
     * Removes a range of media items from the playlist.
     *
     * @param fromIndex The first item to be removed.
     * @param toIndex The first item not to be removed (exclusive).
     */
    override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
        if (isReleased) return
        val safeFrom = fromIndex.coerceIn(0, internalMediaItems.size)
        val safeTo = toIndex.coerceIn(safeFrom, internalMediaItems.size)
        for (i in (safeTo - 1) downTo safeFrom) {
            internalMediaItems.removeAt(i)
            mpv.command(arrayOf("playlist-remove", i.toString()))
        }
        listeners.sendEvent(EVENT_TIMELINE_CHANGED) { listener ->
            listener.onTimelineChanged(
                timeline,
                TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED,
            )
        }
    }

    /**
     * Returns the player's currently available [Commands].
     *
     * The returned [Commands] will also be provided to
     * [ ][Player.Listener.onAvailableCommandsChanged] to get an update when the available commands
     * change.
     *
     * Executing a command that is not available (for which [ ][isCommandAvailable] returns `false`)
     * will lead to an [IllegalStateException] or [ ][UnsupportedOperationException] or will
     * generate a [.getPlayerError] player error}.
     *
     * [.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM] and [.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM] are unavailable
     * if there is no such [MediaItem].
     *
     * @return The currently available [Commands].
     * @see Player.Listener.onAvailableCommandsChanged
     */
    override fun getAvailableCommands(): Commands {
        return Commands.Builder()
            .addAll(permanentAvailableCommands)
            .addIf(COMMAND_SEEK_TO_DEFAULT_POSITION, !isPlayingAd)
            .addIf(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, isCurrentMediaItemSeekable && !isPlayingAd)
            .addIf(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, hasPreviousMediaItem() && !isPlayingAd)
            .addIf(
                COMMAND_SEEK_TO_PREVIOUS,
                !currentTimeline.isEmpty &&
                    (hasPreviousMediaItem() ||
                        !isCurrentMediaItemLive ||
                        isCurrentMediaItemSeekable) &&
                    !isPlayingAd,
            )
            .addIf(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, hasNextMediaItem() && !isPlayingAd)
            .addIf(
                COMMAND_SEEK_TO_NEXT,
                !currentTimeline.isEmpty &&
                    (hasNextMediaItem() || (isCurrentMediaItemLive && isCurrentMediaItemDynamic)) &&
                    !isPlayingAd,
            )
            .addIf(COMMAND_SEEK_TO_MEDIA_ITEM, !isPlayingAd)
            .addIf(COMMAND_SEEK_BACK, isCurrentMediaItemSeekable && !isPlayingAd)
            .addIf(COMMAND_SEEK_FORWARD, isCurrentMediaItemSeekable && !isPlayingAd)
            .build()
    }

    private fun buildPositionInfo(positionMs: Long): Player.PositionInfo {
        val safePositionMs = positionMs.coerceAtLeast(0L)
        return Player.PositionInfo(
            currentMediaItemIndex,
            currentMediaItemIndex,
            currentMediaItem,
            currentMediaItemIndex,
            currentMediaItemIndex,
            safePositionMs,
            safePositionMs,
            C.INDEX_UNSET,
            C.INDEX_UNSET,
        )
    }

    private fun resetInternalState(preserveDuration: Boolean = false) {
        isPlayerReady = false
        isSeekable = false
        isEofHandled = false
        isPausedForCache = false
        isCoreIdle = true
        isSeekInProgress = false
        initialSeekExact = false
        playerError = null
        playbackState = STATE_IDLE
        currentPositionMs = null
        lastSeekOriginPositionMs = 0L
        observedDWidth = null
        observedDHeight = null
        observedWidth = null
        observedHeight = null
        observedFrameDropCount = 0L
        observedDecoderFrameDropCount = 0L
        if (!preserveDuration) {
            currentDurationMs = null
        }
        currentCacheTimeMs = null
        currentDemuxerCacheDurationMs = null
        initialCommands.clear()
        loadedSubtitlePaths.clear()
        handler.removeCallbacks(refreshVideoOutputRunnable)
        handler.removeCallbacks(hlgFallbackCheckRunnable)
        videoOutputGeneration.incrementAndGet()
        currentSourceGamma = null
        currentSourcePrimaries = null
        currentSourceColormatrix = null
        currentTargetGamma = null
        emitVideoOutputState()
        if (!isReleased) {
            mpv.setPropertyDouble("sub-delay", 0.0)
        }
    }

    /** Prepares the player. */
    override fun prepare() {
        playerError = null
        if (internalMediaItems.isEmpty()) return
        setPlayerStateAndNotifyIfChanged(playbackState = STATE_BUFFERING)
        // Append all items instead of replacing index 0 so mpv does not start loading index 0
        // before jumping to initialIndex.
        internalMediaItems.forEach { mediaItem ->
            mpv.command(
                arrayOf(
                    "loadfile",
                    "${mediaItem.localConfiguration?.uri}",
                    "append",
                ),
            )
        }
        prepareMediaItem(
            initialIndex,
            forcePlayIndex = true,
            transitionReason = MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED,
        )
    }

    /**
     * Returns the current [playback state][Player.State] of the player.
     *
     * @return The current [playback state][Player.State].
     * @see Player.Listener.onPlaybackStateChanged
     */
    override fun getPlaybackState(): Int {
        return playbackState
    }

    /**
     * Returns the reason why playback is suppressed even though [.getPlayWhenReady] is `true`, or
     * [.PLAYBACK_SUPPRESSION_REASON_NONE] if playback is not suppressed.
     *
     * @return The current [playback suppression reason][Player.PlaybackSuppressionReason].
     * @see Player.Listener.onPlaybackSuppressionReasonChanged
     */
    override fun getPlaybackSuppressionReason(): Int {
        return playbackSuppressionReason
    }

    /**
     * Returns the error that caused playback to fail. This is the same error that will have been
     * reported via [Player.Listener.onPlayerError] at the time of failure. It can be queried using
     * this method until the player is re-prepared.
     *
     * Note that this method will always return `null` if [.getPlaybackState] is not [.STATE_IDLE].
     *
     * @return The error, or null.
     * @see Player.Listener.onPlayerError
     */
    override fun getPlayerError(): PlaybackException? {
        return playerError
    }

    /**
     * Sets whether playback should proceed when [.getPlaybackState] == [.STATE_READY].
     *
     * If the player is already in the ready state then this method pauses and resumes playback.
     *
     * @param playWhenReady Whether playback should proceed when ready.
     * @see Player.Listener.onPlayWhenReadyChanged
     */
    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (!playWhenReady) {
            if (
                currentPlayWhenReady != false ||
                    playbackSuppressionReason != PLAYBACK_SUPPRESSION_REASON_NONE
            ) {
                setPlayerStateAndNotifyIfChanged(
                    playWhenReady = false,
                    playWhenReadyChangeReason = PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                    playbackSuppressionReason = PLAYBACK_SUPPRESSION_REASON_NONE,
                )
            }
            if (isPlayerReady) {
                mpv.setPropertyBoolean("pause", true)
                updateBufferingState()
            }
            return
        }

        if (isPlayerReady) {
            val focusGranted =
                if (handleAudioFocus) {
                    AudioManagerCompat.requestAudioFocus(audioManager, audioFocusRequest) ==
                        AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                } else {
                    true
                }
            if (focusGranted) {
                restoreDuckedVolumeIfNeeded()
                if (
                    !currentPlayWhenReady ||
                        playbackSuppressionReason != PLAYBACK_SUPPRESSION_REASON_NONE
                ) {
                    setPlayerStateAndNotifyIfChanged(
                        playWhenReady = true,
                        playWhenReadyChangeReason = PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                        playbackSuppressionReason = PLAYBACK_SUPPRESSION_REASON_NONE,
                    )
                }
                mpv.setPropertyBoolean("pause", false)
            } else {
                mpv.setPropertyBoolean("pause", true)
                if (
                    currentPlayWhenReady ||
                        playbackSuppressionReason != PLAYBACK_SUPPRESSION_REASON_NONE
                ) {
                    setPlayerStateAndNotifyIfChanged(
                        playWhenReady = false,
                        playWhenReadyChangeReason = PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                        playbackSuppressionReason = PLAYBACK_SUPPRESSION_REASON_NONE,
                    )
                }
            }
        } else {
            val nextState =
                if (internalMediaItems.isNotEmpty() && playbackState == STATE_IDLE) {
                    STATE_BUFFERING
                } else {
                    playbackState
                }
            if (
                !currentPlayWhenReady ||
                    nextState != playbackState ||
                    playbackSuppressionReason != PLAYBACK_SUPPRESSION_REASON_NONE
            ) {
                setPlayerStateAndNotifyIfChanged(
                    playWhenReady = true,
                    playWhenReadyChangeReason = PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
                    playbackState = nextState,
                    playbackSuppressionReason = PLAYBACK_SUPPRESSION_REASON_NONE,
                )
            }
        }
    }

    /**
     * Whether playback will proceed when [.getPlaybackState] == [.STATE_READY].
     *
     * @return Whether playback will proceed when ready.
     * @see Player.Listener.onPlayWhenReadyChanged
     */
    override fun getPlayWhenReady(): Boolean {
        return currentPlayWhenReady
    }

    /**
     * Sets the [Player.RepeatMode] to be used for playback.
     *
     * @param repeatMode The repeat mode.
     * @see Player.Listener.onRepeatModeChanged
     */
    override fun setRepeatMode(repeatMode: Int) {
        this.repeatMode = repeatMode
        when (repeatMode) {
            REPEAT_MODE_OFF -> {
                mpv.setOptionString("loop-file", "no")
                mpv.setOptionString("loop-playlist", "no")
            }
            REPEAT_MODE_ONE -> {
                mpv.setOptionString("loop-file", "inf")
                mpv.setOptionString("loop-playlist", "no")
            }
            REPEAT_MODE_ALL -> {
                mpv.setOptionString("loop-file", "no")
                mpv.setOptionString("loop-playlist", "inf")
            }
        }
    }

    /**
     * Returns the current [Player.RepeatMode] used for playback.
     *
     * @return The current repeat mode.
     * @see Player.Listener.onRepeatModeChanged
     */
    override fun getRepeatMode(): Int {
        return repeatMode
    }

    /**
     * Sets whether shuffling of media items is enabled of not.
     *
     * @param shuffleModeEnabled Whether shuffling is enabled.
     * @see Player.Listener.onShuffleModeEnabledChanged
     */
    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        TODO("Not yet implemented")
    }

    /**
     * Returns whether shuffling of media items is enabled.
     *
     * @see Player.Listener.onShuffleModeEnabledChanged
     */
    override fun getShuffleModeEnabled(): Boolean {
        return false
    }

    override fun isLoading(): Boolean {
        return playbackState == STATE_BUFFERING
    }

    /**
     * Seeks to a position specified in milliseconds in the specified window.
     *
     * @param mediaItemIndex The index of the window.
     * @param positionMs The seek position in the specified window, or [C.TIME_UNSET] to seek to the
     *   window's default position.
     * @param seekCommand The {@link Player.Command} used to trigger the seek.
     * @param isRepeatingCurrentItem Whether this seeks repeats the current item.
     * @throws androidx.media3.common.IllegalSeekPositionException If the player has a non-empty
     *   timeline and the provided `windowIndex` is not within the bounds of the current timeline.
     */
    override fun seekTo(
        mediaItemIndex: Int,
        positionMs: Long,
        @Player.Command seekCommand: Int,
        isRepeatingCurrentItem: Boolean,
    ) {
        if (mediaItemIndex == currentMediaItemIndex) {
            val seekTo = if (positionMs != C.TIME_UNSET) positionMs else initialSeekTo
            initialSeekTo =
                if (isPlayerReady) {
                    if (seekTo > 0L || positionMs != C.TIME_UNSET) {
                        lastSeekOriginPositionMs = currentPositionMs ?: 0L
                        isSeekInProgress = true
                        currentPositionMs = seekTo
                        currentCacheTimeMs = null
                        currentDemuxerCacheDurationMs = 0L
                        setPlayerStateAndNotifyIfChanged(playbackState = STATE_BUFFERING)
                        mpv.command(
                            arrayOf(
                                "seek",
                                "${seekTo.toDouble().div(C.MILLIS_PER_SECOND)}",
                                "absolute",
                            ),
                        )
                    }
                    0L
                } else {
                    currentPositionMs = seekTo
                    initialSeekExact = false
                    seekTo
                }
        } else {
            prepareMediaItem(
                mediaItemIndex,
                forcePlayIndex = true,
                transitionReason = MEDIA_ITEM_TRANSITION_REASON_SEEK,
            )
            play()
        }
    }

    /** Controls whether initial seeks before playback starts use frame-exact precision. */
    fun setInitialSeekExact(exact: Boolean) {
        useExactInitialSeek = exact
    }

    /** Seeks to [positionMs] with frame-exact `absolute+exact` precision for SyncPlay. */
    fun seekToExact(positionMs: Long) {
        if (isReleased) return
        val clampedMs = positionMs.coerceAtLeast(0L)
        if (isPlayerReady) {
            lastSeekOriginPositionMs = currentPositionMs ?: 0L
            isSeekInProgress = true
            initialSeekTo = 0L
            initialSeekExact = false
            currentPositionMs = clampedMs
            currentCacheTimeMs = null
            currentDemuxerCacheDurationMs = 0L
            setPlayerStateAndNotifyIfChanged(playbackState = STATE_BUFFERING)
            mpv.command(
                arrayOf(
                    "seek",
                    "${clampedMs.toDouble().div(C.MILLIS_PER_SECOND)}",
                    "absolute+exact",
                ),
            )
        } else {
            currentPositionMs = clampedMs
            initialSeekTo = clampedMs
            initialSeekExact = true
        }
    }

    private fun prepareMediaItem(
        index: Int,
        forcePlayIndex: Boolean = false,
        transitionReason: Int = MEDIA_ITEM_TRANSITION_REASON_SEEK,
    ) {
        internalMediaItems.getOrNull(index)?.let { mediaItem ->
            val isSameMediaItem =
                mediaItem.mediaId.isNotEmpty() && mediaItem.mediaId == oldMediaItem?.mediaId
            resetInternalState(preserveDuration = isSameMediaItem)
            mediaItem.localConfiguration?.subtitleConfigurations?.forEach { subtitle ->
                val uriStr = "${subtitle.uri}"
                if (loadedSubtitlePaths.add(uriStr)) {
                    initialCommands.add(
                        arrayOf(
                            /* command= */ "sub-add",
                            /* url= */ uriStr,
                            /* flags= */ "auto",
                            /* title= */ "${subtitle.label}",
                            /* lang= */ "${subtitle.language}",
                        ),
                    )
                }
            }
            if (isDialogueBoostActive) {
                initialCommands.add(arrayOf("af", "remove", "@dialogue_boost"))
                initialCommands.add(
                    arrayOf("af", "add", buildDialogueBoostFilter(currentAudioChannelCount)),
                )
                appliedDialogueBoostChannelCount = currentAudioChannelCount
            }
            val indexChanged = currentMediaItemIndex != index
            currentMediaItemIndex = index
            currentTracks = Tracks.EMPTY
            pendingTargetMediaId = mediaItem.mediaId.takeIf { it.isNotEmpty() }
            pendingTransitionReason = transitionReason
            if (forcePlayIndex || indexChanged) {
                mpv.command(arrayOf("playlist-play-index", "$index"))
            }
            if (oldMediaItem?.mediaId != mediaItem.mediaId) {
                oldMediaItem = mediaItem
                listeners.sendEvent(EVENT_MEDIA_ITEM_TRANSITION) { listener ->
                    listener.onMediaItemTransition(mediaItem, transitionReason)
                }
            }
            setPlayerStateAndNotifyIfChanged(playbackState = STATE_BUFFERING)
        }
    }

    override fun getSeekBackIncrement(): Long {
        return seekBackIncrement
    }

    override fun getSeekForwardIncrement(): Long {
        return seekForwardIncrement
    }

    override fun getMaxSeekToPreviousPosition(): Long {
        return C.DEFAULT_MAX_SEEK_TO_PREVIOUS_POSITION_MS
    }

    /**
     * Attempts to set the playback parameters. Passing [PlaybackParameters.DEFAULT] resets the
     * player to the default, which means there is no speed or pitch adjustment.
     *
     * Playback parameters changes may cause the player to buffer.
     * [ ][Player.Listener.onPlaybackParametersChanged] will be called whenever the currently active
     * playback parameters change.
     *
     * @param playbackParameters The playback parameters.
     */
    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        if (getPlaybackParameters().speed != playbackParameters.speed) {
            mpv.setPropertyDouble("speed", playbackParameters.speed.toDouble())
        }
    }

    /**
     * Returns the currently active playback parameters.
     *
     * @see Player.Listener.onPlaybackParametersChanged
     */
    override fun getPlaybackParameters(): PlaybackParameters {
        return playbackParameters
    }

    override fun stop() {
        mpv.command(arrayOf("stop", "keep-playlist"))
    }

    /**
     * Releases the player. This method must be called when the player is no longer required. The
     * player must not be used after calling this method.
     */
    override fun release() {
        if (isReleased) return
        isReleased = true

        if (handleAudioFocus) {
            try {
                AudioManagerCompat.abandonAudioFocusRequest(audioManager, audioFocusRequest)
            } catch (_: Exception) {}
        }
        isDuckedForAudioFocus = false
        playbackSuppressionReason = PLAYBACK_SUPPRESSION_REASON_NONE
        resetInternalState()
        handler.removeCallbacksAndMessages(null)
        _videoOutputState.value =
            MpvVideoOutputState(
                activeVo = currentActiveVo,
                outputMode = MpvHdrOutputMode.SDR,
            )
        // Remove the surface callbacks before destroying mpv.
        currentSurfaceView?.holder?.removeCallback(surfaceHolder)
        currentSurfaceView = null
        // Pure Java: removes this from the observer list, no libmpv call.
        mpvLib.removeObserver(this)
        // destroy() waits for mpv's core to quit, and a core stuck on a wedged decoder or a dead
        // connection never does. It runs on the mpv thread, after the calls queued before it, and
        // this returns at once.
        calls.close { mpvLib.destroy() }
    }

    override fun getCurrentTracks(): Tracks {
        return currentTracks
    }

    override fun getTrackSelectionParameters(): TrackSelectionParameters {
        return trackSelectionParameters
    }

    override fun setTrackSelectionParameters(parameters: TrackSelectionParameters) {
        trackSelectionParameters = parameters

        // Disabled track types
        val disabledTrackTypes =
            parameters.disabledTrackTypes.map { MPVTrackType.fromMedia3TrackType(it) }

        // Overrides
        val notOverriddenTypes =
            mutableSetOf(MPVTrackType.VIDEO, MPVTrackType.AUDIO, MPVTrackType.SUBTITLE)
        for ((key) in parameters.overrides) {
            val trackType = MPVTrackType.fromMedia3TrackType(key.type)
            notOverriddenTypes.remove(trackType)
            val id = key.getFormat(0).id ?: continue

            selectTrack(trackType, id)
        }
        for (notOverriddenType in notOverriddenTypes) {
            if (notOverriddenType in disabledTrackTypes) {
                selectTrack(notOverriddenType, "no")
            } else {
                selectTrack(notOverriddenType, "auto")
            }
        }
    }

    /**
     * Returns the current combined [MediaMetadata], or [MediaMetadata.EMPTY] if not supported.
     *
     * This [MediaMetadata] is a combination of the [MediaItem.mediaMetadata] and the static and
     * dynamic metadata sourced from [Player.Listener.onMediaMetadataChanged].
     */
    override fun getMediaMetadata(): MediaMetadata {
        return MediaMetadata.EMPTY
    }

    override fun getPlaylistMetadata(): MediaMetadata {
        return MediaMetadata.EMPTY
    }

    override fun setPlaylistMetadata(mediaMetadata: MediaMetadata) {
        TODO("Not yet implemented")
    }

    /**
     * Returns the current [Timeline]. Never null, but may be empty.
     *
     * @see Player.Listener.onTimelineChanged
     */
    override fun getCurrentTimeline(): Timeline {
        return timeline
    }

    /** Returns the index of the period currently being played. */
    override fun getCurrentPeriodIndex(): Int {
        return currentMediaItemIndex
    }

    override fun getCurrentMediaItemIndex(): Int {
        return currentMediaItemIndex
    }

    /**
     * Returns the duration of the current content window or ad in milliseconds, or
     * [ ][C.TIME_UNSET] if the duration is not known.
     */
    override fun getDuration(): Long {
        return timeline.getWindow(currentMediaItemIndex, window).durationMs
    }

    /**
     * Returns the playback position in the current content window or ad, in milliseconds, or the
     * prospective position in milliseconds if the [current timeline][.getCurrentTimeline] is empty.
     */
    override fun getCurrentPosition(): Long {
        return currentPositionMs ?: if (initialSeekTo > 0L) initialSeekTo else C.TIME_UNSET
    }

    /**
     * Returns an estimate of the position in the current content window or ad up to which data is
     * buffered, in milliseconds.
     */
    override fun getBufferedPosition(): Long {
        val pos = if (contentPosition == C.TIME_UNSET) 0L else contentPosition
        return currentCacheTimeMs ?: currentDemuxerCacheDurationMs?.let { pos + it } ?: pos
    }

    /**
     * Returns an estimate of the total buffered duration from the current position, in
     * milliseconds. This includes pre-buffered data for subsequent ads and windows.
     */
    override fun getTotalBufferedDuration(): Long {
        val pos = if (contentPosition == C.TIME_UNSET) 0L else contentPosition
        return currentDemuxerCacheDurationMs ?: (bufferedPosition - pos).coerceAtLeast(0L)
    }

    /** Returns whether the player is currently playing an ad. */
    override fun isPlayingAd(): Boolean {
        return false
    }

    /**
     * If [.isPlayingAd] returns true, returns the index of the ad group in the period currently
     * being played. Returns [C.INDEX_UNSET] otherwise.
     */
    override fun getCurrentAdGroupIndex(): Int {
        return C.INDEX_UNSET
    }

    /**
     * If [.isPlayingAd] returns true, returns the index of the ad in its ad group. Returns
     * [C.INDEX_UNSET] otherwise.
     */
    override fun getCurrentAdIndexInAdGroup(): Int {
        return C.INDEX_UNSET
    }

    /**
     * If [.isPlayingAd] returns `true`, returns the content position that will be played once all
     * ads in the ad group have finished playing, in milliseconds. If there is no ad playing, the
     * returned position is the same as that returned by [.getCurrentPosition].
     */
    override fun getContentPosition(): Long {
        return currentPosition
    }

    /**
     * If [.isPlayingAd] returns `true`, returns an estimate of the content position in the current
     * content window up to which data is buffered, in milliseconds. If there is no ad playing, the
     * returned position is the same as that returned by [.getBufferedPosition].
     */
    override fun getContentBufferedPosition(): Long {
        return bufferedPosition
    }

    /** Returns the attributes for audio playback. */
    override fun getAudioAttributes(): AudioAttributes {
        return audioAttributes
    }

    /**
     * Sets the audio volume, with 0 being silence and 1 being unity gain (signal unchanged).
     *
     * @param audioVolume Linear output gain to apply to all audio channels.
     */
    override fun setVolume(audioVolume: Float) {
        TODO("Not yet implemented")
    }

    /**
     * Returns the audio volume, with 0 being silence and 1 being unity gain (signal unchanged).
     *
     * @return The linear gain applied to all audio channels.
     */
    override fun getVolume(): Float {
        return mpv.getPropertyInt("volume")?.div(100f) ?: 0f
    }

    /**
     * Clears any [Surface], [SurfaceHolder], [SurfaceView] or [TextureView] currently set on the
     * player.
     */
    override fun clearVideoSurface() {
        TODO("Not yet implemented")
    }

    /**
     * Clears the [Surface] onto which video is being rendered if it matches the one passed. Else
     * does nothing.
     *
     * @param surface The surface to clear.
     */
    override fun clearVideoSurface(surface: Surface?) {
        TODO("Not yet implemented")
    }

    /**
     * Sets the [Surface] onto which video will be rendered. The caller is responsible for tracking
     * the lifecycle of the surface, and must clear the surface by calling `setVideoSurface(null)`
     * if the surface is destroyed.
     *
     * If the surface is held by a [SurfaceView], [TextureView] or [ ] then it's recommended to use
     * [.setVideoSurfaceView], [ ][.setVideoTextureView] or [.setVideoSurfaceHolder] rather than
     * this method, since passing the holder allows the player to track the lifecycle of the surface
     * automatically.
     *
     * @param surface The [Surface].
     */
    override fun setVideoSurface(surface: Surface?) {
        TODO("Not yet implemented")
    }

    /**
     * Sets the [SurfaceHolder] that holds the [Surface] onto which video will be rendered. The
     * player will track the lifecycle of the surface automatically.
     *
     * @param surfaceHolder The surface holder.
     */
    override fun setVideoSurfaceHolder(surfaceHolder: SurfaceHolder?) {
        TODO("Not yet implemented")
    }

    /**
     * Clears the [SurfaceHolder] that holds the [Surface] onto which video is being rendered if it
     * matches the one passed. Else does nothing.
     *
     * @param surfaceHolder The surface holder to clear.
     */
    override fun clearVideoSurfaceHolder(surfaceHolder: SurfaceHolder?) {
        TODO("Not yet implemented")
    }

    /**
     * Sets the [SurfaceView] onto which video will be rendered. The player will track the lifecycle
     * of the surface automatically.
     *
     * @param surfaceView The surface view.
     */
    override fun setVideoSurfaceView(surfaceView: SurfaceView?) {
        currentSurfaceView?.holder?.removeCallback(surfaceHolder)
        currentSurfaceView = surfaceView
        surfaceView?.holder?.addCallback(surfaceHolder)
        refreshDisplayHdrSupport(surfaceView?.display)
    }

    /**
     * Clears the [SurfaceView] onto which video is being rendered if it matches the one passed.
     * Else does nothing.
     *
     * @param surfaceView The texture view to clear.
     */
    override fun clearVideoSurfaceView(surfaceView: SurfaceView?) {
        if (surfaceView === currentSurfaceView) {
            surfaceView?.holder?.removeCallback(surfaceHolder)
            currentSurfaceView = null
        }
    }

    /**
     * Sets the [TextureView] onto which video will be rendered. The player will track the lifecycle
     * of the surface automatically.
     *
     * @param textureView The texture view.
     */
    override fun setVideoTextureView(textureView: TextureView?) {
        TODO("Not yet implemented")
    }

    /**
     * Clears the [TextureView] onto which video is being rendered if it matches the one passed.
     * Else does nothing.
     *
     * @param textureView The texture view to clear.
     */
    override fun clearVideoTextureView(textureView: TextureView?) {
        TODO("Not yet implemented")
    }

    /**
     * Gets the size of the video.
     *
     * The video's width and height are `0` if there is no video or its size has not been determined
     * yet.
     *
     * @see Player.Listener.onVideoSizeChanged
     */
    override fun getVideoSize(): VideoSize {
        if (isReleased) return VideoSize.UNKNOWN
        val dw = observedDWidth
        val dh = observedDHeight
        if (dw != null && dh != null && dw > 0 && dh > 0) {
            return VideoSize(dw, dh)
        }
        val width = observedWidth
        val height = observedHeight
        return if (width == null || height == null || width <= 0 || height <= 0) {
            VideoSize.UNKNOWN
        } else {
            VideoSize(width, height)
        }
    }

    private var lastVideoSize: VideoSize = VideoSize.UNKNOWN
    private var attachedSurfaceHolder: SurfaceHolder? = null

    private fun updateSurfaceFixedSize(holder: SurfaceHolder? = attachedSurfaceHolder) {
        val size = getVideoSize()
        if (holder != null && size.width > 0 && size.height > 0) {
            try {
                holder.setFixedSize(size.width, size.height)
            } catch (_: Exception) {}
        }
    }

    private fun checkAndUpdateVideoSize() {
        if (isReleased) return
        val newSize = getVideoSize()
        if (newSize != lastVideoSize && newSize != VideoSize.UNKNOWN) {
            lastVideoSize = newSize
            updateSurfaceFixedSize()
            listeners.sendEvent(EVENT_VIDEO_SIZE_CHANGED) { listener ->
                listener.onVideoSizeChanged(newSize)
            }
        }
    }

    fun getDroppedFrames(): Long = observedFrameDropCount + observedDecoderFrameDropCount

    private fun refreshDisplayHdrSupport(display: Display?) {
        if (display == null) return
        val updated = DisplayHdrSupport.fromDisplay(display)
        if (updated != displayHdrSupport) {
            displayHdrSupport = updated
            eglHlgRejectedAtRuntime = false
            handler.removeCallbacks(hlgFallbackCheckRunnable)
            updateDynamicHdrHints()
            emitVideoOutputState()
        }
    }

    private fun updateDynamicHdrHints() {
        if (isReleased) return
        val hints =
            resolveMpvDynamicHdrHints(
                configuredVideoOutput = configuredVideoOutput,
                displayHdrSupport = displayHdrSupport,
                sourceGamma = currentSourceGamma,
                eglHlgRejected = eglHlgRejectedAtRuntime,
            )
        if (hints.targetPrim != lastAppliedTargetPrim) {
            lastAppliedTargetPrim = hints.targetPrim
            mpv.setPropertyString("target-prim", hints.targetPrim)
        }
        if (hints.targetTrc != lastAppliedTargetTrc) {
            lastAppliedTargetTrc = hints.targetTrc
            mpv.setPropertyString("target-trc", hints.targetTrc)
        }
        if (hints.targetColorspaceHint != lastAppliedTargetHint) {
            lastAppliedTargetHint = hints.targetColorspaceHint
            mpv.setPropertyString("target-colorspace-hint", hints.targetColorspaceHint)
        }
    }

    private fun scheduleHlgFallbackCheck() {
        handler.removeCallbacks(hlgFallbackCheckRunnable)
        if (isReleased || playbackState != STATE_READY) return
        if (
            shouldFallbackHlgToPq(
                configuredVideoOutput = configuredVideoOutput,
                activeVo = currentActiveVo,
                displayHdrSupport = displayHdrSupport,
                sourceGamma = currentSourceGamma,
                targetGamma = currentTargetGamma,
                appliedTargetHint = lastAppliedTargetHint,
                appliedTargetTrc = lastAppliedTargetTrc,
                alreadyRejected = eglHlgRejectedAtRuntime,
            )
        ) {
            handler.postDelayed(hlgFallbackCheckRunnable, HLG_FALLBACK_CHECK_DELAY_MS)
        }
    }

    private fun maybeFallbackHlgToPq() {
        if (isReleased || playbackState != STATE_READY) return
        if (
            shouldFallbackHlgToPq(
                configuredVideoOutput = configuredVideoOutput,
                activeVo = currentActiveVo,
                displayHdrSupport = displayHdrSupport,
                sourceGamma = currentSourceGamma,
                targetGamma = currentTargetGamma,
                appliedTargetHint = lastAppliedTargetHint,
                appliedTargetTrc = lastAppliedTargetTrc,
                alreadyRejected = eglHlgRejectedAtRuntime,
            )
        ) {
            Timber.i(
                "MPV HLG EGL surface fell back to %s on HDR10-capable display; retrying with PQ target",
                currentTargetGamma,
            )
            eglHlgRejectedAtRuntime = true
            updateDynamicHdrHints()
            scheduleVideoOutputRefresh(delayMs = 150L)
        }
    }

    private fun emitVideoOutputState() {
        val mode =
            resolveMpvHdrOutputMode(
                activeVo = currentActiveVo,
                displayHdrSupport = displayHdrSupport,
                sourceGamma = currentSourceGamma,
                sourceColormatrix = currentSourceColormatrix,
                targetGamma = currentTargetGamma,
            )
        val nextState =
            MpvVideoOutputState(
                activeVo = currentActiveVo,
                outputMode = mode,
                sourceGamma = currentSourceGamma,
                sourcePrimaries = currentSourcePrimaries,
                targetGamma = currentTargetGamma,
            )
        if (_videoOutputState.value != nextState) {
            _videoOutputState.value = nextState
        }
    }

    private fun scheduleVideoOutputRefresh(delayMs: Long = VIDEO_OUTPUT_REFRESH_DELAY_MS) {
        if (isReleased) return
        handler.removeCallbacks(refreshVideoOutputRunnable)
        handler.postDelayed(refreshVideoOutputRunnable, delayMs)
    }

    /**
     * Queries mpv's active VO and swapchain target transfer function off the main thread without
     * blocking, updating [videoOutputState] once the core responds.
     */
    fun refreshVideoOutputState() {
        if (isReleased) return
        val queryGeneration = videoOutputGeneration.get()
        calls.post("refreshVideoOutputState") {
            val targetGamma = runCatching {
                mpvLib.getPropertyString("video-target-params/gamma")
            }
                .getOrNull()
            val activeVo = runCatching { mpvLib.getPropertyString("current-vo") }.getOrNull()
            handler.post {
                if (isReleased || queryGeneration != videoOutputGeneration.get()) return@post
                if (!activeVo.isNullOrBlank() && activeVo != "null") {
                    currentActiveVo = activeVo
                }
                if (!targetGamma.isNullOrBlank() && targetGamma != "null") {
                    currentTargetGamma = targetGamma
                }
                emitVideoOutputState()
                scheduleHlgFallbackCheck()
            }
        }
    }

    override fun getSurfaceSize(): Size {
        // Cached from surfaceChanged: the values are its arguments, and a read from mpv could
        // block the caller on a stuck core.
        return currentSurfaceSize
    }

    /** Returns the current [CueGroup]. This list may be empty. */
    override fun getCurrentCues(): CueGroup {
        return CueGroup(emptyList(), 0)
    }

    /** Gets the device information. */
    override fun getDeviceInfo(): DeviceInfo {
        return DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_LOCAL).setMaxVolume(100).build()
    }

    /**
     * Gets the current volume of the device.
     *
     * For devices with [local playback][DeviceInfo.PLAYBACK_TYPE_LOCAL], the volume returned by
     * this method varies according to the current [stream type][C.StreamType]. The stream type is
     * determined by [AudioAttributes.usage] which can be converted to stream type with
     * [Util.getStreamTypeForAudioUsage].
     *
     * For devices with [remote playback][DeviceInfo.PLAYBACK_TYPE_REMOTE], the volume of the remote
     * device is returned.
     */
    override fun getDeviceVolume(): Int {
        return mpv.getPropertyInt("volume") ?: 0
    }

    /** Gets whether the device is muted or not. */
    override fun isDeviceMuted(): Boolean {
        return mpv.getPropertyBoolean("mute") ?: false
    }

    /**
     * Sets the volume of the device.
     *
     * @param volume The volume to set.
     */
    @Deprecated("Deprecated in Java")
    override fun setDeviceVolume(volume: Int) {
        throw IllegalArgumentException(
            "You should use global volume controls. Check out AUDIO_SERVICE.",
        )
    }

    override fun setDeviceVolume(volume: Int, flags: Int) {
        mpv.setPropertyInt("volume", volume)
    }

    /** Increases the volume of the device. */
    @Deprecated("Deprecated in Java")
    override fun increaseDeviceVolume() {
        throw IllegalArgumentException(
            "You should use global volume controls. Check out AUDIO_SERVICE.",
        )
    }

    override fun increaseDeviceVolume(flags: Int) {
        throw IllegalArgumentException(
            "You should use global volume controls. Check out AUDIO_SERVICE.",
        )
    }

    /** Decreases the volume of the device. */
    @Deprecated("Deprecated in Java")
    override fun decreaseDeviceVolume() {
        throw IllegalArgumentException(
            "You should use global volume controls. Check out AUDIO_SERVICE.",
        )
    }

    override fun decreaseDeviceVolume(flags: Int) {
        throw IllegalArgumentException(
            "You should use global volume controls. Check out AUDIO_SERVICE.",
        )
    }

    /** Sets the mute state of the device. */
    @Deprecated("Deprecated in Java")
    override fun setDeviceMuted(muted: Boolean) {
        throw IllegalArgumentException(
            "You should use global volume controls. Check out AUDIO_SERVICE.",
        )
    }

    override fun setDeviceMuted(muted: Boolean, flags: Int) {
        mpv.setPropertyBoolean("mute", muted)
    }

    override fun mute() {
        mpv.setPropertyBoolean("mute", true)
    }

    override fun unmute() {
        mpv.setPropertyBoolean("mute", false)
    }

    override fun setAudioAttributes(audioAttributes: AudioAttributes, handleAudioFocus: Boolean) {
        TODO("Not yet implemented")
    }

    fun setResizeMode(resizeMode: PlayerResizeMode) {
        currentResizeMode = resizeMode
        if (isPlayerReady) {
            when (resizeMode) {
                PlayerResizeMode.ZOOM -> {
                    mpv.setPropertyBoolean("keepaspect", true)
                    mpv.setPropertyDouble("panscan", 1.0)
                    mpv.setPropertyString("video-aspect-override", "no")
                }
                PlayerResizeMode.FILL -> {
                    mpv.setPropertyBoolean("keepaspect", false)
                    mpv.setPropertyDouble("panscan", 0.0)
                    mpv.setPropertyString("video-aspect-override", "no")
                }
                PlayerResizeMode.FIT -> {
                    mpv.setPropertyBoolean("keepaspect", true)
                    mpv.setPropertyDouble("panscan", 0.0)
                    mpv.setPropertyString("video-aspect-override", "no")
                }
            }
        }
    }

    private val surfaceHolder: SurfaceHolder.Callback =
        object : SurfaceHolder.Callback {
            /**
             * This is called immediately after the surface is first created. Implementations of
             * this should start up whatever rendering code they desire. Note that only one thread
             * can ever draw into a [Surface], so you should not draw into the Surface here if your
             * normal rendering will be in another thread.
             *
             * @param holder The SurfaceHolder whose surface is being created.
             */
            override fun surfaceCreated(holder: SurfaceHolder) {
                attachedSurfaceHolder = holder
                mpv.attachSurface(holder.surface)
                mpv.setOptionString("force-window", "yes")
                mpv.setOptionString("vo", configuredVideoOutput)
                updateSurfaceFixedSize(holder)
                refreshDisplayHdrSupport(currentSurfaceView?.display)
                scheduleVideoOutputRefresh()
            }

            /**
             * This is called immediately after any structural changes (format or size) have been
             * made to the surface. You should at this point update the imagery in the surface. This
             * method is always called at least once, after [.surfaceCreated].
             *
             * @param holder The SurfaceHolder whose surface has changed.
             * @param format The new [android.graphics.PixelFormat] of the surface.
             * @param width The new width of the surface.
             * @param height The new height of the surface.
             */
            override fun surfaceChanged(
                holder: SurfaceHolder,
                format: Int,
                width: Int,
                height: Int,
            ) {
                currentSurfaceSize = Size(width, height)
                mpv.setPropertyString("android-surface-size", "${width}x$height")
                setResizeMode(currentResizeMode)
                refreshDisplayHdrSupport(currentSurfaceView?.display)
                scheduleVideoOutputRefresh()
            }

            /**
             * This is called immediately before a surface is being destroyed. After returning from
             * this call, you should no longer try to access this surface. If you have a rendering
             * thread that directly accesses the surface, you must ensure that thread is no longer
             * touching the Surface before returning from this function.
             *
             * @param holder The SurfaceHolder whose surface is being destroyed.
             */
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                mpv.setOptionString("vo", "null")
                mpv.setOptionString("force-window", "no")
                mpv.detachSurface()
                // The surface goes away when this returns, so wait for mpv to let go of it, but
                // not into an ANR when mpv's core is stuck. If it is, mpv detaches when it gets
                // to it; until then it renders into a surface that is gone, which fails without
                // harm.
                if (!calls.runBounded(SURFACE_DETACH_TIMEOUT_MS) {}) {
                    Timber.w("mpv did not detach the surface within $SURFACE_DETACH_TIMEOUT_MS ms")
                }
                try {
                    holder.setSizeFromLayout()
                } catch (_: Exception) {}
                attachedSurfaceHolder = null
            }
        }

    /** Shifts subtitles by [delayMs] (positive = later, negative = earlier). */
    fun setSubtitleDelayMs(delayMs: Int) {
        mpv.setPropertyDouble("sub-delay", delayMs / 1000.0)
    }

    @Volatile private var isDialogueBoostActive = false
    @Volatile private var currentAudioChannelCount = 0
    @Volatile private var appliedDialogueBoostChannelCount = -1

    /**
     * Enables or disables loudness-compensated, vocal-focused dialogue enhancement via MPV's FFmpeg
     * lavfi filtergraph.
     */
    fun setDialogueBoost(enabled: Boolean) {
        Timber.i(
            "MPV setDialogueBoost: $enabled (audioSessionId: $mpvAudioSessionId, channels: $currentAudioChannelCount)",
        )
        isDialogueBoostActive = enabled
        if (enabled) {
            applyDialogueBoostFilter(currentAudioChannelCount)
        } else {
            appliedDialogueBoostChannelCount = -1
            if (isReleased) return
            mpv.command(arrayOf("af", "remove", "@dialogue_boost"))
        }
    }

    private fun applyDialogueBoostFilter(channelCount: Int) {
        if (isReleased || !isDialogueBoostActive) return
        mpv.command(arrayOf("af", "remove", "@dialogue_boost"))
        mpv.command(arrayOf("af", "add", buildDialogueBoostFilter(channelCount)))
        appliedDialogueBoostChannelCount = channelCount
    }

    private fun buildDialogueBoostFilter(channelCount: Int): String {
        val spatialStage =
            when (channelCount) {
                // Mid +1.2 dB (1.15x), Side -2.85 dB (0.72x): L'=0.935L+0.215R, R'=0.215L+0.935R
                2 -> "pan=stereo|c0=0.935*c0+0.215*c1|c1=0.215*c0+0.935*c1,"
                6 -> "pan=5.1|c0=0.75*c0|c1=0.75*c1|c2=1.35*c2|c3=0.65*c3|c4=0.75*c4|c5=0.75*c5,"
                8 ->
                    "pan=7.1|c0=0.75*c0|c1=0.75*c1|c2=1.35*c2|c3=0.65*c3|c4=0.75*c4|c5=0.75*c5|c6=0.75*c6|c7=0.75*c7,"
                else -> ""
            }
        return "@dialogue_boost:lavfi=[" +
            spatialStage +
            "lowshelf=f=180:t=q:w=0.707:g=-3," +
            "equalizer=f=2500:t=q:w=0.9:g=4," +
            "highshelf=f=8500:t=q:w=0.707:g=-1.5," +
            "acompressor=threshold=-20dB:ratio=2.2:attack=15:release=150:knee=6:makeup=1.0," +
            "alimiter=limit=0.95:attack=5:release=50]"
    }

    /** Adds and optionally selects an external subtitle track file. */
    fun addSubtitle(
        uri: String,
        title: String? = null,
        language: String? = null,
        select: Boolean = true,
    ) {
        if (!loadedSubtitlePaths.add(uri)) {
            Timber.d("Subtitle already added in MPV: $uri")
            return
        }
        if (isReleased) return
        mpv.command(
            arrayOf(
                "sub-add",
                uri,
                if (select) "select" else "auto",
                title ?: context.getString(CoreR.string.external),
                language ?: "und",
            ),
        )
    }

    companion object {
        /** Fraction to which audio volume is ducked on loss of audio focus */
        private const val AUDIO_FOCUS_DUCKING = 0.5f

        /** How long the main thread waits for mpv to detach a surface that goes away. */
        private const val SURFACE_DETACH_TIMEOUT_MS = 2_000L

        /** Delay after frame/surface transitions before querying swapchain target colorspace. */
        private const val VIDEO_OUTPUT_REFRESH_DELAY_MS = 150L

        /** Delay before falling back from native HLG to HDR10 PQ if EGL rejected HLG. */
        private const val HLG_FALLBACK_CHECK_DELAY_MS = 250L

        private val permanentAvailableCommands: Commands =
            Commands.Builder()
                .addAll(
                    COMMAND_PLAY_PAUSE,
                    COMMAND_SET_SPEED_AND_PITCH,
                    COMMAND_GET_CURRENT_MEDIA_ITEM,
                    COMMAND_GET_METADATA,
                    COMMAND_CHANGE_MEDIA_ITEMS,
                    COMMAND_SET_VIDEO_SURFACE,
                    COMMAND_GET_TRACKS,
                    COMMAND_SET_TRACK_SELECTION_PARAMETERS,
                )
                .build()

        private fun JSONObject.optNullableString(name: String): String? {
            return if (this.has(name) && !this.isNull(name)) {
                this.getString(name)
            } else {
                null
            }
        }

        private fun JSONObject.optNullableDouble(name: String): Double? {
            return if (this.has(name) && !this.isNull(name)) {
                this.getDouble(name)
            } else {
                null
            }
        }

        private fun createTracksGroupfromMpvJson(json: JSONObject): Tracks.Group {
            val trackType = MPVTrackType.entries.first { it.type == json.optString("type") }

            val isExternal = json.optBoolean("external") || json.has("external-filename")
            val formatId = if (isExternal) "external_${json.optInt("id")}" else json.optString("id")

            // Base format shared between video, audio and subtitles
            val baseFormat =
                Format.Builder()
                    .setId(formatId)
                    .setLabel(json.optNullableString("title"))
                    .setLanguage(json.optNullableString("lang"))
                    .setSelectionFlags(
                        if (json.optBoolean("default")) C.SELECTION_FLAG_DEFAULT else 0,
                    )
                    .setCodecs(json.optNullableString("codec"))
                    .build()

            // Video, audio and subtitle specific values
            val format =
                when (trackType) {
                    MPVTrackType.VIDEO -> {
                        baseFormat
                            .buildUpon()
                            .setSampleMimeType("video/${baseFormat.codecs}")
                            .setWidth(json.optInt("demux-w", Format.NO_VALUE))
                            .setHeight(json.optInt("demux-h", Format.NO_VALUE))
                            .setFrameRate(
                                (json.optNullableDouble("demux-fps") ?: Format.NO_VALUE).toFloat(),
                            )
                            .build()
                    }

                    MPVTrackType.AUDIO -> {
                        baseFormat
                            .buildUpon()
                            .setSampleMimeType("audio/${baseFormat.codecs}")
                            .setChannelCount(json.optInt("demux-channel-count", Format.NO_VALUE))
                            .setSampleRate(json.optInt("demux-samplerate", Format.NO_VALUE))
                            .build()
                    }

                    MPVTrackType.SUBTITLE -> {
                        baseFormat
                            .buildUpon()
                            .setSampleMimeType("text/${baseFormat.codecs}")
                            .build()
                    }
                }

            val trackGroup = TrackGroup(format)

            return Tracks.Group(
                trackGroup,
                false,
                IntArray(trackGroup.length) { C.FORMAT_HANDLED },
                BooleanArray(trackGroup.length) { json.optBoolean("selected") },
            )
        }

        private fun getTracks(trackList: String): Tracks {
            var tracks = Tracks.EMPTY
            val trackGroups = mutableListOf<Tracks.Group>()
            try {
                val currentTrackList = JSONArray(trackList)
                for (index in 0 until currentTrackList.length()) {
                    val tracksGroup =
                        createTracksGroupfromMpvJson(currentTrackList.getJSONObject(index))
                    trackGroups.add(tracksGroup)
                }
                if (trackGroups.isNotEmpty()) {
                    tracks = Tracks(trackGroups)
                }
            } catch (_: JSONException) {}
            return tracks
        }
    }
}

fun Player.updateMpvResizeMode(resizeMode: PlayerResizeMode) {
    (this as? MPVPlayer)?.setResizeMode(resizeMode)
}

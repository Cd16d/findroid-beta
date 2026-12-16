package dev.jdtech.jellyfin

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.ui.PlayerView
import dagger.hilt.android.AndroidEntryPoint
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.models.VolumeKeyEvent
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.core.remote.RemoteUiEvent
import dev.jdtech.jellyfin.player.local.presentation.PlayerEvents
import dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel
import dev.jdtech.jellyfin.presentation.player.PlayerScreen
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.Constants
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.GroupStateType

var isControlsLocked: Boolean = false

@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlayerActivity : AppCompatActivity() {

    @Inject lateinit var appPreferences: AppPreferences

    @Inject lateinit var jellyfinRemoteReceiver: JellyfinRemoteReceiver

    val viewModel: PlayerViewModel by viewModels()

    private var mediaSession: MediaSession? = null
    private var wasPip: Boolean = false
    private var wasBackgrounded: Boolean = false

    private val volumeKeyEvents = MutableSharedFlow<VolumeKeyEvent>(extraBufferCapacity = 8)
    private var lastVolumeKeyTime = 0L

    private var isInPipMode by mutableStateOf(false)
    private var currentResizeMode by mutableStateOf(Constants.PlayerResizeMode.FIT)
    private var isOrientationLockedState by mutableStateOf(false)
    private var activePlayerView: PlayerView? = null
    private var dynamicPipSourceRect: Rect? = null

    fun updatePipSourceRect(rect: Rect) {
        if (dynamicPipSourceRect != rect) {
            dynamicPipSourceRect = rect
            updatePipParams()
        }
    }

    private var savedCustomBrightness: Float = BRIGHTNESS_OVERRIDE_NONE

    private var isPipGestureEnabled: Boolean = true
    private var isGesturesVBEnabled: Boolean = true
    private var isBrightnessRememberEnabled: Boolean = false
    private var savedPlayerBrightness: Float = -1f
    private var preferredOrientation: Constants.PlayerOrientation =
        Constants.PlayerOrientation.SENSOR
    private var preferredOrientationLast: Constants.PlayerOrientation =
        Constants.PlayerOrientation.SENSOR

    private fun updateKeepScreenOn(isPlaying: Boolean = viewModel.player.isPlaying) {
        val isWaitingInSyncPlay =
            viewModel.syncPlayState.value.activeGroup?.state == GroupStateType.WAITING
        if (isPlaying || isWaitingInSyncPlay) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private val playerListener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateKeepScreenOn(isPlaying)
                updatePipParams(isPlaying)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                updatePipParams()
            }
        }

    private fun toggleOrientationLock() {
        if (isOrientationLockedState) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
            isOrientationLockedState = false
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
            isOrientationLockedState = true
        }
        if (preferredOrientation == Constants.PlayerOrientation.REMEMBER) {
            val state =
                if (isOrientationLockedState) {
                    if (resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
                        Constants.PlayerOrientation.SENSOR_PORTRAIT.name.lowercase()
                    } else {
                        Constants.PlayerOrientation.SENSOR_LANDSCAPE.name.lowercase()
                    }
                } else {
                    Constants.PlayerOrientation.SENSOR.name.lowercase()
                }
            appPreferences.setValue(appPreferences.playerOrientationLast, state)
        }
    }

    @SuppressLint("SourceLockedOrientationActivity")
    private fun applyOrientationPreference() {
        when (preferredOrientation) {
            Constants.PlayerOrientation.SENSOR_LANDSCAPE -> {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                isOrientationLockedState = true
            }
            Constants.PlayerOrientation.SENSOR_PORTRAIT -> {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                isOrientationLockedState = true
            }
            Constants.PlayerOrientation.SENSOR -> {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
                isOrientationLockedState = false
            }
            Constants.PlayerOrientation.REMEMBER -> {
                when (preferredOrientationLast) {
                    Constants.PlayerOrientation.SENSOR_LANDSCAPE -> {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        isOrientationLockedState = true
                    }
                    Constants.PlayerOrientation.SENSOR_PORTRAIT -> {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        isOrientationLockedState = true
                    }
                    Constants.PlayerOrientation.LOCKED -> {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                        isOrientationLockedState = true
                    }
                    Constants.PlayerOrientation.SENSOR,
                    Constants.PlayerOrientation.REMEMBER -> {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
                        isOrientationLockedState = false
                    }
                }
            }
            Constants.PlayerOrientation.LOCKED -> {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                isOrientationLockedState = true
            }
        }
    }

    private val isPipSupported by lazy {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            return@lazy false
        }
        val appOps = getSystemService(APP_OPS_SERVICE) as AppOpsManager?
        appOps?.checkOpNoThrow(
            AppOpsManager.OPSTR_PICTURE_IN_PICTURE,
            Process.myUid(),
            packageName,
        ) == AppOpsManager.MODE_ALLOWED
    }

    @SuppressLint("SourceLockedOrientationActivity")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC

        isControlsLocked = false
        viewModel.player.addListener(playerListener)

        val extras = intent.extras
        val itemId =
            extras?.getString("itemId")?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                ?: run {
                    finish()
                    return
                }
        val itemKind = extras.getString("itemKind") ?: ""
        val startFromBeginning = extras.getBoolean("startFromBeginning", false)
        val startPositionMs = extras.getLong("startPositionMs", -1L).takeIf { it >= 0L }
        val initialMediaSourceId = extras.getString("mediaSourceId")?.takeIf { it.isNotBlank() }
        val initialAudioStreamIndex =
            if (extras.containsKey("audioStreamIndex")) extras.getInt("audioStreamIndex") else null
        val initialSubtitleStreamIndex =
            if (extras.containsKey("subtitleStreamIndex")) {
                extras.getInt("subtitleStreamIndex")
            } else {
                null
            }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    appPreferences.observe(appPreferences.playerPipGesture).collect {
                        isPipGestureEnabled = it
                        updatePipParams()
                    }
                }
                launch {
                    appPreferences.observe(appPreferences.playerGesturesVB).collect {
                        isGesturesVBEnabled = it
                    }
                }
                launch {
                    appPreferences
                        .observe(appPreferences.playerGesturesBrightnessRemember)
                        .collect { isBrightnessRememberEnabled = it }
                }
                launch {
                    appPreferences.observe(appPreferences.playerBrightness).collect {
                        savedPlayerBrightness = it
                        if (
                            isBrightnessRememberEnabled &&
                                savedPlayerBrightness >= 0f &&
                                !isInPipMode
                        ) {
                            val lp = window.attributes
                            lp.screenBrightness = savedPlayerBrightness.coerceIn(0.01f, 1f)
                            window.attributes = lp
                        }
                    }
                }
                launch {
                    appPreferences.observe(appPreferences.playerOrientation).collect {
                        preferredOrientation = Constants.PlayerOrientation.fromValue(it)
                        applyOrientationPreference()
                    }
                }
                launch {
                    appPreferences.observe(appPreferences.playerOrientationLast).collect {
                        preferredOrientationLast = Constants.PlayerOrientation.fromValue(it)
                    }
                }
                launch {
                    appPreferences.observe(appPreferences.playerDefaultResizeMode).collect {
                        currentResizeMode = Constants.PlayerResizeMode.fromValue(it)
                        updatePipParams()
                    }
                }
                launch { viewModel.syncPlayState.collect { updateKeepScreenOn() } }
                launch {
                    viewModel.eventsChannelFlow.collect { event ->
                        when (event) {
                            is PlayerEvents.NavigateBack -> finishPlayback()
                            is PlayerEvents.IsPlayingChanged -> {
                                updateKeepScreenOn(event.isPlaying)
                                updatePipParams(event.isPlaying)
                            }
                        }
                    }
                }
            }
        }

        setContent {
            FindroidTheme(darkTheme = true) {
                val snackbarHostState = remember { SnackbarHostState() }
                val lifecycleOwner = LocalLifecycleOwner.current

                LaunchedEffect(jellyfinRemoteReceiver, lifecycleOwner) {
                    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        jellyfinRemoteReceiver.uiEvents.collect { event ->
                            when (event) {
                                is RemoteUiEvent.DisplayMessage -> {
                                    val formatted =
                                        if (
                                            !event.header.isNullOrBlank() && event.text.isNotBlank()
                                        ) {
                                            getString(
                                                CoreR.string.remote_message_with_header,
                                                event.header,
                                                event.text,
                                            )
                                        } else {
                                            event.text.ifBlank { event.header.orEmpty() }
                                        }
                                    if (formatted.isNotBlank()) {
                                        val duration =
                                            if ((event.timeoutMs ?: 0L) > 3500L) {
                                                SnackbarDuration.Long
                                            } else {
                                                SnackbarDuration.Short
                                            }
                                        launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(
                                                message = formatted,
                                                duration = duration,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerScreen(
                        itemId = itemId,
                        itemKind = itemKind,
                        startFromBeginning = startFromBeginning,
                        initialPositionOverrideMs = startPositionMs,
                        initialMediaSourceId = initialMediaSourceId,
                        initialAudioStreamIndex = initialAudioStreamIndex,
                        initialSubtitleStreamIndex = initialSubtitleStreamIndex,
                        onBack = { finishPlayback() },
                        onEnterPip = { pictureInPicture() },
                        onPlayerViewAvailable = { playerView ->
                            activePlayerView = playerView
                            updatePipParams()
                        },
                        onPipSourceRectHintChanged = { rect -> updatePipSourceRect(rect) },
                        isPipSupported = isPipSupported,
                        isInPictureInPictureMode = isInPipMode,
                        resizeMode = currentResizeMode,
                        onResizeModeChange = {
                            currentResizeMode = it
                            updatePipParams()
                        },
                        onToggleOrientation = { toggleOrientationLock() },
                        isOrientationLocked = isOrientationLockedState,
                        volumeKeyEvents = volumeKeyEvents,
                        appPreferences = appPreferences,
                        viewModel = viewModel,
                    )

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier =
                            Modifier.align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(16.dp),
                    )
                }
            }
        }
        hideSystemUI()
    }

    private fun releaseMediaSession() {
        mediaSession?.release()
        mediaSession = null
    }

    override fun onStart() {
        super.onStart()
        releaseMediaSession()
        mediaSession =
            MediaSession.Builder(this, viewModel.mediaSessionPlayer)
                .setId("findroid_player_${UUID.randomUUID()}")
                .build()
    }

    override fun onResume() {
        super.onResume()

        if (wasPip) {
            wasPip = false
        } else if (wasBackgrounded) {
            wasBackgrounded = false
            viewModel.onActivityForegrounded()
        }
        hideSystemUI()
        updatePipParams()
    }

    override fun onPause() {
        super.onPause()

        if (isInPictureInPictureMode) {
            wasPip = true
        }
    }

    override fun onStop() {
        super.onStop()

        releaseMediaSession()

        if (!isInPictureInPictureMode && !isChangingConfigurations) {
            wasBackgrounded = true
            viewModel.onActivityBackgrounded()
            updatePipParams(false)
        }

        if (wasPip) {
            finish()
        }
    }

    override fun onDestroy() {
        releaseMediaSession()
        super.onDestroy()
        viewModel.player.removeListener(playerListener)
        activePlayerView = null
    }

    private fun hideSystemUI() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        window.attributes.layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        val extras = intent.extras ?: return
        val itemId =
            extras.getString("itemId")?.let { runCatching { UUID.fromString(it) }.getOrNull() }
                ?: return
        val itemKind = extras.getString("itemKind")
        val startFromBeginning = extras.getBoolean("startFromBeginning", false)
        val startPositionMs = extras.getLong("startPositionMs", -1L).takeIf { it >= 0L }
        val initialMediaSourceId = extras.getString("mediaSourceId")?.takeIf { it.isNotBlank() }
        val initialAudioStreamIndex =
            if (extras.containsKey("audioStreamIndex")) extras.getInt("audioStreamIndex") else null
        val initialSubtitleStreamIndex =
            if (extras.containsKey("subtitleStreamIndex")) {
                extras.getInt("subtitleStreamIndex")
            } else {
                null
            }

        viewModel.initializePlayer(
            itemId = itemId,
            itemKind = itemKind ?: "",
            startFromBeginning = startFromBeginning,
            initialPositionOverrideMs = startPositionMs,
            initialMediaSourceId = initialMediaSourceId,
            initialAudioStreamIndex = initialAudioStreamIndex,
            initialSubtitleStreamIndex = initialSubtitleStreamIndex,
        )
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
                isPipGestureEnabled &&
                viewModel.player.isPlaying &&
                !isControlsLocked
        ) {
            pictureInPicture()
        }
    }

    private fun finishPlayback() {
        releaseMediaSession()
        viewModel.onPlaybackFinishing()
        finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!isInPipMode) {
            val action = event.action
            when (val keyCode = event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (action == KeyEvent.ACTION_DOWN) {
                        val isRepeat = event.repeatCount > 0
                        val now = SystemClock.uptimeMillis()
                        if (!isRepeat || now - lastVolumeKeyTime >= 50L) {
                            lastVolumeKeyTime = now
                            volumeKeyEvents.tryEmit(
                                VolumeKeyEvent(
                                    isUp = keyCode == KeyEvent.KEYCODE_VOLUME_UP,
                                    isRepeat = isRepeat,
                                ),
                            )
                        }
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun getPipAspectRatio(videoSize: VideoSize): Rational {
        val pixelRatio =
            if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
        val rawAspect =
            if (videoSize.height > 0 && videoSize.width > 0) {
                (videoSize.width.toFloat() * pixelRatio) / videoSize.height.toFloat()
            } else {
                16f / 9f
            }
        val clampedAspect = rawAspect.coerceIn(1f / 2.39f, 2.39f)
        return Rational((clampedAspect * 10000).toInt(), 10000)
    }

    private fun pipParams(
        enableAutoEnter: Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                isPipGestureEnabled &&
                viewModel.player.isPlaying &&
                !isControlsLocked,
    ): PictureInPictureParams {
        val videoSize = viewModel.player.videoSize
        val defaultAspectRatio = getPipAspectRatio(videoSize)

        val sourceRectHint = Rect()
        val dynamicRect = dynamicPipSourceRect
        val aspectRatio =
            if (
                dynamicRect != null &&
                    !dynamicRect.isEmpty &&
                    dynamicRect.width() > 0 &&
                    dynamicRect.height() > 0
            ) {
                sourceRectHint.set(dynamicRect)
                val dynamicAspect =
                    (dynamicRect.width().toFloat() / dynamicRect.height().toFloat()).coerceIn(
                        1f / 2.39f,
                        2.39f,
                    )
                Rational((dynamicAspect * 10000).toInt(), 10000)
            } else {
                val surfaceView = activePlayerView?.videoSurfaceView
                val viewToMeasure = surfaceView ?: activePlayerView ?: window.decorView
                val fullRect = Rect()
                viewToMeasure.getGlobalVisibleRect(fullRect)

                if (!fullRect.isEmpty && fullRect.width() > 0 && fullRect.height() > 0) {
                    val aspect = defaultAspectRatio.toFloat()
                    val fullWidth = fullRect.width()
                    val fullHeight = fullRect.height()
                    val fullAspect = fullWidth.toFloat() / fullHeight.toFloat()

                    if (fullAspect > aspect) {
                        val targetWidth = (fullHeight * aspect).toInt()
                        val leftOffset = fullRect.left + (fullWidth - targetWidth) / 2
                        sourceRectHint.set(
                            leftOffset,
                            fullRect.top,
                            leftOffset + targetWidth,
                            fullRect.bottom,
                        )
                    } else {
                        val targetHeight = (fullWidth / aspect).toInt()
                        val topOffset = fullRect.top + (fullHeight - targetHeight) / 2
                        sourceRectHint.set(
                            fullRect.left,
                            topOffset,
                            fullRect.right,
                            topOffset + targetHeight,
                        )
                    }
                }
                defaultAspectRatio
            }

        val builder = PictureInPictureParams.Builder().setAspectRatio(aspectRatio)

        if (!sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(enableAutoEnter)
            builder.setSeamlessResizeEnabled(true)
        }

        return builder.build()
    }

    fun updatePipParams(isPlaying: Boolean = viewModel.player.isPlaying) {
        if (!isPipSupported) return
        val shouldAutoEnter =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                isPipGestureEnabled &&
                isPlaying &&
                !isControlsLocked
        try {
            setPictureInPictureParams(pipParams(enableAutoEnter = shouldAutoEnter))
        } catch (_: IllegalArgumentException) {}
    }

    private fun pictureInPicture() {
        if (!isPipSupported) return
        viewModel.onPipTransitionStarted()
        try {
            enterPictureInPictureMode(pipParams())
        } catch (_: IllegalArgumentException) {}
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.onPipTransitionStarted()
        viewModel.isInPictureInPictureMode = isInPictureInPictureMode
        isInPipMode = isInPictureInPictureMode

        val lp = window.attributes
        if (isInPictureInPictureMode) {
            if (lp.screenBrightness >= 0f) {
                savedCustomBrightness = lp.screenBrightness
                lp.screenBrightness = BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
            }
        } else {
            if (isGesturesVBEnabled && isBrightnessRememberEnabled) {
                if (savedPlayerBrightness >= 0f) {
                    lp.screenBrightness = savedPlayerBrightness.coerceIn(0.01f, 1f)
                    window.attributes = lp
                }
            } else if (savedCustomBrightness >= 0f) {
                lp.screenBrightness = savedCustomBrightness
                window.attributes = lp
                savedCustomBrightness = BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }
}

package dev.jdtech.jellyfin.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowDecoration
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.svg.SvgDecoder
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.cache.HomeCacheStore
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.desktop.components.DesktopAccountMenuOverlay
import dev.jdtech.jellyfin.desktop.components.DesktopAccountUnlockOverlay
import dev.jdtech.jellyfin.desktop.components.DesktopCastExpandedSidePanel
import dev.jdtech.jellyfin.desktop.components.DesktopCastMiniPlayer
import dev.jdtech.jellyfin.desktop.components.DesktopRemoteDeviceSidePanel
import dev.jdtech.jellyfin.desktop.components.DesktopRemoteMessageBanner
import dev.jdtech.jellyfin.desktop.components.DesktopSettingsCategory
import dev.jdtech.jellyfin.desktop.components.DesktopSettingsModal
import dev.jdtech.jellyfin.desktop.components.DesktopShell
import dev.jdtech.jellyfin.desktop.components.DesktopSidebarCollapsedWidth
import dev.jdtech.jellyfin.desktop.components.DesktopSidebarExpandedWidth
import dev.jdtech.jellyfin.desktop.components.DesktopSyncPlayDialog
import dev.jdtech.jellyfin.desktop.components.DesktopSyncPlaySidePanel
import dev.jdtech.jellyfin.desktop.components.DesktopWindowTitleBar
import dev.jdtech.jellyfin.desktop.components.backdropUrl
import dev.jdtech.jellyfin.desktop.di.desktopAppModule
import dev.jdtech.jellyfin.desktop.downloads.handleDesktopEpisodeCompleted
import dev.jdtech.jellyfin.desktop.logging.DesktopLogging
import dev.jdtech.jellyfin.desktop.player.DesktopTrickplayCache
import dev.jdtech.jellyfin.desktop.player.DesktopVideoQualityOption
import dev.jdtech.jellyfin.desktop.player.resolvePlayableItem
import dev.jdtech.jellyfin.desktop.player.resolvePlaybackRequest
import dev.jdtech.jellyfin.desktop.remote.DesktopRemotePlaybackTarget
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.app_name
import dev.jdtech.jellyfin.desktop.resources.chapter_fallback
import dev.jdtech.jellyfin.desktop.resources.ic_logo
import dev.jdtech.jellyfin.desktop.resources.syncplay_active_summary
import dev.jdtech.jellyfin.desktop.resources.syncplay_group_left
import dev.jdtech.jellyfin.desktop.resources.syncplay_group_not_found
import dev.jdtech.jellyfin.desktop.resources.syncplay_library_access_denied
import dev.jdtech.jellyfin.desktop.resources.syncplay_paused_by_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_reconnected
import dev.jdtech.jellyfin.desktop.resources.syncplay_resumed_by_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_seeked_by_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_skip_to_sync
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_disconnected
import dev.jdtech.jellyfin.desktop.resources.syncplay_status_reconnecting
import dev.jdtech.jellyfin.desktop.resources.syncplay_stopped_by_group
import dev.jdtech.jellyfin.desktop.resources.syncplay_telemetry_drift_ms
import dev.jdtech.jellyfin.desktop.resources.syncplay_telemetry_rtt_ms
import dev.jdtech.jellyfin.desktop.resources.syncplay_user_joined
import dev.jdtech.jellyfin.desktop.resources.syncplay_user_left
import dev.jdtech.jellyfin.desktop.resources.syncplay_waiting_for_group
import dev.jdtech.jellyfin.desktop.screens.DesktopAccountManagementScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopAddServerScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopCollectionScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopDownloadsScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopEpisodeDetailScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopFavoritesScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopHomeScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopInWindowPlayerScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopLibrariesScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopLibraryScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopLoginScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopMovieDetailScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopPersonDetailScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopPictureInPictureWindow
import dev.jdtech.jellyfin.desktop.screens.DesktopProfilePickerScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopSearchScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopSeasonDetailScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopServerAddressesScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopServersScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopShowDetailScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopShowDownloadsScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopUsersScreen
import dev.jdtech.jellyfin.desktop.syncplay.DesktopSyncPlayBridge
import dev.jdtech.jellyfin.desktop.window.DesktopWindowController
import dev.jdtech.jellyfin.desktop.window.DesktopWindowMode
import dev.jdtech.jellyfin.desktop.window.WindowsNativeWindowChrome
import dev.jdtech.jellyfin.desktop.window.applyDesktopWindowIcon
import dev.jdtech.jellyfin.desktop.window.applyWindowsWindowAttributes
import dev.jdtech.jellyfin.desktop.window.computeDefaultInitialWindowGeometry
import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.di.desktopCoreModule
import dev.jdtech.jellyfin.film.di.commonFilmModule
import dev.jdtech.jellyfin.film.presentation.account.AccountAction
import dev.jdtech.jellyfin.film.presentation.account.AccountEvent
import dev.jdtech.jellyfin.film.presentation.account.AccountViewModel
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidSegmentType
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSources
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.platform.DesktopPlatformPaths
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.player.core.controller.AspectRatioMode
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.RemoteSessionController
import dev.jdtech.jellyfin.player.core.di.desktopPlayerCoreModule
import dev.jdtech.jellyfin.player.core.presentation.remote.RemoteControlViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.SyncPlayViewModel
import dev.jdtech.jellyfin.player.core.remote.RemoteNavigationEvent
import dev.jdtech.jellyfin.player.core.remote.RemoteUiEvent
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNavigationEvent
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNotification
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayTimeSync
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import dev.jdtech.jellyfin.player.desktop.di.desktopPlayerModule
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.Constants.MediaSegmentType
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMediaSegmentsAutoSkip
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerResizeMode
import dev.jdtech.jellyfin.settings.domain.Constants.Theme
import dev.jdtech.jellyfin.setup.di.jvmSetupModule
import dev.jdtech.jellyfin.utils.Downloader
import dev.jdtech.jellyfin.viewmodels.MainViewModel
import java.awt.Desktop
import java.awt.Dimension
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import java.awt.event.WindowStateListener
import java.io.File
import java.net.URI
import java.util.Locale
import kotlin.math.roundToLong
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.SendCommandType
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin

private const val MAIN_LOG_TAG = "DesktopMain"

private fun openExternalUrl(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
            Logger.d(MAIN_LOG_TAG, "Opened external URL: $url")
        } else {
            Logger.w(MAIN_LOG_TAG, "Desktop API not supported; cannot open URL: $url")
        }
    }
        .onFailure { Logger.w(MAIN_LOG_TAG, "Failed to open external URL: $url", it) }
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val bootStartNanos = System.nanoTime()
    val startupPaths = DesktopPlatformPaths()
    val logFile = DesktopLogging.initialize(startupPaths)
    DesktopLogging.installUncaughtExceptionHandler()
    val isDebug = DesktopLogging.isDebugMode()
    val level = DesktopLogging.resolveLogLevel(isDebug)
    Logger.i(
        MAIN_LOG_TAG,
        "Starting Findroid Desktop " +
            "(debug=$isDebug, logLevel=${level.levelStr}, " +
            "os=${System.getProperty("os.name")} ${System.getProperty("os.arch")}, " +
            "java=${System.getProperty("java.version")}, " +
            "filesDir=${startupPaths.filesDir}, cacheDir=${startupPaths.cacheDir}, " +
            "downloadsDir=${startupPaths.downloadsDir}, logFile=${logFile.absolutePath})",
    )

    // Overlap Koin/DataStore startup with AWT/Swing/Skiko initialization so the first frame is
    // ready sooner and non-critical DB/cache warmups never stall the EDT.
    val bootReady = MutableStateFlow(false)
    Thread(
            {
                runCatching {
                    if (GlobalContext.getOrNull() != null) {
                        stopKoin()
                    }
                    val koin = startKoin {
                        modules(
                            desktopAppModule,
                            desktopCoreModule,
                            jvmSetupModule,
                            commonFilmModule,
                            desktopPlayerCoreModule,
                            desktopPlayerModule,
                        )
                    }
                        .koin
                    val appPreferences = koin.get<AppPreferences>()
                    val savedLang = appPreferences.getValue(appPreferences.appLanguage)
                    if (!savedLang.isNullOrBlank()) {
                        Locale.setDefault(Locale.forLanguageTag(savedLang))
                        Logger.d(MAIN_LOG_TAG, "Applied saved app language: $savedLang")
                    }
                    // Warm DB and JellyfinApi off the EDT before releasing the main shell.
                    koin.get<ServerDatabaseDao>()
                    koin.get<JellyfinApi>()
                    bootReady.value = true
                    val elapsedMs = (System.nanoTime() - bootStartNanos) / 1_000_000L
                    Logger.i(MAIN_LOG_TAG, "DesktopBoot core ready in ${elapsedMs}ms")

                    val appScope = koin.get<CoroutineScope>(ApplicationScopeQualifier)
                    appScope.launch {
                        launch { koin.get<HomeCacheStore>().preloadActiveUserCache() }
                        launch { koin.get<UserAvatarStore>().preloadActiveServerAvatars() }
                    }
                }
                    .onFailure { t ->
                        Logger.e(MAIN_LOG_TAG, "DesktopBoot failed during initialization", t)
                        throw t
                    }
            },
            "FindroidBoot",
        )
        .apply {
            isDaemon = true
            start()
        }

    // Ensure OS-level JVM termination also silences native libmpv audio immediately.
    Runtime.getRuntime()
        .addShutdownHook(
            Thread(
                {
                    runCatching {
                        GlobalContext.getOrNull()
                            ?.getOrNull<DesktopMpvPlayerController>()
                            ?.release()
                    }
                },
                "FindroidShutdown",
            ),
        )

    application {
        val isBootReady by bootReady.collectAsState()
        val initialWindowGeometry = remember { computeDefaultInitialWindowGeometry() }
        val windowState =
            rememberWindowState(
                size = initialWindowGeometry.first,
                position = initialWindowGeometry.second,
            )
        var windowMode by remember { mutableStateOf(DesktopWindowMode.FLOATING) }
        var isNativeWinChromeInstalled by remember { mutableStateOf(false) }
        var windowControllerRef by remember { mutableStateOf<DesktopWindowController?>(null) }
        var isDarkThemeOverride by remember { mutableStateOf<Boolean?>(null) }
        var previewKeyEventHandler by remember { mutableStateOf<((KeyEvent) -> Boolean)?>(null) }
        var pipState by remember { mutableStateOf<DesktopPipWindowHostState?>(null) }

        val requestAppExit: () -> Unit = {
            runCatching {
                val koin = GlobalContext.getOrNull()
                koin?.getOrNull<DesktopMpvPlayerController>()?.release()
                koin?.getOrNull<RemoteSessionController>()?.stopDiscovery()
            }
            exitApplication()
        }

        val appViewModelStoreOwner = remember {
            object : ViewModelStoreOwner {
                override val viewModelStore: ViewModelStore = ViewModelStore()
            }
        }
        DisposableEffect(Unit) {
            onDispose {
                Logger.i(MAIN_LOG_TAG, "Disposing application ViewModelStore")
                appViewModelStoreOwner.viewModelStore.clear()
                if (GlobalContext.getOrNull() != null) {
                    stopKoin()
                }
            }
        }

        val effectiveDarkTheme = isDarkThemeOverride ?: isSystemInDarkTheme()

        // Open the native window immediately so Skiko/Direct3D initialization overlaps with
        // FindroidBoot (Koin, DataStore, SQLite, JellyfinApi) instead of waiting serially.
        Window(
            onCloseRequest = requestAppExit,
            state = windowState,
            decoration =
                WindowDecoration.Undecorated(
                    resizerThickness =
                        if (windowMode == DesktopWindowMode.FLOATING && !isNativeWinChromeInstalled)
                            5.dp
                        else 0.dp,
                ),
            resizable = true,
            title = stringResource(Res.string.app_name),
            onPreviewKeyEvent = { event -> previewKeyEventHandler?.invoke(event) ?: false },
        ) {
            val windowController =
                remember(window, windowState) {
                    DesktopWindowController(
                        window = window,
                        windowState = windowState,
                        onModeChanged = { windowMode = it },
                    )
                }
            SideEffect { windowControllerRef = windowController }

            val currentIsDarkTheme by rememberUpdatedState(effectiveDarkTheme)

            LaunchedEffect(window, windowMode, effectiveDarkTheme) {
                val useNativeCorners = WindowsNativeWindowChrome.isInstalled(window)
                applyWindowsWindowAttributes(
                    window = window,
                    rounded =
                        if (useNativeCorners) windowMode != DesktopWindowMode.FULLSCREEN
                        else windowMode == DesktopWindowMode.FLOATING,
                    isDarkTheme = effectiveDarkTheme,
                )
            }

            LaunchedEffect(window) {
                runCatching {
                    val bytes =
                        withContext(Dispatchers.IO) {
                            Res.readBytes("drawable/ic_launcher.png")
                        }
                    withContext(Dispatchers.IO) { applyDesktopWindowIcon(window, bytes) }
                }
                    .onFailure { Logger.w(MAIN_LOG_TAG, "Failed to load launcher icon bytes", it) }
            }

            LaunchedEffect(windowState.placement) {
                when (windowState.placement) {
                    WindowPlacement.Maximized -> windowController.onExternalMaximized()
                    WindowPlacement.Floating -> windowController.onExternalRestored()
                    else -> Unit
                }
            }

            DisposableEffect(window, windowController) {
                window.minimumSize = Dimension(640, 480)
                if (
                    window.isDisplayable &&
                        WindowsNativeWindowChrome.install(window) { windowController.isFullscreen }
                ) {
                    isNativeWinChromeInstalled = true
                    windowController.syncResizerForCurrentMode()
                }
                windowController.syncMaximizedBounds()
                val componentListener =
                    object : ComponentAdapter() {
                        override fun componentMoved(e: ComponentEvent?) {
                            windowController.syncMaximizedBounds()
                            windowController.onUserBoundsChanged(window.bounds)
                        }

                        override fun componentResized(e: ComponentEvent?) {
                            windowController.onUserBoundsChanged(window.bounds)
                        }
                    }
                val windowOpenedListener =
                    object : WindowAdapter() {
                        override fun windowOpened(e: WindowEvent?) {
                            if (
                                WindowsNativeWindowChrome.install(window) {
                                    windowController.isFullscreen
                                }
                            ) {
                                isNativeWinChromeInstalled = true
                                windowController.syncResizerForCurrentMode()
                            }
                            windowController.syncMaximizedBounds()
                            applyWindowsWindowAttributes(
                                window = window,
                                rounded = windowController.mode == DesktopWindowMode.FLOATING,
                                isDarkTheme = currentIsDarkTheme,
                            )
                        }
                    }
                window.addComponentListener(componentListener)
                window.addWindowListener(windowOpenedListener)
                onDispose {
                    window.removeComponentListener(componentListener)
                    window.removeWindowListener(windowOpenedListener)
                    WindowsNativeWindowChrome.uninstall(window)
                }
            }

            if (!isBootReady) {
                SharedFindroidTheme(darkTheme = effectiveDarkTheme) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Image(
                                painter = painterResource(Res.drawable.ic_logo),
                                contentDescription = null,
                                modifier = Modifier.size(64.dp).align(Alignment.Center),
                            )
                            DesktopWindowTitleBar(
                                windowScope = this@Window,
                                isMaximized = windowController.isMaximizedOrFullscreen,
                                onMinimize = windowController::minimize,
                                onToggleMaximize = windowController::toggleMaximize,
                                onCloseWindow = requestAppExit,
                                isDraggable = !windowController.isFullscreen,
                                onBeginDragFromMaximized =
                                    windowController::restoreForDragFromMaximized,
                                onSnapMaximize = windowController::maximize,
                                showBack = false,
                                onBack = {},
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        }
                    }
                }
            } else {
                val appPreferences: AppPreferences = koinInject()
                val platformPaths: PlatformPaths = koinInject()

                setSingletonImageLoaderFactory { context ->
                    val cacheEnabled = appPreferences.getValue(appPreferences.imageCache)
                    val cacheSizeBytes =
                        appPreferences.getValue(appPreferences.imageCacheSize).coerceAtLeast(1) *
                            1024L *
                            1024L
                    Logger.d(
                        MAIN_LOG_TAG,
                        "Configuring Coil ImageLoader (diskCacheEnabled=$cacheEnabled, maxBytes=$cacheSizeBytes)",
                    )
                    ImageLoader.Builder(context)
                        .components {
                            add(OkHttpNetworkFetcherFactory())
                            add(SvgDecoder.Factory())
                        }
                        .diskCachePolicy(
                            if (cacheEnabled) CachePolicy.ENABLED else CachePolicy.DISABLED,
                        )
                        .diskCache {
                            DiskCache.Builder()
                                .directory(platformPaths.cacheDir.resolve("image_cache"))
                                .maxSizeBytes(cacheSizeBytes)
                                .build()
                        }
                        .build()
                }

                CompositionLocalProvider(LocalViewModelStoreOwner provides appViewModelStoreOwner) {
                    DesktopRoot(
                        windowScope = this@Window,
                        windowState = windowState,
                        windowMode = windowMode,
                        windowController = windowController,
                        onDarkThemeResolved = { isDarkThemeOverride = it },
                        onRegisterKeyEventHandler = { previewKeyEventHandler = it },
                        onPipStateChanged = { pipState = it },
                        onExitApplication = requestAppExit,
                    )
                }
            }
        }

        // Pure Compose floating Picture-in-Picture window
        pipState?.let { activePip ->
            DesktopPictureInPictureWindow(
                controller = activePip.controller,
                onRestore = activePip.onRestore,
                onClose = activePip.onClose,
            )
        }
    }
}

private data class DesktopPipWindowHostState(
    val controller: DesktopMpvPlayerController,
    val onRestore: () -> Unit,
    val onClose: () -> Unit,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopRoot(
    windowScope: WindowScope,
    @Suppress("UNUSED_PARAMETER") windowState: WindowState,
    windowMode: DesktopWindowMode,
    windowController: DesktopWindowController,
    onDarkThemeResolved: (Boolean) -> Unit,
    onRegisterKeyEventHandler: (((KeyEvent) -> Boolean)?) -> Unit,
    onPipStateChanged: (DesktopPipWindowHostState?) -> Unit,
    onExitApplication: () -> Unit,
) {
    val appPreferences: AppPreferences = koinInject()
    val appBuildInfo: AppBuildInfo = koinInject()
    val platformPaths: PlatformPaths = koinInject()
    val repository: JellyfinRepository = koinInject()
    val downloader: Downloader = koinInject()
    val playerController: DesktopMpvPlayerController = koinInject()
    val remoteController: RemoteSessionController = koinInject()
    val syncPlayManager: SyncPlayManager = koinInject()
    val syncPlayTimeSync: SyncPlayTimeSync = koinInject()
    val accountSecurityManager: AccountSecurityManager = koinInject()
    val mainViewModel: MainViewModel = koinViewModel()
    val accountViewModel: AccountViewModel = koinViewModel()
    val syncPlayViewModel: SyncPlayViewModel = koinViewModel()
    val remoteControlViewModel: RemoteControlViewModel = koinViewModel()

    val mainState by mainViewModel.state.collectAsState()
    val accountState by accountViewModel.state.collectAsState()
    val isPlayerPipActive by
        remember(playerController) {
                playerController.state.map { it.isPipActive }.distinctUntilChanged()
            }
            .collectAsState(initial = playerController.state.value.isPipActive)
    val playerCurrentRequest by
        remember(playerController) {
                playerController.state.map { it.currentRequest }.distinctUntilChanged()
            }
            .collectAsState(initial = playerController.state.value.currentRequest)
    val remoteState by remoteController.state.collectAsState()
    val syncPlayState by syncPlayViewModel.state.collectAsState()
    val syncPlayTelemetry by syncPlayManager.telemetry.collectAsState()
    val themePref by
        appPreferences.observe(appPreferences.theme).collectAsState(Theme.SYSTEM.name.lowercase())
    val playerGesturesEnabled by
        appPreferences.observe(appPreferences.playerGestures).collectAsState(true)
    val playerControlsTimeoutSec by
        appPreferences
            .observe(appPreferences.playerControlsTimeout)
            .collectAsState(appPreferences.getValue(appPreferences.playerControlsTimeout))
    val playerSeekBackMs by
        appPreferences
            .observe(appPreferences.playerSeekBackInc)
            .collectAsState(appPreferences.getValue(appPreferences.playerSeekBackInc))
    val playerSeekForwardMs by
        appPreferences
            .observe(appPreferences.playerSeekForwardInc)
            .collectAsState(appPreferences.getValue(appPreferences.playerSeekForwardInc))
    val playerChapterMarkers by
        appPreferences
            .observe(appPreferences.playerChapterMarkers)
            .collectAsState(appPreferences.getValue(appPreferences.playerChapterMarkers))
    val playerDefaultResizeModePref by
        appPreferences
            .observe(appPreferences.playerDefaultResizeMode)
            .collectAsState(appPreferences.getValue(appPreferences.playerDefaultResizeMode))
    val playerPlaybackSpeedRemember by
        appPreferences
            .observe(appPreferences.playerPlaybackSpeedRemember)
            .collectAsState(appPreferences.getValue(appPreferences.playerPlaybackSpeedRemember))
    val playerPlaybackSpeed by
        appPreferences
            .observe(appPreferences.playerPlaybackSpeed)
            .collectAsState(appPreferences.getValue(appPreferences.playerPlaybackSpeed))
    val playerDialogueClarityDefault by
        appPreferences
            .observe(appPreferences.playerDialogueClarityDefault)
            .collectAsState(appPreferences.getValue(appPreferences.playerDialogueClarityDefault))
    val playerAmbientMode by
        appPreferences
            .observe(appPreferences.playerAmbientMode)
            .collectAsState(appPreferences.getValue(appPreferences.playerAmbientMode))
    val playerAutoplayNext by
        appPreferences
            .observe(appPreferences.playerAutoplayNext)
            .collectAsState(appPreferences.getValue(appPreferences.playerAutoplayNext))
    val mediaSegmentsAutoSkip by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsAutoSkip)
            .collectAsState(appPreferences.getValue(appPreferences.playerMediaSegmentsAutoSkip))
    val mediaSegmentsAutoSkipTypes by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsAutoSkipType)
            .collectAsState(appPreferences.getValue(appPreferences.playerMediaSegmentsAutoSkipType))
    val mediaSegmentsSkipButton by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsSkipButton)
            .collectAsState(appPreferences.getValue(appPreferences.playerMediaSegmentsSkipButton))
    val mediaSegmentsSkipButtonTypes by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsSkipButtonType)
            .collectAsState(
                appPreferences.getValue(appPreferences.playerMediaSegmentsSkipButtonType),
            )
    val mediaSegmentsNextEpisodeThresholdMs by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsNextEpisodeThreshold)
            .collectAsState(
                appPreferences.getValue(appPreferences.playerMediaSegmentsNextEpisodeThreshold),
            )
    val castEnabled by
        appPreferences
            .observe(appPreferences.castEnabled)
            .collectAsState(appPreferences.getValue(appPreferences.castEnabled))
    val mpvHwdecPref by
        appPreferences
            .observe(appPreferences.playerMpvHwdec)
            .collectAsState(appPreferences.getValue(appPreferences.playerMpvHwdec))
    val preferredAudioLangPref by
        appPreferences
            .observe(appPreferences.preferredAudioLanguage)
            .collectAsState(appPreferences.getValue(appPreferences.preferredAudioLanguage))
    val preferredSubtitleLangPref by
        appPreferences
            .observe(appPreferences.preferredSubtitleLanguage)
            .collectAsState(appPreferences.getValue(appPreferences.preferredSubtitleLanguage))
    val playerTrickplayEnabled by
        appPreferences
            .observe(appPreferences.playerTrickplay)
            .collectAsState(appPreferences.getValue(appPreferences.playerTrickplay))
    val playerGesturesVb by
        appPreferences
            .observe(appPreferences.playerGesturesVB)
            .collectAsState(appPreferences.getValue(appPreferences.playerGesturesVB))
    val playerGesturesSeek by
        appPreferences
            .observe(appPreferences.playerGesturesSeek)
            .collectAsState(appPreferences.getValue(appPreferences.playerGesturesSeek))
    val playerGesturesQuickSpeed by
        appPreferences
            .observe(appPreferences.playerGesturesQuickSpeed)
            .collectAsState(appPreferences.getValue(appPreferences.playerGesturesQuickSpeed))
    val mediaSegmentsSkipButtonDurationSec by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsSkipButtonDuration)
            .collectAsState(
                appPreferences.getValue(appPreferences.playerMediaSegmentsSkipButtonDuration),
            )
    val mediaSegmentsAutoSkipMode by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsAutoSkipMode)
            .collectAsState(
                appPreferences.getValue(appPreferences.playerMediaSegmentsAutoSkipMode),
            )
    val playerDefaultQualityPref by
        appPreferences
            .observe(appPreferences.playerDefaultQuality)
            .collectAsState(appPreferences.getValue(appPreferences.playerDefaultQuality))
    val playerRememberQuality by
        appPreferences
            .observe(appPreferences.playerRememberQuality)
            .collectAsState(appPreferences.getValue(appPreferences.playerRememberQuality))
    val castMaxBitrateKbps by
        appPreferences
            .observe(appPreferences.castMaxBitrateKbps)
            .collectAsState(appPreferences.getValue(appPreferences.castMaxBitrateKbps))
    val segColorIntro by
        appPreferences
            .observe(appPreferences.prefSegmentColorIntro)
            .collectAsState(appPreferences.getValue(appPreferences.prefSegmentColorIntro))
    val segColorOutro by
        appPreferences
            .observe(appPreferences.prefSegmentColorOutro)
            .collectAsState(appPreferences.getValue(appPreferences.prefSegmentColorOutro))
    val segColorRecap by
        appPreferences
            .observe(appPreferences.prefSegmentColorRecap)
            .collectAsState(appPreferences.getValue(appPreferences.prefSegmentColorRecap))
    val segColorPreview by
        appPreferences
            .observe(appPreferences.prefSegmentColorPreview)
            .collectAsState(appPreferences.getValue(appPreferences.prefSegmentColorPreview))
    val segColorCommercial by
        appPreferences
            .observe(appPreferences.prefSegmentColorCommercial)
            .collectAsState(appPreferences.getValue(appPreferences.prefSegmentColorCommercial))

    val segmentColorsMap =
        remember(
            segColorIntro,
            segColorOutro,
            segColorRecap,
            segColorPreview,
            segColorCommercial,
        ) {
            mapOf(
                FindroidSegmentType.INTRO to Color(segColorIntro),
                FindroidSegmentType.OUTRO to Color(segColorOutro),
                FindroidSegmentType.RECAP to Color(segColorRecap),
                FindroidSegmentType.PREVIEW to Color(segColorPreview),
                FindroidSegmentType.COMMERCIAL to Color(segColorCommercial),
            )
        }

    LaunchedEffect(preferredAudioLangPref, preferredSubtitleLangPref) {
        playerController.setPreferredLanguages(preferredAudioLangPref, preferredSubtitleLangPref)
    }

    val defaultAspectRatioMode =
        when (PlayerResizeMode.fromValue(playerDefaultResizeModePref)) {
            PlayerResizeMode.FIT -> AspectRatioMode.FIT
            PlayerResizeMode.ZOOM -> AspectRatioMode.CROP
            PlayerResizeMode.FILL -> AspectRatioMode.STRETCH
        }

    LaunchedEffect(mpvHwdecPref) {
        val desktopHwdec =
            when (mpvHwdecPref) {
                "auto-copy",
                "auto-safe",
                "no" -> mpvHwdecPref
                else -> "auto-copy"
            }
        playerController.setHwdec(desktopHwdec)
    }

    val isDarkTheme =
        when (themePref) {
            Theme.LIGHT.name.lowercase() -> false
            Theme.DARK.name.lowercase() -> true
            else -> isSystemInDarkTheme()
        }

    val appState = rememberDesktopAppState(DesktopRoute.Home)
    val searchFocusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val window = windowScope.window
    val windowControllerRef = windowController
    val exitApplication = onExitApplication

    LaunchedEffect(isDarkTheme) { onDarkThemeResolved(isDarkTheme) }

    LaunchedEffect(appState.refreshTrigger, appState.isScreenLoading) {
        if (appState.refreshTrigger > 0 && appState.isRefreshing) {
            delay(350L)
            var waitedMs = 350L
            while (appState.isScreenLoading && waitedMs < 15_000L) {
                delay(100L)
                waitedMs += 100L
            }
            appState.isRefreshing = false
        }
    }

    LaunchedEffect(isPlayerPipActive, playerCurrentRequest) {
        val req = playerCurrentRequest
        if (isPlayerPipActive && req != null) {
            onPipStateChanged(
                DesktopPipWindowHostState(
                    controller = playerController,
                    onRestore = {
                        Logger.d(MAIN_LOG_TAG, "Restoring player from PiP for item=${req.itemId}")
                        playerController.setPipActive(false)
                        appState.navigate(DesktopRoute.Player(req))
                    },
                    onClose = {
                        Logger.d(MAIN_LOG_TAG, "Closing PiP window and stopping playback")
                        playerController.setPipActive(false)
                        playerController.stop()
                    },
                ),
            )
        } else {
            onPipStateChanged(null)
        }
    }
    DisposableEffect(Unit) { onDispose { onPipStateChanged(null) } }

    val syncPlaySummary =
        syncPlayState.activeGroup?.let { group ->
            stringResource(
                Res.string.syncplay_active_summary,
                group.groupName,
                syncPlayState.totalSessionCount,
            )
        }
    val syncPlayTelemetrySummary =
        if (syncPlayState.isActive && syncPlayTelemetry.isCalibrated) {
            val rttText =
                stringResource(Res.string.syncplay_telemetry_rtt_ms, syncPlayTelemetry.rttMs)
            val driftMs = syncPlayTelemetry.driftMs.roundToLong()
            val driftSigned = if (driftMs >= 0L) "+$driftMs" else "$driftMs"
            val driftText =
                stringResource(
                    Res.string.syncplay_telemetry_drift_ms,
                    driftSigned,
                )
            "$rttText · $driftText"
        } else {
            null
        }
    var syncPlayTransientBanner by remember { mutableStateOf<String?>(null) }
    var syncPlayTransientSeq by remember { mutableStateOf(0L) }
    var activeRemoteMessage by remember { mutableStateOf<RemoteUiEvent.DisplayMessage?>(null) }
    var activeRemoteMessageSeq by remember { mutableStateOf(0L) }

    val syncPlayPersistentBanner =
        when {
            syncPlayState.isActive &&
                (syncPlayState.connectionStatus == SyncPlayConnectionStatus.RECONNECTING ||
                    syncPlayState.connectionStatus == SyncPlayConnectionStatus.CONNECTING) ->
                stringResource(Res.string.syncplay_status_reconnecting)
            syncPlayState.isActive &&
                syncPlayState.connectionStatus == SyncPlayConnectionStatus.DISCONNECTED ->
                stringResource(Res.string.syncplay_status_disconnected)
            syncPlayState.isActive &&
                (syncPlayState.activeGroup?.state == GroupStateType.WAITING ||
                    syncPlayState.isCommandPending) ->
                stringResource(Res.string.syncplay_waiting_for_group)
            else -> null
        }
    val syncPlayBannerMessage = syncPlayPersistentBanner ?: syncPlayTransientBanner

    var activePlayerItem by remember { mutableStateOf<FindroidItem?>(null) }
    var activeMediaSource by remember { mutableStateOf<FindroidSource?>(null) }
    var qualityReloadJob by remember { mutableStateOf<Job?>(null) }
    var activeQualityKey by remember {
        mutableStateOf(
            if (playerRememberQuality) playerDefaultQualityPref else "original",
        )
    }
    var pendingSwitchUnlockUser by remember { mutableStateOf<User?>(null) }
    var profilePickerBackStack by remember { mutableStateOf<List<DesktopRoute>>(emptyList()) }

    LaunchedEffect(mainState.showProfilePicker) {
        if (!mainState.showProfilePicker) {
            profilePickerBackStack = emptyList()
        }
    }

    LaunchedEffect(
        castEnabled,
        mainState.isLoading,
        mainState.showProfilePicker,
        mainState.lockedActiveUser,
    ) {
        if (!castEnabled) {
            remoteController.stopDiscovery()
        } else if (
            !mainState.isLoading &&
                !mainState.showProfilePicker &&
                mainState.lockedActiveUser == null
        ) {
            delay(400L)
            remoteController.startDiscovery()
        }
    }

    LaunchedEffect(
        mainState.currentUserId,
        mainState.isLoading,
        mainState.showProfilePicker,
        mainState.lockedActiveUser,
    ) {
        if (
            !mainState.isLoading &&
                !mainState.showProfilePicker &&
                mainState.lockedActiveUser == null &&
                mainState.currentUserId != null
        ) {
            accountViewModel.loadData()
            syncPlayViewModel.refreshGroups()
        }
    }

    LaunchedEffect(
        mainState.isLoading,
        mainState.showProfilePicker,
        mainState.lockedActiveUser,
    ) {
        if (
            !mainState.isLoading &&
                !mainState.showProfilePicker &&
                mainState.lockedActiveUser == null
        ) {
            delay(400L)
            remoteControlViewModel.receiver.configureDeviceCapabilities(
                supportsTvNavigation = false,
            )
            remoteControlViewModel.receiver.onAppForegrounded()
        }
    }

    LaunchedEffect(Unit) {
        accountViewModel.events.collect { event ->
            if (event is AccountEvent.UserSwitched) {
                appState.isAccountMenuOpen = false
                syncPlayViewModel.refreshGroups()
                appState.navigate(DesktopRoute.Home, clearHistory = true)
            }
        }
    }

    LaunchedEffect(remoteState.isConnected) {
        if (remoteState.isConnected) {
            syncPlayViewModel.onBeforeCastConnected()
        }
    }

    LaunchedEffect(syncPlayManager) {
        syncPlayManager.notifications.collect { notification ->
            val msg =
                when (notification) {
                    is SyncPlayNotification.UserJoined ->
                        getString(Res.string.syncplay_user_joined, notification.username)
                    is SyncPlayNotification.UserLeft ->
                        getString(Res.string.syncplay_user_left, notification.username)
                    is SyncPlayNotification.RemoteCommandReceived ->
                        when (notification.command) {
                            SendCommandType.PAUSE -> getString(Res.string.syncplay_paused_by_group)
                            SendCommandType.UNPAUSE ->
                                getString(Res.string.syncplay_resumed_by_group)
                            SendCommandType.SEEK -> getString(Res.string.syncplay_seeked_by_group)
                            SendCommandType.STOP -> getString(Res.string.syncplay_stopped_by_group)
                        }
                    SyncPlayNotification.Reconnected -> getString(Res.string.syncplay_reconnected)
                    SyncPlayNotification.GroupLeft -> getString(Res.string.syncplay_group_left)
                    SyncPlayNotification.GroupDoesNotExist ->
                        getString(Res.string.syncplay_group_not_found)
                    SyncPlayNotification.LibraryAccessDenied ->
                        getString(Res.string.syncplay_library_access_denied)
                    SyncPlayNotification.SkipToSync -> getString(Res.string.syncplay_skip_to_sync)
                    is SyncPlayNotification.Error -> notification.message
                }
            if (msg.isNotBlank()) {
                syncPlayTransientBanner = msg
                syncPlayTransientSeq++
            }
        }
    }

    LaunchedEffect(syncPlayTransientBanner, syncPlayTransientSeq) {
        if (syncPlayTransientBanner != null) {
            delay(2_500L)
            syncPlayTransientBanner = null
        }
    }

    LaunchedEffect(remoteControlViewModel) {
        remoteControlViewModel.uiEvents.collect { event ->
            if (event is RemoteUiEvent.DisplayMessage) {
                activeRemoteMessage = event
                activeRemoteMessageSeq++
            }
        }
    }

    LaunchedEffect(activeRemoteMessage, activeRemoteMessageSeq) {
        val current = activeRemoteMessage ?: return@LaunchedEffect
        val timeoutMs = (current.timeoutMs ?: 5_000L).coerceIn(1_500L, 15_000L)
        delay(timeoutMs)
        activeRemoteMessage = null
    }

    LaunchedEffect(
        mainState.isLoading,
        mainState.hasServers,
        mainState.hasCurrentUser,
        mainState.showProfilePicker,
    ) {
        if (!mainState.isLoading && !mainState.showProfilePicker) {
            val inSetup =
                appState.currentRoute.isSetupRoute() ||
                    appState.currentRoute is DesktopRoute.AccountManagement
            when {
                !mainState.hasServers && !inSetup -> {
                    Logger.i(MAIN_LOG_TAG, "No servers configured; redirecting to SetupAddServer")
                    appState.navigate(DesktopRoute.SetupAddServer, clearHistory = true)
                }
                mainState.hasServers && !mainState.hasCurrentUser && !inSetup -> {
                    Logger.i(MAIN_LOG_TAG, "No active user selected; redirecting to SetupUsers")
                    appState.navigate(DesktopRoute.SetupUsers, clearHistory = true)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        Logger.i(
            MAIN_LOG_TAG,
            "DesktopRoot initialized (version=${appBuildInfo.versionName}, debug=${appBuildInfo.isDebug}, filesDir=${platformPaths.filesDir})",
        )
        onDispose {
            Logger.i(MAIN_LOG_TAG, "DesktopRoot shutting down; releasing remote and player")
            remoteController.stopDiscovery()
            playerController.release()
        }
    }

    fun playItemLocally(
        item: FindroidItem,
        replaceCurrentPlayer: Boolean = false,
        qualityKeyOverride: String? = null,
        startPositionOverrideMs: Long? = null,
        skipSyncPlayQueueStart: Boolean = false,
        mediaSourceIdOverride: String? = null,
    ) {
        scope.launch {
            val playableItem = resolvePlayableItem(repository, item)
            if (playableItem == null) {
                Logger.w(
                    MAIN_LOG_TAG,
                    "No playable episode found for item=${item.id} ('${item.name}'); opening detail screen",
                )
                appState.navigateToItem(item)
                return@launch
            }
            val chosenKey =
                qualityKeyOverride
                    ?: if (playerRememberQuality) playerDefaultQualityPref else "original"
            val quality = DesktopVideoQualityOption.fromKey(chosenKey)
            val startPosMs =
                startPositionOverrideMs ?: (playableItem.playbackPositionTicks / 10_000L)
            Logger.d(
                MAIN_LOG_TAG,
                "Preparing local playback for item=${playableItem.id} ('${playableItem.name}', quality=${quality.key}, replace=$replaceCurrentPlayer)",
            )
            if (!skipSyncPlayQueueStart && syncPlayState.isActive) {
                syncPlayViewModel.startPlayback(playableItem.id, startPosMs)
            }
            val chapterFallbackLabel = getString(Res.string.chapter_fallback, 1)
            val chapterPrefix = chapterFallbackLabel.substringBefore("1").trim()
            val req =
                resolvePlaybackRequest(
                    repository = repository,
                    item = playableItem,
                    quality = quality,
                    maxBitrateKbps = castMaxBitrateKbps,
                    preferredAudioLang = preferredAudioLangPref,
                    preferredSubtitleLang = preferredSubtitleLangPref,
                    startPositionMs = startPosMs,
                    backdropUrl = playableItem.backdropUrl(),
                    chapterFallbackFormatter = { idx ->
                        if (chapterPrefix.isNotEmpty()) "$chapterPrefix $idx" else "$idx"
                    },
                    mediaSourceIdOverride = mediaSourceIdOverride,
                ) ?: return@launch
            activeQualityKey = quality.key
            activePlayerItem = playableItem
            activeMediaSource =
                (playableItem as? FindroidSources)?.sources?.firstOrNull {
                    it.id == req.mediaSourceId
                } ?: (playableItem as? FindroidSources)?.sources?.firstOrNull()
            playerController.setPipActive(false)
            if (replaceCurrentPlayer && appState.currentRoute is DesktopRoute.Player) {
                appState.goBack()
            }
            appState.navigate(DesktopRoute.Player(req))
        }
    }

    LaunchedEffect(syncPlayViewModel) {
        syncPlayViewModel.navigationEvents.collect { event ->
            if (event is SyncPlayNavigationEvent.LaunchPlayer) {
                val item =
                    runCatching { repository.getItem(event.itemId) }
                        .onFailure {
                            Logger.w(
                                MAIN_LOG_TAG,
                                "Failed to load SyncPlay item=${event.itemId}",
                                it,
                            )
                        }
                        .getOrNull() ?: return@collect
                playItemLocally(
                    item = item,
                    replaceCurrentPlayer = true,
                    startPositionOverrideMs = event.startPositionMs,
                    skipSyncPlayQueueStart = true,
                )
            }
        }
    }

    LaunchedEffect(remoteControlViewModel) {
        remoteControlViewModel.navigationEvents.collect { event ->
            if (event is RemoteNavigationEvent.LaunchPlayer) {
                val item =
                    runCatching { repository.getItem(event.itemId) }
                        .onFailure {
                            Logger.w(
                                MAIN_LOG_TAG,
                                "Failed to load remote Play item=${event.itemId}",
                                it,
                            )
                        }
                        .getOrNull() ?: return@collect
                playItemLocally(
                    item = item,
                    replaceCurrentPlayer = true,
                    startPositionOverrideMs = event.startPositionMs,
                    skipSyncPlayQueueStart = true,
                )
            }
        }
    }

    val syncPlayBridge =
        remember(playerController, syncPlayManager, syncPlayTimeSync) {
            DesktopSyncPlayBridge(
                controller = playerController,
                syncPlayManager = syncPlayManager,
                timeSync = syncPlayTimeSync,
                scope = scope,
                onLoadGroupItem = { itemId, startPosMs ->
                    scope.launch {
                        val item =
                            runCatching { repository.getItem(itemId) }
                                .onFailure {
                                    Logger.w(
                                        MAIN_LOG_TAG,
                                        "Failed to load SyncPlay queue item=$itemId",
                                        it,
                                    )
                                }
                                .getOrNull() ?: return@launch
                        playItemLocally(
                            item = item,
                            replaceCurrentPlayer = true,
                            startPositionOverrideMs = startPosMs,
                            skipSyncPlayQueueStart = true,
                        )
                    }
                },
                onClosePlayer = {
                    playerController.stop()
                    if (appState.currentRoute is DesktopRoute.Player) {
                        appState.goBack()
                    }
                },
            )
        }

    DisposableEffect(windowController, isPlayerPipActive, remoteState, appState.currentRoute) {
        onRegisterKeyEventHandler { event ->
            if (event.type != KeyEventType.KeyDown) return@onRegisterKeyEventHandler false

            val isSetup = appState.currentRoute.isSetupRoute()
            val isPlayer = appState.currentRoute is DesktopRoute.Player && !isPlayerPipActive

            // F11 toggles fullscreen cleanly across the main app (player handles its own F11)
            if (!isPlayer && event.key == Key.F11) {
                windowControllerRef.toggleFullscreen()
                return@onRegisterKeyEventHandler true
            }

            // Global Ctrl+K / Cmd+K focuses search pill (only inside main app shell)
            if (
                !isSetup &&
                    !isPlayer &&
                    (event.isCtrlPressed || event.isMetaPressed) &&
                    event.key == Key.K
            ) {
                appState.isSearchPopoverOpen = true
                searchFocusRequester.requestFocus()
                return@onRegisterKeyEventHandler true
            }

            // Keyboard navigation & refresh shortcuts (replacing removed title-bar buttons)
            if (!isSetup && !isPlayer) {
                when {
                    event.isAltPressed && event.key == Key.DirectionLeft -> {
                        appState.goBack()
                        return@onRegisterKeyEventHandler true
                    }
                    event.isAltPressed && event.key == Key.DirectionRight -> {
                        appState.goForward()
                        return@onRegisterKeyEventHandler true
                    }
                    event.key == Key.F5 ||
                        ((event.isCtrlPressed || event.isMetaPressed) && event.key == Key.R) -> {
                        appState.refresh()
                        return@onRegisterKeyEventHandler true
                    }
                }
            }

            // Esc closes modal overlays / side panels cleanly, or exits main-app fullscreen
            if (event.key == Key.Escape) {
                when {
                    appState.isSettingsOpen -> {
                        appState.isSettingsOpen = false
                        return@onRegisterKeyEventHandler true
                    }
                    appState.isSyncPlayOpen -> {
                        appState.isSyncPlayOpen = false
                        return@onRegisterKeyEventHandler true
                    }
                    appState.isAccountMenuOpen -> {
                        appState.isAccountMenuOpen = false
                        return@onRegisterKeyEventHandler true
                    }
                    appState.isRemotePickerOpen -> {
                        appState.isRemotePickerOpen = false
                        return@onRegisterKeyEventHandler true
                    }
                    appState.isSearchPopoverOpen -> {
                        appState.isSearchPopoverOpen = false
                        return@onRegisterKeyEventHandler true
                    }
                    !isPlayer && windowMode == DesktopWindowMode.FULLSCREEN -> {
                        windowControllerRef.exitFullscreen()
                        return@onRegisterKeyEventHandler true
                    }
                }
            }

            // Arrow keys OR WASD drive the Remote Control D-pad when expanded in Remote Mode
            if (
                !isSetup &&
                    !isPlayer &&
                    remoteState.isConnected &&
                    remoteState.isExpandedPanelOpen &&
                    remoteState.isRemoteControlMode &&
                    !appState.isSearchPopoverOpen &&
                    !appState.isSettingsOpen &&
                    !appState.isSyncPlayOpen &&
                    !appState.isRemotePickerOpen
            ) {
                val cmd =
                    when (event.key) {
                        Key.DirectionUp,
                        Key.W -> FindroidRemoteCommand.MOVE_UP
                        Key.DirectionDown,
                        Key.S -> FindroidRemoteCommand.MOVE_DOWN
                        Key.DirectionLeft,
                        Key.A -> FindroidRemoteCommand.MOVE_LEFT
                        Key.DirectionRight,
                        Key.D -> FindroidRemoteCommand.MOVE_RIGHT
                        Key.Enter,
                        Key.Spacebar -> FindroidRemoteCommand.SELECT
                        Key.Backspace -> FindroidRemoteCommand.BACK
                        Key.H -> FindroidRemoteCommand.GO_HOME
                        else -> null
                    }
                if (cmd != null) {
                    remoteController.sendRemoteCommand(cmd)
                    return@onRegisterKeyEventHandler true
                }
            }
            false
        }
        onDispose { onRegisterKeyEventHandler(null) }
    }

    SharedFindroidTheme(darkTheme = isDarkTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            val isProfilePickerMode =
                mainState.hasServers && mainState.hasCurrentServer && mainState.showProfilePicker
            val lockedActiveUser = mainState.lockedActiveUser
            val isPlayerRoute = appState.currentRoute is DesktopRoute.Player && !isPlayerPipActive
            val isSetupRoute = appState.currentRoute.isSetupRoute()

            DisposableEffect(window) {
                val focusListener =
                    object : WindowFocusListener {
                        override fun windowGainedFocus(e: WindowEvent?) {
                            accountSecurityManager.onAppForegrounded()
                            syncPlayViewModel.onAppForegrounded()
                            syncPlayManager.setAppBackgrounded(false)
                            remoteControlViewModel.receiver.onAppForegrounded()
                        }

                        override fun windowLostFocus(e: WindowEvent?) {
                            accountSecurityManager.onAppBackgrounded()
                        }
                    }
                val stateListener = WindowStateListener { e ->
                    val wasMaximized = (e.oldState and java.awt.Frame.MAXIMIZED_BOTH) != 0
                    val isMaximizedNow = (e.newState and java.awt.Frame.MAXIMIZED_BOTH) != 0
                    if (isMaximizedNow) {
                        windowController.onExternalMaximized()
                    } else if (wasMaximized) {
                        windowController.onExternalRestored()
                    }
                    val wasIconified = (e.oldState and java.awt.Frame.ICONIFIED) != 0
                    val isIconified = (e.newState and java.awt.Frame.ICONIFIED) != 0
                    if (!wasIconified && isIconified) {
                        accountSecurityManager.onAppBackgrounded()
                        syncPlayManager.setAppBackgrounded(true)
                        remoteControlViewModel.receiver.onAppBackgrounded()
                    } else if (wasIconified && !isIconified) {
                        accountSecurityManager.onAppForegrounded()
                        syncPlayViewModel.onAppForegrounded()
                        syncPlayManager.setAppBackgrounded(false)
                        remoteControlViewModel.receiver.onAppForegrounded()
                    }
                }
                window.addWindowFocusListener(focusListener)
                window.addWindowStateListener(stateListener)
                onDispose {
                    window.removeWindowFocusListener(focusListener)
                    window.removeWindowStateListener(stateListener)
                }
            }

            val isLocalPlaybackActive = isPlayerRoute || isPlayerPipActive
            DisposableEffect(isLocalPlaybackActive) {
                if (!isLocalPlaybackActive) return@DisposableEffect onDispose {}
                val target =
                    DesktopRemotePlaybackTarget(
                        playerController = playerController,
                        onPlayItem = { itemId, startPosMs, _, _ ->
                            scope.launch {
                                val item =
                                    runCatching { repository.getItem(itemId) }.getOrNull()
                                        ?: return@launch
                                playItemLocally(
                                    item = item,
                                    replaceCurrentPlayer = true,
                                    startPositionOverrideMs = startPosMs,
                                    skipSyncPlayQueueStart = true,
                                )
                            }
                        },
                        onPlay = { syncPlayBridge.onUserPlay() },
                        onPause = { syncPlayBridge.onUserPause() },
                        onTogglePlayPause = { syncPlayBridge.onUserTogglePlayPause() },
                        onStop = {
                            playerController.stop()
                            playerController.setPipActive(false)
                            if (appState.currentRoute is DesktopRoute.Player) {
                                appState.goBack()
                            }
                        },
                        onSeekTo = { syncPlayBridge.onUserSeek(it) },
                        onSeekBy = { delta ->
                            val maxDur = playerController.state.value.durationMs.coerceAtLeast(0L)
                            val targetPos =
                                (playerController.state.value.positionMs + delta)
                                    .coerceAtLeast(0L)
                                    .let { if (maxDur > 0L) it.coerceAtMost(maxDur) else it }
                            syncPlayBridge.onUserSeek(targetPos)
                        },
                        onNextTrack = { syncPlayBridge.onUserNextItem() },
                        onPreviousTrack = { syncPlayBridge.onUserPreviousItem() },
                        seekBackMs = { playerSeekBackMs.coerceAtLeast(1_000L) },
                        seekForwardMs = { playerSeekForwardMs.coerceAtLeast(1_000L) },
                    )
                remoteControlViewModel.receiver.registerPlaybackTarget(target)
                onDispose { remoteControlViewModel.receiver.unregisterPlaybackTarget(target) }
            }

            DisposableEffect(isPlayerRoute, syncPlayBridge) {
                if (isPlayerRoute) {
                    syncPlayBridge.attach()
                }
                onDispose {
                    if (isPlayerRoute) {
                        syncPlayBridge.detach()
                    }
                }
            }

            when {
                // 0. Wait for initial DB/prefs state before composing Home or Profile Picker
                mainState.isLoading -> {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Image(
                                painter = painterResource(Res.drawable.ic_logo),
                                contentDescription = null,
                                modifier = Modifier.size(64.dp).align(Alignment.Center),
                            )
                            DesktopWindowTitleBar(
                                windowScope = windowScope,
                                isMaximized = windowController.isMaximizedOrFullscreen,
                                onMinimize = windowController::minimize,
                                onToggleMaximize = windowController::toggleMaximize,
                                onCloseWindow = exitApplication,
                                isDraggable = !windowController.isFullscreen,
                                onBeginDragFromMaximized =
                                    windowController::restoreForDragFromMaximized,
                                onSnapMaximize = windowController::maximize,
                                showBack = false,
                                onBack = {},
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        }
                    }
                }

                // 0a. Who's Watching? Profile Picker (with nested Manage / Account / Login)
                isProfilePickerMode -> {
                    val subRoute = profilePickerBackStack.lastOrNull()
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (subRoute) {
                            null ->
                                DesktopProfilePickerScreen(
                                    onProfileSelected = { selectedId ->
                                        Logger.i(
                                            MAIN_LOG_TAG,
                                            "Profile selected from picker: user=$selectedId",
                                        )
                                        profilePickerBackStack = emptyList()
                                        appState.navigate(DesktopRoute.Home, clearHistory = true)
                                        mainViewModel.dismissProfilePicker(selectedId)
                                    },
                                    onManageProfiles = {
                                        profilePickerBackStack = listOf(DesktopRoute.SetupUsers)
                                    },
                                    onAddAccount = {
                                        profilePickerBackStack = listOf(DesktopRoute.SetupLogin())
                                    },
                                )
                            DesktopRoute.SetupUsers ->
                                DesktopUsersScreen(
                                    onNavigateHome = {
                                        profilePickerBackStack = emptyList()
                                        appState.navigate(DesktopRoute.Home, clearHistory = true)
                                        mainViewModel.dismissProfilePicker()
                                    },
                                    onAddUser = {
                                        profilePickerBackStack =
                                            profilePickerBackStack + DesktopRoute.SetupLogin()
                                    },
                                    onChangeServer = {
                                        profilePickerBackStack =
                                            profilePickerBackStack + DesktopRoute.SetupServers
                                    },
                                    onManageUser = { uid ->
                                        profilePickerBackStack =
                                            profilePickerBackStack +
                                                DesktopRoute.AccountManagement(uid)
                                    },
                                    onPublicUserClick = { username ->
                                        profilePickerBackStack =
                                            profilePickerBackStack +
                                                DesktopRoute.SetupLogin(username)
                                    },
                                    onBack = {
                                        profilePickerBackStack = profilePickerBackStack.dropLast(1)
                                    },
                                )
                            is DesktopRoute.AccountManagement ->
                                DesktopAccountManagementScreen(
                                    userId = subRoute.userId,
                                    onBack = {
                                        profilePickerBackStack = profilePickerBackStack.dropLast(1)
                                    },
                                )
                            is DesktopRoute.SetupLogin ->
                                DesktopLoginScreen(
                                    prefilledUsername = subRoute.prefilledUsername,
                                    onSuccess = {
                                        profilePickerBackStack = emptyList()
                                        appState.navigate(DesktopRoute.Home, clearHistory = true)
                                        mainViewModel.dismissProfilePicker()
                                    },
                                    onChangeServer = {
                                        profilePickerBackStack =
                                            profilePickerBackStack + DesktopRoute.SetupServers
                                    },
                                    onBack = {
                                        profilePickerBackStack = profilePickerBackStack.dropLast(1)
                                    },
                                )
                            DesktopRoute.SetupServers ->
                                DesktopServersScreen(
                                    onAddServer = {
                                        profilePickerBackStack =
                                            profilePickerBackStack + DesktopRoute.SetupAddServer
                                    },
                                    onServerActivated = {
                                        profilePickerBackStack = emptyList()
                                    },
                                    onManageAddresses = { id ->
                                        profilePickerBackStack =
                                            profilePickerBackStack +
                                                DesktopRoute.SetupServerAddresses(id)
                                    },
                                    onBack = {
                                        profilePickerBackStack = profilePickerBackStack.dropLast(1)
                                    },
                                )
                            DesktopRoute.SetupAddServer ->
                                DesktopAddServerScreen(
                                    onSuccess = {
                                        profilePickerBackStack =
                                            profilePickerBackStack.dropLast(1) +
                                                DesktopRoute.SetupLogin()
                                    },
                                    onBack = {
                                        profilePickerBackStack = profilePickerBackStack.dropLast(1)
                                    },
                                )
                            is DesktopRoute.SetupServerAddresses ->
                                DesktopServerAddressesScreen(
                                    serverId = subRoute.serverId,
                                    onBack = {
                                        profilePickerBackStack = profilePickerBackStack.dropLast(1)
                                    },
                                )
                            else -> Unit
                        }

                        DesktopWindowTitleBar(
                            windowScope = windowScope,
                            isMaximized = windowController.isMaximizedOrFullscreen,
                            onMinimize = windowController::minimize,
                            onToggleMaximize = windowController::toggleMaximize,
                            onCloseWindow = exitApplication,
                            isDraggable = !windowController.isFullscreen,
                            onBeginDragFromMaximized =
                                windowController::restoreForDragFromMaximized,
                            onSnapMaximize = windowController::maximize,
                            showBack = profilePickerBackStack.isNotEmpty(),
                            onBack = {
                                profilePickerBackStack = profilePickerBackStack.dropLast(1)
                            },
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }

                // 0b. Locked Active Account PIN Challenge
                lockedActiveUser != null -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        DesktopAccountUnlockOverlay(
                            user = lockedActiveUser,
                            isDismissible = false,
                            canSwitchProfile = mainState.canSwitchProfileFromLock,
                            onSwitchProfile = { mainViewModel.requestProfilePicker() },
                            onUnlocked = { unlockedId ->
                                mainViewModel.unlockActiveUser(unlockedId)
                            },
                            onAccountRemoved = {},
                        )

                        DesktopWindowTitleBar(
                            windowScope = windowScope,
                            isMaximized = windowController.isMaximizedOrFullscreen,
                            onMinimize = windowController::minimize,
                            onToggleMaximize = windowController::toggleMaximize,
                            onCloseWindow = exitApplication,
                            isDraggable = !windowController.isFullscreen,
                            onBeginDragFromMaximized =
                                windowController::restoreForDragFromMaximized,
                            onSnapMaximize = windowController::maximize,
                            showBack = false,
                            onBack = {},
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }

                // 1. In-window tablet-parity libmpv player (pure Compose UI over Render API)
                isPlayerRoute -> {
                    val playerRoute = appState.currentRoute as DesktopRoute.Player
                    var resolvedItem by
                        remember(playerRoute.request.itemId) {
                            mutableStateOf(
                                activePlayerItem?.takeIf { it.id == playerRoute.request.itemId },
                            )
                        }
                    var currentShow by
                        remember(playerRoute.request.itemId) {
                            mutableStateOf<FindroidShow?>(null)
                        }
                    var seasons by
                        remember(playerRoute.request.itemId) {
                            mutableStateOf<List<FindroidSeason>>(emptyList())
                        }
                    var selectedSeasonId by
                        remember(playerRoute.request.itemId) {
                            mutableStateOf<Uuid?>(null)
                        }
                    var seasonEpisodes by
                        remember(playerRoute.request.itemId) {
                            mutableStateOf<List<FindroidEpisode>>(emptyList())
                        }
                    var previousEpisode by
                        remember(playerRoute.request.itemId) {
                            mutableStateOf<FindroidEpisode?>(null)
                        }
                    var nextEpisode by
                        remember(playerRoute.request.itemId) {
                            mutableStateOf<FindroidEpisode?>(null)
                        }
                    var handledEpisodeCompletion by
                        remember(playerRoute.request.itemId) { mutableStateOf(false) }

                    val playerResolution by
                        remember(playerController) {
                                playerController.state
                                    .map { it.stats.width to it.stats.height }
                                    .distinctUntilChanged()
                            }
                            .collectAsState(
                                initial =
                                    playerController.state.value.stats.width to
                                        playerController.state.value.stats.height,
                            )

                    LaunchedEffect(resolvedItem?.id) {
                        val ep = resolvedItem as? FindroidEpisode ?: return@LaunchedEffect
                        if (handledEpisodeCompletion) return@LaunchedEffect
                        playerController.state.collect { ps ->
                            if (handledEpisodeCompletion) return@collect
                            val completed =
                                ps.status == PlaybackStatus.ENDED ||
                                    (ps.durationMs > 0L &&
                                        ps.positionMs >= (ps.durationMs * 0.90).toLong())
                            if (completed) {
                                handledEpisodeCompletion = true
                                scope.launch {
                                    handleDesktopEpisodeCompleted(
                                        episode = ep,
                                        repository = repository,
                                        downloader = downloader,
                                        appPreferences = appPreferences,
                                        downloadsDir = File(platformPaths.downloadsDir.toString()),
                                    )
                                }
                            }
                        }
                    }

                    LaunchedEffect(playerRoute.request.itemId) {
                        previousEpisode = null
                        nextEpisode = null
                        currentShow = null
                        seasons = emptyList()
                        seasonEpisodes = emptyList()
                        val cachedItem = activePlayerItem?.takeIf {
                            it.id == playerRoute.request.itemId
                        }
                        if (cachedItem != null) {
                            resolvedItem = cachedItem
                        }
                        val item =
                            if (
                                cachedItem == null ||
                                    (cachedItem as? FindroidSources)?.trickplayInfo.isNullOrEmpty()
                            ) {
                                runCatching { repository.getItem(playerRoute.request.itemId) }
                                    .onFailure {
                                        Logger.w(
                                            MAIN_LOG_TAG,
                                            "Failed to load active player item=${playerRoute.request.itemId}",
                                            it,
                                        )
                                    }
                                    .getOrNull() ?: cachedItem
                            } else {
                                cachedItem
                            }
                        resolvedItem = item
                        val episode = item as? FindroidEpisode ?: return@LaunchedEffect
                        selectedSeasonId = episode.seasonId
                        currentShow =
                            runCatching { repository.getShow(episode.seriesId) }
                                .onFailure {
                                    Logger.w(
                                        MAIN_LOG_TAG,
                                        "Failed to load show=${episode.seriesId} for player info",
                                        it,
                                    )
                                }
                                .getOrNull()
                        val loadedSeasons = runCatching {
                            repository.getSeasons(episode.seriesId)
                        }
                            .onFailure {
                                Logger.w(
                                    MAIN_LOG_TAG,
                                    "Failed to load seasons for series=${episode.seriesId}",
                                    it,
                                )
                            }
                            .getOrDefault(emptyList())
                        seasons = loadedSeasons
                        val episodes = runCatching {
                            repository.getEpisodes(
                                seriesId = episode.seriesId,
                                seasonId = episode.seasonId,
                            )
                        }
                            .onFailure {
                                Logger.w(
                                    MAIN_LOG_TAG,
                                    "Failed to load episodes for series=${episode.seriesId}, season=${episode.seasonId}",
                                    it,
                                )
                            }
                            .getOrDefault(emptyList())
                        seasonEpisodes = episodes
                        val idx = episodes.indexOfFirst { it.id == episode.id }
                        if (idx >= 0) {
                            previousEpisode = episodes.getOrNull(idx - 1)
                            nextEpisode = episodes.getOrNull(idx + 1)
                        }
                    }

                    val isSeriesEpisode =
                        resolvedItem is FindroidEpisode ||
                            previousEpisode != null ||
                            nextEpisode != null
                    val trickplayInfo =
                        remember(resolvedItem, playerRoute.request.mediaSourceId) {
                            val map = (resolvedItem as? FindroidSources)?.trickplayInfo
                            val preferredSourceId = playerRoute.request.mediaSourceId
                            (if (!preferredSourceId.isNullOrBlank()) map?.get(preferredSourceId)
                            else null) ?: map?.values?.firstOrNull()
                        }
                    val trickplayCache =
                        remember(
                            resolvedItem?.id,
                            trickplayInfo,
                            playerRoute.request.mediaSourceId,
                            playerTrickplayEnabled,
                        ) {
                            val itemId = resolvedItem?.id
                            if (playerTrickplayEnabled && itemId != null && trickplayInfo != null) {
                                DesktopTrickplayCache(
                                    repository = repository,
                                    itemId = itemId,
                                    info = trickplayInfo,
                                    mediaSourceId = playerRoute.request.mediaSourceId,
                                    cacheDir = platformPaths.cacheDir.toFile(),
                                    coroutineScope = scope,
                                )
                            } else {
                                null
                            }
                        }
                    DisposableEffect(trickplayCache) { onDispose { trickplayCache?.release() } }
                    LaunchedEffect(trickplayCache, playerRoute.request.startPositionMs) {
                        trickplayCache?.updatePosition(playerRoute.request.startPositionMs)
                    }
                    val availableQualityKeys =
                        remember(playerResolution.second, castMaxBitrateKbps) {
                            DesktopVideoQualityOption.availableOptions(
                                    sourceHeight = playerResolution.second,
                                    maxBitrateKbps = castMaxBitrateKbps,
                                )
                                .map { it.key }
                        }
                    DesktopInWindowPlayerScreen(
                        request = playerRoute.request,
                        controller = playerController,
                        onToggleFullscreen = windowController::toggleFullscreen,
                        onEnterPip = {
                            Logger.d(
                                MAIN_LOG_TAG,
                                "Entering PiP for item=${playerRoute.request.itemId}",
                            )
                            playerController.setPipActive(true)
                            windowController.exitFullscreen()
                            appState.goBack()
                        },
                        onClose = {
                            playerController.stop()
                            windowController.exitFullscreen()
                            appState.goBack()
                        },
                        gesturesEnabled = playerGesturesEnabled,
                        isFullscreen = windowController.isFullscreen,
                        windowScope = windowScope,
                        isWindowMaximized = windowController.isMaximized,
                        onMinimizeWindow = windowController::minimize,
                        onToggleMaximizeWindow = windowController::toggleMaximize,
                        onCloseWindow = exitApplication,
                        onBeginDragFromMaximized = windowController::restoreForDragFromMaximized,
                        onSnapMaximize = windowController::maximize,
                        controlsTimeoutMs = playerControlsTimeoutSec.coerceAtLeast(0L) * 1000L,
                        seekBackMs = playerSeekBackMs.coerceAtLeast(1_000L),
                        seekForwardMs = playerSeekForwardMs.coerceAtLeast(1_000L),
                        showChapterMarkers = playerChapterMarkers,
                        defaultResizeMode = defaultAspectRatioMode,
                        rememberPlaybackSpeed = playerPlaybackSpeedRemember,
                        defaultPlaybackSpeed = playerPlaybackSpeed,
                        defaultDialogueClarityLevel = if (playerDialogueClarityDefault) 1 else 0,
                        ambientModeEnabled = playerAmbientMode,
                        onAmbientModeToggle = { enabled ->
                            appPreferences.setValue(appPreferences.playerAmbientMode, enabled)
                        },
                        autoplayNext = playerAutoplayNext,
                        autoSkipIntro =
                            mediaSegmentsAutoSkip &&
                                MediaSegmentType.INTRO.name in mediaSegmentsAutoSkipTypes,
                        autoSkipOutro =
                            mediaSegmentsAutoSkip &&
                                MediaSegmentType.OUTRO.name in mediaSegmentsAutoSkipTypes,
                        autoSkipRecap =
                            mediaSegmentsAutoSkip &&
                                MediaSegmentType.RECAP.name in mediaSegmentsAutoSkipTypes,
                        autoSkipPreview =
                            mediaSegmentsAutoSkip &&
                                MediaSegmentType.PREVIEW.name in mediaSegmentsAutoSkipTypes,
                        autoSkipCommercial =
                            mediaSegmentsAutoSkip &&
                                MediaSegmentType.COMMERCIAL.name in mediaSegmentsAutoSkipTypes,
                        autoSkipOnlyInPip =
                            mediaSegmentsAutoSkipMode ==
                                PlayerMediaSegmentsAutoSkip.PIP.name.lowercase(),
                        showSkipButtonIntro =
                            mediaSegmentsSkipButton &&
                                MediaSegmentType.INTRO.name in mediaSegmentsSkipButtonTypes,
                        showSkipButtonOutro =
                            mediaSegmentsSkipButton &&
                                MediaSegmentType.OUTRO.name in mediaSegmentsSkipButtonTypes,
                        showSkipButtonRecap =
                            mediaSegmentsSkipButton &&
                                MediaSegmentType.RECAP.name in mediaSegmentsSkipButtonTypes,
                        showSkipButtonPreview =
                            mediaSegmentsSkipButton &&
                                MediaSegmentType.PREVIEW.name in mediaSegmentsSkipButtonTypes,
                        showSkipButtonCommercial =
                            mediaSegmentsSkipButton &&
                                MediaSegmentType.COMMERCIAL.name in mediaSegmentsSkipButtonTypes,
                        nextEpisodeThresholdSeconds =
                            (mediaSegmentsNextEpisodeThresholdMs / 1000L).toInt().coerceAtLeast(0),
                        syncPlaySummary = syncPlaySummary,
                        syncPlayBannerMessage = syncPlayBannerMessage,
                        syncPlayTelemetrySummary = syncPlayTelemetrySummary,
                        onSyncPlayTogglePlayPause = { syncPlayBridge.onUserTogglePlayPause() },
                        onSyncPlaySeekTo = { syncPlayBridge.onUserSeek(it) },
                        onOpenSyncPlayPanel = {
                            syncPlayViewModel.refreshGroups()
                            appState.isSyncPlayOpen = true
                        },
                        currentItem = resolvedItem,
                        currentShow = currentShow,
                        activeMediaSource =
                            activeMediaSource
                                ?: (resolvedItem as? FindroidSources)?.sources?.firstOrNull(),
                        isSyncPlayActive = syncPlayState.isActive,
                        syncPlayTimeOffsetMs =
                            if (syncPlayState.isActive) syncPlayTelemetry.offsetMs else null,
                        syncPlayDriftMs =
                            if (syncPlayState.isActive) syncPlayTelemetry.driftMs else null,
                        syncPlayIsCalibrated = syncPlayTelemetry.isCalibrated,
                        syncPlaySyncMethod =
                            if (syncPlayState.isActive) {
                                when (syncPlayTelemetry.correctionMode) {
                                    dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCorrectionMode
                                        .SPEED_TO_SYNC -> {
                                        val fixed =
                                            String.format(
                                                Locale.US,
                                                "%.3f",
                                                syncPlayTelemetry.playbackSpeed,
                                            )
                                        val trimmed =
                                            if (fixed.endsWith("0")) fixed.dropLast(1) else fixed
                                        "SpeedToSync (×$trimmed)"
                                    }
                                    dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCorrectionMode
                                        .SKIP_TO_SYNC -> "SkipToSync"
                                    dev.jdtech.jellyfin.player.core.syncplay.SyncPlayCorrectionMode
                                        .NONE -> null
                                }
                            } else {
                                null
                            },
                        repository = repository,
                        sourceWidth = playerResolution.first,
                        sourceHeight = playerResolution.second,
                        maxBitrateKbps = castMaxBitrateKbps,
                        onOpenUrl = ::openExternalUrl,
                        onPlayItem = { target ->
                            playItemLocally(target, replaceCurrentPlayer = true)
                        },
                        seasons = seasons,
                        selectedSeasonId = selectedSeasonId,
                        seasonEpisodes = seasonEpisodes,
                        onSelectSeason = { seasonId ->
                            val ep =
                                resolvedItem as? FindroidEpisode
                                    ?: return@DesktopInWindowPlayerScreen
                            selectedSeasonId = seasonId
                            scope.launch {
                                seasonEpisodes =
                                    runCatching {
                                            repository.getEpisodes(
                                                seriesId = ep.seriesId,
                                                seasonId = seasonId,
                                            )
                                        }
                                        .onFailure {
                                            Logger.w(
                                                MAIN_LOG_TAG,
                                                "Failed to load episodes for series=${ep.seriesId}, season=$seasonId",
                                                it,
                                            )
                                        }
                                        .getOrDefault(emptyList())
                            }
                        },
                        onSelectEpisode = { episode ->
                            playItemLocally(episode, replaceCurrentPlayer = true)
                        },
                        hasPreviousItem = previousEpisode != null,
                        hasNextItem = nextEpisode != null,
                        selectedQualityKey = activeQualityKey,
                        availableQualityKeys = availableQualityKeys,
                        onSelectQuality = { key ->
                            if (playerRememberQuality) {
                                appPreferences.setValue(appPreferences.playerDefaultQuality, key)
                            }
                            activeQualityKey = key
                            val itemToReload = resolvedItem ?: activePlayerItem
                            if (itemToReload != null) {
                                val currentPos = playerController.state.value.positionMs
                                val prevSourceId =
                                    playerController.state.value.currentRequest?.mediaSourceId
                                qualityReloadJob?.cancel()
                                qualityReloadJob = scope.launch {
                                    val quality = DesktopVideoQualityOption.fromKey(key)
                                    val chapterFallbackLabel =
                                        getString(Res.string.chapter_fallback, 1)
                                    val chapterPrefix =
                                        chapterFallbackLabel.substringBefore("1").trim()
                                    val req =
                                        withContext(Dispatchers.IO) {
                                            resolvePlaybackRequest(
                                                repository = repository,
                                                item = itemToReload,
                                                quality = quality,
                                                maxBitrateKbps = castMaxBitrateKbps,
                                                preferredAudioLang = preferredAudioLangPref,
                                                preferredSubtitleLang = preferredSubtitleLangPref,
                                                startPositionMs = currentPos,
                                                backdropUrl = itemToReload.backdropUrl(),
                                                chapterFallbackFormatter = { idx ->
                                                    if (chapterPrefix.isNotEmpty()) {
                                                        "$chapterPrefix $idx"
                                                    } else {
                                                        "$idx"
                                                    }
                                                },
                                                mediaSourceIdOverride = prevSourceId,
                                            )
                                        } ?: return@launch
                                    playerController.load(req)
                                }
                            }
                        },
                        trickplayInfo = trickplayInfo,
                        trickplayCache = trickplayCache,
                        onLoadTrickplayFrame =
                            trickplayCache?.let { cache ->
                                { posMs -> cache.getThumbnail(posMs) }
                            },
                        trickplayEnabled = playerTrickplayEnabled,
                        segmentColors = segmentColorsMap,
                        skipButtonDurationSeconds = mediaSegmentsSkipButtonDurationSec,
                        gestureVbEnabled = playerGesturesVb,
                        gestureSeekEnabled = playerGesturesSeek,
                        gestureQuickSpeedEnabled = playerGesturesQuickSpeed,
                        nextEpisode = nextEpisode,
                        onPreviousItem =
                            when {
                                syncPlayState.isActive -> {
                                    { syncPlayBridge.onUserPreviousItem() }
                                }
                                isSeriesEpisode -> {
                                    {
                                        previousEpisode?.let {
                                            playItemLocally(it, replaceCurrentPlayer = true)
                                        }
                                    }
                                }
                                else -> null
                            },
                        onNextItem =
                            when {
                                syncPlayState.isActive -> {
                                    { syncPlayBridge.onUserNextItem() }
                                }
                                isSeriesEpisode -> {
                                    {
                                        nextEpisode?.let {
                                            playItemLocally(it, replaceCurrentPlayer = true)
                                        }
                                    }
                                }
                                else -> null
                            },
                    )
                }

                // 2. Standalone Setup / Login root (NO sidebar, NO search bar)
                isSetupRoute -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (val route = appState.currentRoute) {
                            DesktopRoute.SetupAddServer ->
                                DesktopAddServerScreen(
                                    onSuccess = { appState.navigate(DesktopRoute.SetupLogin()) },
                                    onBack =
                                        if (appState.canGoBack) ({ appState.goBack() }) else null,
                                )
                            DesktopRoute.SetupServers ->
                                DesktopServersScreen(
                                    onAddServer = {
                                        appState.navigate(DesktopRoute.SetupAddServer)
                                    },
                                    onServerActivated = {
                                        appState.navigate(DesktopRoute.Home, clearHistory = true)
                                    },
                                    onManageAddresses = { id ->
                                        appState.navigate(DesktopRoute.SetupServerAddresses(id))
                                    },
                                    onBack =
                                        if (appState.canGoBack) ({ appState.goBack() }) else null,
                                )
                            is DesktopRoute.SetupServerAddresses ->
                                DesktopServerAddressesScreen(
                                    serverId = route.serverId,
                                    onBack = { appState.goBack() },
                                )
                            DesktopRoute.SetupUsers ->
                                DesktopUsersScreen(
                                    onNavigateHome = {
                                        appState.navigate(DesktopRoute.Home, clearHistory = true)
                                    },
                                    onAddUser = { appState.navigate(DesktopRoute.SetupLogin()) },
                                    onChangeServer = {
                                        appState.navigate(DesktopRoute.SetupServers)
                                    },
                                    onManageUser = { uid ->
                                        appState.navigate(DesktopRoute.AccountManagement(uid))
                                    },
                                    onPublicUserClick = { username ->
                                        appState.navigate(DesktopRoute.SetupLogin(username))
                                    },
                                    onBack =
                                        if (appState.canGoBack) ({ appState.goBack() }) else null,
                                )
                            is DesktopRoute.SetupLogin ->
                                DesktopLoginScreen(
                                    prefilledUsername = route.prefilledUsername,
                                    onSuccess = {
                                        appState.navigate(DesktopRoute.Home, clearHistory = true)
                                    },
                                    onChangeServer = {
                                        appState.navigate(DesktopRoute.SetupServers)
                                    },
                                    onBack =
                                        if (appState.canGoBack) ({ appState.goBack() }) else null,
                                )
                            else -> Unit
                        }

                        // Minimal overlaid window title bar with [Back] + [Minimize, Maximize,
                        // Close]
                        DesktopWindowTitleBar(
                            windowScope = windowScope,
                            isMaximized = windowController.isMaximizedOrFullscreen,
                            onMinimize = windowController::minimize,
                            onToggleMaximize = windowController::toggleMaximize,
                            onCloseWindow = exitApplication,
                            isDraggable = !windowController.isFullscreen,
                            onBeginDragFromMaximized =
                                windowController::restoreForDragFromMaximized,
                            onSnapMaximize = windowController::maximize,
                            showBack = appState.canGoBack,
                            onBack = { appState.goBack() },
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }

                // 3. Authenticated Desktop Shell
                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        DesktopShell(
                            windowScope = windowScope,
                            currentRoute = appState.currentRoute,
                            canGoBack = appState.canGoBack,
                            canGoForward = appState.canGoForward,
                            isMaximized = windowController.isMaximizedOrFullscreen,
                            isSidebarExpanded = appState.isSidebarExpanded,
                            isRemoteConnected = remoteState.isConnected,
                            userName = accountState.user?.name.orEmpty(),
                            userImageUrl = accountState.userImageUrl,
                            serverName = mainState.currentServerName,
                            onServerClick = { appState.navigate(DesktopRoute.SetupServers) },
                            searchQuery = appState.searchQuery,
                            searchHistory = appState.searchHistory,
                            isSearchPopoverOpen = appState.isSearchPopoverOpen,
                            searchFocusRequester = searchFocusRequester,
                            onBack = { appState.goBack() },
                            onForward = { appState.goForward() },
                            onRefresh = { appState.refresh() },
                            onSearchQueryChange = { appState.searchQuery = it },
                            onSearchPopoverOpenChange = { appState.isSearchPopoverOpen = it },
                            onSubmitSearch = { appState.submitSearch(it) },
                            onRemoveSearchHistory = { appState.removeHistoryEntry(it) },
                            onOpenRemoteDevices = {
                                if (appState.isRemotePickerOpen) {
                                    appState.isRemotePickerOpen = false
                                } else {
                                    appState.isSyncPlayOpen = false
                                    remoteController.setExpandedPanelOpen(false)
                                    appState.isRemotePickerOpen = true
                                }
                            },
                            onMinimize = windowController::minimize,
                            onToggleMaximize = windowController::toggleMaximize,
                            onCloseWindow = exitApplication,
                            isDraggable = !windowController.isFullscreen,
                            onBeginDragFromMaximized =
                                windowController::restoreForDragFromMaximized,
                            onSnapMaximize = windowController::maximize,
                            onToggleSidebar = {
                                appState.isSidebarExpanded = !appState.isSidebarExpanded
                            },
                            onNavigate = { appState.navigate(it) },
                            onAvatarClick = {
                                accountViewModel.loadData()
                                syncPlayViewModel.refreshGroups()
                                appState.isAccountMenuOpen = !appState.isAccountMenuOpen
                            },
                            isSyncPlayActive = syncPlayState.isActive || appState.isSyncPlayOpen,
                            syncPlayLabel = syncPlaySummary,
                            showRemoteButton = castEnabled,
                            isRefreshing = appState.isRefreshing,
                            onOpenSyncPlay = {
                                if (appState.isSyncPlayOpen) {
                                    appState.isSyncPlayOpen = false
                                } else {
                                    appState.isRemotePickerOpen = false
                                    remoteController.setExpandedPanelOpen(false)
                                    syncPlayViewModel.refreshGroups()
                                    appState.isSyncPlayOpen = true
                                }
                            },
                            onOpenSettings = {
                                appState.settingsCategory = DesktopSettingsCategory.APPEARANCE
                                appState.isSettingsOpen = true
                            },
                            sidePanel =
                                when {
                                    appState.isSyncPlayOpen -> {
                                        {
                                            DesktopSyncPlaySidePanel(
                                                state = syncPlayState,
                                                telemetry = syncPlayTelemetry,
                                                defaultGroupName =
                                                    accountState.user?.name.orEmpty(),
                                                isOffline = mainState.isOfflineMode,
                                                isCastConnected = remoteState.isConnected,
                                                isInPlayer = isPlayerRoute,
                                                onRefresh = { syncPlayViewModel.refreshGroups() },
                                                onReconnect = { syncPlayViewModel.reconnectNow() },
                                                onRejoinStream = {
                                                    syncPlayViewModel.rejoinActiveStream()
                                                    appState.isSyncPlayOpen = false
                                                },
                                                onCreateGroup = {
                                                    syncPlayViewModel.createGroup(it)
                                                },
                                                onJoinGroup = { syncPlayViewModel.joinGroup(it) },
                                                onLeaveGroup = { syncPlayViewModel.leaveGroup() },
                                                onUpdateExtraOffset = {
                                                    syncPlayManager.updateExtraTimeOffsetMs(it)
                                                },
                                                onClearError = { syncPlayViewModel.clearError() },
                                                onClose = { appState.isSyncPlayOpen = false },
                                            )
                                        }
                                    }
                                    appState.isRemotePickerOpen -> {
                                        {
                                            DesktopRemoteDeviceSidePanel(
                                                state = remoteState,
                                                onConnect = { device ->
                                                    remoteController.connect(device)
                                                    appState.isRemotePickerOpen = false
                                                },
                                                onDisconnect = { remoteController.disconnect() },
                                                onClose = { appState.isRemotePickerOpen = false },
                                            )
                                        }
                                    }
                                    remoteState.isConnected && remoteState.isExpandedPanelOpen -> {
                                        {
                                            DesktopCastExpandedSidePanel(
                                                state = remoteState,
                                                onClose = {
                                                    remoteController.setExpandedPanelOpen(false)
                                                },
                                                onDisconnect = { remoteController.disconnect() },
                                                onPlayPause = { remoteController.playPause() },
                                                onStop = { remoteController.stop() },
                                                onPrevious = { remoteController.previous() },
                                                onNext = { remoteController.next() },
                                                onSeekTo = { remoteController.seekTo(it) },
                                                onVolumeChange = { remoteController.setVolume(it) },
                                                onToggleMute = { remoteController.toggleMute() },
                                                onSelectAudio = {
                                                    remoteController.selectAudioTrack(it)
                                                },
                                                onSelectSubtitle = {
                                                    remoteController.selectSubtitleTrack(it)
                                                },
                                                onSetRemoteMode = {
                                                    remoteController.setRemoteControlMode(it)
                                                },
                                                onSendCommand = {
                                                    remoteController.sendRemoteCommand(it)
                                                },
                                                onSelectDevice = {
                                                    appState.isSyncPlayOpen = false
                                                    remoteController.setExpandedPanelOpen(false)
                                                    appState.isRemotePickerOpen = true
                                                },
                                            )
                                        }
                                    }
                                    else -> null
                                },
                        ) {
                            when (val route = appState.currentRoute) {
                                DesktopRoute.Home ->
                                    DesktopHomeScreen(
                                        refreshTrigger = appState.refreshTrigger,
                                        onItemClick = { appState.navigateToItem(it) },
                                        onPlayItem = ::playItemLocally,
                                        onOpenLibrary = { id, name, type ->
                                            appState.navigate(DesktopRoute.Library(id, name, type))
                                        },
                                        onOpenServers = {
                                            appState.navigate(DesktopRoute.SetupServers)
                                        },
                                        onOpenUrl = ::openExternalUrl,
                                        onLoadingChanged = { appState.isScreenLoading = it },
                                    )
                                DesktopRoute.Libraries ->
                                    DesktopLibrariesScreen(
                                        refreshTrigger = appState.refreshTrigger,
                                        onOpenLibrary = { id, name, type ->
                                            appState.navigate(DesktopRoute.Library(id, name, type))
                                        },
                                        onLoadingChanged = { appState.isScreenLoading = it },
                                    )
                                is DesktopRoute.Library ->
                                    DesktopLibraryScreen(
                                        parentId = route.parentId,
                                        name = route.name,
                                        collectionType = route.collectionType,
                                        refreshTrigger = appState.refreshTrigger,
                                        onItemClick = { appState.navigateToItem(it) },
                                        onLoadingChanged = { appState.isScreenLoading = it },
                                    )
                                is DesktopRoute.Collection ->
                                    DesktopCollectionScreen(
                                        parentId = route.parentId,
                                        name = route.name,
                                        refreshTrigger = appState.refreshTrigger,
                                        onItemClick = { appState.navigateToItem(it) },
                                        onLoadingChanged = { appState.isScreenLoading = it },
                                    )
                                DesktopRoute.Favorites ->
                                    DesktopFavoritesScreen(
                                        refreshTrigger = appState.refreshTrigger,
                                        onItemClick = { appState.navigateToItem(it) },
                                        onLoadingChanged = { appState.isScreenLoading = it },
                                    )
                                DesktopRoute.Downloads ->
                                    DesktopDownloadsScreen(
                                        refreshTrigger = appState.refreshTrigger,
                                        downloadsDir = platformPaths.downloadsDir.toString(),
                                        onItemClick = { appState.navigateToItem(it) },
                                        onShowClick = { showId, showTitle ->
                                            appState.navigate(
                                                DesktopRoute.ShowDownloads(showId, showTitle),
                                            )
                                        },
                                        onPlayItem = ::playItemLocally,
                                    )
                                is DesktopRoute.ShowDownloads ->
                                    DesktopShowDownloadsScreen(
                                        showId = route.showId,
                                        showTitle = route.showTitle,
                                        refreshTrigger = appState.refreshTrigger,
                                        onEpisodeClick = {
                                            appState.navigate(DesktopRoute.Episode(it.id))
                                        },
                                        onPlayEpisode = ::playItemLocally,
                                    )
                                is DesktopRoute.Search ->
                                    DesktopSearchScreen(
                                        query = route.query,
                                        refreshTrigger = appState.refreshTrigger,
                                        onItemClick = { appState.navigateToItem(it) },
                                        onSubmitQuery = { appState.submitSearch(it) },
                                        onLoadingChanged = { appState.isScreenLoading = it },
                                    )
                                is DesktopRoute.Movie ->
                                    DesktopMovieDetailScreen(
                                        itemId = route.itemId,
                                        refreshTrigger = appState.refreshTrigger,
                                        hasRemoteDevice = remoteState.isConnected,
                                        onPlay = { item, posMs, sourceId ->
                                            playItemLocally(
                                                item = item,
                                                startPositionOverrideMs = posMs,
                                                mediaSourceIdOverride = sourceId,
                                            )
                                        },
                                        onPlayRemote = { id, pos ->
                                            remoteController.playItem(id, pos)
                                        },
                                        onPersonClick = {
                                            appState.navigate(DesktopRoute.Person(it))
                                        },
                                        onOpenUrl = ::openExternalUrl,
                                        onOpenDownloads = {
                                            appState.navigate(DesktopRoute.Downloads)
                                        },
                                    )
                                is DesktopRoute.Show ->
                                    DesktopShowDetailScreen(
                                        itemId = route.itemId,
                                        refreshTrigger = appState.refreshTrigger,
                                        onSeasonClick = { sId, seasId, title ->
                                            appState.navigate(
                                                DesktopRoute.Season(sId, seasId, title),
                                            )
                                        },
                                        onPersonClick = {
                                            appState.navigate(DesktopRoute.Person(it))
                                        },
                                        onItemClick = { appState.navigateToItem(it) },
                                        onPlayEpisode = ::playItemLocally,
                                        onOpenUrl = ::openExternalUrl,
                                    )
                                is DesktopRoute.Season ->
                                    DesktopSeasonDetailScreen(
                                        seriesId = route.seriesId,
                                        seasonId = route.seasonId,
                                        title = route.title,
                                        refreshTrigger = appState.refreshTrigger,
                                        onEpisodeClick = {
                                            appState.navigate(DesktopRoute.Episode(it.id))
                                        },
                                        onPlayEpisode = ::playItemLocally,
                                    )
                                is DesktopRoute.Episode ->
                                    DesktopEpisodeDetailScreen(
                                        itemId = route.itemId,
                                        refreshTrigger = appState.refreshTrigger,
                                        hasRemoteDevice = remoteState.isConnected,
                                        onPlay = { item, posMs, sourceId ->
                                            playItemLocally(
                                                item = item,
                                                startPositionOverrideMs = posMs,
                                                mediaSourceIdOverride = sourceId,
                                            )
                                        },
                                        onPlayRemote = { id, pos ->
                                            remoteController.playItem(id, pos)
                                        },
                                        onPersonClick = {
                                            appState.navigate(DesktopRoute.Person(it))
                                        },
                                        onOpenDownloads = {
                                            appState.navigate(DesktopRoute.Downloads)
                                        },
                                    )
                                is DesktopRoute.Person ->
                                    DesktopPersonDetailScreen(
                                        personId = route.personId,
                                        refreshTrigger = appState.refreshTrigger,
                                        onItemClick = { appState.navigateToItem(it) },
                                    )
                                is DesktopRoute.AccountManagement ->
                                    DesktopAccountManagementScreen(
                                        userId = route.userId,
                                        showInlineBackButton = false,
                                        onBack = { appState.goBack() },
                                    )
                                else -> Unit
                            }
                        }

                        // Remote-only floating CastMiniPlayer
                        if (remoteState.isConnected && !remoteState.isExpandedPanelOpen) {
                            DesktopCastMiniPlayer(
                                state = remoteState,
                                onTogglePlayPause = { remoteController.playPause() },
                                onExpand = {
                                    appState.isSyncPlayOpen = false
                                    appState.isRemotePickerOpen = false
                                    remoteController.setExpandedPanelOpen(true)
                                },
                                modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
                            )
                        }

                        // Bottom-left compact AccountMenu overlay shifted past the sidebar rail
                        val accountMenuSidebarWidth by
                            animateDpAsState(
                                targetValue =
                                    if (appState.isSidebarExpanded) DesktopSidebarExpandedWidth
                                    else DesktopSidebarCollapsedWidth,
                            )
                        DesktopAccountMenuOverlay(
                            isOpen = appState.isAccountMenuOpen,
                            sidebarWidth = accountMenuSidebarWidth,
                            userName = accountState.user?.name.orEmpty(),
                            userImageUrl = accountState.userImageUrl,
                            otherUsers = accountState.otherUsers,
                            isAccountListExpanded = accountState.isAccountListExpanded,
                            baseUrl = accountState.baseUrl,
                            isOffline = mainState.isOfflineMode,
                            isQuickConnectLoading = accountState.isQuickConnectLoading,
                            quickConnectSuccess = accountState.quickConnectSuccess,
                            versionName = appBuildInfo.versionName,
                            versionCode = appBuildInfo.versionCode,
                            onClose = { appState.isAccountMenuOpen = false },
                            onToggleAccountList = {
                                accountViewModel.onAction(AccountAction.ToggleAccountList)
                            },
                            onSwitchUser = { user ->
                                if (user.isLocked) {
                                    appState.isAccountMenuOpen = false
                                    pendingSwitchUnlockUser = user
                                } else {
                                    accountViewModel.onAction(AccountAction.SwitchUser(user.id))
                                }
                            },
                            onAddUser = { appState.navigate(DesktopRoute.SetupLogin()) },
                            onManageAccounts = { appState.navigate(DesktopRoute.SetupUsers) },
                            onManageAccount = {
                                accountState.user?.id?.let { uid ->
                                    appState.navigate(DesktopRoute.AccountManagement(uid))
                                }
                            },
                            onQuickConnectSubmit = { code ->
                                accountViewModel.onAction(AccountAction.OnQuickConnectSubmit(code))
                            },
                            onClearQuickConnect = {
                                accountViewModel.onAction(AccountAction.ClearQuickConnectStatus)
                            },
                            onOpenAbout = {
                                appState.settingsCategory = DesktopSettingsCategory.ABOUT
                                appState.isSettingsOpen = true
                            },
                            onOpenUrl = { url -> openExternalUrl(url) },
                        )

                        // Centered two-pane modal Settings dialog (with Metrolist live search)
                        DesktopSettingsModal(
                            isOpen = appState.isSettingsOpen,
                            appPreferences = appPreferences,
                            downloadsDir = platformPaths.downloadsDir.toString(),
                            versionName = appBuildInfo.versionName,
                            onManageServers = { appState.navigate(DesktopRoute.SetupServers) },
                            onManageUsers = { appState.navigate(DesktopRoute.SetupUsers) },
                            onClose = { appState.isSettingsOpen = false },
                            initialCategory = appState.settingsCategory,
                            logsDir = DesktopLogging.getActiveLogsDirectory().absolutePath,
                            configDir = platformPaths.configDir.toString(),
                            cacheDir = platformPaths.cacheDir.toString(),
                            onOpenUrl = { url -> openExternalUrl(url) },
                        )

                        if (appState.isSyncPlayOpen && isPlayerRoute) {
                            DesktopSyncPlayDialog(
                                state = syncPlayState,
                                telemetry = syncPlayTelemetry,
                                defaultGroupName = accountState.user?.name.orEmpty(),
                                isOffline = mainState.isOfflineMode,
                                isCastConnected = remoteState.isConnected,
                                isInPlayer = isPlayerRoute,
                                onRefresh = { syncPlayViewModel.refreshGroups() },
                                onReconnect = { syncPlayViewModel.reconnectNow() },
                                onRejoinStream = {
                                    syncPlayViewModel.rejoinActiveStream()
                                    appState.isSyncPlayOpen = false
                                },
                                onCreateGroup = { syncPlayViewModel.createGroup(it) },
                                onJoinGroup = { syncPlayViewModel.joinGroup(it) },
                                onLeaveGroup = { syncPlayViewModel.leaveGroup() },
                                onUpdateExtraOffset = {
                                    syncPlayManager.updateExtraTimeOffsetMs(it)
                                },
                                onClearError = { syncPlayViewModel.clearError() },
                                onDismiss = { appState.isSyncPlayOpen = false },
                            )
                        }

                        AnimatedVisibility(
                            visible = activeRemoteMessage != null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp),
                        ) {
                            activeRemoteMessage?.let { msg ->
                                DesktopRemoteMessageBanner(
                                    header = msg.header,
                                    text = msg.text,
                                    onDismiss = { activeRemoteMessage = null },
                                )
                            }
                        }

                        pendingSwitchUnlockUser?.let { target ->
                            DesktopAccountUnlockOverlay(
                                user = target,
                                isDismissible = true,
                                onUnlocked = { unlockedId ->
                                    pendingSwitchUnlockUser = null
                                    accountViewModel.onAction(AccountAction.SwitchUser(unlockedId))
                                },
                                onAccountRemoved = {
                                    pendingSwitchUnlockUser = null
                                    accountViewModel.loadData()
                                },
                                onDismiss = { pendingSwitchUnlockUser = null },
                            )
                        }
                    }
                }
            }
        }
    }
}

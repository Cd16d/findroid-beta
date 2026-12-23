package dev.jdtech.jellyfin.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.svg.SvgDecoder
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopAccountMenuOverlay
import dev.jdtech.jellyfin.desktop.components.DesktopCastExpandedSidePanel
import dev.jdtech.jellyfin.desktop.components.DesktopCastMiniPlayer
import dev.jdtech.jellyfin.desktop.components.DesktopRemoteDeviceDialog
import dev.jdtech.jellyfin.desktop.components.DesktopSettingsCategory
import dev.jdtech.jellyfin.desktop.components.DesktopSettingsModal
import dev.jdtech.jellyfin.desktop.components.DesktopShell
import dev.jdtech.jellyfin.desktop.components.backdropUrl
import dev.jdtech.jellyfin.desktop.di.desktopAppModule
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.app_name
import dev.jdtech.jellyfin.desktop.screens.DesktopAddServerScreen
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
import dev.jdtech.jellyfin.desktop.screens.DesktopSearchScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopSeasonDetailScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopServerAddressesScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopServersScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopShowDetailScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopSyncPlayScreen
import dev.jdtech.jellyfin.desktop.screens.DesktopUsersScreen
import dev.jdtech.jellyfin.di.desktopCoreModule
import dev.jdtech.jellyfin.film.di.commonFilmModule
import dev.jdtech.jellyfin.film.presentation.account.AccountAction
import dev.jdtech.jellyfin.film.presentation.account.AccountEvent
import dev.jdtech.jellyfin.film.presentation.account.AccountViewModel
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerSegmentInfo
import dev.jdtech.jellyfin.player.core.controller.RemoteSessionController
import dev.jdtech.jellyfin.player.core.di.desktopPlayerCoreModule
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import dev.jdtech.jellyfin.player.desktop.di.desktopPlayerModule
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.Constants.Theme
import dev.jdtech.jellyfin.setup.di.jvmSetupModule
import dev.jdtech.jellyfin.viewmodels.MainViewModel
import java.awt.Desktop
import java.net.URI
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

fun main() = application {
    KoinApplication(
        application = {
            modules(
                desktopAppModule,
                desktopCoreModule,
                jvmSetupModule,
                commonFilmModule,
                desktopPlayerCoreModule,
                desktopPlayerModule,
            )
        },
    ) {
        setSingletonImageLoaderFactory { context ->
            ImageLoader.Builder(context)
                .components {
                    add(OkHttpNetworkFetcherFactory())
                    add(SvgDecoder.Factory())
                }
                .build()
        }

        DesktopRoot()
    }
}

@Composable
private fun androidx.compose.ui.window.ApplicationScope.DesktopRoot() {
    val appPreferences: AppPreferences = koinInject()
    val appBuildInfo: AppBuildInfo = koinInject()
    val platformPaths: PlatformPaths = koinInject()
    val repository: JellyfinRepository = koinInject()
    val playerController: DesktopMpvPlayerController = koinInject()
    val remoteController: RemoteSessionController = koinInject()
    val mainViewModel: MainViewModel = koinViewModel()
    val accountViewModel: AccountViewModel = koinViewModel()

    val mainState by mainViewModel.state.collectAsState()
    val accountState by accountViewModel.state.collectAsState()
    val playerState by playerController.state.collectAsState()
    val remoteState by remoteController.state.collectAsState()
    val themePref by
        appPreferences.observe(appPreferences.theme).collectAsState(Theme.SYSTEM.name.lowercase())

    val isDarkTheme =
        when (themePref) {
            Theme.LIGHT.name.lowercase() -> false
            Theme.DARK.name.lowercase() -> true
            else -> isSystemInDarkTheme()
        }

    val appState = rememberDesktopAppState(DesktopRoute.Home)
    var settingsCategory by remember { mutableStateOf(DesktopSettingsCategory.APPEARANCE) }
    val searchFocusRequester = remember { FocusRequester() }
    val windowState = rememberWindowState(size = DpSize(1360.dp, 840.dp))
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        remoteController.startDiscovery()
        accountViewModel.loadData()
        accountViewModel.events.collect { event ->
            if (event is AccountEvent.UserSwitched) {
                appState.isAccountMenuOpen = false
                accountViewModel.loadData()
                appState.navigate(DesktopRoute.Home, clearHistory = true)
            }
        }
    }

    LaunchedEffect(mainState.isLoading, mainState.hasServers, mainState.hasCurrentUser) {
        if (!mainState.isLoading) {
            val inSetup =
                appState.currentRoute is DesktopRoute.SetupAddServer ||
                    appState.currentRoute is DesktopRoute.SetupServers ||
                    appState.currentRoute is DesktopRoute.SetupServerAddresses ||
                    appState.currentRoute is DesktopRoute.SetupUsers ||
                    appState.currentRoute is DesktopRoute.SetupLogin
            when {
                !mainState.hasServers && !inSetup ->
                    appState.navigate(DesktopRoute.SetupAddServer, clearHistory = true)
                mainState.hasServers && !mainState.hasCurrentUser && !inSetup ->
                    appState.navigate(DesktopRoute.SetupUsers, clearHistory = true)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            remoteController.stopDiscovery()
            playerController.release()
        }
    }

    fun playItemLocally(item: FindroidItem) {
        scope.launch {
            val sources = runCatching {
                repository.getMediaSources(item.id, includePath = true)
            }
                .getOrDefault(emptyList())
            val source = sources.firstOrNull() ?: return@launch
            val streamUrl =
                source.path.takeIf { it.isNotBlank() && source.type.name == "LOCAL" }
                    ?: runCatching { repository.getStreamUrl(item.id, source.id) }.getOrNull()
                    ?: return@launch
            val segments = runCatching {
                repository.getSegments(item.id)
            }
                .getOrDefault(emptyList())
                .map { PlayerSegmentInfo(it.type, it.startTicks / 10_000L, it.endTicks / 10_000L) }
            val req =
                MediaPlaybackRequest(
                    itemId = item.id,
                    mediaSourceId = source.id,
                    streamUrl = streamUrl,
                    title = item.name,
                    backdropUrl = item.backdropUrl(),
                    startPositionMs = item.playbackPositionTicks / 10_000L,
                    chapters =
                        item.chapters.orEmpty().mapIndexed { idx, ch ->
                            PlayerChapterInfo(
                                title =
                                    ch.name?.ifBlank { "Chapter ${idx + 1}" }
                                        ?: "Chapter ${idx + 1}",
                                startPositionMs = ch.startPosition / 10_000L,
                            )
                        },
                    segments = segments,
                    isLocalFile = source.type.name == "LOCAL",
                )
            playerController.setPipActive(false)
            appState.navigate(DesktopRoute.Player(req))
        }
    }

    SharedFindroidTheme(darkTheme = isDarkTheme) {
        // Main borderless desktop window with integrated header controls
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            undecorated = true,
            title = stringResource(Res.string.app_name),
            onPreviewKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) return@Window false

                // Global Ctrl+K / Cmd+K focuses search pill
                if ((event.isCtrlPressed || event.isMetaPressed) && event.key == Key.K) {
                    appState.isSearchPopoverOpen = true
                    searchFocusRequester.requestFocus()
                    return@Window true
                }

                // Esc closes modal overlays cleanly
                if (event.key == Key.Escape) {
                    when {
                        appState.isSettingsOpen -> {
                            appState.isSettingsOpen = false
                            return@Window true
                        }
                        appState.isAccountMenuOpen -> {
                            appState.isAccountMenuOpen = false
                            return@Window true
                        }
                        appState.isRemotePickerOpen -> {
                            appState.isRemotePickerOpen = false
                            return@Window true
                        }
                        appState.isSearchPopoverOpen -> {
                            appState.isSearchPopoverOpen = false
                            return@Window true
                        }
                    }
                }

                // Arrow keys OR WASD drive the Remote Control D-pad when expanded in Remote Mode
                if (
                    remoteState.isConnected &&
                        remoteState.isExpandedPanelOpen &&
                        remoteState.isRemoteControlMode &&
                        !appState.isSearchPopoverOpen &&
                        !appState.isSettingsOpen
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
                        return@Window true
                    }
                }
                false
            },
        ) {
            val isMaximized = windowState.placement == WindowPlacement.Maximized
            val isPlayerRoute =
                appState.currentRoute is DesktopRoute.Player && !playerState.isPipActive

            if (isPlayerRoute) {
                val playerRoute = appState.currentRoute as DesktopRoute.Player
                DesktopInWindowPlayerScreen(
                    request = playerRoute.request,
                    controller = playerController,
                    onToggleFullscreen = {
                        windowState.placement =
                            if (windowState.placement == WindowPlacement.Fullscreen)
                                WindowPlacement.Floating
                            else WindowPlacement.Fullscreen
                    },
                    onEnterPip = {
                        playerController.setPipActive(true)
                        if (windowState.placement == WindowPlacement.Fullscreen) {
                            windowState.placement = WindowPlacement.Floating
                        }
                        appState.goBack()
                    },
                    onClose = {
                        playerController.stop()
                        if (windowState.placement == WindowPlacement.Fullscreen) {
                            windowState.placement = WindowPlacement.Floating
                        }
                        appState.goBack()
                    },
                )
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    DesktopShell(
                        windowScope = this@Window,
                        currentRoute = appState.currentRoute,
                        canGoBack = appState.canGoBack,
                        canGoForward = appState.canGoForward,
                        isMaximized = isMaximized,
                        isSidebarExpanded = appState.isSidebarExpanded,
                        isRemoteConnected = remoteState.isConnected,
                        userName = accountState.user?.name.orEmpty(),
                        userImageUrl = accountState.userImageUrl,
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
                        onOpenRemoteDevices = { appState.isRemotePickerOpen = true },
                        onMinimize = { windowState.isMinimized = true },
                        onToggleMaximize = {
                            windowState.placement =
                                if (isMaximized) WindowPlacement.Floating
                                else WindowPlacement.Maximized
                        },
                        onCloseWindow = ::exitApplication,
                        onToggleSidebar = {
                            appState.isSidebarExpanded = !appState.isSidebarExpanded
                        },
                        onNavigate = { appState.navigate(it) },
                        onAvatarClick = {
                            accountViewModel.loadData()
                            appState.isAccountMenuOpen = !appState.isAccountMenuOpen
                        },
                        sidePanel =
                            if (remoteState.isConnected && remoteState.isExpandedPanelOpen) {
                                {
                                    DesktopCastExpandedSidePanel(
                                        state = remoteState,
                                        onClose = { remoteController.setExpandedPanelOpen(false) },
                                        onDisconnect = { remoteController.disconnect() },
                                        onPlayPause = { remoteController.playPause() },
                                        onStop = { remoteController.stop() },
                                        onPrevious = { remoteController.previous() },
                                        onNext = { remoteController.next() },
                                        onSeekTo = { remoteController.seekTo(it) },
                                        onVolumeChange = { remoteController.setVolume(it) },
                                        onToggleMute = { remoteController.toggleMute() },
                                        onSelectAudio = { remoteController.selectAudioTrack(it) },
                                        onSelectSubtitle = {
                                            remoteController.selectSubtitleTrack(it)
                                        },
                                        onSetRemoteMode = {
                                            remoteController.setRemoteControlMode(it)
                                        },
                                        onSendCommand = { remoteController.sendRemoteCommand(it) },
                                    )
                                }
                            } else {
                                null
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
                                )
                            DesktopRoute.Libraries ->
                                DesktopLibrariesScreen(
                                    refreshTrigger = appState.refreshTrigger,
                                    onOpenLibrary = { id, name, type ->
                                        appState.navigate(DesktopRoute.Library(id, name, type))
                                    },
                                )
                            is DesktopRoute.Library ->
                                DesktopLibraryScreen(
                                    parentId = route.parentId,
                                    name = route.name,
                                    collectionType = route.collectionType,
                                    refreshTrigger = appState.refreshTrigger,
                                    onItemClick = { appState.navigateToItem(it) },
                                )
                            is DesktopRoute.Collection ->
                                DesktopLibraryScreen(
                                    parentId = route.parentId,
                                    name = route.name,
                                    collectionType =
                                        dev.jdtech.jellyfin.models.CollectionType.BoxSets,
                                    refreshTrigger = appState.refreshTrigger,
                                    onItemClick = { appState.navigateToItem(it) },
                                )
                            DesktopRoute.Favorites ->
                                DesktopFavoritesScreen(
                                    refreshTrigger = appState.refreshTrigger,
                                    onItemClick = { appState.navigateToItem(it) },
                                )
                            DesktopRoute.Downloads ->
                                DesktopDownloadsScreen(
                                    refreshTrigger = appState.refreshTrigger,
                                    onItemClick = { appState.navigateToItem(it) },
                                    onPlayItem = ::playItemLocally,
                                )
                            DesktopRoute.SyncPlay -> DesktopSyncPlayScreen()
                            is DesktopRoute.Search ->
                                DesktopSearchScreen(
                                    query = route.query,
                                    refreshTrigger = appState.refreshTrigger,
                                    onItemClick = { appState.navigateToItem(it) },
                                )
                            is DesktopRoute.Movie ->
                                DesktopMovieDetailScreen(
                                    itemId = route.itemId,
                                    refreshTrigger = appState.refreshTrigger,
                                    hasRemoteDevice = remoteState.isConnected,
                                    onPlay = ::playItemLocally,
                                    onPlayRemote = { id, pos ->
                                        remoteController.playItem(id, pos)
                                    },
                                    onPersonClick = { appState.navigate(DesktopRoute.Person(it)) },
                                )
                            is DesktopRoute.Show ->
                                DesktopShowDetailScreen(
                                    itemId = route.itemId,
                                    refreshTrigger = appState.refreshTrigger,
                                    onSeasonClick = { sId, seasId, title ->
                                        appState.navigate(DesktopRoute.Season(sId, seasId, title))
                                    },
                                    onPersonClick = { appState.navigate(DesktopRoute.Person(it)) },
                                    onItemClick = { appState.navigateToItem(it) },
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
                                    onPlay = ::playItemLocally,
                                    onPlayRemote = { id, pos ->
                                        remoteController.playItem(id, pos)
                                    },
                                )
                            is DesktopRoute.Person ->
                                DesktopPersonDetailScreen(
                                    personId = route.personId,
                                    refreshTrigger = appState.refreshTrigger,
                                    onItemClick = { appState.navigateToItem(it) },
                                )
                            DesktopRoute.SetupAddServer ->
                                DesktopAddServerScreen(
                                    onSuccess = { appState.navigate(DesktopRoute.SetupLogin) },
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
                                    onAddUser = { appState.navigate(DesktopRoute.SetupLogin) },
                                    onChangeServer = {
                                        appState.navigate(DesktopRoute.SetupServers)
                                    },
                                    onBack =
                                        if (appState.canGoBack) ({ appState.goBack() }) else null,
                                )
                            DesktopRoute.SetupLogin ->
                                DesktopLoginScreen(
                                    onSuccess = {
                                        appState.navigate(DesktopRoute.Home, clearHistory = true)
                                    },
                                    onChangeServer = {
                                        appState.navigate(DesktopRoute.SetupServers)
                                    },
                                    onBack =
                                        if (appState.canGoBack) ({ appState.goBack() }) else null,
                                )
                            is DesktopRoute.Player -> Unit
                        }
                    }

                    // Remote-only floating CastMiniPlayer (hidden when no remote session is active)
                    if (remoteState.isConnected && !remoteState.isExpandedPanelOpen) {
                        DesktopCastMiniPlayer(
                            state = remoteState,
                            onTogglePlayPause = { remoteController.playPause() },
                            onExpand = { remoteController.setExpandedPanelOpen(true) },
                            modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
                        )
                    }

                    // Bottom-left tablet-style AccountMenu overlay
                    DesktopAccountMenuOverlay(
                        isOpen = appState.isAccountMenuOpen,
                        userName = accountState.user?.name.orEmpty(),
                        userImageUrl = accountState.userImageUrl,
                        otherUsers = accountState.otherUsers,
                        isAccountListExpanded = accountState.isAccountListExpanded,
                        baseUrl = accountState.baseUrl,
                        isOffline = mainState.isOfflineMode,
                        isQuickConnectLoading = accountState.isQuickConnectLoading,
                        quickConnectSuccess = accountState.quickConnectSuccess,
                        onClose = { appState.isAccountMenuOpen = false },
                        onToggleAccountList = {
                            accountViewModel.onAction(AccountAction.ToggleAccountList)
                        },
                        onSwitchUser = { user ->
                            accountViewModel.onAction(AccountAction.SwitchUser(user.id))
                        },
                        onAddUser = { appState.navigate(DesktopRoute.SetupLogin) },
                        onManageAccounts = { appState.navigate(DesktopRoute.SetupUsers) },
                        onManageAccount = { appState.navigate(DesktopRoute.SetupUsers) },
                        onQuickConnectSubmit = { code ->
                            accountViewModel.onAction(AccountAction.OnQuickConnectSubmit(code))
                        },
                        onClearQuickConnect = {
                            accountViewModel.onAction(AccountAction.ClearQuickConnectStatus)
                        },
                        onOpenSettings = {
                            settingsCategory = DesktopSettingsCategory.APPEARANCE
                            appState.isSettingsOpen = true
                        },
                        onOpenSyncPlay = { appState.navigate(DesktopRoute.SyncPlay) },
                        onOpenAbout = {
                            settingsCategory = DesktopSettingsCategory.ABOUT
                            appState.isSettingsOpen = true
                        },
                        onOpenUrl = { url ->
                            runCatching {
                                if (Desktop.isDesktopSupported()) {
                                    Desktop.getDesktop().browse(URI(url))
                                }
                            }
                        },
                    )

                    // Centered two-pane modal Settings dialog
                    DesktopSettingsModal(
                        isOpen = appState.isSettingsOpen,
                        appPreferences = appPreferences,
                        downloadsDir = platformPaths.downloadsDir.toString(),
                        versionName = appBuildInfo.versionName,
                        onManageServers = { appState.navigate(DesktopRoute.SetupServers) },
                        onClose = { appState.isSettingsOpen = false },
                        initialCategory = settingsCategory,
                    )

                    if (appState.isRemotePickerOpen) {
                        DesktopRemoteDeviceDialog(
                            state = remoteState,
                            onConnect = { remoteController.connect(it) },
                            onDisconnect = { remoteController.disconnect() },
                            onDismiss = { appState.isRemotePickerOpen = false },
                        )
                    }
                }
            }
        }

        // Seamless floating Picture-in-Picture window
        if (playerState.isPipActive && playerState.currentRequest != null) {
            DesktopPictureInPictureWindow(
                controller = playerController,
                onRestore = {
                    val req = playerState.currentRequest ?: return@DesktopPictureInPictureWindow
                    playerController.setPipActive(false)
                    appState.navigate(DesktopRoute.Player(req))
                },
                onClose = {
                    playerController.setPipActive(false)
                    playerController.stop()
                },
            )
        }
    }
}

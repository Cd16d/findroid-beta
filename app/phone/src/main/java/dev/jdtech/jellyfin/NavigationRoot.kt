package dev.jdtech.jellyfin

import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.drawHomeAmbientGlow
import dev.jdtech.jellyfin.film.presentation.home.HomeAction
import dev.jdtech.jellyfin.film.presentation.home.HomeViewModel
import dev.jdtech.jellyfin.film.presentation.search.SearchAction
import dev.jdtech.jellyfin.film.presentation.search.SearchViewModel
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidBoxSet
import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidFolder
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.VolumeKeyEvent
import dev.jdtech.jellyfin.navigation.AccountMenuHost
import dev.jdtech.jellyfin.navigation.navigateOrReuse
import dev.jdtech.jellyfin.navigation.resumedAction
import dev.jdtech.jellyfin.navigation.setupEntries
import dev.jdtech.jellyfin.navigation.truncateTo
import dev.jdtech.jellyfin.player.cast.models.CastConnectionState
import dev.jdtech.jellyfin.player.cast.presentation.CastSessionViewModel
import dev.jdtech.jellyfin.player.core.presentation.remote.RemoteControlViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.SyncPlayViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorDisconnected
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorPlaying
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorReconnecting
import dev.jdtech.jellyfin.player.core.presentation.syncplay.resolveDefaultSyncPlayGroupName
import dev.jdtech.jellyfin.player.core.remote.RemoteNavigationEvent
import dev.jdtech.jellyfin.player.core.remote.RemoteUiEvent
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNavigationEvent
import dev.jdtech.jellyfin.presentation.account.AccountManagementScreen
import dev.jdtech.jellyfin.presentation.account.security.AccountUnlockOverlay
import dev.jdtech.jellyfin.presentation.cast.CastNavigationHost
import dev.jdtech.jellyfin.presentation.components.AppChromeState
import dev.jdtech.jellyfin.presentation.components.ErrorDialog
import dev.jdtech.jellyfin.presentation.components.LocalAppChromeState
import dev.jdtech.jellyfin.presentation.components.UnifiedAppHeader
import dev.jdtech.jellyfin.presentation.download.DownloadsScreen
import dev.jdtech.jellyfin.presentation.download.ShowDownloadsScreen
import dev.jdtech.jellyfin.presentation.film.CollectionScreen
import dev.jdtech.jellyfin.presentation.film.EpisodeScreen
import dev.jdtech.jellyfin.presentation.film.FavoritesScreen
import dev.jdtech.jellyfin.presentation.film.HomeScreen
import dev.jdtech.jellyfin.presentation.film.LibraryScreen
import dev.jdtech.jellyfin.presentation.film.MediaScreen
import dev.jdtech.jellyfin.presentation.film.MovieScreen
import dev.jdtech.jellyfin.presentation.film.PersonScreen
import dev.jdtech.jellyfin.presentation.film.SearchScreen
import dev.jdtech.jellyfin.presentation.film.SeasonScreen
import dev.jdtech.jellyfin.presentation.film.ShowScreen
import dev.jdtech.jellyfin.presentation.film.components.ServerSelectionBottomSheet
import dev.jdtech.jellyfin.presentation.settings.AboutScreen
import dev.jdtech.jellyfin.presentation.settings.DeviceScreen
import dev.jdtech.jellyfin.presentation.settings.DownloadPresetsScreen
import dev.jdtech.jellyfin.presentation.settings.SettingsAdaptiveScreen
import dev.jdtech.jellyfin.presentation.settings.SettingsFileEditScreen
import dev.jdtech.jellyfin.presentation.settings.SettingsScreen
import dev.jdtech.jellyfin.presentation.settings.SettingsServerNetworkScreen
import dev.jdtech.jellyfin.presentation.settings.SettingsServersScreen
import dev.jdtech.jellyfin.presentation.settings.SettingsUsersScreen
import dev.jdtech.jellyfin.presentation.settings.SmartDownloadsScreen
import dev.jdtech.jellyfin.presentation.setup.login.LoginScreen
import dev.jdtech.jellyfin.presentation.setup.permission.PermissionScreen
import dev.jdtech.jellyfin.presentation.setup.users.ProfilePickerScreen
import dev.jdtech.jellyfin.presentation.syncplay.SyncPlayBottomSheet
import dev.jdtech.jellyfin.presentation.utils.LocalOfflineMode
import dev.jdtech.jellyfin.settings.R as SettingsR
import dev.jdtech.jellyfin.setup.presentation.permission.PermissionAction
import dev.jdtech.jellyfin.setup.presentation.permission.PermissionViewModel
import dev.jdtech.jellyfin.utils.toHeroCardColors
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

private val TOP_LEVEL_ROUTES = setOf(HomeRoute, MediaRoute, SearchRoute, DownloadsRoute)
private val GLOBAL_TRANSITION_SPEC = fadeIn(tween(300)) togetherWith fadeOut(tween(300))

data class TabBarItem(
    @param:StringRes val title: Int,
    @param:DrawableRes val icon: Int,
    val route: NavKey,
    val enabled: Boolean = true,
)

val homeTab =
    TabBarItem(title = CoreR.string.title_home, icon = CoreR.drawable.ic_home, route = HomeRoute)

val mediaTab =
    TabBarItem(
        title = CoreR.string.title_my_library,
        icon = CoreR.drawable.ic_library,
        route = MediaRoute,
    )

val searchTab =
    TabBarItem(
        title = CoreR.string.search,
        icon = CoreR.drawable.ic_search,
        route = SearchRoute,
    )

val downloadsTab =
    TabBarItem(
        title = CoreR.string.title_download,
        icon = CoreR.drawable.ic_download,
        route = DownloadsRoute,
    )

val LocalCastPlayerHeight = compositionLocalOf { 0.dp }

val LocalVolumeKeyEvents = compositionLocalOf<SharedFlow<VolumeKeyEvent>> { MutableSharedFlow() }

@Composable
fun NavigationRoot(
    hasServers: Boolean,
    hasCurrentServer: Boolean,
    hasCurrentUser: Boolean,
    showProfilePicker: Boolean = false,
    lockedActiveUser: User? = null,
    onActiveUserUnlocked: (Uuid) -> Unit = {},
    onDismissProfilePicker: (Uuid?) -> Unit = {},
    onRequestProfilePicker: () -> Unit = {},
) {
    val setupComplete = hasServers && hasCurrentServer && hasCurrentUser

    val setupStartRoute: NavKey =
        when {
            hasServers && hasCurrentServer -> UsersRoute
            hasServers -> ServersRoute
            else -> WelcomeRoute
        }

    // Navigation state for both modes is hoisted so that it survives switching between them.
    val setupBackStack = rememberNavBackStack(setupStartRoute)
    val profilePickerBackStack = rememberNavBackStack(ProfilePickerRoute)
    val navigationState =
        rememberNavigationState(
            startRoute = HomeRoute,
            topLevelRoutes = TOP_LEVEL_ROUTES,
        )
    val navigator = remember(navigationState) { Navigator(navigationState) }

    // The entry decorators hold the per-entry SavedState and ViewModel stores. They must be
    // hoisted as well, otherwise the retained state would be discarded when switching modes.
    val saveableStateHolderDecorator = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
    val viewModelStoreDecorator = rememberViewModelStoreNavEntryDecorator<NavKey>()
    val entryDecorators =
        remember(saveableStateHolderDecorator, viewModelStoreDecorator) {
            listOf(saveableStateHolderDecorator, viewModelStoreDecorator)
        }

    // Live setup condition: keep the back stacks in a consistent state across mode switches. The
    // stacks are reconciled during composition (rather than in a LaunchedEffect, which only runs
    // after the first frame has been composed) so the first frame of the new mode already shows
    // the right screen.
    val appliedSetupMode = remember { AppliedSetupMode(setupComplete) }
    if (appliedSetupMode.setupComplete != setupComplete) {
        if (setupComplete) {
            // Setup completed: discard the setup flow and land on Home.
            navigator.navigateHome()
        } else {
            // Setup became incomplete: restart the setup flow at the appropriate screen.
            setupBackStack.clear()
            setupBackStack.add(setupStartRoute)
        }
        appliedSetupMode.setupComplete = setupComplete
    }

    val appliedProfilePickerMode = remember { AppliedProfilePickerMode(showProfilePicker) }
    if (appliedProfilePickerMode.active != showProfilePicker) {
        if (showProfilePicker) {
            profilePickerBackStack.clear()
            profilePickerBackStack.add(ProfilePickerRoute)
        }
        appliedProfilePickerMode.active = showProfilePicker
    }

    val pendingSetupLogin = remember { PendingSetupLogin() }
    val showPickerMode = hasServers && hasCurrentServer && showProfilePicker
    if (!setupComplete && !showPickerMode && pendingSetupLogin.openLogin) {
        setupBackStack.clear()
        setupBackStack.add(UsersRoute)
        setupBackStack.add(LoginRoute())
        pendingSetupLogin.openLogin = false
    }

    // The activity-scoped permission ViewModel is shared by the interstitial and the setup screen.
    val permissionViewModel: PermissionViewModel = koinViewModel()
    val permissionState by permissionViewModel.state.collectAsStateWithLifecycle()

    if (setupComplete || showPickerMode) {
        // Upgrader interstitial: shown before the home screen until the user decides or
        // dismisses it for this session.
        if (setupComplete && permissionState.showInterstitial) {
            PermissionScreen(
                viewModel = permissionViewModel,
                onDecided = {},
                onBackPressed = { permissionViewModel.onAction(PermissionAction.OnDismiss) },
            )
        } else if (showProfilePicker) {
            ProfilePickerNavigation(
                backStack = profilePickerBackStack,
                navigator = navigator,
                entryDecorators = entryDecorators,
                onDismissProfilePicker = onDismissProfilePicker,
                onNavigateToLogin = {
                    pendingSetupLogin.openLogin = true
                    onDismissProfilePicker(null)
                },
            )
        } else if (lockedActiveUser != null) {
            AccountUnlockOverlay(
                user = lockedActiveUser,
                isDismissible = false,
                onUnlocked = { unlockedId -> onActiveUserUnlocked(unlockedId) },
                onAccountRemoved = {},
            )
        } else {
            MainNavigation(
                navigationState = navigationState,
                navigator = navigator,
                entryDecorators = entryDecorators,
                isOfflineMode = LocalOfflineMode.current,
                permissionViewModel = permissionViewModel,
                permissionApplicable = permissionState.currentRequest != null,
                onRequestProfilePicker = onRequestProfilePicker,
            )
        }
    } else {
        SetupNavigation(
            backStack = setupBackStack,
            entryDecorators = entryDecorators,
            permissionViewModel = permissionViewModel,
            permissionApplicable = permissionState.currentRequest != null,
        )
    }
}

/**
 * Remembers the setup mode that the back stacks were last reconciled for. Deliberately not
 * observable state: it is written during composition, which must not schedule recompositions.
 */
private class AppliedSetupMode(var setupComplete: Boolean)

private class AppliedProfilePickerMode(var active: Boolean)

private class PendingSetupLogin(var openLogin: Boolean = false)

@Composable
private fun ProfilePickerNavigation(
    backStack: NavBackStack<NavKey>,
    navigator: Navigator,
    entryDecorators: List<NavEntryDecorator<NavKey>>,
    onDismissProfilePicker: (Uuid?) -> Unit,
    onNavigateToLogin: () -> Unit,
) {
    val goBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    val entryProvider = entryProvider {
        entry<ProfilePickerRoute> {
            ProfilePickerScreen(
                onProfileSelected = { selectedUserId ->
                    navigator.navigateHome()
                    onDismissProfilePicker(selectedUserId)
                },
                onManageClick = dropUnlessResumed { backStack.add(SettingsUsersRoute()) },
                onNavigateToLogin = onNavigateToLogin,
                onAddAccountClick = dropUnlessResumed { backStack.add(LoginRoute()) },
            )
        }
        entry<SettingsUsersRoute> { key ->
            SettingsUsersScreen(
                serverId = key.serverId,
                onAddUserClick = dropUnlessResumed { backStack.add(LoginRoute()) },
                onPublicUserClick =
                    resumedAction { username -> backStack.add(LoginRoute(username = username)) },
                onManageUserClick =
                    resumedAction { userId ->
                        backStack.add(AccountManagementRoute(userId = userId.toString()))
                    },
                navigateBack = dropUnlessResumed { goBack() },
            )
        }
        entry<AccountManagementRoute> { key ->
            AccountManagementScreen(
                userId = Uuid.parse(key.userId),
                navigateBack = dropUnlessResumed { goBack() },
            )
        }
        entry<LoginRoute> { key ->
            LoginScreen(
                onSuccess =
                    dropUnlessResumed {
                        navigator.navigateHome()
                        onDismissProfilePicker(null)
                    },
                onChangeServerClick = dropUnlessResumed { goBack() },
                onBackClick = dropUnlessResumed { goBack() },
                prefilledUsername = key.username,
            )
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = goBack,
        entryDecorators = entryDecorators,
        entryProvider = entryProvider,
        transitionSpec = { GLOBAL_TRANSITION_SPEC },
        popTransitionSpec = { GLOBAL_TRANSITION_SPEC },
        predictivePopTransitionSpec = { _ -> GLOBAL_TRANSITION_SPEC },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainNavigation(
    navigationState: NavigationState,
    navigator: Navigator,
    entryDecorators: List<NavEntryDecorator<NavKey>>,
    isOfflineMode: Boolean,
    permissionViewModel: PermissionViewModel,
    permissionApplicable: Boolean,
    onRequestProfilePicker: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModelStoreOwner = context as ViewModelStoreOwner
    val homeViewModel: HomeViewModel = koinViewModel(viewModelStoreOwner = viewModelStoreOwner)
    val searchViewModel: SearchViewModel = koinViewModel(viewModelStoreOwner = viewModelStoreOwner)
    val syncPlayViewModel: SyncPlayViewModel =
        koinViewModel(viewModelStoreOwner = viewModelStoreOwner)
    val remoteControlViewModel: RemoteControlViewModel =
        koinViewModel(viewModelStoreOwner = viewModelStoreOwner)
    val castSessionViewModel: CastSessionViewModel =
        koinViewModel(viewModelStoreOwner = viewModelStoreOwner)
    val homeState by homeViewModel.state.collectAsStateWithLifecycle()
    val syncPlayState by syncPlayViewModel.state.collectAsStateWithLifecycle()
    val syncPlayUsername by syncPlayViewModel.currentUsername.collectAsStateWithLifecycle()
    val castConnectionState by castSessionViewModel.connectionState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (homeViewModel.state.value.server == null) {
            homeViewModel.loadData()
        }
    }

    var showSyncPlaySheet by remember { mutableStateOf(false) }
    var showHomeErrorDialog by rememberSaveable { mutableStateOf(false) }
    var showServerSelectionBottomSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val showServerSelectionSheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, syncPlayViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                syncPlayViewModel.onAppForegrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isOfflineMode) {
        if (!isOfflineMode) {
            syncPlayViewModel.refreshAccess()
        }
    }

    LaunchedEffect(syncPlayViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            syncPlayViewModel.navigationEvents.collect { event ->
                when (event) {
                    is SyncPlayNavigationEvent.LaunchPlayer -> {
                        val intent = Intent(context, PlayerActivity::class.java)
                        intent.putExtra("itemId", event.itemId.toString())
                        intent.putExtra("itemKind", "")
                        intent.putExtra("startFromBeginning", true)
                        intent.putExtra("startPositionMs", event.startPositionMs)
                        context.startActivity(intent)
                    }
                }
            }
        }
    }

    LaunchedEffect(remoteControlViewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch {
                remoteControlViewModel.navigationEvents.collect { event ->
                    when (event) {
                        is RemoteNavigationEvent.LaunchPlayer -> {
                            val intent =
                                Intent(context, PlayerActivity::class.java).apply {
                                    putExtra("itemId", event.itemId.toString())
                                    putExtra("itemKind", "")
                                    putExtra("startFromBeginning", event.startPositionMs == 0L)
                                    event.startPositionMs?.let { putExtra("startPositionMs", it) }
                                    event.mediaSourceId
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let {
                                            putExtra("mediaSourceId", it)
                                        }
                                    event.audioStreamIndex?.let { putExtra("audioStreamIndex", it) }
                                    event.subtitleStreamIndex?.let {
                                        putExtra("subtitleStreamIndex", it)
                                    }
                                }
                            context.startActivity(intent)
                        }
                        is RemoteNavigationEvent.TvNavigation -> Unit
                    }
                }
            }
            launch {
                remoteControlViewModel.uiEvents.collect { event ->
                    when (event) {
                        is RemoteUiEvent.DisplayMessage -> {
                            val formatted =
                                if (!event.header.isNullOrBlank() && event.text.isNotBlank()) {
                                    context.getString(
                                        CoreR.string.remote_message_with_header,
                                        event.header,
                                        event.text,
                                    )
                                } else {
                                    event.text.ifBlank { event.header.orEmpty() }
                                }
                            if (formatted.isNotBlank()) {
                                val duration =
                                    if ((event.timeoutMs ?: 0L) > 3500L) SnackbarDuration.Long
                                    else SnackbarDuration.Short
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
    }

    val navigationItems = listOf(homeTab, mediaTab, searchTab, downloadsTab)
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()
    val isExpandedScreen =
        windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
            WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
        )
    val isMediumScreen =
        windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
            WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
        )
    val isMediumHeight =
        windowAdaptiveInfo.windowSizeClass.isHeightAtLeastBreakpoint(
            WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND,
        )
    val isTabletExpanded = isExpandedScreen && isMediumHeight
    val customNavSuiteType =
        with(windowAdaptiveInfo.windowSizeClass) {
            when {
                // Compact Width (Phone Portrait) -> Always Compact Bar
                !isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) -> {
                    NavigationSuiteType.ShortNavigationBarCompact
                }

                // Expanded Width (Tablet Landscape/PC) OR Compact Height (Phone Landscape) -> Rail
                isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ||
                    !isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND) -> {
                    NavigationSuiteType.WideNavigationRailCollapsed
                }

                // Medium Width + Medium Height (Tablet Portrait) -> Medium Bar
                else -> {
                    NavigationSuiteType.ShortNavigationBarMedium
                }
            }
        }

    val isNavRail = customNavSuiteType == NavigationSuiteType.WideNavigationRailCollapsed

    val tabRoutes = navigationItems.map { it.route }
    val topLevelRoute = navigationState.topLevelRoute
    val currentRoute = navigationState.currentBackStack().lastOrNull()
    val isTabRoot = currentRoute == topLevelRoute && topLevelRoute in tabRoutes
    val isExcluded = isExcludedFromNavigation(currentRoute)

    var isBottomBarVisible by remember { mutableStateOf(true) }

    LaunchedEffect(currentRoute) { isBottomBarVisible = true }

    val showNavSuite =
        when {
            isExcluded -> false
            isNavRail -> true
            isTabRoot -> true
            else -> isBottomBarVisible
        }

    val navigationSuiteScaffoldState = rememberNavigationSuiteScaffoldState()

    LaunchedEffect(showNavSuite) {
        if (showNavSuite) {
            navigationSuiteScaffoldState.show()
        } else {
            navigationSuiteScaffoldState.hide()
        }
    }

    var isAccountMenuOpen by remember { mutableStateOf(false) }

    val nestedScrollConnection =
        remember(isNavRail, isTabRoot) {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (consumed.y < -15f) {
                        if (!isNavRail && !isTabRoot) {
                            isBottomBarVisible = false
                        }
                    } else if (consumed.y > 15f || available.y > 15f) {
                        if (!isNavRail) {
                            isBottomBarVisible = true
                        }
                    }
                    return Offset.Zero
                }
            }
        }

    val entryProvider = entryProvider {
        mainEntries(
            navigator = navigator,
            homeViewModel = homeViewModel,
            onUserClick = { isAccountMenuOpen = true },
            onSyncPlayClick = { showSyncPlaySheet = true },
            permissionViewModel = permissionViewModel,
            permissionApplicable = permissionApplicable,
            onRequestProfilePicker = onRequestProfilePicker,
        )
    }

    AccountMenuHost(
        isMenuOpen = isAccountMenuOpen,
        onCloseMenu = { isAccountMenuOpen = false },
        navigator = navigator,
        onOpenSyncPlay = { showSyncPlaySheet = true },
    ) {
        CastNavigationHost(
            currentRoute = currentRoute,
            isOfflineMode = isOfflineMode,
            isExpandedScreen = isExpandedScreen,
            isMediumScreen = isMediumScreen,
            isNavRail = isNavRail,
            showNavSuite = showNavSuite,
            isAccountMenuOpen = isAccountMenuOpen,
        ) {
            val appChromeState = remember { AppChromeState() }
            val density = LocalDensity.current
            val isHomeAmbientVisible =
                currentRoute == HomeRoute && homeState.suggestionsSection != null
            val homeGlowVisibility by
                animateFloatAsState(
                    targetValue = if (isHomeAmbientVisible) 1f else 0f,
                    animationSpec = tween(durationMillis = 300),
                    label = "homeAmbientVisibility",
                )
            val fallbackHomeGlowColor =
                remember(homeState.suggestionsSection) {
                    val firstItem = homeState.suggestionsSection?.items?.firstOrNull()
                    val hash =
                        (firstItem?.images?.backdrop
                                ?: firstItem?.images?.showBackdrop
                                ?: firstItem?.images?.primary
                                ?: firstItem?.images?.showPrimary)
                            ?.blurHash
                    if (homeState.suggestionsSection != null) {
                        hash.toHeroCardColors().glowColor
                    } else {
                        Color.Transparent
                    }
                }
            val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f

            val showStandaloneRailLogo = isNavRail && isMediumHeight
            val railWidthDp =
                if (isNavRail) {
                    val measuredPx = appChromeState.rootWidthPx - appChromeState.contentWidthPx
                    if (measuredPx > 0) with(density) { measuredPx.toDp() } else 96.dp
                } else {
                    0.dp
                }

            val showUnifiedHeader =
                currentRoute == HomeRoute ||
                    currentRoute == MediaRoute ||
                    (currentRoute == SearchRoute && isTabletExpanded)
            val headerScrollOffsetProvider: () -> Float =
                remember(currentRoute, appChromeState) {
                    when (currentRoute) {
                        HomeRoute -> {
                            { appChromeState.homeScrollOffsetProvider() }
                        }
                        MediaRoute -> {
                            { appChromeState.mediaScrollOffsetProvider() }
                        }
                        SearchRoute -> {
                            { appChromeState.searchScrollOffsetProvider() }
                        }
                        else -> {
                            { 0f }
                        }
                    }
                }

            CompositionLocalProvider(LocalAppChromeState provides appChromeState) {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .onSizeChanged { appChromeState.rootWidthPx = it.width }
                            .background(MaterialTheme.colorScheme.background)
                            .drawBehind {
                                if (homeGlowVisibility > 0.001f) {
                                    val liveColor = appChromeState.homeAmbientColorProvider()
                                    val effectiveColor =
                                        if (liveColor.alpha > 0.001f) {
                                            liveColor
                                        } else {
                                            fallbackHomeGlowColor
                                        }
                                    drawHomeAmbientGlow(
                                        ambientColor = effectiveColor,
                                        scrollOffsetPx = appChromeState.homeScrollOffsetProvider(),
                                        topAnchorPx = appChromeState.homeAmbientTopAnchorPx,
                                        isDarkTheme = isDarkTheme,
                                        visibility = homeGlowVisibility,
                                    )
                                }
                            },
                ) {
                    NavigationSuiteScaffold(
                        navigationItems = {
                            val haptics = LocalHapticFeedback.current
                            navigationItems.forEach { item ->
                                NavigationSuiteItem(
                                    selected = topLevelRoute == item.route,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (topLevelRoute == item.route) {
                                            if (navigationState.currentBackStack().size > 1) {
                                                navigationState.currentBackStack().truncateTo(1)
                                            }
                                            if (item.route == SearchRoute) {
                                                searchViewModel.onAction(
                                                    SearchAction.OnTabReselected,
                                                )
                                            }
                                        } else {
                                            navigator.navigate(item.route)
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            painter = painterResource(item.icon),
                                            contentDescription = stringResource(item.title),
                                        )
                                    },
                                    enabled = item.enabled,
                                    label = { Text(text = stringResource(item.title)) },
                                    navigationSuiteType = customNavSuiteType,
                                )
                            }
                        },
                        navigationItemVerticalArrangement = Arrangement.Center,
                        navigationSuiteType = customNavSuiteType,
                        containerColor = Color.Transparent,
                        navigationSuiteColors =
                            NavigationSuiteDefaults.colors(
                                wideNavigationRailColors =
                                    WideNavigationRailDefaults.colors(
                                        containerColor = Color.Transparent,
                                    ),
                                navigationRailContainerColor = Color.Transparent,
                            ),
                        state = navigationSuiteScaffoldState,
                    ) {
                        CastContentLayout(
                            modifier =
                                Modifier.onSizeChanged { appChromeState.contentWidthPx = it.width }
                                    .nestedScroll(nestedScrollConnection),
                        ) {
                            NavDisplay(
                                entries =
                                    navigationState.toDecoratedEntries(
                                        entryDecorators,
                                        entryProvider,
                                    ),
                                onBack = { navigator.goBack() },
                                transitionSpec = { GLOBAL_TRANSITION_SPEC },
                                popTransitionSpec = { GLOBAL_TRANSITION_SPEC },
                                predictivePopTransitionSpec = { _ -> GLOBAL_TRANSITION_SPEC },
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showUnifiedHeader,
                        enter = fadeIn(animationSpec = tween(durationMillis = 180)),
                        exit = fadeOut(animationSpec = tween(durationMillis = 180)),
                        modifier = Modifier.align(Alignment.TopCenter),
                    ) {
                        UnifiedAppHeader(
                            serverName = homeState.server?.name ?: "",
                            userName = homeState.userName,
                            userImageUrl = homeState.userImageUrl,
                            isLoading = homeState.isLoading,
                            isError = homeState.error != null,
                            pullProgress =
                                if (currentRoute == HomeRoute) appChromeState.homePullProgress
                                else 0f,
                            isOffline = homeState.isOffline,
                            isCheckingConnection = homeState.isCheckingConnection,
                            onServerClick = { showServerSelectionBottomSheet = true },
                            onErrorClick = { showHomeErrorDialog = true },
                            onRetryClick = { homeViewModel.onAction(HomeAction.OnRetryClick) },
                            onOfflineClick = { homeViewModel.onAction(HomeAction.OnOfflineClick) },
                            onUserClick = { isAccountMenuOpen = true },
                            isSyncPlayActive = syncPlayState.isActive,
                            isSyncPlayPlaying = syncPlayState.isIndicatorPlaying,
                            isSyncPlayReconnecting = syncPlayState.isIndicatorReconnecting,
                            isSyncPlayDisconnected = syncPlayState.isIndicatorDisconnected,
                            onSyncPlayClick = { showSyncPlaySheet = true },
                            scrollOffsetProvider = headerScrollOffsetProvider,
                            isNavRail = isNavRail,
                            showStandaloneRailLogo = showStandaloneRailLogo,
                            railWidthDp = railWidthDp,
                            handleEndInsets = !isTabletExpandedPlayerOpen,
                            centerContent =
                                if (currentRoute == SearchRoute && isTabletExpanded) {
                                    appChromeState.searchCenterContent
                                } else {
                                    null
                                },
                            bottomContent =
                                if (currentRoute == SearchRoute && isTabletExpanded) {
                                    appChromeState.searchBottomContent
                                } else {
                                    null
                                },
                        )
                    }

                    val castBottomPadding = LocalCastPlayerHeight.current
                    val bottomClearance =
                        maxOf(
                            castBottomPadding,
                            if (!isNavRail && showNavSuite) 80.dp else 16.dp,
                        )
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier =
                            Modifier.align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(
                                    start = if (isNavRail) railWidthDp else 16.dp,
                                    end = 16.dp,
                                    bottom = bottomClearance,
                                ),
                    )
                }
            }
        }
    }

    if (homeState.error != null && showHomeErrorDialog) {
        ErrorDialog(
            exception = homeState.error!!,
            onDismissRequest = { showHomeErrorDialog = false },
        )
    }

    if (showServerSelectionBottomSheet) {
        ServerSelectionBottomSheet(
            currentServerId = homeState.server?.id ?: "",
            onUpdate = { isServerChange ->
                if (!isServerChange) {
                    homeViewModel.onAction(HomeAction.OnRetryClick)
                }
                scope
                    .launch { showServerSelectionSheetState.hide() }
                    .invokeOnCompletion {
                        if (!showServerSelectionSheetState.isVisible) {
                            showServerSelectionBottomSheet = false
                        }
                    }
            },
            onManage = {
                navigator.navigate(SettingsServersRoute)
                scope.launch { showServerSelectionSheetState.hide() }
            },
            onDismissRequest = { showServerSelectionBottomSheet = false },
            sheetState = showServerSelectionSheetState,
            onOpenProfilePicker = {
                showServerSelectionBottomSheet = false
                onRequestProfilePicker()
            },
        )
    }

    if (showSyncPlaySheet) {
        val defaultGroupName = resolveDefaultSyncPlayGroupName(syncPlayUsername)
        SyncPlayBottomSheet(
            state = syncPlayState,
            defaultGroupName = defaultGroupName,
            isOffline = isOfflineMode,
            isCastConnected = castConnectionState == CastConnectionState.CONNECTED,
            onDismissRequest = { showSyncPlaySheet = false },
            onRefresh = syncPlayViewModel::refreshGroups,
            onCreateGroup = syncPlayViewModel::createGroup,
            onJoinGroup = syncPlayViewModel::joinGroup,
            onLeaveGroup = syncPlayViewModel::leaveGroup,
            onRejoinStream = syncPlayViewModel::rejoinActiveStream,
            onReconnect = syncPlayViewModel::reconnectNow,
            onClearError = syncPlayViewModel::clearError,
        )
    }
}

@Composable
private fun SetupNavigation(
    backStack: NavBackStack<NavKey>,
    entryDecorators: List<NavEntryDecorator<NavKey>>,
    permissionViewModel: PermissionViewModel,
    permissionApplicable: Boolean,
) {
    val navigate: (NavKey) -> Unit = backStack::add
    val goBack: () -> Unit = { backStack.removeLastOrNull() }
    val navigateOrReuse: (NavKey) -> Unit = backStack::navigateOrReuse

    val entryProvider = entryProvider {
        setupEntries(
            navigate = navigate,
            goBack = goBack,
            navigateOrReuse = navigateOrReuse,
            showBack = backStack.size > 1,
            onSetupComplete = {},
            permissionViewModel = permissionViewModel,
            permissionApplicable = permissionApplicable,
        )
    }

    NavDisplay(
        backStack = backStack,
        onBack = goBack,
        entryDecorators = entryDecorators,
        entryProvider = entryProvider,
        transitionSpec = { GLOBAL_TRANSITION_SPEC },
        popTransitionSpec = { GLOBAL_TRANSITION_SPEC },
        predictivePopTransitionSpec = { _ -> GLOBAL_TRANSITION_SPEC },
    )
}

private fun EntryProviderScope<NavKey>.mainEntries(
    navigator: Navigator,
    homeViewModel: HomeViewModel,
    onUserClick: () -> Unit,
    onSyncPlayClick: () -> Unit,
    permissionViewModel: PermissionViewModel,
    permissionApplicable: Boolean,
    onRequestProfilePicker: () -> Unit,
) {
    setupEntries(
        navigate = navigator::navigate,
        goBack = navigator::goBack,
        navigateOrReuse = navigator::navigateOrReuse,
        showBack = true,
        onSetupComplete = { navigator.navigateHome() },
        permissionViewModel = permissionViewModel,
        permissionApplicable = permissionApplicable,
    )
    entry<HomeRoute> {
        HomeScreen(
            onLibraryClick =
                resumedAction { library ->
                    navigator.navigate(
                        LibraryRoute(
                            libraryId = library.id.toString(),
                            libraryName = library.name,
                            libraryType = library.type,
                        ),
                    )
                },
            onUserClick = dropUnlessResumed { onUserClick() },
            onManageServers = dropUnlessResumed { navigator.navigate(SettingsServersRoute) },
            onItemClick = resumedAction { item -> navigateToItem(navigator, item) },
            onSyncPlayClick = onSyncPlayClick,
            onOpenProfilePicker = { onRequestProfilePicker() },
            viewModel = homeViewModel,
        )
    }
    entry<MediaRoute> {
        MediaScreen(
            onItemClick = resumedAction { item -> navigateToItem(navigator, item) },
            onFavoritesClick = dropUnlessResumed { navigator.navigate(FavoritesRoute) },
            onGoToDownloads = dropUnlessResumed { navigator.navigate(DownloadsRoute) },
        )
    }
    entry<SearchRoute> {
        SearchScreen(onItemClick = resumedAction { item -> navigateToItem(navigator, item) })
    }
    entry<DownloadsRoute> {
        DownloadsScreen(
            onMovieClick =
                resumedAction { movie ->
                    navigator.navigate(MovieRoute(movieId = movie.id.toString()))
                },
            onShowClick =
                resumedAction { show ->
                    navigator.navigate(
                        ShowDownloadsRoute(
                            showId = show.id.toString(),
                            showTitle = show.name,
                        ),
                    )
                },
            onStorageClick =
                dropUnlessResumed {
                    navigator.navigate(SettingsRoute(indexes = listOf(CoreR.string.title_download)))
                },
            onExploreLibraryClick = dropUnlessResumed { navigator.navigate(MediaRoute) },
            onGoOnlineClick = {},
        )
    }
    entry<ShowDownloadsRoute> { key ->
        ShowDownloadsScreen(
            showId = Uuid.parse(key.showId),
            showTitle = key.showTitle,
            onEpisodeClick =
                resumedAction { episode ->
                    navigator.navigate(EpisodeRoute(episodeId = episode.id.toString()))
                },
            navigateBack = dropUnlessResumed { navigator.goBack() },
        )
    }
    entry<LibraryRoute> { key ->
        LibraryScreen(
            libraryId = Uuid.parse(key.libraryId),
            libraryName = key.libraryName,
            libraryType = key.libraryType,
            onItemClick = resumedAction { item -> navigateToItem(navigator, item) },
            navigateBack = dropUnlessResumed { navigator.goBack() },
        )
    }
    entry<CollectionRoute> { key ->
        CollectionScreen(
            collectionId = Uuid.parse(key.collectionId),
            collectionName = key.collectionName,
            onItemClick = resumedAction { item -> navigateToItem(navigator, item) },
            navigateBack = dropUnlessResumed { navigator.goBack() },
        )
    }
    entry<FavoritesRoute> {
        FavoritesScreen(
            onItemClick = resumedAction { item -> navigateToItem(navigator, item) },
            navigateBack = dropUnlessResumed { navigator.goBack() },
            onExploreLibraryClick = dropUnlessResumed { navigator.navigate(MediaRoute) },
        )
    }
    entry<MovieRoute> { key ->
        MovieScreen(
            movieId = Uuid.parse(key.movieId),
            navigateBack = dropUnlessResumed { navigator.goBack() },
            navigateHome = dropUnlessResumed { navigator.navigateHome() },
            navigateToPerson =
                resumedAction { personId ->
                    navigator.navigate(PersonRoute(personId = personId.toString()))
                },
            navigateToDownloadPresets =
                dropUnlessResumed { navigator.navigate(DownloadPresetsRoute) },
        )
    }
    entry<ShowRoute> { key ->
        ShowScreen(
            showId = Uuid.parse(key.showId),
            navigateBack = dropUnlessResumed { navigator.goBack() },
            navigateHome = dropUnlessResumed { navigator.navigateHome() },
            navigateToItem =
                resumedAction { item ->
                    navigateToItem(
                        navigator,
                        item,
                    )
                },
            navigateToPerson =
                resumedAction { personId ->
                    navigator.navigate(PersonRoute(personId = personId.toString()))
                },
        )
    }
    entry<SeasonRoute> { key ->
        SeasonScreen(
            seasonId = Uuid.parse(key.seasonId),
            navigateBack = dropUnlessResumed { navigator.goBack() },
            navigateHome = dropUnlessResumed { navigator.navigateHome() },
            navigateToItem =
                resumedAction { item ->
                    navigateToItem(
                        navigator,
                        item,
                    )
                },
            navigateToSeries =
                resumedAction { seriesId ->
                    navigator.navigateOrReuse(ShowRoute(showId = seriesId.toString()))
                },
            navigateToDownloadPresets =
                dropUnlessResumed { navigator.navigate(DownloadPresetsRoute) },
        )
    }
    entry<EpisodeRoute> { key ->
        EpisodeScreen(
            episodeId = Uuid.parse(key.episodeId),
            navigateBack = dropUnlessResumed { navigator.goBack() },
            navigateHome = dropUnlessResumed { navigator.navigateHome() },
            navigateToPerson =
                resumedAction { personId ->
                    navigator.navigate(PersonRoute(personId = personId.toString()))
                },
            navigateToSeason =
                resumedAction { seasonId ->
                    navigator.navigateOrReuse(SeasonRoute(seasonId = seasonId.toString()))
                },
            navigateToDownloadPresets =
                dropUnlessResumed { navigator.navigate(DownloadPresetsRoute) },
        )
    }
    entry<PersonRoute> { key ->
        PersonScreen(
            personId = Uuid.parse(key.personId),
            navigateBack = dropUnlessResumed { navigator.goBack() },
            navigateHome = dropUnlessResumed { navigator.navigateHome() },
            navigateToItem =
                resumedAction { item ->
                    navigateToItem(
                        navigator,
                        item,
                    )
                },
        )
    }
    entry<SettingsRoute> { key ->
        val isSettingsRoot =
            key.indexes.size == 1 &&
                (key.indexes.first() == CoreR.string.title_settings ||
                    key.indexes.first() == SettingsR.string.title_settings)
        if (isSettingsRoot) {
            SettingsAdaptiveScreen(
                navigateToAddServer = dropUnlessResumed { navigator.navigate(AddServerRoute) },
                navigateToLogin =
                    resumedAction { username ->
                        navigator.navigate(LoginRoute(username = username))
                    },
                navigateToHome = dropUnlessResumed { navigator.navigateHome() },
                navigateBack = dropUnlessResumed { navigator.goBack() },
                onOpenProfilePicker = {
                    onRequestProfilePicker()
                    navigator.navigateHome()
                },
            )
        } else {
            SettingsScreen(
                indexes = key.indexes,
                navigateToSettings =
                    resumedAction { indexes ->
                        navigator.navigate(SettingsRoute(indexes = indexes))
                    },
                navigateToSettingsFileEdit =
                    resumedAction { filePath ->
                        navigator.navigate(SettingsFileEditRoute(filePath = filePath))
                    },
                navigateToServers = dropUnlessResumed { navigator.navigate(SettingsServersRoute) },
                navigateToUsers = dropUnlessResumed { navigator.navigate(SettingsUsersRoute()) },
                navigateToAbout = dropUnlessResumed { navigator.navigate(AboutRoute) },
                navigateToDevice = dropUnlessResumed { navigator.navigate(DeviceRoute) },
                navigateToDownloadPresets =
                    dropUnlessResumed { navigator.navigate(DownloadPresetsRoute) },
                navigateBack = dropUnlessResumed { navigator.goBack() },
            )
        }
    }
    entry<SettingsServersRoute> {
        SettingsServersScreen(
            navigateToServerNetwork =
                resumedAction { serverId ->
                    navigator.navigate(SettingsServerNetworkRoute(serverId))
                },
            navigateToServerUsers =
                resumedAction { serverId -> navigator.navigate(SettingsUsersRoute(serverId)) },
            onAddServerClick = dropUnlessResumed { navigator.navigate(AddServerRoute) },
            onServerActivated = dropUnlessResumed { navigator.navigateHome() },
            onOpenProfilePicker = {
                onRequestProfilePicker()
                navigator.navigateHome()
            },
            navigateBack = dropUnlessResumed { navigator.goBack() },
        )
    }
    entry<SettingsServerNetworkRoute> { key ->
        SettingsServerNetworkScreen(
            serverId = key.serverId,
            navigateBack = dropUnlessResumed { navigator.goBack() },
        )
    }
    entry<SettingsUsersRoute> { key ->
        SettingsUsersScreen(
            serverId = key.serverId,
            onAddUserClick = dropUnlessResumed { navigator.navigate(LoginRoute()) },
            onPublicUserClick =
                resumedAction { username -> navigator.navigate(LoginRoute(username = username)) },
            onManageUserClick =
                resumedAction { userId ->
                    navigator.navigate(AccountManagementRoute(userId = userId.toString()))
                },
            navigateBack = dropUnlessResumed { navigator.goBack() },
        )
    }
    entry<AccountManagementRoute> { key ->
        AccountManagementScreen(
            userId = Uuid.parse(key.userId),
            navigateBack = dropUnlessResumed { navigator.goBack() },
        )
    }
    entry<SettingsFileEditRoute> { key ->
        SettingsFileEditScreen(
            filePath = key.filePath,
            navigateBack = dropUnlessResumed { navigator.goBack() },
        )
    }
    entry<AboutRoute> { AboutScreen(navigateBack = dropUnlessResumed { navigator.goBack() }) }
    entry<DeviceRoute> { DeviceScreen(navigateBack = dropUnlessResumed { navigator.goBack() }) }
    entry<SmartDownloadsRoute> {
        SmartDownloadsScreen(
            navigateBack = dropUnlessResumed { navigator.goBack() },
            onNavigateToPresets = dropUnlessResumed { navigator.navigate(DownloadPresetsRoute) },
        )
    }
    entry<DownloadPresetsRoute> {
        DownloadPresetsScreen(navigateBack = dropUnlessResumed { navigator.goBack() })
    }
}

private fun navigateToItem(navigator: Navigator, item: FindroidItem) {
    when (item) {
        is FindroidBoxSet ->
            navigator.navigate(
                CollectionRoute(collectionId = item.id.toString(), collectionName = item.name),
            )

        is FindroidMovie -> navigator.navigate(MovieRoute(movieId = item.id.toString()))
        is FindroidShow -> navigator.navigate(ShowRoute(showId = item.id.toString()))
        is FindroidSeason -> navigator.navigate(SeasonRoute(seasonId = item.id.toString()))
        is FindroidEpisode -> navigator.navigate(EpisodeRoute(episodeId = item.id.toString()))
        is FindroidCollection ->
            navigator.navigate(
                LibraryRoute(
                    libraryId = item.id.toString(),
                    libraryName = item.name,
                    libraryType = item.type,
                ),
            )

        is FindroidFolder ->
            navigator.navigate(
                LibraryRoute(
                    libraryId = item.id.toString(),
                    libraryName = item.name,
                    libraryType = CollectionType.Folders,
                ),
            )

        else -> Unit
    }
}

private fun isExcludedFromNavigation(route: NavKey?): Boolean =
    when (route) {
        // Settings screens
        is SettingsRoute,
        is SettingsFileEditRoute,
        is SettingsServersRoute,
        is SettingsServerNetworkRoute,
        is SettingsUsersRoute,
        is AccountManagementRoute,
        is AboutRoute,
        is DeviceRoute,
        is SmartDownloadsRoute,
        is DownloadPresetsRoute,
        // Initial setup and server access screens
        is WelcomeRoute,
        is PermissionRoute,
        is ServersRoute,
        is AddServerRoute,
        is ServerAddressesRoute,
        is UsersRoute,
        is ProfilePickerRoute,
        is LoginRoute -> true

        else -> false
    }

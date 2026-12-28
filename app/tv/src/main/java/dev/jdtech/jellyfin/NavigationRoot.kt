package dev.jdtech.jellyfin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.toDomain
import dev.jdtech.jellyfin.navigation.navigateOrReuse
import dev.jdtech.jellyfin.navigation.resumedAction
import dev.jdtech.jellyfin.player.core.presentation.remote.RemoteControlViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.SyncPlayViewModel
import dev.jdtech.jellyfin.player.core.remote.RemoteNavigationEvent
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayNavigationEvent
import dev.jdtech.jellyfin.presentation.account.TvAccountUnlockOverlay
import dev.jdtech.jellyfin.presentation.components.AppScreensaver
import dev.jdtech.jellyfin.presentation.components.KeepScreenOn
import dev.jdtech.jellyfin.presentation.film.LibraryScreen
import dev.jdtech.jellyfin.presentation.film.MovieScreen
import dev.jdtech.jellyfin.presentation.film.SeasonScreen
import dev.jdtech.jellyfin.presentation.film.ShowScreen
import dev.jdtech.jellyfin.presentation.main.MainScreen
import dev.jdtech.jellyfin.presentation.player.PlayerScreen
import dev.jdtech.jellyfin.presentation.settings.SettingsScreen
import dev.jdtech.jellyfin.presentation.settings.SettingsSubScreen
import dev.jdtech.jellyfin.presentation.settings.TvAccountSecurityScreen
import dev.jdtech.jellyfin.presentation.setup.addserver.AddServerScreen
import dev.jdtech.jellyfin.presentation.setup.login.LoginScreen
import dev.jdtech.jellyfin.presentation.setup.login.QuickConnectScreen
import dev.jdtech.jellyfin.presentation.setup.permission.PermissionScreen
import dev.jdtech.jellyfin.presentation.setup.servers.ServersScreen
import dev.jdtech.jellyfin.presentation.setup.users.UsersScreen
import dev.jdtech.jellyfin.presentation.setup.welcome.WelcomeScreen
import dev.jdtech.jellyfin.setup.presentation.permission.PermissionViewModel
import dev.jdtech.jellyfin.viewmodels.ScreensaverViewModel
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun NavigationRoot(
    hasServers: Boolean,
    hasCurrentServer: Boolean,
    hasCurrentUser: Boolean,
    showProfilePicker: Boolean = false,
    lockedActiveUser: User? = null,
    canSwitchProfileFromLock: Boolean = false,
    onActiveUserUnlocked: (Uuid) -> Unit = {},
    onDismissProfilePicker: () -> Unit = {},
    onRequestProfilePicker: () -> Unit = {},
) {
    val setupComplete = hasServers && hasCurrentServer && hasCurrentUser

    val setupStartRoute: NavKey =
        when {
            hasServers && hasCurrentServer -> UsersRoute()
            hasServers -> ServersRoute
            else -> WelcomeRoute
        }

    val initialRoute: NavKey =
        when {
            setupComplete && showProfilePicker -> UsersRoute(isStartupPicker = true)
            setupComplete -> MainRoute
            else -> setupStartRoute
        }

    val backStack = rememberNavBackStack(initialRoute)

    // The entry decorators hold the per-entry SavedState and ViewModel stores. They must be
    // hoisted here so the retained state survives the setup/main switch.
    val saveableStateHolderDecorator = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
    val viewModelStoreDecorator = rememberViewModelStoreNavEntryDecorator<NavKey>()
    val entryDecorators =
        remember(saveableStateHolderDecorator, viewModelStoreDecorator) {
            listOf(saveableStateHolderDecorator, viewModelStoreDecorator)
        }

    // Live setup condition: reset the stack when the app enters or leaves the setup flow. The
    // reset happens during composition (rather than in a LaunchedEffect, which only runs after
    // the first frame has been composed) so the first frame of the new mode already shows the
    // right screen.
    val appliedSetupMode = remember { AppliedSetupMode(setupComplete) }
    if (appliedSetupMode.setupComplete != setupComplete) {
        backStack.clear()
        backStack.add(
            if (setupComplete && !showProfilePicker) {
                MainRoute
            } else if (setupComplete) {
                UsersRoute(isStartupPicker = true)
            } else {
                setupStartRoute
            },
        )
        appliedSetupMode.setupComplete = setupComplete
    }

    val currentRoute = backStack.lastOrNull()
    val isPlayerScreen = currentRoute is PlayerRoute

    val screensaverViewModel: ScreensaverViewModel = koinViewModel()
    val screensaverSlides by screensaverViewModel.slides.collectAsStateWithLifecycle()
    val isScreensaverEnabled by
        screensaverViewModel.isScreensaverEnabled.collectAsStateWithLifecycle(initialValue = true)

    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isScreensaverVisible by remember { mutableStateOf(false) }
    var isDismissingScreensaver by remember { mutableStateOf(false) }

    LaunchedEffect(setupComplete, isScreensaverEnabled) {
        if (setupComplete && isScreensaverEnabled) {
            screensaverViewModel.loadSlides()
        }
    }

    LaunchedEffect(
        lastInteractionTime,
        isPlayerScreen,
        isScreensaverVisible,
        isScreensaverEnabled,
        screensaverSlides.isNotEmpty(),
    ) {
        if (
            isScreensaverEnabled &&
                !isPlayerScreen &&
                !isScreensaverVisible &&
                screensaverSlides.isNotEmpty()
        ) {
            delay(60_000L)
            isScreensaverVisible = true
        } else if (!isScreensaverEnabled) {
            isScreensaverVisible = false
        }
    }

    val isOverlayLocked = setupComplete && !showProfilePicker && lockedActiveUser != null

    if (isScreensaverEnabled && isScreensaverVisible && !isPlayerScreen && !isOverlayLocked) {
        KeepScreenOn()
    }

    val navigate: (NavKey) -> Unit = backStack::add
    val navigateToMain: () -> Unit = {
        backStack.clear()
        backStack.add(MainRoute)
    }
    val navigateOrReuse: (NavKey) -> Unit = backStack::navigateOrReuse
    val onBack: () -> Unit = {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    val permissionViewModel: PermissionViewModel = koinViewModel()
    val permissionState by permissionViewModel.state.collectAsStateWithLifecycle()
    val permissionApplicable = permissionState.currentRequest != null

    val lifecycleOwner = LocalLifecycleOwner.current
    val syncPlayViewModel: SyncPlayViewModel = koinViewModel()
    val remoteControlViewModel: RemoteControlViewModel = koinViewModel()
    LaunchedEffect(syncPlayViewModel, setupComplete, lifecycleOwner) {
        if (!setupComplete) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            syncPlayViewModel.navigationEvents.collect { event ->
                when (event) {
                    is SyncPlayNavigationEvent.LaunchPlayer -> {
                        isScreensaverVisible = false
                        val existing = backStack.lastOrNull()
                        if (existing !is PlayerRoute) {
                            navigate(
                                PlayerRoute(itemId = event.itemId.toString(), itemKind = ""),
                            )
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(remoteControlViewModel, setupComplete, lifecycleOwner) {
        if (!setupComplete) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            remoteControlViewModel.navigationEvents.collect { event ->
                when (event) {
                    is RemoteNavigationEvent.LaunchPlayer -> {
                        lastInteractionTime = System.currentTimeMillis()
                        isScreensaverVisible = false
                        if (backStack.lastOrNull() !is PlayerRoute) {
                            navigate(
                                PlayerRoute(
                                    itemId = event.itemId.toString(),
                                    itemKind = "",
                                    startPositionMs = event.startPositionMs,
                                    mediaSourceId = event.mediaSourceId,
                                    audioStreamIndex = event.audioStreamIndex,
                                    subtitleStreamIndex = event.subtitleStreamIndex,
                                ),
                            )
                        }
                    }
                    is RemoteNavigationEvent.TvNavigation -> {
                        when (event.command.toDomain()) {
                            FindroidRemoteCommand.GO_HOME -> {
                                lastInteractionTime = System.currentTimeMillis()
                                isScreensaverVisible = false
                                navigateToMain()
                            }
                            FindroidRemoteCommand.GO_TO_SETTINGS -> {
                                lastInteractionTime = System.currentTimeMillis()
                                isScreensaverVisible = false
                                navigateOrReuse(SettingsRoute)
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier =
            Modifier.fillMaxSize().onPreviewKeyEvent { keyEvent ->
                lastInteractionTime = System.currentTimeMillis()
                if (isScreensaverVisible) {
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        isScreensaverVisible = false
                        isDismissingScreensaver = true
                    }
                    return@onPreviewKeyEvent true
                }
                if (isDismissingScreensaver) {
                    if (keyEvent.type == KeyEventType.KeyUp) {
                        isDismissingScreensaver = false
                    }
                    return@onPreviewKeyEvent true
                }
                false
            },
    ) {
        if (isOverlayLocked) {
            TvAccountUnlockOverlay(
                user = lockedActiveUser,
                isDismissible = false,
                onUnlocked = { unlockedId -> onActiveUserUnlocked(unlockedId) },
                onAccountRemoved = {},
                onSwitchProfile =
                    if (canSwitchProfileFromLock) {
                        {
                            onRequestProfilePicker()
                            navigate(UsersRoute(isStartupPicker = true))
                        }
                    } else null,
            )
        } else {
            NavDisplay(
                backStack = backStack,
                onBack = onBack,
                entryDecorators = entryDecorators,
                entryProvider =
                    entryProvider {
                        tvEntries(
                            inMainMode = setupComplete,
                            navigate = navigate,
                            navigateToMain = navigateToMain,
                            navigateOrReuse = navigateOrReuse,
                            onDismissProfilePicker = onDismissProfilePicker,
                            onBack = onBack,
                            permissionViewModel = permissionViewModel,
                            permissionApplicable = permissionApplicable,
                            syncPlayViewModel = syncPlayViewModel,
                        )
                    },
            )
        }

        AnimatedVisibility(
            visible =
                isScreensaverEnabled && isScreensaverVisible && !isPlayerScreen && !isOverlayLocked,
            enter = fadeIn(animationSpec = tween(600)),
            exit = fadeOut(animationSpec = tween(300)),
            modifier = Modifier.fillMaxSize().zIndex(999f),
        ) {
            AppScreensaver(
                slides = screensaverSlides,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Remembers the setup mode that the back stack was last reconciled for. Deliberately not observable
 * state: it is written during composition, which must not schedule recompositions.
 */
private class AppliedSetupMode(var setupComplete: Boolean)

private fun EntryProviderScope<NavKey>.tvEntries(
    inMainMode: Boolean,
    navigate: (NavKey) -> Unit,
    navigateToMain: () -> Unit,
    navigateOrReuse: (NavKey) -> Unit,
    onDismissProfilePicker: () -> Unit,
    onBack: () -> Unit,
    permissionViewModel: PermissionViewModel,
    permissionApplicable: Boolean,
    syncPlayViewModel: SyncPlayViewModel,
) {
    entry<WelcomeRoute> {
        WelcomeScreen(
            onContinueClick =
                dropUnlessResumed {
                    navigate(if (permissionApplicable) PermissionRoute else ServersRoute)
                },
        )
    }
    entry<PermissionRoute> {
        PermissionScreen(
            viewModel = permissionViewModel,
            onDecided =
                dropUnlessResumed {
                    // Pop the permission entry so back from Servers returns to Welcome.
                    onBack()
                    navigate(ServersRoute)
                },
        )
    }
    entry<ServersRoute> {
        ServersScreen(
            navigateToUsers = { navigateOrReuse(UsersRoute(isStartupPicker = inMainMode)) },
            navigateToMain = {
                onDismissProfilePicker()
                navigateToMain()
            },
            onAddClick = dropUnlessResumed { navigate(AddServerRoute) },
        )
    }
    entry<AddServerRoute> {
        AddServerScreen(
            onSuccess = dropUnlessResumed { navigateOrReuse(UsersRoute(isStartupPicker = false)) },
        )
    }
    entry<UsersRoute> { key ->
        UsersScreen(
            isStartupPicker = key.isStartupPicker,
            navigateToHome =
                dropUnlessResumed {
                    onDismissProfilePicker()
                    if (inMainMode) {
                        navigateToMain()
                    }
                },
            onChangeServerClick = dropUnlessResumed { navigateOrReuse(ServersRoute) },
            onAddClick = dropUnlessResumed { navigate(QuickConnectRoute()) },
            onPublicUserClick =
                resumedAction { username -> navigate(QuickConnectRoute(username = username)) },
        )
    }
    entry<QuickConnectRoute> { key ->
        QuickConnectScreen(
            onSuccess =
                dropUnlessResumed {
                    onDismissProfilePicker()
                    if (inMainMode) {
                        navigateToMain()
                    }
                },
            onManualLoginClick =
                dropUnlessResumed { navigate(LoginRoute(username = key.username)) },
        )
    }
    entry<LoginRoute> { key ->
        LoginScreen(
            onSuccess =
                dropUnlessResumed {
                    onDismissProfilePicker()
                    if (inMainMode) {
                        navigateToMain()
                    }
                },
            onChangeServerClick = dropUnlessResumed { navigateOrReuse(ServersRoute) },
            prefilledUsername = key.username,
        )
    }
    entry<MainRoute> {
        MainScreen(
            navigateToSettings = dropUnlessResumed { navigate(SettingsRoute) },
            navigateToLibrary =
                resumedAction { libraryId, libraryName, libraryType ->
                    navigate(
                        LibraryRoute(
                            libraryId = libraryId.toString(),
                            libraryName = libraryName,
                            libraryType = libraryType,
                        ),
                    )
                },
            navigateToMovie = resumedAction { itemId -> navigate(MovieRoute(itemId.toString())) },
            navigateToShow = resumedAction { itemId -> navigate(ShowRoute(itemId.toString())) },
            navigateToPlayer =
                resumedAction { itemId, itemKind ->
                    if (
                        syncPlayViewModel.state.value.isActive &&
                            (itemKind == FindroidItemKind.MOVIE ||
                                itemKind == FindroidItemKind.EPISODE)
                    ) {
                        syncPlayViewModel.startPlayback(itemId = itemId)
                    }
                    navigate(
                        PlayerRoute(itemId = itemId.toString(), itemKind = itemKind.serialName),
                    )
                },
        )
    }
    entry<LibraryRoute> { key ->
        LibraryScreen(
            libraryId = Uuid.parse(key.libraryId),
            libraryName = key.libraryName,
            libraryType = key.libraryType,
            navigateToLibrary =
                resumedAction { libraryId, libraryName, libraryType ->
                    navigate(
                        LibraryRoute(
                            libraryId = libraryId.toString(),
                            libraryName = libraryName,
                            libraryType = libraryType,
                        ),
                    )
                },
            navigateToMovie = resumedAction { itemId -> navigate(MovieRoute(itemId.toString())) },
            navigateToShow = resumedAction { itemId -> navigate(ShowRoute(itemId.toString())) },
        )
    }
    entry<MovieRoute> { key ->
        MovieScreen(
            movieId = Uuid.parse(key.itemId),
            navigateToPlayer =
                resumedAction { itemId ->
                    if (syncPlayViewModel.state.value.isActive) {
                        syncPlayViewModel.startPlayback(itemId = itemId)
                    }
                    navigate(
                        PlayerRoute(
                            itemId = itemId.toString(),
                            itemKind = FindroidItemKind.MOVIE.serialName,
                        ),
                    )
                },
        )
    }
    entry<ShowRoute> { key ->
        ShowScreen(
            showId = Uuid.parse(key.itemId),
            navigateToItem =
                resumedAction { item ->
                    when (item) {
                        is FindroidSeason -> navigate(SeasonRoute(seasonId = item.id.toString()))
                        else -> Unit
                    }
                },
            navigateToPlayer =
                resumedAction { itemId ->
                    navigate(
                        PlayerRoute(
                            itemId = itemId.toString(),
                            itemKind = FindroidItemKind.SERIES.serialName,
                        ),
                    )
                },
        )
    }
    entry<SeasonRoute> { key ->
        SeasonScreen(
            seasonId = Uuid.parse(key.seasonId),
            navigateToPlayer =
                resumedAction { itemId ->
                    if (syncPlayViewModel.state.value.isActive) {
                        syncPlayViewModel.startPlayback(itemId = itemId)
                    }
                    navigate(
                        PlayerRoute(
                            itemId = itemId.toString(),
                            itemKind = FindroidItemKind.EPISODE.serialName,
                        ),
                    )
                },
        )
    }
    entry<PlayerRoute> { key ->
        PlayerScreen(
            itemId = Uuid.parse(key.itemId),
            itemKind = key.itemKind,
            startFromBeginning = key.startPositionMs == 0L,
            initialPositionOverrideMs = key.startPositionMs,
            initialMediaSourceId = key.mediaSourceId,
            initialAudioStreamIndex = key.audioStreamIndex,
            initialSubtitleStreamIndex = key.subtitleStreamIndex,
            onNavigateToShow =
                resumedAction { showId -> navigate(ShowRoute(itemId = showId.toString())) },
            onBack = dropUnlessResumed { onBack() },
        )
    }
    entry<SettingsRoute> {
        SettingsScreen(
            navigateToUsers = dropUnlessResumed { navigate(UsersRoute(isStartupPicker = false)) },
            navigateToServers = dropUnlessResumed { navigate(ServersRoute) },
            navigateToAccountSecurity = dropUnlessResumed { navigate(TvAccountSecurityRoute) },
            navigateToSubSettings =
                resumedAction { indexes -> navigate(SettingsSubRoute(indexes = indexes)) },
        )
    }
    entry<SettingsSubRoute> { key ->
        SettingsSubScreen(
            indexes = key.indexes,
            navigateToUsers = dropUnlessResumed { navigate(UsersRoute(isStartupPicker = false)) },
            navigateToServers = dropUnlessResumed { navigate(ServersRoute) },
            navigateToAccountSecurity = dropUnlessResumed { navigate(TvAccountSecurityRoute) },
            navigateToSubSettings =
                resumedAction { indexes -> navigate(SettingsSubRoute(indexes = indexes)) },
        )
    }
    entry<TvAccountSecurityRoute> {
        TvAccountSecurityScreen(
            onAccountRemoved = dropUnlessResumed { onBack() },
        )
    }
}

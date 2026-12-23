package dev.jdtech.jellyfin.presentation.film

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.LocalCastPlayerHeight
import dev.jdtech.jellyfin.PlayerActivity
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.drawHomeAmbientGlow
import dev.jdtech.jellyfin.core.presentation.dummy.dummyHomeSection
import dev.jdtech.jellyfin.core.presentation.dummy.dummyHomeSuggestions
import dev.jdtech.jellyfin.core.presentation.dummy.dummyHomeView
import dev.jdtech.jellyfin.core.presentation.dummy.dummyServer
import dev.jdtech.jellyfin.film.presentation.home.HomeAction
import dev.jdtech.jellyfin.film.presentation.home.HomeState
import dev.jdtech.jellyfin.film.presentation.home.HomeViewModel
import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.player.cast.models.CastConnectionState
import dev.jdtech.jellyfin.player.cast.presentation.CastSessionViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.SyncPlayViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorDisconnected
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorPlaying
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorReconnecting
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.presentation.components.ErrorDialog
import dev.jdtech.jellyfin.presentation.components.LocalAppChromeState
import dev.jdtech.jellyfin.presentation.film.components.HomeCarousel
import dev.jdtech.jellyfin.presentation.film.components.HomeHeader
import dev.jdtech.jellyfin.presentation.film.components.HomeSection
import dev.jdtech.jellyfin.presentation.film.components.HomeView
import dev.jdtech.jellyfin.presentation.film.components.OfflinePlaceholder
import dev.jdtech.jellyfin.presentation.film.components.ServerSelectionBottomSheet
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding
import dev.jdtech.jellyfin.utils.toHeroCardColors
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeScreen(
    onLibraryClick: (library: FindroidCollection) -> Unit,
    onUserClick: () -> Unit,
    onManageServers: () -> Unit,
    onItemClick: (item: FindroidItem) -> Unit,
    onSyncPlayClick: () -> Unit = {},
    onOpenProfilePicker: () -> Unit = {},
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val syncPlayViewModel: SyncPlayViewModel? =
        if (LocalInspectionMode.current) {
            null
        } else {
            (context as? ViewModelStoreOwner)?.let { koinViewModel(viewModelStoreOwner = it) }
        }
    val appChromeState = LocalAppChromeState.current
    val syncPlayState =
        if (appChromeState == null) {
            syncPlayViewModel?.state?.collectAsStateWithLifecycle()?.value ?: SyncPlayState()
        } else {
            SyncPlayState()
        }
    val castSessionViewModel: CastSessionViewModel? =
        if (LocalInspectionMode.current) {
            null
        } else {
            koinViewModel()
        }
    val castConnectionState =
        castSessionViewModel?.connectionState?.collectAsStateWithLifecycle()?.value
            ?: CastConnectionState.DISCONNECTED

    LaunchedEffect(true) { viewModel.loadData() }

    HomeScreenLayout(
        state = state,
        syncPlayState = syncPlayState,
        onSyncPlayClick = onSyncPlayClick,
        onOpenProfilePicker = onOpenProfilePicker,
        onAction = { action ->
            when (action) {
                is HomeAction.OnItemClick -> onItemClick(action.item)
                is HomeAction.OnPlayClick -> {
                    val item = action.item
                    val itemKind =
                        when (item) {
                            is FindroidShow -> FindroidItemKind.SERIES.serialName
                            is FindroidEpisode -> FindroidItemKind.EPISODE.serialName
                            else -> FindroidItemKind.MOVIE.serialName
                        }
                    if (castConnectionState == CastConnectionState.CONNECTED) {
                        castSessionViewModel?.playItem(item.id, itemKind, false)
                    } else {
                        if (item !is FindroidShow) {
                            syncPlayViewModel?.startPlaybackFromTicks(
                                itemId = item.id,
                                playbackPositionTicks = item.playbackPositionTicks,
                                startFromBeginning = false,
                            )
                        }
                        val intent = Intent(context, PlayerActivity::class.java)
                        intent.putExtra("itemId", item.id.toString())
                        intent.putExtra("itemKind", itemKind)
                        intent.putExtra("startFromBeginning", false)
                        context.startActivity(intent)
                    }
                }
                is HomeAction.OnLibraryClick -> onLibraryClick(action.library)
                is HomeAction.OnUserClick -> onUserClick()
                is HomeAction.OnManageServers -> onManageServers()
                else -> Unit
            }
            viewModel.onAction(action)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreenLayout(
    state: HomeState,
    onAction: (HomeAction) -> Unit,
    syncPlayState: SyncPlayState = SyncPlayState(),
    onSyncPlayClick: () -> Unit = {},
    onOpenProfilePicker: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val safePadding = rememberSafePadding(handleStartInsets = false, handleBottomInsets = false)
    val castPadding = LocalCastPlayerHeight.current

    val paddingStart = safePadding.start + MaterialTheme.spacings.default
    val paddingTop = safePadding.top + MaterialTheme.spacings.small
    val paddingEnd = safePadding.end + MaterialTheme.spacings.default
    val paddingBottom = safePadding.bottom + castPadding

    val itemsPadding = PaddingValues(start = paddingStart, end = paddingEnd)

    val contentPaddingTop = safePadding.top + 88.dp

    var showErrorDialog by rememberSaveable { mutableStateOf(false) }
    val showServerSelectionSheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    var showServerSelectionBottomSheet by remember { mutableStateOf(false) }

    val pullToRefreshState = rememberPullToRefreshState()
    val lazyListState = rememberLazyListState()
    val hapticFeedback = LocalHapticFeedback.current

    var suppressPullIndicator by remember { mutableStateOf(false) }
    var thresholdHapticTriggered by remember { mutableStateOf(false) }

    LaunchedEffect(pullToRefreshState.distanceFraction, state.isLoading, suppressPullIndicator) {
        val fraction = pullToRefreshState.distanceFraction
        if (suppressPullIndicator && !state.isLoading && fraction <= 0.01f) {
            suppressPullIndicator = false
        }
        if (
            !state.isLoading &&
                !suppressPullIndicator &&
                fraction >= 1f &&
                !thresholdHapticTriggered
        ) {
            thresholdHapticTriggered = true
            hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        } else if (fraction < 0.85f) {
            thresholdHapticTriggered = false
        }
    }

    val headerPullProgress =
        if (suppressPullIndicator || state.isLoading) 0f else pullToRefreshState.distanceFraction

    val fallbackGlowColor =
        remember(state.suggestionsSection) {
            val firstItem = state.suggestionsSection?.items?.firstOrNull()
            val hash =
                (firstItem?.images?.backdrop
                        ?: firstItem?.images?.showBackdrop
                        ?: firstItem?.images?.primary
                        ?: firstItem?.images?.showPrimary)
                    ?.blurHash
            if (state.suggestionsSection != null) hash.toHeroCardColors().glowColor
            else Color.Transparent
        }
    var liveGlowColorProvider by
        remember(state.suggestionsSection == null) {
            mutableStateOf<(() -> Color)?>(null)
        }
    val effectiveColorProvider: () -> Color =
        remember(liveGlowColorProvider, fallbackGlowColor) {
            liveGlowColorProvider ?: { fallbackGlowColor }
        }

    val density = LocalDensity.current
    val topAnchorPx = with(density) { (contentPaddingTop + 200.dp).toPx() }
    val scrollFadeDistPx = with(density) { 420.dp.toPx() }
    val scrollOffsetProvider: () -> Float =
        remember(lazyListState, scrollFadeDistPx) {
            {
                if (lazyListState.firstVisibleItemIndex > 0) {
                    scrollFadeDistPx
                } else {
                    lazyListState.firstVisibleItemScrollOffset.toFloat()
                }
            }
        }

    val appChromeState = LocalAppChromeState.current
    if (appChromeState != null) {
        SideEffect {
            appChromeState.homeAmbientColorProvider = effectiveColorProvider
            appChromeState.homeScrollOffsetProvider = scrollOffsetProvider
            appChromeState.homeAmbientTopAnchorPx = topAnchorPx
            appChromeState.homePullProgress = headerPullProgress
        }
        DisposableEffect(appChromeState) {
            onDispose {
                appChromeState.homePullProgress = 0f
                appChromeState.homeScrollOffsetProvider = { 0f }
            }
        }
    }

    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val headerScrimFadeDistPx = with(density) { 96.dp.toPx() }
    val headerScrimColor = MaterialTheme.colorScheme.surface

    Box(
        modifier =
            Modifier.fillMaxSize()
                .then(
                    if (appChromeState == null && state.suggestionsSection != null) {
                        Modifier.drawBehind {
                            drawHomeAmbientGlow(
                                ambientColor = effectiveColorProvider(),
                                scrollOffsetPx = scrollOffsetProvider(),
                                topAnchorPx = topAnchorPx,
                                isDarkTheme = isDarkTheme,
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .semantics { isTraversalGroup = true },
    ) {
        PullToRefreshBox(
            isRefreshing = state.isLoading,
            state = pullToRefreshState,
            onRefresh = {
                suppressPullIndicator = true
                onAction(HomeAction.Refresh)
            },
            indicator = {},
        ) {
            val isOfflineEmpty =
                state.isOffline &&
                    !state.isLoading &&
                    state.resumeSection == null &&
                    state.nextUpSection == null &&
                    state.offlineDownloadsSection == null &&
                    state.views.isEmpty()

            if (isOfflineEmpty) {
                OfflinePlaceholder(
                    title = stringResource(CoreR.string.offline_title),
                    subtitle = stringResource(CoreR.string.offline_home_empty_subtitle),
                    buttonText = stringResource(CoreR.string.try_again),
                    isChecking = state.isCheckingConnection,
                    onRetryClick = { onAction(HomeAction.OnOfflineClick) },
                    modifier = Modifier.padding(top = contentPaddingTop, bottom = paddingBottom),
                )
            } else {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxSize().semantics { traversalIndex = 1f },
                    contentPadding = PaddingValues(top = contentPaddingTop, bottom = paddingBottom),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
                ) {
                    state.suggestionsSection?.let { section ->
                        item(key = section.id) {
                            HomeCarousel(
                                items = section.items,
                                itemsPadding = itemsPadding,
                                onAction = onAction,
                                showLogos = state.showLogos,
                                onAmbientColorProviderChanged = { provider ->
                                    liveGlowColorProvider = provider
                                },
                            )
                        }
                    }
                    state.resumeSection?.let { section ->
                        item(key = section.id) {
                            HomeSection(
                                section = section.homeSection,
                                itemsPadding = itemsPadding,
                                onAction = onAction,
                                modifier = Modifier.animateItem(),
                                hideEpisodeSpoilers = state.hideEpisodeSpoilers,
                            )
                        }
                    }
                    state.nextUpSection?.let { section ->
                        item(key = section.id) {
                            HomeSection(
                                section = section.homeSection,
                                itemsPadding = itemsPadding,
                                onAction = onAction,
                                modifier = Modifier.animateItem(),
                                hideEpisodeSpoilers = state.hideEpisodeSpoilers,
                            )
                        }
                    }
                    state.offlineDownloadsSection?.let { section ->
                        item(key = section.id) {
                            HomeSection(
                                section = section.homeSection,
                                itemsPadding = itemsPadding,
                                onAction = onAction,
                                modifier = Modifier.animateItem(),
                                hideEpisodeSpoilers = state.hideEpisodeSpoilers,
                            )
                        }
                    }
                    items(state.views.distinctBy { it.id }, key = { it.id }) { view ->
                        HomeView(
                            view = view,
                            itemsPadding = itemsPadding,
                            onAction = onAction,
                            modifier = Modifier.animateItem(),
                            hideEpisodeSpoilers = state.hideEpisodeSpoilers,
                        )
                    }
                }
            }
        }

        if (appChromeState == null) {
            if (state.error != null && showErrorDialog) {
                ErrorDialog(
                    exception = state.error!!,
                    onDismissRequest = { showErrorDialog = false },
                )
            }

            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .drawBehind {
                            val scrimAlpha =
                                (scrollOffsetProvider() / headerScrimFadeDistPx).coerceIn(0f, 1f)
                            if (scrimAlpha > 0.001f) {
                                drawRect(
                                    brush =
                                        Brush.verticalGradient(
                                            colors =
                                                listOf(
                                                    headerScrimColor.copy(alpha = scrimAlpha),
                                                    Color.Transparent,
                                                ),
                                        ),
                                )
                            }
                        }
                        .padding(start = paddingStart, top = paddingTop, end = paddingEnd)
                        .padding(bottom = MaterialTheme.spacings.small),
            ) {
                HomeHeader(
                    serverName = state.server?.name ?: "",
                    userName = state.userName,
                    userImageUrl = state.userImageUrl,
                    isLoading = state.isLoading,
                    isError = state.error != null,
                    pullProgress = headerPullProgress,
                    isOffline = state.isOffline,
                    isCheckingConnection = state.isCheckingConnection,
                    onServerClick = { showServerSelectionBottomSheet = true },
                    onErrorClick = { showErrorDialog = true },
                    onRetryClick = { onAction(HomeAction.OnRetryClick) },
                    onOfflineClick = { onAction(HomeAction.OnOfflineClick) },
                    onUserClick = { onAction(HomeAction.OnUserClick) },
                    isSyncPlayActive = syncPlayState.isActive,
                    isSyncPlayPlaying = syncPlayState.isIndicatorPlaying,
                    isSyncPlayReconnecting = syncPlayState.isIndicatorReconnecting,
                    isSyncPlayDisconnected = syncPlayState.isIndicatorDisconnected,
                    onSyncPlayClick = onSyncPlayClick,
                )
            }
        }
    }

    if (appChromeState == null && showServerSelectionBottomSheet) {
        ServerSelectionBottomSheet(
            currentServerId = state.server?.id ?: "",
            onUpdate = { isServerChange ->
                if (!isServerChange) {
                    onAction(HomeAction.OnRetryClick)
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
                onAction(HomeAction.OnManageServers)
                scope.launch { showServerSelectionSheetState.hide() }
            },
            onDismissRequest = { showServerSelectionBottomSheet = false },
            sheetState = showServerSelectionSheetState,
            onOpenProfilePicker = {
                showServerSelectionBottomSheet = false
                onOpenProfilePicker()
            },
        )
    }
}

@PreviewScreenSizes
@Composable
private fun HomeScreenLayoutPreview() {
    FindroidTheme {
        HomeScreenLayout(
            state =
                HomeState(
                    server = dummyServer,
                    suggestionsSection = dummyHomeSuggestions,
                    resumeSection = dummyHomeSection,
                    views = listOf(dummyHomeView),
                    error = Exception("Failed to load data"),
                ),
            onAction = {},
        )
    }
}

@PreviewScreenSizes
@Composable
private fun HomeScreenLayoutOfflineEmptyPreview() {
    FindroidTheme(darkTheme = true) {
        HomeScreenLayout(
            state =
                HomeState(
                    server = dummyServer,
                    isLoading = false,
                    isOffline = true,
                ),
            onAction = {},
        )
    }
}

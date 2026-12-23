package dev.jdtech.jellyfin.presentation.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.drawHomeAmbientGlow
import dev.jdtech.jellyfin.core.presentation.dummy.dummyServer
import dev.jdtech.jellyfin.core.presentation.dummy.dummyUser
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.presentation.syncplay.SyncPlayViewModel
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorDisconnected
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorPlaying
import dev.jdtech.jellyfin.player.core.presentation.syncplay.isIndicatorReconnecting
import dev.jdtech.jellyfin.player.core.presentation.syncplay.resolveDefaultSyncPlayGroupName
import dev.jdtech.jellyfin.player.core.presentation.syncplay.resolveSyncPlayIndicatorDotColor
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import dev.jdtech.jellyfin.presentation.components.ClockText
import dev.jdtech.jellyfin.presentation.components.LoadingIndicator
import dev.jdtech.jellyfin.presentation.components.ProfileButton
import dev.jdtech.jellyfin.presentation.film.HomeScreen
import dev.jdtech.jellyfin.presentation.film.MediaScreen
import dev.jdtech.jellyfin.presentation.player.components.TvSyncPlayDialog
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.viewmodels.MainViewModel
import kotlin.uuid.Uuid
import org.koin.compose.viewmodel.koinViewModel

/**
 * Main TV screen component displaying navigation header tabs and section content.
 *
 * @param navigateToSettings Callback to navigate to settings screen.
 * @param navigateToLibrary Callback to navigate to library view screen.
 * @param navigateToMovie Callback to navigate to movie details screen.
 * @param navigateToShow Callback to navigate to show details screen.
 * @param navigateToPlayer Callback to navigate to media player.
 * @param mainViewModel MainViewModel instance managing main UI state.
 */
@Composable
fun MainScreen(
    navigateToSettings: () -> Unit,
    navigateToLibrary: (libraryId: Uuid, libraryName: String, libraryType: CollectionType) -> Unit,
    navigateToMovie: (itemId: Uuid) -> Unit,
    navigateToShow: (itemId: Uuid) -> Unit,
    navigateToPlayer: (itemId: Uuid, itemKind: FindroidItemKind) -> Unit,
    mainViewModel: MainViewModel? = if (LocalInspectionMode.current) null else koinViewModel(),
) {
    if (LocalInspectionMode.current || mainViewModel == null) {
        MainScreenLayout(
            uiState = MainViewModel.UiState.Normal(server = dummyServer, user = dummyUser),
            navigateToSettings = navigateToSettings,
            navigateToLibrary = navigateToLibrary,
            navigateToMovie = navigateToMovie,
            navigateToShow = navigateToShow,
            navigateToPlayer = navigateToPlayer,
        )
        return
    }

    val delegatedUiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val syncPlayViewModel: SyncPlayViewModel =
        koinViewModel(viewModelStoreOwner = context as ViewModelStoreOwner)
    val syncPlayState by syncPlayViewModel.state.collectAsStateWithLifecycle()
    val syncPlayUsername by syncPlayViewModel.currentUsername.collectAsStateWithLifecycle()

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

    LaunchedEffect(Unit) {
        mainViewModel.loadServerAndUser()
        syncPlayViewModel.refreshAccess()
    }

    val defaultGroupName = resolveDefaultSyncPlayGroupName(syncPlayUsername)

    MainScreenLayout(
        uiState = delegatedUiState,
        syncPlayState = syncPlayState,
        defaultSyncPlayGroupName = defaultGroupName,
        onRefreshSyncPlay = syncPlayViewModel::refreshGroups,
        onCreateSyncPlayGroup = syncPlayViewModel::createGroup,
        onJoinSyncPlayGroup = syncPlayViewModel::joinGroup,
        onLeaveSyncPlayGroup = syncPlayViewModel::leaveGroup,
        onRejoinSyncPlayStream = syncPlayViewModel::rejoinActiveStream,
        onReconnectSyncPlay = syncPlayViewModel::reconnectNow,
        navigateToSettings = navigateToSettings,
        navigateToLibrary = navigateToLibrary,
        navigateToMovie = navigateToMovie,
        navigateToShow = navigateToShow,
        navigateToPlayer = navigateToPlayer,
    )
}

enum class TabDestination(@param:DrawableRes val icon: Int, @param:StringRes val label: Int) {
    Home(CoreR.drawable.ic_home, CoreR.string.title_home),
    Libraries(CoreR.drawable.ic_library, CoreR.string.libraries),
}

@Composable
private fun MainScreenLayout(
    uiState: MainViewModel.UiState,
    navigateToSettings: () -> Unit,
    navigateToLibrary: (libraryId: Uuid, libraryName: String, libraryType: CollectionType) -> Unit,
    navigateToMovie: (itemId: Uuid) -> Unit,
    navigateToShow: (itemId: Uuid) -> Unit,
    navigateToPlayer: (itemId: Uuid, itemKind: FindroidItemKind) -> Unit,
    syncPlayState: SyncPlayState = SyncPlayState(),
    defaultSyncPlayGroupName: String = "",
    onRefreshSyncPlay: () -> Unit = {},
    onCreateSyncPlayGroup: (String) -> Unit = {},
    onJoinSyncPlayGroup: (Uuid) -> Unit = {},
    onLeaveSyncPlayGroup: () -> Unit = {},
    onRejoinSyncPlayStream: () -> Unit = {},
    onReconnectSyncPlay: () -> Unit = {},
) {
    var activeTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var isHomeScrolled by rememberSaveable { mutableStateOf(false) }
    var hasRequestedAppInitialFocus by rememberSaveable { mutableStateOf(false) }
    var showSyncPlayDialog by remember { mutableStateOf(false) }
    val isHeaderVisible = activeTabIndex != 0 || !isHomeScrolled

    val homeTabFocusRequester = remember { FocusRequester() }
    val librariesTabFocusRequester = remember { FocusRequester() }
    val homeContentFocusRequester = remember { FocusRequester() }
    val librariesContentFocusRequester = remember { FocusRequester() }

    var isLoading by remember { mutableStateOf(false) }

    var user: User? = null
    when (uiState) {
        is MainViewModel.UiState.Normal -> {
            user = uiState.user
        }
        else -> Unit
    }

    val headerAlpha by
        animateFloatAsState(
            targetValue = if (isHeaderVisible) 1f else 0f,
            animationSpec = tween(300),
            label = "headerAlpha",
        )
    val headerOffset by
        animateDpAsState(
            targetValue = if (isHeaderVisible) 0.dp else (-64).dp,
            animationSpec = tween(300),
            label = "headerOffset",
        )
    val contentPaddingTop by
        animateDpAsState(
            targetValue = if (isHeaderVisible) 64.dp else 0.dp,
            animationSpec = tween(300),
            label = "contentPaddingTop",
        )

    var homeAmbientColor by remember { mutableStateOf(Color.Transparent) }
    val showHomeAmbient = activeTabIndex == 0 && !isHomeScrolled && homeAmbientColor.alpha > 0.001f
    val homeAmbientVisibility by
        animateFloatAsState(
            targetValue = if (showHomeAmbient) 1f else 0f,
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            label = "tvHomeAmbientVisibility",
        )
    val animatedAmbientColor by
        animateColorAsState(
            targetValue =
                if (homeAmbientColor.alpha > 0.001f) homeAmbientColor else Color.Transparent,
            animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
            label = "tvHomeAmbientColor",
        )
    val density = LocalDensity.current
    val topAnchorPx = with(density) { 240.dp.toPx() }
    val tvBackgroundColor = MaterialTheme.colorScheme.background

    Box(
        modifier =
            Modifier.fillMaxSize().drawBehind {
                if (homeAmbientVisibility > 0.001f) {
                    drawRect(color = tvBackgroundColor.copy(alpha = homeAmbientVisibility))
                    drawHomeAmbientGlow(
                        ambientColor = animatedAmbientColor,
                        scrollOffsetPx = 0f,
                        topAnchorPx = topAnchorPx,
                        isDarkTheme = true,
                        visibility = homeAmbientVisibility,
                    )
                }
            },
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(top = contentPaddingTop)) {
            when (activeTabIndex) {
                1 -> {
                    MediaScreen(
                        navigateToLibrary = navigateToLibrary,
                        isLoading = { isLoading = it },
                        contentFocusRequester = librariesContentFocusRequester,
                        upFocusRequester = librariesTabFocusRequester,
                    )
                }
                else -> {
                    HomeScreen(
                        navigateToMovie = navigateToMovie,
                        navigateToShow = navigateToShow,
                        navigateToPlayer = navigateToPlayer,
                        navigateToLibrary = navigateToLibrary,
                        isLoading = { isLoading = it },
                        onScrollOffsetChanged = { isHomeScrolled = it },
                        contentFocusRequester = homeContentFocusRequester,
                        upFocusRequester = homeTabFocusRequester,
                        autoFocusContent = !hasRequestedAppInitialFocus,
                        onInitialFocusRequested = { hasRequestedAppInitialFocus = true },
                        onAmbientColorChanged = { homeAmbientColor = it },
                    )
                }
            }
        }
        Box(
            modifier =
                Modifier.align(Alignment.TopCenter)
                    .zIndex(10f)
                    .graphicsLayer {
                        translationY = headerOffset.toPx()
                        alpha = headerAlpha
                    }
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Black.copy(
                                        alpha = 0.85f * (1f - homeAmbientVisibility),
                                    ),
                                    Color.Black.copy(
                                        alpha = 0.4f * (1f - homeAmbientVisibility),
                                    ),
                                    Color.Transparent,
                                ),
                        ),
                    )
                    .padding(horizontal = MaterialTheme.spacings.large),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                ProfileButton(
                    user = user,
                    onClick = { navigateToSettings() },
                    modifier =
                        Modifier.focusProperties {
                            down =
                                if (activeTabIndex == 0) homeContentFocusRequester
                                else librariesContentFocusRequester
                        },
                )
                IconButton(
                    onClick = { /* Search */ },
                    scale = IconButtonDefaults.scale(focusedScale = 1.15f),
                    colors =
                        IconButtonDefaults.colors(
                            containerColor = Color.White.copy(alpha = 0.08f),
                            focusedContainerColor = Color.White,
                            contentColor = Color.White,
                            focusedContentColor = Color.Black,
                        ),
                    modifier =
                        Modifier.size(40.dp).focusProperties {
                            down =
                                if (activeTabIndex == 0) homeContentFocusRequester
                                else librariesContentFocusRequester
                        },
                ) {
                    Icon(
                        painter = painterResource(id = CoreR.drawable.ic_search),
                        contentDescription = stringResource(id = CoreR.string.search),
                        modifier = Modifier.size(20.dp),
                    )
                }
                TabDestination.entries.forEachIndexed { index, tab ->
                    val isSelected = activeTabIndex == index
                    Surface(
                        onClick = {
                            if (activeTabIndex == index) {
                                try {
                                    if (index == 0) homeContentFocusRequester.requestFocus()
                                    else librariesContentFocusRequester.requestFocus()
                                } catch (_: Exception) {}
                            } else {
                                activeTabIndex = index
                            }
                        },
                        shape = ClickableSurfaceDefaults.shape(CircleShape),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                        colors =
                            ClickableSurfaceDefaults.colors(
                                containerColor =
                                    if (isSelected) Color.White.copy(alpha = 0.18f)
                                    else Color.Transparent,
                                contentColor =
                                    if (isSelected) Color.White else Color.White.copy(alpha = 0.7f),
                                focusedContainerColor = Color.White,
                                focusedContentColor = Color.Black,
                            ),
                        modifier =
                            Modifier.focusRequester(
                                    if (index == 0) homeTabFocusRequester
                                    else librariesTabFocusRequester,
                                )
                                .focusProperties {
                                    down =
                                        if (activeTabIndex == 0) homeContentFocusRequester
                                        else librariesContentFocusRequester
                                }
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        activeTabIndex = index
                                    }
                                },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                painter = painterResource(id = tab.icon),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(MaterialTheme.spacings.extraSmall))
                            Text(
                                text = stringResource(id = tab.label),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }
                }
                if (syncPlayState.canJoinGroup) {
                    val isSyncPlayReconnecting = syncPlayState.isIndicatorReconnecting
                    val isSyncPlayDisconnected = syncPlayState.isIndicatorDisconnected
                    val isSyncPlayPlaying = syncPlayState.isIndicatorPlaying
                    Box(
                        modifier =
                            Modifier.size(40.dp).focusProperties {
                                down =
                                    if (activeTabIndex == 0) homeContentFocusRequester
                                    else librariesContentFocusRequester
                            },
                    ) {
                        IconButton(
                            onClick = { showSyncPlayDialog = true },
                            scale = IconButtonDefaults.scale(focusedScale = 1.15f),
                            colors =
                                IconButtonDefaults.colors(
                                    containerColor =
                                        if (syncPlayState.isActive) {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        } else {
                                            Color.White.copy(alpha = 0.08f)
                                        },
                                    focusedContainerColor = Color.White,
                                    contentColor = Color.White,
                                    focusedContentColor = Color.Black,
                                ),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                painter = painterResource(id = CoreR.drawable.ic_syncplay),
                                contentDescription = stringResource(PlayerR.string.syncplay_title),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        val dotColor =
                            resolveSyncPlayIndicatorDotColor(
                                isDisconnected = isSyncPlayDisconnected,
                                isReconnecting = isSyncPlayReconnecting,
                                isPlaying = isSyncPlayPlaying,
                                playingColor = MaterialTheme.colorScheme.primary,
                            )
                        if (dotColor != null) {
                            Box(
                                modifier =
                                    Modifier.align(Alignment.TopEnd)
                                        .padding(1.dp)
                                        .size(11.dp)
                                        .background(Color(0xFF0D0D10), CircleShape)
                                        .padding(1.5.dp)
                                        .background(dotColor, CircleShape),
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                if (isLoading) {
                    LoadingIndicator()
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    ClockText(
                        style =
                            MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        color = Color.White,
                    )
                    Icon(
                        painter = painterResource(id = CoreR.drawable.ic_logo),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }

        if (showSyncPlayDialog) {
            TvSyncPlayDialog(
                state = syncPlayState,
                defaultGroupName = defaultSyncPlayGroupName,
                onDismiss = { showSyncPlayDialog = false },
                onRefresh = onRefreshSyncPlay,
                onCreateGroup = onCreateSyncPlayGroup,
                onJoinGroup = onJoinSyncPlayGroup,
                onLeaveGroup = onLeaveSyncPlayGroup,
                onRejoinStream = onRejoinSyncPlayStream,
                onReconnect = onReconnectSyncPlay,
            )
        }
    }
}

@Preview(device = "id:tv_1080p")
@Composable
private fun MainScreenLayoutPreview() {
    FindroidTheme {
        MainScreenLayout(
            uiState = MainViewModel.UiState.Normal(server = dummyServer, user = dummyUser),
            navigateToSettings = {},
            navigateToLibrary = { _, _, _ -> },
            navigateToMovie = {},
            navigateToShow = {},
            navigateToPlayer = { _, _ -> },
        )
    }
}

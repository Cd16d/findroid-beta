package dev.jdtech.jellyfin.presentation.film

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import dev.jdtech.jellyfin.LocalCastPlayerHeight
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.dummy.dummyCollections
import dev.jdtech.jellyfin.film.presentation.media.MediaAction
import dev.jdtech.jellyfin.film.presentation.media.MediaState
import dev.jdtech.jellyfin.film.presentation.media.MediaViewModel
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.presentation.components.ErrorDialog
import dev.jdtech.jellyfin.presentation.components.LocalAppChromeState
import dev.jdtech.jellyfin.presentation.film.components.Direction
import dev.jdtech.jellyfin.presentation.film.components.ErrorCard
import dev.jdtech.jellyfin.presentation.film.components.FavoritesCard
import dev.jdtech.jellyfin.presentation.film.components.ItemCard
import dev.jdtech.jellyfin.presentation.film.components.OfflinePlaceholder
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding

@Composable
fun MediaScreen(
    onItemClick: (FindroidItem) -> Unit,
    onFavoritesClick: () -> Unit,
    onGoToDownloads: () -> Unit = {},
    viewModel: MediaViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(true) { viewModel.loadData() }

    MediaScreenLayout(
        state = state,
        onGoToDownloads = onGoToDownloads,
        onAction = { action ->
            when (action) {
                is MediaAction.OnItemClick -> onItemClick(action.item)
                is MediaAction.OnFavoritesClick -> onFavoritesClick()
                else -> Unit
            }
            viewModel.onAction(action)
        },
    )
}

@Composable
private fun MediaScreenLayout(
    state: MediaState,
    onGoToDownloads: () -> Unit = {},
    onAction: (MediaAction) -> Unit,
) {
    val safePadding = rememberSafePadding(handleStartInsets = false, handleBottomInsets = false)
    val castPadding = LocalCastPlayerHeight.current
    val appChromeState = LocalAppChromeState.current
    val lazyGridState = rememberLazyGridState()
    val density = LocalDensity.current
    val scrimFadeDistPx = with(density) { 120.dp.toPx() }
    val scrollOffsetProvider: () -> Float =
        remember(lazyGridState, scrimFadeDistPx) {
            {
                if (lazyGridState.firstVisibleItemIndex > 0) {
                    scrimFadeDistPx
                } else {
                    lazyGridState.firstVisibleItemScrollOffset.toFloat()
                }
            }
        }

    if (appChromeState != null) {
        SideEffect { appChromeState.mediaScrollOffsetProvider = scrollOffsetProvider }
        DisposableEffect(appChromeState) {
            onDispose { appChromeState.mediaScrollOffsetProvider = { 0f } }
        }
    }

    val paddingStart = safePadding.start + MaterialTheme.spacings.default
    val paddingEnd = safePadding.end + MaterialTheme.spacings.default
    val paddingBottom = safePadding.bottom + castPadding
    val headerTopReserve = if (appChromeState != null) 88.dp else MaterialTheme.spacings.default

    val contentPaddingTop by
        animateDpAsState(
            targetValue =
                if (state.error != null) {
                    safePadding.top + headerTopReserve + 64.dp
                } else {
                    safePadding.top + headerTopReserve
                },
            label = "content_padding",
        )

    var showErrorDialog by rememberSaveable { mutableStateOf(false) }

    val windowSizeClass = currentWindowAdaptiveInfo().windowSizeClass
    val minColumnSize =
        when {
            windowSizeClass.isWidthAtLeastBreakpoint(
                WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
            ) -> 320.dp
            windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) ->
                240.dp
            else -> 160.dp
        }

    Box(modifier = Modifier.fillMaxSize()) {
        if (state.isOffline) {
            OfflinePlaceholder(
                title = stringResource(CoreR.string.offline_title),
                subtitle = stringResource(CoreR.string.offline_library_subtitle),
                buttonText = stringResource(CoreR.string.try_again),
                isChecking = state.isCheckingConnection,
                onRetryClick = { onAction(MediaAction.OnRetryClick) },
                secondaryButtonText = stringResource(CoreR.string.go_to_downloads),
                onSecondaryClick = onGoToDownloads,
                modifier =
                    Modifier.fillMaxSize()
                        .padding(
                            start = paddingStart,
                            top =
                                if (appChromeState != null) safePadding.top + 88.dp
                                else safePadding.top,
                            end = paddingEnd,
                            bottom = paddingBottom,
                        ),
            )
        } else {
            LazyVerticalGrid(
                state = lazyGridState,
                columns = GridCells.Adaptive(minSize = minColumnSize),
                modifier = Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = paddingStart,
                        top = contentPaddingTop,
                        end = paddingEnd,
                        bottom = paddingBottom,
                    ),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.default),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.default),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    FavoritesCard(onClick = { onAction(MediaAction.OnFavoritesClick) })
                }
                items(state.libraries.distinctBy { it.id }, key = { it.id }) { library ->
                    ItemCard(
                        item = library,
                        direction = Direction.HORIZONTAL,
                        onClick = { onAction(MediaAction.OnItemClick(library)) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            if (state.error != null) {
                ErrorCard(
                    onShowStacktrace = { showErrorDialog = true },
                    onRetryClick = { onAction(MediaAction.OnRetryClick) },
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(
                                start = paddingStart,
                                top =
                                    if (appChromeState != null) safePadding.top + 88.dp
                                    else safePadding.top + MaterialTheme.spacings.small,
                                end = paddingEnd,
                            ),
                )
                if (showErrorDialog) {
                    ErrorDialog(
                        exception = state.error!!,
                        onDismissRequest = { showErrorDialog = false },
                    )
                }
            }
        }
    }
}

@PreviewScreenSizes
@Composable
private fun MediaScreenLayoutPreview() {
    FindroidTheme {
        MediaScreenLayout(
            state =
                MediaState(libraries = dummyCollections, error = Exception("Failed to load data")),
            onAction = {},
        )
    }
}

@PreviewScreenSizes
@Composable
private fun MediaScreenLayoutOfflinePreview() {
    FindroidTheme(darkTheme = true) {
        MediaScreenLayout(
            state = MediaState(isOffline = true),
            onAction = {},
        )
    }
}

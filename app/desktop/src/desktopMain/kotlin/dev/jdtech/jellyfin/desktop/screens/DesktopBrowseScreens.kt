package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import dev.jdtech.jellyfin.core.Constants
import dev.jdtech.jellyfin.core.presentation.components.drawHomeAmbientGlow
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopHomeCarousel
import dev.jdtech.jellyfin.desktop.components.DesktopLoadingState
import dev.jdtech.jellyfin.desktop.components.DesktopMediaCard
import dev.jdtech.jellyfin.desktop.components.DesktopMediaRow
import dev.jdtech.jellyfin.desktop.components.DesktopMessageState
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.collection_empty
import dev.jdtech.jellyfin.desktop.resources.collection_episodes
import dev.jdtech.jellyfin.desktop.resources.collection_movies
import dev.jdtech.jellyfin.desktop.resources.collection_shows
import dev.jdtech.jellyfin.desktop.resources.favorites_empty
import dev.jdtech.jellyfin.desktop.resources.home_continue_watching
import dev.jdtech.jellyfin.desktop.resources.home_empty
import dev.jdtech.jellyfin.desktop.resources.home_latest_in
import dev.jdtech.jellyfin.desktop.resources.home_next_up
import dev.jdtech.jellyfin.desktop.resources.home_offline_banner
import dev.jdtech.jellyfin.desktop.resources.home_offline_downloads
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_down
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_up
import dev.jdtech.jellyfin.desktop.resources.ic_calendar
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_eye
import dev.jdtech.jellyfin.desktop.resources.ic_eye_off
import dev.jdtech.jellyfin.desktop.resources.ic_film
import dev.jdtech.jellyfin.desktop.resources.ic_server_off
import dev.jdtech.jellyfin.desktop.resources.ic_sparkles
import dev.jdtech.jellyfin.desktop.resources.ic_tag
import dev.jdtech.jellyfin.desktop.resources.ic_video_quality
import dev.jdtech.jellyfin.desktop.resources.library_empty
import dev.jdtech.jellyfin.desktop.resources.library_filter_unwatched
import dev.jdtech.jellyfin.desktop.resources.library_sort_asc
import dev.jdtech.jellyfin.desktop.resources.library_sort_desc
import dev.jdtech.jellyfin.desktop.resources.library_title
import dev.jdtech.jellyfin.desktop.resources.loading_more
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.desktop.resources.search_empty
import dev.jdtech.jellyfin.desktop.resources.search_feature_extras
import dev.jdtech.jellyfin.desktop.resources.search_feature_subtitles
import dev.jdtech.jellyfin.desktop.resources.search_feature_theme_song
import dev.jdtech.jellyfin.desktop.resources.search_feature_theme_video
import dev.jdtech.jellyfin.desktop.resources.search_feature_trailer
import dev.jdtech.jellyfin.desktop.resources.search_filter_clear_all
import dev.jdtech.jellyfin.desktop.resources.search_filter_features
import dev.jdtech.jellyfin.desktop.resources.search_filter_genres
import dev.jdtech.jellyfin.desktop.resources.search_filter_play_state
import dev.jdtech.jellyfin.desktop.resources.search_filter_quality
import dev.jdtech.jellyfin.desktop.resources.search_filter_type
import dev.jdtech.jellyfin.desktop.resources.search_filter_years
import dev.jdtech.jellyfin.desktop.resources.search_no_results
import dev.jdtech.jellyfin.desktop.resources.search_random
import dev.jdtech.jellyfin.desktop.resources.search_section_episodes
import dev.jdtech.jellyfin.desktop.resources.search_section_movies
import dev.jdtech.jellyfin.desktop.resources.search_section_shows
import dev.jdtech.jellyfin.desktop.resources.search_state_favorites
import dev.jdtech.jellyfin.desktop.resources.search_state_played
import dev.jdtech.jellyfin.desktop.resources.search_state_unplayed
import dev.jdtech.jellyfin.desktop.resources.search_suggestions_title
import dev.jdtech.jellyfin.desktop.resources.search_type_episodes
import dev.jdtech.jellyfin.desktop.resources.search_type_movies
import dev.jdtech.jellyfin.desktop.resources.search_type_seasons
import dev.jdtech.jellyfin.desktop.resources.search_type_shows
import dev.jdtech.jellyfin.desktop.resources.search_year_all
import dev.jdtech.jellyfin.desktop.resources.search_year_decade
import dev.jdtech.jellyfin.desktop.resources.sort_date_added
import dev.jdtech.jellyfin.desktop.resources.sort_name
import dev.jdtech.jellyfin.desktop.resources.sort_premiere_date
import dev.jdtech.jellyfin.desktop.resources.sort_rating
import dev.jdtech.jellyfin.film.presentation.collection.CollectionViewModel
import dev.jdtech.jellyfin.film.presentation.favorites.FavoritesViewModel
import dev.jdtech.jellyfin.film.presentation.home.HomeAction
import dev.jdtech.jellyfin.film.presentation.home.HomeViewModel
import dev.jdtech.jellyfin.film.presentation.library.LibraryAction
import dev.jdtech.jellyfin.film.presentation.library.LibraryViewModel
import dev.jdtech.jellyfin.film.presentation.media.MediaAction
import dev.jdtech.jellyfin.film.presentation.media.MediaViewModel
import dev.jdtech.jellyfin.film.presentation.search.FeatureFlag
import dev.jdtech.jellyfin.film.presentation.search.FilterCategory
import dev.jdtech.jellyfin.film.presentation.search.SearchAction
import dev.jdtech.jellyfin.film.presentation.search.SearchState
import dev.jdtech.jellyfin.film.presentation.search.SearchViewModel
import dev.jdtech.jellyfin.film.presentation.search.VideoQuality
import dev.jdtech.jellyfin.models.CollectionSection
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemFilter
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.models.SortOrder
import dev.jdtech.jellyfin.utils.toHeroCardColors
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DesktopHomeScreen(
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    onPlayItem: (FindroidItem) -> Unit,
    onOpenLibrary: (Uuid, String, CollectionType) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenServers: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onLoadingChanged: (Boolean) -> Unit = {},
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val lazyListState = rememberLazyListState()

    LaunchedEffect(refreshTrigger) {
        viewModel.loadData(forceLoadingIndicator = refreshTrigger > 0)
    }
    LaunchedEffect(state.isLoading) { onLoadingChanged(state.isLoading) }
    DisposableEffect(Unit) { onDispose { onLoadingChanged(false) } }

    if (state.isLoading && state.views.isEmpty() && state.resumeSection == null) {
        DesktopLoadingState()
        return
    }

    val heroItems =
        remember(state.suggestionsSection, state.resumeSection, state.views) {
            val suggestions = state.suggestionsSection?.items.orEmpty()
            if (suggestions.isNotEmpty()) {
                suggestions
            } else {
                listOfNotNull(
                    state.resumeSection?.homeSection?.items?.firstOrNull()
                        ?: state.views.firstOrNull()?.view?.items?.firstOrNull(),
                )
            }
        }
    val fallbackGlowColor =
        remember(heroItems) {
            val firstItem = heroItems.firstOrNull()
            val hash =
                (firstItem?.images?.backdrop
                        ?: firstItem?.images?.showBackdrop
                        ?: firstItem?.images?.primary
                        ?: firstItem?.images?.showPrimary)
                    ?.blurHash
            if (firstItem != null) hash.toHeroCardColors().glowColor else Color.Transparent
        }
    var liveGlowColorProvider by
        remember(heroItems.isEmpty()) { mutableStateOf<(() -> Color)?>(null) }
    val effectiveColorProvider: () -> Color =
        remember(liveGlowColorProvider, fallbackGlowColor) {
            liveGlowColorProvider ?: { fallbackGlowColor }
        }

    val density = LocalDensity.current
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val topAnchorPx = with(density) { 260.dp.toPx() }
    val scrollFadeDistPx = with(density) { 420.dp.toPx() }
    val scrollOffsetProvider: () -> Float =
        remember(lazyListState, scrollFadeDistPx) {
            {
                val heroInfo =
                    lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "hero" }
                when {
                    heroInfo != null -> {
                        val contentTop = lazyListState.layoutInfo.beforeContentPadding
                        (contentTop - heroInfo.offset).coerceAtLeast(0).toFloat()
                    }
                    lazyListState.firstVisibleItemIndex == 0 ->
                        lazyListState.firstVisibleItemScrollOffset.toFloat()
                    else -> scrollFadeDistPx
                }
            }
        }

    val showAmbientGlow = heroItems.isNotEmpty()

    Box(
        modifier =
            Modifier.fillMaxSize()
                .then(
                    if (showAmbientGlow) {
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
                ),
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (state.isOffline) {
                item("offline") {
                    DesktopOfflineBanner(
                        onRetry = { viewModel.onAction(HomeAction.OnRetryClick) },
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }

            if (heroItems.isNotEmpty()) {
                item("hero") {
                    DesktopHomeCarousel(
                        items = heroItems,
                        itemsPadding = PaddingValues(horizontal = 24.dp),
                        showLogos = state.showLogos,
                        onItemClick = onItemClick,
                        onPlayClick = onPlayItem,
                        onFavoriteClick = { item ->
                            viewModel.onAction(HomeAction.OnFavoriteClick(item))
                        },
                        onOpenUrl = onOpenUrl,
                        onAmbientColorProviderChanged = { provider ->
                            liveGlowColorProvider = provider
                        },
                    )
                }
            }

            if (state.isOffline) {
                val offlineItems = state.offlineDownloadsSection?.homeSection?.items.orEmpty()
                if (offlineItems.isNotEmpty()) {
                    item("offline_downloads") {
                        DesktopMediaRow(
                            title = stringResource(Res.string.home_offline_downloads),
                            items = offlineItems,
                            onItemClick = onItemClick,
                            hideSpoilers = state.hideEpisodeSpoilers,
                        )
                    }
                }
            }

            if (state.resumeSection != null) {
                item("resume") {
                    DesktopMediaRow(
                        title = stringResource(Res.string.home_continue_watching),
                        items = state.resumeSection!!.homeSection.items,
                        onItemClick = onItemClick,
                        landscape = true,
                        hideSpoilers = state.hideEpisodeSpoilers,
                    )
                }
            }

            if (state.nextUpSection != null) {
                item("next_up") {
                    DesktopMediaRow(
                        title = stringResource(Res.string.home_next_up),
                        items = state.nextUpSection!!.homeSection.items,
                        onItemClick = onItemClick,
                        landscape = true,
                        hideSpoilers = state.hideEpisodeSpoilers,
                    )
                }
            }

            items(state.views, key = { it.view.id.toString() }) { viewItem ->
                DesktopMediaRow(
                    title = stringResource(Res.string.home_latest_in, viewItem.view.name),
                    items = viewItem.view.items,
                    onItemClick = onItemClick,
                    onSeeAllClick = {
                        onOpenLibrary(viewItem.view.id, viewItem.view.name, viewItem.view.type)
                    },
                    landscape = false,
                    hideSpoilers = state.hideEpisodeSpoilers,
                )
            }

            if (
                heroItems.isEmpty() &&
                    state.resumeSection == null &&
                    state.nextUpSection == null &&
                    state.views.isEmpty() &&
                    state.offlineDownloadsSection == null
            ) {
                item("empty") {
                    DesktopMessageState(
                        message = stringResource(Res.string.home_empty),
                        actionLabel = stringResource(Res.string.retry),
                        onAction = { viewModel.loadData() },
                        modifier = Modifier.fillMaxWidth().height(320.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopOfflineBanner(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_server_off),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(Res.string.home_offline_banner),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(onClick = onRetry, shape = CircleShape) {
                Text(stringResource(Res.string.retry))
            }
        }
    }
}

@Composable
fun DesktopLibrariesScreen(
    refreshTrigger: Int,
    onOpenLibrary: (Uuid, String, CollectionType) -> Unit,
    onLoadingChanged: (Boolean) -> Unit = {},
    viewModel: MediaViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(refreshTrigger) {
        viewModel.loadData()
    }
    LaunchedEffect(state.isLoading) { onLoadingChanged(state.isLoading) }
    DisposableEffect(Unit) { onDispose { onLoadingChanged(false) } }

    if (state.isLoading && state.libraries.isEmpty()) {
        DesktopLoadingState()
        return
    }
    if (state.libraries.isEmpty()) {
        DesktopMessageState(
            message = state.error?.message ?: stringResource(Res.string.library_empty),
            actionLabel = stringResource(Res.string.retry),
            onAction = { viewModel.onAction(MediaAction.OnRetryClick) },
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (state.isOffline) {
            DesktopOfflineBanner(onRetry = { viewModel.onAction(MediaAction.OnRetryClick) })
        }
        Text(
            text = stringResource(Res.string.library_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 240.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(state.libraries, key = { it.id.toString() }) { lib ->
                Surface(
                    onClick = { onOpenLibrary(lib.id, lib.name, lib.type) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(
                            text = lib.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopLibraryScreen(
    parentId: Uuid,
    name: String,
    collectionType: CollectionType,
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    onLoadingChanged: (Boolean) -> Unit = {},
    viewModel: LibraryViewModel = koinViewModel(key = "library-$parentId"),
) {
    val state by viewModel.state.collectAsState()
    val pagingItems = state.items.collectAsLazyPagingItems()
    val isLibraryLoading = pagingItems.loadState.refresh is LoadState.Loading

    LaunchedEffect(parentId, collectionType, refreshTrigger) {
        viewModel.setup(parentId, collectionType)
        viewModel.loadItems()
    }
    LaunchedEffect(isLibraryLoading) { onLoadingChanged(isLibraryLoading) }
    DisposableEffect(Unit) { onDispose { onLoadingChanged(false) } }

    Column(modifier = Modifier.fillMaxSize().padding(top = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 68.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = state.sortBy == SortBy.NAME,
                        onClick = {
                            viewModel.onAction(
                                LibraryAction.ChangeSorting(SortBy.NAME, state.sortOrder),
                            )
                        },
                        leadingIcon =
                            if (state.sortBy == SortBy.NAME) {
                                {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else null,
                        label = { Text(stringResource(Res.string.sort_name)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = state.sortBy == SortBy.DATE_ADDED,
                        onClick = {
                            viewModel.onAction(
                                LibraryAction.ChangeSorting(SortBy.DATE_ADDED, state.sortOrder),
                            )
                        },
                        leadingIcon =
                            if (state.sortBy == SortBy.DATE_ADDED) {
                                {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else null,
                        label = { Text(stringResource(Res.string.sort_date_added)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = state.sortBy == SortBy.RELEASE_DATE,
                        onClick = {
                            viewModel.onAction(
                                LibraryAction.ChangeSorting(SortBy.RELEASE_DATE, state.sortOrder),
                            )
                        },
                        leadingIcon =
                            if (state.sortBy == SortBy.RELEASE_DATE) {
                                {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else null,
                        label = { Text(stringResource(Res.string.sort_premiere_date)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = state.sortBy == SortBy.IMDB_RATING,
                        onClick = {
                            viewModel.onAction(
                                LibraryAction.ChangeSorting(SortBy.IMDB_RATING, state.sortOrder),
                            )
                        },
                        leadingIcon =
                            if (state.sortBy == SortBy.IMDB_RATING) {
                                {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_check),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else null,
                        label = { Text(stringResource(Res.string.sort_rating)) },
                        shape = CircleShape,
                    )
                }
                item {
                    val isAsc = state.sortOrder == SortOrder.ASCENDING
                    AssistChip(
                        onClick = {
                            val nextOrder = if (isAsc) SortOrder.DESCENDING else SortOrder.ASCENDING
                            viewModel.onAction(
                                LibraryAction.ChangeSorting(state.sortBy, nextOrder),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter =
                                    painterResource(
                                        if (isAsc) Res.drawable.ic_arrow_up
                                        else Res.drawable.ic_arrow_down,
                                    ),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                stringResource(
                                    if (isAsc) Res.string.library_sort_asc
                                    else Res.string.library_sort_desc,
                                ),
                            )
                        },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = state.filterWatched,
                        onClick = {
                            viewModel.onAction(
                                LibraryAction.ToggleWatchedFilter(!state.filterWatched),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(Res.drawable.ic_eye_off),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(stringResource(Res.string.library_filter_unwatched)) },
                        shape = CircleShape,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        val refreshState = pagingItems.loadState.refresh
        when {
            refreshState is LoadState.Loading && pagingItems.itemCount == 0 -> DesktopLoadingState()
            refreshState is LoadState.Error && pagingItems.itemCount == 0 ->
                DesktopMessageState(
                    message =
                        refreshState.error.message ?: stringResource(Res.string.library_empty),
                    actionLabel = stringResource(Res.string.retry),
                    onAction = { pagingItems.retry() },
                )
            pagingItems.itemCount == 0 ->
                DesktopMessageState(message = stringResource(Res.string.library_empty))
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(
                        count = pagingItems.itemCount,
                        key = { index -> pagingItems.peek(index)?.id?.toString() ?: "item-$index" },
                    ) { index ->
                        val item = pagingItems[index] ?: return@items
                        DesktopMediaCard(item = item, onClick = { onItemClick(item) })
                    }
                    if (pagingItems.loadState.append is LoadState.Loading) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(Res.string.loading_more),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopCollectionScreen(
    parentId: Uuid,
    name: String,
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    onLoadingChanged: (Boolean) -> Unit = {},
    viewModel: CollectionViewModel = koinViewModel(key = "collection-$parentId"),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(parentId, refreshTrigger) {
        viewModel.loadItems(parentId)
    }
    LaunchedEffect(state.isLoading) { onLoadingChanged(state.isLoading) }
    DisposableEffect(Unit) { onDispose { onLoadingChanged(false) } }

    if (state.isLoading && state.sections.isEmpty()) {
        DesktopLoadingState()
        return
    }
    if (state.sections.isEmpty()) {
        DesktopMessageState(
            message = state.error?.message ?: stringResource(Res.string.collection_empty),
            actionLabel = stringResource(Res.string.retry),
            onAction = { viewModel.loadItems(parentId) },
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item("title") {
            Text(
                text = name,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 68.dp, end = 24.dp),
            )
        }
        items(state.sections, key = { it.id }) { section ->
            DesktopCollectionSectionRow(section = section, onItemClick = onItemClick)
        }
    }
}

@Composable
fun DesktopFavoritesScreen(
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    onLoadingChanged: (Boolean) -> Unit = {},
    viewModel: FavoritesViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(refreshTrigger) {
        viewModel.loadItems()
    }
    LaunchedEffect(state.isLoading) { onLoadingChanged(state.isLoading) }
    DisposableEffect(Unit) { onDispose { onLoadingChanged(false) } }

    if (state.isLoading && state.sections.isEmpty()) {
        DesktopLoadingState()
        return
    }
    if (state.sections.isEmpty()) {
        DesktopMessageState(
            message = state.error?.message ?: stringResource(Res.string.favorites_empty),
            actionLabel = stringResource(Res.string.retry),
            onAction = { viewModel.loadItems() },
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        items(state.sections, key = { it.id }) { section ->
            DesktopCollectionSectionRow(section = section, onItemClick = onItemClick)
        }
    }
}

@Composable
private fun DesktopCollectionSectionRow(
    section: CollectionSection,
    onItemClick: (FindroidItem) -> Unit,
) {
    val title =
        when (section.id) {
            Constants.FAVORITE_TYPE_MOVIES -> stringResource(Res.string.collection_movies)
            Constants.FAVORITE_TYPE_SHOWS -> stringResource(Res.string.collection_shows)
            Constants.FAVORITE_TYPE_EPISODES -> stringResource(Res.string.collection_episodes)
            else -> stringResource(Res.string.collection_movies)
        }
    DesktopMediaRow(
        title = title,
        items = section.items,
        onItemClick = onItemClick,
        landscape = section.id == Constants.FAVORITE_TYPE_EPISODES,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSearchScreen(
    query: String,
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    onSubmitQuery: (String) -> Unit = {},
    onLoadingChanged: (Boolean) -> Unit = {},
    viewModel: SearchViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val moviesPaging = viewModel.moviesPagingFlow.collectAsLazyPagingItems()
    val showsPaging = viewModel.showsPagingFlow.collectAsLazyPagingItems()
    val episodesPaging = viewModel.episodesPagingFlow.collectAsLazyPagingItems()
    val isSearchLoading =
        moviesPaging.loadState.refresh is LoadState.Loading ||
            showsPaging.loadState.refresh is LoadState.Loading ||
            episodesPaging.loadState.refresh is LoadState.Loading
    var expandedCategory by remember { mutableStateOf<FilterCategory?>(null) }

    LaunchedEffect(query, refreshTrigger) {
        viewModel.onAction(SearchAction.Search(query))
    }
    LaunchedEffect(isSearchLoading) { onLoadingChanged(isSearchLoading) }
    DisposableEffect(Unit) { onDispose { onLoadingChanged(false) } }

    Column(modifier = Modifier.fillMaxSize().padding(top = 16.dp)) {
        // Filter bar + Surprise Me + Clear all
        DesktopSearchFilterBar(
            state = state,
            expandedCategory = expandedCategory,
            onToggleCategory = { cat ->
                expandedCategory = if (expandedCategory == cat) null else cat
            },
            onRandomClick = { viewModel.onAction(SearchAction.OnRandomClick(onItemClick)) },
            onClearAll = {
                expandedCategory = null
                viewModel.onAction(SearchAction.ClearAllFilters)
            },
        )

        AnimatedVisibility(visible = expandedCategory != null) {
            val cat = expandedCategory ?: return@AnimatedVisibility
            Surface(
                shape = CentralShapes.LargeCard,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
            ) {
                FlowRow(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (cat) {
                        FilterCategory.VIDEO_TYPE -> {
                            listOf(
                                    FindroidItemKind.MOVIE to Res.string.search_type_movies,
                                    FindroidItemKind.SERIES to Res.string.search_type_shows,
                                    FindroidItemKind.SEASON to Res.string.search_type_seasons,
                                    FindroidItemKind.EPISODE to Res.string.search_type_episodes,
                                )
                                .forEach { (kind, resId) ->
                                    FilterChip(
                                        selected = kind in state.selectedContentTypes,
                                        onClick = {
                                            viewModel.onAction(SearchAction.ToggleContentType(kind))
                                        },
                                        label = { Text(stringResource(resId)) },
                                        shape = CircleShape,
                                    )
                                }
                        }
                        FilterCategory.VIDEO_QUALITY -> {
                            VideoQuality.entries.forEach { q ->
                                FilterChip(
                                    selected = q in state.selectedVideoQualities,
                                    onClick = {
                                        viewModel.onAction(SearchAction.ToggleVideoQuality(q))
                                    },
                                    label = { Text(q.name.replace('_', ' ')) },
                                    shape = CircleShape,
                                )
                            }
                        }
                        FilterCategory.FEATURES -> {
                            listOf(
                                    FeatureFlag.HAS_SUBTITLES to
                                        Res.string.search_feature_subtitles,
                                    FeatureFlag.HAS_TRAILER to Res.string.search_feature_trailer,
                                    FeatureFlag.HAS_EXTRA to Res.string.search_feature_extras,
                                    FeatureFlag.HAS_THEME_SONG to
                                        Res.string.search_feature_theme_song,
                                    FeatureFlag.HAS_THEME_VIDEO to
                                        Res.string.search_feature_theme_video,
                                )
                                .forEach { (flag, resId) ->
                                    FilterChip(
                                        selected = flag in state.selectedFeatures,
                                        onClick = {
                                            viewModel.onAction(SearchAction.ToggleFeature(flag))
                                        },
                                        label = { Text(stringResource(resId)) },
                                        shape = CircleShape,
                                    )
                                }
                        }
                        FilterCategory.PLAY_STATE -> {
                            listOf(
                                    FindroidItemFilter.IS_UNPLAYED to
                                        Res.string.search_state_unplayed,
                                    FindroidItemFilter.IS_PLAYED to Res.string.search_state_played,
                                    FindroidItemFilter.IS_FAVORITE to
                                        Res.string.search_state_favorites,
                                )
                                .forEach { (filter, resId) ->
                                    FilterChip(
                                        selected = filter in state.selectedItemFilters,
                                        onClick = {
                                            viewModel.onAction(
                                                SearchAction.ToggleItemFilter(filter),
                                            )
                                        },
                                        label = { Text(stringResource(resId)) },
                                        shape = CircleShape,
                                    )
                                }
                        }
                        FilterCategory.GENRES -> {
                            state.availableGenres.take(24).forEach { genre ->
                                FilterChip(
                                    selected = genre in state.selectedGenres,
                                    onClick = {
                                        viewModel.onAction(SearchAction.ToggleGenre(genre))
                                    },
                                    label = { Text(genre) },
                                    shape = CircleShape,
                                )
                            }
                        }
                        FilterCategory.YEARS -> {
                            FilterChip(
                                selected = state.selectedYearRange == null,
                                onClick = { viewModel.onAction(SearchAction.SetYearRange(null)) },
                                label = { Text(stringResource(Res.string.search_year_all)) },
                                shape = CircleShape,
                            )
                            val decades = listOf(2020, 2010, 2000, 1990, 1980, 1970)
                            decades.forEach { startYear ->
                                val range = startYear.toFloat()..(startYear + 9).toFloat()
                                FilterChip(
                                    selected = state.selectedYearRange == range,
                                    onClick = {
                                        viewModel.onAction(
                                            SearchAction.SetYearRange(
                                                if (state.selectedYearRange == range) null
                                                else range,
                                            ),
                                        )
                                    },
                                    label = {
                                        Text(
                                            stringResource(
                                                Res.string.search_year_decade,
                                                startYear,
                                            ),
                                        )
                                    },
                                    shape = CircleShape,
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }

        if (!state.isSearchStarted) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DesktopMessageState(
                    message = stringResource(Res.string.search_empty),
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                )
                if (state.searchSuggestions.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.search_suggestions_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.searchSuggestions.take(16).forEach { suggestion ->
                            AssistChip(
                                onClick = {
                                    onSubmitQuery(suggestion)
                                    viewModel.onAction(SearchAction.Search(suggestion))
                                },
                                label = { Text(suggestion) },
                                shape = CircleShape,
                            )
                        }
                    }
                }
            }
        } else {
            val isLoadingAny =
                moviesPaging.loadState.refresh is LoadState.Loading ||
                    showsPaging.loadState.refresh is LoadState.Loading ||
                    episodesPaging.loadState.refresh is LoadState.Loading
            val hasResults =
                moviesPaging.itemCount > 0 ||
                    showsPaging.itemCount > 0 ||
                    episodesPaging.itemCount > 0

            when {
                isLoadingAny && !hasResults -> DesktopLoadingState()
                !hasResults ->
                    DesktopMessageState(
                        message =
                            stringResource(
                                Res.string.search_no_results,
                                state.query.ifBlank { "filters" },
                            ),
                    )
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        if (moviesPaging.itemCount > 0) {
                            item("movies") {
                                PagingMediaRowSection(
                                    title = stringResource(Res.string.search_section_movies),
                                    items = moviesPaging,
                                    landscape = false,
                                    hideSpoilers = state.hideEpisodeSpoilers,
                                    onItemClick = onItemClick,
                                )
                            }
                        }
                        if (showsPaging.itemCount > 0) {
                            item("shows") {
                                PagingMediaRowSection(
                                    title = stringResource(Res.string.search_section_shows),
                                    items = showsPaging,
                                    landscape = false,
                                    hideSpoilers = state.hideEpisodeSpoilers,
                                    onItemClick = onItemClick,
                                )
                            }
                        }
                        if (episodesPaging.itemCount > 0) {
                            item("episodes") {
                                PagingMediaRowSection(
                                    title = stringResource(Res.string.search_section_episodes),
                                    items = episodesPaging,
                                    landscape = true,
                                    hideSpoilers = state.hideEpisodeSpoilers,
                                    onItemClick = onItemClick,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSearchFilterBar(
    state: SearchState,
    expandedCategory: FilterCategory?,
    onToggleCategory: (FilterCategory) -> Unit,
    onRandomClick: () -> Unit,
    onClearAll: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(start = 68.dp, end = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val categories =
            listOf(
                Triple(
                    FilterCategory.VIDEO_TYPE,
                    Res.string.search_filter_type,
                    Res.drawable.ic_film,
                ),
                Triple(
                    FilterCategory.VIDEO_QUALITY,
                    Res.string.search_filter_quality,
                    Res.drawable.ic_video_quality,
                ),
                Triple(
                    FilterCategory.FEATURES,
                    Res.string.search_filter_features,
                    Res.drawable.ic_sparkles,
                ),
                Triple(
                    FilterCategory.PLAY_STATE,
                    Res.string.search_filter_play_state,
                    Res.drawable.ic_eye,
                ),
                Triple(
                    FilterCategory.GENRES,
                    Res.string.search_filter_genres,
                    Res.drawable.ic_tag,
                ),
                Triple(
                    FilterCategory.YEARS,
                    Res.string.search_filter_years,
                    Res.drawable.ic_calendar,
                ),
            )
        categories.forEach { (cat, labelRes, iconRes) ->
            item(cat.name) {
                val isSelected = expandedCategory == cat || state.isCategoryActive(cat)
                val badgeText = state.getCategoryBadgeText(cat)
                FilterChip(
                    selected = isSelected,
                    onClick = { onToggleCategory(cat) },
                    label = { Text(stringResource(labelRes)) },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    trailingIcon =
                        if (badgeText != null) {
                            {
                                Surface(
                                    shape = CircleShape,
                                    color =
                                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color =
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    shape = CircleShape,
                )
            }
        }
        item("random") {
            AssistChip(
                onClick = onRandomClick,
                leadingIcon = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_sparkles),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text(stringResource(Res.string.search_random)) },
                shape = CircleShape,
            )
        }
        if (state.activeFiltersCount > 0) {
            item("clear") {
                TextButton(onClick = onClearAll) {
                    Text(
                        stringResource(
                            Res.string.search_filter_clear_all,
                            state.activeFiltersCount,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun <T : FindroidItem> PagingMediaRowSection(
    title: String,
    items: LazyPagingItems<T>,
    landscape: Boolean,
    hideSpoilers: Boolean,
    onItemClick: (FindroidItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(
                count = items.itemCount,
                key = { index -> items.peek(index)?.id?.toString() ?: "p-$index" },
            ) { index ->
                val item = items[index] ?: return@items
                DesktopMediaCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    landscape = landscape,
                    hideSpoilers = hideSpoilers,
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopOfflineBannerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopOfflineBanner(onRetry = {}, modifier = Modifier.padding(16.dp))
        }
    }
}

@Preview
@Composable
private fun DesktopSearchFilterBarPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopSearchFilterBar(
                state =
                    SearchState(
                        selectedGenres = setOf("Sci-Fi"),
                        selectedContentTypes = setOf(FindroidItemKind.MOVIE),
                    ),
                expandedCategory = FilterCategory.GENRES,
                onToggleCategory = {},
                onRandomClick = {},
                onClearAll = {},
            )
        }
    }
}

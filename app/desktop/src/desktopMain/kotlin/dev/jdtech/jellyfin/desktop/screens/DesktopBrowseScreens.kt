package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopHeroBanner
import dev.jdtech.jellyfin.desktop.components.DesktopLoadingState
import dev.jdtech.jellyfin.desktop.components.DesktopMediaCard
import dev.jdtech.jellyfin.desktop.components.DesktopMediaRow
import dev.jdtech.jellyfin.desktop.components.DesktopMessageState
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.download_pause
import dev.jdtech.jellyfin.desktop.resources.download_remove
import dev.jdtech.jellyfin.desktop.resources.download_resume
import dev.jdtech.jellyfin.desktop.resources.download_status_completed
import dev.jdtech.jellyfin.desktop.resources.download_status_failed
import dev.jdtech.jellyfin.desktop.resources.download_status_paused
import dev.jdtech.jellyfin.desktop.resources.download_status_pending
import dev.jdtech.jellyfin.desktop.resources.download_status_running
import dev.jdtech.jellyfin.desktop.resources.downloads_empty
import dev.jdtech.jellyfin.desktop.resources.favorites_empty
import dev.jdtech.jellyfin.desktop.resources.filter_all
import dev.jdtech.jellyfin.desktop.resources.filter_continue
import dev.jdtech.jellyfin.desktop.resources.filter_movies
import dev.jdtech.jellyfin.desktop.resources.filter_next_up
import dev.jdtech.jellyfin.desktop.resources.filter_shows
import dev.jdtech.jellyfin.desktop.resources.hero_play
import dev.jdtech.jellyfin.desktop.resources.home_continue_watching
import dev.jdtech.jellyfin.desktop.resources.home_empty
import dev.jdtech.jellyfin.desktop.resources.home_latest_in
import dev.jdtech.jellyfin.desktop.resources.home_next_up
import dev.jdtech.jellyfin.desktop.resources.ic_pause
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_trash
import dev.jdtech.jellyfin.desktop.resources.library_empty
import dev.jdtech.jellyfin.desktop.resources.library_title
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.desktop.resources.search_empty
import dev.jdtech.jellyfin.desktop.resources.search_no_results
import dev.jdtech.jellyfin.desktop.resources.sort_date_added
import dev.jdtech.jellyfin.desktop.resources.sort_name
import dev.jdtech.jellyfin.desktop.resources.sort_premiere_date
import dev.jdtech.jellyfin.desktop.resources.sort_rating
import dev.jdtech.jellyfin.desktop.resources.syncplay_description
import dev.jdtech.jellyfin.desktop.resources.syncplay_title
import dev.jdtech.jellyfin.film.presentation.home.HomeViewModel
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.SortBy
import dev.jdtech.jellyfin.models.SortOrder
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.utils.Downloader
import dev.jdtech.jellyfin.utils.download.DownloadStatus
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private enum class HomeFilterChip {
    ALL,
    CONTINUE,
    NEXT_UP,
    MOVIES,
    SHOWS,
}

@Composable
fun DesktopHomeScreen(
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    onPlayItem: (FindroidItem) -> Unit,
    onOpenLibrary: (Uuid, String, CollectionType) -> Unit,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var selectedChip by remember { mutableStateOf(HomeFilterChip.ALL) }

    LaunchedEffect(refreshTrigger) {
        viewModel.loadData()
    }

    if (state.isLoading && state.views.isEmpty() && state.resumeSection == null) {
        DesktopLoadingState()
        return
    }

    val heroItem =
        remember(state.suggestionsSection, state.resumeSection, state.views) {
            state.suggestionsSection?.items?.firstOrNull()
                ?: state.resumeSection?.homeSection?.items?.firstOrNull()
                ?: state.views.firstOrNull()?.view?.items?.firstOrNull()
        }

    val showResume = selectedChip == HomeFilterChip.ALL || selectedChip == HomeFilterChip.CONTINUE
    val showNextUp = selectedChip == HomeFilterChip.ALL || selectedChip == HomeFilterChip.NEXT_UP
    val showViews =
        selectedChip == HomeFilterChip.ALL ||
            selectedChip == HomeFilterChip.MOVIES ||
            selectedChip == HomeFilterChip.SHOWS

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Horizontal filter chips matching mockup top pill row
        item("chips") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = selectedChip == HomeFilterChip.ALL,
                        onClick = { selectedChip = HomeFilterChip.ALL },
                        label = { Text(stringResource(Res.string.filter_all)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = selectedChip == HomeFilterChip.CONTINUE,
                        onClick = { selectedChip = HomeFilterChip.CONTINUE },
                        label = { Text(stringResource(Res.string.filter_continue)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = selectedChip == HomeFilterChip.NEXT_UP,
                        onClick = { selectedChip = HomeFilterChip.NEXT_UP },
                        label = { Text(stringResource(Res.string.filter_next_up)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = selectedChip == HomeFilterChip.MOVIES,
                        onClick = { selectedChip = HomeFilterChip.MOVIES },
                        label = { Text(stringResource(Res.string.filter_movies)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = selectedChip == HomeFilterChip.SHOWS,
                        onClick = { selectedChip = HomeFilterChip.SHOWS },
                        label = { Text(stringResource(Res.string.filter_shows)) },
                        shape = CircleShape,
                    )
                }
            }
        }

        if (heroItem != null && selectedChip == HomeFilterChip.ALL) {
            item("hero") {
                DesktopHeroBanner(
                    item = heroItem,
                    onPlay = { onPlayItem(heroItem) },
                    onDetails = { onItemClick(heroItem) },
                )
            }
        }

        if (showResume && state.resumeSection != null) {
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

        if (showNextUp && state.nextUpSection != null) {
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

        if (showViews) {
            val filteredViews =
                state.views.filter { viewItem ->
                    when (selectedChip) {
                        HomeFilterChip.MOVIES -> viewItem.view.type == CollectionType.Movies
                        HomeFilterChip.SHOWS -> viewItem.view.type == CollectionType.TvShows
                        else -> true
                    }
                }
            items(filteredViews, key = { it.view.id.toString() }) { viewItem ->
                DesktopMediaRow(
                    title = stringResource(Res.string.home_latest_in, viewItem.view.name),
                    items = viewItem.view.items,
                    onItemClick = onItemClick,
                    onSeeAllClick = {
                        onOpenLibrary(viewItem.view.id, viewItem.view.name, viewItem.view.type)
                    },
                    landscape = viewItem.view.type == CollectionType.TvShows && false,
                    hideSpoilers = state.hideEpisodeSpoilers,
                )
            }
        }

        if (
            heroItem == null &&
                state.resumeSection == null &&
                state.nextUpSection == null &&
                state.views.isEmpty()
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

@Composable
fun DesktopLibrariesScreen(
    refreshTrigger: Int,
    onOpenLibrary: (Uuid, String, CollectionType) -> Unit,
    repository: JellyfinRepository = koinInject(),
) {
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var libs by remember {
        mutableStateOf<List<dev.jdtech.jellyfin.models.FindroidCollection>>(emptyList())
    }

    LaunchedEffect(refreshTrigger) {
        loading = true
        error = null
        runCatching { repository.getLibraries() }
            .onSuccess { libs = it }
            .onFailure { error = it.message }
        loading = false
    }

    if (loading) {
        DesktopLoadingState()
        return
    }
    if (libs.isEmpty()) {
        DesktopMessageState(message = error ?: stringResource(Res.string.library_empty))
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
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
            items(libs, key = { it.id.toString() }) { lib ->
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
    repository: JellyfinRepository = koinInject(),
) {
    var sortBy by remember { mutableStateOf(SortBy.NAME) }
    var loading by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<FindroidItem>>(emptyList()) }

    val includeTypes =
        when (collectionType) {
            CollectionType.Movies -> listOf(FindroidItemKind.MOVIE)
            CollectionType.TvShows -> listOf(FindroidItemKind.SERIES)
            CollectionType.BoxSets -> listOf(FindroidItemKind.BOX_SET)
            else -> null
        }

    LaunchedEffect(parentId, sortBy, refreshTrigger) {
        loading = true
        runCatching {
            repository.getItems(
                parentId = parentId,
                includeTypes = includeTypes,
                recursive = true,
                sortBy = sortBy,
                sortOrder =
                    if (sortBy == SortBy.NAME) SortOrder.ASCENDING else SortOrder.DESCENDING,
                limit = 200,
            )
        }
            .onSuccess { items = it }
        loading = false
    }

    Column(modifier = Modifier.fillMaxSize().padding(top = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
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
                        selected = sortBy == SortBy.NAME,
                        onClick = { sortBy = SortBy.NAME },
                        label = { Text(stringResource(Res.string.sort_name)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = sortBy == SortBy.DATE_ADDED,
                        onClick = { sortBy = SortBy.DATE_ADDED },
                        label = { Text(stringResource(Res.string.sort_date_added)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = sortBy == SortBy.RELEASE_DATE,
                        onClick = { sortBy = SortBy.RELEASE_DATE },
                        label = { Text(stringResource(Res.string.sort_premiere_date)) },
                        shape = CircleShape,
                    )
                }
                item {
                    FilterChip(
                        selected = sortBy == SortBy.IMDB_RATING,
                        onClick = { sortBy = SortBy.IMDB_RATING },
                        label = { Text(stringResource(Res.string.sort_rating)) },
                        shape = CircleShape,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        if (loading) {
            DesktopLoadingState()
        } else if (items.isEmpty()) {
            DesktopMessageState(message = stringResource(Res.string.library_empty))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(items, key = { it.id.toString() }) { item ->
                    DesktopMediaCard(item = item, onClick = { onItemClick(item) })
                }
            }
        }
    }
}

@Composable
fun DesktopFavoritesScreen(
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    repository: JellyfinRepository = koinInject(),
) {
    var loading by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<FindroidItem>>(emptyList()) }

    LaunchedEffect(refreshTrigger) {
        loading = true
        runCatching { repository.getFavoriteItems() }.onSuccess { items = it }
        loading = false
    }

    if (loading) {
        DesktopLoadingState()
    } else if (items.isEmpty()) {
        DesktopMessageState(message = stringResource(Res.string.favorites_empty))
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(items, key = { it.id.toString() }) { item ->
                DesktopMediaCard(item = item, onClick = { onItemClick(item) })
            }
        }
    }
}

@Composable
fun DesktopSearchScreen(
    query: String,
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    repository: JellyfinRepository = koinInject(),
) {
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<FindroidItem>>(emptyList()) }

    LaunchedEffect(query, refreshTrigger) {
        if (query.isBlank()) {
            results = emptyList()
            return@LaunchedEffect
        }
        loading = true
        runCatching { repository.getSearchItems(query) }.onSuccess { results = it }
        loading = false
    }

    when {
        query.isBlank() -> DesktopMessageState(message = stringResource(Res.string.search_empty))
        loading -> DesktopLoadingState()
        results.isEmpty() ->
            DesktopMessageState(message = stringResource(Res.string.search_no_results, query))
        else -> {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(results, key = { it.id.toString() }) { item ->
                    DesktopMediaCard(item = item, onClick = { onItemClick(item) })
                }
            }
        }
    }
}

@Composable
fun DesktopDownloadsScreen(
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    onPlayItem: (FindroidItem) -> Unit,
    repository: JellyfinRepository = koinInject(),
    downloader: Downloader = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var downloaded by remember { mutableStateOf<List<FindroidItem>>(emptyList()) }
    var active by remember {
        mutableStateOf<List<Triple<FindroidItem, Long, Downloader.Progress>>>(emptyList())
    }

    suspend fun reload() {
        loading = true
        runCatching { repository.getDownloads() }.onSuccess { downloaded = it }
        val act = runCatching { downloader.getActiveDownloads() }.getOrDefault(emptyList())
        active = act.map { (item, id) -> Triple(item, id, downloader.getProgress(id)) }
        loading = false
    }

    LaunchedEffect(refreshTrigger) { reload() }

    if (loading) {
        DesktopLoadingState()
        return
    }
    if (downloaded.isEmpty() && active.isEmpty()) {
        DesktopMessageState(message = stringResource(Res.string.downloads_empty))
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(active, key = { "active-${it.second}" }) { (item, id, progress) ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text =
                                when (progress.status) {
                                    DownloadStatus.RUNNING ->
                                        stringResource(
                                            Res.string.download_status_running,
                                            progress.progress,
                                        )
                                    DownloadStatus.PAUSED ->
                                        stringResource(
                                            Res.string.download_status_paused,
                                            progress.progress,
                                        )
                                    DownloadStatus.SUCCESSFUL ->
                                        stringResource(Res.string.download_status_completed)
                                    DownloadStatus.FAILED ->
                                        stringResource(Res.string.download_status_failed)
                                    else -> stringResource(Res.string.download_status_pending)
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    if (progress.status == DownloadStatus.RUNNING) {
                                        downloader.pauseDownload(id)
                                    } else {
                                        downloader.resumeDownload(id)
                                    }
                                    reload()
                                }
                            },
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        if (progress.status == DownloadStatus.RUNNING)
                                            Res.drawable.ic_pause
                                        else Res.drawable.ic_play,
                                    ),
                                contentDescription =
                                    stringResource(
                                        if (progress.status == DownloadStatus.RUNNING)
                                            Res.string.download_pause
                                        else Res.string.download_resume,
                                    ),
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    downloader.cancelDownload(item, id)
                                    reload()
                                }
                            },
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_trash),
                                contentDescription = stringResource(Res.string.download_remove),
                            )
                        }
                    }
                }
            }
        }
        items(downloaded, key = { "dl-${it.id}" }) { item ->
            Surface(
                onClick = { onItemClick(item) },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(Res.string.download_status_completed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    OutlinedButton(onClick = { onPlayItem(item) }, shape = CircleShape) {
                        Text(stringResource(Res.string.hero_play))
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopSyncPlayScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_syncplay),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(Res.string.syncplay_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(Res.string.syncplay_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview
@Composable
private fun DesktopSyncPlayPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(modifier = Modifier.size(640.dp, 400.dp)) { DesktopSyncPlayScreen() }
    }
}

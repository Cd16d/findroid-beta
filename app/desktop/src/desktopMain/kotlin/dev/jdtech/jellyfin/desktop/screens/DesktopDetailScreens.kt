package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.desktop.components.DesktopDownloadPresetDialog
import dev.jdtech.jellyfin.desktop.components.DesktopLoadingState
import dev.jdtech.jellyfin.desktop.components.DesktopMediaRow
import dev.jdtech.jellyfin.desktop.components.DesktopMessageState
import dev.jdtech.jellyfin.desktop.components.backdropImage
import dev.jdtech.jellyfin.desktop.components.formatBytesHuman
import dev.jdtech.jellyfin.desktop.components.formatDurationMs
import dev.jdtech.jellyfin.desktop.components.posterImage
import dev.jdtech.jellyfin.desktop.components.posterUrl
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.action_download
import dev.jdtech.jellyfin.desktop.resources.action_favorite
import dev.jdtech.jellyfin.desktop.resources.action_mark_played
import dev.jdtech.jellyfin.desktop.resources.action_mark_unplayed
import dev.jdtech.jellyfin.desktop.resources.action_play
import dev.jdtech.jellyfin.desktop.resources.action_play_remote
import dev.jdtech.jellyfin.desktop.resources.action_resume
import dev.jdtech.jellyfin.desktop.resources.action_trailer
import dev.jdtech.jellyfin.desktop.resources.action_unfavorite
import dev.jdtech.jellyfin.desktop.resources.chapter_fallback
import dev.jdtech.jellyfin.desktop.resources.detail_audio_tracks
import dev.jdtech.jellyfin.desktop.resources.detail_director
import dev.jdtech.jellyfin.desktop.resources.detail_file_size
import dev.jdtech.jellyfin.desktop.resources.detail_source_default
import dev.jdtech.jellyfin.desktop.resources.detail_spoiler_hidden
import dev.jdtech.jellyfin.desktop.resources.detail_subtitle_tracks
import dev.jdtech.jellyfin.desktop.resources.detail_video_tracks
import dev.jdtech.jellyfin.desktop.resources.detail_writers
import dev.jdtech.jellyfin.desktop.resources.download_season
import dev.jdtech.jellyfin.desktop.resources.downloads_status_downloaded
import dev.jdtech.jellyfin.desktop.resources.downloads_status_downloading
import dev.jdtech.jellyfin.desktop.resources.downloads_status_downloading_pct
import dev.jdtech.jellyfin.desktop.resources.downloads_status_paused_short
import dev.jdtech.jellyfin.desktop.resources.episode_code
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_devices
import dev.jdtech.jellyfin.desktop.resources.ic_dolby
import dev.jdtech.jellyfin.desktop.resources.ic_download
import dev.jdtech.jellyfin.desktop.resources.ic_eye_off
import dev.jdtech.jellyfin.desktop.resources.ic_film
import dev.jdtech.jellyfin.desktop.resources.ic_heart
import dev.jdtech.jellyfin.desktop.resources.ic_heart_filled
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_user
import dev.jdtech.jellyfin.desktop.resources.person_movies
import dev.jdtech.jellyfin.desktop.resources.person_shows
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.desktop.resources.runtime_minutes
import dev.jdtech.jellyfin.desktop.resources.section_cast
import dev.jdtech.jellyfin.desktop.resources.section_chapters
import dev.jdtech.jellyfin.desktop.resources.section_episodes
import dev.jdtech.jellyfin.desktop.resources.section_extra_info
import dev.jdtech.jellyfin.desktop.resources.section_next_up
import dev.jdtech.jellyfin.desktop.resources.section_overview
import dev.jdtech.jellyfin.desktop.resources.section_seasons
import dev.jdtech.jellyfin.desktop.resources.section_versions
import dev.jdtech.jellyfin.film.domain.VideoMetadataParser
import dev.jdtech.jellyfin.film.presentation.episode.EpisodeAction
import dev.jdtech.jellyfin.film.presentation.episode.EpisodeViewModel
import dev.jdtech.jellyfin.film.presentation.movie.MovieAction
import dev.jdtech.jellyfin.film.presentation.movie.MovieViewModel
import dev.jdtech.jellyfin.film.presentation.person.PersonViewModel
import dev.jdtech.jellyfin.film.presentation.season.SeasonAction
import dev.jdtech.jellyfin.film.presentation.season.SeasonViewModel
import dev.jdtech.jellyfin.film.presentation.show.ShowAction
import dev.jdtech.jellyfin.film.presentation.show.ShowViewModel
import dev.jdtech.jellyfin.models.AudioChannel
import dev.jdtech.jellyfin.models.AudioCodec
import dev.jdtech.jellyfin.models.DisplayProfile
import dev.jdtech.jellyfin.models.DownloadQualityPresets
import dev.jdtech.jellyfin.models.FindroidChapter
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemPerson
import dev.jdtech.jellyfin.models.FindroidPersonKind
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.Resolution
import dev.jdtech.jellyfin.models.VideoCodec
import dev.jdtech.jellyfin.models.VideoMetadata
import dev.jdtech.jellyfin.models.isDownloaded
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.Downloader
import dev.jdtech.jellyfin.utils.download.DownloadStatus
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toOptimizedImageModel
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private const val TICKS_PER_MINUTE = 600_000_000L
private const val TICKS_PER_MS = 10_000L

/** Returns true when an episode's thumbnail and overview should be masked to avoid spoilers. */
fun shouldHideEpisodeSpoiler(hideEpisodeSpoilers: Boolean, played: Boolean): Boolean =
    hideEpisodeSpoilers && !played

/** Builds ordered technical metadata pill labels (e.g. `4K`, `Vision`, `HEVC`, `TrueHD 7.1`). */
fun extractMetadataBadges(metadata: VideoMetadata): List<String> = buildList {
    metadata.resolution.firstOrNull()?.let { add(it.raw) }
    metadata.displayProfiles.firstOrNull { it != DisplayProfile.SDR }?.let { add(it.raw) }
    metadata.videoCodecs.filterNotNull().firstOrNull()?.let { add(it.raw) }
    val audioCodec = metadata.audioCodecs.filterNotNull().firstOrNull()
    val audioChannel = metadata.audioChannels.firstOrNull()
    val audioBadge = listOfNotNull(audioCodec?.raw, audioChannel?.raw).joinToString(" ").trim()
    if (audioBadge.isNotEmpty()) add(audioBadge)
    if (metadata.isAtmos.any { it }) add("Atmos")
}

private data class DetailDownloadUiState(
    val isDownloaded: Boolean = false,
    val activeStatus: DownloadStatus? = null,
    val progressPct: Int? = null,
)

@Composable
private fun rememberDetailDownloadUiState(
    item: FindroidItem?,
    downloader: Downloader,
    database: ServerDatabaseDao,
    repository: JellyfinRepository,
    trigger: Int,
): DetailDownloadUiState {
    var uiState by remember(item?.id) { mutableStateOf(DetailDownloadUiState()) }
    LaunchedEffect(item?.id, item?.sources, trigger) {
        val current = item ?: return@LaunchedEffect
        val userId = runCatching { repository.getUserId() }.getOrNull()
        val isDbDownloaded =
            if (userId != null) {
                withContext(Dispatchers.IO) {
                    runCatching { database.isItemDownloadedForUser(userId, current.id) }
                        .getOrDefault(false)
                }
            } else {
                false
            }
        while (true) {
            val active =
                withContext(Dispatchers.IO) {
                    runCatching { downloader.getActiveDownloads() }
                        .getOrDefault(emptyList())
                        .firstOrNull { it.first.id == current.id }
                }
            if (active != null) {
                val progress = withContext(Dispatchers.IO) { downloader.getProgress(active.second) }
                val pct =
                    if (progress.totalBytes > 0L) {
                        ((progress.bytesDownloaded * 100L) / progress.totalBytes)
                            .toInt()
                            .coerceIn(0, 100)
                    } else if (progress.progress >= 0) {
                        progress.progress.coerceIn(0, 100)
                    } else {
                        null
                    }
                uiState =
                    DetailDownloadUiState(
                        isDownloaded = false,
                        activeStatus = progress.status,
                        progressPct = pct,
                    )
                delay(750L)
            } else {
                val finalDownloaded =
                    current.isDownloaded() ||
                        (if (userId != null) {
                            withContext(Dispatchers.IO) {
                                runCatching { database.isItemDownloadedForUser(userId, current.id) }
                                    .getOrDefault(isDbDownloaded)
                            }
                        } else {
                            isDbDownloaded
                        })
                uiState = DetailDownloadUiState(isDownloaded = finalDownloaded)
                break
            }
        }
    }
    return uiState
}

@Composable
fun DesktopMovieDetailScreen(
    itemId: Uuid,
    refreshTrigger: Int,
    hasRemoteDevice: Boolean,
    onPlay: (FindroidItem, Long?, String?) -> Unit,
    onPlayRemote: (Uuid, Long) -> Unit,
    onPersonClick: (Uuid) -> Unit,
    onOpenUrl: (String) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    viewModel: MovieViewModel = koinViewModel(key = "movie-$itemId"),
    downloader: Downloader = koinInject(),
    database: ServerDatabaseDao = koinInject(),
    repository: JellyfinRepository = koinInject(),
    appPreferences: AppPreferences = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var selectedSourceIndex by remember(itemId) { mutableIntStateOf(0) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var downloadTrigger by remember(itemId) { mutableIntStateOf(0) }

    LaunchedEffect(itemId, refreshTrigger) {
        viewModel.loadMovie(itemId)
    }

    val item = state.movie
    val downloadUiState =
        rememberDetailDownloadUiState(
            item = item,
            downloader = downloader,
            database = database,
            repository = repository,
            trigger = downloadTrigger + refreshTrigger,
        )
    if (item == null) {
        if (state.error != null) {
            DesktopMessageState(
                message = state.error?.message ?: stringResource(Res.string.retry),
                actionLabel = stringResource(Res.string.retry),
                onAction = { viewModel.loadMovie(itemId) },
            )
        } else {
            DesktopLoadingState()
        }
        return
    }

    val safeSourceIdx = selectedSourceIndex.coerceIn(0, (item.sources.size - 1).coerceAtLeast(0))
    val selectedSource = item.sources.getOrNull(safeSourceIdx)
    val activeMetadata by
        produceState(
            initialValue = if (safeSourceIdx == 0) state.videoMetadata else null,
            selectedSource?.id,
            state.videoMetadata,
        ) {
            value =
                if (safeSourceIdx == 0 && state.videoMetadata != null) {
                    state.videoMetadata
                } else {
                    selectedSource?.let { VideoMetadataParser.parse(it) }
                }
        }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item("header") {
            DetailBackdropHeader(
                item = item,
                meta =
                    listOfNotNull(
                            item.productionYear?.toString(),
                            item.officialRating,
                            (item.runtimeTicks / TICKS_PER_MINUTE)
                                .takeIf { it > 0 }
                                ?.let {
                                    stringResource(Res.string.runtime_minutes, it.toInt())
                                },
                        )
                        .joinToString(" • "),
                hasRemoteDevice = hasRemoteDevice,
                trailerUrl = item.trailer,
                onPlay = { onPlay(item, null, selectedSource?.id) },
                onPlayRemote = { onPlayRemote(item.id, item.playbackPositionTicks / TICKS_PER_MS) },
                onOpenTrailer = onOpenUrl,
                downloadState = downloadUiState,
                onDownload = {
                    if (downloadUiState.activeStatus != null || downloadUiState.isDownloaded) {
                        onOpenDownloads()
                    } else if (appPreferences.getValue(appPreferences.askPresetBeforeDownload)) {
                        showPresetDialog = true
                    } else {
                        val presetId =
                            appPreferences.getValue(appPreferences.defaultTranscodePresetId)
                        scope.launch {
                            downloader.downloadItem(
                                item = item,
                                sourceId = selectedSource?.id,
                                presetId = presetId,
                            )
                            downloadTrigger++
                        }
                    }
                },
                onToggleFavorite = {
                    viewModel.onAction(
                        if (item.favorite) MovieAction.UnmarkAsFavorite
                        else MovieAction.MarkAsFavorite,
                    )
                },
                onTogglePlayed = {
                    viewModel.onAction(
                        if (item.played) MovieAction.UnmarkAsPlayed else MovieAction.MarkAsPlayed,
                    )
                },
            )
        }
        activeMetadata?.let { metadata ->
            item("badges") {
                DesktopVideoMetadataBar(
                    metadata = metadata,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
        }
        if (item.sources.size > 1) {
            item("sources") {
                DesktopSourceSelectorRow(
                    sources = item.sources,
                    selectedIndex = safeSourceIdx,
                    onSelect = { selectedSourceIndex = it },
                )
            }
        }
        if (item.overview.isNotBlank()) {
            item("overview") { OverviewSection(item.overview) }
        }
        if (state.director != null || state.writers.isNotEmpty() || item.genres.isNotEmpty()) {
            item("credits") {
                DesktopCreditsRow(
                    director = state.director,
                    writers = state.writers,
                    genres = item.genres,
                    onPersonClick = onPersonClick,
                )
            }
        }
        if (item.chapters.isNotEmpty()) {
            item("chapters") {
                DesktopChaptersRow(
                    chapters = item.chapters,
                    onChapterClick = { posTicks ->
                        onPlay(item, posTicks, selectedSource?.id)
                    },
                )
            }
        }
        if (state.displayExtraInfo) {
            activeMetadata?.let { metadata ->
                item("extra_info") {
                    DesktopExtraInfoCard(
                        metadata = metadata,
                        sourceName = selectedSource?.name,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
            }
        }
        if (state.actors.isNotEmpty()) {
            item("cast") { CastSection(state.actors, onPersonClick) }
        }
    }

    if (showPresetDialog) {
        DesktopDownloadPresetDialog(
            itemTitle = item.name,
            runtimeTicks = item.runtimeTicks,
            originalSizeBytes = selectedSource?.size ?: 0L,
            presets = DownloadQualityPresets.loadPresets(appPreferences),
            initialPresetId = appPreferences.getValue(appPreferences.defaultTranscodePresetId),
            onConfirm = { chosenPresetId, rememberDefault ->
                showPresetDialog = false
                if (rememberDefault) {
                    appPreferences.setValue(appPreferences.defaultTranscodePresetId, chosenPresetId)
                }
                scope.launch {
                    downloader.downloadItem(
                        item = item,
                        sourceId = selectedSource?.id,
                        presetId = chosenPresetId,
                    )
                    downloadTrigger++
                }
            },
            onDismiss = { showPresetDialog = false },
        )
    }
}

@Composable
fun DesktopShowDetailScreen(
    itemId: Uuid,
    refreshTrigger: Int,
    onSeasonClick: (Uuid, Uuid, String) -> Unit,
    onPersonClick: (Uuid) -> Unit,
    onItemClick: (FindroidItem) -> Unit,
    onPlayEpisode: (FindroidItem) -> Unit = onItemClick,
    onOpenUrl: (String) -> Unit = {},
    viewModel: ShowViewModel = koinViewModel(key = "show-$itemId"),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(itemId, refreshTrigger) {
        viewModel.loadShow(itemId)
    }

    val item = state.show
    if (item == null) {
        if (state.error != null) {
            DesktopMessageState(
                message = state.error?.message ?: stringResource(Res.string.retry),
                actionLabel = stringResource(Res.string.retry),
                onAction = { viewModel.loadShow(itemId) },
            )
        } else {
            DesktopLoadingState()
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item("header") {
            DetailBackdropHeader(
                item = item,
                meta =
                    listOfNotNull(item.productionYear?.toString(), item.officialRating)
                        .joinToString(" • "),
                hasRemoteDevice = false,
                trailerUrl = item.trailer,
                onPlay = {
                    state.nextUp?.let { onPlayEpisode(it) }
                        ?: state.seasons.firstOrNull()?.let {
                            onSeasonClick(item.id, it.id, it.name)
                        }
                },
                onPlayRemote = {},
                onOpenTrailer = onOpenUrl,
                onDownload = null,
                onToggleFavorite = {
                    viewModel.onAction(
                        if (item.favorite) ShowAction.UnmarkAsFavorite
                        else ShowAction.MarkAsFavorite,
                    )
                },
                onTogglePlayed = {
                    viewModel.onAction(
                        if (item.played) ShowAction.UnmarkAsPlayed else ShowAction.MarkAsPlayed,
                    )
                },
            )
        }
        if (item.overview.isNotBlank()) {
            item("overview") { OverviewSection(item.overview) }
        }
        if (state.director != null || state.writers.isNotEmpty() || item.genres.isNotEmpty()) {
            item("credits") {
                DesktopCreditsRow(
                    director = state.director,
                    writers = state.writers,
                    genres = item.genres,
                    onPersonClick = onPersonClick,
                )
            }
        }
        state.nextUp?.let { nextUp ->
            item("next_up") {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.section_next_up),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    DesktopEpisodeCardRow(
                        episode = nextUp,
                        hideSpoiler =
                            shouldHideEpisodeSpoiler(state.hideEpisodeSpoilers, nextUp.played),
                        onClick = { onItemClick(nextUp) },
                        onPlay = { onPlayEpisode(nextUp) },
                    )
                }
            }
        }
        if (state.seasons.isNotEmpty()) {
            item("seasons") {
                DesktopMediaRow(
                    title = stringResource(Res.string.section_seasons),
                    items = state.seasons,
                    onItemClick = { s -> onSeasonClick(item.id, s.id, s.name) },
                )
            }
        }
        if (state.actors.isNotEmpty()) {
            item("cast") { CastSection(state.actors, onPersonClick) }
        }
    }
}

@Composable
fun DesktopSeasonDetailScreen(
    seriesId: Uuid,
    seasonId: Uuid,
    title: String,
    refreshTrigger: Int,
    onEpisodeClick: (FindroidEpisode) -> Unit,
    onPlayEpisode: (FindroidEpisode) -> Unit,
    viewModel: SeasonViewModel = koinViewModel(key = "season-$seasonId"),
    downloader: Downloader = koinInject(),
    appPreferences: AppPreferences = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var showPresetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(seriesId, seasonId, refreshTrigger) {
        viewModel.loadSeason(seasonId)
    }

    val season = state.season
    if (season == null && state.episodes.isEmpty()) {
        if (state.error != null) {
            DesktopMessageState(
                message = state.error?.message ?: stringResource(Res.string.retry),
                actionLabel = stringResource(Res.string.retry),
                onAction = { viewModel.loadSeason(seasonId) },
            )
        } else {
            DesktopLoadingState()
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("title") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text =
                        title.ifBlank {
                            season?.name ?: stringResource(Res.string.section_episodes)
                        },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (season != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.episodes.any { it.canDownload && !it.missing }) {
                            FilledTonalButton(
                                onClick = {
                                    if (
                                        appPreferences.getValue(
                                            appPreferences.askPresetBeforeDownload,
                                        )
                                    ) {
                                        showPresetDialog = true
                                    } else {
                                        val presetId =
                                            appPreferences.getValue(
                                                appPreferences.defaultTranscodePresetId,
                                            )
                                        scope.launch {
                                            state.episodes
                                                .filter { it.canDownload && !it.missing }
                                                .forEach { ep ->
                                                    downloader.downloadItem(
                                                        ep,
                                                        presetId = presetId,
                                                    )
                                                }
                                        }
                                    }
                                },
                                shape = CircleShape,
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_download),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(Res.string.download_season))
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.onAction(
                                    if (season.favorite) SeasonAction.UnmarkAsFavorite
                                    else SeasonAction.MarkAsFavorite,
                                )
                            },
                            shape = CircleShape,
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        if (season.favorite) Res.drawable.ic_heart_filled
                                        else Res.drawable.ic_heart,
                                    ),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    if (season.favorite) Res.string.action_unfavorite
                                    else Res.string.action_favorite,
                                ),
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.onAction(
                                    if (season.played) SeasonAction.UnmarkAsPlayed
                                    else SeasonAction.MarkAsPlayed,
                                )
                            },
                            shape = CircleShape,
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(
                                    if (season.played) Res.string.action_mark_unplayed
                                    else Res.string.action_mark_played,
                                ),
                            )
                        }
                    }
                }
            }
        }
        items(state.episodes, key = { it.id.toString() }) { ep ->
            DesktopEpisodeCardRow(
                episode = ep,
                hideSpoiler = shouldHideEpisodeSpoiler(state.hideEpisodeSpoilers, ep.played),
                onClick = { onEpisodeClick(ep) },
                onPlay = { onPlayEpisode(ep) },
            )
        }
    }

    if (showPresetDialog) {
        val downloadable = state.episodes.filter { it.canDownload && !it.missing }
        DesktopDownloadPresetDialog(
            itemTitle = title.ifBlank { season?.name.orEmpty() },
            runtimeTicks = downloadable.sumOf { it.runtimeTicks },
            originalSizeBytes = downloadable.sumOf { it.sources.firstOrNull()?.size ?: 0L },
            presets = DownloadQualityPresets.loadPresets(appPreferences),
            initialPresetId = appPreferences.getValue(appPreferences.defaultTranscodePresetId),
            onConfirm = { chosenPresetId, rememberDefault ->
                showPresetDialog = false
                if (rememberDefault) {
                    appPreferences.setValue(appPreferences.defaultTranscodePresetId, chosenPresetId)
                }
                scope.launch {
                    downloadable.forEach { ep ->
                        downloader.downloadItem(ep, presetId = chosenPresetId)
                    }
                }
            },
            onDismiss = { showPresetDialog = false },
        )
    }
}

@Composable
private fun DesktopEpisodeCardRow(
    episode: FindroidEpisode,
    hideSpoiler: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.width(160.dp).aspectRatio(16f / 9f),
            ) {
                val epImage = episode.backdropImage()
                val url = epImage?.uri.toOptimizedImageModel(widthDp = 160.dp, heightDp = 90.dp)
                val blurPlaceholder =
                    remember(epImage?.blurHash) {
                        epImage?.blurHash.toBlurHashPainter(width = 64, height = 36)
                    }
                if (url != null && !hideSpoiler) {
                    AsyncImage(
                        model = url,
                        contentDescription = episode.name,
                        placeholder = blurPlaceholder,
                        error = blurPlaceholder,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter =
                                painterResource(
                                    if (hideSpoiler) Res.drawable.ic_eye_off
                                    else Res.drawable.ic_film,
                                ),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            Res.string.episode_code,
                            episode.parentIndexNumber.toString().padStart(2, '0'),
                            episode.indexNumber.toString().padStart(2, '0'),
                        ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = episode.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val desc =
                    if (hideSpoiler) stringResource(Res.string.detail_spoiler_hidden)
                    else episode.overview
                if (desc.isNotBlank()) {
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FilledTonalButton(onClick = onPlay, shape = CircleShape) {
                Icon(
                    painter = painterResource(Res.drawable.ic_play),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(Res.string.action_play))
            }
        }
    }
}

@Composable
fun DesktopEpisodeDetailScreen(
    itemId: Uuid,
    refreshTrigger: Int,
    hasRemoteDevice: Boolean,
    onPlay: (FindroidItem, Long?, String?) -> Unit,
    onPlayRemote: (Uuid, Long) -> Unit,
    onPersonClick: (Uuid) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    viewModel: EpisodeViewModel = koinViewModel(key = "episode-$itemId"),
    downloader: Downloader = koinInject(),
    database: ServerDatabaseDao = koinInject(),
    repository: JellyfinRepository = koinInject(),
    appPreferences: AppPreferences = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var selectedSourceIndex by remember(itemId) { mutableIntStateOf(0) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var downloadTrigger by remember(itemId) { mutableIntStateOf(0) }

    LaunchedEffect(itemId, refreshTrigger) {
        viewModel.loadEpisode(itemId)
    }

    val item = state.episode
    val downloadUiState =
        rememberDetailDownloadUiState(
            item = item,
            downloader = downloader,
            database = database,
            repository = repository,
            trigger = downloadTrigger + refreshTrigger,
        )
    if (item == null) {
        if (state.error != null) {
            DesktopMessageState(
                message = state.error?.message ?: stringResource(Res.string.retry),
                actionLabel = stringResource(Res.string.retry),
                onAction = { viewModel.loadEpisode(itemId) },
            )
        } else {
            DesktopLoadingState()
        }
        return
    }

    val hideSpoiler = shouldHideEpisodeSpoiler(state.hideEpisodeSpoilers, item.played)
    val safeSourceIdx = selectedSourceIndex.coerceIn(0, (item.sources.size - 1).coerceAtLeast(0))
    val selectedSource = item.sources.getOrNull(safeSourceIdx)
    val activeMetadata by
        produceState(
            initialValue = if (safeSourceIdx == 0) state.videoMetadata else null,
            selectedSource?.id,
            state.videoMetadata,
        ) {
            value =
                if (safeSourceIdx == 0 && state.videoMetadata != null) {
                    state.videoMetadata
                } else {
                    selectedSource?.let { VideoMetadataParser.parse(it) }
                }
        }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item("header") {
            DetailBackdropHeader(
                item = item,
                meta =
                    "${item.seriesName} • ${stringResource(Res.string.episode_code, item.parentIndexNumber.toString().padStart(2, '0'), item.indexNumber.toString().padStart(2, '0'))}",
                hasRemoteDevice = hasRemoteDevice,
                hideBackdrop = hideSpoiler,
                trailerUrl = null,
                onPlay = { onPlay(item, null, selectedSource?.id) },
                onPlayRemote = { onPlayRemote(item.id, item.playbackPositionTicks / TICKS_PER_MS) },
                onOpenTrailer = {},
                downloadState = downloadUiState,
                onDownload = {
                    if (downloadUiState.activeStatus != null || downloadUiState.isDownloaded) {
                        onOpenDownloads()
                    } else if (appPreferences.getValue(appPreferences.askPresetBeforeDownload)) {
                        showPresetDialog = true
                    } else {
                        val presetId =
                            appPreferences.getValue(appPreferences.defaultTranscodePresetId)
                        scope.launch {
                            downloader.downloadItem(
                                item = item,
                                sourceId = selectedSource?.id,
                                presetId = presetId,
                            )
                            downloadTrigger++
                        }
                    }
                },
                onToggleFavorite = {
                    viewModel.onAction(
                        if (item.favorite) EpisodeAction.UnmarkAsFavorite
                        else EpisodeAction.MarkAsFavorite,
                    )
                },
                onTogglePlayed = {
                    viewModel.onAction(
                        if (item.played) EpisodeAction.UnmarkAsPlayed
                        else EpisodeAction.MarkAsPlayed,
                    )
                },
            )
        }
        activeMetadata?.let { metadata ->
            item("badges") {
                DesktopVideoMetadataBar(
                    metadata = metadata,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
        }
        if (item.sources.size > 1) {
            item("sources") {
                DesktopSourceSelectorRow(
                    sources = item.sources,
                    selectedIndex = safeSourceIdx,
                    onSelect = { selectedSourceIndex = it },
                )
            }
        }
        item("overview") {
            OverviewSection(
                if (hideSpoiler) stringResource(Res.string.detail_spoiler_hidden)
                else item.overview.ifBlank { "" },
            )
        }
        if (item.chapters.isNotEmpty() && !hideSpoiler) {
            item("chapters") {
                DesktopChaptersRow(
                    chapters = item.chapters,
                    onChapterClick = { posTicks ->
                        onPlay(item, posTicks, selectedSource?.id)
                    },
                )
            }
        }
        if (state.displayExtraInfo) {
            activeMetadata?.let { metadata ->
                item("extra_info") {
                    DesktopExtraInfoCard(
                        metadata = metadata,
                        sourceName = selectedSource?.name,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                }
            }
        }
        if (state.actors.isNotEmpty()) {
            item("cast") { CastSection(state.actors, onPersonClick) }
        }
    }

    if (showPresetDialog) {
        DesktopDownloadPresetDialog(
            itemTitle = item.name,
            runtimeTicks = item.runtimeTicks,
            originalSizeBytes = selectedSource?.size ?: 0L,
            presets = DownloadQualityPresets.loadPresets(appPreferences),
            initialPresetId = appPreferences.getValue(appPreferences.defaultTranscodePresetId),
            onConfirm = { chosenPresetId, rememberDefault ->
                showPresetDialog = false
                if (rememberDefault) {
                    appPreferences.setValue(appPreferences.defaultTranscodePresetId, chosenPresetId)
                }
                scope.launch {
                    downloader.downloadItem(
                        item = item,
                        sourceId = selectedSource?.id,
                        presetId = chosenPresetId,
                    )
                    downloadTrigger++
                }
            },
            onDismiss = { showPresetDialog = false },
        )
    }
}

@Composable
fun DesktopPersonDetailScreen(
    personId: Uuid,
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    viewModel: PersonViewModel = koinViewModel(key = "person-$personId"),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(personId, refreshTrigger) {
        viewModel.loadPerson(personId)
    }

    val p = state.person
    if (p == null) {
        if (state.error != null) {
            DesktopMessageState(
                message = state.error?.message ?: stringResource(Res.string.retry),
                actionLabel = stringResource(Res.string.retry),
                onAction = { viewModel.loadPerson(personId) },
            )
        } else {
            DesktopLoadingState()
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item("bio") {
            Row(
                modifier = Modifier.padding(start = 44.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top,
            ) {
                val personImg = p.images.primary
                val personImageUrl =
                    personImg?.uri.toOptimizedImageModel(widthDp = 180.dp, heightDp = 270.dp)
                val personBlur =
                    remember(personImg?.blurHash) {
                        personImg?.blurHash.toBlurHashPainter(width = 36, height = 54)
                    }
                Box(
                    modifier =
                        Modifier.width(180.dp)
                            .height(270.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_user),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(56.dp),
                    )
                    if (personImageUrl != null || personBlur != null) {
                        AsyncImage(
                            model = personImageUrl,
                            contentDescription = p.name,
                            placeholder = personBlur,
                            error = personBlur,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        p.name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (p.overview.isNotBlank()) {
                        Text(
                            p.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (state.starredInMovies.isNotEmpty()) {
            item("movies") {
                DesktopMediaRow(
                    title = stringResource(Res.string.person_movies),
                    items = state.starredInMovies,
                    onItemClick = onItemClick,
                )
            }
        }
        if (state.starredInShows.isNotEmpty()) {
            item("shows") {
                DesktopMediaRow(
                    title = stringResource(Res.string.person_shows),
                    items = state.starredInShows,
                    onItemClick = onItemClick,
                )
            }
        }
    }
}

@Composable
private fun DetailBackdropHeader(
    item: FindroidItem,
    meta: String,
    hasRemoteDevice: Boolean,
    hideBackdrop: Boolean = false,
    trailerUrl: String? = null,
    onPlay: () -> Unit,
    onPlayRemote: () -> Unit,
    onOpenTrailer: (String) -> Unit = {},
    downloadState: DetailDownloadUiState = DetailDownloadUiState(),
    onDownload: (() -> Unit)?,
    onToggleFavorite: () -> Unit,
    onTogglePlayed: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
        if (!hideBackdrop) {
            val backdropImg = item.backdropImage()
            val backdropOptimized =
                backdropImg?.uri.toOptimizedImageModel(widthDp = 1280.dp, heightDp = 340.dp)
            val backdropBlur =
                remember(backdropImg?.blurHash) {
                    backdropImg?.blurHash.toBlurHashPainter(width = 64, height = 36)
                }
            if (backdropOptimized != null || backdropBlur != null) {
                AsyncImage(
                    model = backdropOptimized,
                    contentDescription = item.name,
                    placeholder = backdropBlur,
                    error = backdropBlur,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                            1f to MaterialTheme.colorScheme.surface,
                        ),
                    ),
        )
        Row(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(24.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item
                .posterImage()
                ?.takeIf { !hideBackdrop && (it.uri != null || it.blurHash != null) }
                ?.let { posterImg ->
                    val posterUrl =
                        posterImg.uri.toOptimizedImageModel(widthDp = 140.dp, heightDp = 210.dp)
                    val posterBlur =
                        remember(posterImg.blurHash) {
                            posterImg.blurHash.toBlurHashPainter(width = 36, height = 54)
                        }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        shadowElevation = 8.dp,
                        modifier = Modifier.width(140.dp).aspectRatio(2f / 3f),
                    ) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = item.name,
                            placeholder = posterBlur,
                            error = posterBlur,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onPlay, shape = CircleShape) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_play),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            stringResource(
                                if (item.playbackPositionTicks > 0L && !item.played)
                                    Res.string.action_resume
                                else Res.string.action_play,
                            ),
                        )
                    }
                    if (!trailerUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onOpenTrailer(trailerUrl) },
                            shape = CircleShape,
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_film),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(Res.string.action_trailer))
                        }
                    }
                    if (hasRemoteDevice) {
                        FilledTonalButton(onClick = onPlayRemote, shape = CircleShape) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_devices),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(Res.string.action_play_remote))
                        }
                    }
                    if (onDownload != null) {
                        val isBusy = downloadState.activeStatus != null
                        val label =
                            when {
                                downloadState.activeStatus == DownloadStatus.PAUSED ->
                                    stringResource(Res.string.downloads_status_paused_short)
                                isBusy && downloadState.progressPct != null ->
                                    stringResource(
                                        Res.string.downloads_status_downloading_pct,
                                        downloadState.progressPct,
                                    )
                                isBusy -> stringResource(Res.string.downloads_status_downloading)
                                downloadState.isDownloaded ->
                                    stringResource(Res.string.downloads_status_downloaded)
                                else -> stringResource(Res.string.action_download)
                            }
                        OutlinedButton(onClick = onDownload, shape = CircleShape) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    painter =
                                        painterResource(
                                            if (downloadState.isDownloaded) Res.drawable.ic_check
                                            else Res.drawable.ic_download,
                                        ),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                    OutlinedButton(onClick = onToggleFavorite, shape = CircleShape) {
                        Icon(
                            painter =
                                painterResource(
                                    if (item.favorite) Res.drawable.ic_heart_filled
                                    else Res.drawable.ic_heart,
                                ),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(
                                if (item.favorite) Res.string.action_unfavorite
                                else Res.string.action_favorite,
                            ),
                        )
                    }
                    OutlinedButton(onClick = onTogglePlayed, shape = CircleShape) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(
                                if (item.played) Res.string.action_mark_unplayed
                                else Res.string.action_mark_played,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopVideoMetadataBar(
    metadata: VideoMetadata,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        metadata.resolution.firstOrNull()?.let { res ->
            DesktopVideoMetadataChip(text = res.raw)
        }
        metadata.videoCodecs.firstOrNull()?.let { codec ->
            DesktopVideoMetadataChip(text = codec.raw)
        }
        metadata.displayProfiles.firstOrNull()?.let { profile ->
            DesktopVideoMetadataChip(
                text = profile.raw,
                hasDolbyIcon = profile == DisplayProfile.DOLBY_VISION,
            )
        }
        metadata.audioCodecs.firstOrNull()?.let { codec ->
            DesktopVideoMetadataChip(
                text = codec.raw,
                hasDolbyIcon =
                    codec == AudioCodec.AC3 ||
                        codec == AudioCodec.EAC3 ||
                        codec == AudioCodec.TRUEHD,
            )
        }
        metadata.audioChannels.firstOrNull()?.let { ch ->
            DesktopVideoMetadataChip(text = ch.raw)
        }
    }
}

@Composable
private fun DesktopVideoMetadataChip(
    text: String,
    hasDolbyIcon: Boolean = false,
) {
    Row(
        modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasDolbyIcon) {
            Icon(
                painter = painterResource(Res.drawable.ic_dolby),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(width = 16.dp, height = 11.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun DesktopSourceSelectorRow(
    sources: List<FindroidSource>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(Res.string.section_versions),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(sources) { index, source ->
                FilterChip(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    label = {
                        Text(
                            source.name.ifBlank {
                                stringResource(Res.string.detail_source_default, index + 1)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    shape = CircleShape,
                )
            }
        }
    }
}

@Composable
fun DesktopChaptersRow(
    chapters: List<FindroidChapter>,
    onChapterClick: (Long) -> Unit,
) {
    Column(
        modifier = Modifier.padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(Res.string.section_chapters),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(chapters) { index, chapter ->
                Surface(
                    onClick = { onChapterClick(chapter.startPosition) },
                    shape = CentralShapes.MediumCard,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.width(196.dp),
                ) {
                    Column {
                        Box(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!chapter.imageUri.isNullOrBlank()) {
                                val chapterUrl =
                                    chapter.imageUri.toOptimizedImageModel(
                                        widthDp = 196.dp,
                                        heightDp = 110.dp,
                                    )
                                AsyncImage(
                                    model = chapterUrl,
                                    contentDescription = chapter.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_film),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.72f),
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                            ) {
                                Text(
                                    text = formatDurationMs(chapter.startPosition),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text =
                                chapter.name?.takeIf { it.isNotBlank() }
                                    ?: stringResource(Res.string.chapter_fallback, index + 1),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopExtraInfoCard(
    metadata: VideoMetadata,
    sourceName: String?,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_info),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(Res.string.section_extra_info),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (!sourceName.isNullOrBlank()) {
                    Text(
                        text = sourceName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (metadata.size > 0L) {
                    ExtraInfoRow(stringResource(Res.string.detail_file_size)) {
                        Text(
                            text = formatBytesHuman(metadata.size),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (metadata.videoTracks.isNotEmpty()) {
                    ExtraInfoRow(stringResource(Res.string.detail_video_tracks)) {
                        metadata.videoTracks.forEach { track ->
                            Text(
                                text = track,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                }
                if (metadata.audioTracks.isNotEmpty()) {
                    ExtraInfoRow(stringResource(Res.string.detail_audio_tracks)) {
                        metadata.audioTracks.forEach { track ->
                            Text(
                                text = track,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                }
                if (metadata.subtitleTracks.isNotEmpty()) {
                    ExtraInfoRow(stringResource(Res.string.detail_subtitle_tracks)) {
                        metadata.subtitleTracks.forEach { track ->
                            Text(
                                text = track,
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtraInfoRow(
    label: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Start,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(horizontalAlignment = Alignment.End) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopCreditsRow(
    director: FindroidItemPerson?,
    writers: List<FindroidItemPerson>,
    genres: List<String>,
    onPersonClick: (Uuid) -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        director?.let { d ->
            Text(
                text = stringResource(Res.string.detail_director, d.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { onPersonClick(d.id) },
            )
        }
        if (writers.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.detail_writers, writers.joinToString { it.name }),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (genres.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                genres.forEach { genre ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = genre,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewSection(overview: String) {
    if (overview.isBlank()) return
    Column(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(Res.string.section_overview),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = overview,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CastSection(people: List<FindroidItemPerson>, onPersonClick: (Uuid) -> Unit) {
    Column(
        modifier = Modifier.padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(Res.string.section_cast),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(people, key = { "${it.id}-${it.role}" }) { person ->
                val personImageUrl =
                    person.image.uri.toOptimizedImageModel(widthDp = 110.dp, heightDp = 160.dp)
                val personBlur =
                    remember(person.image.blurHash) {
                        person.image.blurHash.toBlurHashPainter(width = 36, height = 54)
                    }
                Column(
                    modifier =
                        Modifier.width(110.dp).clip(RoundedCornerShape(12.dp)).clickable {
                            onPersonClick(person.id)
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_user),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(44.dp),
                        )
                        if (personImageUrl != null || personBlur != null) {
                            AsyncImage(
                                model = personImageUrl,
                                contentDescription = person.name,
                                placeholder = personBlur,
                                error = personBlur,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = person.role,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopDetailMetadataPreview() {
    val sampleMeta =
        VideoMetadata(
            size = 18_500_000_000L,
            videoTracks = listOf("4K HEVC Dolby Vision"),
            audioTracks = listOf("English TrueHD 7.1 Atmos", "Italian EAC3 5.1"),
            subtitleTracks = listOf("English", "Italian"),
            resolution = listOf(Resolution.UHD),
            videoCodecs = listOf(VideoCodec.HEVC),
            displayProfiles = listOf(DisplayProfile.DOLBY_VISION),
            audioChannels = listOf(AudioChannel.CH_7_1),
            audioCodecs = listOf(AudioCodec.TRUEHD),
            isAtmos = listOf(true),
        )
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DesktopVideoMetadataBar(metadata = sampleMeta)
                DesktopExtraInfoCard(metadata = sampleMeta, sourceName = "4K Remux.mkv")
            }
        }
    }
}

@Preview
@Composable
private fun DesktopDetailPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface { OverviewSection("A sample overview paragraph for desktop detail screens.") }
    }
}

@Preview
@Composable
private fun DesktopCastSectionPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            CastSection(
                people =
                    listOf(
                        FindroidItemPerson(
                            id = Uuid.parse("00000000-0000-0000-0000-000000000010"),
                            name = "Matthew McConaughey",
                            type = FindroidPersonKind.ACTOR,
                            role = "Cooper",
                            image =
                                dev.jdtech.jellyfin.models.FindroidItemPersonImage(
                                    uri = null,
                                    blurHash = "LEHV6nWB2yk8pyo0adR*.7kCMdnj",
                                ),
                        ),
                        FindroidItemPerson(
                            id = Uuid.parse("00000000-0000-0000-0000-000000000011"),
                            name = "Anne Hathaway",
                            type = FindroidPersonKind.ACTOR,
                            role = "Brand",
                            image =
                                dev.jdtech.jellyfin.models.FindroidItemPersonImage(
                                    uri = null,
                                    blurHash = null,
                                ),
                        ),
                    ),
                onPersonClick = {},
            )
        }
    }
}

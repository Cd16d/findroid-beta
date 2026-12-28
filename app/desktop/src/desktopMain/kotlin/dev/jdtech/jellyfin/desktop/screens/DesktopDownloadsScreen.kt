package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.downloader.DownloadSpeedTracker
import dev.jdtech.jellyfin.core.presentation.downloader.formatStableEta
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.desktop.components.DesktopLoadingState
import dev.jdtech.jellyfin.desktop.components.DesktopMessageState
import dev.jdtech.jellyfin.desktop.components.backdropImage
import dev.jdtech.jellyfin.desktop.components.computeDirectorySizeBytes
import dev.jdtech.jellyfin.desktop.components.formatBytesHuman
import dev.jdtech.jellyfin.desktop.components.posterImage
import dev.jdtech.jellyfin.desktop.components.progressFraction
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.delete
import dev.jdtech.jellyfin.desktop.resources.download_pause
import dev.jdtech.jellyfin.desktop.resources.download_remove
import dev.jdtech.jellyfin.desktop.resources.download_resume
import dev.jdtech.jellyfin.desktop.resources.download_status_failed
import dev.jdtech.jellyfin.desktop.resources.download_status_paused
import dev.jdtech.jellyfin.desktop.resources.download_status_pending
import dev.jdtech.jellyfin.desktop.resources.download_status_running
import dev.jdtech.jellyfin.desktop.resources.downloads_cancel_confirm_desc
import dev.jdtech.jellyfin.desktop.resources.downloads_cancel_confirm_title
import dev.jdtech.jellyfin.desktop.resources.downloads_delete_batch_confirm_desc
import dev.jdtech.jellyfin.desktop.resources.downloads_delete_batch_confirm_title
import dev.jdtech.jellyfin.desktop.resources.downloads_delete_confirm_desc
import dev.jdtech.jellyfin.desktop.resources.downloads_delete_confirm_title
import dev.jdtech.jellyfin.desktop.resources.downloads_delete_download
import dev.jdtech.jellyfin.desktop.resources.downloads_delete_selected
import dev.jdtech.jellyfin.desktop.resources.downloads_empty
import dev.jdtech.jellyfin.desktop.resources.downloads_episode_single
import dev.jdtech.jellyfin.desktop.resources.downloads_episodes_plural
import dev.jdtech.jellyfin.desktop.resources.downloads_in_progress_bytes
import dev.jdtech.jellyfin.desktop.resources.downloads_no_episodes_for_show
import dev.jdtech.jellyfin.desktop.resources.downloads_open_folder
import dev.jdtech.jellyfin.desktop.resources.downloads_paused_bytes
import dev.jdtech.jellyfin.desktop.resources.downloads_season_header
import dev.jdtech.jellyfin.desktop.resources.downloads_section_active
import dev.jdtech.jellyfin.desktop.resources.downloads_section_count_size
import dev.jdtech.jellyfin.desktop.resources.downloads_section_movies
import dev.jdtech.jellyfin.desktop.resources.downloads_section_shows
import dev.jdtech.jellyfin.desktop.resources.downloads_select_all
import dev.jdtech.jellyfin.desktop.resources.downloads_select_mode
import dev.jdtech.jellyfin.desktop.resources.downloads_selected_count
import dev.jdtech.jellyfin.desktop.resources.downloads_show_delete_confirm_desc
import dev.jdtech.jellyfin.desktop.resources.downloads_specials_header
import dev.jdtech.jellyfin.desktop.resources.downloads_speed_eta
import dev.jdtech.jellyfin.desktop.resources.downloads_speed_only
import dev.jdtech.jellyfin.desktop.resources.downloads_status_downloaded
import dev.jdtech.jellyfin.desktop.resources.downloads_storage_bullet
import dev.jdtech.jellyfin.desktop.resources.downloads_storage_title
import dev.jdtech.jellyfin.desktop.resources.downloads_title
import dev.jdtech.jellyfin.desktop.resources.episode_code
import dev.jdtech.jellyfin.desktop.resources.hero_play
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_right
import dev.jdtech.jellyfin.desktop.resources.ic_external_link
import dev.jdtech.jellyfin.desktop.resources.ic_eye_off
import dev.jdtech.jellyfin.desktop.resources.ic_film
import dev.jdtech.jellyfin.desktop.resources.ic_hard_drive
import dev.jdtech.jellyfin.desktop.resources.ic_pause
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_trash
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.models.diskSize
import dev.jdtech.jellyfin.models.formatDuration
import dev.jdtech.jellyfin.models.formatSeasonRanges
import dev.jdtech.jellyfin.models.toFindroidEpisode
import dev.jdtech.jellyfin.models.toFindroidMovie
import dev.jdtech.jellyfin.models.toFindroidShow
import dev.jdtech.jellyfin.models.totalDiskSize
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.Downloader
import dev.jdtech.jellyfin.utils.download.DownloadStatus
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toOptimizedImageModel
import java.awt.Desktop
import java.io.File
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject

private const val DOWNLOADS_LOG_TAG = "DesktopDownloads"
private const val ACTIVE_POLL_INTERVAL_MS = 750L

private val fallbackEmptySource =
    FindroidSource(
        id = "",
        name = "",
        type = FindroidSourceType.LOCAL,
        path = "",
        size = 0L,
        mediaStreams = emptyList(),
    )

data class DownloadedSeasonGroup(
    val seasonId: Uuid,
    val seasonNumber: Int,
    val episodes: List<FindroidEpisode>,
)

data class DownloadedShowGroup(
    val seriesId: Uuid,
    val seriesName: String,
    val posterUrl: String?,
    val seasons: List<DownloadedSeasonGroup>,
    val posterBlurHash: String? = null,
) {
    val episodeCount: Int
        get() = seasons.sumOf { it.episodes.size }
}

data class GroupedDesktopDownloads(
    val movies: List<FindroidMovie>,
    val shows: List<DownloadedShowGroup>,
    val other: List<FindroidItem>,
)

/** Groups flat downloaded items into movies, Show -> Season -> Episode hierarchies, and other. */
fun groupDownloadedItems(items: List<FindroidItem>): GroupedDesktopDownloads {
    val movies = mutableListOf<FindroidMovie>()
    val episodes = mutableListOf<FindroidEpisode>()
    val other = mutableListOf<FindroidItem>()

    for (item in items) {
        when (item) {
            is FindroidMovie -> movies.add(item)
            is FindroidEpisode -> episodes.add(item)
            else -> other.add(item)
        }
    }

    val shows =
        episodes
            .groupBy { it.seriesId }
            .map { (seriesId, seriesEpisodes) ->
                val sample = seriesEpisodes.first()
                val seasons =
                    seriesEpisodes
                        .groupBy { it.seasonId }
                        .map { (seasonId, seasonEpisodes) ->
                            val firstEp = seasonEpisodes.first()
                            DownloadedSeasonGroup(
                                seasonId = seasonId,
                                seasonNumber = firstEp.parentIndexNumber,
                                episodes = seasonEpisodes.sortedBy { it.indexNumber },
                            )
                        }
                        .sortedBy { it.seasonNumber }
                val showPosterImage = sample.images.showPrimary ?: sample.images.primary
                DownloadedShowGroup(
                    seriesId = seriesId,
                    seriesName = sample.seriesName.ifBlank { sample.name },
                    posterUrl = showPosterImage?.uri,
                    seasons = seasons,
                    posterBlurHash = showPosterImage?.blurHash,
                )
            }
            .sortedBy { it.seriesName.lowercase() }

    return GroupedDesktopDownloads(
        movies = movies.sortedBy { it.name.lowercase() },
        shows = shows,
        other = other,
    )
}

private data class DesktopDownloadedShowEntry(
    val show: FindroidShow,
    val episodes: List<FindroidEpisode>,
    val totalDiskSize: Long,
) {
    val seasonNumbers: List<Int>
        get() = episodes.map { it.parentIndexNumber }.distinct().sorted()
}

private data class ActiveDownloadEntry(
    val item: FindroidItem,
    val downloadId: Long,
    val progress: Downloader.Progress,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
)

private data class LoadedDownloadsSnapshot(
    val movies: List<FindroidMovie>,
    val shows: List<DesktopDownloadedShowEntry>,
    val usedBytes: Long,
    val freeBytes: Long,
)

private fun resolveDownloadedImageUri(
    itemId: Uuid,
    rawUri: String?,
    imageType: String,
    baseUrl: String,
    filesDir: String,
): String? {
    if (!rawUri.isNullOrBlank()) {
        if (
            rawUri.startsWith("http://", ignoreCase = true) ||
                rawUri.startsWith("https://", ignoreCase = true) ||
                rawUri.startsWith("file:", ignoreCase = true)
        ) {
            return rawUri
        }
        if (filesDir.isNotBlank()) {
            val localFile = File(filesDir, rawUri)
            if (localFile.exists() && localFile.length() > 0L) {
                return localFile.toURI().toString()
            }
        }
    }
    return baseUrl
        .trimEnd('/')
        .takeIf { it.isNotBlank() }
        ?.let {
            "$it/Items/$itemId/Images/$imageType"
        }
}

private suspend fun pollActiveDownloads(
    downloader: Downloader,
    speedTrackers: MutableMap<Long, DownloadSpeedTracker>,
): List<ActiveDownloadEntry> =
    withContext(Dispatchers.IO) {
        val raw =
            try {
                downloader.getActiveDownloads()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(DOWNLOADS_LOG_TAG, "Failed to load active downloads", e)
                emptyList()
            }
        val activeIds = raw.map { it.second }.toSet()
        speedTrackers.keys.retainAll(activeIds)
        val now = System.currentTimeMillis()
        raw.map { (item, id) ->
            val p = downloader.getProgress(id)
            val tracker = speedTrackers.getOrPut(id) { DownloadSpeedTracker() }
            val speed =
                if (p.status == DownloadStatus.RUNNING) tracker.record(p.bytesDownloaded, now)
                else 0L
            val remaining = (p.totalBytes - p.bytesDownloaded).coerceAtLeast(0L)
            val eta =
                if (p.status == DownloadStatus.RUNNING && p.totalBytes > 0L) {
                    tracker.calculateEtaSeconds(remaining)
                } else {
                    -1L
                }
            ActiveDownloadEntry(item, id, p, speed, eta)
        }
    }

private suspend fun loadDownloadsSnapshot(
    database: ServerDatabaseDao,
    repository: JellyfinRepository,
    appPreferences: AppPreferences,
    downloadsDir: String,
): LoadedDownloadsSnapshot =
    withContext(Dispatchers.IO) {
        val serverId = appPreferences.getValue(appPreferences.currentServer)
        val userId =
            try {
                repository.getUserId()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        val movies =
            if (serverId != null && userId != null) {
                try {
                    database.getDownloadedMoviesByServerAndUser(serverId, userId).map {
                        it.toFindroidMovie(database, userId)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w(DOWNLOADS_LOG_TAG, "Failed to load downloaded movies", e)
                    emptyList()
                }
            } else {
                emptyList()
            }
        val shows =
            if (serverId != null && userId != null) {
                try {
                    database.getDownloadedShowsByServerAndUser(serverId, userId).mapNotNull {
                        showDto ->
                        val show = showDto.toFindroidShow(database, userId)
                        val episodes =
                            database.getDownloadedEpisodesByShowAndUser(show.id, userId).map {
                                it.toFindroidEpisode(database, userId)
                            }
                        if (episodes.isEmpty()) {
                            null
                        } else {
                            DesktopDownloadedShowEntry(
                                show = show,
                                episodes = episodes,
                                totalDiskSize = show.totalDiskSize(episodes),
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w(DOWNLOADS_LOG_TAG, "Failed to load downloaded shows", e)
                    emptyList()
                }
            } else {
                emptyList()
            }
        val dir = File(downloadsDir).apply { mkdirs() }
        val usedBytes = computeDirectorySizeBytes(dir)
        val freeBytes = dir.usableSpace.coerceAtLeast(0L)
        LoadedDownloadsSnapshot(
            movies = movies,
            shows = shows,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
        )
    }

@Composable
fun DesktopDownloadsScreen(
    refreshTrigger: Int,
    downloadsDir: String,
    onItemClick: (FindroidItem) -> Unit,
    onShowClick: (showId: Uuid, showTitle: String) -> Unit,
    onPlayItem: (FindroidItem) -> Unit,
    repository: JellyfinRepository = koinInject(),
    database: ServerDatabaseDao = koinInject(),
    appPreferences: AppPreferences = koinInject(),
    downloader: Downloader = koinInject(),
    platformPaths: PlatformPaths = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val baseUrl = remember(repository) { runCatching { repository.getBaseUrl() }.getOrDefault("") }
    val filesDir = remember(platformPaths) { platformPaths.filesDir.toString() }
    var loading by remember { mutableStateOf(true) }
    var movies by remember { mutableStateOf<List<FindroidMovie>>(emptyList()) }
    var shows by remember { mutableStateOf<List<DesktopDownloadedShowEntry>>(emptyList()) }
    var active by remember { mutableStateOf<List<ActiveDownloadEntry>>(emptyList()) }
    var usedBytes by remember { mutableStateOf(0L) }
    var freeBytes by remember { mutableStateOf(0L) }
    var pollEpoch by remember { mutableIntStateOf(0) }
    val speedTrackers = remember { mutableMapOf<Long, DownloadSpeedTracker>() }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedMovieIds by remember { mutableStateOf<Set<Uuid>>(emptySet()) }
    var selectedShowIds by remember { mutableStateOf<Set<Uuid>>(emptySet()) }
    var pendingDeleteMovie by remember { mutableStateOf<FindroidMovie?>(null) }
    var pendingDeleteShow by remember { mutableStateOf<DesktopDownloadedShowEntry?>(null) }
    var pendingCancelEntry by remember { mutableStateOf<ActiveDownloadEntry?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    suspend fun reloadAll() {
        val snapshot = loadDownloadsSnapshot(database, repository, appPreferences, downloadsDir)
        val polled = pollActiveDownloads(downloader, speedTrackers)
        movies = snapshot.movies
        shows = snapshot.shows
        usedBytes = snapshot.usedBytes
        freeBytes = snapshot.freeBytes
        active = polled
        loading = false
        pollEpoch++
    }

    LaunchedEffect(refreshTrigger) {
        loading = true
        reloadAll()
    }

    // Single stable polling loop: refresh DB & disk BEFORE clearing active state so no race occurs
    // when a download finishes and gets renamed to its final size.
    LaunchedEffect(refreshTrigger, pollEpoch) {
        var prevActiveIds = active.map { it.downloadId }.toSet()
        while (prevActiveIds.isNotEmpty()) {
            delay(ACTIVE_POLL_INTERVAL_MS)
            val polled = pollActiveDownloads(downloader, speedTrackers)
            val nextIds = polled.map { it.downloadId }.toSet()
            if (nextIds != prevActiveIds) {
                val snapshot =
                    loadDownloadsSnapshot(database, repository, appPreferences, downloadsDir)
                movies = snapshot.movies
                shows = snapshot.shows
                usedBytes = snapshot.usedBytes
                freeBytes = snapshot.freeBytes
                prevActiveIds = nextIds
            }
            active = polled
        }
    }

    val activeItemIds = remember(active) { active.map { it.item.id }.toSet() }
    val completedMovies =
        remember(movies, activeItemIds) { movies.filter { it.id !in activeItemIds } }
    val completedShows =
        remember(shows, activeItemIds) {
            shows.mapNotNull { entry ->
                val doneEps = entry.episodes.filter { it.id !in activeItemIds }
                if (doneEps.isEmpty()) null
                else
                    entry.copy(
                        episodes = doneEps,
                        totalDiskSize = entry.show.totalDiskSize(doneEps),
                    )
            }
        }
    val totalSelected = selectedMovieIds.size + selectedShowIds.size

    if (loading) {
        DesktopLoadingState()
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (isSelectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text =
                                stringResource(
                                    Res.string.downloads_selected_count,
                                    totalSelected,
                                ),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        TextButton(
                            onClick = {
                                selectedMovieIds = completedMovies.map { it.id }.toSet()
                                selectedShowIds = completedShows.map { it.show.id }.toSet()
                            },
                        ) {
                            Text(stringResource(Res.string.downloads_select_all))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                isSelectionMode = false
                                selectedMovieIds = emptySet()
                                selectedShowIds = emptySet()
                            },
                        ) {
                            Text(stringResource(Res.string.cancel))
                        }
                        Button(
                            onClick = { showBatchDeleteConfirm = true },
                            enabled = totalSelected > 0,
                            shape = CircleShape,
                        ) {
                            Text(
                                stringResource(
                                    Res.string.downloads_delete_selected,
                                    totalSelected,
                                ),
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(Res.string.downloads_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (completedMovies.isNotEmpty() || completedShows.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { isSelectionMode = true },
                            shape = CircleShape,
                        ) {
                            Text(stringResource(Res.string.downloads_select_mode))
                        }
                    }
                }
            }
        }

        item("storage") {
            DesktopStorageSummaryCard(
                usedBytes = usedBytes,
                freeBytes = freeBytes,
                onOpenFolder = {
                    runCatching {
                        val dir = File(downloadsDir).apply { mkdirs() }
                        if (Desktop.isDesktopSupported()) {
                            Desktop.getDesktop().open(dir)
                        }
                    }
                        .onFailure {
                            Logger.w(DOWNLOADS_LOG_TAG, "Failed to open downloads folder", it)
                        }
                },
            )
        }

        if (active.isEmpty() && completedMovies.isEmpty() && completedShows.isEmpty()) {
            item("empty") {
                DesktopMessageState(
                    message = stringResource(Res.string.downloads_empty),
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
            }
        }

        if (active.isNotEmpty()) {
            item("active_header") {
                DesktopDownloadSectionHeader(
                    title = stringResource(Res.string.downloads_section_active),
                    count = active.size,
                    totalBytes = 0L,
                )
            }
            items(active, key = { "active-${it.downloadId}" }) { entry ->
                DesktopActiveDownloadRow(
                    entry = entry,
                    baseUrl = baseUrl,
                    filesDir = filesDir,
                    onTogglePause = {
                        scope.launch {
                            if (entry.progress.status == DownloadStatus.RUNNING) {
                                downloader.pauseDownload(entry.downloadId)
                            } else {
                                downloader.resumeDownload(entry.downloadId)
                            }
                            active = pollActiveDownloads(downloader, speedTrackers)
                        }
                    },
                    onCancelClick = { pendingCancelEntry = entry },
                )
            }
        }

        if (completedMovies.isNotEmpty()) {
            item("movies_header") {
                DesktopDownloadSectionHeader(
                    title = stringResource(Res.string.downloads_section_movies),
                    count = completedMovies.size,
                    totalBytes = completedMovies.sumOf { it.diskSize() },
                )
            }
            items(completedMovies, key = { "movie-${it.id}" }) { movie ->
                val duration = formatDuration(movie.runtimeTicks)
                val year = movie.productionYear?.toString().orEmpty()
                val sizeStr = movie.diskSize().takeIf { it > 0L }?.let(::formatBytesHuman).orEmpty()
                val subtitle =
                    listOf(year, duration, sizeStr)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                        .ifBlank { stringResource(Res.string.downloads_status_downloaded) }
                DesktopDownloadedMovieCard(
                    movie = movie,
                    subtitle = subtitle,
                    baseUrl = baseUrl,
                    filesDir = filesDir,
                    isSelectionMode = isSelectionMode,
                    isSelected = movie.id in selectedMovieIds,
                    onToggleSelect = {
                        selectedMovieIds =
                            if (movie.id in selectedMovieIds) selectedMovieIds - movie.id
                            else selectedMovieIds + movie.id
                    },
                    onClick = { onItemClick(movie) },
                    onPlay = { onPlayItem(movie) },
                    onDeleteClick = { pendingDeleteMovie = movie },
                )
            }
        }

        if (completedShows.isNotEmpty()) {
            item("shows_header") {
                DesktopDownloadSectionHeader(
                    title = stringResource(Res.string.downloads_section_shows),
                    count = completedShows.size,
                    totalBytes = completedShows.sumOf { it.totalDiskSize },
                )
            }
            items(completedShows, key = { "show-${it.show.id}" }) { entry ->
                DesktopDownloadedShowSummaryCard(
                    show = entry.show,
                    seasonNumbers = entry.seasonNumbers,
                    episodeCount = entry.episodes.size,
                    totalDiskSize = entry.totalDiskSize,
                    baseUrl = baseUrl,
                    filesDir = filesDir,
                    isSelectionMode = isSelectionMode,
                    isSelected = entry.show.id in selectedShowIds,
                    onToggleSelect = {
                        selectedShowIds =
                            if (entry.show.id in selectedShowIds) selectedShowIds - entry.show.id
                            else selectedShowIds + entry.show.id
                    },
                    onClick = { onShowClick(entry.show.id, entry.show.name) },
                    onDeleteClick = { pendingDeleteShow = entry },
                )
            }
        }
    }

    pendingDeleteMovie?.let { movie ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMovie = null },
            title = { Text(stringResource(Res.string.downloads_delete_confirm_title)) },
            text = { Text(stringResource(Res.string.downloads_delete_confirm_desc, movie.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteMovie = null
                        val source = movie.sources.firstOrNull() ?: fallbackEmptySource
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                downloader.deleteItem(movie, source)
                            }
                            reloadAll()
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMovie = null }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    pendingDeleteShow?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDeleteShow = null },
            title = { Text(stringResource(Res.string.downloads_delete_confirm_title)) },
            text = {
                Text(stringResource(Res.string.downloads_show_delete_confirm_desc, entry.show.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteShow = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                downloader.deleteItem(entry.show, fallbackEmptySource)
                            }
                            reloadAll()
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteShow = null }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    pendingCancelEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingCancelEntry = null },
            title = { Text(stringResource(Res.string.downloads_cancel_confirm_title)) },
            text = {
                Text(stringResource(Res.string.downloads_cancel_confirm_desc, entry.item.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCancelEntry = null
                        speedTrackers.remove(entry.downloadId)
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                downloader.cancelDownload(entry.item, entry.downloadId)
                            }
                            reloadAll()
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelEntry = null }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    if (showBatchDeleteConfirm) {
        val targetMovies = completedMovies.filter { it.id in selectedMovieIds }
        val targetShows = completedShows.filter { it.show.id in selectedShowIds }
        val count = targetMovies.size + targetShows.size
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text(stringResource(Res.string.downloads_delete_batch_confirm_title)) },
            text = {
                Text(stringResource(Res.string.downloads_delete_batch_confirm_desc, count))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchDeleteConfirm = false
                        isSelectionMode = false
                        selectedMovieIds = emptySet()
                        selectedShowIds = emptySet()
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                targetMovies.forEach { m ->
                                    downloader.deleteItem(
                                        m,
                                        m.sources.firstOrNull() ?: fallbackEmptySource,
                                    )
                                }
                                targetShows.forEach { s ->
                                    downloader.deleteItem(s.show, fallbackEmptySource)
                                }
                            }
                            reloadAll()
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

/**
 * Show-scoped downloads screen matching Phone/Tablet `ShowDownloadsScreen`: displays only
 * downloaded and actively downloading episodes for [showId], grouped cleanly by season.
 */
@Composable
fun DesktopShowDownloadsScreen(
    showId: Uuid,
    showTitle: String,
    refreshTrigger: Int,
    onEpisodeClick: (FindroidEpisode) -> Unit,
    onPlayEpisode: (FindroidEpisode) -> Unit,
    repository: JellyfinRepository = koinInject(),
    database: ServerDatabaseDao = koinInject(),
    appPreferences: AppPreferences = koinInject(),
    downloader: Downloader = koinInject(),
    platformPaths: PlatformPaths = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val baseUrl = remember(repository) { runCatching { repository.getBaseUrl() }.getOrDefault("") }
    val filesDir = remember(platformPaths) { platformPaths.filesDir.toString() }
    var loading by remember { mutableStateOf(true) }
    var episodes by remember { mutableStateOf<List<FindroidEpisode>>(emptyList()) }
    var activeForShow by remember { mutableStateOf<List<ActiveDownloadEntry>>(emptyList()) }
    var pollEpoch by remember { mutableIntStateOf(0) }
    val speedTrackers = remember { mutableMapOf<Long, DownloadSpeedTracker>() }
    val hideSpoilers = remember {
        runCatching { appPreferences.getValue(appPreferences.hideEpisodeSpoilers) }
            .getOrDefault(false)
    }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedEpisodeIds by remember { mutableStateOf<Set<Uuid>>(emptySet()) }
    var pendingDeleteEpisode by remember { mutableStateOf<FindroidEpisode?>(null) }
    var pendingCancelEntry by remember { mutableStateOf<ActiveDownloadEntry?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    suspend fun reloadShow() {
        val userId =
            try {
                repository.getUserId()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        val loadedEps =
            if (userId != null) {
                withContext(Dispatchers.IO) {
                    try {
                        database.getDownloadedEpisodesByShowAndUser(showId, userId).map {
                            it.toFindroidEpisode(database, userId)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Logger.w(DOWNLOADS_LOG_TAG, "Failed to load show episodes show=$showId", e)
                        emptyList()
                    }
                }
            } else {
                emptyList()
            }
        val activeAll = pollActiveDownloads(downloader, speedTrackers)
        episodes = loadedEps
        activeForShow = activeAll.filter { (it.item as? FindroidEpisode)?.seriesId == showId }
        loading = false
        pollEpoch++
    }

    LaunchedEffect(showId, refreshTrigger) {
        loading = true
        reloadShow()
    }

    LaunchedEffect(showId, refreshTrigger, pollEpoch) {
        var prevIds = activeForShow.map { it.downloadId }.toSet()
        while (prevIds.isNotEmpty()) {
            delay(ACTIVE_POLL_INTERVAL_MS)
            val polled =
                pollActiveDownloads(downloader, speedTrackers).filter {
                    (it.item as? FindroidEpisode)?.seriesId == showId
                }
            val nextIds = polled.map { it.downloadId }.toSet()
            if (nextIds != prevIds) {
                val userId =
                    try {
                        repository.getUserId()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                if (userId != null) {
                    episodes =
                        withContext(Dispatchers.IO) {
                            try {
                                database.getDownloadedEpisodesByShowAndUser(showId, userId).map {
                                    it.toFindroidEpisode(database, userId)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Logger.w(
                                    DOWNLOADS_LOG_TAG,
                                    "Failed to reload show episodes show=$showId",
                                    e,
                                )
                                emptyList()
                            }
                        }
                }
                prevIds = nextIds
            }
            activeForShow = polled
        }
    }

    val activeByEpId = remember(activeForShow) { activeForShow.associateBy { it.item.id } }
    val mergedEpisodes =
        remember(episodes, activeForShow) {
            val existingIds = episodes.map { it.id }.toSet()
            val queued =
                activeForShow
                    .mapNotNull { it.item as? FindroidEpisode }
                    .filter { it.id !in existingIds }
            (episodes + queued).sortedWith(compareBy({ it.parentIndexNumber }, { it.indexNumber }))
        }
    val seasonGroups =
        remember(mergedEpisodes) {
            mergedEpisodes
                .groupBy { it.parentIndexNumber }
                .toSortedMap()
                .map { (seasonNum, eps) -> seasonNum to eps }
        }
    val totalBytes = remember(mergedEpisodes) { mergedEpisodes.sumOf { it.diskSize() } }

    if (loading) {
        DesktopLoadingState()
        return
    }

    DesktopShowDownloadsContent(
        showTitle = showTitle,
        seasonGroups = seasonGroups,
        activeByEpId = activeByEpId,
        totalEpisodeCount = mergedEpisodes.size,
        totalBytes = totalBytes,
        baseUrl = baseUrl,
        filesDir = filesDir,
        hideSpoilers = hideSpoilers,
        isSelectionMode = isSelectionMode,
        selectedEpisodeIds = selectedEpisodeIds,
        onEnterSelection = { isSelectionMode = true },
        onExitSelection = {
            isSelectionMode = false
            selectedEpisodeIds = emptySet()
        },
        onSelectAll = {
            selectedEpisodeIds =
                mergedEpisodes.filter { it.id !in activeByEpId }.map { it.id }.toSet()
        },
        onToggleSelect = { id ->
            selectedEpisodeIds =
                if (id in selectedEpisodeIds) selectedEpisodeIds - id else selectedEpisodeIds + id
        },
        onDeleteSelected = { showBatchDeleteConfirm = true },
        onEpisodeClick = onEpisodeClick,
        onPlayEpisode = onPlayEpisode,
        onDeleteEpisode = { pendingDeleteEpisode = it },
        onTogglePause = { entry ->
            scope.launch {
                if (entry.progress.status == DownloadStatus.RUNNING) {
                    downloader.pauseDownload(entry.downloadId)
                } else {
                    downloader.resumeDownload(entry.downloadId)
                }
                activeForShow =
                    pollActiveDownloads(downloader, speedTrackers).filter {
                        (it.item as? FindroidEpisode)?.seriesId == showId
                    }
            }
        },
        onCancelActive = { pendingCancelEntry = it },
    )

    pendingDeleteEpisode?.let { ep ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEpisode = null },
            title = { Text(stringResource(Res.string.downloads_delete_confirm_title)) },
            text = { Text(stringResource(Res.string.downloads_delete_confirm_desc, ep.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteEpisode = null
                        val source = ep.sources.firstOrNull() ?: fallbackEmptySource
                        scope.launch {
                            withContext(Dispatchers.IO) { downloader.deleteItem(ep, source) }
                            reloadShow()
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEpisode = null }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    pendingCancelEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingCancelEntry = null },
            title = { Text(stringResource(Res.string.downloads_cancel_confirm_title)) },
            text = {
                Text(stringResource(Res.string.downloads_cancel_confirm_desc, entry.item.name))
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCancelEntry = null
                        speedTrackers.remove(entry.downloadId)
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                downloader.cancelDownload(entry.item, entry.downloadId)
                            }
                            reloadShow()
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelEntry = null }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }

    if (showBatchDeleteConfirm) {
        val targets = mergedEpisodes.filter { it.id in selectedEpisodeIds }
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text(stringResource(Res.string.downloads_delete_batch_confirm_title)) },
            text = {
                Text(stringResource(Res.string.downloads_delete_batch_confirm_desc, targets.size))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchDeleteConfirm = false
                        isSelectionMode = false
                        selectedEpisodeIds = emptySet()
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                targets.forEach { ep ->
                                    downloader.deleteItem(
                                        ep,
                                        ep.sources.firstOrNull() ?: fallbackEmptySource,
                                    )
                                }
                            }
                            reloadShow()
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) {
                    Text(stringResource(Res.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DesktopShowDownloadsContent(
    showTitle: String,
    seasonGroups: List<Pair<Int, List<FindroidEpisode>>>,
    activeByEpId: Map<Uuid, ActiveDownloadEntry>,
    totalEpisodeCount: Int,
    totalBytes: Long,
    baseUrl: String = "",
    filesDir: String = "",
    hideSpoilers: Boolean,
    isSelectionMode: Boolean,
    selectedEpisodeIds: Set<Uuid>,
    onEnterSelection: () -> Unit,
    onExitSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onToggleSelect: (Uuid) -> Unit,
    onDeleteSelected: () -> Unit,
    onEpisodeClick: (FindroidEpisode) -> Unit,
    onPlayEpisode: (FindroidEpisode) -> Unit,
    onDeleteEpisode: (FindroidEpisode) -> Unit,
    onTogglePause: (ActiveDownloadEntry) -> Unit,
    onCancelActive: (ActiveDownloadEntry) -> Unit,
) {
    val epCountLabel =
        if (totalEpisodeCount == 1) stringResource(Res.string.downloads_episode_single)
        else stringResource(Res.string.downloads_episodes_plural, totalEpisodeCount)
    val subtitle =
        if (totalBytes > 0L) "$epCountLabel • ${formatBytesHuman(totalBytes)}" else epCountLabel

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("show_header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text =
                            if (isSelectionMode) {
                                stringResource(
                                    Res.string.downloads_selected_count,
                                    selectedEpisodeIds.size,
                                )
                            } else {
                                showTitle
                            },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isSelectionMode && totalEpisodeCount > 0) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (isSelectionMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onSelectAll) {
                            Text(stringResource(Res.string.downloads_select_all))
                        }
                        TextButton(onClick = onExitSelection) {
                            Text(stringResource(Res.string.cancel))
                        }
                        Button(
                            onClick = onDeleteSelected,
                            enabled = selectedEpisodeIds.isNotEmpty(),
                            shape = CircleShape,
                        ) {
                            Text(
                                stringResource(
                                    Res.string.downloads_delete_selected,
                                    selectedEpisodeIds.size,
                                ),
                            )
                        }
                    }
                } else if (totalEpisodeCount > 0) {
                    OutlinedButton(onClick = onEnterSelection, shape = CircleShape) {
                        Text(stringResource(Res.string.downloads_select_mode))
                    }
                }
            }
        }

        if (seasonGroups.isEmpty()) {
            item("empty_show") {
                DesktopMessageState(
                    message = stringResource(Res.string.downloads_no_episodes_for_show),
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
            }
        } else {
            seasonGroups.forEach { (seasonNum, eps) ->
                item("season_hdr_$seasonNum") {
                    val countLabel =
                        if (eps.size == 1) stringResource(Res.string.downloads_episode_single)
                        else stringResource(Res.string.downloads_episodes_plural, eps.size)
                    val title =
                        if (seasonNum > 0) {
                            stringResource(
                                Res.string.downloads_season_header,
                                seasonNum,
                                countLabel,
                            )
                        } else {
                            stringResource(Res.string.downloads_specials_header, countLabel)
                        }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                    )
                }
                items(eps, key = { "ep-${it.id}" }) { ep ->
                    DesktopDownloadedEpisodeTile(
                        episode = ep,
                        activeEntry = activeByEpId[ep.id],
                        baseUrl = baseUrl,
                        filesDir = filesDir,
                        hideSpoiler = hideSpoilers && !ep.played,
                        isSelectionMode = isSelectionMode,
                        isSelected = ep.id in selectedEpisodeIds,
                        onToggleSelect = { onToggleSelect(ep.id) },
                        onClick = { onEpisodeClick(ep) },
                        onPlay = { onPlayEpisode(ep) },
                        onDeleteClick = { onDeleteEpisode(ep) },
                        onTogglePause = { activeByEpId[ep.id]?.let(onTogglePause) },
                        onCancelActive = { activeByEpId[ep.id]?.let(onCancelActive) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopDownloadSectionHeader(
    title: String,
    count: Int,
    totalBytes: Long,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text =
                if (totalBytes > 0L) {
                    stringResource(
                        Res.string.downloads_section_count_size,
                        count,
                        formatBytesHuman(totalBytes),
                    )
                } else {
                    count.toString()
                },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DesktopStorageSummaryCard(
    usedBytes: Long,
    freeBytes: Long,
    onOpenFolder: () -> Unit,
) {
    Surface(
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_hard_drive),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column {
                    Text(
                        text = stringResource(Res.string.downloads_storage_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text =
                            stringResource(
                                Res.string.downloads_storage_bullet,
                                formatBytesHuman(usedBytes),
                                formatBytesHuman(freeBytes),
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OutlinedButton(onClick = onOpenFolder, shape = CircleShape) {
                Icon(
                    painter = painterResource(Res.drawable.ic_external_link),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.downloads_open_folder))
            }
        }
    }
}

@Composable
private fun formatActiveStatusText(entry: ActiveDownloadEntry): Pair<Float?, String> {
    val progress = entry.progress
    val hasKnownTotal = progress.totalBytes > 0L
    val fraction =
        if (hasKnownTotal) {
            (progress.bytesDownloaded.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
    val pct = fraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
    val statusText =
        when (progress.status) {
            DownloadStatus.RUNNING ->
                if (pct != null) stringResource(Res.string.download_status_running, pct)
                else {
                    stringResource(
                        Res.string.downloads_in_progress_bytes,
                        formatBytesHuman(progress.bytesDownloaded),
                    )
                }
            DownloadStatus.PAUSED ->
                if (pct != null) stringResource(Res.string.download_status_paused, pct)
                else {
                    stringResource(
                        Res.string.downloads_paused_bytes,
                        formatBytesHuman(progress.bytesDownloaded),
                    )
                }
            DownloadStatus.FAILED -> stringResource(Res.string.download_status_failed)
            else -> stringResource(Res.string.download_status_pending)
        }
    val speedText =
        if (progress.status == DownloadStatus.RUNNING && entry.speedBytesPerSec > 0L) {
            val formattedSpeed = formatBytesHuman(entry.speedBytesPerSec)
            val eta = formatStableEta(entry.etaSeconds)
            if (eta.isNotBlank())
                stringResource(Res.string.downloads_speed_eta, formattedSpeed, eta)
            else stringResource(Res.string.downloads_speed_only, formattedSpeed)
        } else {
            null
        }
    val combined = if (speedText != null) "$statusText • $speedText" else statusText
    return fraction to combined
}

@Composable
private fun DesktopActiveDownloadRow(
    entry: ActiveDownloadEntry,
    baseUrl: String = "",
    filesDir: String = "",
    onTogglePause: () -> Unit,
    onCancelClick: () -> Unit,
) {
    val (fraction, metaText) = formatActiveStatusText(entry)
    val ep = entry.item as? FindroidEpisode
    val title = ep?.seriesName?.ifBlank { ep.name } ?: entry.item.name
    val subtitle =
        if (ep != null) {
            val code =
                stringResource(
                    Res.string.episode_code,
                    ep.parentIndexNumber.toString().padStart(2, '0'),
                    ep.indexNumber.toString().padStart(2, '0'),
                )
            "$code • ${ep.name}"
        } else {
            null
        }

    Surface(
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.width(52.dp).aspectRatio(2f / 3f),
            ) {
                val posterImg = entry.item.posterImage()
                val resolvedUri =
                    resolveDownloadedImageUri(
                        itemId = (entry.item as? FindroidEpisode)?.seriesId ?: entry.item.id,
                        rawUri = posterImg?.uri,
                        imageType = "Primary",
                        baseUrl = baseUrl,
                        filesDir = filesDir,
                    )
                val url = resolvedUri.toOptimizedImageModel(widthDp = 52.dp, heightDp = 78.dp)
                val blur =
                    remember(posterImg?.blurHash) {
                        posterImg?.blurHash.toBlurHashPainter(width = 24, height = 36)
                    }
                if (url != null || blur != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = title,
                        placeholder = blur,
                        error = blur,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_film),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                    )
                }
            }
            Row {
                IconButton(onClick = onTogglePause) {
                    Icon(
                        painter =
                            painterResource(
                                if (entry.progress.status == DownloadStatus.RUNNING)
                                    Res.drawable.ic_pause
                                else Res.drawable.ic_play,
                            ),
                        contentDescription =
                            stringResource(
                                if (entry.progress.status == DownloadStatus.RUNNING)
                                    Res.string.download_pause
                                else Res.string.download_resume,
                            ),
                    )
                }
                IconButton(onClick = onCancelClick) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_trash),
                        contentDescription = stringResource(Res.string.download_remove),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopDownloadedMovieCard(
    movie: FindroidMovie,
    subtitle: String,
    baseUrl: String = "",
    filesDir: String = "",
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val playbackProgress = movie.progressFraction()
    Surface(
        onClick = if (isSelectionMode) onToggleSelect else onClick,
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isSelectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.width(56.dp).aspectRatio(2f / 3f),
            ) {
                val posterImg = movie.posterImage()
                val resolvedUri =
                    resolveDownloadedImageUri(
                        itemId = movie.id,
                        rawUri = posterImg?.uri,
                        imageType = "Primary",
                        baseUrl = baseUrl,
                        filesDir = filesDir,
                    )
                val url = resolvedUri.toOptimizedImageModel(widthDp = 56.dp, heightDp = 84.dp)
                val blurPlaceholder =
                    remember(posterImg?.blurHash) {
                        posterImg?.blurHash.toBlurHashPainter(width = 24, height = 36)
                    }
                if (url != null || blurPlaceholder != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = movie.name,
                        placeholder = blurPlaceholder,
                        error = blurPlaceholder,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_film),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = movie.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playbackProgress > 0f && !movie.played) {
                    LinearProgressIndicator(
                        progress = { playbackProgress },
                        modifier = Modifier.width(180.dp).height(4.dp).clip(CircleShape),
                    )
                }
            }
            if (!isSelectionMode) {
                FilledTonalButton(onClick = onPlay, shape = CircleShape) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_play),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.hero_play))
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_trash),
                        contentDescription = stringResource(Res.string.downloads_delete_download),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopDownloadedShowSummaryCard(
    show: FindroidShow,
    seasonNumbers: List<Int>,
    episodeCount: Int,
    totalDiskSize: Long,
    baseUrl: String = "",
    filesDir: String = "",
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val seasonsLabel = remember(seasonNumbers) { formatSeasonRanges(seasonNumbers) }
    val epLabel =
        if (episodeCount == 1) stringResource(Res.string.downloads_episode_single)
        else stringResource(Res.string.downloads_episodes_plural, episodeCount)
    val sizeStr = totalDiskSize.takeIf { it > 0L }?.let(::formatBytesHuman).orEmpty()
    val subtitle =
        listOf(seasonsLabel, epLabel, sizeStr).filter { it.isNotBlank() }.joinToString(" • ")

    Surface(
        onClick = if (isSelectionMode) onToggleSelect else onClick,
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isSelectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.width(56.dp).aspectRatio(2f / 3f),
            ) {
                val posterImg = show.posterImage()
                val resolvedUri =
                    resolveDownloadedImageUri(
                        itemId = show.id,
                        rawUri = posterImg?.uri,
                        imageType = "Primary",
                        baseUrl = baseUrl,
                        filesDir = filesDir,
                    )
                val showUrl = resolvedUri.toOptimizedImageModel(widthDp = 56.dp, heightDp = 84.dp)
                val showBlur =
                    remember(posterImg?.blurHash) {
                        posterImg?.blurHash.toBlurHashPainter(width = 24, height = 36)
                    }
                if (showUrl != null || showBlur != null) {
                    AsyncImage(
                        model = showUrl,
                        contentDescription = show.name,
                        placeholder = showBlur,
                        error = showBlur,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_film),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = show.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!isSelectionMode) {
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_trash),
                        contentDescription = stringResource(Res.string.downloads_delete_download),
                    )
                }
                Icon(
                    painter = painterResource(Res.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun DesktopDownloadedEpisodeTile(
    episode: FindroidEpisode,
    activeEntry: ActiveDownloadEntry?,
    baseUrl: String = "",
    filesDir: String = "",
    hideSpoiler: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onDeleteClick: () -> Unit,
    onTogglePause: () -> Unit,
    onCancelActive: () -> Unit,
) {
    val code =
        stringResource(
            Res.string.episode_code,
            episode.parentIndexNumber.toString().padStart(2, '0'),
            episode.indexNumber.toString().padStart(2, '0'),
        )
    val duration = formatDuration(episode.runtimeTicks)
    val sizeStr = episode.diskSize().takeIf { it > 0L }?.let(::formatBytesHuman).orEmpty()
    val metaLine = listOf(code, duration, sizeStr).filter { it.isNotBlank() }.joinToString(" • ")
    val playbackProgress = episode.progressFraction()

    Surface(
        onClick = {
            when {
                isSelectionMode && activeEntry == null -> onToggleSelect()
                activeEntry == null -> onClick()
            }
        },
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (isSelectionMode && activeEntry == null) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.width(136.dp).aspectRatio(16f / 9f),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val img = episode.backdropImage()
                    val resolvedUri =
                        resolveDownloadedImageUri(
                            itemId = episode.id,
                            rawUri = img?.uri,
                            imageType = "Primary",
                            baseUrl = baseUrl,
                            filesDir = filesDir,
                        )
                    val url = resolvedUri.toOptimizedImageModel(widthDp = 136.dp, heightDp = 76.dp)
                    val blur =
                        remember(img?.blurHash) {
                            img?.blurHash.toBlurHashPainter(width = 48, height = 27)
                        }
                    if (!hideSpoiler && (url != null || blur != null)) {
                        AsyncImage(
                            model = url,
                            contentDescription = episode.name,
                            placeholder = blur,
                            error = blur,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        if (hideSpoiler) Res.drawable.ic_eye_off
                                        else Res.drawable.ic_film,
                                    ),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    if (activeEntry == null && playbackProgress > 0f && !episode.played) {
                        LinearProgressIndicator(
                            progress = { playbackProgress },
                            modifier =
                                Modifier.align(Alignment.BottomCenter)
                                    .padding(6.dp)
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.Black.copy(alpha = 0.55f),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = episode.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (activeEntry != null) {
                    val (fraction, statusMeta) = formatActiveStatusText(activeEntry)
                    Text(
                        text = "$code • $statusMeta",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (fraction != null) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        )
                    }
                } else {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (activeEntry != null) {
                IconButton(onClick = onTogglePause) {
                    Icon(
                        painter =
                            painterResource(
                                if (activeEntry.progress.status == DownloadStatus.RUNNING)
                                    Res.drawable.ic_pause
                                else Res.drawable.ic_play,
                            ),
                        contentDescription =
                            stringResource(
                                if (activeEntry.progress.status == DownloadStatus.RUNNING)
                                    Res.string.download_pause
                                else Res.string.download_resume,
                            ),
                    )
                }
                IconButton(onClick = onCancelActive) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_trash),
                        contentDescription = stringResource(Res.string.download_remove),
                    )
                }
            } else if (!isSelectionMode) {
                FilledTonalButton(onClick = onPlay, shape = CircleShape) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_play),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.hero_play))
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_trash),
                        contentDescription = stringResource(Res.string.downloads_delete_download),
                    )
                }
            }
        }
    }
}

private fun previewSampleShow(): FindroidShow =
    FindroidShow(
        id = Uuid.random(),
        name = "Severance",
        originalTitle = null,
        overview = "",
        sources = emptyList(),
        seasons = emptyList(),
        genres = emptyList(),
        people = emptyList(),
        runtimeTicks = 0L,
        communityRating = null,
        officialRating = null,
        status = "",
        productionYear = 2022,
        endDate = null,
        trailer = null,
        unplayedItemCount = 3,
        played = false,
        favorite = false,
        canPlay = true,
        canDownload = true,
        images = FindroidImages(),
        chapters = emptyList(),
        providerIds = emptyMap(),
    )

private fun previewSampleEpisode(season: Int, ep: Int, title: String): FindroidEpisode =
    FindroidEpisode(
        id = Uuid.random(),
        name = title,
        originalTitle = null,
        overview = "",
        indexNumber = ep,
        indexNumberEnd = null,
        parentIndexNumber = season,
        sources =
            listOf(
                FindroidSource(
                    id = "s-$season-$ep",
                    name = "1080p",
                    type = FindroidSourceType.LOCAL,
                    path = "",
                    size = 850_000_000L,
                    mediaStreams = emptyList(),
                ),
            ),
        played = false,
        favorite = false,
        canPlay = true,
        canDownload = true,
        runtimeTicks = 45L * 60L * 10_000_000L,
        playbackPositionTicks = 12L * 60L * 10_000_000L,
        premiereDate = null,
        seriesId = Uuid.random(),
        seriesName = "Severance",
        seasonId = Uuid.random(),
        seasonName = "Season $season",
        communityRating = null,
        people = emptyList(),
        missing = false,
        images = FindroidImages(),
        chapters = emptyList(),
        trickplayInfo = null,
    )

@Preview
@Composable
private fun DesktopDownloadsCardsPreview() {
    val sampleMovie =
        FindroidMovie(
            id = Uuid.random(),
            name = "Dune: Part Two",
            originalTitle = null,
            overview = "",
            sources =
                listOf(
                    FindroidSource(
                        id = "m1",
                        name = "4K",
                        type = FindroidSourceType.LOCAL,
                        path = "",
                        size = 4_200_000_000L,
                        mediaStreams = emptyList(),
                    ),
                ),
            played = false,
            favorite = false,
            canPlay = true,
            canDownload = true,
            runtimeTicks = 166L * 60L * 10_000_000L,
            playbackPositionTicks = 40L * 60L * 10_000_000L,
            premiereDate = null,
            people = emptyList(),
            genres = emptyList(),
            communityRating = null,
            officialRating = null,
            status = "",
            productionYear = 2024,
            endDate = null,
            trailer = null,
            images = FindroidImages(),
            chapters = emptyList(),
            trickplayInfo = null,
        )
    SharedFindroidTheme(darkTheme = true) {
        Column(
            modifier = Modifier.background(MaterialTheme.colorScheme.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DesktopStorageSummaryCard(
                usedBytes = 14_500_000_000L,
                freeBytes = 120_000_000_000L,
                onOpenFolder = {},
            )
            DesktopActiveDownloadRow(
                entry =
                    ActiveDownloadEntry(
                        item = sampleMovie,
                        downloadId = 1L,
                        progress =
                            Downloader.Progress(
                                status = DownloadStatus.RUNNING,
                                progress = 42,
                                bytesDownloaded = 420_000_000L,
                                totalBytes = 1_000_000_000L,
                            ),
                        speedBytesPerSec = 12_500_000L,
                        etaSeconds = 46L,
                    ),
                onTogglePause = {},
                onCancelClick = {},
            )
            DesktopDownloadedMovieCard(
                movie = sampleMovie,
                subtitle = "2024 • 2h 46m • 4.2 GB",
                isSelectionMode = false,
                isSelected = false,
                onToggleSelect = {},
                onClick = {},
                onPlay = {},
                onDeleteClick = {},
            )
            DesktopDownloadedShowSummaryCard(
                show = previewSampleShow(),
                seasonNumbers = listOf(1, 2),
                episodeCount = 5,
                totalDiskSize = 4_250_000_000L,
                isSelectionMode = false,
                isSelected = false,
                onToggleSelect = {},
                onClick = {},
                onDeleteClick = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopShowDownloadsScreenPreview() {
    val ep1 = previewSampleEpisode(1, 1, "Good News About Hell")
    val ep2 = previewSampleEpisode(1, 2, "Half Loop")
    SharedFindroidTheme(darkTheme = true) {
        Surface(modifier = Modifier.fillMaxSize()) {
            DesktopShowDownloadsContent(
                showTitle = "Severance",
                seasonGroups = listOf(1 to listOf(ep1, ep2)),
                activeByEpId = emptyMap(),
                totalEpisodeCount = 2,
                totalBytes = 1_700_000_000L,
                hideSpoilers = false,
                isSelectionMode = false,
                selectedEpisodeIds = emptySet(),
                onEnterSelection = {},
                onExitSelection = {},
                onSelectAll = {},
                onToggleSelect = {},
                onDeleteSelected = {},
                onEpisodeClick = {},
                onPlayEpisode = {},
                onDeleteEpisode = {},
                onTogglePause = {},
                onCancelActive = {},
            )
        }
    }
}

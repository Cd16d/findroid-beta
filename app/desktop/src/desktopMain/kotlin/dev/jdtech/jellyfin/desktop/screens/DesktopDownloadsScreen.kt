package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.downloader.DownloadSpeedTracker
import dev.jdtech.jellyfin.core.presentation.downloader.formatStableEta
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopLoadingState
import dev.jdtech.jellyfin.desktop.components.DesktopMessageState
import dev.jdtech.jellyfin.desktop.components.computeDirectorySizeBytes
import dev.jdtech.jellyfin.desktop.components.formatBytesHuman
import dev.jdtech.jellyfin.desktop.components.posterImage
import dev.jdtech.jellyfin.desktop.components.posterUrl
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.delete
import dev.jdtech.jellyfin.desktop.resources.download_pause
import dev.jdtech.jellyfin.desktop.resources.download_remove
import dev.jdtech.jellyfin.desktop.resources.download_resume
import dev.jdtech.jellyfin.desktop.resources.download_status_completed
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
import dev.jdtech.jellyfin.desktop.resources.downloads_delete_selected
import dev.jdtech.jellyfin.desktop.resources.downloads_empty
import dev.jdtech.jellyfin.desktop.resources.downloads_episodes_count
import dev.jdtech.jellyfin.desktop.resources.downloads_open_folder
import dev.jdtech.jellyfin.desktop.resources.downloads_section_active
import dev.jdtech.jellyfin.desktop.resources.downloads_section_movies
import dev.jdtech.jellyfin.desktop.resources.downloads_section_other
import dev.jdtech.jellyfin.desktop.resources.downloads_section_shows
import dev.jdtech.jellyfin.desktop.resources.downloads_select_all
import dev.jdtech.jellyfin.desktop.resources.downloads_select_mode
import dev.jdtech.jellyfin.desktop.resources.downloads_selected_count
import dev.jdtech.jellyfin.desktop.resources.downloads_speed_eta
import dev.jdtech.jellyfin.desktop.resources.downloads_speed_only
import dev.jdtech.jellyfin.desktop.resources.downloads_storage_free
import dev.jdtech.jellyfin.desktop.resources.downloads_storage_summary
import dev.jdtech.jellyfin.desktop.resources.downloads_storage_title
import dev.jdtech.jellyfin.desktop.resources.episode_code
import dev.jdtech.jellyfin.desktop.resources.hero_play
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_right
import dev.jdtech.jellyfin.desktop.resources.ic_external_link
import dev.jdtech.jellyfin.desktop.resources.ic_film
import dev.jdtech.jellyfin.desktop.resources.ic_hard_drive
import dev.jdtech.jellyfin.desktop.resources.ic_pause
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_trash
import dev.jdtech.jellyfin.desktop.resources.season_number
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.utils.Downloader
import dev.jdtech.jellyfin.utils.download.DownloadStatus
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toOptimizedImageModel
import java.awt.Desktop
import java.io.File
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject

private const val DOWNLOADS_LOG_TAG = "DesktopDownloads"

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

private data class ActiveDownloadEntry(
    val item: FindroidItem,
    val downloadId: Long,
    val progress: Downloader.Progress,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
)

@Composable
fun DesktopDownloadsScreen(
    refreshTrigger: Int,
    downloadsDir: String,
    onItemClick: (FindroidItem) -> Unit,
    onPlayItem: (FindroidItem) -> Unit,
    repository: JellyfinRepository = koinInject(),
    downloader: Downloader = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var downloaded by remember { mutableStateOf<List<FindroidItem>>(emptyList()) }
    var active by remember { mutableStateOf<List<ActiveDownloadEntry>>(emptyList()) }
    var usedBytes by remember { mutableStateOf(0L) }
    var freeBytes by remember { mutableStateOf(0L) }
    val expandedShows = remember { mutableStateMapOf<Uuid, Boolean>() }
    val speedTrackers = remember { mutableMapOf<Long, DownloadSpeedTracker>() }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Uuid>>(emptySet()) }
    var pendingDeleteItem by remember { mutableStateOf<FindroidItem?>(null) }
    var pendingCancelEntry by remember { mutableStateOf<ActiveDownloadEntry?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    fun refreshStorageStats() {
        val dir = File(downloadsDir).apply { mkdirs() }
        usedBytes = computeDirectorySizeBytes(dir)
        freeBytes = dir.usableSpace.coerceAtLeast(0L)
    }

    suspend fun reload() {
        runCatching { repository.getDownloads() }
            .onSuccess { downloaded = it }
            .onFailure { Logger.w(DOWNLOADS_LOG_TAG, "Failed to load downloaded items", it) }
        val act = runCatching {
            downloader.getActiveDownloads()
        }
            .onFailure { Logger.w(DOWNLOADS_LOG_TAG, "Failed to load active downloads", it) }
            .getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        active = act.map { (item, id) ->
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
        refreshStorageStats()
        loading = false
    }

    LaunchedEffect(refreshTrigger) {
        loading = true
        reload()
    }

    // Poll active downloads every second while any transfer is running/pending.
    LaunchedEffect(active.isNotEmpty()) {
        while (active.isNotEmpty()) {
            delay(1_000L)
            val prevCount = active.size
            reload()
            if (active.size < prevCount) {
                refreshStorageStats()
            }
        }
    }

    val grouped = remember(downloaded) { groupDownloadedItems(downloaded) }

    if (loading) {
        DesktopLoadingState()
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item("storage") {
            DesktopStorageSummaryCard(
                usedBytes = usedBytes,
                freeBytes = freeBytes,
                itemCount = downloaded.size,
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

        if (downloaded.isNotEmpty()) {
            item("toolbar") {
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
                                        selectedIds.size,
                                    ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            TextButton(
                                onClick = { selectedIds = downloaded.map { it.id }.toSet() },
                            ) {
                                Text(stringResource(Res.string.downloads_select_all))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    isSelectionMode = false
                                    selectedIds = emptySet()
                                },
                            ) {
                                Text(stringResource(Res.string.cancel))
                            }
                            Button(
                                onClick = { showBatchDeleteConfirm = true },
                                enabled = selectedIds.isNotEmpty(),
                                shape = CircleShape,
                            ) {
                                Text(
                                    stringResource(
                                        Res.string.downloads_delete_selected,
                                        selectedIds.size,
                                    ),
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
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

        if (downloaded.isEmpty() && active.isEmpty()) {
            item("empty") {
                DesktopMessageState(
                    message = stringResource(Res.string.downloads_empty),
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
            }
        }

        if (active.isNotEmpty()) {
            item("active_header") {
                Text(
                    text = stringResource(Res.string.downloads_section_active),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(active, key = { "active-${it.downloadId}" }) { entry ->
                DesktopActiveDownloadRow(
                    entry = entry,
                    onTogglePause = {
                        scope.launch {
                            if (entry.progress.status == DownloadStatus.RUNNING) {
                                downloader.pauseDownload(entry.downloadId)
                            } else {
                                downloader.resumeDownload(entry.downloadId)
                            }
                            reload()
                        }
                    },
                    onCancelClick = { pendingCancelEntry = entry },
                )
            }
        }

        if (grouped.movies.isNotEmpty()) {
            item("movies_header") {
                Text(
                    text = stringResource(Res.string.downloads_section_movies),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(grouped.movies, key = { "movie-${it.id}" }) { movie ->
                DesktopDownloadedItemRow(
                    item = movie,
                    subtitle =
                        movie.sources
                            .firstOrNull()
                            ?.size
                            ?.takeIf { it > 0L }
                            ?.let(::formatBytesHuman)
                            ?: stringResource(Res.string.download_status_completed),
                    isSelectionMode = isSelectionMode,
                    isSelected = movie.id in selectedIds,
                    onToggleSelect = {
                        selectedIds =
                            if (movie.id in selectedIds) selectedIds - movie.id
                            else selectedIds + movie.id
                    },
                    onClick = { onItemClick(movie) },
                    onPlay = { onPlayItem(movie) },
                    onDeleteClick = { pendingDeleteItem = movie },
                )
            }
        }

        if (grouped.shows.isNotEmpty()) {
            item("shows_header") {
                Text(
                    text = stringResource(Res.string.downloads_section_shows),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(grouped.shows, key = { "show-${it.seriesId}" }) { show ->
                val isExpanded = expandedShows[show.seriesId] ?: true
                DesktopDownloadedShowCard(
                    show = show,
                    isExpanded = isExpanded,
                    isSelectionMode = isSelectionMode,
                    selectedIds = selectedIds,
                    onToggleExpand = { expandedShows[show.seriesId] = !isExpanded },
                    onToggleSelectEpisode = { id ->
                        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
                    },
                    onItemClick = onItemClick,
                    onPlayItem = onPlayItem,
                    onDeleteClick = { pendingDeleteItem = it },
                )
            }
        }

        if (grouped.other.isNotEmpty()) {
            item("other_header") {
                Text(
                    text = stringResource(Res.string.downloads_section_other),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(grouped.other, key = { "other-${it.id}" }) { item ->
                DesktopDownloadedItemRow(
                    item = item,
                    subtitle = stringResource(Res.string.download_status_completed),
                    isSelectionMode = isSelectionMode,
                    isSelected = item.id in selectedIds,
                    onToggleSelect = {
                        selectedIds =
                            if (item.id in selectedIds) selectedIds - item.id
                            else selectedIds + item.id
                    },
                    onClick = { onItemClick(item) },
                    onPlay = { onPlayItem(item) },
                    onDeleteClick = { pendingDeleteItem = item },
                )
            }
        }
    }

    pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text(stringResource(Res.string.downloads_delete_confirm_title)) },
            text = { Text(stringResource(Res.string.downloads_delete_confirm_desc, item.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteItem = null
                        val source = item.sources.firstOrNull() ?: return@Button
                        scope.launch {
                            downloader.deleteItem(item, source)
                            reload()
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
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
                            downloader.cancelDownload(entry.item, entry.downloadId)
                            reload()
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
        val targets = downloaded.filter { it.id in selectedIds }
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text(stringResource(Res.string.downloads_delete_batch_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        Res.string.downloads_delete_batch_confirm_desc,
                        targets.size,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchDeleteConfirm = false
                        isSelectionMode = false
                        selectedIds = emptySet()
                        scope.launch {
                            targets.forEach { target ->
                                target.sources.firstOrNull()?.let { src ->
                                    downloader.deleteItem(target, src)
                                }
                            }
                            reload()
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
private fun DesktopStorageSummaryCard(
    usedBytes: Long,
    freeBytes: Long,
    itemCount: Int,
    onOpenFolder: () -> Unit,
) {
    val total = (usedBytes + freeBytes).coerceAtLeast(1L)
    val usedFraction = (usedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    Surface(
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        modifier = Modifier.size(24.dp),
                    )
                    Column {
                        Text(
                            text = stringResource(Res.string.downloads_storage_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text =
                                stringResource(
                                    Res.string.downloads_storage_summary,
                                    formatBytesHuman(usedBytes),
                                    itemCount,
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
            LinearProgressIndicator(
                progress = { usedFraction },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
            )
            Text(
                text =
                    stringResource(
                        Res.string.downloads_storage_free,
                        formatBytesHuman(freeBytes),
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DesktopActiveDownloadRow(
    entry: ActiveDownloadEntry,
    onTogglePause: () -> Unit,
    onCancelClick: () -> Unit,
) {
    val progress = entry.progress
    val fraction =
        if (progress.totalBytes > 0L) {
            (progress.bytesDownloaded.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            (progress.progress / 100f).coerceIn(0f, 1f)
        }
    val statusText =
        when (progress.status) {
            DownloadStatus.RUNNING ->
                stringResource(Res.string.download_status_running, (fraction * 100).toInt())
            DownloadStatus.PAUSED ->
                stringResource(Res.string.download_status_paused, (fraction * 100).toInt())
            DownloadStatus.SUCCESSFUL -> stringResource(Res.string.download_status_completed)
            DownloadStatus.FAILED -> stringResource(Res.string.download_status_failed)
            else -> stringResource(Res.string.download_status_pending)
        }
    val speedText =
        if (progress.status == DownloadStatus.RUNNING && entry.speedBytesPerSec > 0L) {
            val formattedSpeed = formatBytesHuman(entry.speedBytesPerSec)
            val eta = formatStableEta(entry.etaSeconds)
            if (eta.isNotBlank()) {
                stringResource(Res.string.downloads_speed_eta, formattedSpeed, eta)
            } else {
                stringResource(Res.string.downloads_speed_only, formattedSpeed)
            }
        } else {
            null
        }

    Surface(
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (speedText != null) "$statusText • $speedText" else statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row {
                    IconButton(onClick = onTogglePause) {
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
                    IconButton(onClick = onCancelClick) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_trash),
                            contentDescription = stringResource(Res.string.download_remove),
                        )
                    }
                }
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            )
        }
    }
}

@Composable
private fun DesktopDownloadedItemRow(
    item: FindroidItem,
    subtitle: String,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Surface(
        onClick = if (isSelectionMode) onToggleSelect else onClick,
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isSelectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.width(48.dp).aspectRatio(2f / 3f),
            ) {
                val posterImg = item.posterImage()
                val url = posterImg?.uri.toOptimizedImageModel(widthDp = 48.dp, heightDp = 72.dp)
                val blurPlaceholder =
                    remember(posterImg?.blurHash) {
                        posterImg?.blurHash.toBlurHashPainter(width = 24, height = 36)
                    }
                if (url != null || blurPlaceholder != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = item.name,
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
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (!isSelectionMode) {
                FilledTonalButton(onClick = onPlay, shape = CircleShape) {
                    Text(stringResource(Res.string.hero_play))
                }
                IconButton(onClick = onDeleteClick) {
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
private fun DesktopDownloadedShowCard(
    show: DownloadedShowGroup,
    isExpanded: Boolean,
    isSelectionMode: Boolean,
    selectedIds: Set<Uuid>,
    onToggleExpand: () -> Unit,
    onToggleSelectEpisode: (Uuid) -> Unit,
    onItemClick: (FindroidItem) -> Unit,
    onPlayItem: (FindroidItem) -> Unit,
    onDeleteClick: (FindroidItem) -> Unit,
) {
    Surface(
        shape = CentralShapes.LargeCard,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Surface(
                onClick = onToggleExpand,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.width(48.dp).aspectRatio(2f / 3f),
                    ) {
                        val showUrl =
                            show.posterUrl.toOptimizedImageModel(widthDp = 48.dp, heightDp = 72.dp)
                        val showBlur =
                            remember(show.posterBlurHash) {
                                show.posterBlurHash.toBlurHashPainter(width = 24, height = 36)
                            }
                        if (showUrl != null || showBlur != null) {
                            AsyncImage(
                                model = showUrl,
                                contentDescription = show.seriesName,
                                placeholder = showBlur,
                                error = showBlur,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_film),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = show.seriesName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text =
                                stringResource(
                                    Res.string.downloads_episodes_count,
                                    show.episodeCount,
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        painter =
                            painterResource(
                                if (isExpanded) Res.drawable.ic_chevron_down
                                else Res.drawable.ic_chevron_right,
                            ),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    show.seasons.forEach { season ->
                        Text(
                            text = stringResource(Res.string.season_number, season.seasonNumber),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                        )
                        season.episodes.forEach { ep ->
                            Surface(
                                onClick = {
                                    if (isSelectionMode) onToggleSelectEpisode(ep.id)
                                    else onItemClick(ep)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier =
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (isSelectionMode) {
                                        Checkbox(
                                            checked = ep.id in selectedIds,
                                            onCheckedChange = { onToggleSelectEpisode(ep.id) },
                                        )
                                    }
                                    Text(
                                        text =
                                            stringResource(
                                                Res.string.episode_code,
                                                ep.parentIndexNumber.toString().padStart(2, '0'),
                                                ep.indexNumber.toString().padStart(2, '0'),
                                            ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = ep.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!isSelectionMode) {
                                        TextButton(onClick = { onPlayItem(ep) }) {
                                            Text(stringResource(Res.string.hero_play))
                                        }
                                        IconButton(onClick = { onDeleteClick(ep) }) {
                                            Icon(
                                                painter = painterResource(Res.drawable.ic_trash),
                                                contentDescription =
                                                    stringResource(Res.string.download_remove),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopStorageSummaryCardPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopStorageSummaryCard(
                usedBytes = 14_500_000_000L,
                freeBytes = 120_000_000_000L,
                itemCount = 12,
                onOpenFolder = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopActiveDownloadRowPreview() {
    val sampleMovie =
        FindroidMovie(
            id = Uuid.random(),
            name = "Dune: Part Two",
            originalTitle = null,
            overview = "",
            sources = emptyList(),
            played = false,
            favorite = false,
            canPlay = true,
            canDownload = true,
            runtimeTicks = 0L,
            playbackPositionTicks = 0L,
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
        Surface {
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
        }
    }
}

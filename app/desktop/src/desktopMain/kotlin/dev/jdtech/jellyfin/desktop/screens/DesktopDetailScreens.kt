package dev.jdtech.jellyfin.desktop.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.components.UserAvatar
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.components.DesktopLoadingState
import dev.jdtech.jellyfin.desktop.components.DesktopMediaRow
import dev.jdtech.jellyfin.desktop.components.DesktopMessageState
import dev.jdtech.jellyfin.desktop.components.backdropUrl
import dev.jdtech.jellyfin.desktop.components.posterUrl
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.action_download
import dev.jdtech.jellyfin.desktop.resources.action_favorite
import dev.jdtech.jellyfin.desktop.resources.action_mark_played
import dev.jdtech.jellyfin.desktop.resources.action_mark_unplayed
import dev.jdtech.jellyfin.desktop.resources.action_play
import dev.jdtech.jellyfin.desktop.resources.action_play_remote
import dev.jdtech.jellyfin.desktop.resources.action_resume
import dev.jdtech.jellyfin.desktop.resources.action_unfavorite
import dev.jdtech.jellyfin.desktop.resources.episode_code
import dev.jdtech.jellyfin.desktop.resources.ic_cast
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_download
import dev.jdtech.jellyfin.desktop.resources.ic_heart
import dev.jdtech.jellyfin.desktop.resources.ic_heart_filled
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.desktop.resources.runtime_minutes
import dev.jdtech.jellyfin.desktop.resources.section_cast
import dev.jdtech.jellyfin.desktop.resources.section_episodes
import dev.jdtech.jellyfin.desktop.resources.section_filmography
import dev.jdtech.jellyfin.desktop.resources.section_overview
import dev.jdtech.jellyfin.desktop.resources.section_seasons
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemPerson
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidPerson
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.utils.Downloader
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject

private const val TICKS_PER_MINUTE = 600_000_000L
private const val DETAIL_LOG_TAG = "DesktopDetail"

@Composable
fun DesktopMovieDetailScreen(
    itemId: Uuid,
    refreshTrigger: Int,
    hasRemoteDevice: Boolean,
    onPlay: (FindroidItem) -> Unit,
    onPlayRemote: (Uuid, Long) -> Unit,
    onPersonClick: (Uuid) -> Unit,
    repository: JellyfinRepository = koinInject(),
    downloader: Downloader = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var movie by remember { mutableStateOf<FindroidMovie?>(null) }

    LaunchedEffect(itemId, refreshTrigger) {
        loading = true
        runCatching { repository.getMovie(itemId) }
            .onSuccess { movie = it }
            .onFailure { Logger.w(DETAIL_LOG_TAG, "Failed to load movie detail for $itemId", it) }
        loading = false
    }

    if (loading) {
        DesktopLoadingState()
        return
    }
    val item =
        movie
            ?: run {
                DesktopMessageState(message = stringResource(Res.string.retry))
                return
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
                onPlay = { onPlay(item) },
                onPlayRemote = { onPlayRemote(item.id, item.playbackPositionTicks / 10_000L) },
                onDownload = { scope.launch { downloader.downloadItem(item) } },
                onToggleFavorite = {
                    scope.launch {
                        if (item.favorite) repository.unmarkAsFavorite(item.id)
                        else repository.markAsFavorite(item.id)
                        movie = item.copy(favorite = !item.favorite)
                    }
                },
                onTogglePlayed = {
                    scope.launch {
                        if (item.played) repository.markAsUnplayed(item.id)
                        else repository.markAsPlayed(item.id)
                        movie = item.copy(played = !item.played)
                    }
                },
            )
        }
        if (item.overview.isNotBlank()) {
            item("overview") { OverviewSection(item.overview) }
        }
        if (item.people.isNotEmpty()) {
            item("cast") { CastSection(item.people, onPersonClick) }
        }
    }
}

@Composable
fun DesktopShowDetailScreen(
    itemId: Uuid,
    refreshTrigger: Int,
    onSeasonClick: (Uuid, Uuid, String) -> Unit,
    onPersonClick: (Uuid) -> Unit,
    onItemClick: (FindroidItem) -> Unit,
    repository: JellyfinRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var show by remember { mutableStateOf<FindroidShow?>(null) }
    var seasons by remember { mutableStateOf<List<FindroidSeason>>(emptyList()) }

    LaunchedEffect(itemId, refreshTrigger) {
        loading = true
        runCatching { repository.getShow(itemId) }
            .onSuccess { show = it }
            .onFailure { Logger.w(DETAIL_LOG_TAG, "Failed to load show detail for $itemId", it) }
        runCatching { repository.getSeasons(itemId) }
            .onSuccess { seasons = it }
            .onFailure { Logger.w(DETAIL_LOG_TAG, "Failed to load seasons for show $itemId", it) }
        loading = false
    }

    if (loading) {
        DesktopLoadingState()
        return
    }
    val item = show ?: return

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item("header") {
            DetailBackdropHeader(
                item = item,
                meta =
                    listOfNotNull(item.productionYear?.toString(), item.officialRating)
                        .joinToString(" • "),
                hasRemoteDevice = false,
                onPlay = {
                    seasons.firstOrNull()?.let { onSeasonClick(item.id, it.id, it.name) }
                },
                onPlayRemote = {},
                onDownload = null,
                onToggleFavorite = {
                    scope.launch {
                        if (item.favorite) repository.unmarkAsFavorite(item.id)
                        else repository.markAsFavorite(item.id)
                        show = item.copy(favorite = !item.favorite)
                    }
                },
                onTogglePlayed = {
                    scope.launch {
                        if (item.played) repository.markAsUnplayed(item.id)
                        else repository.markAsPlayed(item.id)
                        show = item.copy(played = !item.played)
                    }
                },
            )
        }
        if (item.overview.isNotBlank()) {
            item("overview") { OverviewSection(item.overview) }
        }
        if (seasons.isNotEmpty()) {
            item("seasons") {
                DesktopMediaRow(
                    title = stringResource(Res.string.section_seasons),
                    items = seasons,
                    onItemClick = { s -> onSeasonClick(item.id, s.id, s.name) },
                )
            }
        }
        if (item.people.isNotEmpty()) {
            item("cast") { CastSection(item.people, onPersonClick) }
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
    repository: JellyfinRepository = koinInject(),
) {
    var loading by remember { mutableStateOf(true) }
    var episodes by remember { mutableStateOf<List<FindroidEpisode>>(emptyList()) }

    LaunchedEffect(seriesId, seasonId, refreshTrigger) {
        loading = true
        runCatching { repository.getEpisodes(seriesId = seriesId, seasonId = seasonId) }
            .onSuccess { episodes = it }
            .onFailure {
                Logger.w(
                    DETAIL_LOG_TAG,
                    "Failed to load episodes for series=$seriesId, season=$seasonId",
                    it,
                )
            }
        loading = false
    }

    if (loading) {
        DesktopLoadingState()
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("title") {
            Text(
                text = title.ifBlank { stringResource(Res.string.section_episodes) },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        items(episodes, key = { it.id.toString() }) { ep ->
            Surface(
                onClick = { onEpisodeClick(ep) },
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
                        ep.backdropUrl()?.let { url ->
                            AsyncImage(
                                model = url,
                                contentDescription = ep.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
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
                                    ep.parentIndexNumber,
                                    ep.indexNumber,
                                ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = ep.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (ep.overview.isNotBlank()) {
                            Text(
                                text = ep.overview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FilledTonalButton(onClick = { onPlayEpisode(ep) }, shape = CircleShape) {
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
    }
}

@Composable
fun DesktopEpisodeDetailScreen(
    itemId: Uuid,
    refreshTrigger: Int,
    hasRemoteDevice: Boolean,
    onPlay: (FindroidItem) -> Unit,
    onPlayRemote: (Uuid, Long) -> Unit,
    repository: JellyfinRepository = koinInject(),
    downloader: Downloader = koinInject(),
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var episode by remember { mutableStateOf<FindroidEpisode?>(null) }

    LaunchedEffect(itemId, refreshTrigger) {
        loading = true
        runCatching { repository.getEpisode(itemId) }
            .onSuccess { episode = it }
            .onFailure { Logger.w(DETAIL_LOG_TAG, "Failed to load episode detail for $itemId", it) }
        loading = false
    }

    if (loading) {
        DesktopLoadingState()
        return
    }
    val item = episode ?: return

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item("header") {
            DetailBackdropHeader(
                item = item,
                meta =
                    "${item.seriesName} • ${stringResource(Res.string.episode_code, item.parentIndexNumber, item.indexNumber)}",
                hasRemoteDevice = hasRemoteDevice,
                onPlay = { onPlay(item) },
                onPlayRemote = { onPlayRemote(item.id, item.playbackPositionTicks / 10_000L) },
                onDownload = { scope.launch { downloader.downloadItem(item) } },
                onToggleFavorite = {
                    scope.launch {
                        if (item.favorite) repository.unmarkAsFavorite(item.id)
                        else repository.markAsFavorite(item.id)
                        episode = item.copy(favorite = !item.favorite)
                    }
                },
                onTogglePlayed = {
                    scope.launch {
                        if (item.played) repository.markAsUnplayed(item.id)
                        else repository.markAsPlayed(item.id)
                        episode = item.copy(played = !item.played)
                    }
                },
            )
        }
        if (item.overview.isNotBlank()) {
            item("overview") { OverviewSection(item.overview) }
        }
    }
}

@Composable
fun DesktopPersonDetailScreen(
    personId: Uuid,
    refreshTrigger: Int,
    onItemClick: (FindroidItem) -> Unit,
    repository: JellyfinRepository = koinInject(),
) {
    var loading by remember { mutableStateOf(true) }
    var person by remember { mutableStateOf<FindroidPerson?>(null) }
    var filmography by remember { mutableStateOf<List<FindroidItem>>(emptyList()) }

    LaunchedEffect(personId, refreshTrigger) {
        loading = true
        runCatching { repository.getPerson(personId) }
            .onSuccess { person = it }
            .onFailure {
                Logger.w(DETAIL_LOG_TAG, "Failed to load person detail for $personId", it)
            }
        runCatching { repository.getPersonItems(listOf(personId)) }
            .onSuccess { filmography = it }
            .onFailure {
                Logger.w(DETAIL_LOG_TAG, "Failed to load filmography for person $personId", it)
            }
        loading = false
    }

    if (loading) {
        DesktopLoadingState()
        return
    }
    val p = person ?: return

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item("bio") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top,
            ) {
                UserAvatar(name = p.name, imageUrl = p.images.primary?.uri, size = 120.dp)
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
        if (filmography.isNotEmpty()) {
            item("filmography") {
                DesktopMediaRow(
                    title = stringResource(Res.string.section_filmography),
                    items = filmography,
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
    onPlay: () -> Unit,
    onPlayRemote: () -> Unit,
    onDownload: (() -> Unit)?,
    onToggleFavorite: () -> Unit,
    onTogglePlayed: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
        item.backdropUrl()?.let { url ->
            AsyncImage(
                model = url,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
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
            item.posterUrl()?.let { poster ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier.width(140.dp).aspectRatio(2f / 3f),
                ) {
                    AsyncImage(
                        model = poster,
                        contentDescription = item.name,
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
                    if (hasRemoteDevice) {
                        FilledTonalButton(onClick = onPlayRemote, shape = CircleShape) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_cast),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(Res.string.action_play_remote))
                        }
                    }
                    if (onDownload != null) {
                        OutlinedButton(onClick = onDownload, shape = CircleShape) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_download),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(Res.string.action_download))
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

@Composable
private fun OverviewSection(overview: String) {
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
            items(people, key = { it.id.toString() }) { person ->
                Column(
                    modifier = Modifier.width(96.dp).clickable { onPersonClick(person.id) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    UserAvatar(name = person.name, imageUrl = person.image.uri, size = 72.dp)
                    Text(
                        text = person.name,
                        style = MaterialTheme.typography.labelMedium,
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
private fun DesktopDetailPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface { OverviewSection("A sample overview paragraph for desktop detail screens.") }
    }
}

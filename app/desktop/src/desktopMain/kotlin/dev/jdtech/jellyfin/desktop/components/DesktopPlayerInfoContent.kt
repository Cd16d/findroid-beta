package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.GoldStar
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetContainer
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.hero_play
import dev.jdtech.jellyfin.desktop.resources.ic_arrow_left
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_right
import dev.jdtech.jellyfin.desktop.resources.ic_imdb
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_rotten_tomatoes_fresh
import dev.jdtech.jellyfin.desktop.resources.ic_rotten_tomatoes_neutral
import dev.jdtech.jellyfin.desktop.resources.ic_rotten_tomatoes_rotten
import dev.jdtech.jellyfin.desktop.resources.ic_star
import dev.jdtech.jellyfin.desktop.resources.ic_tmdb
import dev.jdtech.jellyfin.desktop.resources.ic_tvdb
import dev.jdtech.jellyfin.desktop.resources.ic_user
import dev.jdtech.jellyfin.desktop.resources.player_appeared_in
import dev.jdtech.jellyfin.desktop.resources.player_back
import dev.jdtech.jellyfin.desktop.resources.player_cast
import dev.jdtech.jellyfin.desktop.resources.player_crew
import dev.jdtech.jellyfin.desktop.resources.player_director
import dev.jdtech.jellyfin.desktop.resources.player_no_cast_info
import dev.jdtech.jellyfin.desktop.resources.player_no_crew_info
import dev.jdtech.jellyfin.desktop.resources.player_no_other_items
import dev.jdtech.jellyfin.desktop.resources.player_producer
import dev.jdtech.jellyfin.desktop.resources.player_provider_imdb
import dev.jdtech.jellyfin.desktop.resources.player_provider_rt
import dev.jdtech.jellyfin.desktop.resources.player_provider_tmdb
import dev.jdtech.jellyfin.desktop.resources.player_provider_tvdb
import dev.jdtech.jellyfin.desktop.resources.player_show_less
import dev.jdtech.jellyfin.desktop.resources.player_show_more
import dev.jdtech.jellyfin.desktop.resources.player_writer
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImage
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemPerson
import dev.jdtech.jellyfin.models.FindroidItemPersonImage
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidPerson
import dev.jdtech.jellyfin.models.FindroidPersonKind
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toOptimizedImageModel
import java.util.Locale
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

sealed interface DesktopPlayerInfoDestination {
    data class Person(
        val person: FindroidPerson,
        val items: List<FindroidItem>,
    ) : DesktopPlayerInfoDestination

    data class MediaItem(
        val item: FindroidItem,
        val people: List<FindroidItemPerson>,
    ) : DesktopPlayerInfoDestination
}

/**
 * Exact Desktop port of Android Tablet `PlayerItemInfoContent`:
 * - Artwork, title, subtitle, community star + Rotten Tomatoes rating pills.
 * - Clickable IMDb / TMDb / TVDb / RT provider icon pills.
 * - Expandable synopsis.
 * - Collapsible Cast & Crew sections with circular BlurHash + sized portraits.
 * - In-player X-Ray backstack to explore actors and their filmography without leaving the player.
 */
@Composable
fun DesktopPlayerItemInfoContent(
    currentItem: FindroidItem?,
    fallbackTitle: String,
    fallbackSubtitle: String?,
    currentShow: FindroidShow? = null,
    repository: JellyfinRepository? = null,
    onPlayItem: (FindroidItem) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val backStack = remember(currentItem?.id) { mutableStateListOf<DesktopPlayerInfoDestination>() }
    var isLoading by remember(currentItem?.id) { mutableStateOf(false) }

    fun openPerson(personId: Uuid) {
        val repo = repository ?: return
        scope.launch {
            isLoading = true
            runCatching {
                val person = repo.getPerson(personId)
                val items = repo.getPersonItems(listOf(personId))
                backStack.add(DesktopPlayerInfoDestination.Person(person, items))
            }
            isLoading = false
        }
    }

    fun openMediaItem(target: FindroidItem) {
        val repo = repository ?: return
        scope.launch {
            isLoading = true
            runCatching {
                val fullItem =
                    when (target) {
                        is FindroidMovie -> repo.getMovie(target.id)
                        is FindroidShow -> repo.getShow(target.id)
                        is FindroidEpisode -> repo.getEpisode(target.id)
                        else -> repo.getItem(target.id) ?: target
                    }
                val people =
                    when (fullItem) {
                        is FindroidMovie -> fullItem.people
                        is FindroidShow -> fullItem.people
                        is FindroidEpisode -> fullItem.people
                        else -> emptyList()
                    }
                backStack.add(DesktopPlayerInfoDestination.MediaItem(fullItem, people))
            }
            isLoading = false
        }
    }

    if (isLoading) {
        Box(
            modifier = modifier.fillMaxSize().padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        return
    }

    val currentPlayingRootId = (currentItem as? FindroidEpisode)?.seriesId ?: currentItem?.id
    when (val dest = backStack.lastOrNull()) {
        is DesktopPlayerInfoDestination.Person -> {
            key(dest.person.id) {
                DesktopPlayerPersonDetailContent(
                    person = dest.person,
                    items = dest.items,
                    currentPlayingRootId = currentPlayingRootId,
                    onBack = {
                        if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
                    },
                    onMediaItemClick = ::openMediaItem,
                    onOpenUrl = onOpenUrl,
                    modifier = modifier,
                )
            }
        }
        is DesktopPlayerInfoDestination.MediaItem -> {
            key(dest.item.id) {
                val canPlay =
                    when (val target = dest.item) {
                        is FindroidEpisode -> !target.missing && target.canPlay
                        else -> target.canPlay
                    }
                val isCurrentlyPlaying = dest.item.id == currentItem?.id
                DesktopPlayerMediaDetailsContent(
                    item = dest.item,
                    fallbackTitle = dest.item.name,
                    fallbackSubtitle = null,
                    currentShow = dest.item as? FindroidShow,
                    people = dest.people,
                    onPersonClick = { openPerson(it.id) },
                    onOpenUrl = onOpenUrl,
                    onBack = {
                        if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
                    },
                    onPlay =
                        if (canPlay && !isCurrentlyPlaying) {
                            { onPlayItem(dest.item) }
                        } else null,
                    modifier = modifier,
                )
            }
        }
        null -> {
            val basePeople =
                when (currentItem) {
                    is FindroidMovie -> currentItem.people
                    is FindroidShow -> currentItem.people
                    is FindroidEpisode ->
                        currentItem.people.ifEmpty { currentShow?.people.orEmpty() }
                    else -> emptyList()
                }
            key(currentItem?.id) {
                DesktopPlayerMediaDetailsContent(
                    item = currentItem,
                    fallbackTitle = fallbackTitle,
                    fallbackSubtitle = fallbackSubtitle,
                    currentShow = currentShow,
                    people = basePeople,
                    onPersonClick = { openPerson(it.id) },
                    onOpenUrl = onOpenUrl,
                    onBack = null,
                    onPlay = null,
                    modifier = modifier,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopPlayerMediaDetailsContent(
    item: FindroidItem?,
    fallbackTitle: String,
    fallbackSubtitle: String?,
    currentShow: FindroidShow?,
    people: List<FindroidItemPerson>,
    onPersonClick: (FindroidItemPerson) -> Unit,
    onOpenUrl: (String) -> Unit,
    onBack: (() -> Unit)?,
    onPlay: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isEpisodeArtwork = item is FindroidEpisode || (item == null && currentShow != null)
    val isTvProvider =
        item is FindroidEpisode || item is FindroidShow || (item == null && currentShow != null)
    val title = item?.name?.ifBlank { fallbackTitle } ?: fallbackTitle
    val subtitle =
        when (item) {
            is FindroidEpisode -> {
                val code =
                    if (item.parentIndexNumber > 0 && item.indexNumber > 0) {
                        "S${item.parentIndexNumber}:E${item.indexNumber}"
                    } else if (item.indexNumber > 0) {
                        "E${item.indexNumber}"
                    } else ""
                val seriesName = item.seriesName.ifBlank { currentShow?.name.orEmpty() }
                when {
                    code.isNotBlank() && seriesName.isNotBlank() -> "$code • $seriesName"
                    code.isNotBlank() -> code
                    else -> seriesName.ifBlank { null }
                }
            }
            is FindroidMovie -> {
                val year = item.productionYear?.toString()
                val genres = item.genres.take(2).joinToString(", ")
                when {
                    year != null && genres.isNotBlank() -> "$year • $genres"
                    year != null -> year
                    else -> genres.ifBlank { null }
                }
            }
            is FindroidShow -> {
                val year = item.productionYear?.toString()
                val genres = item.genres.take(2).joinToString(", ")
                when {
                    year != null && genres.isNotBlank() -> "$year • $genres"
                    year != null -> year
                    else -> genres.ifBlank { null }
                }
            }
            else -> fallbackSubtitle
        }

    val communityRating: Float? =
        when (item) {
            is FindroidMovie -> item.communityRating
            is FindroidShow -> item.communityRating
            is FindroidEpisode -> item.communityRating ?: currentShow?.communityRating
            else -> null
        }
    val criticRating: Float? =
        when (item) {
            is FindroidMovie -> item.criticRating
            is FindroidShow -> item.criticRating
            is FindroidEpisode -> item.criticRating ?: currentShow?.criticRating
            else -> null
        }
    val providerIds: Map<String, String> =
        when (item) {
            is FindroidMovie -> item.providerIds
            is FindroidShow -> item.providerIds
            is FindroidEpisode -> item.providerIds.ifEmpty { currentShow?.providerIds.orEmpty() }
            else -> emptyMap()
        }

    val cast =
        remember(people) {
            people
                .filter {
                    it.type == FindroidPersonKind.ACTOR || it.type == FindroidPersonKind.GUEST_STAR
                }
                .distinctBy { it.id to it.role }
        }
    val crew =
        remember(people) {
            people
                .filter {
                    it.type != FindroidPersonKind.ACTOR && it.type != FindroidPersonKind.GUEST_STAR
                }
                .distinctBy { (it.id to it.type) to it.role }
        }

    val artwork = item?.images?.primary ?: item?.images?.showPrimary
    val artworkAspect = if (isEpisodeArtwork) 16f / 9f else 2f / 3f
    val artworkMaxHeight = if (isEpisodeArtwork) 135.dp else 170.dp
    val artworkWidth = if (isEpisodeArtwork) 240.dp else 120.dp
    val optimizedArtwork =
        artwork?.uri.toOptimizedImageModel(widthDp = artworkWidth, heightDp = artworkMaxHeight)
    val blurPlaceholder =
        remember(artwork?.blurHash, isEpisodeArtwork) {
            artwork
                ?.blurHash
                .toBlurHashPainter(
                    width = if (isEpisodeArtwork) 64 else 36,
                    height = if (isEpisodeArtwork) 36 else 54,
                )
        }
    val overview = item?.overview.orEmpty()

    Column(
        modifier =
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (onBack != null) {
            Box(modifier = Modifier.fillMaxWidth()) { DesktopPlayerBackPill(onClick = onBack) }
        }

        // Top Info Card
        Surface(
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.height(artworkMaxHeight).aspectRatio(artworkAspect),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    shadowElevation = 2.dp,
                ) {
                    AsyncImage(
                        model = optimizedArtwork,
                        contentDescription = title,
                        placeholder = blurPlaceholder,
                        error = blurPlaceholder,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (onPlay != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(onClick = onPlay, shape = CircleShape) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_play),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(Res.string.hero_play))
                        }
                    }
                }

                if (communityRating != null || criticRating != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (communityRating != null && communityRating > 0f) {
                            DesktopPlayerRatingPill(
                                iconRes = Res.drawable.ic_star,
                                iconTint = GoldStar,
                                label = String.format(Locale.ROOT, "%.1f", communityRating),
                                onClick = null,
                            )
                        }
                        if (criticRating != null) {
                            val iconRes =
                                if (criticRating >= 60f) Res.drawable.ic_rotten_tomatoes_fresh
                                else Res.drawable.ic_rotten_tomatoes_rotten
                            val rtId = providerIds["RottenTomatoes"]
                            val rtUrl =
                                if (!rtId.isNullOrBlank()) {
                                    if (rtId.startsWith("http")) rtId
                                    else "https://www.rottentomatoes.com/${rtId.trimStart('/')}"
                                } else null
                            DesktopPlayerRatingPill(
                                iconRes = iconRes,
                                label = "${criticRating.toInt()}%",
                                onClick = rtUrl?.let { { onOpenUrl(it) } },
                            )
                        }
                    }
                }

                val hasImdb = !providerIds["Imdb"].isNullOrBlank()
                val hasTmdb = !providerIds["Tmdb"].isNullOrBlank()
                val hasTvdb = !providerIds["Tvdb"].isNullOrBlank()
                val hasRtWithoutCritic =
                    !providerIds["RottenTomatoes"].isNullOrBlank() && criticRating == null
                if (hasImdb || hasTmdb || hasTvdb || hasRtWithoutCritic) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        providerIds["Imdb"]
                            ?.takeIf { it.isNotBlank() }
                            ?.let { imdbId ->
                                DesktopPlayerProviderPill(
                                    iconRes = Res.drawable.ic_imdb,
                                    contentDescription =
                                        stringResource(Res.string.player_provider_imdb),
                                    iconHeight = 16.dp,
                                    onClick = { onOpenUrl("https://www.imdb.com/title/$imdbId/") },
                                )
                            }
                        providerIds["Tmdb"]
                            ?.takeIf { it.isNotBlank() }
                            ?.let { tmdbId ->
                                val type = if (isTvProvider) "tv" else "movie"
                                DesktopPlayerProviderPill(
                                    iconRes = Res.drawable.ic_tmdb,
                                    contentDescription =
                                        stringResource(Res.string.player_provider_tmdb),
                                    iconHeight = 16.dp,
                                    onClick = {
                                        onOpenUrl("https://www.themoviedb.org/$type/$tmdbId")
                                    },
                                )
                            }
                        providerIds["Tvdb"]
                            ?.takeIf { it.isNotBlank() }
                            ?.let { tvdbId ->
                                val type = if (isTvProvider) "series" else "movie"
                                DesktopPlayerProviderPill(
                                    iconRes = Res.drawable.ic_tvdb,
                                    contentDescription =
                                        stringResource(Res.string.player_provider_tvdb),
                                    iconHeight = 18.dp,
                                    onClick = {
                                        onOpenUrl("https://thetvdb.com/dereferrer/$type/$tvdbId")
                                    },
                                )
                            }
                        if (hasRtWithoutCritic) {
                            val rtId = providerIds["RottenTomatoes"].orEmpty()
                            val url =
                                if (rtId.startsWith("http")) rtId
                                else "https://www.rottentomatoes.com/${rtId.trimStart('/')}"
                            DesktopPlayerProviderPill(
                                iconRes = Res.drawable.ic_rotten_tomatoes_neutral,
                                contentDescription = stringResource(Res.string.player_provider_rt),
                                iconHeight = 18.dp,
                                onClick = { onOpenUrl(url) },
                            )
                        }
                    }
                }

                if (overview.isNotBlank()) {
                    var isExpanded by remember(title, overview) { mutableStateOf(false) }
                    var canExpand by remember(title, overview) { mutableStateOf(false) }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                if (!canExpand && result.hasVisualOverflow) {
                                    canExpand = true
                                }
                            },
                        )
                        if (canExpand || isExpanded) {
                            Text(
                                text =
                                    stringResource(
                                        if (isExpanded) Res.string.player_show_less
                                        else Res.string.player_show_more,
                                    ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier =
                                    Modifier.clip(RoundedCornerShape(4.dp))
                                        .clickable { isExpanded = !isExpanded }
                                        .padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        if (cast.isNotEmpty()) {
            DesktopPlayerPeopleSectionCard(
                title = stringResource(Res.string.player_cast),
                count = cast.size,
                people = cast,
                onPersonClick = onPersonClick,
                emptyMessage = stringResource(Res.string.player_no_cast_info),
            )
        }
        if (crew.isNotEmpty()) {
            DesktopPlayerPeopleSectionCard(
                title = stringResource(Res.string.player_crew),
                count = crew.size,
                people = crew,
                onPersonClick = onPersonClick,
                emptyMessage = stringResource(Res.string.player_no_crew_info),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopPlayerPersonDetailContent(
    person: FindroidPerson,
    items: List<FindroidItem>,
    currentPlayingRootId: Uuid?,
    onBack: () -> Unit,
    onMediaItemClick: (FindroidItem) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DesktopPlayerBackPill(onClick = onBack)

        Surface(
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val image = person.images.primary
                val imageUri = image?.uri.toOptimizedImageModel(widthDp = 96.dp, heightDp = 96.dp)
                val blurPlaceholder =
                    remember(image?.blurHash) {
                        image?.blurHash.toBlurHashPainter(width = 36, height = 36)
                    }
                Box(
                    modifier =
                        Modifier.size(96.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_user),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                    if (imageUri != null || blurPlaceholder != null) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = person.name,
                            placeholder = blurPlaceholder,
                            error = blurPlaceholder,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }

                Text(
                    text = person.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                val hasImdb = !person.providerIds["Imdb"].isNullOrBlank()
                val hasTmdb = !person.providerIds["Tmdb"].isNullOrBlank()
                val hasTvdb = !person.providerIds["Tvdb"].isNullOrBlank()
                if (hasImdb || hasTmdb || hasTvdb) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        person.providerIds["Imdb"]
                            ?.takeIf { it.isNotBlank() }
                            ?.let { imdbId ->
                                val url =
                                    if (imdbId.startsWith("http")) imdbId
                                    else "https://www.imdb.com/name/$imdbId/"
                                DesktopPlayerProviderPill(
                                    iconRes = Res.drawable.ic_imdb,
                                    contentDescription =
                                        stringResource(Res.string.player_provider_imdb),
                                    iconHeight = 16.dp,
                                    onClick = { onOpenUrl(url) },
                                )
                            }
                        person.providerIds["Tmdb"]
                            ?.takeIf { it.isNotBlank() }
                            ?.let { tmdbId ->
                                val url =
                                    if (tmdbId.startsWith("http")) tmdbId
                                    else "https://www.themoviedb.org/person/$tmdbId"
                                DesktopPlayerProviderPill(
                                    iconRes = Res.drawable.ic_tmdb,
                                    contentDescription =
                                        stringResource(Res.string.player_provider_tmdb),
                                    iconHeight = 16.dp,
                                    onClick = { onOpenUrl(url) },
                                )
                            }
                        person.providerIds["Tvdb"]
                            ?.takeIf { it.isNotBlank() }
                            ?.let { tvdbId ->
                                val url =
                                    if (tvdbId.startsWith("http")) tvdbId
                                    else "https://thetvdb.com/people/$tvdbId"
                                DesktopPlayerProviderPill(
                                    iconRes = Res.drawable.ic_tvdb,
                                    contentDescription =
                                        stringResource(Res.string.player_provider_tvdb),
                                    iconHeight = 18.dp,
                                    onClick = { onOpenUrl(url) },
                                )
                            }
                    }
                }

                if (person.overview.isNotBlank()) {
                    var isExpanded by remember(person.id) { mutableStateOf(false) }
                    var canExpand by remember(person.id) { mutableStateOf(false) }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = person.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { result ->
                                if (!canExpand && result.hasVisualOverflow) {
                                    canExpand = true
                                }
                            },
                        )
                        if (canExpand || isExpanded) {
                            Text(
                                text =
                                    stringResource(
                                        if (isExpanded) Res.string.player_show_less
                                        else Res.string.player_show_more,
                                    ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier =
                                    Modifier.clip(RoundedCornerShape(4.dp))
                                        .clickable { isExpanded = !isExpanded }
                                        .padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // Collapsible "Appeared in" filmography
        var isFilmographyExpanded by rememberSaveable(person.id) { mutableStateOf(true) }
        val chevronAngle by
            animateFloatAsState(
                targetValue = if (isFilmographyExpanded) 180f else 0f,
                animationSpec = tween(200),
                label = "filmographyChevron",
            )
        Surface(
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { isFilmographyExpanded = !isFilmographyExpanded }
                            .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.player_appeared_in),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (items.isNotEmpty()) {
                            Text(
                                text = "(${items.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(
                        painter = painterResource(Res.drawable.ic_chevron_down),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp).rotate(chevronAngle),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AnimatedVisibility(
                    visible = isFilmographyExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        if (items.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.player_no_other_items),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(items, key = { it.id }) { media ->
                                    DesktopPlayerHorizontalMediaCard(
                                        item = media,
                                        isCurrentlyPlaying = media.id == currentPlayingRootId,
                                        onClick = { onMediaItemClick(media) },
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

@Composable
private fun DesktopPlayerBackPill(onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_arrow_left),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(Res.string.player_back),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DesktopPlayerRatingPill(
    iconRes: DrawableResource,
    label: String,
    onClick: (() -> Unit)?,
    iconTint: Color = Color.Unspecified,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        onClick = onClick ?: {},
        enabled = onClick != null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = iconTint,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DesktopPlayerProviderPill(
    iconRes: DrawableResource,
    contentDescription: String,
    iconHeight: Dp,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(iconHeight),
            )
        }
    }
}

@Composable
private fun DesktopPlayerPeopleSectionCard(
    title: String,
    count: Int,
    people: List<FindroidItemPerson>,
    onPersonClick: (FindroidItemPerson) -> Unit,
    emptyMessage: String,
) {
    var isExpanded by rememberSaveable(title) { mutableStateOf(true) }
    val rotationAngle by
        animateFloatAsState(
            targetValue = if (isExpanded) 180f else 0f,
            animationSpec = tween(200),
            label = "desktopPeopleChevron",
        )

    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { isExpanded = !isExpanded }
                        .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (count > 0) {
                        Text(
                            text = "($count)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(
                    painter = painterResource(Res.drawable.ic_chevron_down),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).rotate(rotationAngle),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (people.isEmpty()) {
                        Text(
                            text = emptyMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        people.forEachIndexed { idx, person ->
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onPersonClick(person) }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val img = person.image
                                val imageUri =
                                    img.uri.toOptimizedImageModel(widthDp = 44.dp, heightDp = 44.dp)
                                val blurPlaceholder =
                                    remember(img.blurHash) {
                                        img.blurHash.toBlurHashPainter(width = 24, height = 24)
                                    }
                                Box(
                                    modifier =
                                        Modifier.size(44.dp)
                                            .clip(CircleShape)
                                            .background(
                                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_user),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                        tint =
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.6f,
                                            ),
                                    )
                                    if (imageUri != null || blurPlaceholder != null) {
                                        AsyncImage(
                                            model = imageUri,
                                            contentDescription = person.name,
                                            placeholder = blurPlaceholder,
                                            error = blurPlaceholder,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = person.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val roleText =
                                        person.role.ifBlank {
                                            when (person.type) {
                                                FindroidPersonKind.DIRECTOR ->
                                                    stringResource(Res.string.player_director)
                                                FindroidPersonKind.WRITER ->
                                                    stringResource(Res.string.player_writer)
                                                FindroidPersonKind.PRODUCER ->
                                                    stringResource(Res.string.player_producer)
                                                else ->
                                                    person.type.name
                                                        .lowercase(Locale.ROOT)
                                                        .replaceFirstChar {
                                                            it.titlecase(Locale.ROOT)
                                                        }
                                            }
                                        }
                                    if (roleText.isNotBlank()) {
                                        Text(
                                            text = roleText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Icon(
                                    painter = painterResource(Res.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint =
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.5f,
                                        ),
                                )
                            }
                            if (idx < people.lastIndex) {
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.05f),
                                    modifier = Modifier.padding(start = 56.dp),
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
private fun DesktopPlayerHorizontalMediaCard(
    item: FindroidItem,
    isCurrentlyPlaying: Boolean,
    onClick: () -> Unit,
) {
    val image = (item as? FindroidEpisode)?.images?.showPrimary ?: item.images.primary
    val imageUri = image?.uri.toOptimizedImageModel(widthDp = 112.dp, heightDp = 168.dp)
    val blurPlaceholder =
        remember(image?.blurHash) { image?.blurHash.toBlurHashPainter(width = 36, height = 54) }
    val year =
        when (item) {
            is FindroidMovie -> item.productionYear?.toString()
            is FindroidShow -> item.productionYear?.toString()
            is FindroidEpisode -> item.premiereDate?.year?.toString()
            else -> null
        }

    Column(
        modifier =
            Modifier.width(112.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border =
                if (isCurrentlyPlaying) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                else BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f),
        ) {
            AsyncImage(
                model = imageUri,
                contentDescription = item.name,
                placeholder = blurPlaceholder,
                error = blurPlaceholder,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Text(
            text = item.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!year.isNullOrBlank()) {
            Text(
                text = year,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun previewInfoMovie(): FindroidMovie =
    FindroidMovie(
        id = Uuid.parse("00000000-0000-0000-0000-000000000099"),
        name = "Interstellar",
        originalTitle = null,
        overview =
            "When Earth becomes uninhabitable in the future, a farmer and ex-NASA pilot, Joseph Cooper, is tasked to pilot a spacecraft, along with a team of researchers, to find a new planet for humans.",
        sources = emptyList(),
        played = false,
        favorite = true,
        canPlay = true,
        canDownload = true,
        runtimeTicks = 101_400_000_000L,
        playbackPositionTicks = 0L,
        premiereDate = null,
        people =
            listOf(
                FindroidItemPerson(
                    id = Uuid.parse("00000000-0000-0000-0000-000000000011"),
                    name = "Matthew McConaughey",
                    type = FindroidPersonKind.ACTOR,
                    role = "Cooper",
                    image = FindroidItemPersonImage(null, "LEHV6nWB2yk8pyo0adR*.7kCMdnj"),
                ),
                FindroidItemPerson(
                    id = Uuid.parse("00000000-0000-0000-0000-000000000012"),
                    name = "Christopher Nolan",
                    type = FindroidPersonKind.DIRECTOR,
                    role = "",
                    image = FindroidItemPersonImage(null, null),
                ),
            ),
        genres = listOf("Sci-Fi", "Drama"),
        communityRating = 8.7f,
        officialRating = "PG-13",
        status = "",
        productionYear = 2014,
        endDate = null,
        trailer = null,
        images =
            FindroidImages(
                primary = FindroidImage(null, "LEHV6nWB2yk8pyo0adR*.7kCMdnj"),
            ),
        chapters = emptyList(),
        trickplayInfo = null,
        criticRating = 73f,
        providerIds = mapOf("Imdb" to "tt0816692", "Tmdb" to "157336"),
    )

@Preview
@Composable
private fun DesktopPlayerInfoMoviePreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.width(384.dp).height(640.dp).padding(16.dp)) {
                DesktopPlayerMediaDetailsContent(
                    item = previewInfoMovie(),
                    fallbackTitle = "Interstellar",
                    fallbackSubtitle = null,
                    currentShow = null,
                    people = previewInfoMovie().people,
                    onPersonClick = {},
                    onOpenUrl = {},
                    onBack = null,
                    onPlay = null,
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopPlayerPersonDetailPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.width(384.dp).height(640.dp).padding(16.dp)) {
                DesktopPlayerPersonDetailContent(
                    person =
                        FindroidPerson(
                            id = Uuid.parse("00000000-0000-0000-0000-000000000011"),
                            name = "Matthew McConaughey",
                            overview =
                                "Academy Award-winning American actor known for Interstellar, Dallas Buyers Club, and True Detective.",
                            images =
                                FindroidImages(
                                    primary = FindroidImage(null, "LEHV6nWB2yk8pyo0adR*.7kCMdnj"),
                                ),
                            providerIds = mapOf("Imdb" to "nm0000190", "Tmdb" to "10297"),
                        ),
                    items = listOf(previewInfoMovie()),
                    currentPlayingRootId = null,
                    onBack = {},
                    onMediaItemClick = {},
                    onOpenUrl = {},
                )
            }
        }
    }
}

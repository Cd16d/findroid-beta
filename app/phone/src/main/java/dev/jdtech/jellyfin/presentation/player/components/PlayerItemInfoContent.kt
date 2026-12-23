package dev.jdtech.jellyfin.presentation.player.components

import android.content.Intent
import android.net.Uri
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.dummy.dummyEpisode
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.core.presentation.dummy.dummyPersonDetail
import dev.jdtech.jellyfin.core.presentation.dummy.dummyShow
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetContainer
import dev.jdtech.jellyfin.core.presentation.theme.Yellow
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidItemPerson
import dev.jdtech.jellyfin.models.FindroidItemPersonImage
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidPerson
import dev.jdtech.jellyfin.models.FindroidPersonKind
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.domain.models.PlayerImages
import dev.jdtech.jellyfin.player.local.presentation.PlayerCollectionSection
import dev.jdtech.jellyfin.player.local.presentation.PlayerInfoDestination
import dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toOptimizedImageUri
import java.util.Locale
import kotlin.uuid.Uuid

/**
 * In-player information view presenting movie, series, or episode artwork, metadata, ratings,
 * external provider links, overview, Cast/Crew sections, collections, and in-player actor/media
 * exploration.
 *
 * @param viewModel Active [PlayerViewModel] supplying playback state and media details.
 * @param onPlayItem Callback invoked when the user starts playback of an inspected item.
 * @param modifier Optional [Modifier] applied to root container.
 */
@Composable
fun PlayerItemInfoContent(
    viewModel: PlayerViewModel,
    onPlayItem: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val openUrl: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri())
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    if (uiState.isLoadingInfoDestination) {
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

    val currentPlayingRootId = uiState.seriesId ?: uiState.currentItem?.id
    when (val destination = uiState.infoBackStack.lastOrNull()) {
        is PlayerInfoDestination.Person -> {
            key(destination.person.id) {
                PlayerPersonDetailContent(
                    person = destination.person,
                    items = destination.items,
                    currentPlayingRootId = currentPlayingRootId,
                    onBack = { viewModel.popInfoDestination() },
                    onMediaItemClick = { item -> viewModel.selectInfoItem(item) },
                    onOpenUrl = openUrl,
                    modifier = modifier,
                )
            }
        }

        is PlayerInfoDestination.MediaItem -> {
            key(destination.item.id) {
                val canPlayItem =
                    when (val target = destination.item) {
                        is FindroidEpisode -> !target.missing && target.canPlay
                        else -> target.canPlay
                    }
                val isCurrentlyPlaying = destination.item.id == uiState.currentItem?.id
                PlayerMediaDetailsContent(
                    item = destination.item,
                    fallbackTitle = destination.item.name,
                    fallbackSubtitle = null,
                    fallbackImages = null,
                    currentShow = destination.item as? FindroidShow,
                    people = destination.people,
                    collections = destination.collections,
                    currentPlayingRootId = currentPlayingRootId,
                    onPersonClick = { person -> viewModel.selectPerson(person.id) },
                    onMediaItemClick = { item -> viewModel.selectInfoItem(item) },
                    onOpenUrl = openUrl,
                    onBack = { viewModel.popInfoDestination() },
                    onPlay =
                        if (canPlayItem && !isCurrentlyPlaying) {
                            {
                                viewModel.playInfoItem(destination.item)
                                onPlayItem()
                            }
                        } else {
                            null
                        },
                    modifier = modifier,
                )
            }
        }

        null -> {
            key(uiState.currentItem?.id) {
                PlayerMediaDetailsContent(
                    item = uiState.currentItem,
                    fallbackTitle = uiState.currentItemTitle,
                    fallbackSubtitle = uiState.currentItemSubtitle,
                    fallbackImages = uiState.currentImages,
                    currentShow = uiState.currentShow,
                    people = uiState.currentItemPeople,
                    collections = uiState.currentItemCollections,
                    currentPlayingRootId = currentPlayingRootId,
                    onPersonClick = { person -> viewModel.selectPerson(person.id) },
                    onMediaItemClick = { item -> viewModel.selectInfoItem(item) },
                    onOpenUrl = openUrl,
                    onBack = null,
                    onPlay = null,
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun PlayerMediaDetailsContent(
    item: FindroidItem?,
    fallbackTitle: String,
    fallbackSubtitle: String?,
    fallbackImages: PlayerImages?,
    currentShow: FindroidShow?,
    people: List<FindroidItemPerson>,
    collections: List<PlayerCollectionSection>,
    currentPlayingRootId: Uuid?,
    onPersonClick: (FindroidItemPerson) -> Unit,
    onMediaItemClick: (FindroidItem) -> Unit,
    onOpenUrl: (String) -> Unit,
    onBack: (() -> Unit)?,
    onPlay: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isEpisodeArtwork = item is FindroidEpisode || (item == null && currentShow != null)
    val isTvProvider =
        item is FindroidEpisode || item is FindroidShow || (item == null && currentShow != null)
    val title = item?.name?.ifBlank { fallbackTitle } ?: fallbackTitle

    val subtitle: String? =
        when (item) {
            is FindroidEpisode -> {
                val episodeCode =
                    if (item.parentIndexNumber > 0 && item.indexNumber > 0) {
                        "S${item.parentIndexNumber}:E${item.indexNumber}"
                    } else if (item.indexNumber > 0) {
                        "E${item.indexNumber}"
                    } else {
                        ""
                    }
                val seriesName = item.seriesName.ifBlank { currentShow?.name.orEmpty() }
                when {
                    episodeCode.isNotBlank() && seriesName.isNotBlank() ->
                        "$episodeCode • $seriesName"
                    episodeCode.isNotBlank() -> episodeCode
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
            is FindroidEpisode ->
                item.providerIds.ifEmpty { currentShow?.providerIds ?: emptyMap() }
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

    val artworkUri =
        item?.images?.primary?.uri?.let(android.net.Uri::parse) ?: fallbackImages?.primary?.uri
    val artworkBlurHash = item?.images?.primary?.blurHash ?: fallbackImages?.primary?.blurHash

    PlayerItemInfoLayout(
        title = title,
        subtitle = subtitle,
        artworkUri = artworkUri,
        artworkBlurHash = artworkBlurHash,
        isEpisodeArtwork = isEpisodeArtwork,
        isTvProvider = isTvProvider,
        communityRating = communityRating,
        criticRating = criticRating,
        providerIds = providerIds,
        overview = item?.overview.orEmpty(),
        cast = cast,
        crew = crew,
        collections = collections,
        currentPlayingRootId = currentPlayingRootId,
        onPersonClick = onPersonClick,
        onMediaItemClick = onMediaItemClick,
        onOpenUrl = onOpenUrl,
        onBack = onBack,
        onPlay = onPlay,
        modifier = modifier,
    )
}

/**
 * Stateless layout displaying media details, ratings, providers, overview, cast/crew, and
 * collections.
 */
@Composable
private fun PlayerItemInfoLayout(
    title: String,
    subtitle: String?,
    artworkUri: Uri?,
    artworkBlurHash: String?,
    isEpisodeArtwork: Boolean,
    isTvProvider: Boolean,
    communityRating: Float?,
    criticRating: Float?,
    providerIds: Map<String, String>,
    overview: String,
    cast: List<FindroidItemPerson>,
    crew: List<FindroidItemPerson>,
    onPersonClick: (FindroidItemPerson) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    collections: List<PlayerCollectionSection> = emptyList(),
    currentPlayingRootId: Uuid? = null,
    onBack: (() -> Unit)? = null,
    onPlay: (() -> Unit)? = null,
    onMediaItemClick: (FindroidItem) -> Unit = {},
) {
    val scrollState = rememberScrollState()
    val artworkAspectRatio = if (isEpisodeArtwork) 16f / 9f else 2f / 3f
    val blurHashPainter = remember(artworkBlurHash) { artworkBlurHash.toBlurHashPainter() }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(scrollState).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (onBack != null) {
            Box(modifier = Modifier.fillMaxWidth()) {
                PlayerBackPill(onClick = onBack)
            }
        }

        // Top Info Card (Poster, Title, Ratings, Providers, Synopsis)
        Surface(
            shape = CentralShapes.GroupSingle,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Artwork Poster Header
                val artworkMaxHeight = if (isEpisodeArtwork) 135.dp else 170.dp
                Surface(
                    modifier = Modifier.height(artworkMaxHeight).aspectRatio(artworkAspectRatio),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    shadowElevation = 2.dp,
                ) {
                    val optimizedUri =
                        artworkUri.toOptimizedImageUri(
                            widthDp = if (isEpisodeArtwork) 240.dp else 120.dp,
                            heightDp = artworkMaxHeight,
                        )
                    AsyncImage(
                        model = optimizedUri,
                        contentDescription = title,
                        placeholder = blurHashPainter,
                        error = blurHashPainter,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }

                // 2. Title, Subtitle & Optional Play Action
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
                        Button(
                            onClick = onPlay,
                            shape = CircleShape,
                        ) {
                            Icon(
                                painter = painterResource(id = CoreR.drawable.ic_play),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(id = CoreR.string.play))
                        }
                    }
                }

                // 3. Ratings (Community Stars & Critic Scores)
                val hasCommunityScore = communityRating != null
                val hasCriticScore = criticRating != null

                if (hasCommunityScore || hasCriticScore) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Community Score (Neutral yellow star representation)
                        if (communityRating != null) {
                            PlayerRatingPill(
                                iconRes = CoreR.drawable.ic_star,
                                iconTint = Yellow,
                                label = String.format(Locale.ROOT, "%.1f", communityRating),
                                onClick = null,
                            )
                        }

                        // Critic Score
                        if (criticRating != null) {
                            val iconRes =
                                when {
                                    criticRating >= 60f -> CoreR.drawable.ic_rotten_tomatoes_fresh
                                    else -> CoreR.drawable.ic_rotten_tomatoes_rotten
                                }
                            val rtId = providerIds["RottenTomatoes"]
                            val rtUrl =
                                if (!rtId.isNullOrBlank()) {
                                    if (rtId.startsWith("http")) rtId
                                    else "https://www.rottentomatoes.com/$rtId"
                                } else {
                                    null
                                }

                            PlayerRatingPill(
                                iconRes = iconRes,
                                label = "${criticRating.toInt()}%",
                                onClick = rtUrl?.let { { onOpenUrl(it) } },
                            )
                        }
                    }
                }

                // 4. External Data Provider Links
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
                        // IMDb
                        val imdbId = providerIds["Imdb"]
                        if (!imdbId.isNullOrBlank()) {
                            PlayerProviderIconPill(
                                iconRes = CoreR.drawable.ic_imdb,
                                contentDescription =
                                    stringResource(id = PlayerR.string.provider_imdb),
                                iconHeight = 16.dp,
                                onClick = { onOpenUrl("https://www.imdb.com/title/$imdbId/") },
                            )
                        }

                        // TheMovieDb (TMDb)
                        val tmdbId = providerIds["Tmdb"]
                        if (!tmdbId.isNullOrBlank()) {
                            val type = if (isTvProvider) "tv" else "movie"
                            PlayerProviderIconPill(
                                iconRes = CoreR.drawable.ic_tmdb,
                                contentDescription =
                                    stringResource(id = PlayerR.string.provider_tmdb),
                                iconHeight = 16.dp,
                                onClick = { onOpenUrl("https://www.themoviedb.org/$type/$tmdbId") },
                            )
                        }

                        // TheTVDB
                        val tvdbId = providerIds["Tvdb"]
                        if (!tvdbId.isNullOrBlank()) {
                            val type = if (isTvProvider) "series" else "movie"
                            PlayerProviderIconPill(
                                iconRes = CoreR.drawable.ic_tvdb,
                                contentDescription =
                                    stringResource(id = PlayerR.string.provider_tvdb),
                                iconHeight = 18.dp,
                                onClick = {
                                    onOpenUrl("https://thetvdb.com/dereferrer/$type/$tvdbId")
                                },
                            )
                        }

                        // Rotten Tomatoes link (if no critic score was present above)
                        val rtId = providerIds["RottenTomatoes"]
                        if (!rtId.isNullOrBlank() && criticRating == null) {
                            val url =
                                if (rtId.startsWith("http")) rtId
                                else "https://www.rottentomatoes.com/$rtId"
                            PlayerProviderIconPill(
                                iconRes = CoreR.drawable.ic_rotten_tomatoes_neutral,
                                contentDescription =
                                    stringResource(id = PlayerR.string.provider_rotten_tomatoes),
                                iconHeight = 18.dp,
                                onClick = { onOpenUrl(url) },
                            )
                        }
                    }
                }

                // 5. Expandable Description / Overview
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
                            onTextLayout = { textLayoutResult ->
                                if (!canExpand && textLayoutResult.hasVisualOverflow) {
                                    canExpand = true
                                }
                            },
                        )
                        if (canExpand || isExpanded) {
                            Text(
                                text =
                                    stringResource(
                                        if (isExpanded) PlayerR.string.show_less
                                        else PlayerR.string.show_more,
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

        // 6. Collapsible Cast Section Card
        if (cast.isNotEmpty()) {
            PlayerPeopleSectionCard(
                title = stringResource(id = PlayerR.string.cast),
                count = cast.size,
                people = cast,
                onPersonClick = onPersonClick,
                emptyMessage = stringResource(id = PlayerR.string.no_cast_info),
            )
        }

        // 7. Collapsible Crew Section Card
        if (crew.isNotEmpty()) {
            PlayerPeopleSectionCard(
                title = stringResource(id = PlayerR.string.crew),
                count = crew.size,
                people = crew,
                onPersonClick = onPersonClick,
                emptyMessage = stringResource(id = PlayerR.string.no_crew_info),
            )
        }

        // 8. Collections (BoxSets) containing this movie or series
        collections.forEach { collection ->
            PlayerMediaCollectionSectionCard(
                title = collection.name,
                items = collection.items,
                currentPlayingRootId = currentPlayingRootId,
                onItemClick = onMediaItemClick,
            )
        }
    }
}

/** Pill-shaped back navigation button shared across in-player detail sub-views. */
@Composable
private fun PlayerBackPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        onClick = onClick,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(id = CoreR.drawable.ic_arrow_left),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(id = CoreR.string.back),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Clickable rating pill with reviewer/platform branding icon and formatted score. */
@Composable
private fun PlayerRatingPill(
    iconRes: Int,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    iconTint: Color = Color.Unspecified,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        onClick = onClick ?: {},
        enabled = onClick != null,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = iconRes),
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

/** Icon-only clickable provider pill displaying solely the provider's logo. */
@Composable
private fun PlayerProviderIconPill(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconHeight: Dp = 18.dp,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        onClick = onClick,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(iconHeight),
            )
        }
    }
}

/** Collapsible section card hosting vertical rows of people (Cast or Crew). */
@Composable
private fun PlayerPeopleSectionCard(
    title: String,
    count: Int,
    people: List<FindroidItemPerson>,
    onPersonClick: (FindroidItemPerson) -> Unit,
    modifier: Modifier = Modifier,
    emptyMessage: String = "",
) {
    var isExpanded by rememberSaveable(title) { mutableStateOf(true) }
    val rotationAngle by
        animateFloatAsState(
            targetValue = if (isExpanded) 180f else 0f,
            animationSpec = tween(durationMillis = 200),
            label = "peopleChevronRotation",
        )

    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth(),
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
                    painter = painterResource(id = CoreR.drawable.ic_chevron_down),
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
                        people.forEachIndexed { index, person ->
                            PlayerPersonRow(
                                person = person,
                                onClick = { onPersonClick(person) },
                            )
                            if (index < people.lastIndex) {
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

/** Single person row within a Cast or Crew section card. */
@Composable
private fun PlayerPersonRow(
    person: FindroidItemPerson,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val image = person.image
        val imageUri = image.uri.toOptimizedImageUri(widthDp = 44.dp, heightDp = 44.dp)
        val blurPlaceholder = remember(image.blurHash) { image.blurHash.toBlurHashPainter() }

        Box(
            modifier =
                Modifier.size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = CoreR.drawable.ic_user),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
            AsyncImage(
                model = imageUri,
                contentDescription = null,
                placeholder = blurPlaceholder,
                error = blurPlaceholder,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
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
                        FindroidPersonKind.DIRECTOR -> stringResource(id = PlayerR.string.director)
                        FindroidPersonKind.WRITER -> stringResource(id = PlayerR.string.writer)
                        FindroidPersonKind.PRODUCER -> stringResource(id = PlayerR.string.producer)
                        else ->
                            person.type.name.lowercase().replaceFirstChar {
                                if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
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
            painter = painterResource(id = CoreR.drawable.ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
    }
}

/**
 * In-player person exploration view (Amazon X-Ray style) showing photo, name, bio, and other server
 * items starring this person.
 */
@Composable
private fun PlayerPersonDetailContent(
    person: FindroidPerson,
    items: List<FindroidItem>,
    onBack: () -> Unit,
    onMediaItemClick: (FindroidItem) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    currentPlayingRootId: Uuid? = null,
) {
    Column(
        modifier =
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Back button pill
        PlayerBackPill(onClick = onBack)

        // 2. Profile Card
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
                val imageUri = image?.uri.toOptimizedImageUri(widthDp = 96.dp, heightDp = 96.dp)
                val blurPlaceholder =
                    remember(image?.blurHash) { image?.blurHash.toBlurHashPainter() }

                Box(
                    modifier =
                        Modifier.size(96.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = CoreR.drawable.ic_user),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                    AsyncImage(
                        model = imageUri,
                        contentDescription = null,
                        placeholder = blurPlaceholder,
                        error = blurPlaceholder,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }

                Text(
                    text = person.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                // External Data Provider Links for Person
                val hasImdb = !person.providerIds["Imdb"].isNullOrBlank()
                val hasTmdb = !person.providerIds["Tmdb"].isNullOrBlank()
                val hasTvdb = !person.providerIds["Tvdb"].isNullOrBlank()

                if (hasImdb || hasTmdb || hasTvdb) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val imdbId = person.providerIds["Imdb"]
                        if (!imdbId.isNullOrBlank()) {
                            val url =
                                if (imdbId.startsWith("http")) imdbId
                                else "https://www.imdb.com/name/$imdbId/"
                            PlayerProviderIconPill(
                                iconRes = CoreR.drawable.ic_imdb,
                                contentDescription =
                                    stringResource(id = PlayerR.string.provider_imdb),
                                iconHeight = 16.dp,
                                onClick = { onOpenUrl(url) },
                            )
                        }

                        val tmdbId = person.providerIds["Tmdb"]
                        if (!tmdbId.isNullOrBlank()) {
                            val url =
                                if (tmdbId.startsWith("http")) tmdbId
                                else "https://www.themoviedb.org/person/$tmdbId"
                            PlayerProviderIconPill(
                                iconRes = CoreR.drawable.ic_tmdb,
                                contentDescription =
                                    stringResource(id = PlayerR.string.provider_tmdb),
                                iconHeight = 16.dp,
                                onClick = { onOpenUrl(url) },
                            )
                        }

                        val tvdbId = person.providerIds["Tvdb"]
                        if (!tvdbId.isNullOrBlank()) {
                            val url =
                                if (tvdbId.startsWith("http")) tvdbId
                                else "https://thetvdb.com/people/$tvdbId"
                            PlayerProviderIconPill(
                                iconRes = CoreR.drawable.ic_tvdb,
                                contentDescription =
                                    stringResource(id = PlayerR.string.provider_tvdb),
                                iconHeight = 18.dp,
                                onClick = { onOpenUrl(url) },
                            )
                        }
                    }
                }

                // Overview / Biography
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
                            onTextLayout = { textLayoutResult ->
                                if (!canExpand && textLayoutResult.hasVisualOverflow) {
                                    canExpand = true
                                }
                            },
                        )
                        if (canExpand || isExpanded) {
                            Text(
                                text =
                                    stringResource(
                                        if (isExpanded) PlayerR.string.show_less
                                        else PlayerR.string.show_more,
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

        // 3. Server Items ("Appeared in")
        PlayerMediaCollectionSectionCard(
            title = stringResource(id = PlayerR.string.appeared_in),
            items = items,
            currentPlayingRootId = currentPlayingRootId,
            onItemClick = onMediaItemClick,
            emptyMessage = stringResource(id = PlayerR.string.no_other_items_found),
        )
    }
}

/**
 * Collapsible section card hosting a horizontal carousel of media cards with cover, title, year,
 * and rating. Shared between collection listings and actor filmography.
 */
@Composable
private fun PlayerMediaCollectionSectionCard(
    title: String,
    items: List<FindroidItem>,
    currentPlayingRootId: Uuid?,
    onItemClick: (FindroidItem) -> Unit,
    modifier: Modifier = Modifier,
    emptyMessage: String = "",
) {
    var isExpanded by rememberSaveable(title) { mutableStateOf(true) }
    val rotationAngle by
        animateFloatAsState(
            targetValue = if (isExpanded) 180f else 0f,
            animationSpec = tween(durationMillis = 200),
            label = "mediaCollectionChevronRotation",
        )

    Surface(
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth(),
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
                    if (items.isNotEmpty()) {
                        Text(
                            text = "(${items.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Icon(
                    painter = painterResource(id = CoreR.drawable.ic_chevron_down),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).rotate(rotationAngle),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    if (items.isEmpty()) {
                        if (emptyMessage.isNotBlank()) {
                            Text(
                                text = emptyMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(items = items, key = { it.id }) { item ->
                                PlayerHorizontalMediaCard(
                                    item = item,
                                    isCurrentlyPlaying = item.id == currentPlayingRootId,
                                    onClick = { onItemClick(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact portrait media card displaying 2:3 cover artwork, title, release year, and star rating.
 */
@Composable
private fun PlayerHorizontalMediaCard(
    item: FindroidItem,
    isCurrentlyPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val image = (item as? FindroidEpisode)?.images?.showPrimary ?: item.images.primary
    val imageUri = image?.uri.toOptimizedImageUri(widthDp = 112.dp, heightDp = 168.dp)
    val blurPlaceholder = remember(image?.blurHash) { image?.blurHash.toBlurHashPainter() }
    val year =
        when (item) {
            is FindroidMovie -> item.productionYear?.toString()
            is FindroidShow -> item.productionYear?.toString()
            is FindroidEpisode -> item.premiereDate?.year?.toString()
            else -> null
        }
    val rating =
        when (item) {
            is FindroidMovie -> item.communityRating
            is FindroidShow -> item.communityRating
            is FindroidEpisode -> item.communityRating
            else -> null
        }

    Column(
        modifier =
            modifier
                .width(112.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border =
                if (isCurrentlyPlaying) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                },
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
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (year != null || rating != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (year != null) {
                    Text(
                        text = year,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (rating != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(id = CoreR.drawable.ic_star),
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = Yellow,
                        )
                        Text(
                            text = String.format(Locale.ROOT, "%.1f", rating),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================================
// Compose Previews
// =========================================================================================

private val dummyPreviewCast =
    listOf(
        FindroidItemPerson(
            id = Uuid.random(),
            name = "Bryan Cranston",
            type = FindroidPersonKind.ACTOR,
            role = "Walter White",
            image = FindroidItemPersonImage(uri = null, blurHash = null),
        ),
        FindroidItemPerson(
            id = Uuid.random(),
            name = "Aaron Paul",
            type = FindroidPersonKind.ACTOR,
            role = "Jesse Pinkman",
            image = FindroidItemPersonImage(uri = null, blurHash = null),
        ),
    )

private val dummyPreviewCrew =
    listOf(
        FindroidItemPerson(
            id = Uuid.random(),
            name = "Vince Gilligan",
            type = FindroidPersonKind.DIRECTOR,
            role = "Director",
            image = FindroidItemPersonImage(uri = null, blurHash = null),
        ),
        FindroidItemPerson(
            id = Uuid.random(),
            name = "Mark Johnson",
            type = FindroidPersonKind.PRODUCER,
            role = "Executive Producer",
            image = FindroidItemPersonImage(uri = null, blurHash = null),
        ),
    )

@Preview(
    name = "Movie Info Layout",
    showBackground = true,
    backgroundColor = 0xFF141416,
    widthDp = 420,
    heightDp = 800,
)
@Composable
private fun PlayerItemInfoMoviePreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlayerItemInfoLayout(
                    title = "Inception",
                    subtitle = "2010 • Sci-Fi, Action",
                    artworkUri = null,
                    artworkBlurHash = null,
                    isEpisodeArtwork = false,
                    isTvProvider = false,
                    communityRating = 8.8f,
                    criticRating = 87f,
                    providerIds = mapOf("Imdb" to "tt1375666", "Tmdb" to "27205", "Tvdb" to "1234"),
                    overview =
                        "A thief who steals corporate secrets through the use of dream-sharing technology is given the inverse task of planting an idea into the mind of a C.E.O., but his tragic past may doom the project and his team to disaster.",
                    cast = dummyPreviewCast,
                    crew = dummyPreviewCrew,
                    collections =
                        listOf(
                            PlayerCollectionSection(
                                id = Uuid.random(),
                                name = "Christopher Nolan Collection",
                                items = listOf(dummyMovie, dummyShow),
                            ),
                        ),
                    currentPlayingRootId = dummyMovie.id,
                    onPersonClick = {},
                    onOpenUrl = {},
                )
            }
        }
    }
}

@Preview(
    name = "Inspected Item Info (Play + Back)",
    showBackground = true,
    backgroundColor = 0xFF141416,
    widthDp = 420,
    heightDp = 820,
)
@Composable
private fun PlayerItemInfoInspectedPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlayerItemInfoLayout(
                    title = dummyShow.name,
                    subtitle = "2008 • Crime, Drama",
                    artworkUri = null,
                    artworkBlurHash = null,
                    isEpisodeArtwork = false,
                    isTvProvider = true,
                    communityRating = 9.5f,
                    criticRating = 96f,
                    providerIds = mapOf("Imdb" to "tt0903747", "Tmdb" to "1396", "Tvdb" to "81189"),
                    overview = dummyShow.overview,
                    cast = dummyPreviewCast,
                    crew = dummyPreviewCrew,
                    collections =
                        listOf(
                            PlayerCollectionSection(
                                id = Uuid.random(),
                                name = "Breaking Bad Universe",
                                items = listOf(dummyShow, dummyEpisode),
                            ),
                        ),
                    onBack = {},
                    onPlay = {},
                    onPersonClick = {},
                    onOpenUrl = {},
                )
            }
        }
    }
}

@Preview(
    name = "Episode Info Layout",
    showBackground = true,
    backgroundColor = 0xFF141416,
    widthDp = 420,
    heightDp = 800,
)
@Composable
private fun PlayerItemInfoEpisodePreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlayerItemInfoLayout(
                    title = "Ozymandias",
                    subtitle = "S5:E14 • Breaking Bad",
                    artworkUri = null,
                    artworkBlurHash = null,
                    isEpisodeArtwork = true,
                    isTvProvider = true,
                    communityRating = 10.0f,
                    criticRating = 100f,
                    providerIds = mapOf("Imdb" to "tt2301451", "Tmdb" to "62085"),
                    overview =
                        "Everyone copes with the cataclysmic events in the desert in radically different ways, while Walt's family begins to tear itself apart.",
                    cast = dummyPreviewCast,
                    crew = dummyPreviewCrew,
                    onPersonClick = {},
                    onOpenUrl = {},
                )
            }
        }
    }
}

@Preview(
    name = "Person Details X-Ray",
    showBackground = true,
    backgroundColor = 0xFF141416,
    widthDp = 420,
    heightDp = 700,
)
@Composable
private fun PlayerPersonDetailContentPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlayerPersonDetailContent(
                    person =
                        dummyPersonDetail.copy(
                            providerIds =
                                mapOf(
                                    "Imdb" to "nm4043618",
                                    "Tmdb" to "1195886",
                                    "Tvdb" to "321",
                                ),
                        ),
                    items = listOf(dummyMovie, dummyShow),
                    currentPlayingRootId = dummyMovie.id,
                    onBack = {},
                    onMediaItemClick = {},
                    onOpenUrl = {},
                )
            }
        }
    }
}

@Preview(
    name = "Collection Media Carousel Card",
    showBackground = true,
    backgroundColor = 0xFF141416,
    widthDp = 420,
)
@Composable
private fun PlayerMediaCollectionSectionCardPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlayerMediaCollectionSectionCard(
                    title = "Breaking Bad Collection",
                    items = listOf(dummyMovie, dummyShow, dummyEpisode),
                    currentPlayingRootId = dummyShow.id,
                    onItemClick = {},
                )
            }
        }
    }
}

@Preview(
    name = "People Card Cast",
    showBackground = true,
    backgroundColor = 0xFF141416,
    widthDp = 400,
)
@Composable
private fun PlayerPeopleSectionCardCastPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlayerPeopleSectionCard(
                    title = "Cast",
                    count = dummyPreviewCast.size,
                    people = dummyPreviewCast,
                    onPersonClick = {},
                )
            }
        }
    }
}

@Preview(
    name = "People Card Crew",
    showBackground = true,
    backgroundColor = 0xFF141416,
    widthDp = 400,
)
@Composable
private fun PlayerPeopleSectionCardCrewPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlayerPeopleSectionCard(
                    title = "Crew",
                    count = dummyPreviewCrew.size,
                    people = dummyPreviewCrew,
                    onPersonClick = {},
                )
            }
        }
    }
}

@Preview(
    name = "Rating & Provider Pills Row",
    showBackground = true,
    backgroundColor = 0xFF141416,
)
@Composable
private fun PlayerRatingPillsRowPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayerRatingPill(
                        iconRes = CoreR.drawable.ic_star,
                        iconTint = Yellow,
                        label = "8.8",
                        onClick = null,
                    )
                    PlayerRatingPill(
                        iconRes = CoreR.drawable.ic_rotten_tomatoes_fresh,
                        label = "87%",
                        onClick = {},
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayerProviderIconPill(
                        iconRes = CoreR.drawable.ic_imdb,
                        contentDescription = "IMDb",
                        iconHeight = 16.dp,
                        onClick = {},
                    )
                    PlayerProviderIconPill(
                        iconRes = CoreR.drawable.ic_tmdb,
                        contentDescription = "TMDb",
                        iconHeight = 16.dp,
                        onClick = {},
                    )
                    PlayerProviderIconPill(
                        iconRes = CoreR.drawable.ic_tvdb,
                        contentDescription = "TheTVDB",
                        iconHeight = 18.dp,
                        onClick = {},
                    )
                    PlayerProviderIconPill(
                        iconRes = CoreR.drawable.ic_rotten_tomatoes_neutral,
                        contentDescription = "Rotten Tomatoes",
                        iconHeight = 18.dp,
                        onClick = {},
                    )
                }
            }
        }
    }
}

package dev.jdtech.jellyfin.desktop.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.download_status_completed
import dev.jdtech.jellyfin.desktop.resources.hero_details
import dev.jdtech.jellyfin.desktop.resources.hero_play
import dev.jdtech.jellyfin.desktop.resources.home_empty
import dev.jdtech.jellyfin.desktop.resources.home_hero_next
import dev.jdtech.jellyfin.desktop.resources.home_hero_prev
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_left
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_right
import dev.jdtech.jellyfin.desktop.resources.ic_download
import dev.jdtech.jellyfin.desktop.resources.ic_film
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.loading
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.desktop.resources.search_state_played
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImage
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.models.isDownloaded
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toHeroCardColors
import dev.jdtech.jellyfin.utils.toOptimizedImageUri
import kotlin.uuid.Uuid
import org.jellyfin.sdk.model.api.ImageType
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

fun FindroidItem.posterImage(): FindroidImage? =
    images.primary ?: images.showPrimary ?: images.backdrop

fun FindroidItem.backdropImage(): FindroidImage? =
    images.backdrop ?: images.showBackdrop ?: images.primary

fun FindroidItem.posterUrl(): String? = posterImage()?.uri

fun FindroidItem.backdropUrl(): String? = backdropImage()?.uri

fun FindroidItem.progressFraction(): Float {
    val total = runtimeTicks
    if (total <= 0L) return 0f
    return (playbackPositionTicks.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

fun FindroidItem.subtitleLine(): String? =
    when (this) {
        is FindroidEpisode -> "S$parentIndexNumber:E$indexNumber - $name"
        is FindroidSeason -> {
            val year = premiereDate?.year ?: productionYear
            if (year != null && year > 0) "$year - $name" else name
        }
        is FindroidMovie -> productionYear?.toString()
        is FindroidShow -> productionYear?.toString()
        else -> null
    }

@Composable
fun DesktopSectionHeader(
    title: String,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onActionClick != null) {
            IconButton(
                onClick = onActionClick,
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_chevron_right),
                    contentDescription = title,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun DesktopMediaCard(
    item: FindroidItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    landscape: Boolean = false,
    width: Dp = if (landscape) 248.dp else 156.dp,
    hideSpoilers: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val aspect = if (landscape) 16f / 9f else 2f / 3f
    val selectedImage = if (landscape) item.backdropImage() else item.posterImage()
    val targetHeight = width / aspect
    val imageUrl = selectedImage?.uri.toOptimizedImageUri(widthDp = width, heightDp = targetHeight)
    val blurHash = selectedImage?.blurHash
    val blurPlaceholder =
        remember(blurHash, landscape) {
            blurHash.toBlurHashPainter(
                width = if (landscape) 64 else 36,
                height = if (landscape) 36 else 54,
            )
        }
    val heroColors = remember(blurHash) { blurHash.toHeroCardColors() }
    val shouldMask = hideSpoilers && item is FindroidEpisode && !item.played
    val isDownloaded = item.isDownloaded()
    val unplayedCount = item.unplayedItemCount?.takeIf { it > 0 }
    val showBadges = isDownloaded || item.played || unplayedCount != null
    val titleText =
        when (item) {
            is FindroidEpisode -> item.seriesName.ifBlank { item.name }
            is FindroidSeason -> item.seriesName.ifBlank { item.name }
            else -> item.name
        }

    Column(
        modifier =
            modifier
                .width(width)
                .clip(MaterialTheme.shapes.small)
                .hoverable(interactionSource)
                .clickable(onClick = onClick)
                .padding(4.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            tonalElevation = if (isHovered) 4.dp else 0.dp,
            border =
                if (isHovered) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                else null,
            color = heroColors.surfaceTint,
            modifier = Modifier.fillMaxWidth().aspectRatio(aspect),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (imageUrl != null && !shouldMask) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = item.name,
                        placeholder = blurPlaceholder,
                        error = blurPlaceholder,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier =
                            Modifier.fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            heroColors.surfaceTint,
                                            heroColors.glowColor.copy(0.45f),
                                        ),
                                    ),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_film),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                if (showBadges) {
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isDownloaded) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_download),
                                        contentDescription =
                                            stringResource(Res.string.download_status_completed),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }

                        if (item.played) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_check),
                                        contentDescription =
                                            stringResource(Res.string.search_state_played),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }

                        unplayedCount?.let { count ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier =
                                    Modifier.defaultMinSize(minWidth = 24.dp, minHeight = 24.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                ) {
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Inset pill progress bar on landscape cards matching Android ItemCard
                val progress = item.progressFraction()
                if (landscape && progress > 0f && !item.played) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier =
                            Modifier.align(Alignment.BottomCenter)
                                .padding(8.dp)
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Black.copy(alpha = 0.55f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = titleText,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        item.subtitleLine()?.let { sub ->
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
fun DesktopMediaRow(
    title: String,
    items: List<FindroidItem>,
    onItemClick: (FindroidItem) -> Unit,
    onSeeAllClick: (() -> Unit)? = null,
    landscape: Boolean = false,
    hideSpoilers: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DesktopSectionHeader(title = title, onActionClick = onSeeAllClick)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { it.id.toString() }) { item ->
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

@Composable
fun DesktopHeroBanner(
    item: FindroidItem,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    showLogos: Boolean = false,
    pageIndex: Int = 0,
    pageCount: Int = 1,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val backdropImg = item.backdropImage()
    val heroColors =
        remember(backdropImg?.blurHash) {
            backdropImg?.blurHash.toHeroCardColors()
        }
    val backdropOptimizedUrl =
        backdropImg?.uri.toOptimizedImageUri(widthDp = 960.dp, heightDp = 540.dp)
    val backdropBlurPlaceholder =
        remember(backdropImg?.blurHash) {
            backdropImg?.blurHash.toBlurHashPainter(width = 64, height = 36)
        }
    val logoUrl =
        if (showLogos) {
            (item.images.logo ?: item.images.showLogo)
                ?.uri
                .toOptimizedImageUri(
                    widthDp = 400.dp,
                    heightDp = 120.dp,
                    imageType = ImageType.LOGO,
                )
        } else {
            null
        }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = heroColors.surfaceTint,
        tonalElevation = 4.dp,
        modifier = modifier.fillMaxWidth().height(300.dp).padding(horizontal = 24.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (backdropOptimizedUrl != null) {
                AsyncImage(
                    model = backdropOptimizedUrl,
                    contentDescription = item.name,
                    placeholder = backdropBlurPlaceholder,
                    error = backdropBlurPlaceholder,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // BlurHash radial ambient glow highlight
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        heroColors.glowColor.copy(alpha = 0.30f),
                                        Color.Transparent,
                                    ),
                                center = Offset(220f, 120f),
                                radius = 520f,
                            ),
                        ),
            )
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0f to heroColors.surfaceTint.copy(alpha = 0.94f),
                                0.55f to heroColors.surfaceTint.copy(alpha = 0.65f),
                                1f to Color.Transparent,
                            ),
                        ),
            )
            Column(
                modifier =
                    Modifier.align(Alignment.CenterStart)
                        .fillMaxWidth(0.58f)
                        .padding(horizontal = 32.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (logoUrl != null) {
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                        modifier = Modifier.heightIn(min = 36.dp, max = 76.dp).fillMaxWidth(0.75f),
                    )
                } else {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = heroColors.titleTint,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.overview.isNotBlank()) {
                    Text(
                        text = item.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onPlay,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = heroColors.buttonContainer,
                                contentColor = heroColors.buttonContent,
                            ),
                        shape = CircleShape,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_play),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(Res.string.hero_play))
                    }
                    FilledTonalButton(
                        onClick = onDetails,
                        shape = CircleShape,
                    ) {
                        Text(stringResource(Res.string.hero_details))
                    }
                }
            }
            if (pageCount > 1) {
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onPrevious != null) {
                        IconButton(
                            onClick = onPrevious,
                            colors =
                                IconButtonDefaults.iconButtonColors(
                                    containerColor = Color.Black.copy(alpha = 0.45f),
                                    contentColor = Color.White,
                                ),
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_chevron_left),
                                contentDescription = stringResource(Res.string.home_hero_prev),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(minOf(pageCount, 8)) { idx ->
                            val selected = idx == pageIndex % minOf(pageCount, 8)
                            Box(
                                modifier =
                                    Modifier.height(6.dp)
                                        .width(if (selected) 18.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) heroColors.buttonContainer
                                            else Color.White.copy(alpha = 0.4f),
                                        ),
                            )
                        }
                    }
                    if (onNext != null) {
                        IconButton(
                            onClick = onNext,
                            colors =
                                IconButtonDefaults.iconButtonColors(
                                    containerColor = Color.Black.copy(alpha = 0.45f),
                                    contentColor = Color.White,
                                ),
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_chevron_right),
                                contentDescription = stringResource(Res.string.home_hero_next),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopLoadingState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator()
            Text(
                text = stringResource(Res.string.loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun DesktopMessageState(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                FilledTonalButton(onClick = onAction, shape = CircleShape) { Text(actionLabel) }
            }
        }
    }
}

private fun previewMovie(
    played: Boolean = false,
    downloaded: Boolean = false,
    name: String = "Interstellar",
    year: Int = 2014,
): FindroidMovie =
    FindroidMovie(
        id = Uuid.parse("00000000-0000-0000-0000-000000000001"),
        name = name,
        originalTitle = null,
        overview =
            "When Earth becomes uninhabitable in the future, a farmer and ex-NASA pilot is tasked to pilot a spacecraft.",
        sources =
            if (downloaded) {
                listOf(
                    FindroidSource(
                        id = "local-1",
                        name = "Local",
                        type = FindroidSourceType.LOCAL,
                        path = "/downloads/interstellar.mkv",
                        size = 1024L,
                        mediaStreams = emptyList(),
                    ),
                )
            } else {
                emptyList()
            },
        played = played,
        favorite = true,
        canPlay = true,
        canDownload = true,
        runtimeTicks = 101_400_000_000L,
        playbackPositionTicks = 0L,
        premiereDate = null,
        people = emptyList(),
        genres = listOf("Sci-Fi"),
        communityRating = 8.7f,
        officialRating = "PG-13",
        status = "",
        productionYear = year,
        endDate = null,
        trailer = null,
        images = FindroidImages(),
        chapters = emptyList(),
        trickplayInfo = null,
    )

@Preview
@Composable
private fun DesktopHeroBannerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopHeroBanner(
                item = previewMovie(),
                onPlay = {},
                onDetails = {},
                pageIndex = 0,
                pageCount = 4,
                onPrevious = {},
                onNext = {},
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

@Preview
@Composable
private fun DesktopMediaCardMoviePosterPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopMediaCard(
                item = previewMovie(),
                onClick = {},
                landscape = false,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Preview
@Composable
private fun DesktopMediaCardEpisodeLandscapePreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopMediaCard(
                item =
                    FindroidEpisode(
                        id = Uuid.parse("00000000-0000-0000-0000-000000000010"),
                        name = "Woe's Hollow",
                        originalTitle = null,
                        overview = "",
                        indexNumber = 4,
                        indexNumberEnd = null,
                        parentIndexNumber = 2,
                        sources = emptyList(),
                        played = false,
                        favorite = false,
                        canPlay = true,
                        canDownload = true,
                        runtimeTicks = 30_000_000_000L,
                        playbackPositionTicks = 13_500_000_000L,
                        premiereDate = null,
                        seriesId = Uuid.parse("00000000-0000-0000-0000-000000000020"),
                        seriesName = "Severance",
                        seasonId = Uuid.parse("00000000-0000-0000-0000-000000000030"),
                        seasonName = "Season 2",
                        communityRating = 9.0f,
                        people = emptyList(),
                        images = FindroidImages(),
                        chapters = emptyList(),
                        trickplayInfo = null,
                    ),
                onClick = {},
                landscape = true,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Preview
@Composable
private fun DesktopMediaCardBadgesPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DesktopMediaCard(
                    item = previewMovie(played = true, downloaded = true),
                    onClick = {},
                    landscape = false,
                )
                DesktopMediaCard(
                    item =
                        FindroidShow(
                            id = Uuid.parse("00000000-0000-0000-0000-000000000040"),
                            name = "Andor",
                            originalTitle = null,
                            overview = "",
                            sources = emptyList(),
                            seasons = emptyList(),
                            played = false,
                            favorite = false,
                            canPlay = true,
                            canDownload = false,
                            unplayedItemCount = 12,
                            genres = listOf("Sci-Fi"),
                            people = emptyList(),
                            runtimeTicks = 0L,
                            communityRating = 8.4f,
                            officialRating = "TV-14",
                            status = "Continuing",
                            productionYear = 2022,
                            endDate = null,
                            trailer = null,
                            images = FindroidImages(),
                        ),
                    onClick = {},
                    landscape = false,
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopMediaCardsPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopMessageState(
                message = stringResource(Res.string.home_empty),
                actionLabel = stringResource(Res.string.retry),
                onAction = {},
                modifier = Modifier.size(360.dp, 200.dp),
            )
        }
    }
}

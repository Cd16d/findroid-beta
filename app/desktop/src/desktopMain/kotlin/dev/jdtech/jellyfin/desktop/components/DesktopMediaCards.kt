package dev.jdtech.jellyfin.desktop.components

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
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.GoldStar
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.hero_details
import dev.jdtech.jellyfin.desktop.resources.hero_play
import dev.jdtech.jellyfin.desktop.resources.home_empty
import dev.jdtech.jellyfin.desktop.resources.home_hero_next
import dev.jdtech.jellyfin.desktop.resources.home_hero_prev
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_left
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_right
import dev.jdtech.jellyfin.desktop.resources.ic_film
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_star
import dev.jdtech.jellyfin.desktop.resources.loading
import dev.jdtech.jellyfin.desktop.resources.retry
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.utils.toHeroCardColors
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

fun FindroidItem.posterUrl(): String? =
    images.primary?.uri ?: images.showPrimary?.uri ?: images.backdrop?.uri

fun FindroidItem.backdropUrl(): String? =
    images.backdrop?.uri ?: images.showBackdrop?.uri ?: images.primary?.uri

fun FindroidItem.progressFraction(): Float {
    val total = runtimeTicks
    if (total <= 0L) return 0f
    return (playbackPositionTicks.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

fun FindroidItem.subtitleLine(): String? =
    when (this) {
        is FindroidEpisode -> {
            val code =
                "S${parentIndexNumber.toString().padStart(2, '0')}E${indexNumber.toString().padStart(2, '0')}"
            if (seriesName.isNotBlank()) "$seriesName • $code" else code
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
    val imageUrl = if (landscape) item.backdropUrl() else item.posterUrl()
    val blurHash = if (landscape) item.images.backdrop?.blurHash else item.images.primary?.blurHash
    val heroColors = remember(blurHash) { blurHash.toHeroCardColors() }
    val shouldMask = hideSpoilers && item is FindroidEpisode && !item.played

    Column(
        modifier =
            modifier
                .width(width)
                .clip(CentralShapes.MediumCard)
                .hoverable(interactionSource)
                .clickable(onClick = onClick)
                .padding(4.dp),
    ) {
        Surface(
            shape = CentralShapes.MediumCard,
            tonalElevation = if (isHovered) 6.dp else 2.dp,
            color = heroColors.surfaceTint,
            modifier = Modifier.fillMaxWidth().aspectRatio(aspect),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (imageUrl != null && !shouldMask) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = item.name,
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

                // Bottom title gradient matching mockup card style
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(52.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                ),
                            ),
                )

                // Played badge
                if (item.played) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_check),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                // Rating pill
                val rating =
                    (item as? FindroidMovie)?.communityRating
                        ?: (item as? FindroidShow)?.communityRating
                if (rating != null && rating > 0f && !item.played) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_star),
                                contentDescription = null,
                                tint = GoldStar,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "%.1f".format(rating),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }

                // Hover play button
                if (isHovered) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.Center).size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_play),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Progress bar
                val progress = item.progressFraction()
                if (progress > 0f && !item.played) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier =
                            Modifier.fillMaxWidth().height(4.dp).align(Alignment.BottomCenter),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.25f),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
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
    val heroColors =
        remember(item.images.backdrop?.blurHash) {
            item.images.backdrop?.blurHash.toHeroCardColors()
        }
    val logoUrl = if (showLogos) item.images.logo?.uri ?: item.images.showLogo?.uri else null

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = heroColors.surfaceTint,
        tonalElevation = 4.dp,
        modifier = modifier.fillMaxWidth().height(300.dp).padding(horizontal = 24.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            item.backdropUrl()?.let { url ->
                AsyncImage(
                    model = url,
                    contentDescription = item.name,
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

@Preview
@Composable
private fun DesktopHeroBannerPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopHeroBanner(
                item =
                    FindroidMovie(
                        id = kotlin.uuid.Uuid.random(),
                        name = "Interstellar",
                        originalTitle = null,
                        overview =
                            "When Earth becomes uninhabitable in the future, a farmer and ex-NASA pilot is tasked to pilot a spacecraft.",
                        sources = emptyList(),
                        played = false,
                        favorite = true,
                        canPlay = true,
                        canDownload = true,
                        runtimeTicks = 0L,
                        playbackPositionTicks = 0L,
                        premiereDate = null,
                        people = emptyList(),
                        genres = listOf("Sci-Fi"),
                        communityRating = 8.7f,
                        officialRating = "PG-13",
                        status = "",
                        productionYear = 2014,
                        endDate = null,
                        trailer = null,
                        images = dev.jdtech.jellyfin.models.FindroidImages(),
                        chapters = emptyList(),
                        trickplayInfo = null,
                    ),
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

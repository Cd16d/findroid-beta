package dev.jdtech.jellyfin.core.presentation.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.core.presentation.theme.GoldStar
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.formatDuration
import kotlin.math.roundToInt

/**
 * Concentric outer corner shape for hero cards (`40.dp` Play/Info pills = `20.dp` radius + `14.dp`
 * uniform inset = `34.dp` outer corner radius).
 */
val HeroCardShape = RoundedCornerShape(34.dp)

/** Active favorite heart tint shared across Phone and TV hero carousels. */
val HeroFavoriteActiveColor = Color(0xFFFF4D67)

/**
 * Draws the full-bleed BlurHash ambient wash anchored behind the hero carousel so it illuminates
 * behind translucent chrome and fades cleanly with vertical scrolling.
 */
fun DrawScope.drawHomeAmbientGlow(
    ambientColor: Color,
    scrollOffsetPx: Float,
    topAnchorPx: Float,
    isDarkTheme: Boolean,
    visibility: Float = 1f,
) {
    val fadeDistPx = 420.dp.toPx()
    val scrollFade = (1f - scrollOffsetPx / fadeDistPx).coerceIn(0f, 1f)
    val effectiveFade = scrollFade * visibility.coerceIn(0f, 1f)
    if (ambientColor.alpha <= 0.001f || effectiveFade <= 0.001f) return

    val peakAlpha = (if (isDarkTheme) 0.36f else 0.18f) * effectiveFade
    val washHeight = minOf(size.height * 0.85f, 760.dp.toPx())
    val shiftY = -scrollOffsetPx * 0.35f
    val washBottom = (washHeight + shiftY).coerceAtLeast(1f)

    drawRect(
        brush =
            Brush.verticalGradient(
                0.00f to ambientColor.copy(alpha = peakAlpha * 0.78f),
                0.38f to ambientColor.copy(alpha = peakAlpha * 0.48f),
                0.72f to ambientColor.copy(alpha = peakAlpha * 0.14f),
                1.00f to Color.Transparent,
                startY = 0f,
                endY = washBottom,
            ),
        size = size.copy(height = washBottom),
    )

    val haloCenter = Offset(x = size.width * 0.5f, y = topAnchorPx + shiftY)
    val haloRadius = (maxOf(size.width, washHeight) * 0.78f).coerceAtLeast(1f)
    drawCircle(
        brush =
            Brush.radialGradient(
                0.00f to ambientColor.copy(alpha = peakAlpha),
                0.45f to ambientColor.copy(alpha = peakAlpha * 0.36f),
                1.00f to Color.Transparent,
                center = haloCenter,
                radius = haloRadius,
            ),
        radius = haloRadius,
        center = haloCenter,
    )
}

/**
 * Displays IMDb / community star and Rotten Tomatoes rating badges for a hero carousel item. When
 * [onOpenUrl] is null, badges are rendered without click actions (e.g. on Android TV).
 */
@Composable
fun HeroRatingBadgesRow(
    item: FindroidItem,
    titleText: String,
    modifier: Modifier = Modifier,
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val communityRating: Float? =
        when (item) {
            is FindroidMovie -> item.communityRating
            is FindroidShow -> item.communityRating
            is FindroidEpisode -> item.communityRating
            else -> null
        }?.takeIf { it > 0f }

    val criticRating: Float? =
        when (item) {
            is FindroidMovie -> item.criticRating
            is FindroidShow -> item.criticRating
            is FindroidEpisode -> item.criticRating
            else -> null
        }

    val providerIds: Map<String, String> =
        when (item) {
            is FindroidMovie -> item.providerIds
            is FindroidShow -> item.providerIds
            is FindroidEpisode -> item.providerIds
            else -> emptyMap()
        }

    if (communityRating == null && criticRating == null) return

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (communityRating != null) {
            val imdbId = providerIds["Imdb"]?.takeIf { it.isNotBlank() }
            val imdbDescription =
                stringResource(
                    CoreR.string.rating_imdb_content_description,
                    communityRating,
                )
            HeroRatingBadge(
                iconRes =
                    if (imdbId != null) CoreR.drawable.ic_imdb_badge else CoreR.drawable.ic_star,
                iconTint = if (imdbId != null) Color.Unspecified else GoldStar,
                iconSize = if (imdbId != null) 18.dp else 15.dp,
                label = stringResource(CoreR.string.rating_imdb_format, communityRating),
                contentDescription = imdbDescription,
                onClick =
                    if (onOpenUrl != null && imdbId != null) {
                        { onOpenUrl("https://www.imdb.com/title/$imdbId/") }
                    } else {
                        null
                    },
            )
        }

        if (criticRating != null) {
            val scoreInt = criticRating.roundToInt().coerceIn(0, 100)
            val iconRes =
                if (scoreInt >= 60) CoreR.drawable.ic_rotten_tomatoes_fresh
                else CoreR.drawable.ic_rotten_tomatoes_rotten
            val rtId = providerIds["RottenTomatoes"]?.takeIf { it.isNotBlank() }
            val rtUrl =
                when {
                    rtId == null ->
                        "https://www.rottentomatoes.com/search?search=${Uri.encode(titleText)}"
                    rtId.startsWith("http") -> rtId
                    else -> "https://www.rottentomatoes.com/${rtId.trimStart('/')}"
                }
            val rtDescription = stringResource(CoreR.string.rating_rt_content_description, scoreInt)
            HeroRatingBadge(
                iconRes = iconRes,
                iconTint = Color.Unspecified,
                iconSize = 16.dp,
                label = stringResource(CoreR.string.rating_rt_format, scoreInt),
                contentDescription = rtDescription,
                onClick = onOpenUrl?.let { open -> { open(rtUrl) } },
            )
        }
    }
}

@Composable
private fun HeroRatingBadge(
    iconRes: Int,
    iconTint: Color,
    iconSize: Dp,
    label: String,
    contentDescription: String,
    onClick: (() -> Unit)?,
) {
    val badgeShape = RoundedCornerShape(8.dp)
    Surface(
        shape = badgeShape,
        color = Color.Black.copy(alpha = 0.44f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier =
            Modifier.clip(badgeShape)
                .semantics { this.contentDescription = contentDescription }
                .then(
                    if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
                ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter =
                    if (iconTint != Color.Unspecified) {
                        ColorFilter.tint(iconTint)
                    } else {
                        null
                    },
                modifier = Modifier.height(iconSize),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

/** Formats concise hero metadata (`Genre 1, Genre 2… · Year · Duration`) for carousel items. */
fun buildHeroMetadataLine(item: FindroidItem): String {
    val parts = buildList {
        val genres =
            when (item) {
                is FindroidMovie -> item.genres
                is FindroidShow -> item.genres
                else -> emptyList()
            }.filter { it.isNotBlank() }
        if (genres.isNotEmpty()) {
            val genreText =
                if (genres.size > 2) {
                    "${genres.take(2).joinToString(", ")}…"
                } else {
                    genres.joinToString(", ")
                }
            add(genreText)
        }

        val year =
            when (item) {
                is FindroidMovie -> item.productionYear ?: item.premiereDate?.year
                is FindroidShow -> item.productionYear
                is FindroidSeason -> item.productionYear ?: item.premiereDate?.year
                is FindroidEpisode -> item.premiereDate?.year
                else -> null
            }
        if (year != null && year > 0) add(year.toString())

        val duration = formatDuration(item.runtimeTicks)
        if (duration.isNotBlank()) add(duration)
    }
    return parts.joinToString(" · ")
}

@Preview(showBackground = true, backgroundColor = 0xFF141720)
@Composable
private fun HeroRatingBadgesRowImdbFreshPreview() {
    MaterialTheme {
        HeroRatingBadgesRow(
            item =
                dummyMovie.copy(
                    criticRating = 88f,
                    providerIds = mapOf("Imdb" to "tt0437086"),
                ),
            titleText = dummyMovie.name,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF141720)
@Composable
private fun HeroRatingBadgesRowFallbackRottenPreview() {
    MaterialTheme {
        HeroRatingBadgesRow(
            item =
                dummyMovie.copy(
                    criticRating = 38f,
                    providerIds = emptyMap(),
                ),
            titleText = dummyMovie.name,
            modifier = Modifier.padding(12.dp),
        )
    }
}

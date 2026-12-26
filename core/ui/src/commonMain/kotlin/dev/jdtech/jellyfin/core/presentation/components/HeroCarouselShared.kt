package dev.jdtech.jellyfin.core.presentation.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.formatDuration

/**
 * Concentric outer corner shape for hero cards (`40.dp` Play/Info pills = `20.dp` radius + `14.dp`
 * uniform inset = `34.dp` outer corner radius).
 */
val HeroCardShape = RoundedCornerShape(34.dp)

/** Active favorite heart tint shared across Phone, Tablet, Desktop, and TV hero carousels. */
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

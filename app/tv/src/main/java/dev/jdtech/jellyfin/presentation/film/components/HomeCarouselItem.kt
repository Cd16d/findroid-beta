package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import dev.jdtech.jellyfin.core.presentation.components.HeroRatingBadgesRow
import dev.jdtech.jellyfin.core.presentation.components.buildHeroMetadataLine
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toCarouselBackdropUri
import dev.jdtech.jellyfin.utils.toHeroCardColors
import dev.jdtech.jellyfin.utils.toOptimizedImageUri
import kotlin.math.roundToInt
import org.jellyfin.sdk.model.api.ImageType

/**
 * Individual hero slide item within the TV home carousel matching Phone's expanded hero artwork
 * framing, BlurHash dissolve gradients, and bottom-anchored logo/ratings/text layout.
 *
 * @param item Media item model.
 * @param modifier Optional modifier applied to carousel item layout. Defaults to [Modifier].
 * @param showLogo Whether to display media logo image over backdrop. Defaults to `false`.
 */
@Composable
fun HomeCarouselItem(
    item: FindroidItem,
    modifier: Modifier = Modifier,
    showLogo: Boolean = false,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current

    val backdropImage =
        item.images.backdrop
            ?: item.images.showBackdrop
            ?: item.images.primary
            ?: item.images.showPrimary
    val heroColors =
        remember(backdropImage?.blurHash) { backdropImage?.blurHash.toHeroCardColors() }
    val imageUri =
        remember(
            backdropImage?.uri,
            configuration.screenWidthDp,
            configuration.screenHeightDp,
        ) {
            backdropImage?.uri.toCarouselBackdropUri(context)
        }
    val blurPlaceholder =
        remember(backdropImage?.blurHash) { backdropImage?.blurHash?.toBlurHashPainter() }

    val bottomImageFade =
        remember(heroColors.surfaceTint) {
            Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.42f to Color.Transparent,
                0.74f to heroColors.surfaceTint.copy(alpha = 0.78f),
                0.95f to heroColors.surfaceTint,
                1.00f to heroColors.surfaceTint,
            )
        }
    val leftImageFade =
        remember(heroColors.surfaceTint) {
            Brush.horizontalGradient(
                0.00f to heroColors.surfaceTint,
                0.26f to heroColors.surfaceTint.copy(alpha = 0.72f),
                0.54f to heroColors.surfaceTint.copy(alpha = 0.16f),
                0.78f to Color.Transparent,
                1.00f to Color.Transparent,
            )
        }

    Box(modifier = modifier.fillMaxSize().background(heroColors.surfaceTint)) {
        // Frame and dissolve the backdrop identically to Phone's expanded hero card (expansion =
        // 1f)
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                AsyncImage(
                    model = imageUri,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    placeholder = blurPlaceholder ?: ColorPainter(heroColors.surfaceTint),
                    error = blurPlaceholder ?: ColorPainter(heroColors.surfaceTint),
                    modifier = Modifier.fillMaxSize(),
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(brush = bottomImageFade)
                    drawRect(brush = leftImageFade)
                }
            },
        ) { measurables, constraints ->
            val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val imgLeft = (w * 0.22f).roundToInt()
            val imgW = (constraints.maxWidth - imgLeft).coerceAtLeast(1)
            val imgH = (h * 0.90f).roundToInt().coerceAtLeast(1)

            val fixed = Constraints.fixed(imgW, imgH)
            val pImage = measurables[0].measure(fixed)
            val pScrim = measurables[1].measure(fixed)

            layout(constraints.maxWidth, constraints.maxHeight) {
                pImage.placeRelative(x = imgLeft, y = 0)
                pScrim.placeRelative(x = imgLeft, y = 0)
            }
        }

        val titleText =
            when (item) {
                is FindroidEpisode -> item.seriesName.ifBlank { item.name }
                is FindroidSeason -> item.seriesName.ifBlank { item.name }
                else -> item.name
            }
        val metadataLine = remember(item) { buildHeroMetadataLine(item) }
        val episodeSubtitle =
            if (item is FindroidEpisode && item.parentIndexNumber > 0 && item.indexNumber > 0) {
                val indexEnd = item.indexNumberEnd
                val epNumberStr =
                    if (indexEnd != null && indexEnd > item.indexNumber) {
                        "${item.indexNumber}-$indexEnd"
                    } else {
                        "${item.indexNumber}"
                    }
                if (item.name.isNotBlank() && item.name != item.seriesName) {
                    "S${item.parentIndexNumber}:E$epNumberStr • ${item.name}"
                } else {
                    "S${item.parentIndexNumber}:E$epNumberStr"
                }
            } else {
                null
            }

        val logo = item.images.logo ?: item.images.showLogo
        val logoUri =
            if (showLogo) {
                logo
                    ?.uri
                    .toOptimizedImageUri(
                        widthDp = 400.dp,
                        heightDp = 120.dp,
                        imageType = ImageType.LOGO,
                    )
            } else {
                null
            }
        val logoRequest =
            remember(logoUri, context) {
                logoUri?.let { uri ->
                    ImageRequest.Builder(context).data(uri).size(Size.ORIGINAL).build()
                }
            }
        var isLogoFailed by remember(logoUri) { mutableStateOf(false) }
        var logoAspectRatio by remember(logoUri) { mutableStateOf<Float?>(null) }
        val isLogoVisible = logoRequest != null && !isLogoFailed

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // Slot 0: Logo or Title
                if (isLogoVisible) {
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = titleText,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.Center,
                        onSuccess = { state ->
                            val w = state.painter.intrinsicSize.width
                            val h = state.painter.intrinsicSize.height
                            if (w > 0f && h > 0f) {
                                logoAspectRatio = w / h
                            }
                        },
                        onError = { isLogoFailed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = heroColors.titleTint,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Slot 1: Rating Badges Row (Box preserves slot 1 measurability when absent)
                Box {
                    HeroRatingBadgesRow(
                        item = item,
                        titleText = titleText,
                        onOpenUrl = null,
                    )
                }

                // Slot 2: Metadata Line
                if (metadataLine.isNotEmpty()) {
                    Text(
                        text = metadataLine,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.80f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Spacer(Modifier.size(0.dp))
                }

                // Slot 3: Episode Subtitle
                if (episodeSubtitle != null) {
                    Text(
                        text = episodeSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Spacer(Modifier.size(0.dp))
                }

                // Slot 4: Synopsis (2 lines max)
                if (item.overview.isNotBlank()) {
                    Text(
                        text = item.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Spacer(Modifier.size(0.dp))
                }
            },
        ) { measurables, constraints ->
            val layoutWidth = constraints.maxWidth
            val layoutHeight = constraints.maxHeight

            val buttonPad = 14.dp.toPx()
            val textHorizontalPad = 26.dp.toPx()
            val bottomPad = 14.dp.roundToPx()
            val topMinY = 16.dp.roundToPx()
            val buttonHeightPx = 40.dp.roundToPx()
            val buttonsTopGap = 12.dp.roundToPx()

            val minFallbackW =
                minOf((layoutWidth - 2f * buttonPad).coerceAtLeast(80f), 260.dp.toPx())
            val targetContentW =
                ((layoutWidth - textHorizontalPad - buttonPad) * 0.58f)
                    .coerceIn(minFallbackW, 420.dp.toPx())
                    .roundToInt()
                    .coerceAtLeast(1)

            val looseConstraints = Constraints(maxWidth = targetContentW, maxHeight = layoutHeight)
            val pRatings = measurables[1].measure(looseConstraints)
            val pMeta = measurables[2].measure(looseConstraints)
            val pEpisode = measurables[3].measure(looseConstraints)
            val pSynopsis = measurables[4].measure(looseConstraints)

            val headerGap = if (pRatings.height > 0) 8.dp.roundToPx() else 0
            val metaGap = if (pMeta.height > 0) 8.dp.roundToPx() else 0
            val episodeGap = if (pEpisode.height > 0) 6.dp.roundToPx() else 0
            val synopsisGap = if (pSynopsis.height > 0) 6.dp.roundToPx() else 0
            val belowTitleHeight =
                headerGap +
                    pRatings.height +
                    metaGap +
                    pMeta.height +
                    episodeGap +
                    pEpisode.height +
                    synopsisGap +
                    pSynopsis.height +
                    buttonsTopGap +
                    buttonHeightPx

            val availableVerticalBudget = (layoutHeight - topMinY - bottomPad).coerceAtLeast(1)
            val maxAllowedTitleHeight =
                (availableVerticalBudget - belowTitleHeight).coerceAtLeast(24.dp.roundToPx())

            val pTitle =
                if (isLogoVisible) {
                    val aspect = logoAspectRatio
                    val (wMaxW, wMaxH) =
                        when {
                            aspect == null -> 290f to 100f
                            aspect < 1.6f -> 200f to 110f
                            aspect > 2.5f -> 340f to 88f
                            else -> 290f to 100f
                        }
                    val availMaxW = minOf(wMaxW.dp.toPx(), targetContentW.toFloat())
                    val availMaxH =
                        minOf(
                                wMaxH.dp.toPx(),
                                maxAllowedTitleHeight.toFloat(),
                                layoutHeight * 0.30f,
                            )
                            .coerceAtLeast(24.dp.toPx())
                    val (fittedW, fittedH) =
                        logoAspectRatio?.let { ratio ->
                            if (availMaxW / availMaxH > ratio) {
                                (availMaxH * ratio) to availMaxH
                            } else {
                                availMaxW to (availMaxW / ratio)
                            }
                        } ?: (availMaxW to availMaxH)
                    measurables[0].measure(
                        Constraints.fixed(
                            width = fittedW.roundToInt().coerceAtLeast(1),
                            height = fittedH.roundToInt().coerceAtLeast(1),
                        ),
                    )
                } else {
                    measurables[0].measure(
                        Constraints(maxWidth = targetContentW, maxHeight = maxAllowedTitleHeight),
                    )
                }

            val totalHeight = pTitle.height + belowTitleHeight
            val startY = (layoutHeight - bottomPad - totalHeight).coerceAtLeast(topMinY)
            val contentX = textHorizontalPad.roundToInt()

            layout(layoutWidth, layoutHeight) {
                var y = startY
                pTitle.placeRelative(x = contentX, y = y)
                y += pTitle.height

                if (pRatings.height > 0) {
                    y += headerGap
                    pRatings.placeRelative(x = contentX, y = y)
                    y += pRatings.height
                }

                if (pMeta.height > 0) {
                    y += metaGap
                    pMeta.placeRelative(x = contentX, y = y)
                    y += pMeta.height
                }

                if (pEpisode.height > 0) {
                    y += episodeGap
                    pEpisode.placeRelative(x = contentX, y = y)
                    y += pEpisode.height
                }

                if (pSynopsis.height > 0) {
                    y += synopsisGap
                    pSynopsis.placeRelative(x = contentX, y = y)
                }
            }
        }
    }
}

@Composable
@Preview(showBackground = true, device = "id:tv_1080p")
private fun HomeCarouselItemPreview() {
    FindroidTheme {
        HomeCarouselItem(
            item =
                dummyMovie.copy(
                    criticRating = 88f,
                    providerIds = mapOf("Imdb" to "tt0437086"),
                    runtimeTicks = 73_200_000_000L,
                ),
        )
    }
}

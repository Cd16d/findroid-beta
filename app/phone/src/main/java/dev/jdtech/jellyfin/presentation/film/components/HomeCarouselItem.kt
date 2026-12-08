package dev.jdtech.jellyfin.presentation.film.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.FindroidCircularProgressIndicator
import dev.jdtech.jellyfin.core.presentation.components.HeroCardShape
import dev.jdtech.jellyfin.core.presentation.components.HeroFavoriteActiveColor
import dev.jdtech.jellyfin.core.presentation.components.HeroRatingBadgesRow
import dev.jdtech.jellyfin.core.presentation.components.buildHeroMetadataLine
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.utils.HeroCardColors
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toCarouselBackdropUri
import dev.jdtech.jellyfin.utils.toHeroCardColors
import dev.jdtech.jellyfin.utils.toOptimizedImageUri
import kotlin.math.roundToInt
import org.jellyfin.sdk.model.api.ImageType

/**
 * Adaptive hero carousel card inspired by Google TV with instant BlurHash DC surface tinting,
 * seamless artwork dissolve, IMDb/Rotten Tomatoes badges, and responsive Play/Info actions.
 *
 * Reads [expansionFractionProvider] and [widthPxProvider] strictly inside layout/draw phases so
 * phone-to-tablet morphing and carousel scrolling run without recompositions.
 */
@Composable
fun HomeCarouselItem(
    item: FindroidItem,
    onCardClick: () -> Unit,
    onPlayClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLogos: Boolean = false,
    cardHeight: Dp = 430.dp,
    isPeekMode: Boolean = false,
    expansionFractionProvider: () -> Float = { 0f },
    widthPxProvider: (() -> Int)? = null,
    collapsedWidthPx: Float? = null,
    autoScrollProgressProvider: (() -> Float)? = null,
    autoScrollAlphaProvider: (() -> Float)? = null,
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
        remember(backdropImage?.uri, configuration.screenWidthDp, configuration.screenHeightDp) {
            backdropImage?.uri.toCarouselBackdropUri(context)
        }
    val blurPlaceholder =
        remember(backdropImage?.blurHash) { backdropImage?.blurHash.toBlurHashPainter() }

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

    val openExternalUrl: (String) -> Unit =
        remember(context) {
            { url ->
                try {
                    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
                    context.startActivity(intent)
                } catch (_: Exception) {}
            }
        }

    val outerWidthModifier =
        if (widthPxProvider != null) {
            Modifier.layout { measurable, constraints ->
                val targetW = widthPxProvider().coerceIn(1, constraints.maxWidth)
                val placeable =
                    measurable.measure(
                        Constraints.fixed(
                            width = targetW,
                            height = constraints.maxHeight.coerceAtLeast(1),
                        ),
                    )
                layout(constraints.maxWidth, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            }
        } else {
            Modifier
        }

    Box(modifier = modifier.fillMaxWidth().height(cardHeight).then(outerWidthModifier)) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .clip(HeroCardShape)
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = HeroCardShape,
                    )
                    .background(heroColors.surfaceTint)
                    .clickable(onClick = onCardClick),
        ) {
            // Position and crop the backdrop based on card expansion so vertical cards preserve
            // horizontal framing while wide cards dissolve cleanly into the left/bottom surface.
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
                        val expansion = expansionFractionProvider().coerceIn(0f, 1f)
                        val leftMaskAlpha = (expansion / 0.10f).coerceIn(0f, 1f)
                        drawRect(brush = bottomImageFade)
                        if (leftMaskAlpha > 0.001f) {
                            drawRect(brush = leftImageFade, alpha = leftMaskAlpha)
                        }
                    }
                },
            ) { measurables, constraints ->
                val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val expansion = expansionFractionProvider().coerceIn(0f, 1f)
                val morphT = expansion * expansion * (3f - 2f * expansion)

                val verticalImgH = (w / 1.48f).coerceIn(h * 0.43f, h * 0.58f)
                // Ramp left edge opacity to 100% before shifting imgLeft so the image border is
                // completely dissolved into surfaceTint at every scroll frame.
                val leftShiftT = ((expansion - 0.10f) / 0.90f).coerceIn(0f, 1f)
                val leftShift = leftShiftT * leftShiftT * (3f - 2f * leftShiftT)
                val imgLeft = (w * 0.22f * leftShift).roundToInt()
                val imgW = (constraints.maxWidth - imgLeft).coerceAtLeast(1)
                val imgH = lerp(verticalImgH, h * 0.90f, morphT).roundToInt().coerceAtLeast(1)

                val fixed = Constraints.fixed(imgW, imgH)
                val pImage = measurables[0].measure(fixed)
                val pScrim = measurables[1].measure(fixed)

                layout(constraints.maxWidth, constraints.maxHeight) {
                    pImage.placeRelative(x = imgLeft, y = 0)
                    pScrim.placeRelative(x = imgLeft, y = 0)
                }
            }

            HeroCardContent(
                item = item,
                heroColors = heroColors,
                showLogos = showLogos,
                isPeekMode = isPeekMode,
                expansionFractionProvider = expansionFractionProvider,
                collapsedWidthPx = collapsedWidthPx,
                autoScrollProgressProvider = autoScrollProgressProvider,
                autoScrollAlphaProvider = autoScrollAlphaProvider,
                onPlayClick = onPlayClick,
                onFavoriteClick = onFavoriteClick,
                onInfoClick = onInfoClick,
                onOpenUrl = openExternalUrl,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun HeroCardContent(
    item: FindroidItem,
    heroColors: HeroCardColors,
    showLogos: Boolean,
    isPeekMode: Boolean,
    expansionFractionProvider: () -> Float,
    collapsedWidthPx: Float?,
    autoScrollProgressProvider: (() -> Float)?,
    autoScrollAlphaProvider: (() -> Float)?,
    onPlayClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onInfoClick: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isCentered by remember { derivedStateOf { expansionFractionProvider() < 0.45f } }

    val titleText =
        when (item) {
            is FindroidEpisode -> item.seriesName.ifBlank { item.name }
            is FindroidSeason -> item.seriesName.ifBlank { item.name }
            else -> item.name
        }

    val metadataLine = remember(item) { buildHeroMetadataLine(item) }

    val moreInfoText = stringResource(CoreR.string.more_info_action)
    val moreInfoLabelStyle =
        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val textMeasurer = rememberTextMeasurer()
    val moreInfoTextWidthPx =
        remember(moreInfoText, moreInfoLabelStyle, textMeasurer) {
            textMeasurer
                .measure(
                    text = moreInfoText,
                    style = moreInfoLabelStyle,
                    maxLines = 1,
                )
                .size
                .width
        }

    val logo = item.images.logo ?: item.images.showLogo
    val logoUri =
        if (showLogos) {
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
        modifier = modifier,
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
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = heroColors.titleTint,
                    textAlign = if (isCentered) TextAlign.Center else TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Slot 1: Rating Badges Row (Box preserves slot 1 measurability when ratings are
            // absent)
            Box {
                HeroRatingBadgesRow(
                    item = item,
                    titleText = titleText,
                    onOpenUrl = onOpenUrl,
                )
            }

            // Slot 2: Metadata Line
            if (metadataLine.isNotEmpty()) {
                Text(
                    text = metadataLine,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.80f),
                    textAlign = if (isCentered) TextAlign.Center else TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Spacer(Modifier.size(0.dp))
            }

            // Slot 3: Synopsis (2 lines max)
            if (item.overview.isNotBlank()) {
                Text(
                    text = item.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f),
                    textAlign = if (isCentered) TextAlign.Center else TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Spacer(Modifier.size(0.dp))
            }

            // Slot 4: Play Button (visible in both vertical and wide hero modes)
            Button(
                onClick = onPlayClick,
                shape = CircleShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = heroColors.buttonContainer,
                        contentColor = heroColors.buttonContent,
                    ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.height(40.dp),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_play),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(CoreR.string.play),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Slot 5: More Info Button (always visible; expands from circular icon to icon + label)
            FilledTonalButton(
                onClick = onInfoClick,
                shape = CircleShape,
                colors =
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor = heroColors.titleTint.copy(alpha = 0.15f),
                        contentColor = heroColors.titleTint,
                    ),
                border = BorderStroke(1.dp, heroColors.titleTint.copy(alpha = 0.24f)),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.height(40.dp),
            ) {
                Layout(
                    modifier = Modifier.fillMaxSize(),
                    content = {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_info),
                            contentDescription = if (isCentered) moreInfoText else null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = moreInfoText,
                            style = moreInfoLabelStyle,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                ) { measurables, constraints ->
                    val expansion = expansionFractionProvider().coerceIn(0f, 1f)
                    val morphT = expansion * expansion * (3f - 2f * expansion)
                    val textAlpha = ((morphT - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    val horizontalPadPx = 14.dp.toPx()
                    val iconTextGapPx = 6.dp.toPx()

                    val pIcon = measurables[0].measure(Constraints())
                    val maxTextW =
                        (constraints.maxWidth -
                                (horizontalPadPx * 2f + pIcon.width + iconTextGapPx).roundToInt())
                            .coerceAtLeast(0)
                    val pText =
                        measurables[1].measure(
                            Constraints(maxWidth = maxTextW, maxHeight = constraints.maxHeight),
                        )

                    val collapsedIconX = (constraints.maxWidth - pIcon.width) * 0.5f
                    val expandedGroupW = pIcon.width + iconTextGapPx + pText.width
                    val expandedIconX =
                        ((constraints.maxWidth - expandedGroupW) * 0.5f).coerceAtLeast(
                            horizontalPadPx,
                        )
                    val iconX = lerp(collapsedIconX, expandedIconX, morphT).roundToInt()
                    val iconY = (constraints.maxHeight - pIcon.height) / 2
                    val textX = (expandedIconX + pIcon.width + iconTextGapPx).roundToInt()
                    val textY = (constraints.maxHeight - pText.height) / 2

                    layout(constraints.maxWidth, constraints.maxHeight) {
                        pIcon.placeRelative(x = iconX, y = iconY)
                        if (textAlpha > 0.01f && pText.width > 0) {
                            pText.placeRelativeWithLayer(x = textX, y = textY) {
                                alpha = textAlpha
                            }
                        }
                    }
                }
            }

            // Slot 6: Circular Favorite Button (placed after More Info)
            FilledTonalButton(
                onClick = onFavoriteClick,
                shape = CircleShape,
                colors =
                    ButtonDefaults.filledTonalButtonColors(
                        containerColor =
                            if (item.favorite) heroColors.titleTint.copy(alpha = 0.22f)
                            else heroColors.titleTint.copy(alpha = 0.15f),
                        contentColor =
                            if (item.favorite) HeroFavoriteActiveColor else heroColors.titleTint,
                    ),
                border =
                    BorderStroke(
                        width = 1.dp,
                        color =
                            heroColors.titleTint.copy(alpha = if (item.favorite) 0.34f else 0.24f),
                    ),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter =
                        painterResource(
                            if (item.favorite) CoreR.drawable.ic_heart_filled
                            else CoreR.drawable.ic_heart,
                        ),
                    contentDescription =
                        stringResource(
                            if (item.favorite) CoreR.string.remove_from_favorites
                            else CoreR.string.add_to_favorites,
                        ),
                    modifier = Modifier.size(18.dp),
                )
            }

            // Slot 7: Circular Auto-Scroll Progress Indicator
            if (autoScrollProgressProvider != null) {
                FindroidCircularProgressIndicator(
                    progress = { autoScrollProgressProvider().coerceIn(0f, 1f) },
                    modifier = Modifier.size(28.dp),
                    color = heroColors.titleTint.copy(alpha = 0.90f),
                    trackColor = heroColors.titleTint.copy(alpha = 0.24f),
                    strokeWidth = 3.5.dp,
                    strokeCap = StrokeCap.Round,
                    gapSize = 3.dp,
                )
            } else {
                Spacer(Modifier.size(0.dp))
            }
        },
    ) { measurables, constraints ->
        val layoutWidth = constraints.maxWidth
        val layoutHeight = constraints.maxHeight
        val expansion = expansionFractionProvider().coerceIn(0f, 1f)
        val morphT = expansion * expansion * (3f - 2f * expansion)

        // Keep 14dp button insets concentric with HeroCardShape (34dp) while giving expanded text
        // generous left breathing room (26dp) synchronized with the morph curve.
        val buttonPad = 14.dp.toPx()
        val textHorizontalPad = lerp(14.dp.toPx(), 26.dp.toPx(), morphT)
        val bottomPad = 14.dp.toPx()
        val topMinY = 16.dp.roundToPx()

        val verticalContentW = (layoutWidth - 2f * buttonPad).coerceAtLeast(80f)
        val startVerticalContentW =
            ((collapsedWidthPx ?: layoutWidth.toFloat()) - 2f * buttonPad).coerceAtLeast(80f)
        val wideContentW =
            ((layoutWidth - textHorizontalPad - buttonPad) * 0.58f).coerceIn(
                minOf(verticalContentW, 260.dp.toPx()),
                420.dp.toPx(),
            )
        val targetContentW =
            lerp(verticalContentW, wideContentW, morphT).roundToInt().coerceAtLeast(1)

        val looseConstraints = Constraints(maxWidth = targetContentW, maxHeight = layoutHeight)
        val pRatings = measurables[1].measure(looseConstraints)
        val pMeta = measurables[2].measure(looseConstraints)
        val pSynopsis = measurables[3].measure(looseConstraints)

        val pRing =
            measurables[7].measure(Constraints(maxWidth = layoutWidth, maxHeight = layoutHeight))

        val buttonGap = 8.dp.roundToPx()
        val buttonHeightPx = 40.dp.roundToPx()
        val collapsedInfoW = buttonHeightPx
        val favW = buttonHeightPx
        val expandedInfoW =
            (14.dp.toPx() + 18.dp.toPx() + 6.dp.toPx() + moreInfoTextWidthPx + 14.dp.toPx())
                .roundToInt()
                .coerceIn(buttonHeightPx, 176.dp.roundToPx())
        val infoW =
            lerp(collapsedInfoW.toFloat(), expandedInfoW.toFloat(), morphT)
                .roundToInt()
                .coerceAtLeast(buttonHeightPx)

        val verticalSecondaryW = collapsedInfoW + buttonGap + favW + buttonGap
        val verticalPlayW =
            (startVerticalContentW.roundToInt() - verticalSecondaryW).coerceAtLeast(1)

        // 34dp outer radius - 14dp ring radius = 20dp inset keeps the 28dp ring concentric with
        // HeroCardShape corners and vertically aligned with the 40dp bottom button row.
        val ringInset = 20.dp.roundToPx()
        val ringReserve =
            if (pRing.width > 0) ringInset + pRing.width + 12.dp.roundToPx()
            else buttonPad.roundToInt()
        val maxWideButtonsW =
            (layoutWidth - buttonPad.roundToInt() - ringReserve).coerceAtLeast(buttonHeightPx * 3)
        val wideSecondaryW = expandedInfoW + buttonGap + favW + buttonGap
        val maxWidePlayW = (maxWideButtonsW - wideSecondaryW).coerceAtLeast(88.dp.roundToPx())
        val widePlayBudget =
            maxOf(wideContentW.roundToInt(), minOf(maxWideButtonsW, 320.dp.roundToPx()))
        val widePlayW =
            (widePlayBudget - wideSecondaryW).coerceIn(
                minOf(96.dp.roundToPx(), maxWidePlayW),
                minOf(180.dp.roundToPx(), maxWidePlayW),
            )
        val playW =
            lerp(verticalPlayW.toFloat(), widePlayW.toFloat(), morphT).roundToInt().coerceAtLeast(1)

        val pPlay =
            measurables[4].measure(
                Constraints(minWidth = playW, maxWidth = playW, maxHeight = layoutHeight),
            )
        val pInfo =
            measurables[5].measure(
                Constraints.fixed(width = infoW, height = buttonHeightPx),
            )
        val pFav =
            measurables[6].measure(
                Constraints.fixed(width = favW, height = buttonHeightPx),
            )

        val headerGap = if (pRatings.height > 0) 8.dp.roundToPx() else 0
        val metaGap = if (pMeta.height > 0) 8.dp.roundToPx() else 0
        val synopsisGap = if (pSynopsis.height > 0) 6.dp.roundToPx() else 0
        val metaAndSynopsisRawHeight = metaGap + pMeta.height + synopsisGap + pSynopsis.height

        val metaReveal = if (isPeekMode) morphT else 1f
        val metaAlpha = if (isPeekMode) morphT else 1f
        val effectiveMetaHeight = (metaAndSynopsisRawHeight * metaReveal).roundToInt()

        val buttonsTopGap = 12.dp.roundToPx()
        val belowTitleHeight =
            headerGap + pRatings.height + effectiveMetaHeight + buttonsTopGap + pPlay.height
        val availableVerticalBudget =
            (layoutHeight - topMinY - bottomPad.roundToInt()).coerceAtLeast(1)
        val maxAllowedTitleHeight =
            (availableVerticalBudget - belowTitleHeight).coerceAtLeast(24.dp.roundToPx())

        val pTitle =
            if (isLogoVisible) {
                val aspect = logoAspectRatio
                val vMaxW: Float
                val vMaxH: Float
                val wMaxW: Float
                val wMaxH: Float
                when {
                    aspect == null -> {
                        vMaxW = 210f
                        vMaxH = 72f
                        wMaxW = 290f
                        wMaxH = 100f
                    }
                    aspect < 1.6f -> {
                        vMaxW = 145f
                        vMaxH = 76f
                        wMaxW = 200f
                        wMaxH = 110f
                    }
                    aspect > 2.5f -> {
                        vMaxW = 235f
                        vMaxH = 64f
                        wMaxW = 340f
                        wMaxH = 88f
                    }
                    else -> {
                        vMaxW = 210f
                        vMaxH = 72f
                        wMaxW = 290f
                        wMaxH = 100f
                    }
                }
                val availMaxW =
                    minOf(
                        lerp(vMaxW.dp.toPx(), wMaxW.dp.toPx(), morphT),
                        targetContentW.toFloat(),
                    )
                val availMaxH =
                    minOf(
                            lerp(vMaxH.dp.toPx(), wMaxH.dp.toPx(), morphT),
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
        val startY = (layoutHeight - bottomPad.roundToInt() - totalHeight).coerceAtLeast(topMinY)

        fun alignedX(childWidth: Int): Int {
            val centeredX = (layoutWidth - childWidth) * 0.5f
            return lerp(centeredX, textHorizontalPad, morphT).roundToInt()
        }

        layout(layoutWidth, layoutHeight) {
            var y = startY
            pTitle.placeRelative(x = alignedX(pTitle.width), y = y)
            y += pTitle.height

            if (pRatings.height > 0) {
                y += headerGap
                pRatings.placeRelative(x = alignedX(pRatings.width), y = y)
                y += pRatings.height
            }

            val metaStartY = y
            if (!isPeekMode || metaAlpha > 0.01f) {
                if (pMeta.height > 0) {
                    y += metaGap
                    pMeta.placeRelativeWithLayer(x = alignedX(pMeta.width), y = y) {
                        alpha = metaAlpha
                    }
                    y += pMeta.height
                }
                if (pSynopsis.height > 0) {
                    y += synopsisGap
                    pSynopsis.placeRelativeWithLayer(x = alignedX(pSynopsis.width), y = y) {
                        alpha = metaAlpha
                    }
                }
            }

            val buttonsY = metaStartY + effectiveMetaHeight + buttonsTopGap
            val playX = buttonPad.roundToInt()
            val infoX = playX + pPlay.width + buttonGap
            val favX = infoX + pInfo.width + buttonGap
            pPlay.placeRelative(x = playX, y = buttonsY)
            pInfo.placeRelative(x = infoX, y = buttonsY)
            pFav.placeRelative(x = favX, y = buttonsY)

            if (pRing.width > 0) {
                val bottomRightX = layoutWidth - ringInset - pRing.width
                val bottomRightY = buttonsY + (pPlay.height - pRing.height) / 2
                val topRightX = layoutWidth - ringInset - pRing.width
                val topRightY = ringInset
                val ringVisibility = {
                    (autoScrollAlphaProvider?.invoke()
                            ?: if ((autoScrollProgressProvider?.invoke() ?: -1f) >= 0f) 1f else 0f)
                        .coerceIn(0f, 1f)
                }

                if (isPeekMode) {
                    pRing.placeRelativeWithLayer(x = bottomRightX, y = bottomRightY) {
                        alpha = morphT * ringVisibility()
                    }
                } else if (morphT >= 0.5f) {
                    pRing.placeRelativeWithLayer(x = bottomRightX, y = bottomRightY) {
                        val wideRingAlpha = ((morphT - 0.5f) / 0.5f).coerceIn(0f, 1f)
                        alpha = wideRingAlpha * ringVisibility()
                    }
                } else {
                    pRing.placeRelativeWithLayer(x = topRightX, y = topRightY) {
                        val topRingAlpha = (1f - morphT / 0.5f).coerceIn(0f, 1f)
                        alpha = topRingAlpha * ringVisibility()
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeCarouselItemPhoneDarkPreview() {
    FindroidTheme(darkTheme = true) {
        HomeCarouselItem(
            item =
                dummyMovie.copy(
                    criticRating = 88f,
                    providerIds =
                        mapOf("Imdb" to "tt0437086", "RottenTomatoes" to "m/alita_battle_angel"),
                    runtimeTicks = 73_200_000_000L,
                ),
            autoScrollProgressProvider = { 0.65f },
            onCardClick = {},
            onPlayClick = {},
            onFavoriteClick = {},
            onInfoClick = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 460)
@Composable
private fun HomeCarouselItemPhoneLightFallbackPreview() {
    FindroidTheme(darkTheme = false) {
        HomeCarouselItem(
            item =
                dummyMovie.copy(
                    criticRating = 38f,
                    providerIds = emptyMap(),
                    runtimeTicks = 76_200_000_000L,
                ),
            onCardClick = {},
            onPlayClick = {},
            onFavoriteClick = {},
            onInfoClick = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 640, heightDp = 460)
@Composable
private fun HomeCarouselItemWideHeroPreview() {
    FindroidTheme(darkTheme = true) {
        HomeCarouselItem(
            item =
                dummyMovie.copy(
                    favorite = true,
                    criticRating = 92f,
                    providerIds = mapOf("Imdb" to "tt0437086"),
                    runtimeTicks = 73_200_000_000L,
                ),
            isPeekMode = true,
            expansionFractionProvider = { 1f },
            autoScrollProgressProvider = { 0.65f },
            onCardClick = {},
            onPlayClick = {},
            onFavoriteClick = {},
            onInfoClick = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 280, heightDp = 460)
@Composable
private fun HomeCarouselItemTabletPeekPreview() {
    FindroidTheme(darkTheme = true) {
        HomeCarouselItem(
            item =
                dummyMovie.copy(
                    criticRating = 74f,
                    providerIds = mapOf("Imdb" to "tt0437086"),
                ),
            isPeekMode = true,
            expansionFractionProvider = { 0f },
            onCardClick = {},
            onPlayClick = {},
            onFavoriteClick = {},
            onInfoClick = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 640, heightDp = 280)
@Composable
private fun HomeCarouselItemPhoneLandscapePreview() {
    FindroidTheme(darkTheme = true) {
        HomeCarouselItem(
            item =
                dummyMovie.copy(
                    genres = listOf("Sci-Fi", "Mystery", "Action"),
                    criticRating = 86f,
                    providerIds = mapOf("Imdb" to "tt0437086"),
                    runtimeTicks = 73_200_000_000L,
                ),
            cardHeight = 260.dp,
            expansionFractionProvider = { 1f },
            autoScrollProgressProvider = { 0.65f },
            onCardClick = {},
            onPlayClick = {},
            onFavoriteClick = {},
            onInfoClick = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}

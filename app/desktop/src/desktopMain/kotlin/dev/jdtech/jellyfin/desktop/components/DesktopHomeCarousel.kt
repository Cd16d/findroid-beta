package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.presentation.components.FindroidCircularProgressIndicator
import dev.jdtech.jellyfin.core.presentation.components.HeroCardShape
import dev.jdtech.jellyfin.core.presentation.components.HeroFavoriteActiveColor
import dev.jdtech.jellyfin.core.presentation.components.buildHeroMetadataLine
import dev.jdtech.jellyfin.core.presentation.theme.GoldStar
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.add_to_favorites
import dev.jdtech.jellyfin.desktop.resources.hero_play
import dev.jdtech.jellyfin.desktop.resources.ic_heart
import dev.jdtech.jellyfin.desktop.resources.ic_heart_filled
import dev.jdtech.jellyfin.desktop.resources.ic_imdb_badge
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_rotten_tomatoes_fresh
import dev.jdtech.jellyfin.desktop.resources.ic_rotten_tomatoes_rotten
import dev.jdtech.jellyfin.desktop.resources.ic_star
import dev.jdtech.jellyfin.desktop.resources.more_info_action
import dev.jdtech.jellyfin.desktop.resources.rating_imdb_content_description
import dev.jdtech.jellyfin.desktop.resources.rating_imdb_format
import dev.jdtech.jellyfin.desktop.resources.rating_rt_content_description
import dev.jdtech.jellyfin.desktop.resources.rating_rt_format
import dev.jdtech.jellyfin.desktop.resources.remove_from_favorites
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.utils.HeroCardColors
import dev.jdtech.jellyfin.utils.toBlurHashPainter
import dev.jdtech.jellyfin.utils.toCarouselBackdropUri
import dev.jdtech.jellyfin.utils.toHeroCardColors
import dev.jdtech.jellyfin.utils.toOptimizedImageUri
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.ImageType
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val AUTO_SCROLL_DELAY_MS = 6000L

private fun Int.floorMod(modulus: Int): Int = ((this % modulus) + modulus) % modulus

/**
 * Desktop port of Android tablet `HomeCarousel`:
 * - At or above `720.dp` with at least 2 items, renders one wide hero card alongside a vertical
 *   peek card that smoothly expands on scroll/click.
 * - Below `720.dp`, renders a single adaptive hero card.
 * - Emits a live interpolated BlurHash glow color via [onAmbientColorProviderChanged] and pauses
 *   auto-scroll while dragging.
 */
@Composable
fun DesktopHomeCarousel(
    items: List<FindroidItem>,
    itemsPadding: PaddingValues,
    onItemClick: (FindroidItem) -> Unit,
    onPlayClick: (FindroidItem) -> Unit,
    onFavoriteClick: (FindroidItem) -> Unit,
    modifier: Modifier = Modifier,
    showLogos: Boolean = false,
    onOpenUrl: ((String) -> Unit)? = null,
    onAmbientColorProviderChanged: (() -> Color) -> Unit = {},
) {
    if (items.isEmpty()) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val itemIds = remember(items) { items.map { it.id } }
    val itemGlowColors =
        remember(items) {
            items.map { item ->
                (item.images.backdrop
                        ?: item.images.showBackdrop
                        ?: item.images.primary
                        ?: item.images.showPrimary)
                    ?.blurHash
                    .toHeroCardColors()
                    .glowColor
            }
        }
    val isLooping = items.size > 1
    val loops = if (isLooping) (600 / items.size).coerceAtLeast(20) else 1
    val virtualCount = items.size * loops
    val centerBase = if (isLooping) (virtualCount / 2) - ((virtualCount / 2) % items.size) else 0

    var savedItemIndex by rememberSaveable { mutableIntStateOf(0) }
    val itemIdsKey = remember(itemIds) { itemIds.joinToString(",") }
    var savedItemIdsKey by rememberSaveable { mutableStateOf(itemIdsKey) }
    var resetNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(itemIdsKey) {
        if (savedItemIdsKey != itemIdsKey) {
            savedItemIdsKey = itemIdsKey
            savedItemIndex = 0
            resetNonce++
        }
    }

    val pagerState =
        remember(virtualCount) {
            PagerState(
                currentPage = centerBase + savedItemIndex.coerceIn(0, items.lastIndex),
                currentPageOffsetFraction = 0f,
                pageCount = { virtualCount },
            )
        }

    val activeRealIndex = pagerState.currentPage.floorMod(items.size)
    LaunchedEffect(activeRealIndex, itemIds) { savedItemIndex = activeRealIndex }

    val liveGlowColorProvider: () -> Color =
        remember(pagerState, itemGlowColors) {
            {
                if (itemGlowColors.isEmpty()) {
                    Color.Transparent
                } else if (itemGlowColors.size == 1) {
                    itemGlowColors[0]
                } else {
                    val exactPos = pagerState.currentPage + pagerState.currentPageOffsetFraction
                    val floorPage = floor(exactPos.toDouble()).toInt()
                    val fraction = (exactPos - floorPage).coerceIn(0f, 1f)
                    val c0 = itemGlowColors[floorPage.floorMod(itemGlowColors.size)]
                    val c1 = itemGlowColors[(floorPage + 1).floorMod(itemGlowColors.size)]
                    lerpColor(c0, c1, fraction)
                }
            }
        }
    LaunchedEffect(liveGlowColorProvider) { onAmbientColorProviderChanged(liveGlowColorProvider) }

    LaunchedEffect(resetNonce) {
        if (resetNonce > 0) {
            pagerState.scrollToPage(centerBase)
        }
    }

    val autoScrollProgress = remember { Animatable(0f) }
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    var ringTargetPage by remember(pagerState) { mutableIntStateOf(pagerState.settledPage) }
    val showAutoScrollRing = isLooping && !isDragged && !pagerState.isScrollInProgress
    LaunchedEffect(pagerState, showAutoScrollRing, pagerState.settledPage) {
        if (showAutoScrollRing) {
            ringTargetPage = pagerState.settledPage
        }
    }
    val activeRingAlpha by
        animateFloatAsState(
            targetValue = if (showAutoScrollRing) 1f else 0f,
            animationSpec = tween(durationMillis = if (showAutoScrollRing) 280 else 180),
            label = "desktopCarouselAutoScrollRingAlpha",
        )

    val isDraggedState = rememberUpdatedState(isDragged)
    LaunchedEffect(pagerState, isLooping, virtualCount, centerBase, items.size) {
        withFrameNanos {}
        snapshotFlow {
            val idle = !pagerState.isScrollInProgress && !isDraggedState.value
            if (!idle) {
                null
            } else {
                val page = pagerState.currentPage
                val offsetFraction = pagerState.currentPageOffsetFraction
                val laidOutOffset =
                    pagerState.layoutInfo.visiblePagesInfo.firstOrNull { it.index == page }?.offset
                        ?: 0
                val margin = items.size * 2
                when {
                    isLooping && (page < margin || page > virtualCount - margin) ->
                        centerBase + page.floorMod(items.size)
                    abs(offsetFraction) > 0.001f || laidOutOffset != 0 -> page
                    else -> null
                }
            }
        }
            .collect { targetPage ->
                if (targetPage != null) {
                    pagerState.scrollToPage(targetPage)
                }
            }
    }

    LaunchedEffect(
        isLooping,
        isDragged,
        pagerState.settledPage,
        virtualCount,
        centerBase,
        resetNonce,
    ) {
        if (!isLooping || isDragged) {
            return@LaunchedEffect
        }
        if (pagerState.isScrollInProgress) {
            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
        }
        autoScrollProgress.snapTo(0f)
        autoScrollProgress.animateTo(
            targetValue = 1f,
            animationSpec =
                tween(
                    durationMillis = AUTO_SCROLL_DELAY_MS.toInt(),
                    easing = LinearEasing,
                ),
        )
        val nextPage =
            if (pagerState.currentPage + 1 < virtualCount) {
                pagerState.currentPage + 1
            } else {
                centerBase
            }
        pagerState.animateScrollToPage(
            page = nextPage,
            animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val startPadding = itemsPadding.calculateStartPadding(layoutDirection)
        val endPadding = itemsPadding.calculateEndPadding(layoutDirection)
        val availableWidth = (maxWidth - startPadding - endPadding).coerceAtLeast(1.dp)
        val cardHeight =
            if (constraints.hasBoundedHeight) {
                minOf(430.dp, (maxHeight * 0.68f).coerceAtLeast(260.dp))
            } else {
                410.dp
            }
        val useDualHeroCarousel = availableWidth >= 720.dp && items.size >= 2

        if (useDualHeroCarousel) {
            val itemSpacing = 16.dp
            val maxRightCardWidth = (availableWidth - itemSpacing - 430.dp).coerceAtLeast(240.dp)
            val rightCardWidth =
                (availableWidth * 0.35f).coerceIn(276.dp, 365.dp).coerceAtMost(maxRightCardWidth)
            val heroWidth = (availableWidth - itemSpacing - rightCardWidth).coerceAtLeast(430.dp)
            val heroWidthPx = with(density) { heroWidth.toPx() }
            val rightWidthPx = with(density) { rightCardWidth.toPx() }

            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(start = startPadding, end = endPadding)
                        .clip(HeroCardShape),
            ) {
                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(heroWidth),
                    pageSpacing = itemSpacing,
                    contentPadding =
                        PaddingValues(end = (availableWidth - heroWidth).coerceAtLeast(0.dp)),
                    beyondViewportPageCount = 2,
                ) { virtualPage ->
                    val item = items[virtualPage.floorMod(items.size)]
                    val offsetProvider = {
                        (virtualPage - pagerState.currentPage) -
                            pagerState.currentPageOffsetFraction
                    }
                    val expansionProvider = {
                        val o = offsetProvider()
                        when {
                            o <= 0f -> 1f
                            o >= 1f -> 0f
                            else -> 1f - o
                        }
                    }
                    val widthPxProvider = {
                        lerp(rightWidthPx, heroWidthPx, expansionProvider()).roundToInt()
                    }
                    val autoScrollProgressProvider: (() -> Float)? =
                        if (isLooping) {
                            { autoScrollProgress.value }
                        } else {
                            null
                        }
                    val autoScrollAlphaProvider: (() -> Float)? =
                        if (isLooping) {
                            { if (ringTargetPage == virtualPage) activeRingAlpha else 0f }
                        } else {
                            null
                        }

                    DesktopHomeCarouselItem(
                        item = item,
                        availableWidth = availableWidth,
                        showLogos = showLogos,
                        cardHeight = cardHeight,
                        isPeekMode = true,
                        expansionFractionProvider = expansionProvider,
                        widthPxProvider = widthPxProvider,
                        collapsedWidthPx = rightWidthPx,
                        autoScrollProgressProvider = autoScrollProgressProvider,
                        autoScrollAlphaProvider = autoScrollAlphaProvider,
                        onCardClick = {
                            if (pagerState.currentPage != virtualPage) {
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        page = virtualPage,
                                        animationSpec =
                                            tween(
                                                durationMillis = 650,
                                                easing = FastOutSlowInEasing,
                                            ),
                                    )
                                }
                            } else {
                                onItemClick(item)
                            }
                        },
                        onPlayClick = { onPlayClick(item) },
                        onFavoriteClick = { onFavoriteClick(item) },
                        onInfoClick = { onItemClick(item) },
                        onOpenUrl = onOpenUrl,
                        modifier =
                            Modifier.graphicsLayer {
                                val o = offsetProvider()
                                translationX =
                                    if (o > 1f) (o - 1f) * (rightWidthPx - heroWidthPx) else 0f
                                alpha =
                                    when {
                                        o < 0f -> (1f + o * 1.15f).coerceIn(0f, 1f)
                                        o > 1f -> (1f - (o - 1f) * 1.15f).coerceIn(0f, 1f)
                                        else -> 1f
                                    }
                            },
                    )
                }
            }
        } else {
            val wideFraction = ((availableWidth - 460.dp) / (600.dp - 460.dp)).coerceIn(0f, 1f)

            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(start = startPadding, end = endPadding),
                pageSpacing = 16.dp,
                beyondViewportPageCount = 1,
            ) { virtualPage ->
                val item = items[virtualPage.floorMod(items.size)]
                val autoScrollProgressProvider: (() -> Float)? =
                    if (isLooping) {
                        { autoScrollProgress.value }
                    } else {
                        null
                    }
                val autoScrollAlphaProvider: (() -> Float)? =
                    if (isLooping) {
                        { if (ringTargetPage == virtualPage) activeRingAlpha else 0f }
                    } else {
                        null
                    }
                DesktopHomeCarouselItem(
                    item = item,
                    availableWidth = availableWidth,
                    showLogos = showLogos,
                    cardHeight = cardHeight,
                    isPeekMode = false,
                    expansionFractionProvider = { wideFraction },
                    widthPxProvider = null,
                    autoScrollProgressProvider = autoScrollProgressProvider,
                    autoScrollAlphaProvider = autoScrollAlphaProvider,
                    onCardClick = { onItemClick(item) },
                    onPlayClick = { onPlayClick(item) },
                    onFavoriteClick = { onFavoriteClick(item) },
                    onInfoClick = { onItemClick(item) },
                    onOpenUrl = onOpenUrl,
                )
            }
        }
    }
}

@Composable
private fun DesktopHomeCarouselItem(
    item: FindroidItem,
    availableWidth: Dp,
    onCardClick: () -> Unit,
    onPlayClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLogos: Boolean = false,
    cardHeight: Dp = 410.dp,
    isPeekMode: Boolean = false,
    expansionFractionProvider: () -> Float = { 0f },
    widthPxProvider: (() -> Int)? = null,
    collapsedWidthPx: Float? = null,
    autoScrollProgressProvider: (() -> Float)? = null,
    autoScrollAlphaProvider: (() -> Float)? = null,
    onOpenUrl: ((String) -> Unit)? = null,
) {
    val backdropImage =
        item.images.backdrop
            ?: item.images.showBackdrop
            ?: item.images.primary
            ?: item.images.showPrimary
    val heroColors =
        remember(backdropImage?.blurHash) { backdropImage?.blurHash.toHeroCardColors() }
    val imageUri = backdropImage?.uri.toCarouselBackdropUri(availableWidthDp = availableWidth)
    val blurPlaceholder =
        remember(backdropImage?.blurHash) {
            backdropImage?.blurHash.toBlurHashPainter(width = 64, height = 36)
        }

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
            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    if (!imageUri.isNullOrBlank()) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            placeholder = blurPlaceholder ?: ColorPainter(heroColors.surfaceTint),
                            error = blurPlaceholder ?: ColorPainter(heroColors.surfaceTint),
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize().background(heroColors.surfaceTint),
                        )
                    }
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

            DesktopHeroCardContent(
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
                onOpenUrl = onOpenUrl,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun DesktopHeroCardContent(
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
    onOpenUrl: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isCentered by remember { derivedStateOf { expansionFractionProvider() < 0.45f } }

    val titleText =
        when (item) {
            is FindroidEpisode -> item.seriesName.ifBlank { item.name }
            is FindroidSeason -> item.seriesName.ifBlank { item.name }
            else -> item.name
        }

    val metadataLine = remember(item) { buildHeroMetadataLine(item) }
    val moreInfoText = stringResource(Res.string.more_info_action)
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

    val logoUri =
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
    var isLogoFailed by remember(logoUri) { mutableStateOf(false) }
    var logoAspectRatio by remember(logoUri) { mutableStateOf<Float?>(null) }
    val isLogoVisible = !logoUri.isNullOrBlank() && !isLogoFailed

    Layout(
        modifier = modifier,
        content = {
            // Slot 0: Logo or Title
            if (isLogoVisible) {
                AsyncImage(
                    model = logoUri,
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

            // Slot 1: Rating Badges Row
            Box {
                DesktopHeroRatingBadgesRow(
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

            // Slot 4: Play Button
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
                    painter = painterResource(Res.drawable.ic_play),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(Res.string.hero_play),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Slot 5: Morphing More Info Button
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
                            painter = painterResource(Res.drawable.ic_info),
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

            // Slot 6: Circular Favorite Button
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
                            if (item.favorite) Res.drawable.ic_heart_filled
                            else Res.drawable.ic_heart,
                        ),
                    contentDescription =
                        stringResource(
                            if (item.favorite) Res.string.remove_from_favorites
                            else Res.string.add_to_favorites,
                        ),
                    modifier = Modifier.size(18.dp),
                )
            }

            // Slot 7: Concentric Circular Auto-Scroll Progress Ring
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
            (14.dp.toPx() +
                    18.dp.toPx() +
                    6.dp.toPx() +
                    moreInfoTextWidthPx +
                    14.dp.toPx() +
                    8.dp.toPx())
                .roundToInt()
                .coerceIn(buttonHeightPx, 196.dp.roundToPx())
        val infoW =
            lerp(collapsedInfoW.toFloat(), expandedInfoW.toFloat(), morphT)
                .roundToInt()
                .coerceAtLeast(buttonHeightPx)

        val verticalSecondaryW = collapsedInfoW + buttonGap + favW + buttonGap
        val verticalPlayW =
            (startVerticalContentW.roundToInt() - verticalSecondaryW).coerceAtLeast(1)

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
            measurables[5].measure(Constraints.fixed(width = infoW, height = buttonHeightPx))
        val pFav = measurables[6].measure(Constraints.fixed(width = favW, height = buttonHeightPx))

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
private fun DesktopHeroRatingBadgesRow(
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
            val formattedRating = String.format(Locale.ROOT, "%.1f", communityRating)
            val imdbId = providerIds["Imdb"]?.takeIf { it.isNotBlank() }
            val imdbDescription =
                stringResource(Res.string.rating_imdb_content_description, formattedRating)
            DesktopHeroRatingBadge(
                iconRes = if (imdbId != null) Res.drawable.ic_imdb_badge else Res.drawable.ic_star,
                iconTint = if (imdbId != null) Color.Unspecified else GoldStar,
                iconSize = if (imdbId != null) 18.dp else 15.dp,
                label = stringResource(Res.string.rating_imdb_format, formattedRating),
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
                if (scoreInt >= 60) Res.drawable.ic_rotten_tomatoes_fresh
                else Res.drawable.ic_rotten_tomatoes_rotten
            val rtId = providerIds["RottenTomatoes"]?.takeIf { it.isNotBlank() }
            val rtUrl =
                when {
                    rtId == null -> {
                        val encoded = URLEncoder.encode(titleText, StandardCharsets.UTF_8.name())
                        "https://www.rottentomatoes.com/search?search=$encoded"
                    }
                    rtId.startsWith("http") -> rtId
                    else -> "https://www.rottentomatoes.com/${rtId.trimStart('/')}"
                }
            val rtDescription = stringResource(Res.string.rating_rt_content_description, scoreInt)
            DesktopHeroRatingBadge(
                iconRes = iconRes,
                iconTint = Color.Unspecified,
                iconSize = 16.dp,
                label = stringResource(Res.string.rating_rt_format, scoreInt),
                contentDescription = rtDescription,
                onClick = onOpenUrl?.let { open -> { open(rtUrl) } },
            )
        }
    }
}

@Composable
private fun DesktopHeroRatingBadge(
    iconRes: DrawableResource,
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
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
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
                    if (iconTint != Color.Unspecified) ColorFilter.tint(iconTint) else null,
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

private fun previewHeroItems(): List<FindroidMovie> =
    listOf(
        FindroidMovie(
            id = Uuid.parse("00000000-0000-0000-0000-000000000001"),
            name = "Interstellar",
            originalTitle = null,
            overview =
                "When Earth becomes uninhabitable, a team of explorers travel through a wormhole in space.",
            sources = emptyList(),
            played = false,
            favorite = true,
            canPlay = true,
            canDownload = true,
            runtimeTicks = 101_400_000_000L,
            playbackPositionTicks = 0L,
            premiereDate = null,
            people = emptyList(),
            genres = listOf("Sci-Fi", "Adventure", "Drama"),
            communityRating = 8.7f,
            officialRating = "PG-13",
            status = "",
            productionYear = 2014,
            endDate = null,
            trailer = null,
            images = FindroidImages(),
            chapters = emptyList(),
            trickplayInfo = null,
            criticRating = 73f,
            providerIds = mapOf("Imdb" to "tt0816692"),
        ),
        FindroidMovie(
            id = Uuid.parse("00000000-0000-0000-0000-000000000002"),
            name = "Dune: Part Two",
            originalTitle = null,
            overview =
                "Paul Atreides unites with the Fremen while on a warpath of revenge against the conspirators.",
            sources = emptyList(),
            played = false,
            favorite = false,
            canPlay = true,
            canDownload = true,
            runtimeTicks = 99_600_000_000L,
            playbackPositionTicks = 0L,
            premiereDate = null,
            people = emptyList(),
            genres = listOf("Sci-Fi", "Adventure"),
            communityRating = 8.5f,
            officialRating = "PG-13",
            status = "",
            productionYear = 2024,
            endDate = null,
            trailer = null,
            images = FindroidImages(),
            chapters = emptyList(),
            trickplayInfo = null,
            criticRating = 92f,
        ),
    )

@Preview
@Composable
private fun DesktopHomeCarouselWidePreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(
            modifier =
                Modifier.width(1080.dp)
                    .height(460.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 16.dp),
        ) {
            DesktopHomeCarousel(
                items = previewHeroItems(),
                itemsPadding = PaddingValues(horizontal = 24.dp),
                onItemClick = {},
                onPlayClick = {},
                onFavoriteClick = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopHomeCarouselNarrowPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(
            modifier =
                Modifier.width(560.dp)
                    .height(440.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 16.dp),
        ) {
            DesktopHomeCarousel(
                items = previewHeroItems(),
                itemsPadding = PaddingValues(horizontal = 24.dp),
                onItemClick = {},
                onPlayClick = {},
                onFavoriteClick = {},
            )
        }
    }
}

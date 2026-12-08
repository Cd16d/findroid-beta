package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.jdtech.jellyfin.core.presentation.components.HeroCardShape
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovies
import dev.jdtech.jellyfin.film.presentation.home.HomeAction
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.utils.toHeroCardColors
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val AUTO_SCROLL_DELAY_MS = 6000L

private fun Int.floorMod(modulus: Int): Int = ((this % modulus) + modulus) % modulus

/**
 * Responsive Home hero carousel with infinite forward/backward scrolling.
 *
 * Below `720.dp` available width, a single card widens smoothly from a Google TV vertical card into
 * a wide cinematic hero at fixed height. At or above `720.dp` (with at least 2 items), it displays
 * one large hero card on the left alongside a vertical right card that expands smoothly on scroll
 * while exiting cards slide cleanly out to the left without reflowing.
 */
@Composable
fun HomeCarousel(
    items: List<FindroidItem>,
    itemsPadding: PaddingValues,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    showLogos: Boolean = false,
    onAmbientColorProviderChanged: (() -> Color) -> Unit = {},
) {
    if (items.isEmpty()) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val configuration = LocalConfiguration.current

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
    var ringTargetPage by remember { mutableIntStateOf(pagerState.settledPage) }
    val showAutoScrollRing = isLooping && !isDragged && !pagerState.isScrollInProgress
    LaunchedEffect(showAutoScrollRing, pagerState.settledPage) {
        if (showAutoScrollRing) {
            ringTargetPage = pagerState.settledPage
        }
    }
    val activeRingAlpha by
        animateFloatAsState(
            targetValue = if (showAutoScrollRing) 1f else 0f,
            animationSpec = tween(durationMillis = if (showAutoScrollRing) 280 else 180),
            label = "carouselAutoScrollRingAlpha",
        )

    // Snap any interrupted mid-transition offset or stale layout position when idle without
    // keying on isScrollInProgress so scrollToPage does not cancel its own LaunchedEffect.
    val isDraggedState = rememberUpdatedState(isDragged)
    LaunchedEffect(pagerState, isLooping, virtualCount, centerBase, items.size) {
        // Wait one frame after composition/reactivation so HorizontalPager is attached and
        // forceRemeasure() executes against the active LayoutNode.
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
            minOf(430.dp, (configuration.screenHeightDp.dp * 0.68f).coerceAtLeast(260.dp))
        val useDualHeroCarousel = availableWidth >= 720.dp && items.size >= 2

        if (useDualHeroCarousel) {
            val itemSpacing = MaterialTheme.spacings.medium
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

                    HomeCarouselItem(
                        item = item,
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
                                onAction(HomeAction.OnItemClick(item))
                            }
                        },
                        onPlayClick = { onAction(HomeAction.OnPlayClick(item)) },
                        onFavoriteClick = { onAction(HomeAction.OnFavoriteClick(item)) },
                        onInfoClick = { onAction(HomeAction.OnItemClick(item)) },
                        modifier =
                            Modifier.graphicsLayer {
                                val o = offsetProvider()
                                // Keep right-side vertical cards flush at exact pageSpacing next
                                // to the shrinking/expanding card ahead of them.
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
                pageSpacing = MaterialTheme.spacings.medium,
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
                HomeCarouselItem(
                    item = item,
                    showLogos = showLogos,
                    cardHeight = cardHeight,
                    isPeekMode = false,
                    expansionFractionProvider = { wideFraction },
                    widthPxProvider = null,
                    autoScrollProgressProvider = autoScrollProgressProvider,
                    autoScrollAlphaProvider = autoScrollAlphaProvider,
                    onCardClick = { onAction(HomeAction.OnItemClick(item)) },
                    onPlayClick = { onAction(HomeAction.OnPlayClick(item)) },
                    onFavoriteClick = { onAction(HomeAction.OnFavoriteClick(item)) },
                    onInfoClick = { onAction(HomeAction.OnItemClick(item)) },
                )
            }
        }
    }
}

private val previewCarouselItems =
    listOf(
        dummyMovie.copy(
            criticRating = 88f,
            providerIds = mapOf("Imdb" to "tt0437086"),
            runtimeTicks = 73_200_000_000L,
        ),
        dummyMovie.copy(
            id = UUID.fromString("11111111-1111-1111-1111-111111111111"),
            name = "Blade Runner 2049",
            criticRating = 87f,
            communityRating = 8.0f,
            genres = listOf("Sci-Fi", "Mystery"),
            productionYear = 2017,
            runtimeTicks = 98_400_000_000L,
        ),
        dummyMovie.copy(
            id = UUID.fromString("22222222-2222-2222-2222-222222222222"),
            name = "Dune: Part Two",
            criticRating = 92f,
            communityRating = 8.5f,
            genres = listOf("Adventure", "Sci-Fi"),
            productionYear = 2024,
            runtimeTicks = 99_600_000_000L,
        ),
    )

@Composable
@Preview(showBackground = true, widthDp = 392, heightDp = 460)
private fun HomeCarouselPhonePreview() {
    FindroidTheme(darkTheme = true) {
        HomeCarousel(
            items = previewCarouselItems,
            itemsPadding = PaddingValues(horizontal = 24.dp),
            onAction = {},
        )
    }
}

@Composable
@Preview(showBackground = true, widthDp = 640, heightDp = 460)
private fun HomeCarouselMediumExpandingPreview() {
    FindroidTheme(darkTheme = true) {
        HomeCarousel(
            items = previewCarouselItems,
            itemsPadding = PaddingValues(horizontal = 24.dp),
            onAction = {},
        )
    }
}

@Composable
@Preview(showBackground = true, widthDp = 1024, heightDp = 460)
private fun HomeCarouselTabletHeroPreview() {
    FindroidTheme(darkTheme = true) {
        HomeCarousel(
            items = dummyMovies + previewCarouselItems.drop(1),
            itemsPadding = PaddingValues(horizontal = 24.dp),
            onAction = {},
        )
    }
}

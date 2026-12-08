package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.components.FindroidCircularProgressIndicator
import dev.jdtech.jellyfin.core.presentation.components.HeroCardShape
import dev.jdtech.jellyfin.core.presentation.components.HeroFavoriteActiveColor
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovies
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.utils.toHeroCardColors

private const val AUTO_SCROLL_DELAY_MS = 6000L

/**
 * TV top hero carousel displaying a single rotating media highlight at a time with BlurHash
 * harmonized Play, More info, and Favorite actions plus an auto-advance circular progress loader.
 *
 * @param items List of media items displayed in carousel.
 * @param onPlay Callback executed to start playback for the active item.
 * @param onDetails Callback executed to open item details screen.
 * @param onFavorite Callback executed to toggle favorite status for the active item.
 * @param modifier Optional modifier applied to carousel surface. Defaults to [Modifier].
 * @param isActive Whether carousel auto-rotation is active. Defaults to `true`.
 * @param showLogo Whether to display media logo image over backdrop. Defaults to `false`.
 * @param playFocusRequester Optional FocusRequester for the Play action button.
 * @param upFocusRequester Optional FocusRequester directed on D-pad up navigation.
 * @param downFocusRequester Optional FocusRequester directed on D-pad down navigation.
 * @param onFocusChanged Optional callback triggered when carousel focus state changes.
 * @param onAmbientColorChanged Optional callback emitting the active item's BlurHash glow color.
 */
@Composable
fun HomeCarousel(
    items: List<FindroidItem>,
    onPlay: (FindroidItem) -> Unit,
    onDetails: (FindroidItem) -> Unit,
    onFavorite: (FindroidItem) -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    showLogo: Boolean = false,
    playFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    onAmbientColorChanged: ((Color) -> Unit)? = null,
) {
    if (items.isEmpty()) return

    var activeIndex by rememberSaveable { mutableIntStateOf(0) }
    val itemIdsKey = remember(items) { items.joinToString(",") { it.id.toString() } }
    var savedItemIdsKey by rememberSaveable { mutableStateOf(itemIdsKey) }
    LaunchedEffect(itemIdsKey) {
        if (savedItemIdsKey != itemIdsKey) {
            savedItemIdsKey = itemIdsKey
            activeIndex = 0
        }
    }

    val safeIndex = activeIndex.coerceIn(0, items.lastIndex)
    val currentItem = items[safeIndex]

    val backdropImage =
        currentItem.images.backdrop
            ?: currentItem.images.showBackdrop
            ?: currentItem.images.primary
            ?: currentItem.images.showPrimary
    val heroColors =
        remember(backdropImage?.blurHash) { backdropImage?.blurHash.toHeroCardColors() }
    LaunchedEffect(heroColors.glowColor) { onAmbientColorChanged?.invoke(heroColors.glowColor) }

    val animatedTitleTint by
        animateColorAsState(
            targetValue = heroColors.titleTint,
            animationSpec = tween(durationMillis = 350),
            label = "tvCarouselTitleTint",
        )
    val animatedButtonContainer by
        animateColorAsState(
            targetValue = heroColors.buttonContainer,
            animationSpec = tween(durationMillis = 350),
            label = "tvCarouselButtonContainer",
        )
    val animatedButtonContent by
        animateColorAsState(
            targetValue = heroColors.buttonContent,
            animationSpec = tween(durationMillis = 350),
            label = "tvCarouselButtonContent",
        )

    var hasCarouselFocus by remember { mutableStateOf(false) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val autoScrollProgress = remember { Animatable(0f) }

    LaunchedEffect(isActive, safeIndex, items.size, lastInteractionTime) {
        if (!isActive || items.size <= 1) {
            autoScrollProgress.snapTo(0f)
            return@LaunchedEffect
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
        activeIndex = (safeIndex + 1) % items.size
    }

    val ringAlpha by
        animateFloatAsState(
            targetValue = if (isActive && items.size > 1) 1f else 0f,
            animationSpec = tween(durationMillis = 280),
            label = "tvCarouselRingAlpha",
        )

    val effectivePlayRequester = playFocusRequester ?: remember { FocusRequester() }
    val infoFocusRequester = remember { FocusRequester() }
    val favoriteFocusRequester = remember { FocusRequester() }

    Box(
        modifier =
            modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .clip(HeroCardShape)
                .border(1.dp, Color.White.copy(alpha = 0.12f), HeroCardShape)
                .onFocusChanged { focusState ->
                    if (hasCarouselFocus != focusState.hasFocus) {
                        hasCarouselFocus = focusState.hasFocus
                        lastInteractionTime = System.currentTimeMillis()
                        onFocusChanged?.invoke(focusState.hasFocus)
                    }
                },
    ) {
        AnimatedContent(
            targetState = safeIndex,
            transitionSpec = {
                fadeIn(animationSpec = tween(350)).togetherWith(fadeOut(animationSpec = tween(350)))
            },
            label = "carouselSlide",
            modifier = Modifier.fillMaxSize(),
        ) { targetIndex ->
            val slideItem = items.getOrElse(targetIndex) { items.first() }
            HomeCarouselItem(
                item = slideItem,
                showLogo = showLogo,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 14.dp),
        ) {
            // Play Button (BlurHash-harmonized primary pill matching Phone)
            Surface(
                onClick = { onPlay(currentItem) },
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = animatedButtonContainer.copy(alpha = 0.86f),
                        focusedContainerColor = animatedButtonContainer,
                        contentColor = animatedButtonContent,
                        focusedContentColor = animatedButtonContent,
                    ),
                border =
                    ClickableSurfaceDefaults.border(
                        border = Border.None,
                        focusedBorder =
                            Border(
                                border = BorderStroke(2.dp, Color.White),
                                inset = 3.dp,
                                shape = CircleShape,
                            ),
                    ),
                modifier =
                    Modifier.height(40.dp)
                        .widthIn(min = 148.dp)
                        .focusRequester(effectivePlayRequester)
                        .focusProperties {
                            if (upFocusRequester != null) up = upFocusRequester
                            if (downFocusRequester != null) down = downFocusRequester
                            left = effectivePlayRequester
                            right = infoFocusRequester
                        }
                        .onFocusChanged {
                            if (it.isFocused) {
                                lastInteractionTime = System.currentTimeMillis()
                            }
                        }
                        .onPreviewKeyEvent { keyEvent ->
                            when (keyEvent.type) {
                                KeyEventType.KeyDown -> {
                                    lastInteractionTime = System.currentTimeMillis()
                                    if (keyEvent.key == Key.DirectionLeft) {
                                        if (items.size > 1) {
                                            activeIndex = (safeIndex - 1 + items.size) % items.size
                                        }
                                        true
                                    } else {
                                        false
                                    }
                                }
                                KeyEventType.KeyUp -> keyEvent.key == Key.DirectionLeft
                                else -> false
                            }
                        },
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 16.dp),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_play),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(CoreR.string.play),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // More Info Button
            Surface(
                onClick = { onDetails(currentItem) },
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = animatedTitleTint.copy(alpha = 0.15f),
                        focusedContainerColor = animatedTitleTint.copy(alpha = 0.28f),
                        contentColor = animatedTitleTint,
                        focusedContentColor = Color.White,
                    ),
                border =
                    ClickableSurfaceDefaults.border(
                        border =
                            Border(
                                border = BorderStroke(1.dp, animatedTitleTint.copy(alpha = 0.24f)),
                                shape = CircleShape,
                            ),
                        focusedBorder =
                            Border(
                                border = BorderStroke(2.dp, Color.White),
                                inset = 3.dp,
                                shape = CircleShape,
                            ),
                    ),
                modifier =
                    Modifier.height(40.dp)
                        .focusRequester(infoFocusRequester)
                        .focusProperties {
                            if (upFocusRequester != null) up = upFocusRequester
                            if (downFocusRequester != null) down = downFocusRequester
                            left = effectivePlayRequester
                            right = favoriteFocusRequester
                        }
                        .onFocusChanged {
                            if (it.isFocused) {
                                lastInteractionTime = System.currentTimeMillis()
                            }
                        },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_info),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(CoreR.string.more_info_action),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Circular Favorite Button
            Surface(
                onClick = {
                    lastInteractionTime = System.currentTimeMillis()
                    onFavorite(currentItem)
                },
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor =
                            animatedTitleTint.copy(
                                alpha = if (currentItem.favorite) 0.22f else 0.15f,
                            ),
                        focusedContainerColor =
                            animatedTitleTint.copy(
                                alpha = if (currentItem.favorite) 0.34f else 0.28f,
                            ),
                        contentColor =
                            if (currentItem.favorite) HeroFavoriteActiveColor
                            else animatedTitleTint,
                        focusedContentColor =
                            if (currentItem.favorite) HeroFavoriteActiveColor else Color.White,
                    ),
                border =
                    ClickableSurfaceDefaults.border(
                        border =
                            Border(
                                border =
                                    BorderStroke(
                                        width = 1.dp,
                                        color =
                                            animatedTitleTint.copy(
                                                alpha = if (currentItem.favorite) 0.34f else 0.24f,
                                            ),
                                    ),
                                shape = CircleShape,
                            ),
                        focusedBorder =
                            Border(
                                border = BorderStroke(2.dp, Color.White),
                                inset = 3.dp,
                                shape = CircleShape,
                            ),
                    ),
                modifier =
                    Modifier.size(40.dp)
                        .focusRequester(favoriteFocusRequester)
                        .focusProperties {
                            if (upFocusRequester != null) up = upFocusRequester
                            if (downFocusRequester != null) down = downFocusRequester
                            left = infoFocusRequester
                            right = favoriteFocusRequester
                        }
                        .onFocusChanged {
                            if (it.isFocused) {
                                lastInteractionTime = System.currentTimeMillis()
                            }
                        }
                        .onPreviewKeyEvent { keyEvent ->
                            when (keyEvent.type) {
                                KeyEventType.KeyDown -> {
                                    lastInteractionTime = System.currentTimeMillis()
                                    if (keyEvent.key == Key.DirectionRight) {
                                        if (items.size > 1) {
                                            activeIndex = (safeIndex + 1) % items.size
                                        }
                                        true
                                    } else {
                                        false
                                    }
                                }
                                KeyEventType.KeyUp -> keyEvent.key == Key.DirectionRight
                                else -> false
                            }
                        },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        painter =
                            painterResource(
                                if (currentItem.favorite) CoreR.drawable.ic_heart_filled
                                else CoreR.drawable.ic_heart,
                            ),
                        contentDescription =
                            stringResource(
                                if (currentItem.favorite) CoreR.string.remove_from_favorites
                                else CoreR.string.add_to_favorites,
                            ),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (items.size > 1 && ringAlpha > 0.001f) {
            FindroidCircularProgressIndicator(
                progress = { autoScrollProgress.value.coerceIn(0f, 1f) },
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 20.dp)
                        .size(28.dp)
                        .graphicsLayer { alpha = ringAlpha },
                color = animatedTitleTint.copy(alpha = 0.90f),
                trackColor = animatedTitleTint.copy(alpha = 0.24f),
                strokeWidth = 3.5.dp,
                strokeCap = StrokeCap.Round,
                gapSize = 3.dp,
            )
        }
    }
}

@Composable
@Preview(showBackground = false, device = "id:tv_1080p")
private fun HomeCarouselPreview() {
    FindroidTheme {
        HomeCarousel(
            items = dummyMovies,
            onPlay = {},
            onDetails = {},
            onFavorite = {},
            modifier = Modifier.fillMaxWidth().height(420.dp),
        )
    }
}

@Composable
@Preview(showBackground = false, device = "id:tv_1080p")
private fun HomeCarouselFavoritedPreview() {
    FindroidTheme {
        HomeCarousel(
            items =
                dummyMovies.mapIndexed { index, movie ->
                    if (index == 0) movie.copy(favorite = true, criticRating = 91f) else movie
                },
            onPlay = {},
            onDetails = {},
            onFavorite = {},
            modifier = Modifier.fillMaxWidth().height(420.dp),
        )
    }
}

package dev.jdtech.jellyfin.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.presentation.film.components.HomeHeader
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding

/**
 * Shared chrome state connecting root-level destinations (Home, Media, and Tablet Search) to the
 * unified floating header overlay and edge-to-edge Home ambient glow in `NavigationRoot`.
 *
 * Per-route scroll providers prevent crossfade disposal races when navigating between top-level
 * tabs.
 */
@Stable
class AppChromeState {
    var homeAmbientColorProvider: () -> Color by mutableStateOf({ Color.Transparent })
    var homeAmbientTopAnchorPx: Float by mutableFloatStateOf(0f)
    var homePullProgress: Float by mutableFloatStateOf(0f)

    var rootWidthPx: Int by mutableIntStateOf(0)
    var contentWidthPx: Int by mutableIntStateOf(0)

    var homeScrollOffsetProvider: () -> Float by mutableStateOf({ 0f })
    var mediaScrollOffsetProvider: () -> Float by mutableStateOf({ 0f })
    var searchScrollOffsetProvider: () -> Float by mutableStateOf({ 0f })

    var searchCenterContent: (@Composable () -> Unit)? by mutableStateOf(null)
    var searchBottomContent: (@Composable () -> Unit)? by mutableStateOf(null)
}

val LocalAppChromeState = compositionLocalOf<AppChromeState?> { null }

/**
 * Draws the full-bleed BlurHash ambient wash anchored behind the hero carousel so it illuminates
 * behind the translucent navigation rail and fades cleanly with vertical scrolling.
 */
internal fun DrawScope.drawHomeAmbientGlow(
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
 * Full-width edge-to-edge floating application header rendered above `NavigationSuiteScaffold` in a
 * Google Play style layout: standalone Findroid icon aligned above the navigation rail (on tablet)
 * or leading edge (on phone), server pill (`ic_server` + server name) aligned with screen content,
 * optional centered bar content, and optional full-height linear gradient scrim anchored behind
 * header + filters.
 */
@Composable
fun UnifiedAppHeader(
    serverName: String,
    userName: String,
    userImageUrl: Any?,
    isLoading: Boolean,
    isError: Boolean,
    pullProgress: Float,
    isOffline: Boolean,
    isCheckingConnection: Boolean,
    onServerClick: () -> Unit,
    onErrorClick: () -> Unit,
    onRetryClick: () -> Unit,
    onOfflineClick: () -> Unit,
    onUserClick: () -> Unit,
    isSyncPlayActive: Boolean,
    isSyncPlayPlaying: Boolean,
    isSyncPlayReconnecting: Boolean,
    isSyncPlayDisconnected: Boolean,
    onSyncPlayClick: () -> Unit,
    scrollOffsetProvider: () -> Float,
    modifier: Modifier = Modifier,
    isNavRail: Boolean = false,
    showStandaloneRailLogo: Boolean = isNavRail,
    railWidthDp: Dp = 0.dp,
    centerContent: (@Composable () -> Unit)? = null,
    bottomContent: (@Composable () -> Unit)? = null,
) {
    val safePadding = rememberSafePadding(handleStartInsets = true, handleBottomInsets = false)
    val density = LocalDensity.current
    val fadeDistancePx = with(density) { 96.dp.toPx() }
    val scrimColor = MaterialTheme.colorScheme.surface

    val paddingStart = safePadding.start + MaterialTheme.spacings.default
    val paddingTop = safePadding.top + MaterialTheme.spacings.small
    val paddingEnd = safePadding.end + MaterialTheme.spacings.default

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .drawBehind {
                    val scrimAlpha = (scrollOffsetProvider() / fadeDistancePx).coerceIn(0f, 1f)
                    if (scrimAlpha > 0.001f) {
                        drawRect(
                            brush =
                                Brush.verticalGradient(
                                    colors =
                                        listOf(
                                            scrimColor.copy(alpha = scrimAlpha),
                                            Color.Transparent,
                                        ),
                                ),
                        )
                    }
                }
                .padding(top = paddingTop, bottom = MaterialTheme.spacings.small),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = paddingEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isNavRail && showStandaloneRailLogo) {
                val railInnerWidth = (railWidthDp - safePadding.start).coerceAtLeast(64.dp)
                Box(
                    modifier =
                        Modifier.padding(start = safePadding.start)
                            .width(railInnerWidth)
                            .height(56.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_logo),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = Color.Unspecified,
                    )
                }
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.default))
            } else if (isNavRail) {
                Spacer(modifier = Modifier.width(railWidthDp + MaterialTheme.spacings.default))
            } else {
                Spacer(modifier = Modifier.width(paddingStart))
            }

            HomeHeader(
                serverName = serverName,
                userName = userName,
                userImageUrl = userImageUrl,
                isLoading = isLoading,
                isError = isError,
                pullProgress = pullProgress,
                isOffline = isOffline,
                isCheckingConnection = isCheckingConnection,
                onServerClick = onServerClick,
                onErrorClick = onErrorClick,
                onRetryClick = onRetryClick,
                onOfflineClick = onOfflineClick,
                onUserClick = onUserClick,
                isSyncPlayActive = isSyncPlayActive,
                isSyncPlayPlaying = isSyncPlayPlaying,
                isSyncPlayReconnecting = isSyncPlayReconnecting,
                isSyncPlayDisconnected = isSyncPlayDisconnected,
                onSyncPlayClick = onSyncPlayClick,
                modifier = Modifier.weight(1f),
                showAppLogoInServerPill = !(isNavRail && showStandaloneRailLogo),
                centerContent = centerContent,
            )
        }

        if (bottomContent != null) {
            Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
            Box(
                modifier =
                    Modifier.fillMaxWidth().padding(start = if (isNavRail) railWidthDp else 0.dp),
            ) {
                bottomContent()
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 411)
@Composable
private fun UnifiedAppHeaderPhonePreview() {
    FindroidTheme(darkTheme = true) {
        UnifiedAppHeader(
            serverName = "Jellyfin Home",
            userName = "David",
            userImageUrl = null,
            isLoading = false,
            isError = false,
            pullProgress = 0f,
            isOffline = false,
            isCheckingConnection = false,
            onServerClick = {},
            onErrorClick = {},
            onRetryClick = {},
            onOfflineClick = {},
            onUserClick = {},
            isSyncPlayActive = true,
            isSyncPlayPlaying = true,
            isSyncPlayReconnecting = false,
            isSyncPlayDisconnected = false,
            onSyncPlayClick = {},
            scrollOffsetProvider = { 120f },
        )
    }
}

@Preview(showBackground = true, widthDp = 840)
@Composable
private fun UnifiedAppHeaderPhoneLandscapePreview() {
    FindroidTheme(darkTheme = true) {
        UnifiedAppHeader(
            serverName = "Jellyfin Home",
            userName = "David",
            userImageUrl = null,
            isLoading = false,
            isError = false,
            pullProgress = 0f,
            isOffline = false,
            isCheckingConnection = false,
            onServerClick = {},
            onErrorClick = {},
            onRetryClick = {},
            onOfflineClick = {},
            onUserClick = {},
            isSyncPlayActive = false,
            isSyncPlayPlaying = false,
            isSyncPlayReconnecting = false,
            isSyncPlayDisconnected = false,
            onSyncPlayClick = {},
            scrollOffsetProvider = { 0f },
            isNavRail = true,
            showStandaloneRailLogo = false,
            railWidthDp = 96.dp,
        )
    }
}

@Preview(showBackground = true, widthDp = 1024)
@Composable
private fun UnifiedAppHeaderTabletHomePreview() {
    FindroidTheme(darkTheme = true) {
        UnifiedAppHeader(
            serverName = "Home Theater",
            userName = "David",
            userImageUrl = null,
            isLoading = false,
            isError = false,
            pullProgress = 0f,
            isOffline = false,
            isCheckingConnection = false,
            onServerClick = {},
            onErrorClick = {},
            onRetryClick = {},
            onOfflineClick = {},
            onUserClick = {},
            isSyncPlayActive = false,
            isSyncPlayPlaying = false,
            isSyncPlayReconnecting = false,
            isSyncPlayDisconnected = false,
            onSyncPlayClick = {},
            scrollOffsetProvider = { 0f },
            isNavRail = true,
            railWidthDp = 96.dp,
        )
    }
}

@Preview(showBackground = true, widthDp = 1024)
@Composable
private fun UnifiedAppHeaderTabletSearchPreview() {
    FindroidTheme(darkTheme = true) {
        UnifiedAppHeader(
            serverName = "Home Theater",
            userName = "David",
            userImageUrl = null,
            isLoading = false,
            isError = false,
            pullProgress = 0f,
            isOffline = false,
            isCheckingConnection = false,
            onServerClick = {},
            onErrorClick = {},
            onRetryClick = {},
            onOfflineClick = {},
            onUserClick = {},
            isSyncPlayActive = true,
            isSyncPlayPlaying = false,
            isSyncPlayReconnecting = false,
            isSyncPlayDisconnected = false,
            onSyncPlayClick = {},
            scrollOffsetProvider = { 140f },
            isNavRail = true,
            railWidthDp = 96.dp,
            centerContent = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = MaterialTheme.spacings.medium),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Search movies & series...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            bottomContent = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = true, onClick = {}, label = { Text("Movies") })
                    FilterChip(selected = false, onClick = {}, label = { Text("Series") })
                    FilterChip(selected = false, onClick = {}, label = { Text("Genres") })
                }
            },
        )
    }
}

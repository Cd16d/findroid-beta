package dev.jdtech.jellyfin.presentation.cast.components

import android.graphics.Matrix
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.player.cast.models.CastPlaybackStatus
import dev.jdtech.jellyfin.player.cast.models.CastPlayerState
import dev.jdtech.jellyfin.player.cast.models.Device
import dev.jdtech.jellyfin.player.cast.models.DeviceSource
import dev.jdtech.jellyfin.player.cast.presentation.CastPlayerViewModel
import dev.jdtech.jellyfin.presentation.cast.MiniPlayerThemeColors
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class DpadDirection(
    val rotationDeg: Float,
    val command: FindroidRemoteCommand,
) {
    UP(rotationDeg = -90f, command = FindroidRemoteCommand.MOVE_UP),
    RIGHT(rotationDeg = 0f, command = FindroidRemoteCommand.MOVE_RIGHT),
    DOWN(rotationDeg = 90f, command = FindroidRemoteCommand.MOVE_DOWN),
    LEFT(rotationDeg = 180f, command = FindroidRemoteCommand.MOVE_LEFT),
}

private const val INNER_RADIUS_RATIO = 0.47f
private const val CENTER_BUTTON_DIAMETER_RATIO = 0.38f
private const val HALF_GAP_RATIO = 0.0425f
private const val OUTER_CORNER_RATIO = 0.095f
private const val INNER_CORNER_RATIO = 0.075f

/**
 * Modern Material 3 Expressive remote control upper canvas featuring a sculpted 5-piece circular
 * annular-sector D-pad and the connected Settings · Home · Back bar. Designed to pair above the
 * shared [CastExpandedPlayerControlsDeck].
 */
@Composable
fun CastRemoteControlView(
    uiState: CastPlayerViewModel.UiState,
    onSendCommand: (FindroidRemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
    themeColors: MiniPlayerThemeColors? = null,
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 12.dp),
    ) {
        val navBarHeight = 56.dp
        val minVerticalGaps = 48.dp
        val dpadSize =
            minOf(maxWidth, maxHeight - navBarHeight - minVerticalGaps, 268.dp)
                .coerceAtLeast(160.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.weight(0.8f))

            RemoteDpadControl(
                dpadSize = dpadSize,
                supportedCommands = uiState.supportedRemoteCommands,
                supportsRemoteNavigation = uiState.supportsRemoteNavigation,
                onSendCommand = onSendCommand,
                themeColors = themeColors,
            )

            Spacer(modifier = Modifier.weight(1f))

            RemoteNavigationBar(
                supportedCommands = uiState.supportedRemoteCommands,
                supportsRemoteNavigation = uiState.supportsRemoteNavigation,
                onSendCommand = onSendCommand,
                themeColors = themeColors,
            )

            Spacer(modifier = Modifier.weight(0.55f))
        }
    }
}

@Composable
internal fun RemoteDpadControl(
    dpadSize: Dp,
    supportedCommands: Set<FindroidRemoteCommand>,
    supportsRemoteNavigation: Boolean,
    onSendCommand: (FindroidRemoteCommand) -> Unit,
    themeColors: MiniPlayerThemeColors?,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val accentColor = themeColors?.accentColor ?: MaterialTheme.colorScheme.primary
    val onAccentColor = themeColors?.onAccentColor ?: MaterialTheme.colorScheme.onPrimary
    val idleWedgeColor =
        themeColors?.colorScheme?.surfaceContainerHighest
            ?: MaterialTheme.colorScheme.surfaceContainerHighest
    val pressedWedgeColor =
        themeColors?.colorScheme?.secondaryContainer ?: MaterialTheme.colorScheme.secondaryContainer
    val borderColor =
        (themeColors?.colorScheme?.outlineVariant ?: MaterialTheme.colorScheme.outlineVariant).copy(
            alpha = 0.22f,
        )

    var pressedDirection by remember { mutableStateOf<DpadDirection?>(null) }

    val centerInteractionSource = remember { MutableInteractionSource() }
    val isCenterPressed by centerInteractionSource.collectIsPressedAsState()
    val centerScale by
        animateFloatAsState(
            targetValue = if (isCenterPressed) 0.90f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "remoteCenterScale",
        )

    fun isCommandEnabled(command: FindroidRemoteCommand): Boolean =
        supportsRemoteNavigation || command in supportedCommands

    val upEnabled = isCommandEnabled(FindroidRemoteCommand.MOVE_UP)
    val rightEnabled = isCommandEnabled(FindroidRemoteCommand.MOVE_RIGHT)
    val downEnabled = isCommandEnabled(FindroidRemoteCommand.MOVE_DOWN)
    val leftEnabled = isCommandEnabled(FindroidRemoteCommand.MOVE_LEFT)

    val wedgeColors =
        mapOf(
            DpadDirection.UP to
                animateColorAsState(
                        targetValue =
                            when {
                                !upEnabled -> idleWedgeColor.copy(alpha = 0.4f)
                                pressedDirection == DpadDirection.UP -> pressedWedgeColor
                                else -> idleWedgeColor
                            },
                        animationSpec = tween(durationMillis = 150),
                        label = "dpadUpColor",
                    )
                    .value,
            DpadDirection.RIGHT to
                animateColorAsState(
                        targetValue =
                            when {
                                !rightEnabled -> idleWedgeColor.copy(alpha = 0.4f)
                                pressedDirection == DpadDirection.RIGHT -> pressedWedgeColor
                                else -> idleWedgeColor
                            },
                        animationSpec = tween(durationMillis = 150),
                        label = "dpadRightColor",
                    )
                    .value,
            DpadDirection.DOWN to
                animateColorAsState(
                        targetValue =
                            when {
                                !downEnabled -> idleWedgeColor.copy(alpha = 0.4f)
                                pressedDirection == DpadDirection.DOWN -> pressedWedgeColor
                                else -> idleWedgeColor
                            },
                        animationSpec = tween(durationMillis = 150),
                        label = "dpadDownColor",
                    )
                    .value,
            DpadDirection.LEFT to
                animateColorAsState(
                        targetValue =
                            when {
                                !leftEnabled -> idleWedgeColor.copy(alpha = 0.4f)
                                pressedDirection == DpadDirection.LEFT -> pressedWedgeColor
                                else -> idleWedgeColor
                            },
                        animationSpec = tween(durationMillis = 150),
                        label = "dpadLeftColor",
                    )
                    .value,
        )

    val wedgeScales =
        mapOf(
            DpadDirection.UP to
                animateFloatAsState(
                        targetValue = if (pressedDirection == DpadDirection.UP) 0.96f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dpadUpScale",
                    )
                    .value,
            DpadDirection.RIGHT to
                animateFloatAsState(
                        targetValue = if (pressedDirection == DpadDirection.RIGHT) 0.96f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dpadRightScale",
                    )
                    .value,
            DpadDirection.DOWN to
                animateFloatAsState(
                        targetValue = if (pressedDirection == DpadDirection.DOWN) 0.96f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dpadDownScale",
                    )
                    .value,
            DpadDirection.LEFT to
                animateFloatAsState(
                        targetValue = if (pressedDirection == DpadDirection.LEFT) 0.96f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dpadLeftScale",
                    )
                    .value,
        )

    val upDescription = stringResource(CoreR.string.remote_dpad_up)
    val rightDescription = stringResource(CoreR.string.remote_dpad_right)
    val downDescription = stringResource(CoreR.string.remote_dpad_down)
    val leftDescription = stringResource(CoreR.string.remote_dpad_left)
    val okDescription = stringResource(CoreR.string.remote_dpad_ok)

    val centerSize = dpadSize * CENTER_BUTTON_DIAMETER_RATIO
    val semanticHitSize = dpadSize * 0.28f

    Box(
        modifier = modifier.size(dpadSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier =
                Modifier.fillMaxSize().pointerInput(
                    upEnabled,
                    rightEnabled,
                    downEnabled,
                    leftEnabled,
                ) {
                    detectTapGestures(
                        onPress = { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx, dy)
                            val outerR = minOf(cx, cy)
                            val innerR = outerR * INNER_RADIUS_RATIO

                            if (dist in innerR..outerR) {
                                val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
                                val dir =
                                    when {
                                        deg in -135.0..-45.0 -> DpadDirection.UP
                                        deg in -45.0..45.0 -> DpadDirection.RIGHT
                                        deg in 45.0..135.0 -> DpadDirection.DOWN
                                        else -> DpadDirection.LEFT
                                    }
                                val dirEnabled =
                                    when (dir) {
                                        DpadDirection.UP -> upEnabled
                                        DpadDirection.RIGHT -> rightEnabled
                                        DpadDirection.DOWN -> downEnabled
                                        DpadDirection.LEFT -> leftEnabled
                                    }
                                if (dirEnabled) {
                                    pressedDirection = dir
                                    val released = tryAwaitRelease()
                                    pressedDirection = null
                                    if (released) {
                                        haptic.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                        onSendCommand(dir.command)
                                    }
                                }
                            }
                        },
                    )
                },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = minOf(size.width, size.height) / 2f
            val innerR = outerR * INNER_RADIUS_RATIO
            val halfGapPx = outerR * HALF_GAP_RATIO
            val outerCornerPx = outerR * OUTER_CORNER_RATIO
            val innerCornerPx = outerR * INNER_CORNER_RATIO
            val strokePx = 1.dp.toPx()

            for (dir in DpadDirection.entries) {
                val wedgePath =
                    buildAnnularSectorPath(
                        center = center,
                        outerRadius = outerR,
                        innerRadius = innerR,
                        halfGapPx = halfGapPx,
                        outerCornerRadius = outerCornerPx,
                        innerCornerRadius = innerCornerPx,
                        rotationDeg = dir.rotationDeg,
                    )
                val fillColor = wedgeColors[dir] ?: idleWedgeColor
                val scaleFactor = wedgeScales[dir] ?: 1f

                scale(scale = scaleFactor, pivot = center) {
                    drawPath(path = wedgePath, color = fillColor)
                    drawPath(
                        path = wedgePath,
                        color = borderColor,
                        style = Stroke(width = strokePx),
                    )
                }
            }
        }

        // Accessibility / TalkBack semantic targets matching each directional wedge
        DpadSemanticTarget(
            description = upDescription,
            enabled = upEnabled,
            onClick = { onSendCommand(FindroidRemoteCommand.MOVE_UP) },
            modifier = Modifier.align(Alignment.TopCenter).size(semanticHitSize),
        )
        DpadSemanticTarget(
            description = downDescription,
            enabled = downEnabled,
            onClick = { onSendCommand(FindroidRemoteCommand.MOVE_DOWN) },
            modifier = Modifier.align(Alignment.BottomCenter).size(semanticHitSize),
        )
        DpadSemanticTarget(
            description = leftDescription,
            enabled = leftEnabled,
            onClick = { onSendCommand(FindroidRemoteCommand.MOVE_LEFT) },
            modifier = Modifier.align(Alignment.CenterStart).size(semanticHitSize),
        )
        DpadSemanticTarget(
            description = rightDescription,
            enabled = rightEnabled,
            onClick = { onSendCommand(FindroidRemoteCommand.MOVE_RIGHT) },
            modifier = Modifier.align(Alignment.CenterEnd).size(semanticHitSize),
        )

        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSendCommand(FindroidRemoteCommand.SELECT)
            },
            enabled = isCommandEnabled(FindroidRemoteCommand.SELECT),
            interactionSource = centerInteractionSource,
            shape = CircleShape,
            color = accentColor,
            contentColor = onAccentColor,
            shadowElevation = 4.dp,
            modifier =
                Modifier.align(Alignment.Center)
                    .size(centerSize)
                    .graphicsLayer {
                        scaleX = centerScale
                        scaleY = centerScale
                    }
                    .semantics {
                        contentDescription = okDescription
                        role = Role.Button
                    },
        ) {}
    }
}

@Composable
private fun DpadSemanticTarget(
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier.semantics {
                contentDescription = description
                role = Role.Button
                if (enabled) {
                    onClick {
                        onClick()
                        true
                    }
                }
            },
    )
}

/**
 * Builds a single rounded annular-sector ("donut-slice") wedge pointing along [rotationDeg] (`0f` =
 * +X right) with C1-tangent outer and inner corner fillets and uniform slit/moat spacing.
 */
private fun buildAnnularSectorPath(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    halfGapPx: Float,
    outerCornerRadius: Float,
    innerCornerRadius: Float,
    rotationDeg: Float,
): Path {
    val ringThickness = (outerRadius - innerRadius).coerceAtLeast(4f)
    val ro = outerCornerRadius.coerceIn(1f, ringThickness * 0.42f)
    val ri = innerCornerRadius.coerceIn(1f, ringThickness * 0.42f)

    val thetaCoRad =
        PI / 4.0 - asin(((halfGapPx + ro) / (outerRadius - ro)).coerceIn(0f, 0.7f).toDouble())
    val thetaCiRad =
        PI / 4.0 - asin(((halfGapPx + ri) / (innerRadius + ri)).coerceIn(0f, 0.7f).toDouble())
    val thetaCo = Math.toDegrees(thetaCoRad).toFloat()
    val thetaCi = Math.toDegrees(thetaCiRad).toFloat()

    val outerRect = Rect(-outerRadius, -outerRadius, outerRadius, outerRadius)
    val innerRect = Rect(-innerRadius, -innerRadius, innerRadius, innerRadius)

    val outerCenterDist = outerRadius - ro
    val outerBottomCx = (outerCenterDist * cos(thetaCoRad)).toFloat()
    val outerBottomCy = (outerCenterDist * sin(thetaCoRad)).toFloat()

    val innerCenterDist = innerRadius + ri
    val innerBottomCx = (innerCenterDist * cos(thetaCiRad)).toFloat()
    val innerBottomCy = (innerCenterDist * sin(thetaCiRad)).toFloat()

    val path =
        Path().apply {
            arcTo(
                rect = outerRect,
                startAngleDegrees = -thetaCo,
                sweepAngleDegrees = 2f * thetaCo,
                forceMoveTo = true,
            )
            arcTo(
                rect =
                    Rect(
                        outerBottomCx - ro,
                        outerBottomCy - ro,
                        outerBottomCx + ro,
                        outerBottomCy + ro,
                    ),
                startAngleDegrees = thetaCo,
                sweepAngleDegrees = 135f - thetaCo,
                forceMoveTo = false,
            )
            arcTo(
                rect =
                    Rect(
                        innerBottomCx - ri,
                        innerBottomCy - ri,
                        innerBottomCx + ri,
                        innerBottomCy + ri,
                    ),
                startAngleDegrees = 135f,
                sweepAngleDegrees = 45f + thetaCi,
                forceMoveTo = false,
            )
            arcTo(
                rect = innerRect,
                startAngleDegrees = thetaCi,
                sweepAngleDegrees = -2f * thetaCi,
                forceMoveTo = false,
            )
            arcTo(
                rect =
                    Rect(
                        innerBottomCx - ri,
                        -innerBottomCy - ri,
                        innerBottomCx + ri,
                        -innerBottomCy + ri,
                    ),
                startAngleDegrees = 180f - thetaCi,
                sweepAngleDegrees = 45f + thetaCi,
                forceMoveTo = false,
            )
            arcTo(
                rect =
                    Rect(
                        outerBottomCx - ro,
                        -outerBottomCy - ro,
                        outerBottomCx + ro,
                        -outerBottomCy + ro,
                    ),
                startAngleDegrees = 225f,
                sweepAngleDegrees = 135f - thetaCo,
                forceMoveTo = false,
            )
            close()
        }

    val matrix =
        Matrix().apply {
            postRotate(rotationDeg)
            postTranslate(center.x, center.y)
        }
    path.asAndroidPath().transform(matrix)
    return path
}

@Composable
internal fun RemoteNavigationBar(
    supportedCommands: Set<FindroidRemoteCommand>,
    supportsRemoteNavigation: Boolean,
    onSendCommand: (FindroidRemoteCommand) -> Unit,
    themeColors: MiniPlayerThemeColors?,
    modifier: Modifier = Modifier,
) {
    val containerColor =
        themeColors?.colorScheme?.secondaryContainer ?: MaterialTheme.colorScheme.secondaryContainer
    val contentColor =
        themeColors?.colorScheme?.onSecondaryContainer
            ?: MaterialTheme.colorScheme.onSecondaryContainer

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        ConnectedRemoteActionButton(
            iconRes = CoreR.drawable.ic_settings,
            contentDescriptionRes = CoreR.string.remote_settings,
            enabled = FindroidRemoteCommand.GO_TO_SETTINGS in supportedCommands,
            isLeading = true,
            isTrailing = false,
            containerColor = containerColor,
            contentColor = contentColor,
            onClick = { onSendCommand(FindroidRemoteCommand.GO_TO_SETTINGS) },
        )

        Spacer(modifier = Modifier.width(3.dp))

        ConnectedRemoteActionButton(
            iconRes = CoreR.drawable.ic_home,
            contentDescriptionRes = CoreR.string.remote_home,
            enabled = FindroidRemoteCommand.GO_HOME in supportedCommands,
            isLeading = false,
            isTrailing = false,
            containerColor = containerColor,
            contentColor = contentColor,
            onClick = { onSendCommand(FindroidRemoteCommand.GO_HOME) },
        )

        Spacer(modifier = Modifier.width(3.dp))

        ConnectedRemoteActionButton(
            iconRes = CoreR.drawable.ic_arrow_left,
            contentDescriptionRes = CoreR.string.remote_back,
            enabled = supportsRemoteNavigation || FindroidRemoteCommand.BACK in supportedCommands,
            isLeading = false,
            isTrailing = true,
            containerColor = containerColor,
            contentColor = contentColor,
            onClick = { onSendCommand(FindroidRemoteCommand.BACK) },
        )
    }
}

@Composable
private fun ConnectedRemoteActionButton(
    @DrawableRes iconRes: Int,
    @StringRes contentDescriptionRes: Int,
    enabled: Boolean,
    isLeading: Boolean,
    isTrailing: Boolean,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val innerCorner by
        animateDpAsState(
            targetValue = if (isPressed) 28.dp else 8.dp,
            animationSpec = tween(durationMillis = 180),
            label = "remoteActionCorner",
        )
    val startRadius = if (isLeading) 28.dp else innerCorner
    val endRadius = if (isTrailing) 28.dp else innerCorner

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        shape =
            RoundedCornerShape(
                topStart = startRadius,
                bottomStart = startRadius,
                topEnd = endRadius,
                bottomEnd = endRadius,
            ),
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.25f),
        contentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.38f),
        modifier = Modifier.width(80.dp).height(56.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = stringResource(contentDescriptionRes),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

private fun mockTvRemoteUiState(): CastPlayerViewModel.UiState =
    CastPlayerViewModel.UiState(
        connectedDevice =
            Device(
                id = "jf:tv1",
                name = "Living Room Shield TV",
                source = DeviceSource.JELLYFIN_SESSION,
                subtitle = "Findroid TV",
                clientName = "Findroid TV",
                supportedCommands =
                    setOf(
                        FindroidRemoteCommand.MOVE_UP,
                        FindroidRemoteCommand.MOVE_DOWN,
                        FindroidRemoteCommand.MOVE_LEFT,
                        FindroidRemoteCommand.MOVE_RIGHT,
                        FindroidRemoteCommand.SELECT,
                        FindroidRemoteCommand.BACK,
                        FindroidRemoteCommand.GO_HOME,
                        FindroidRemoteCommand.GO_TO_SETTINGS,
                        FindroidRemoteCommand.SET_VOLUME,
                    ),
            ),
        playerState =
            CastPlayerState(
                status = CastPlaybackStatus.PAUSED,
                volume = 0.65f,
            ),
    )

@Preview(
    name = "Remote - Phone Portrait Dark",
    showBackground = true,
    widthDp = 390,
    heightDp = 420,
)
@Composable
private fun CastRemoteControlViewPortraitDarkPreview() {
    FindroidTheme(darkTheme = true) {
        Surface {
            CastRemoteControlView(
                uiState = mockTvRemoteUiState(),
                onSendCommand = {},
            )
        }
    }
}

@Preview(
    name = "Remote - Phone Portrait Light",
    showBackground = true,
    widthDp = 390,
    heightDp = 420,
)
@Composable
private fun CastRemoteControlViewPortraitLightPreview() {
    FindroidTheme(darkTheme = false) {
        Surface {
            CastRemoteControlView(
                uiState = mockTvRemoteUiState(),
                onSendCommand = {},
            )
        }
    }
}

@Preview(name = "Remote - Tablet Side Sheet", showBackground = true, widthDp = 400, heightDp = 420)
@Composable
private fun CastRemoteControlViewTabletPreview() {
    FindroidTheme(darkTheme = true) {
        Surface {
            CastRemoteControlView(
                uiState = mockTvRemoteUiState(),
                onSendCommand = {},
            )
        }
    }
}

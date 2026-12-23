package dev.jdtech.jellyfin.utils

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Harmonized Material 3 color tokens derived from cover art for miniplayer and sidepanels. */
@Immutable
data class PlayerThemeColors(
    val colorScheme: ColorScheme,
    val containerColor: Color = colorScheme.surfaceContainer,
    val subtleContainerColor: Color = colorScheme.surfaceVariant,
    val progressColor: Color =
        if (colorScheme.surface.luminance() < 0.5f) {
            colorScheme.primary.copy(alpha = 0.40f)
        } else {
            colorScheme.primary.copy(alpha = 0.22f)
        },
    val playButtonContainerColor: Color = colorScheme.primary,
    val playButtonContentColor: Color = colorScheme.onPrimary,
    val secondaryButtonContainerColor: Color = colorScheme.surfaceVariant,
    val secondaryButtonContentColor: Color = colorScheme.onSurfaceVariant,
    val skipSegmentContainerColor: Color = colorScheme.secondaryContainer,
    val skipSegmentContentColor: Color = colorScheme.onSecondaryContainer,
    val accentColor: Color = colorScheme.primary,
    val onAccentColor: Color = colorScheme.onPrimary,
)

/**
 * Pure KMP Material 3 color scheme generator from an artwork base color, free of
 * `android.graphics`.
 */
fun generatePlayerColorScheme(
    baseColor: Color?,
    fallback: ColorScheme,
    isDarkTheme: Boolean = fallback.surface.luminance() < 0.5f,
): ColorScheme {
    if (baseColor == null) return fallback
    val (hue, sat, _) = rgbToHsv(baseColor.red, baseColor.green, baseColor.blue)
    if (sat < 0.05f) return fallback

    val isGreenHue = hue in 65f..165f
    return if (isDarkTheme) {
        val primarySat = if (isGreenHue) sat.coerceIn(0.35f, 0.58f) else sat.coerceIn(0.45f, 0.70f)
        val primaryVal = if (isGreenHue) 0.72f else 0.78f
        val primary = hsvToColor(hue, primarySat, primaryVal)
        val onPrimary = hsvToColor(hue, 0.70f, 0.08f)
        val primaryContainer = hsvToColor(hue, primarySat, 0.28f)
        val onPrimaryContainer = hsvToColor(hue, 0.20f, 0.92f)
        val secondarySat = (sat * 0.35f).coerceIn(0.18f, 0.35f)
        val secondary = hsvToColor(hue, secondarySat, 0.75f)
        val onSecondary = hsvToColor(hue, secondarySat, 0.10f)
        val secondaryContainer = hsvToColor(hue, (sat * 0.40f).coerceIn(0.20f, 0.38f), 0.28f)
        val onSecondaryContainer = hsvToColor(hue, 0.18f, 0.92f)
        val tertHue = (hue + 60f) % 360f
        val tertSat = (sat * 0.45f).coerceIn(0.22f, 0.45f)
        val tertiary = hsvToColor(tertHue, tertSat, 0.75f)
        val onTertiary = hsvToColor(tertHue, tertSat, 0.10f)
        val tertiaryContainer = hsvToColor(tertHue, tertSat, 0.28f)
        val onTertiaryContainer = hsvToColor(tertHue, 0.18f, 0.92f)
        val background = hsvToColor(hue, 0.08f, 0.08f)
        val onSurface = hsvToColor(hue, 0.05f, 0.94f)
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = fallback.error,
            onError = fallback.onError,
            errorContainer = fallback.errorContainer,
            onErrorContainer = fallback.onErrorContainer,
            background = background,
            onBackground = onSurface,
            surface = background,
            onSurface = onSurface,
            surfaceVariant = hsvToColor(hue, 0.18f, 0.27f),
            onSurfaceVariant = hsvToColor(hue, 0.12f, 0.82f),
            outline = hsvToColor(hue, 0.15f, 0.40f),
            outlineVariant = hsvToColor(hue, 0.12f, 0.25f),
            scrim = Color.Black,
            inverseSurface = onSurface,
            inverseOnSurface = background,
            inversePrimary = primaryContainer,
            surfaceDim = hsvToColor(hue, 0.08f, 0.09f),
            surfaceBright = hsvToColor(hue, 0.11f, 0.17f),
            surfaceContainerLowest = hsvToColor(hue, 0.07f, 0.05f),
            surfaceContainerLow = hsvToColor(hue, 0.08f, 0.09f),
            surfaceContainer = hsvToColor(hue, 0.10f, 0.13f),
            surfaceContainerHigh = hsvToColor(hue, 0.11f, 0.17f),
            surfaceContainerHighest = hsvToColor(hue, 0.12f, 0.21f),
        )
    } else {
        val primarySat = if (isGreenHue) sat.coerceIn(0.50f, 0.72f) else sat.coerceIn(0.55f, 0.80f)
        val primaryVal = if (isGreenHue) 0.38f else 0.44f
        val primary = hsvToColor(hue, primarySat, primaryVal)
        val primaryContainer = hsvToColor(hue, (primarySat * 0.35f).coerceIn(0.12f, 0.28f), 0.90f)
        val onPrimaryContainer = hsvToColor(hue, primarySat, 0.18f)
        val secondarySat = (sat * 0.40f).coerceIn(0.25f, 0.45f)
        val secondary = hsvToColor(hue, secondarySat, 0.42f)
        val secondaryContainer =
            hsvToColor(hue, (secondarySat * 0.35f).coerceIn(0.10f, 0.24f), 0.92f)
        val onSecondaryContainer = hsvToColor(hue, secondarySat, 0.18f)
        val tertHue = (hue + 60f) % 360f
        val tertSat = (sat * 0.45f).coerceIn(0.25f, 0.45f)
        val tertiary = hsvToColor(tertHue, tertSat, 0.42f)
        val tertiaryContainer = hsvToColor(tertHue, (tertSat * 0.35f).coerceIn(0.10f, 0.24f), 0.92f)
        val onTertiaryContainer = hsvToColor(tertHue, tertSat, 0.18f)
        val background = hsvToColor(hue, 0.03f, 0.98f)
        val onSurface = hsvToColor(hue, 0.08f, 0.10f)
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = Color.White,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            error = fallback.error,
            onError = fallback.onError,
            errorContainer = fallback.errorContainer,
            onErrorContainer = fallback.onErrorContainer,
            background = background,
            onBackground = onSurface,
            surface = background,
            onSurface = onSurface,
            surfaceVariant = hsvToColor(hue, 0.08f, 0.90f),
            onSurfaceVariant = hsvToColor(hue, 0.12f, 0.32f),
            outline = hsvToColor(hue, 0.15f, 0.55f),
            outlineVariant = hsvToColor(hue, 0.10f, 0.82f),
            scrim = Color.Black,
            inverseSurface = onSurface,
            inverseOnSurface = background,
            inversePrimary = primaryContainer,
            surfaceDim = hsvToColor(hue, 0.04f, 0.96f),
            surfaceBright = Color.White,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hsvToColor(hue, 0.04f, 0.96f),
            surfaceContainer = hsvToColor(hue, 0.05f, 0.94f),
            surfaceContainerHigh = hsvToColor(hue, 0.07f, 0.91f),
            surfaceContainerHighest = hsvToColor(hue, 0.09f, 0.88f),
        )
    }
}

@Composable
fun rememberPlayerThemeColors(
    blurHash: String?,
    isDarkTheme: Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
): PlayerThemeColors {
    val currentColorScheme = MaterialTheme.colorScheme
    return remember(blurHash, currentColorScheme, isDarkTheme) {
        val baseColor = blurHash.decodeBlurHashColor()
        val scheme =
            generatePlayerColorScheme(
                baseColor = baseColor,
                fallback = currentColorScheme,
                isDarkTheme = isDarkTheme,
            )
        PlayerThemeColors(colorScheme = scheme)
    }
}

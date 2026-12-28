package dev.jdtech.jellyfin.core.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf

val sharedLightScheme: ColorScheme =
    lightColorScheme(
        primary = ColorLight.primaryLight,
        onPrimary = ColorLight.onPrimaryLight,
        primaryContainer = ColorLight.primaryContainerLight,
        onPrimaryContainer = ColorLight.onPrimaryContainerLight,
        secondary = ColorLight.secondaryLight,
        onSecondary = ColorLight.onSecondaryLight,
        secondaryContainer = ColorLight.secondaryContainerLight,
        onSecondaryContainer = ColorLight.onSecondaryContainerLight,
        tertiary = ColorLight.tertiaryLight,
        onTertiary = ColorLight.onTertiaryLight,
        tertiaryContainer = ColorLight.tertiaryContainerLight,
        onTertiaryContainer = ColorLight.onTertiaryContainerLight,
        error = ColorLight.errorLight,
        onError = ColorLight.onErrorLight,
        errorContainer = ColorLight.errorContainerLight,
        onErrorContainer = ColorLight.onErrorContainerLight,
        background = ColorLight.backgroundLight,
        onBackground = ColorLight.onBackgroundLight,
        surface = ColorLight.surfaceLight,
        onSurface = ColorLight.onSurfaceLight,
        surfaceVariant = ColorLight.surfaceVariantLight,
        onSurfaceVariant = ColorLight.onSurfaceVariantLight,
        outline = ColorLight.outlineLight,
        outlineVariant = ColorLight.outlineVariantLight,
        scrim = ColorLight.scrimLight,
        inverseSurface = ColorLight.inverseSurfaceLight,
        inverseOnSurface = ColorLight.inverseOnSurfaceLight,
        inversePrimary = ColorLight.inversePrimaryLight,
        surfaceDim = ColorLight.surfaceDimLight,
        surfaceBright = ColorLight.surfaceBrightLight,
        surfaceContainerLowest = ColorLight.surfaceContainerLowestLight,
        surfaceContainerLow = ColorLight.surfaceContainerLowLight,
        surfaceContainer = ColorLight.surfaceContainerLight,
        surfaceContainerHigh = ColorLight.surfaceContainerHighLight,
        surfaceContainerHighest = ColorLight.surfaceContainerHighestLight,
    )

val sharedDarkScheme: ColorScheme =
    darkColorScheme(
        primary = ColorDark.primaryDark,
        onPrimary = ColorDark.onPrimaryDark,
        primaryContainer = ColorDark.primaryContainerDark,
        onPrimaryContainer = ColorDark.onPrimaryContainerDark,
        secondary = ColorDark.secondaryDark,
        onSecondary = ColorDark.onSecondaryDark,
        secondaryContainer = ColorDark.secondaryContainerDark,
        onSecondaryContainer = ColorDark.onSecondaryContainerDark,
        tertiary = ColorDark.tertiaryDark,
        onTertiary = ColorDark.onTertiaryDark,
        tertiaryContainer = ColorDark.tertiaryContainerDark,
        onTertiaryContainer = ColorDark.onTertiaryContainerDark,
        error = ColorDark.errorDark,
        onError = ColorDark.onErrorDark,
        errorContainer = ColorDark.errorContainerDark,
        onErrorContainer = ColorDark.onErrorContainerDark,
        background = ColorDark.backgroundDark,
        onBackground = ColorDark.onBackgroundDark,
        surface = ColorDark.surfaceDark,
        onSurface = ColorDark.onSurfaceDark,
        surfaceVariant = ColorDark.surfaceVariantDark,
        onSurfaceVariant = ColorDark.onSurfaceVariantDark,
        outline = ColorDark.outlineDark,
        outlineVariant = ColorDark.outlineVariantDark,
        scrim = ColorDark.scrimDark,
        inverseSurface = ColorDark.inverseSurfaceDark,
        inverseOnSurface = ColorDark.inverseOnSurfaceDark,
        inversePrimary = ColorDark.inversePrimaryDark,
        surfaceDim = ColorDark.surfaceDimDark,
        surfaceBright = ColorDark.surfaceBrightDark,
        surfaceContainerLowest = ColorDark.surfaceContainerLowestDark,
        surfaceContainerLow = ColorDark.surfaceContainerLowDark,
        surfaceContainer = ColorDark.surfaceContainerDark,
        surfaceContainerHigh = ColorDark.surfaceContainerHighDark,
        surfaceContainerHighest = ColorDark.surfaceContainerHighestDark,
    )

val sharedShapes = Shapes(extraSmall = CentralShapes.ItemCard, small = CentralShapes.ItemCard)

val MaterialTheme.sharedSpacings: Spacings
    get() = Spacings

val LocalSharedSpacings = compositionLocalOf { Spacings }

val LocalSharedDynamicColors = compositionLocalOf { true }

/** Returns a platform dynamic Material 3 [ColorScheme] when available (Android 12+), else null. */
@Composable expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?

/** Shared Material 3 theme entry point for Compose Multiplatform screens (Android & Desktop). */
@Composable
fun SharedFindroidTheme(
    darkTheme: Boolean? = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val isDark = darkTheme ?: isSystemInDarkTheme()
    val colorScheme =
        when {
            dynamicColor ->
                platformDynamicColorScheme(isDark)
                    ?: if (isDark) sharedDarkScheme else sharedLightScheme
            isDark -> sharedDarkScheme
            else -> sharedLightScheme
        }

    MaterialTheme(colorScheme = colorScheme, shapes = sharedShapes) {
        CompositionLocalProvider(
            LocalContentColor provides contentColorFor(MaterialTheme.colorScheme.background),
            LocalSharedSpacings provides Spacings,
            LocalSharedDynamicColors provides dynamicColor,
        ) {
            content()
        }
    }
}

package dev.jdtech.jellyfin.utils

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.Dp

/**
 * Decodes a BlurHash string into a [BitmapPainter] placeholder using the platform-native backend
 * (Vanniktech BlurHash on Android, pure-Kotlin + Skia LRU cache on Desktop).
 */
expect fun String?.toBlurHashPainter(
    width: Int = 64,
    height: Int = 36,
    punch: Float = 1.25f,
): BitmapPainter?

/**
 * Resolves a Jellyfin image URL or relative local path into a sized Coil image model appropriate
 * for the current platform (`Uri` on Android, `String` URL/URI on Desktop).
 */
@Composable
expect fun String?.toOptimizedImageModel(
    widthDp: Dp? = null,
    heightDp: Dp? = null,
    quality: Int = 80,
    isLogo: Boolean = false,
): Any?

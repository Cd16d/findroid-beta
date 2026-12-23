package dev.jdtech.jellyfin.core.presentation.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.jdtech.jellyfin.cache.UserAvatarBitmapCache
import dev.jdtech.jellyfin.core.R as CoreR
import java.io.File

/** Harmonized Material 3 palette for user avatars based on name hash. */
private val AvatarPalette =
    listOf(
        Color(0xFFD32F2F), // Red
        Color(0xFFC2185B), // Pink
        Color(0xFF7B1FA2), // Purple
        Color(0xFF512DA8), // Deep Purple
        Color(0xFF303F9F), // Indigo
        Color(0xFF1976D2), // Blue
        Color(0xFF0288D1), // Light Blue
        Color(0xFF0097A7), // Cyan
        Color(0xFF00796B), // Teal
        Color(0xFF388E3C), // Green
        Color(0xFF689F38), // Light Green
        Color(0xFFE64A19), // Deep Orange
        Color(0xFF5D4037), // Brown
        Color(0xFF455A64), // Blue Grey
    )

/** Computes a deterministic background color for an avatar based on the user's name. */
fun getAvatarColor(name: String): Color {
    val cleanName = name.trim().lowercase()
    if (cleanName.isEmpty()) return Color(0xFF757575)
    val index = (cleanName.hashCode() and Int.MAX_VALUE) % AvatarPalette.size
    return AvatarPalette[index]
}

/**
 * Unified user avatar component displaying either a profile picture or a fallback badge with the
 * capitalized initial letter of the user's name on a deterministic Material 3 color background. If
 * the user name is empty, it falls back to the standard user vector icon.
 */
@Composable
fun UserAvatar(
    name: String,
    modifier: Modifier = Modifier,
    imageUrl: Any? = null,
    size: Dp = 40.dp,
    shape: Shape = CircleShape,
    contentDescription: String? = null,
    isLocked: Boolean = false,
    lockBadgeBorderColor: Color = MaterialTheme.colorScheme.background,
    onClick: (() -> Unit)? = null,
) {
    val cleanName = name.trim()
    val initial = cleanName.firstOrNull()?.uppercaseChar()
    val hasValidImage =
        when (imageUrl) {
            null -> false
            is String -> imageUrl.isNotBlank()
            else -> true
        }

    val localFile =
        remember(imageUrl) {
            when (imageUrl) {
                is File -> imageUrl
                is String ->
                    if (
                        imageUrl.isNotBlank() &&
                            !imageUrl.startsWith("http://", ignoreCase = true) &&
                            !imageUrl.startsWith("https://", ignoreCase = true)
                    ) {
                        File(imageUrl)
                    } else {
                        null
                    }
                else -> null
            }
        }

    val cachedBitmap =
        remember(localFile) {
            if (localFile != null && localFile.exists() && localFile.length() > 0L) {
                UserAvatarBitmapCache.get(localFile.absolutePath)
                    ?: BitmapFactory.decodeFile(localFile.absolutePath)?.also {
                        UserAvatarBitmapCache.put(localFile.absolutePath, it)
                    }
            } else {
                null
            }
        }

    var isImageSuccess by remember(imageUrl) { mutableStateOf(cachedBitmap != null) }
    var isImageError by remember(imageUrl) { mutableStateOf(false) }

    val backgroundColor =
        if ((cachedBitmap != null || isImageSuccess) && !isImageError) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else if (initial != null) {
            getAvatarColor(cleanName)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }

    @Composable
    fun AvatarContent() {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            if (cachedBitmap != null) {
                Image(
                    bitmap = cachedBitmap.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                if (!isImageSuccess || isImageError) {
                    if (initial != null) {
                        Text(
                            text = initial.toString(),
                            style =
                                TextStyle(
                                    fontSize = (size.value * 0.44f).coerceAtLeast(10f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                ),
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_user),
                            contentDescription = contentDescription,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size((size * 0.5f).coerceAtLeast(12.dp)),
                        )
                    }
                }

                if (hasValidImage && !isImageError) {
                    val context = LocalContext.current
                    val model =
                        remember(imageUrl, localFile, context) {
                            if (localFile != null) {
                                ImageRequest.Builder(context)
                                    .data(localFile)
                                    .crossfade(false)
                                    .build()
                            } else {
                                imageUrl
                            }
                        }
                    AsyncImage(
                        model = model,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        onSuccess = { isImageSuccess = true },
                        onError = { isImageError = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    @Composable
    fun AvatarSurface(surfaceModifier: Modifier) {
        if (onClick != null) {
            Surface(
                onClick = onClick,
                modifier = surfaceModifier,
                shape = shape,
                color = backgroundColor,
            ) {
                AvatarContent()
            }
        } else {
            Surface(
                modifier = surfaceModifier,
                shape = shape,
                color = backgroundColor,
            ) {
                AvatarContent()
            }
        }
    }

    if (!isLocked) {
        AvatarSurface(modifier.size(size))
    } else {
        Box(modifier = modifier.size(size)) {
            AvatarSurface(Modifier.fillMaxSize())
            val badgeSize = (size * 0.30f).coerceIn(20.dp, 32.dp)
            Box(
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .size(badgeSize)
                        .background(lockBadgeBorderColor, CircleShape)
                        .padding(2.dp),
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxSize()
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                CircleShape,
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_lock),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size((badgeSize * 0.55f).coerceAtLeast(10.dp)),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun UserAvatarLetterPreview() {
    MaterialTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(name = "Alice", size = 24.dp)
            UserAvatar(name = "Bob", size = 32.dp)
            UserAvatar(name = "Charlie", size = 40.dp)
            UserAvatar(name = "David", size = 56.dp)
            UserAvatar(name = "Eve", size = 96.dp)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun UserAvatarFallbackIconPreview() {
    MaterialTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(name = "", size = 40.dp)
            UserAvatar(name = "   ", size = 40.dp)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun UserAvatarLockedPreview() {
    MaterialTheme {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(name = "Alice", size = 40.dp, isLocked = true)
            UserAvatar(name = "Bob", size = 64.dp, isLocked = true)
            UserAvatar(name = "Charlie", size = 100.dp, isLocked = true)
        }
    }
}

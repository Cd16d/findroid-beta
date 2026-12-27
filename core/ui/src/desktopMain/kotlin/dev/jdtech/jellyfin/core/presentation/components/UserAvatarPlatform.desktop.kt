package dev.jdtech.jellyfin.core.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.io.File
import java.net.URI
import java.util.LinkedHashMap
import org.jetbrains.skia.Image as SkiaImage

private const val MAX_AVATAR_CACHE_ENTRIES = 32
private val avatarCacheLock = Any()
private val avatarBitmapCache =
    object : LinkedHashMap<String, ImageBitmap>(MAX_AVATAR_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ImageBitmap>?,
        ): Boolean = size > MAX_AVATAR_CACHE_ENTRIES
    }

private fun resolveLocalAvatarFile(imageUrl: Any?): File? =
    when (imageUrl) {
        is File -> imageUrl
        is String ->
            when {
                imageUrl.isBlank() -> null
                imageUrl.startsWith("http://", ignoreCase = true) ||
                    imageUrl.startsWith("https://", ignoreCase = true) -> null
                imageUrl.startsWith("file://", ignoreCase = true) ->
                    runCatching { File(URI(imageUrl)) }.getOrNull()
                else -> File(imageUrl)
            }
        else -> null
    }

@Composable
actual fun rememberPlatformCachedAvatar(imageUrl: Any?): ImageBitmap? {
    val localFile = remember(imageUrl) { resolveLocalAvatarFile(imageUrl) }
    return remember(localFile?.absolutePath, localFile?.lastModified(), localFile?.length()) {
        if (localFile == null || !localFile.isFile || localFile.length() <= 0L) {
            return@remember null
        }
        val key = "${localFile.absolutePath}:${localFile.lastModified()}:${localFile.length()}"
        synchronized(avatarCacheLock) {
            avatarBitmapCache[key]?.let {
                return@remember it
            }
        }
        val decoded =
            runCatching {
                SkiaImage.makeFromEncoded(localFile.readBytes()).use { it.toComposeImageBitmap() }
            }
                .getOrNull() ?: return@remember null
        synchronized(avatarCacheLock) { avatarBitmapCache[key] = decoded }
        decoded
    }
}

@Composable
actual fun rememberAvatarImageModel(imageUrl: Any?): Any? {
    val localFile = remember(imageUrl) { resolveLocalAvatarFile(imageUrl) }
    return remember(imageUrl, localFile?.absolutePath) {
        if (localFile != null) {
            localFile.toURI().toString()
        } else {
            imageUrl
        }
    }
}

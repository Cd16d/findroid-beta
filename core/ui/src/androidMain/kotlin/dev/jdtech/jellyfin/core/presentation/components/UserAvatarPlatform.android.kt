package dev.jdtech.jellyfin.core.presentation.components

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.jdtech.jellyfin.cache.UserAvatarBitmapCache
import java.io.File

private fun resolveLocalAvatarFile(imageUrl: Any?): File? =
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

@Composable
actual fun rememberPlatformCachedAvatar(imageUrl: Any?): ImageBitmap? {
    val localFile = remember(imageUrl) { resolveLocalAvatarFile(imageUrl) }
    return remember(localFile) {
        if (localFile != null && localFile.exists() && localFile.length() > 0L) {
            (UserAvatarBitmapCache.get(localFile.absolutePath)
                    ?: BitmapFactory.decodeFile(localFile.absolutePath)?.also {
                        UserAvatarBitmapCache.put(localFile.absolutePath, it)
                    })
                ?.asImageBitmap()
        } else {
            null
        }
    }
}

@Composable
actual fun rememberAvatarImageModel(imageUrl: Any?): Any? {
    val context = LocalPlatformContext.current
    val localFile = remember(imageUrl) { resolveLocalAvatarFile(imageUrl) }
    return remember(imageUrl, localFile, context) {
        if (localFile != null) {
            ImageRequest.Builder(context).data(localFile).crossfade(false).build()
        } else {
            imageUrl
        }
    }
}

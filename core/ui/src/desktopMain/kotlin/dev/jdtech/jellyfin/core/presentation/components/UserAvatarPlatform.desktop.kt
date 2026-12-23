package dev.jdtech.jellyfin.core.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

@Composable actual fun rememberPlatformCachedAvatar(imageUrl: Any?): ImageBitmap? = null

@Composable actual fun rememberAvatarImageModel(imageUrl: Any?): Any? = imageUrl

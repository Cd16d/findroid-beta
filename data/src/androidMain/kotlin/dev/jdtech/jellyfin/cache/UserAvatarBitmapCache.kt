package dev.jdtech.jellyfin.cache

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import dev.jdtech.jellyfin.platform.AvatarBitmapCacheHook

/** Process-wide LRU cache of decoded user avatar bitmaps keyed by absolute local file path. */
object UserAvatarBitmapCache {
    private val cache = LruCache<String, Bitmap>(32)

    fun get(path: String): Bitmap? = cache.get(path)

    fun put(path: String, bitmap: Bitmap) {
        cache.put(path, bitmap)
    }

    fun evictPrefix(prefix: String) {
        cache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { cache.remove(it) }
    }
}

/** [AvatarBitmapCacheHook] keeping [UserAvatarBitmapCache] warm on Android. */
object AndroidAvatarBitmapCacheHook : AvatarBitmapCacheHook {
    override fun onFileReady(path: String) {
        if (UserAvatarBitmapCache.get(path) != null) return
        val bitmap = BitmapFactory.decodeFile(path)
        if (bitmap != null) {
            UserAvatarBitmapCache.put(path, bitmap)
        }
    }

    override fun evictPrefix(dirPath: String) {
        UserAvatarBitmapCache.evictPrefix(dirPath)
    }
}

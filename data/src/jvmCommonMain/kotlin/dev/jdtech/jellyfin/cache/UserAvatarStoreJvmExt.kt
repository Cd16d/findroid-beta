package dev.jdtech.jellyfin.cache

import java.io.File
import kotlin.uuid.Uuid

/** Returns the persisted avatar [File] if present and non-empty on disk, or null otherwise. */
fun UserAvatarStore.getLocalAvatarFile(userId: Uuid, primaryImageTag: String?): File? =
    getLocalAvatarPath(userId, primaryImageTag)?.let(::File)

/** JVM/Android convenience wrapper returning a [File] instead of a raw path string. */
suspend fun UserAvatarStore.ensureUserAvatar(
    userId: Uuid,
    baseUrl: String,
    serverTag: String?,
    accessToken: String? = null,
): File? = ensureUserAvatarPath(userId, baseUrl, serverTag, accessToken)?.let(::File)

package dev.jdtech.jellyfin.cache

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.platform.AvatarBitmapCacheHook
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.NoOpAvatarBitmapCacheHook
import dev.jdtech.jellyfin.platform.PlatformFileOps
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class UserSummaryPayload(
    @SerialName("Name") val name: String? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
)

/**
 * Manages offline-persisted, density-sized user avatars and Jellyfin `primaryImageTag` validation
 * across all saved accounts.
 */
class UserAvatarStore(
    private val paths: PlatformPaths,
    private val httpClient: HttpClient,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
    private val headerAvatarSizePx: Int = 168,
    private val bitmapCacheHook: AvatarBitmapCacheHook = NoOpAvatarBitmapCacheHook,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Exact pixel size corresponding to the header avatar scaled by display density. */
    fun getHeaderAvatarSizePx(): Int = headerAvatarSizePx.coerceAtLeast(112)

    /** Returns the persisted avatar file path if present and non-empty on disk, or null. */
    fun getLocalAvatarPath(userId: Uuid, primaryImageTag: String?): String? {
        val fileName = if (primaryImageTag != null) "primary_$primaryImageTag" else "primary"
        val path = "${userDir(userId)}/$fileName"
        return path.takeIf { PlatformFileOps.exists(it) && PlatformFileOps.fileSize(it) > 0L }
    }

    /**
     * Preloads decoded bitmaps (when supported by [bitmapCacheHook]) for all saved users of the
     * active server so frame 0 renders avatars instantaneously without placeholder flicker.
     */
    suspend fun preloadActiveServerAvatars() {
        withContext(Dispatchers.Default) {
            try {
                val serverId =
                    appPreferences.getValue(appPreferences.currentServer) ?: return@withContext
                val users = database.getUsers(serverId)
                for (user in users) {
                    val path = getLocalAvatarPath(user.id, user.primaryImageTag) ?: continue
                    bitmapCacheHook.onFileReady(path)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "Failed to preload user avatar bitmaps", e)
            }
        }
    }

    /**
     * Ensures the local avatar file for [userId] matches [serverTag]. Reuses the existing disk file
     * when the tag matches; otherwise downloads the exact-sized image, purges stale tag files, and
     * notifies [bitmapCacheHook].
     */
    suspend fun ensureUserAvatarPath(
        userId: Uuid,
        baseUrl: String,
        serverTag: String?,
        accessToken: String? = null,
    ): String? =
        withContext(Dispatchers.Default) {
            val dir = userDir(userId)
            if (serverTag.isNullOrBlank()) {
                deleteUserFiles(dir, keepFileName = null)
                return@withContext null
            }

            val fileName = "primary_$serverTag"
            val targetPath = "$dir/$fileName"
            if (PlatformFileOps.exists(targetPath) && PlatformFileOps.fileSize(targetPath) > 0L) {
                bitmapCacheHook.onFileReady(targetPath)
                return@withContext targetPath
            }

            val cleanBaseUrl = baseUrl.trim().trimEnd('/')
            if (cleanBaseUrl.isBlank()) {
                return@withContext null
            }

            val px = getHeaderAvatarSizePx()
            val imageUrl =
                "$cleanBaseUrl/Users/$userId/Images/Primary?tag=$serverTag&maxWidth=$px&maxHeight=$px&quality=90"

            try {
                PlatformFileOps.ensureDir(dir)
                val response =
                    httpClient.get(imageUrl) {
                        if (!accessToken.isNullOrBlank()) {
                            header("X-Emby-Token", accessToken)
                        }
                    }
                if (!response.status.isSuccess()) {
                    Logger.w(
                        TAG,
                        "Avatar download failed (${response.status.value}) for user $userId",
                    )
                    return@withContext null
                }
                val bytes = response.bodyAsBytes()
                if (bytes.isNotEmpty()) {
                    PlatformFileOps.writeBytesAtomic(targetPath, bytes)
                    deleteUserFiles(dir, keepFileName = fileName)
                    bitmapCacheHook.onFileReady(targetPath)
                    targetPath
                } else {
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "Failed to download user avatar for $userId", e)
                null
            }
        }

    /**
     * Checks `primaryImageTag` for every saved user on [serverId], updating Room and re-downloading
     * local avatar files only when a tag changed or the file is missing.
     */
    suspend fun syncAllUsersForServer(
        serverId: String,
        baseUrl: String,
        currentUserTagOverride: Pair<Uuid, String?>? = null,
    ) {
        withContext(Dispatchers.Default) {
            val cleanBaseUrl = baseUrl.trim().trimEnd('/')
            if (cleanBaseUrl.isBlank()) return@withContext

            val users = database.getUsers(serverId)
            for (user in users) {
                runCatching {
                    val overrideTag =
                        if (currentUserTagOverride?.first == user.id) {
                            currentUserTagOverride.second
                        } else {
                            null
                        }

                    var resolvedName = user.name
                    var resolvedTag = user.primaryImageTag
                    var hasFreshTag = false

                    if (currentUserTagOverride?.first == user.id) {
                        resolvedTag = overrideTag
                        hasFreshTag = true
                    } else if (!user.accessToken.isNullOrBlank()) {
                        val userUrl = "$cleanBaseUrl/Users/${user.id}"
                        val response =
                            httpClient.get(userUrl) { header("X-Emby-Token", user.accessToken) }
                        if (response.status.isSuccess()) {
                            val bodyStr = response.bodyAsText()
                            val payload = json.decodeFromString<UserSummaryPayload>(bodyStr)
                            resolvedName = payload.name ?: user.name
                            resolvedTag = payload.primaryImageTag
                            hasFreshTag = true
                        }
                    }

                    if (
                        hasFreshTag &&
                            (resolvedTag != user.primaryImageTag || resolvedName != user.name)
                    ) {
                        database.updateUserProfile(
                            userId = user.id,
                            name = resolvedName,
                            primaryImageTag = resolvedTag,
                        )
                    }

                    ensureUserAvatarPath(
                        userId = user.id,
                        baseUrl = cleanBaseUrl,
                        serverTag = resolvedTag,
                        accessToken = user.accessToken,
                    )
                }
                    .onFailure { e ->
                        if (e is CancellationException) throw e
                        Logger.w(TAG, "Failed to sync avatar for user ${user.id}", e)
                    }
            }
        }
    }

    private fun deleteUserFiles(dir: String, keepFileName: String?) {
        if (!PlatformFileOps.exists(dir)) return
        bitmapCacheHook.evictPrefix(dir)
        PlatformFileOps.listFileNames(dir)
            .filter { name ->
                name.startsWith("primary") && name != keepFileName && !name.endsWith(".tmp")
            }
            .forEach { name -> PlatformFileOps.delete("$dir/$name") }
        if (keepFileName != null) {
            val keptPath = "$dir/$keepFileName"
            if (PlatformFileOps.exists(keptPath) && PlatformFileOps.fileSize(keptPath) > 0L) {
                bitmapCacheHook.onFileReady(keptPath)
            }
        }
    }

    fun clearUserAvatar(userId: Uuid) {
        deleteUserFiles(userDir(userId), keepFileName = null)
    }

    private fun userDir(userId: Uuid): String = "${paths.filesDir}/images/users/$userId"

    private companion object {
        const val TAG = "UserAvatarStore"
    }
}

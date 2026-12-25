package dev.jdtech.jellyfin.account

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.cache.ensureUserAvatar
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import java.io.IOException
import java.util.Base64
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jellyfin.sdk.api.client.util.AuthorizationHeaderBuilder
import org.jellyfin.sdk.model.api.AuthenticateUserByName
import org.jellyfin.sdk.model.api.UpdateUserPassword
import org.jellyfin.sdk.model.serializer.toUUIDOrNull

class InvalidCurrentPasswordException : Exception()

@Serializable
private data class UserProfilePayload(
    @SerialName("Id") val id: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("PrimaryImageTag") val primaryImageTag: String? = null,
)

@Serializable
private data class AuthResultPayload(
    @SerialName("AccessToken") val accessToken: String? = null,
    @SerialName("User") val user: UserProfilePayload? = null,
)

/**
 * Performs per-user Jellyfin account operations (profile image upload/deletion, password updates,
 * and password verification) for any locally saved account using that account's server address and
 * access token without requiring a session switch.
 */
class UserAccountRepository(
    private val database: ServerDatabaseDao,
    private val jellyfinApi: JellyfinApi,
    private val okHttpClient: OkHttpClient,
    private val userAvatarStore: UserAvatarStore,
    private val appPreferences: AppPreferences,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private data class ResolvedUserConnection(
        val userName: String,
        val baseUrl: String,
        val accessToken: String?,
    )

    private suspend fun resolveConnection(userId: Uuid): ResolvedUserConnection? {
        val user = database.getUser(userId) ?: return null
        val activeServerId = appPreferences.getValue(appPreferences.currentServer)
        val rawUrl =
            if (user.serverId == activeServerId) {
                jellyfinApi.api.baseUrl.orEmpty().ifBlank {
                    database.getServerCurrentAddress(user.serverId)?.address.orEmpty()
                }
            } else {
                database.getServerCurrentAddress(user.serverId)?.address
                    ?: database.getServerAddressesOrdered(user.serverId).firstOrNull()?.address
                    ?: ""
            }
        val cleanBaseUrl = rawUrl.trim().trimEnd('/')
        if (cleanBaseUrl.isBlank()) return null
        return ResolvedUserConnection(
            userName = user.name,
            baseUrl = cleanBaseUrl,
            accessToken = user.accessToken,
        )
    }

    private fun buildAuthorizationHeader(
        accessToken: String?,
        deviceIdOverride: String? = null,
    ): String {
        val clientInfo = jellyfinApi.api.clientInfo
        val deviceInfo = jellyfinApi.api.deviceInfo
        return AuthorizationHeaderBuilder.buildHeader(
            clientName = clientInfo.name,
            clientVersion = clientInfo.version,
            deviceId = deviceIdOverride ?: deviceInfo.id,
            deviceName = deviceInfo.name,
            accessToken = accessToken,
        )
    }

    // Jellyfin JSON responses serialize Guid values as 32-character hex strings without hyphens,
    // which strict Uuid.parse rejects unless normalized via the SDK's toUUIDOrNull().
    private fun parseJellyfinUuid(raw: String?): Uuid? =
        raw?.trim()?.lowercase()?.toUUIDOrNull()?.toKotlinUuid()

    /**
     * Uploads a JPEG avatar for [userId]. Jellyfin's `POST /UserImage` expects a Base64-encoded
     * image string in the request body paired with an explicit image MIME type (`image/jpeg`).
     */
    suspend fun uploadUserAvatar(userId: Uuid, jpegBytes: ByteArray): Result<String?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn =
                    resolveConnection(userId)
                        ?: throw IOException("No server URL configured for user")
                val token =
                    conn.accessToken?.takeIf { it.isNotBlank() }
                        ?: throw IOException("Missing access token for user")

                val base64Body =
                    Base64.getEncoder().encodeToString(jpegBytes).toByteArray(Charsets.US_ASCII)
                val request =
                    Request.Builder()
                        .url("${conn.baseUrl}/UserImage?userId=$userId")
                        .post(base64Body.toRequestBody("image/jpeg".toMediaType()))
                        .header("Authorization", buildAuthorizationHeader(token))
                        .header("X-Emby-Token", token)
                        .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Avatar upload failed with HTTP ${response.code}")
                    }
                }

                val profile = fetchUserProfile(conn.baseUrl, userId, token)
                val newName = profile?.name ?: conn.userName
                val newTag = profile?.primaryImageTag
                database.updateUserProfile(
                    userId = userId,
                    name = newName,
                    primaryImageTag = newTag,
                )
                userAvatarStore.ensureUserAvatar(
                    userId = userId,
                    baseUrl = conn.baseUrl,
                    serverTag = newTag,
                    accessToken = token,
                )
                newTag
            }
        }

    suspend fun deleteUserAvatar(userId: Uuid): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn =
                    resolveConnection(userId)
                        ?: throw IOException("No server URL configured for user")
                val token =
                    conn.accessToken?.takeIf { it.isNotBlank() }
                        ?: throw IOException("Missing access token for user")

                val request =
                    Request.Builder()
                        .url("${conn.baseUrl}/UserImage?userId=$userId")
                        .delete()
                        .header("Authorization", buildAuthorizationHeader(token))
                        .header("X-Emby-Token", token)
                        .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Avatar deletion failed with HTTP ${response.code}")
                    }
                }

                database.updateUserProfile(
                    userId = userId,
                    name = conn.userName,
                    primaryImageTag = null,
                )
                userAvatarStore.ensureUserAvatar(
                    userId = userId,
                    baseUrl = conn.baseUrl,
                    serverTag = null,
                    accessToken = token,
                )
                Unit
            }
        }

    suspend fun updateUserPassword(
        userId: Uuid,
        currentPassword: String,
        newPassword: String,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn =
                    resolveConnection(userId)
                        ?: throw IOException("No server URL configured for user")
                val token =
                    conn.accessToken?.takeIf { it.isNotBlank() }
                        ?: throw IOException("Missing access token for user")

                val payload =
                    json.encodeToString(
                        UpdateUserPassword.serializer(),
                        UpdateUserPassword(
                            currentPw = currentPassword,
                            newPw = newPassword,
                            resetPassword = false,
                        ),
                    )
                val request =
                    Request.Builder()
                        .url("${conn.baseUrl}/Users/Password?userId=$userId")
                        .post(
                            payload.toRequestBody("application/json; charset=utf-8".toMediaType()),
                        )
                        .header("Authorization", buildAuthorizationHeader(token))
                        .header("X-Emby-Token", token)
                        .build()

                okHttpClient.newCall(request).execute().use { response ->
                    when {
                        response.isSuccessful -> Unit
                        response.code == 400 || response.code == 401 || response.code == 403 ->
                            throw InvalidCurrentPasswordException()
                        else ->
                            throw IOException("Password update failed with HTTP ${response.code}")
                    }
                }

                // Refresh the active device token so servers that revoke sessions on password
                // change do not leave the app holding a stale 401 token.
                refreshSessionAfterPasswordChange(conn, userId, newPassword)
            }
        }

    /**
     * Verifies [password] against Jellyfin's `POST /Users/AuthenticateByName` endpoint for
     * [userId]. Uses an ephemeral verification device ID and immediately logs out the temporary
     * session so the account's active device access token is never invalidated.
     */
    suspend fun verifyJellyfinPassword(userId: Uuid, password: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn =
                    resolveConnection(userId)
                        ?: throw IOException("No server URL configured for user")

                val verifyDeviceId = "${jellyfinApi.api.deviceInfo.id}-verify-${Uuid.random()}"
                val payload =
                    json.encodeToString(
                        AuthenticateUserByName.serializer(),
                        AuthenticateUserByName(username = conn.userName, pw = password),
                    )
                val request =
                    Request.Builder()
                        .url("${conn.baseUrl}/Users/AuthenticateByName")
                        .post(
                            payload.toRequestBody("application/json; charset=utf-8".toMediaType()),
                        )
                        .header(
                            "Authorization",
                            buildAuthorizationHeader(
                                accessToken = null,
                                deviceIdOverride = verifyDeviceId,
                            ),
                        )
                        .build()

                var ephemeralToken: String? = null
                val verified =
                    okHttpClient.newCall(request).execute().use { response ->
                        when {
                            response.isSuccessful -> {
                                val body = response.body.string()
                                val parsed = json.decodeFromString<AuthResultPayload>(body)
                                val returnedId = parseJellyfinUuid(parsed.user?.id)
                                ephemeralToken = parsed.accessToken
                                returnedId == userId
                            }
                            response.code == 401 -> false
                            else ->
                                throw IOException(
                                    "Password verification failed with HTTP ${response.code}",
                                )
                        }
                    }

                val tokenToRevoke = ephemeralToken
                if (!tokenToRevoke.isNullOrBlank()) {
                    revokeEphemeralSession(
                        baseUrl = conn.baseUrl,
                        deviceId = verifyDeviceId,
                        accessToken = tokenToRevoke,
                    )
                }

                verified
            }
        }

    private suspend fun refreshSessionAfterPasswordChange(
        conn: ResolvedUserConnection,
        userId: Uuid,
        newPassword: String,
    ) {
        runCatching {
            val payload =
                json.encodeToString(
                    AuthenticateUserByName.serializer(),
                    AuthenticateUserByName(username = conn.userName, pw = newPassword),
                )
            val request =
                Request.Builder()
                    .url("${conn.baseUrl}/Users/AuthenticateByName")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("Authorization", buildAuthorizationHeader(accessToken = null))
                    .build()

            val freshToken =
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val parsed = json.decodeFromString<AuthResultPayload>(response.body.string())
                    if (parseJellyfinUuid(parsed.user?.id) != userId) return@use null
                    parsed.accessToken?.takeIf { it.isNotBlank() }
                }

            if (freshToken != null) {
                database.updateUserAccessToken(userId, freshToken)
                if (jellyfinApi.userId == userId) {
                    jellyfinApi.api.update(accessToken = freshToken)
                }
                Logger.i(TAG, "Refreshed session token after password change for user=$userId")
            }
        }
            .onFailure {
                Logger.w(
                    TAG,
                    "Failed to refresh session after password change for user=$userId",
                    it,
                )
            }
    }

    private fun revokeEphemeralSession(
        baseUrl: String,
        deviceId: String,
        accessToken: String,
    ) {
        runCatching {
            val logoutRequest =
                Request.Builder()
                    .url("$baseUrl/Sessions/Logout")
                    .post(ByteArray(0).toRequestBody(null))
                    .header(
                        "Authorization",
                        buildAuthorizationHeader(
                            accessToken = accessToken,
                            deviceIdOverride = deviceId,
                        ),
                    )
                    .header("X-Emby-Token", accessToken)
                    .build()
            okHttpClient.newCall(logoutRequest).execute().close()
        }
            .onFailure {
                Logger.d(
                    TAG,
                    "Failed to revoke ephemeral verification session: ${it.message ?: it::class.simpleName}",
                )
            }
    }

    private fun fetchUserProfile(
        baseUrl: String,
        userId: Uuid,
        token: String,
    ): UserProfilePayload? {
        val req =
            Request.Builder()
                .url("$baseUrl/Users/$userId")
                .header("Authorization", buildAuthorizationHeader(token))
                .header("X-Emby-Token", token)
                .build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return@use null
                json.decodeFromString<UserProfilePayload>(response.body.string())
            }
        }
            .onFailure {
                Logger.d(
                    TAG,
                    "Failed to fetch updated user profile for user=$userId: ${it.message ?: it::class.simpleName}",
                )
            }
            .getOrNull()
    }

    private companion object {
        const val TAG = "UserAccountRepository"
    }
}

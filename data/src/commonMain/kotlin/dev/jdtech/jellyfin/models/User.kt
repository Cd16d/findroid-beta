package dev.jdtech.jellyfin.models

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import kotlin.uuid.Uuid

@Entity(
    tableName = "users",
    foreignKeys =
        [
            ForeignKey(
                entity = Server::class,
                parentColumns = arrayOf("id"),
                childColumns = arrayOf("serverId"),
                onDelete = ForeignKey.CASCADE,
            ),
        ],
)
data class User(
    @PrimaryKey val id: Uuid,
    val name: String,
    @ColumnInfo(index = true) val serverId: String,
    val accessToken: String? = null,
    val primaryImageTag: String? = null,
    @ColumnInfo(defaultValue = "'NONE'") val lockType: String = AccountLockType.NONE.name,
    @ColumnInfo(defaultValue = "NULL") val lockHash: String? = null,
    @ColumnInfo(defaultValue = "NULL") val lockSalt: String? = null,
    @ColumnInfo(defaultValue = "0") val biometricEnabled: Boolean = false,
    @ColumnInfo(defaultValue = "'IMMEDIATE'")
    val lockTimeout: String = AccountLockTimeout.IMMEDIATE.name,
    @ColumnInfo(defaultValue = "0") val failedUnlockAttempts: Int = 0,
    @ColumnInfo(defaultValue = "0") val lockoutUntilEpochMs: Long = 0L,
) {
    val resolvedLockType: AccountLockType
        get() = AccountLockType.fromValue(lockType)

    val resolvedLockTimeout: AccountLockTimeout
        get() = AccountLockTimeout.fromValue(lockTimeout)

    val isLocked: Boolean
        get() =
            resolvedLockType != AccountLockType.NONE &&
                !lockHash.isNullOrBlank() &&
                !lockSalt.isNullOrBlank()
}

fun User.getProfileImageUrl(baseUrl: String, sizePx: Int = 112): String? {
    if (baseUrl.isBlank()) return null
    val cleanBaseUrl = baseUrl.trim().trimEnd('/')
    val px = sizePx.coerceAtLeast(112)
    return "$cleanBaseUrl/Users/$id/Images/Primary?maxWidth=$px&maxHeight=$px&quality=90" +
        (if (primaryImageTag != null) "&tag=$primaryImageTag" else "")
}

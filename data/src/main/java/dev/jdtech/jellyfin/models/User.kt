package dev.jdtech.jellyfin.models

import android.content.Context
import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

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
    @PrimaryKey val id: UUID,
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

fun User.getProfileImageModel(context: Context, baseUrl: String): Any? {
    val fileName = if (primaryImageTag != null) "primary_$primaryImageTag" else "primary"
    val localFile = File(context.filesDir, "images/users/$id/$fileName")
    return if (localFile.exists() && localFile.length() > 0L) {
        localFile
    } else if (baseUrl.isNotEmpty()) {
        val px = (56f * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(112)
        val cleanBaseUrl = baseUrl.trim().trimEnd('/')
        "$cleanBaseUrl/Users/$id/Images/Primary?maxWidth=$px&maxHeight=$px&quality=90" +
            (if (primaryImageTag != null) "&tag=$primaryImageTag" else "")
    } else null
}

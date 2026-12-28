package dev.jdtech.jellyfin.models

import androidx.room3.Entity
import kotlin.time.Clock
import kotlin.uuid.Uuid

@Entity(tableName = "user_downloads", primaryKeys = ["userId", "itemId"])
data class UserDownloadDto(
    val userId: Uuid,
    val itemId: Uuid,
    val downloadedAt: Long = Clock.System.now().toEpochMilliseconds(),
)

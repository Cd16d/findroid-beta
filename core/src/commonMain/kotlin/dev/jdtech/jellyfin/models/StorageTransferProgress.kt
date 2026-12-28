package dev.jdtech.jellyfin.models

import kotlin.uuid.Uuid

data class StorageTransferProgress(
    val itemId: Uuid,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val progress: Float = 0f,
)

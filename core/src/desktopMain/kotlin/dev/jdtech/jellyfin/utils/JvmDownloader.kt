package dev.jdtech.jellyfin.utils

import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.utils.download.DownloadStatus
import kotlin.uuid.Uuid

/**
 * Initial desktop JVM [Downloader] stub wired in Step 3.3. Full Ktor streaming download queue and
 * Room 3 persistence are completed in Phase 3 alongside `:player:desktop`.
 */
class JvmDownloader : Downloader {
    override suspend fun downloadItem(
        item: FindroidItem,
        sourceId: String?,
        storageIndex: Int,
        presetId: String?,
        downloadExternalAudio: Boolean,
        audioStreamIndex: Int?,
    ): Pair<Long, UiText?> = -1L to null

    override suspend fun cancelDownload(item: FindroidItem, downloadId: Long) = Unit

    override suspend fun pauseDownload(downloadId: Long) = Unit

    override suspend fun resumeDownload(downloadId: Long) = Unit

    override suspend fun deleteItem(item: FindroidItem, source: FindroidSource, userId: Uuid?) =
        Unit

    override suspend fun getProgress(downloadId: Long?): Downloader.Progress =
        Downloader.Progress(DownloadStatus.NONE, 0, 0L, 0L)

    override suspend fun getProgress(downloadIds: List<Long>): Map<Long, Downloader.Progress> =
        emptyMap()

    override suspend fun getActiveDownloads(): List<Pair<FindroidItem, Long>> = emptyList()

    override suspend fun finalizeDownload(downloadId: Long): Boolean = false

    override suspend fun moveItemStorage(
        item: FindroidItem,
        targetStorageIndex: Int,
        onProgress: ((bytesTransferred: Long, totalBytes: Long) -> Unit)?,
    ): Result<Unit> = Result.success(Unit)

    override fun downloadUserImage(userId: Uuid, imageTag: String?) = Unit
}

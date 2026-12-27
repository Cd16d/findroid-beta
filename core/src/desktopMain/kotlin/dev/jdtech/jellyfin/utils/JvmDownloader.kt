package dev.jdtech.jellyfin.utils

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.DownloadQualityPresets
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.models.UiTextKey
import dev.jdtech.jellyfin.models.UserDownloadDto
import dev.jdtech.jellyfin.models.toFindroidEpisodeDto
import dev.jdtech.jellyfin.models.toFindroidMovieDto
import dev.jdtech.jellyfin.models.toFindroidSeasonDto
import dev.jdtech.jellyfin.models.toFindroidSegmentsDto
import dev.jdtech.jellyfin.models.toFindroidShowDto
import dev.jdtech.jellyfin.models.toFindroidSourceDto
import dev.jdtech.jellyfin.models.toFindroidUserDataDto
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.download.DownloadStatus
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Pure JVM coroutine + Ktor streaming [Downloader] for desktop (Windows/Linux) with Room 3
 * persistence and local file storage under [PlatformPaths.downloadsDir]. Zero `WorkManager` deps.
 */
class JvmDownloader(
    private val database: ServerDatabaseDao,
    private val jellyfinRepository: JellyfinRepository,
    private val jellyfinApi: JellyfinApi,
    private val appPreferences: AppPreferences,
    private val paths: PlatformPaths,
    private val userAvatarStore: UserAvatarStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Downloader {
    private data class ActiveTask(
        val downloadId: Long,
        val item: FindroidItem,
        val sourceId: String,
        val url: String,
        val partFile: File,
        val finalFile: File,
        @Volatile var status: DownloadStatus = DownloadStatus.PENDING,
        @Volatile var bytesDownloaded: Long = 0L,
        @Volatile var totalBytes: Long = 0L,
        @Volatile var job: Job? = null,
    )

    private val idCounter = AtomicLong(System.currentTimeMillis())
    private val tasks = ConcurrentHashMap<Long, ActiveTask>()
    private val downloadSemaphore: Semaphore by lazy {
        val maxConcurrent = runCatching {
            appPreferences.getValue(appPreferences.maxConcurrentDownloads)
        }
            .getOrDefault(DEFAULT_MAX_CONCURRENT_DOWNLOADS)
            .coerceIn(1, 5)
        Semaphore(maxConcurrent)
    }

    internal fun resolveDownloadUrl(
        item: FindroidItem,
        source: FindroidSource,
        directStreamUrl: String,
        baseUrl: String,
        presetId: String,
        audioStreamIndex: Int? = null,
    ): String {
        if (!DownloadQualityPresets.isTranscodingPreset(presetId, appPreferences)) {
            return directStreamUrl
        }
        val preset = DownloadQualityPresets.getById(presetId, appPreferences)
        val videoStream =
            source.mediaStreams.firstOrNull { it.type == FindroidMediaStreamType.VIDEO }
        val originalHeight = videoStream?.height ?: 1080
        val originalBitrate =
            if (item.runtimeTicks > 0L && source.size > 0L) {
                (source.size * 8L) / (item.runtimeTicks / 10_000_000L).coerceAtLeast(1L)
            } else {
                0L
            }

        // Skip transcoding when the original source already fits within the preset bounds.
        if (originalBitrate in 1L..preset.maxBitrateBps && originalHeight <= preset.maxHeight) {
            Logger.i(
                TAG,
                "Original source bitrate ($originalBitrate bps) fits preset ${preset.id}; downloading direct stream",
            )
            return directStreamUrl
        }

        val cleanBase = baseUrl.trimEnd('/')
        val audioCodec = preset.audioCodec.ifBlank { "aac" }
        val audioChannels = preset.audioChannels.coerceIn(1, 8)
        val audioStreamParam =
            if (audioStreamIndex != null) "&audioStreamIndex=$audioStreamIndex" else ""

        return "$cleanBase/Videos/${item.id}/stream.mp4?static=false&mediaSourceId=${source.id}" +
            "&videoCodec=h264,hevc&audioCodec=$audioCodec&videoBitRate=${preset.maxBitrateBps}" +
            "&audioBitRate=${preset.audioBitrateBps}&maxWidth=${preset.maxWidth}" +
            "&maxHeight=${preset.maxHeight}&audioChannels=$audioChannels" +
            "&transcodingMaxAudioChannels=$audioChannels&audioSampleRate=${preset.audioSampleRate}" +
            "&allowVideoStreamCopy=true&allowAudioStreamCopy=true&breakOnNonKeyFrames=true$audioStreamParam"
    }

    internal fun estimateDownloadBytes(
        item: FindroidItem,
        source: FindroidSource,
        presetId: String,
        isTranscoding: Boolean,
    ): Long {
        if (!isTranscoding || item.runtimeTicks <= 0L) return source.size
        val preset = DownloadQualityPresets.getById(presetId, appPreferences)
        return ((preset.totalBitrateBps * (item.runtimeTicks / 10_000_000.0)) / 8.0)
            .toLong()
            .coerceAtLeast(0L)
    }

    override suspend fun downloadItem(
        item: FindroidItem,
        sourceId: String?,
        storageIndex: Int,
        presetId: String?,
        downloadExternalAudio: Boolean,
        audioStreamIndex: Int?,
    ): Pair<Long, UiText?> {
        return try {
            // Deduplicate active tasks for the same item so repeated clicks never spawn duplicates.
            tasks.values
                .firstOrNull {
                    it.item.id == item.id &&
                        (it.status == DownloadStatus.PENDING ||
                            it.status == DownloadStatus.RUNNING ||
                            it.status == DownloadStatus.PAUSED)
                }
                ?.let { existing ->
                    if (existing.status == DownloadStatus.PAUSED) {
                        resumeDownload(existing.downloadId)
                    }
                    return existing.downloadId to null
                }

            val sources = jellyfinRepository.getMediaSources(item.id, includePath = true)
            val source =
                if (sourceId != null) {
                    sources.firstOrNull { it.id == sourceId } ?: sources.firstOrNull()
                } else {
                    sources.firstOrNull()
                } ?: return -1L to UiText.StringKey(UiTextKey.UNKNOWN_ERROR)

            val directStreamUrl =
                jellyfinRepository.getStreamUrl(item.id, source.id).takeIf { it.isNotBlank() }
                    ?: return -1L to UiText.StringKey(UiTextKey.UNKNOWN_ERROR)

            val activePresetId =
                presetId
                    ?: runCatching {
                            appPreferences.getValue(appPreferences.defaultTranscodePresetId)
                        }
                        .getOrDefault("original")
            val baseUrl = jellyfinApi.api.baseUrl.orEmpty()
            val downloadUrl =
                resolveDownloadUrl(
                    item = item,
                    source = source,
                    directStreamUrl = directStreamUrl,
                    baseUrl = baseUrl,
                    presetId = activePresetId,
                    audioStreamIndex = audioStreamIndex,
                )
            val isTranscoding = downloadUrl != directStreamUrl
            val estimatedBytes =
                estimateDownloadBytes(
                    item = item,
                    source = source,
                    presetId = activePresetId,
                    isTranscoding = isTranscoding,
                )

            val downloadId = idCounter.incrementAndGet()
            val serverId = appPreferences.getValue(appPreferences.currentServer)
            val userId = jellyfinRepository.getUserId()

            val dir = File(paths.downloadsDir.toString()).apply { mkdirs() }
            val ext = if (isTranscoding) "mp4" else sanitizeExtension(source.path, source.name)
            val finalFile = File(dir, "${item.id}_${source.id}.$ext")
            val partFile = File(dir, "${item.id}_${source.id}.$ext.download")

            persistMetadata(
                item = item,
                source = source,
                serverId = serverId,
                userId = userId,
                downloadId = downloadId,
                path = partFile.absolutePath,
            )

            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val task =
                ActiveTask(
                    downloadId = downloadId,
                    item = item,
                    sourceId = source.id,
                    url = downloadUrl,
                    partFile = partFile,
                    finalFile = finalFile,
                    status = DownloadStatus.PENDING,
                    bytesDownloaded = existingBytes,
                    totalBytes = estimatedBytes,
                )
            tasks[downloadId] = task
            startStreaming(task)
            downloadId to null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(TAG, "Failed to start desktop download for ${item.name}", e)
            -1L to UiText.DynamicString(e.message ?: "Download failed")
        }
    }

    override suspend fun cancelDownload(item: FindroidItem, downloadId: Long) {
        val task = tasks.remove(downloadId)
        task?.job?.cancel()
        task?.partFile?.delete()
        val source = database.getSourceByDownloadId(downloadId)
        if (source != null) {
            if (source.path.isNotBlank()) {
                runCatching { File(source.path).delete() }
            }
            database.deleteMediaStreamsBySourceId(source.id)
            database.deleteSource(source.id)
        }
        val userId = runCatching { jellyfinRepository.getUserId() }.getOrNull()
        if (userId != null) {
            database.deleteUserDownload(userId, item.id)
        }
        if (database.countUserDownloads(item.id) == 0 && database.getSources(item.id).isEmpty()) {
            deleteItemRecordAndEmptyParents(item)
        }
    }

    override suspend fun pauseDownload(downloadId: Long) {
        val task = tasks[downloadId] ?: return
        task.status = DownloadStatus.PAUSED
        task.job?.cancel()
        task.job = null
    }

    override suspend fun resumeDownload(downloadId: Long) {
        val task = tasks[downloadId] ?: return
        if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.SUCCESSFUL) {
            return
        }
        task.status = DownloadStatus.PENDING
        startStreaming(task)
    }

    override suspend fun deleteItem(item: FindroidItem, source: FindroidSource, userId: Uuid?) {
        val targetUserId = userId ?: runCatching { jellyfinRepository.getUserId() }.getOrNull()
        if (item is FindroidShow) {
            deleteShowDownloads(item.id, targetUserId)
            return
        }
        cancelActiveTasksForItem(item.id)
        if (targetUserId != null) {
            database.deleteUserDownload(targetUserId, item.id)
        }
        val remainingRefs = database.countUserDownloads(item.id)
        if (remainingRefs > 0) return

        val dbSources = database.getSources(item.id)
        for (dto in dbSources) {
            dto.downloadId?.let { id ->
                tasks.remove(id)?.let { t ->
                    t.job?.cancel()
                    runCatching { t.partFile.delete() }
                }
            }
            if (dto.path.isNotBlank()) {
                runCatching { File(dto.path).delete() }
            }
            database.deleteMediaStreamsBySourceId(dto.id)
            database.deleteSource(dto.id)
        }
        if (source.path.isNotBlank()) {
            runCatching { File(source.path).delete() }
        }
        deleteItemRecordAndEmptyParents(item)
    }

    private suspend fun deleteShowDownloads(showId: Uuid, userId: Uuid?) {
        val activeForShow =
            tasks.values
                .filter { (it.item as? FindroidEpisode)?.seriesId == showId }
                .map { it.downloadId }
        activeForShow.forEach { id ->
            tasks.remove(id)?.let { t ->
                t.job?.cancel()
                runCatching { t.partFile.delete() }
            }
        }
        val episodes =
            if (userId != null) {
                database.getDownloadedEpisodesByShowAndUser(showId, userId)
            } else {
                database.getEpisodesByShowId(showId)
            }
        for (epDto in episodes) {
            cancelActiveTasksForItem(epDto.id)
            if (userId != null) {
                database.deleteUserDownload(userId, epDto.id)
            }
            if (database.countUserDownloads(epDto.id) > 0) continue
            val dbSources = database.getSources(epDto.id)
            for (src in dbSources) {
                if (src.path.isNotBlank()) {
                    runCatching { File(src.path).delete() }
                }
                database.deleteMediaStreamsBySourceId(src.id)
                database.deleteSource(src.id)
            }
            database.deleteEpisode(epDto.id)
            if (database.getEpisodesBySeasonId(epDto.seasonId).isEmpty()) {
                database.deleteSeason(epDto.seasonId)
            }
        }
        if (database.getEpisodesByShowId(showId).isEmpty()) {
            database.getSeasonsByShowId(showId).forEach { s -> database.deleteSeason(s.id) }
            database.deleteShow(showId)
        }
    }

    private fun cancelActiveTasksForItem(itemId: Uuid) {
        val matchingIds = tasks.values.filter { it.item.id == itemId }.map { it.downloadId }
        matchingIds.forEach { id ->
            tasks.remove(id)?.let { t ->
                t.job?.cancel()
                runCatching { t.partFile.delete() }
            }
        }
    }

    private suspend fun deleteItemRecordAndEmptyParents(item: FindroidItem) {
        when (item) {
            is FindroidMovie -> database.deleteMovie(item.id)
            is FindroidEpisode -> {
                database.deleteEpisode(item.id)
                if (database.getEpisodesBySeasonId(item.seasonId).isEmpty()) {
                    database.deleteSeason(item.seasonId)
                }
                if (database.getEpisodesByShowId(item.seriesId).isEmpty()) {
                    database.deleteShow(item.seriesId)
                }
            }
            else -> Unit
        }
    }

    override suspend fun getProgress(downloadId: Long?): Downloader.Progress {
        if (downloadId == null) {
            return Downloader.Progress(DownloadStatus.NONE, 0, 0L, 0L)
        }
        tasks[downloadId]?.let {
            return it.toProgress()
        }
        val source = database.getSourceByDownloadId(downloadId)
        if (source != null) {
            val file = File(source.path)
            if (!source.path.endsWith(".download") && file.exists()) {
                val len = file.length()
                return Downloader.Progress(DownloadStatus.SUCCESSFUL, 100, len, len)
            }
            if (file.exists()) {
                return Downloader.Progress(DownloadStatus.PAUSED, 0, file.length(), 0L)
            }
        }
        return Downloader.Progress(DownloadStatus.NONE, 0, 0L, 0L)
    }

    override suspend fun getProgress(downloadIds: List<Long>): Map<Long, Downloader.Progress> {
        val map = LinkedHashMap<Long, Downloader.Progress>(downloadIds.size)
        for (id in downloadIds) {
            map[id] = getProgress(id)
        }
        return map
    }

    override suspend fun getActiveDownloads(): List<Pair<FindroidItem, Long>> {
        return tasks.values
            .filter {
                it.status == DownloadStatus.PENDING ||
                    it.status == DownloadStatus.RUNNING ||
                    it.status == DownloadStatus.PAUSED
            }
            .map { it.item to it.downloadId }
    }

    override suspend fun finalizeDownload(downloadId: Long): Boolean {
        val task = tasks[downloadId] ?: return false
        if (!task.partFile.exists()) return false
        if (task.finalFile.exists()) task.finalFile.delete()
        val renamed = task.partFile.renameTo(task.finalFile)
        if (!renamed) return false
        val finalSize = task.finalFile.length()
        task.bytesDownloaded = finalSize
        task.totalBytes = finalSize
        database.setSourcePath(task.sourceId, task.finalFile.absolutePath)
        task.status = DownloadStatus.SUCCESSFUL
        tasks.remove(downloadId)
        return true
    }

    override suspend fun moveItemStorage(
        item: FindroidItem,
        targetStorageIndex: Int,
        onProgress: ((bytesTransferred: Long, totalBytes: Long) -> Unit)?,
    ): Result<Unit> = Result.success(Unit)

    override fun downloadUserImage(userId: Uuid, imageTag: String?) {
        val baseUrl = jellyfinApi.api.baseUrl?.takeIf { it.isNotBlank() } ?: return
        val token = jellyfinApi.api.accessToken
        scope.launch(ioDispatcher) {
            userAvatarStore.ensureUserAvatarPath(
                userId = userId,
                baseUrl = baseUrl,
                serverTag = imageTag,
                accessToken = token,
            )
        }
    }

    private fun startStreaming(task: ActiveTask) {
        task.job?.cancel()
        task.job =
            scope.launch(ioDispatcher) {
                try {
                    task.status = DownloadStatus.PENDING
                    downloadSemaphore.withPermit {
                        task.status = DownloadStatus.RUNNING
                        val resumeFrom = if (task.partFile.exists()) task.partFile.length() else 0L
                        task.bytesDownloaded = resumeFrom
                        val accessToken = jellyfinApi.api.accessToken?.takeIf { it.isNotBlank() }

                        jellyfinApi.httpClient
                            .prepareGet(task.url) {
                                if (accessToken != null) {
                                    header("X-Emby-Token", accessToken)
                                }
                                if (resumeFrom > 0L) {
                                    header("Range", "bytes=$resumeFrom-")
                                }
                            }
                            .execute { response ->
                                if (!response.status.isSuccess()) {
                                    task.status = DownloadStatus.FAILED
                                    Logger.w(
                                        TAG,
                                        "Download HTTP ${response.status.value} for ${task.item.name}",
                                    )
                                    return@execute
                                }
                                val isPartial = response.status.value == 206
                                val contentLen = response.contentLength() ?: -1L
                                if (contentLen > 0L) {
                                    task.totalBytes =
                                        if (isPartial) resumeFrom + contentLen else contentLen
                                }
                                val channel = response.bodyAsChannel()
                                val startOffset = if (isPartial) resumeFrom else 0L
                                if (!isPartial && resumeFrom > 0L) {
                                    task.bytesDownloaded = 0L
                                }
                                RandomAccessFile(task.partFile, "rw").use { raf ->
                                    if (!isPartial && resumeFrom > 0L) {
                                        raf.setLength(0L)
                                    }
                                    raf.seek(startOffset)
                                    val buffer = ByteArray(DEFAULT_BUFFER_BYTES)
                                    while (true) {
                                        val read = channel.readAvailable(buffer, 0, buffer.size)
                                        if (read < 0) break
                                        if (read == 0) continue
                                        raf.write(buffer, 0, read)
                                        task.bytesDownloaded += read
                                    }
                                }
                            }

                        if (task.status == DownloadStatus.RUNNING) {
                            val ok = finalizeDownload(task.downloadId)
                            if (!ok) {
                                task.status = DownloadStatus.FAILED
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    if (task.status != DownloadStatus.PAUSED) {
                        task.status = DownloadStatus.NONE
                    }
                    throw e
                } catch (e: Exception) {
                    task.status = DownloadStatus.FAILED
                    Logger.e(TAG, "Streaming download failed for ${task.item.name}", e)
                }
            }
    }

    private suspend fun persistMetadata(
        item: FindroidItem,
        source: FindroidSource,
        serverId: String?,
        userId: Uuid,
        downloadId: Long,
        path: String,
    ) {
        when (item) {
            is FindroidMovie -> database.insertMovie(item.toFindroidMovieDto(serverId = serverId))
            is FindroidEpisode -> {
                runCatching { jellyfinRepository.getShow(item.seriesId) }
                    .getOrNull()
                    ?.let { show ->
                        database.insertShow(show.toFindroidShowDto(serverId = serverId))
                    }
                runCatching { jellyfinRepository.getSeason(item.seasonId) }
                    .getOrNull()
                    ?.let { season -> database.insertSeason(season.toFindroidSeasonDto()) }
                database.insertEpisode(item.toFindroidEpisodeDto(serverId = serverId))
            }
            else -> Unit
        }
        database.insertSource(
            source.toFindroidSourceDto(itemId = item.id, path = path).copy(downloadId = downloadId),
        )
        database.insertUserData(item.toFindroidUserDataDto(userId = userId))
        database.insertUserDownload(
            UserDownloadDto(
                userId = userId,
                itemId = item.id,
                downloadedAt = Clock.System.now().toEpochMilliseconds(),
            ),
        )
        runCatching { jellyfinRepository.getSegments(item.id) }
            .getOrDefault(emptyList())
            .forEach { seg -> database.insertSegment(seg.toFindroidSegmentsDto(item.id)) }
        cacheOfflineImagesAsync(item)
    }

    private fun cacheOfflineImagesAsync(item: FindroidItem) {
        val baseUrl = jellyfinApi.api.baseUrl?.trimEnd('/')?.takeIf { it.isNotBlank() } ?: return
        val token = jellyfinApi.api.accessToken?.takeIf { it.isNotBlank() }
        val imagesRoot = File(paths.filesDir.toString(), "images")
        scope.launch(ioDispatcher) {
            when (item) {
                is FindroidMovie -> {
                    cacheSingleImage(imagesRoot, item.id, "Primary", "primary", baseUrl, token)
                    cacheSingleImage(imagesRoot, item.id, "Backdrop", "backdrop", baseUrl, token)
                }
                is FindroidEpisode -> {
                    cacheSingleImage(imagesRoot, item.id, "Primary", "primary", baseUrl, token)
                    cacheSingleImage(imagesRoot, item.id, "Primary", "backdrop", baseUrl, token)
                    cacheSingleImage(
                        imagesRoot,
                        item.seriesId,
                        "Primary",
                        "primary",
                        baseUrl,
                        token,
                    )
                    cacheSingleImage(
                        imagesRoot,
                        item.seriesId,
                        "Backdrop",
                        "backdrop",
                        baseUrl,
                        token,
                    )
                }
                else -> Unit
            }
        }
    }

    private suspend fun cacheSingleImage(
        imagesRoot: File,
        itemId: Uuid,
        remoteType: String,
        localName: String,
        baseUrl: String,
        token: String?,
    ) {
        val destDir = File(imagesRoot, itemId.toString())
        val destFile = File(destDir, localName)
        if (destFile.exists() && destFile.length() > 0L) return
        try {
            val url = "$baseUrl/Items/$itemId/Images/$remoteType?maxWidth=480&quality=85"
            val response =
                jellyfinApi.httpClient.get(url) {
                    if (token != null) header("X-Emby-Token", token)
                }
            if (!response.status.isSuccess()) return
            val bytes = response.bodyAsBytes()
            if (bytes.isEmpty()) return
            destDir.mkdirs()
            destFile.writeBytes(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort offline artwork cache; UI falls back to server URL or blurhash.
        }
    }

    private fun ActiveTask.toProgress(): Downloader.Progress {
        val total = totalBytes.coerceAtLeast(0L)
        val done = bytesDownloaded.coerceAtLeast(0L)
        val pct =
            when {
                status == DownloadStatus.SUCCESSFUL -> 100
                total > 0L -> ((done * 100L) / total).toInt().coerceIn(0, 100)
                status == DownloadStatus.RUNNING -> -1
                else -> 0
            }
        return Downloader.Progress(
            status = status,
            progress = pct,
            bytesDownloaded = done,
            totalBytes = total,
        )
    }

    private fun sanitizeExtension(path: String, fallbackName: String): String {
        val candidate =
            path
                .substringBefore('?')
                .substringAfterLast('.', missingDelimiterValue = "")
                .ifBlank { fallbackName.substringAfterLast('.', missingDelimiterValue = "") }
                .lowercase()
                .filter { it.isLetterOrDigit() }
        return if (candidate.length in 2..5) candidate else "mkv"
    }

    private companion object {
        const val TAG = "JvmDownloader"
        const val DEFAULT_BUFFER_BYTES = 64 * 1024
        const val DEFAULT_MAX_CONCURRENT_DOWNLOADS = 2
    }
}

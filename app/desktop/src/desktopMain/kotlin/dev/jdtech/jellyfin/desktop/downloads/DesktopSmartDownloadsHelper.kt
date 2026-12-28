package dev.jdtech.jellyfin.desktop.downloads

import dev.jdtech.jellyfin.desktop.components.computeDirectorySizeBytes
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.Downloader
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid

private const val SMART_DL_TAG = "DesktopSmartDownloads"
private const val BYTES_PER_GB = 1024L * 1024L * 1024L

/**
 * Selects up to [count] upcoming unwatched, playable, not-yet-downloaded episodes immediately
 * following [finishedEpisodeId] inside [seasonEpisodes].
 */
fun selectSmartDownloadCandidates(
    seasonEpisodes: List<FindroidEpisode>,
    finishedEpisodeId: Uuid,
    downloadedIds: Set<Uuid>,
    count: Int,
): List<FindroidEpisode> {
    if (count <= 0 || seasonEpisodes.isEmpty()) return emptyList()
    val sorted = seasonEpisodes.sortedBy { it.indexNumber }
    val finishedIdx = sorted.indexOfFirst { it.id == finishedEpisodeId }
    if (finishedIdx < 0 || finishedIdx >= sorted.lastIndex) return emptyList()
    return sorted
        .subList(finishedIdx + 1, sorted.size)
        .filter { ep -> !ep.played && !ep.missing && ep.canPlay && ep.id !in downloadedIds }
        .take(count)
}

/** Returns true if [usedBytes] is below [limitGb] (or when [limitGb] <= 0, meaning unlimited). */
fun isWithinSmartDownloadStorageLimit(usedBytes: Long, limitGb: Int): Boolean {
    if (limitGb <= 0) return true
    return usedBytes < limitGb.toLong() * BYTES_PER_GB
}

/** Applies auto-delete and smart-download policies when [episode] completes playback on desktop. */
suspend fun handleDesktopEpisodeCompleted(
    episode: FindroidEpisode,
    repository: JellyfinRepository,
    downloader: Downloader,
    appPreferences: AppPreferences,
    downloadsDir: File,
) {
    val autoDelete = appPreferences.getValue(appPreferences.autoDeleteWatched)
    val smartDownload = appPreferences.getValue(appPreferences.smartDownloadNextEpisode)
    if (!autoDelete && !smartDownload) return

    val currentDownloads = runCatching {
        repository.getDownloads()
    }
        .onFailure { Logger.w(SMART_DL_TAG, "Failed to query downloads on episode completion", it) }
        .getOrDefault(emptyList())

    if (autoDelete) {
        val localEp = currentDownloads.firstOrNull { it.id == episode.id } as? FindroidEpisode
        val localSource = localEp?.sources?.firstOrNull { it.type == FindroidSourceType.LOCAL }
        if (localEp != null && localSource != null) {
            try {
                downloader.deleteItem(localEp, localSource)
                Logger.i(
                    SMART_DL_TAG,
                    "Auto-deleted watched episode ${localEp.id} ('${localEp.name}')",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(SMART_DL_TAG, "Failed to auto-delete watched episode ${localEp.id}", e)
            }
        }
    }

    if (smartDownload) {
        val limitGb = appPreferences.getValue(appPreferences.smartDownloadStorageLimitGb)
        val usedBytes = computeDirectorySizeBytes(downloadsDir)
        if (!isWithinSmartDownloadStorageLimit(usedBytes, limitGb)) {
            Logger.i(
                SMART_DL_TAG,
                "Skipping smart download: usedBytes=$usedBytes exceeds limit=${limitGb}GB",
            )
            return
        }
        val count = appPreferences.getValue(appPreferences.smartDownloadNextEpisodesCount)
        val seasonEpisodes = runCatching {
            repository.getEpisodes(seriesId = episode.seriesId, seasonId = episode.seasonId)
        }
            .onFailure {
                Logger.w(
                    SMART_DL_TAG,
                    "Failed to fetch season episodes for smart download (series=${episode.seriesId})",
                    it,
                )
            }
            .getOrDefault(emptyList())
        val downloadedIds = currentDownloads.map { it.id }.toSet()
        val candidates =
            selectSmartDownloadCandidates(
                seasonEpisodes = seasonEpisodes,
                finishedEpisodeId = episode.id,
                downloadedIds = downloadedIds,
                count = count,
            )
        val presetId = appPreferences.getValue(appPreferences.defaultTranscodePresetId)
        for (candidate in candidates) {
            try {
                val (dlId, _) = downloader.downloadItem(candidate, presetId = presetId)
                if (dlId >= 0L) {
                    Logger.i(
                        SMART_DL_TAG,
                        "Smart-downloaded next episode ${candidate.id} ('${candidate.name}', preset=$presetId)",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(SMART_DL_TAG, "Smart download failed for episode ${candidate.id}", e)
            }
        }
    }
}

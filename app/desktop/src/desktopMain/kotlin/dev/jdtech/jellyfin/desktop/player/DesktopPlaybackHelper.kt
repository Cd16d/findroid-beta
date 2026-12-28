package dev.jdtech.jellyfin.desktop.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMediaStream
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.models.FindroidSources
import dev.jdtech.jellyfin.models.FindroidTrickplayInfo
import dev.jdtech.jellyfin.models.JvmDeviceProfile
import dev.jdtech.jellyfin.platform.LogSanitizer
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlayerChapterInfo
import dev.jdtech.jellyfin.player.core.controller.PlayerSegmentInfo
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.io.File
import java.util.Locale
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.DlnaProfileType
import org.jellyfin.sdk.model.api.EncodingContext
import org.jellyfin.sdk.model.api.MediaStreamProtocol
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.api.SubtitleProfile
import org.jellyfin.sdk.model.api.TranscodeSeekInfo
import org.jellyfin.sdk.model.api.TranscodingProfile
import org.jetbrains.skia.Image as SkiaImage

private const val PLAYBACK_HELPER_TAG = "DesktopPlaybackHelper"

/** Resolution tier with supported bitrate steps matching Android's `ResolutionTier`. */
data class DesktopResolutionTier(
    val name: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val bitratesBps: List<Int>,
    val defaultBitrateBps: Int,
)

/** Video quality tier selectable from the Desktop player Settings popup. */
data class DesktopVideoQualityOption(
    val key: String,
    val maxBitrateBps: Int?,
    val maxWidth: Int?,
    val maxHeight: Int?,
    val resolutionName: String? = null,
) {
    val isOriginal: Boolean
        get() = key.equals("original", ignoreCase = true)

    val isAuto: Boolean
        get() = key.equals("auto", ignoreCase = true)

    val isTranscode: Boolean
        get() = maxBitrateBps != null

    val isFixed: Boolean
        get() = !isOriginal && !isAuto && maxBitrateBps != null

    val displayLabel: String
        get() =
            when {
                isOriginal -> "Original"
                isAuto -> "Auto"
                resolutionName != null && maxBitrateBps != null ->
                    "$resolutionName • ${formatBitrate(maxBitrateBps)}"
                maxBitrateBps != null -> formatBitrate(maxBitrateBps)
                else -> key
            }

    companion object {
        val ORIGINAL = DesktopVideoQualityOption("original", null, null, null, null)
        val AUTO = DesktopVideoQualityOption("auto", null, null, null, null)
        val Q_1080P = DesktopVideoQualityOption("1080p", 10_000_000, 1920, 1080, "1080p")
        val Q_720P = DesktopVideoQualityOption("720p", 5_000_000, 1280, 720, "720p")
        val Q_480P = DesktopVideoQualityOption("480p", 2_000_000, 854, 480, "480p")
        val Q_360P = DesktopVideoQualityOption("360p", 1_000_000, 640, 360, "360p")

        val ALL_OPTIONS: List<DesktopVideoQualityOption> =
            listOf(ORIGINAL, AUTO, Q_1080P, Q_720P, Q_480P, Q_360P)

        val RESOLUTION_TIERS: List<DesktopResolutionTier> =
            listOf(
                DesktopResolutionTier(
                    name = "4K",
                    maxWidth = 3840,
                    maxHeight = 2160,
                    bitratesBps = listOf(40_000_000, 60_000_000, 80_000_000, 120_000_000),
                    defaultBitrateBps = 60_000_000,
                ),
                DesktopResolutionTier(
                    name = "1080p",
                    maxWidth = 1920,
                    maxHeight = 1080,
                    bitratesBps =
                        listOf(
                            4_000_000,
                            6_000_000,
                            8_000_000,
                            10_000_000,
                            15_000_000,
                            20_000_000,
                            40_000_000,
                        ),
                    defaultBitrateBps = 10_000_000,
                ),
                DesktopResolutionTier(
                    name = "720p",
                    maxWidth = 1280,
                    maxHeight = 720,
                    bitratesBps = listOf(1_500_000, 2_000_000, 3_000_000, 4_000_000, 6_000_000),
                    defaultBitrateBps = 3_000_000,
                ),
                DesktopResolutionTier(
                    name = "360p",
                    maxWidth = 640,
                    maxHeight = 360,
                    bitratesBps = listOf(420_000, 720_000, 1_000_000, 1_500_000),
                    defaultBitrateBps = 1_000_000,
                ),
                DesktopResolutionTier(
                    name = "240p",
                    maxWidth = 426,
                    maxHeight = 240,
                    bitratesBps = listOf(320_000, 420_000, 600_000),
                    defaultBitrateBps = 420_000,
                ),
            )

        fun formatBitrate(bitrateBps: Int): String {
            if (bitrateBps <= 0) return ""
            val mbps = bitrateBps / 1_000_000.0
            return if (mbps >= 1.0) {
                if (mbps % 1.0 == 0.0) "${mbps.toInt()} Mbps"
                else String.format(Locale.ROOT, "%.1f Mbps", mbps)
            } else {
                "${bitrateBps / 1000} kbps"
            }
        }

        fun createFixedOption(
            resolutionName: String,
            bitrateBps: Int,
        ): DesktopVideoQualityOption {
            val tier = RESOLUTION_TIERS.firstOrNull { it.name.equals(resolutionName, true) }
            val resolvedName = tier?.name ?: resolutionName
            return DesktopVideoQualityOption(
                key = "${resolvedName}_$bitrateBps",
                maxBitrateBps = bitrateBps,
                maxWidth = tier?.maxWidth,
                maxHeight = tier?.maxHeight,
                resolutionName = resolvedName,
            )
        }

        fun getAvailableResolutions(
            sourceWidth: Int?,
            sourceHeight: Int?,
            maxBitrateKbps: Int = 0,
        ): List<DesktopResolutionTier> {
            val width = sourceWidth?.takeIf { it > 0 } ?: 1920
            val height = sourceHeight?.takeIf { it > 0 } ?: 1080
            val bitrateCapBps = maxBitrateKbps.takeIf { it > 0 }?.let { it * 1000 }

            return RESOLUTION_TIERS.mapNotNull { tier ->
                val isAllowed =
                    when (tier.name) {
                        "4K" -> width > 1920 || height > 1080
                        "1080p" -> width > 1280 || height > 720
                        "720p" -> width > 854 || height > 480
                        "360p" -> width > 426 || height > 240
                        "240p" -> true
                        else -> width >= tier.maxWidth || height >= tier.maxHeight
                    }
                if (!isAllowed) return@mapNotNull null

                val filteredBitrates =
                    if (bitrateCapBps != null) {
                        tier.bitratesBps.filter { it <= bitrateCapBps }
                    } else {
                        tier.bitratesBps
                    }
                if (filteredBitrates.isEmpty()) return@mapNotNull null

                val adjustedDefault =
                    if (tier.defaultBitrateBps in filteredBitrates) {
                        tier.defaultBitrateBps
                    } else {
                        filteredBitrates.last()
                    }
                tier.copy(
                    bitratesBps = filteredBitrates,
                    defaultBitrateBps = adjustedDefault,
                )
            }
        }

        fun fromKey(key: String?): DesktopVideoQualityOption {
            val trimmed = key?.trim().orEmpty()
            if (trimmed.isEmpty()) return ORIGINAL
            ALL_OPTIONS.firstOrNull { it.key.equals(trimmed, ignoreCase = true) }
                ?.let {
                    return it
                }
            if (trimmed.contains("_")) {
                val parts = trimmed.split("_")
                val resName = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return ORIGINAL
                val bps = parts.getOrNull(1)?.toIntOrNull() ?: return ORIGINAL
                if (bps > 0) return createFixedOption(resName, bps)
            }
            val tier = RESOLUTION_TIERS.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
            if (tier != null) return createFixedOption(tier.name, tier.defaultBitrateBps)
            return ORIGINAL
        }

        fun availableOptions(
            sourceHeight: Int?,
            maxBitrateKbps: Int,
        ): List<DesktopVideoQualityOption> {
            val bitrateCapBps = maxBitrateKbps.takeIf { it > 0 }?.let { it * 1000 } ?: Int.MAX_VALUE
            val maxHeight = sourceHeight?.takeIf { it > 0 }
            val fixed = ALL_OPTIONS.filter { opt ->
                if (!opt.isTranscode) return@filter false
                val withinHeight = maxHeight == null || (opt.maxHeight ?: 0) <= maxHeight
                val withinBitrate = (opt.maxBitrateBps ?: 0) <= bitrateCapBps
                withinHeight && withinBitrate
            }
            return listOf(ORIGINAL, AUTO) + fixed
        }
    }
}

private val LANGUAGE_ALIASES: Map<String, Set<String>> =
    mapOf(
        "en" to setOf("en", "eng", "english"),
        "it" to setOf("it", "ita", "italian", "italiano"),
        "es" to setOf("es", "spa", "spanish", "espanol"),
        "fr" to setOf("fr", "fra", "fre", "french", "francais"),
        "de" to setOf("de", "deu", "ger", "german", "deutsch"),
        "pt" to setOf("pt", "por", "portuguese"),
        "ja" to setOf("ja", "jpn", "japanese"),
        "ko" to setOf("ko", "kor", "korean"),
        "zh" to setOf("zh", "zho", "chi", "chinese"),
    )

/**
 * Selects a Jellyfin stream index matching [preferredLanguage] (handling ISO 639-1 / 639-2
 * aliases). For audio tracks, falls back to the stream flagged as default when no language matches.
 */
fun selectPreferredStreamIndex(
    streams: List<FindroidMediaStream>,
    type: FindroidMediaStreamType,
    preferredLanguage: String?,
): Int? {
    val candidates = streams.filter { it.type == type }
    if (candidates.isEmpty()) return null

    val normalizedPref =
        preferredLanguage?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
    if (normalizedPref != null) {
        val aliasGroup =
            LANGUAGE_ALIASES.values.firstOrNull { normalizedPref in it } ?: setOf(normalizedPref)
        val match = candidates.firstOrNull { stream ->
            val lang = stream.language.trim().lowercase(Locale.ROOT)
            lang in aliasGroup || lang.startsWith(normalizedPref)
        }
        if (match?.index != null) return match.index
    }

    return if (type == FindroidMediaStreamType.AUDIO) {
        candidates.firstOrNull { it.isDefault == true }?.index
    } else {
        null
    }
}

/** Builds a Jellyfin HLS transcoding [JvmDeviceProfile] capped at [maxBitrateBps]. */
fun buildTranscodingDeviceProfile(
    maxBitrateBps: Int,
    maxWidth: Int? = null,
    maxHeight: Int? = null,
): JvmDeviceProfile {
    val profile =
        DeviceProfile(
            name = "Findroid Desktop",
            maxStreamingBitrate = maxBitrateBps,
            maxStaticBitrate = maxBitrateBps,
            directPlayProfiles = emptyList(),
            containerProfiles = emptyList(),
            codecProfiles = emptyList(),
            transcodingProfiles =
                listOf(
                    TranscodingProfile(
                        container = "ts",
                        type = DlnaProfileType.VIDEO,
                        videoCodec = "h264",
                        audioCodec = "aac,mp3,opus",
                        protocol = MediaStreamProtocol.HLS,
                        context = EncodingContext.STREAMING,
                        estimateContentLength = false,
                        enableMpegtsM2TsMode = false,
                        transcodeSeekInfo = TranscodeSeekInfo.AUTO,
                        copyTimestamps = false,
                        breakOnNonKeyFrames = false,
                        maxAudioChannels = "6",
                        minSegments = 1,
                        conditions = emptyList(),
                    ),
                ),
            subtitleProfiles =
                listOf(
                    SubtitleProfile("srt", SubtitleDeliveryMethod.EXTERNAL),
                    SubtitleProfile("ass", SubtitleDeliveryMethod.EXTERNAL),
                    SubtitleProfile("vtt", SubtitleDeliveryMethod.EXTERNAL),
                ),
        )
    return JvmDeviceProfile(profile)
}

/**
 * Resolves a browsable container ([FindroidShow] or [FindroidSeason]) into a concrete playable
 * episode so invoking Play from the Home carousel or detail screens never hits `PlaybackInfo` on a
 * series/season ID.
 */
suspend fun resolvePlayableItem(
    repository: JellyfinRepository,
    item: FindroidItem,
): FindroidItem? =
    when (item) {
        is FindroidShow -> {
            val nextUp = runCatching {
                repository.getNextUp(item.id)
            }
                .onFailure {
                    Logger.w(
                        PLAYBACK_HELPER_TAG,
                        "Failed to fetch nextUp for show=${item.id}",
                        it,
                    )
                }
                .getOrDefault(emptyList())
                .firstOrNull()
            if (nextUp != null) {
                nextUp
            } else {
                val seasons = runCatching {
                    repository.getSeasons(item.id)
                }
                    .onFailure {
                        Logger.w(
                            PLAYBACK_HELPER_TAG,
                            "Failed to fetch seasons for show=${item.id}",
                            it,
                        )
                    }
                    .getOrDefault(emptyList())
                val firstSeason =
                    seasons.firstOrNull { it.indexNumber > 0 } ?: seasons.firstOrNull()
                if (firstSeason == null) {
                    null
                } else {
                    val episodes = runCatching {
                        repository.getEpisodes(
                            seriesId = item.id,
                            seasonId = firstSeason.id,
                        )
                    }
                        .onFailure {
                            Logger.w(
                                PLAYBACK_HELPER_TAG,
                                "Failed to fetch episodes for show=${item.id}, season=${firstSeason.id}",
                                it,
                            )
                        }
                        .getOrDefault(emptyList())
                    episodes.firstOrNull { !it.missing } ?: episodes.firstOrNull()
                }
            }
        }
        is FindroidSeason -> {
            val episodes = runCatching {
                repository.getEpisodes(
                    seriesId = item.seriesId,
                    seasonId = item.id,
                )
            }
                .onFailure {
                    Logger.w(
                        PLAYBACK_HELPER_TAG,
                        "Failed to fetch episodes for season=${item.id}",
                        it,
                    )
                }
                .getOrDefault(emptyList())
            episodes.firstOrNull { !it.missing && !it.played }
                ?: episodes.firstOrNull { !it.missing }
                ?: episodes.firstOrNull()
        }
        else -> item
    }

/**
 * Formats player top-bar `(title, subtitle)` matching tablet UX: TV episodes show the series name
 * as title and `S01E01 · Episode Name` as subtitle; movies show their title with no subtitle.
 */
fun formatPlayerTitleAndSubtitle(item: FindroidItem): Pair<String, String?> =
    when (item) {
        is FindroidEpisode -> {
            val title = item.seriesName.ifBlank { item.name }
            val epCode =
                when {
                    item.parentIndexNumber > 0 && item.indexNumber > 0 ->
                        String.format(
                            Locale.ROOT,
                            "S%02dE%02d",
                            item.parentIndexNumber,
                            item.indexNumber,
                        )
                    item.indexNumber > 0 -> String.format(Locale.ROOT, "E%02d", item.indexNumber)
                    else -> ""
                }
            val epName = item.name.takeIf { it.isNotBlank() && it != title }
            val subtitle =
                when {
                    epCode.isNotEmpty() && epName != null -> "$epCode · $epName"
                    epCode.isNotEmpty() -> epCode
                    else -> epName
                }
            title to subtitle
        }
        else -> item.name to null
    }

/**
 * Returns the first [FindroidSourceType.LOCAL] source whose file exists and is non-empty on disk.
 */
internal fun findValidLocalSource(sources: List<FindroidSource>): FindroidSource? =
    sources.firstOrNull { source ->
        source.type == FindroidSourceType.LOCAL &&
            source.path.isNotBlank() &&
            File(source.path).let { it.isFile && it.length() > 0L }
    }

/**
 * Resolves a [MediaPlaybackRequest] for [item] honoring preferred audio/subtitle languages and
 * either Direct Play (`ORIGINAL` / `AUTO`) or HLS transcoding (`1080p` / `720p` / `480p` / `360p`).
 */
suspend fun resolvePlaybackRequest(
    repository: JellyfinRepository,
    item: FindroidItem,
    quality: DesktopVideoQualityOption,
    maxBitrateKbps: Int,
    preferredAudioLang: String?,
    preferredSubtitleLang: String?,
    startPositionMs: Long,
    backdropUrl: String?,
    chapterFallbackFormatter: (Int) -> String,
    mediaSourceIdOverride: String? = null,
): MediaPlaybackRequest? {
    val isTranscodeRequest = quality.isTranscode && quality.maxBitrateBps != null
    val effectiveMaxBitrateBps =
        if (isTranscodeRequest) {
            val userCap = maxBitrateKbps.takeIf { it > 0 }?.let { it * 1000 }
            if (userCap != null) minOf(quality.maxBitrateBps, userCap) else quality.maxBitrateBps
        } else {
            null
        }

    // Prefer already-downloaded local files on disk before querying the server.
    val preloadedLocalSource =
        if (!isTranscodeRequest && mediaSourceIdOverride.isNullOrBlank()) {
            findValidLocalSource((item as? FindroidSources)?.sources.orEmpty())
        } else {
            null
        }

    val baseSource =
        if (preloadedLocalSource != null) {
            preloadedLocalSource
        } else {
            val initialSources = runCatching {
                repository.getMediaSources(item.id, includePath = true)
            }
                .onFailure {
                    Logger.e(
                        PLAYBACK_HELPER_TAG,
                        "Failed to load media sources for item=${item.id}",
                        it,
                    )
                }
                .getOrDefault(emptyList())
            (if (!mediaSourceIdOverride.isNullOrBlank()) {
                initialSources.firstOrNull { it.id == mediaSourceIdOverride }
            } else {
                null
            })
                ?: (if (!isTranscodeRequest) findValidLocalSource(initialSources) else null)
                ?: initialSources.firstOrNull()
                ?: run {
                    Logger.w(PLAYBACK_HELPER_TAG, "No media sources returned for item=${item.id}")
                    return null
                }
        }

    val isLocalFile = !isTranscodeRequest && baseSource.type == FindroidSourceType.LOCAL
    val preferredAudioIdx =
        selectPreferredStreamIndex(
            baseSource.mediaStreams,
            FindroidMediaStreamType.AUDIO,
            preferredAudioLang,
        )
    val preferredSubIdx =
        selectPreferredStreamIndex(
            baseSource.mediaStreams,
            FindroidMediaStreamType.SUBTITLE,
            preferredSubtitleLang,
        )

    val resolvedSource =
        if (isTranscodeRequest && effectiveMaxBitrateBps != null) {
            runCatching {
                    repository.getMediaSources(
                        itemId = item.id,
                        includePath = true,
                        maxStreamingBitrate = effectiveMaxBitrateBps,
                        audioStreamIndex = preferredAudioIdx,
                        subtitleStreamIndex = preferredSubIdx,
                        mediaSourceId = baseSource.id,
                        deviceProfile =
                            buildTranscodingDeviceProfile(
                                maxBitrateBps = effectiveMaxBitrateBps,
                                maxWidth = quality.maxWidth,
                                maxHeight = quality.maxHeight,
                            ),
                        enableDirectPlay = false,
                    )
                }
                .onFailure {
                    Logger.w(
                        PLAYBACK_HELPER_TAG,
                        "Failed to request transcode source (quality=${quality.key}) for item=${item.id}",
                        it,
                    )
                }
                .getOrDefault(emptyList())
                .firstOrNull() ?: baseSource
        } else {
            baseSource
        }

    val playMethod =
        if (isTranscodeRequest && !resolvedSource.transcodingUrl.isNullOrBlank()) {
            FindroidPlayMethod.TRANSCODE
        } else {
            FindroidPlayMethod.DIRECT_PLAY
        }

    val streamUrl =
        when {
            playMethod == FindroidPlayMethod.TRANSCODE && resolvedSource.path.isNotBlank() ->
                resolvedSource.path
            isLocalFile && resolvedSource.path.isNotBlank() -> resolvedSource.path
            else ->
                runCatching { repository.getStreamUrl(item.id, resolvedSource.id) }
                    .onFailure {
                        Logger.e(
                            PLAYBACK_HELPER_TAG,
                            "Failed to resolve stream URL for item=${item.id}, source=${resolvedSource.id}",
                            it,
                        )
                    }
                    .getOrNull()
        } ?: return null

    val segments = runCatching {
        repository.getSegments(item.id)
    }
        .onFailure {
            Logger.w(PLAYBACK_HELPER_TAG, "Failed to load segments for item=${item.id}", it)
        }
        .getOrDefault(emptyList())
        .map {
            // FindroidSegment.startTicks/endTicks are already converted to milliseconds in
            // SdkDtoMappers.
            PlayerSegmentInfo(it.type, it.startTicks, it.endTicks)
        }

    val chapters =
        item.chapters.orEmpty().mapIndexed { idx, ch ->
            val name = ch.name?.takeIf { it.isNotBlank() }
            PlayerChapterInfo(
                title = name ?: chapterFallbackFormatter(idx + 1),
                startPositionMs = ch.startPosition,
                imageUrl = ch.imageUri,
            )
        }

    Logger.i(
        PLAYBACK_HELPER_TAG,
        "Resolved playback request item=${item.id}, quality=${quality.key}, method=$playMethod, local=$isLocalFile, audioIdx=$preferredAudioIdx, subIdx=$preferredSubIdx, url=${LogSanitizer.sanitizeUrl(streamUrl)}",
    )

    val (playerTitle, playerSubtitle) = formatPlayerTitleAndSubtitle(item)
    return MediaPlaybackRequest(
        itemId = item.id,
        mediaSourceId = resolvedSource.id,
        playSessionId = resolvedSource.playSessionId,
        streamUrl = streamUrl,
        title = playerTitle,
        subtitle = playerSubtitle,
        backdropUrl = backdropUrl,
        startPositionMs = startPositionMs.coerceAtLeast(0L),
        playMethod = playMethod,
        initialAudioStreamIndex = preferredAudioIdx,
        initialSubtitleStreamIndex = preferredSubIdx,
        chapters = chapters,
        segments = segments,
        isLocalFile = isLocalFile,
    )
}

/** Coordinates identifying a single trickplay thumbnail inside a tiled sprite sheet. */
data class TrickplayFrameCoord(
    val sheetIndex: Int,
    val col: Int,
    val row: Int,
    val srcX: Int,
    val srcY: Int,
    val width: Int,
    val height: Int,
)

/** Computes the tile sheet index and crop rectangle for [positionMs] given Jellyfin [info]. */
fun computeTrickplayCoord(
    info: FindroidTrickplayInfo,
    positionMs: Long,
): TrickplayFrameCoord? {
    if (
        info.interval <= 0 ||
            info.tileWidth <= 0 ||
            info.tileHeight <= 0 ||
            info.thumbnailCount <= 0 ||
            info.width <= 0 ||
            info.height <= 0
    ) {
        return null
    }
    val safePosMs = positionMs.coerceAtLeast(0L)
    val thumbIndex =
        (safePosMs / info.interval.toLong()).toInt().coerceIn(0, info.thumbnailCount - 1)
    val perSheet = info.tileWidth * info.tileHeight
    val sheetIndex = thumbIndex / perSheet
    val indexInSheet = thumbIndex % perSheet
    val col = indexInSheet % info.tileWidth
    val row = indexInSheet / info.tileWidth
    return TrickplayFrameCoord(
        sheetIndex = sheetIndex,
        col = col,
        row = row,
        srcX = col * info.width,
        srcY = row * info.height,
        width = info.width,
        height = info.height,
    )
}

/** Cropped trickplay frame referencing a decoded sprite sheet and tile bounds. */
data class DesktopTrickplayFrame(
    val sheet: ImageBitmap,
    val srcOffset: IntOffset,
    val srcSize: IntSize,
)

/**
 * Lightweight LRU cache decoding Jellyfin trickplay tile sheets into Compose [ImageBitmap] tiles.
 */
class DesktopTrickplayCache(
    private val repository: JellyfinRepository,
    private val itemId: Uuid,
    private val info: FindroidTrickplayInfo,
    private val maxCachedSheets: Int = 8,
) {
    private val mutex = Mutex()
    private val sheetCache =
        object : LinkedHashMap<Int, ImageBitmap>(maxCachedSheets, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Int, ImageBitmap>?,
            ): Boolean = size > maxCachedSheets
        }
    private val failedSheets = mutableSetOf<Int>()

    suspend fun getThumbnail(positionMs: Long): DesktopTrickplayFrame? {
        val coord = computeTrickplayCoord(info, positionMs) ?: return null
        val sheet =
            mutex.withLock {
                sheetCache[coord.sheetIndex]?.let {
                    return@withLock it
                }
                if (coord.sheetIndex in failedSheets) return@withLock null
                null
            } ?: fetchSheet(coord.sheetIndex) ?: return null

        val cropW = coord.width.coerceAtMost(sheet.width - coord.srcX)
        val cropH = coord.height.coerceAtMost(sheet.height - coord.srcY)
        if (cropW <= 0 || cropH <= 0) return null
        return DesktopTrickplayFrame(
            sheet = sheet,
            srcOffset = IntOffset(coord.srcX, coord.srcY),
            srcSize = IntSize(cropW, cropH),
        )
    }

    private suspend fun fetchSheet(sheetIndex: Int): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val bytes = runCatching {
                repository.getTrickplayData(itemId, info.width, sheetIndex)
            }
                .onFailure {
                    Logger.d(
                        PLAYBACK_HELPER_TAG,
                        "Trickplay fetch failed item=$itemId sheet=$sheetIndex: ${it.message}",
                    )
                }
                .getOrNull()
            val decoded =
                bytes
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { raw ->
                        runCatching {
                            SkiaImage.makeFromEncoded(raw).use { it.toComposeImageBitmap() }
                        }
                            .onFailure {
                                Logger.d(
                                    PLAYBACK_HELPER_TAG,
                                    "Failed to decode trickplay sheet item=$itemId sheet=$sheetIndex: ${it.message}",
                                )
                            }
                            .getOrNull()
                    }
            mutex.withLock {
                if (decoded != null) {
                    sheetCache[sheetIndex] = decoded
                } else {
                    failedSheets.add(sheetIndex)
                }
            }
            decoded
        }
}

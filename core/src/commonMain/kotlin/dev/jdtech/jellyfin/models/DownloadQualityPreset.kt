package dev.jdtech.jellyfin.models

import dev.jdtech.jellyfin.settings.domain.AppPreferences
import kotlin.math.roundToLong
import kotlin.uuid.Uuid
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private fun formatOneDecimal(value: Double): String {
    val tenths = (value * 10.0).roundToLong()
    val whole = tenths / 10L
    val frac = kotlin.math.abs(tenths % 10L)
    return "$whole.$frac"
}

@Serializable
private data class DownloadQualityPresetJson(
    val id: String? = null,
    val name: String? = null,
    val maxBitrateBps: Long? = null,
    val maxWidth: Int? = null,
    val maxHeight: Int? = null,
    val audioBitrateBps: Long = 192_000L,
    val audioChannels: Int = 2,
    val audioCodec: String = "aac",
    val videoCodec: String = "h264",
    val audioSampleRate: Int = 48000,
    val isOriginal: Boolean? = null,
)

data class DownloadQualityPreset(
    val id: String,
    val name: UiText,
    val approxGbPerHour: UiText = UiText.DynamicString(""),
    val maxBitrateBps: Long,
    val maxWidth: Int,
    val maxHeight: Int,
    val audioBitrateBps: Long = 192_000L,
    val audioChannels: Int = 2,
    val audioCodec: String = "aac",
    val videoCodec: String = "h264",
    val audioSampleRate: Int = 48000,
    val isOriginal: Boolean = false,
    val customName: String? = null,
) {
    val totalBitrateBps: Long
        get() = maxBitrateBps + audioBitrateBps

    val expectedGbPerHour: Double
        get() = (totalBitrateBps * 3600.0) / (8.0 * 1_000_000_000.0)

    fun formattedGbPerHour(): String = "~${formatOneDecimal(expectedGbPerHour)} GB/h"

    val displayName: UiText
        get() = if (!customName.isNullOrBlank()) UiText.DynamicString(customName) else name

    val displayApproxSize: UiText
        get() =
            if (isOriginal) {
                UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_SOURCE_SIZE)
            } else {
                val s = (approxGbPerHour as? UiText.DynamicString)?.value
                if (!s.isNullOrBlank()) approxGbPerHour
                else UiText.DynamicString(formattedGbPerHour())
            }

    val resolutionText: UiText
        get() =
            if (isOriginal) {
                UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_ORIGINAL)
            } else {
                UiText.DynamicString("${maxHeight}p")
            }

    val bitrateText: UiText
        get() =
            if (isOriginal) {
                UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_SOURCE_BITRATE)
            } else {
                val mbps = maxBitrateBps / 1_000_000.0
                val formatted =
                    if (mbps == mbps.toLong().toDouble()) "${mbps.toLong()} Mbps"
                    else "${formatOneDecimal(mbps)} Mbps"
                UiText.DynamicString(formatted)
            }

    val audioText: UiText
        get() =
            if (isOriginal) {
                UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_ORIGINAL_AUDIO)
            } else {
                val channelsLabel =
                    when (audioChannels) {
                        1 -> "Mono"
                        2 -> "Stereo"
                        6 -> "5.1 Surround"
                        8 -> "7.1 Surround"
                        else -> "$audioChannels ch"
                    }
                UiText.DynamicString("${audioBitrateBps / 1000} kbps • $channelsLabel")
            }
}

object DownloadQualityPresets {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val ORIGINAL =
        DownloadQualityPreset(
            id = "original",
            name = UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_ORIGINAL),
            approxGbPerHour = UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_SOURCE_SIZE),
            maxBitrateBps = 0L,
            maxWidth = 0,
            maxHeight = 0,
            isOriginal = true,
        )

    val HIGH =
        DownloadQualityPreset(
            id = "1080p_high",
            name = UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_1080P_HIGH),
            approxGbPerHour = UiText.DynamicString("~3.7 GB/h"),
            maxBitrateBps = 8_000_000L,
            maxWidth = 1920,
            maxHeight = 1080,
            audioBitrateBps = 320_000L,
            audioChannels = 2,
        )

    val BALANCED =
        DownloadQualityPreset(
            id = "1080p_balanced",
            name = UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_1080P_BALANCED),
            approxGbPerHour = UiText.DynamicString("~2.1 GB/h"),
            maxBitrateBps = 4_500_000L,
            maxWidth = 1920,
            maxHeight = 1080,
            audioBitrateBps = 256_000L,
            audioChannels = 2,
        )

    val MOBILE =
        DownloadQualityPreset(
            id = "720p_mobile",
            name = UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_720P_MOBILE),
            approxGbPerHour = UiText.DynamicString("~1.2 GB/h"),
            maxBitrateBps = 2_500_000L,
            maxWidth = 1280,
            maxHeight = 720,
            audioBitrateBps = 160_000L,
            audioChannels = 2,
        )

    val DATA_SAVER =
        DownloadQualityPreset(
            id = "480p_data_saver",
            name = UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_480P_DATA_SAVER),
            approxGbPerHour = UiText.DynamicString("~0.6 GB/h"),
            maxBitrateBps = 1_200_000L,
            maxWidth = 854,
            maxHeight = 480,
            audioBitrateBps = 128_000L,
            audioChannels = 2,
        )

    val defaultPresets: List<DownloadQualityPreset> =
        listOf(
            ORIGINAL,
            HIGH,
            BALANCED,
            MOBILE,
            DATA_SAVER,
        )

    val all: List<DownloadQualityPreset>
        get() = defaultPresets

    fun loadPresets(appPreferences: AppPreferences): List<DownloadQualityPreset> {
        val raw = appPreferences.getValue(appPreferences.customTranscodePresetsJson)
        if (raw.isNotBlank()) {
            val imported = importFromJson(raw)
            if (!imported.isNullOrEmpty()) {
                val withoutOriginal = imported.filter { !it.isOriginal }
                return listOf(ORIGINAL) + withoutOriginal
            }
        }
        return defaultPresets
    }

    fun savePresets(appPreferences: AppPreferences, presets: List<DownloadQualityPreset>) {
        appPreferences.setValue(appPreferences.customTranscodePresetsJson, exportToJson(presets))
    }

    fun resetToDefaults(appPreferences: AppPreferences) {
        appPreferences.setValue(appPreferences.customTranscodePresetsJson, "")
    }

    fun getById(id: String, appPreferences: AppPreferences? = null): DownloadQualityPreset {
        val list = if (appPreferences != null) loadPresets(appPreferences) else all
        return list.firstOrNull { it.id == id || (id == "direct" && it.id == "original") }
            ?: BALANCED
    }

    fun isTranscodingPreset(id: String?, appPreferences: AppPreferences? = null): Boolean {
        if (id == null || id == "original" || id == "direct") return false
        val list = if (appPreferences != null) loadPresets(appPreferences) else all
        val preset = list.firstOrNull { it.id == id } ?: return true
        return !preset.isOriginal
    }

    fun exportToJson(presets: List<DownloadQualityPreset> = all): String {
        val payload = presets.map { p ->
            DownloadQualityPresetJson(
                id = p.id,
                name = p.customName?.takeIf { it.isNotBlank() },
                maxBitrateBps = p.maxBitrateBps,
                maxWidth = p.maxWidth,
                maxHeight = p.maxHeight,
                audioBitrateBps = p.audioBitrateBps,
                audioChannels = p.audioChannels,
                audioCodec = p.audioCodec,
                videoCodec = p.videoCodec,
                audioSampleRate = p.audioSampleRate,
                isOriginal = p.isOriginal,
            )
        }
        return json.encodeToString(payload)
    }

    fun importFromJson(jsonString: String): List<DownloadQualityPreset>? =
        try {
            val items = json.decodeFromString<List<DownloadQualityPresetJson>>(jsonString)
            items.map { obj ->
                val id = obj.id?.takeIf { it.isNotBlank() } ?: Uuid.random().toString()
                val isOriginal = obj.isOriginal ?: (id == "original")
                val customName = obj.name?.takeIf { it.isNotBlank() }
                val maxHeight = obj.maxHeight ?: if (isOriginal) 0 else 1080
                val maxWidth = obj.maxWidth ?: if (isOriginal) 0 else 1920
                val maxBitrateBps = obj.maxBitrateBps ?: if (isOriginal) 0L else 4_500_000L

                val name =
                    when {
                        isOriginal -> UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_ORIGINAL)
                        customName != null -> UiText.DynamicString(customName)
                        id == "1080p_high" -> UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_1080P_HIGH)
                        id == "1080p_balanced" ->
                            UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_1080P_BALANCED)
                        id == "720p_mobile" ->
                            UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_720P_MOBILE)
                        id == "480p_data_saver" ->
                            UiText.StringKey(UiTextKey.DOWNLOAD_PRESET_480P_DATA_SAVER)
                        else -> UiText.DynamicString("${maxHeight}p Preset")
                    }

                DownloadQualityPreset(
                    id = id,
                    name = name,
                    approxGbPerHour = UiText.DynamicString(""),
                    maxBitrateBps = maxBitrateBps,
                    maxWidth = maxWidth,
                    maxHeight = maxHeight,
                    audioBitrateBps = obj.audioBitrateBps,
                    audioChannels = obj.audioChannels,
                    audioCodec = obj.audioCodec,
                    videoCodec = obj.videoCodec,
                    audioSampleRate = obj.audioSampleRate,
                    isOriginal = isOriginal,
                    customName = customName,
                )
            }
        } catch (_: Exception) {
            null
        }
}

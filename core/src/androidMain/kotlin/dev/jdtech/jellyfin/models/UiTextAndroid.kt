package dev.jdtech.jellyfin.models

import android.content.res.Resources
import dev.jdtech.jellyfin.core.R as CoreR

/**
 * Optional module-level resolver registry for [UiTextKey] entries backed by strings outside `:core`
 * (e.g. `:setup` and `:modes:film` Weblate resources).
 */
object UiTextKeyAndroidRegistry {
    private val resolvers = mutableListOf<(Resources, UiTextKey, Array<out Any>) -> String?>()

    fun register(resolver: (Resources, UiTextKey, Array<out Any>) -> String?) {
        resolvers.add(resolver)
    }

    internal fun resolve(resources: Resources, key: UiTextKey, args: Array<out Any>): String? {
        for (resolver in resolvers) {
            resolver(resources, key, args)?.let { return it }
        }
        return null
    }
}

fun UiText.asString(resources: Resources): String =
    when (this) {
        is UiText.DynamicString -> value
        is UiText.StringResource -> resources.getString(resId, *args)
        is UiText.StringKey -> resolveKey(resources, key, args)
    }

private fun resolveKey(resources: Resources, key: UiTextKey, args: Array<out Any>): String {
    val coreResId =
        when (key) {
            UiTextKey.UNKNOWN_ERROR -> CoreR.string.unknown_error
            UiTextKey.DOWNLOAD_PRESET_ORIGINAL -> CoreR.string.download_preset_original
            UiTextKey.DOWNLOAD_PRESET_1080P_HIGH -> CoreR.string.download_preset_1080p_high
            UiTextKey.DOWNLOAD_PRESET_1080P_BALANCED -> CoreR.string.download_preset_1080p_balanced
            UiTextKey.DOWNLOAD_PRESET_720P_MOBILE -> CoreR.string.download_preset_720p_mobile
            UiTextKey.DOWNLOAD_PRESET_480P_DATA_SAVER -> CoreR.string.download_preset_480p_data_saver
            UiTextKey.DOWNLOAD_PRESET_SOURCE_SIZE -> CoreR.string.download_preset_source_size
            UiTextKey.DOWNLOAD_PRESET_SOURCE_BITRATE -> CoreR.string.download_preset_source_bitrate
            UiTextKey.DOWNLOAD_PRESET_ORIGINAL_AUDIO -> CoreR.string.download_preset_original_audio
            UiTextKey.MOVIES_LABEL -> CoreR.string.movies_label
            UiTextKey.SHOWS_LABEL -> CoreR.string.shows_label
            UiTextKey.EPISODES_LABEL -> CoreR.string.episodes_label
            UiTextKey.SEASON_RANGE_SINGLE -> CoreR.string.season_range_single
            UiTextKey.SEASON_RANGE_PAIR -> CoreR.string.season_range_pair
            UiTextKey.SEASON_RANGE_MULTIPLE -> CoreR.string.season_range_multiple
            UiTextKey.SPECIALS -> CoreR.string.specials
            UiTextKey.TITLE_DOWNLOAD -> CoreR.string.title_download
            UiTextKey.FEATURE_HAS_SUBTITLES -> CoreR.string.feature_has_subtitles
            UiTextKey.FEATURE_HAS_TRAILER -> CoreR.string.feature_has_trailer
            UiTextKey.FEATURE_HAS_SPECIAL_FEATURES -> CoreR.string.feature_has_special_features
            UiTextKey.FEATURE_HAS_THEME_SONG -> CoreR.string.feature_has_theme_song
            UiTextKey.FEATURE_HAS_THEME_VIDEO -> CoreR.string.feature_has_theme_video
            else -> null
        }
    if (coreResId != null) {
        return resources.getString(coreResId, *args)
    }
    return UiTextKeyAndroidRegistry.resolve(resources, key, args) ?: key.name
}

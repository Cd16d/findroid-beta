package dev.jdtech.jellyfin.film.presentation.search

import dev.jdtech.jellyfin.models.UiTextKey

/**
 * Enum representing item feature filtering options (subtitles, trailers, special features, etc.).
 */
enum class FeatureFlag(val labelKey: UiTextKey) {
    HAS_SUBTITLES(UiTextKey.FEATURE_HAS_SUBTITLES),
    HAS_TRAILER(UiTextKey.FEATURE_HAS_TRAILER),
    HAS_EXTRA(UiTextKey.FEATURE_HAS_SPECIAL_FEATURES),
    HAS_THEME_SONG(UiTextKey.FEATURE_HAS_THEME_SONG),
    HAS_THEME_VIDEO(UiTextKey.FEATURE_HAS_THEME_VIDEO),
}

package dev.jdtech.jellyfin.models

/** Platform-neutral string keys emitted by shared `commonMain` ViewModels and repositories. */
enum class UiTextKey {
    UNKNOWN_ERROR,
    DOWNLOAD_PRESET_ORIGINAL,
    DOWNLOAD_PRESET_1080P_HIGH,
    DOWNLOAD_PRESET_1080P_BALANCED,
    DOWNLOAD_PRESET_720P_MOBILE,
    DOWNLOAD_PRESET_480P_DATA_SAVER,
    DOWNLOAD_PRESET_SOURCE_SIZE,
    DOWNLOAD_PRESET_SOURCE_BITRATE,
    DOWNLOAD_PRESET_ORIGINAL_AUDIO,
    MOVIES_LABEL,
    SHOWS_LABEL,
    EPISODES_LABEL,
    SEASON_RANGE_SINGLE,
    SEASON_RANGE_PAIR,
    SEASON_RANGE_MULTIPLE,
    SPECIALS,
    TITLE_DOWNLOAD,
    CONTINUE_WATCHING,
    NEXT_UP,
    FEATURE_HAS_SUBTITLES,
    FEATURE_HAS_TRAILER,
    FEATURE_HAS_SPECIAL_FEATURES,
    FEATURE_HAS_THEME_SONG,
    FEATURE_HAS_THEME_VIDEO,
    ADD_SERVER_ERROR_EMPTY_ADDRESS,
    ADD_SERVER_ERROR_NO_ID,
    ADD_SERVER_ERROR_NOT_FOUND,
    ADD_SERVER_ERROR_NOT_JELLYFIN,
    ADD_SERVER_ERROR_OUTDATED,
    ADD_SERVER_ERROR_SLOW,
    ADD_SERVER_ERROR_VERSION,
    CANNOT_DELETE_LAST_ADDRESS,
    LOGIN_ERROR_WRONG_USERNAME_PASSWORD,
}

/**
 * Pure KMP representation of user-visible text. Android resolves [StringResource] and [StringKey]
 * through `res/values/strings.xml`; Desktop and future platforms resolve [StringKey] via their
 * resource systems.
 */
sealed class UiText {
    data class DynamicString(val value: String) : UiText()

    class StringResource(val resId: Int, vararg val args: Any) : UiText()

    class StringKey(val key: UiTextKey, vararg val args: Any) : UiText()
}

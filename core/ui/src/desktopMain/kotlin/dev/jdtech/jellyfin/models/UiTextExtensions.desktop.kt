package dev.jdtech.jellyfin.models

import androidx.compose.runtime.Composable
import dev.jdtech.jellyfin.core.ui.resources.Res
import dev.jdtech.jellyfin.core.ui.resources.add_server_error_empty_address
import dev.jdtech.jellyfin.core.ui.resources.add_server_error_no_id
import dev.jdtech.jellyfin.core.ui.resources.add_server_error_not_found
import dev.jdtech.jellyfin.core.ui.resources.add_server_error_not_jellyfin
import dev.jdtech.jellyfin.core.ui.resources.add_server_error_outdated
import dev.jdtech.jellyfin.core.ui.resources.add_server_error_slow
import dev.jdtech.jellyfin.core.ui.resources.add_server_error_version
import dev.jdtech.jellyfin.core.ui.resources.cannot_delete_last_address
import dev.jdtech.jellyfin.core.ui.resources.continue_watching
import dev.jdtech.jellyfin.core.ui.resources.download_preset_1080p_balanced
import dev.jdtech.jellyfin.core.ui.resources.download_preset_1080p_high
import dev.jdtech.jellyfin.core.ui.resources.download_preset_480p_data_saver
import dev.jdtech.jellyfin.core.ui.resources.download_preset_720p_mobile
import dev.jdtech.jellyfin.core.ui.resources.download_preset_original
import dev.jdtech.jellyfin.core.ui.resources.download_preset_original_audio
import dev.jdtech.jellyfin.core.ui.resources.download_preset_source_bitrate
import dev.jdtech.jellyfin.core.ui.resources.download_preset_source_size
import dev.jdtech.jellyfin.core.ui.resources.episodes_label
import dev.jdtech.jellyfin.core.ui.resources.feature_has_special_features
import dev.jdtech.jellyfin.core.ui.resources.feature_has_subtitles
import dev.jdtech.jellyfin.core.ui.resources.feature_has_theme_song
import dev.jdtech.jellyfin.core.ui.resources.feature_has_theme_video
import dev.jdtech.jellyfin.core.ui.resources.feature_has_trailer
import dev.jdtech.jellyfin.core.ui.resources.login_error_wrong_username_password
import dev.jdtech.jellyfin.core.ui.resources.movies_label
import dev.jdtech.jellyfin.core.ui.resources.next_up
import dev.jdtech.jellyfin.core.ui.resources.season_range_multiple
import dev.jdtech.jellyfin.core.ui.resources.season_range_pair
import dev.jdtech.jellyfin.core.ui.resources.season_range_single
import dev.jdtech.jellyfin.core.ui.resources.shows_label
import dev.jdtech.jellyfin.core.ui.resources.specials
import dev.jdtech.jellyfin.core.ui.resources.title_download
import dev.jdtech.jellyfin.core.ui.resources.unknown_error
import org.jetbrains.compose.resources.stringResource

/** Resolves this [UiText] into a [String] within a Composable scope on Desktop. */
@Composable
actual fun UiText.asString(): String =
    when (this) {
        is UiText.DynamicString -> value
        is UiText.StringResource -> stringResource(Res.string.unknown_error)
        is UiText.StringKey -> key.toComposeString(*args)
    }

@Composable
private fun UiTextKey.toComposeString(vararg args: Any): String {
    val res =
        when (this) {
            UiTextKey.UNKNOWN_ERROR -> Res.string.unknown_error
            UiTextKey.DOWNLOAD_PRESET_ORIGINAL -> Res.string.download_preset_original
            UiTextKey.DOWNLOAD_PRESET_1080P_HIGH -> Res.string.download_preset_1080p_high
            UiTextKey.DOWNLOAD_PRESET_1080P_BALANCED -> Res.string.download_preset_1080p_balanced
            UiTextKey.DOWNLOAD_PRESET_720P_MOBILE -> Res.string.download_preset_720p_mobile
            UiTextKey.DOWNLOAD_PRESET_480P_DATA_SAVER -> Res.string.download_preset_480p_data_saver
            UiTextKey.DOWNLOAD_PRESET_SOURCE_SIZE -> Res.string.download_preset_source_size
            UiTextKey.DOWNLOAD_PRESET_SOURCE_BITRATE -> Res.string.download_preset_source_bitrate
            UiTextKey.DOWNLOAD_PRESET_ORIGINAL_AUDIO -> Res.string.download_preset_original_audio
            UiTextKey.MOVIES_LABEL -> Res.string.movies_label
            UiTextKey.SHOWS_LABEL -> Res.string.shows_label
            UiTextKey.EPISODES_LABEL -> Res.string.episodes_label
            UiTextKey.SEASON_RANGE_SINGLE -> Res.string.season_range_single
            UiTextKey.SEASON_RANGE_PAIR -> Res.string.season_range_pair
            UiTextKey.SEASON_RANGE_MULTIPLE -> Res.string.season_range_multiple
            UiTextKey.SPECIALS -> Res.string.specials
            UiTextKey.TITLE_DOWNLOAD -> Res.string.title_download
            UiTextKey.CONTINUE_WATCHING -> Res.string.continue_watching
            UiTextKey.NEXT_UP -> Res.string.next_up
            UiTextKey.FEATURE_HAS_SUBTITLES -> Res.string.feature_has_subtitles
            UiTextKey.FEATURE_HAS_TRAILER -> Res.string.feature_has_trailer
            UiTextKey.FEATURE_HAS_SPECIAL_FEATURES -> Res.string.feature_has_special_features
            UiTextKey.FEATURE_HAS_THEME_SONG -> Res.string.feature_has_theme_song
            UiTextKey.FEATURE_HAS_THEME_VIDEO -> Res.string.feature_has_theme_video
            UiTextKey.ADD_SERVER_ERROR_EMPTY_ADDRESS -> Res.string.add_server_error_empty_address
            UiTextKey.ADD_SERVER_ERROR_NO_ID -> Res.string.add_server_error_no_id
            UiTextKey.ADD_SERVER_ERROR_NOT_FOUND -> Res.string.add_server_error_not_found
            UiTextKey.ADD_SERVER_ERROR_NOT_JELLYFIN -> Res.string.add_server_error_not_jellyfin
            UiTextKey.ADD_SERVER_ERROR_OUTDATED -> Res.string.add_server_error_outdated
            UiTextKey.ADD_SERVER_ERROR_SLOW -> Res.string.add_server_error_slow
            UiTextKey.ADD_SERVER_ERROR_VERSION -> Res.string.add_server_error_version
            UiTextKey.CANNOT_DELETE_LAST_ADDRESS -> Res.string.cannot_delete_last_address
            UiTextKey.LOGIN_ERROR_WRONG_USERNAME_PASSWORD ->
                Res.string.login_error_wrong_username_password
        }
    return if (args.isEmpty()) stringResource(res) else stringResource(res, *args)
}

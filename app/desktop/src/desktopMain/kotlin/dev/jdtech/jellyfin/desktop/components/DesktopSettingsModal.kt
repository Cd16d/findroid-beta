package dev.jdtech.jellyfin.desktop.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.ic_cast
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_download
import dev.jdtech.jellyfin.desktop.resources.ic_globe
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_logs
import dev.jdtech.jellyfin.desktop.resources.ic_minus
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_search
import dev.jdtech.jellyfin.desktop.resources.ic_server
import dev.jdtech.jellyfin.desktop.resources.ic_sparkles
import dev.jdtech.jellyfin.desktop.resources.ic_sun
import dev.jdtech.jellyfin.desktop.resources.ic_syncplay
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.player_aspect_crop
import dev.jdtech.jellyfin.desktop.resources.player_aspect_fit
import dev.jdtech.jellyfin.desktop.resources.player_aspect_stretch
import dev.jdtech.jellyfin.desktop.resources.player_speed_format
import dev.jdtech.jellyfin.desktop.resources.settings_about_desc
import dev.jdtech.jellyfin.desktop.resources.settings_about_version
import dev.jdtech.jellyfin.desktop.resources.settings_audio_lang
import dev.jdtech.jellyfin.desktop.resources.settings_auto_play_next
import dev.jdtech.jellyfin.desktop.resources.settings_auto_play_next_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cast_enabled
import dev.jdtech.jellyfin.desktop.resources.settings_cast_enabled_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_cache_about
import dev.jdtech.jellyfin.desktop.resources.settings_cat_cache_about_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_cast
import dev.jdtech.jellyfin.desktop.resources.settings_cat_cast_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_downloads
import dev.jdtech.jellyfin.desktop.resources.settings_cat_downloads_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_interface
import dev.jdtech.jellyfin.desktop.resources.settings_cat_interface_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_language
import dev.jdtech.jellyfin.desktop.resources.settings_cat_language_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_player
import dev.jdtech.jellyfin.desktop.resources.settings_cat_player_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_segments
import dev.jdtech.jellyfin.desktop.resources.settings_cat_segments_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_servers
import dev.jdtech.jellyfin.desktop.resources.settings_cat_servers_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_syncplay
import dev.jdtech.jellyfin.desktop.resources.settings_cat_syncplay_sub
import dev.jdtech.jellyfin.desktop.resources.settings_chapter_markers
import dev.jdtech.jellyfin.desktop.resources.settings_chapter_markers_sub
import dev.jdtech.jellyfin.desktop.resources.settings_connect_timeout
import dev.jdtech.jellyfin.desktop.resources.settings_controls_timeout
import dev.jdtech.jellyfin.desktop.resources.settings_custom_device_name
import dev.jdtech.jellyfin.desktop.resources.settings_custom_device_name_sub
import dev.jdtech.jellyfin.desktop.resources.settings_default_quality
import dev.jdtech.jellyfin.desktop.resources.settings_default_resize
import dev.jdtech.jellyfin.desktop.resources.settings_default_speed
import dev.jdtech.jellyfin.desktop.resources.settings_dialogue_clarity
import dev.jdtech.jellyfin.desktop.resources.settings_dialogue_clarity_sub
import dev.jdtech.jellyfin.desktop.resources.settings_dl_ask_preset
import dev.jdtech.jellyfin.desktop.resources.settings_dl_ask_preset_sub
import dev.jdtech.jellyfin.desktop.resources.settings_dl_auto_delete
import dev.jdtech.jellyfin.desktop.resources.settings_dl_auto_delete_sub
import dev.jdtech.jellyfin.desktop.resources.settings_dl_max_concurrent
import dev.jdtech.jellyfin.desktop.resources.settings_dl_smart_count
import dev.jdtech.jellyfin.desktop.resources.settings_dl_smart_next
import dev.jdtech.jellyfin.desktop.resources.settings_dl_smart_next_sub
import dev.jdtech.jellyfin.desktop.resources.settings_dl_storage_limit
import dev.jdtech.jellyfin.desktop.resources.settings_downloads_dir
import dev.jdtech.jellyfin.desktop.resources.settings_extra_info
import dev.jdtech.jellyfin.desktop.resources.settings_extra_info_sub
import dev.jdtech.jellyfin.desktop.resources.settings_group_about
import dev.jdtech.jellyfin.desktop.resources.settings_group_appearance
import dev.jdtech.jellyfin.desktop.resources.settings_group_cache
import dev.jdtech.jellyfin.desktop.resources.settings_group_downloads_smart
import dev.jdtech.jellyfin.desktop.resources.settings_group_downloads_storage
import dev.jdtech.jellyfin.desktop.resources.settings_group_general
import dev.jdtech.jellyfin.desktop.resources.settings_group_home
import dev.jdtech.jellyfin.desktop.resources.settings_group_interface
import dev.jdtech.jellyfin.desktop.resources.settings_group_mpv
import dev.jdtech.jellyfin.desktop.resources.settings_group_network
import dev.jdtech.jellyfin.desktop.resources.settings_group_playback
import dev.jdtech.jellyfin.desktop.resources.settings_group_profiles
import dev.jdtech.jellyfin.desktop.resources.settings_group_seeking
import dev.jdtech.jellyfin.desktop.resources.settings_group_segment_actions
import dev.jdtech.jellyfin.desktop.resources.settings_group_segments
import dev.jdtech.jellyfin.desktop.resources.settings_group_syncplay_correction
import dev.jdtech.jellyfin.desktop.resources.settings_group_timeouts
import dev.jdtech.jellyfin.desktop.resources.settings_group_transcoding
import dev.jdtech.jellyfin.desktop.resources.settings_hide_spoilers
import dev.jdtech.jellyfin.desktop.resources.settings_hide_spoilers_sub
import dev.jdtech.jellyfin.desktop.resources.settings_home_continue
import dev.jdtech.jellyfin.desktop.resources.settings_home_continue_sub
import dev.jdtech.jellyfin.desktop.resources.settings_home_latest
import dev.jdtech.jellyfin.desktop.resources.settings_home_latest_sub
import dev.jdtech.jellyfin.desktop.resources.settings_home_next_up
import dev.jdtech.jellyfin.desktop.resources.settings_home_next_up_sub
import dev.jdtech.jellyfin.desktop.resources.settings_home_suggestions
import dev.jdtech.jellyfin.desktop.resources.settings_home_suggestions_sub
import dev.jdtech.jellyfin.desktop.resources.settings_image_cache
import dev.jdtech.jellyfin.desktop.resources.settings_image_cache_size
import dev.jdtech.jellyfin.desktop.resources.settings_image_cache_sub
import dev.jdtech.jellyfin.desktop.resources.settings_lang_de
import dev.jdtech.jellyfin.desktop.resources.settings_lang_default
import dev.jdtech.jellyfin.desktop.resources.settings_lang_en
import dev.jdtech.jellyfin.desktop.resources.settings_lang_es
import dev.jdtech.jellyfin.desktop.resources.settings_lang_fr
import dev.jdtech.jellyfin.desktop.resources.settings_lang_it
import dev.jdtech.jellyfin.desktop.resources.settings_lang_ja
import dev.jdtech.jellyfin.desktop.resources.settings_lang_ko
import dev.jdtech.jellyfin.desktop.resources.settings_lang_pt
import dev.jdtech.jellyfin.desktop.resources.settings_lang_zh
import dev.jdtech.jellyfin.desktop.resources.settings_manage_servers
import dev.jdtech.jellyfin.desktop.resources.settings_manage_users
import dev.jdtech.jellyfin.desktop.resources.settings_max_bitrate
import dev.jdtech.jellyfin.desktop.resources.settings_mpv_hwdec
import dev.jdtech.jellyfin.desktop.resources.settings_mpv_hwdec_auto_copy
import dev.jdtech.jellyfin.desktop.resources.settings_mpv_hwdec_auto_safe
import dev.jdtech.jellyfin.desktop.resources.settings_mpv_hwdec_no
import dev.jdtech.jellyfin.desktop.resources.settings_no_matches
import dev.jdtech.jellyfin.desktop.resources.settings_open_logs_folder
import dev.jdtech.jellyfin.desktop.resources.settings_open_logs_folder_sub
import dev.jdtech.jellyfin.desktop.resources.settings_player_gestures
import dev.jdtech.jellyfin.desktop.resources.settings_player_gestures_sub
import dev.jdtech.jellyfin.desktop.resources.settings_profile_picker
import dev.jdtech.jellyfin.desktop.resources.settings_profile_picker_sub
import dev.jdtech.jellyfin.desktop.resources.settings_quality_1080p
import dev.jdtech.jellyfin.desktop.resources.settings_quality_480p
import dev.jdtech.jellyfin.desktop.resources.settings_quality_720p
import dev.jdtech.jellyfin.desktop.resources.settings_quality_auto
import dev.jdtech.jellyfin.desktop.resources.settings_quality_original
import dev.jdtech.jellyfin.desktop.resources.settings_remember_quality
import dev.jdtech.jellyfin.desktop.resources.settings_remember_quality_sub
import dev.jdtech.jellyfin.desktop.resources.settings_remember_speed
import dev.jdtech.jellyfin.desktop.resources.settings_remember_speed_sub
import dev.jdtech.jellyfin.desktop.resources.settings_request_timeout
import dev.jdtech.jellyfin.desktop.resources.settings_search_hint
import dev.jdtech.jellyfin.desktop.resources.settings_search_results
import dev.jdtech.jellyfin.desktop.resources.settings_seek_back
import dev.jdtech.jellyfin.desktop.resources.settings_seek_forward
import dev.jdtech.jellyfin.desktop.resources.settings_seg_action_auto
import dev.jdtech.jellyfin.desktop.resources.settings_seg_action_button
import dev.jdtech.jellyfin.desktop.resources.settings_seg_action_none
import dev.jdtech.jellyfin.desktop.resources.settings_seg_auto_mode
import dev.jdtech.jellyfin.desktop.resources.settings_seg_button_duration
import dev.jdtech.jellyfin.desktop.resources.settings_seg_commercial
import dev.jdtech.jellyfin.desktop.resources.settings_seg_intro
import dev.jdtech.jellyfin.desktop.resources.settings_seg_mode_always
import dev.jdtech.jellyfin.desktop.resources.settings_seg_mode_once
import dev.jdtech.jellyfin.desktop.resources.settings_seg_next_threshold
import dev.jdtech.jellyfin.desktop.resources.settings_seg_outro
import dev.jdtech.jellyfin.desktop.resources.settings_seg_preview
import dev.jdtech.jellyfin.desktop.resources.settings_seg_recap
import dev.jdtech.jellyfin.desktop.resources.settings_socket_timeout
import dev.jdtech.jellyfin.desktop.resources.settings_sp_auto_open
import dev.jdtech.jellyfin.desktop.resources.settings_sp_auto_open_sub
import dev.jdtech.jellyfin.desktop.resources.settings_sp_enable_correction
import dev.jdtech.jellyfin.desktop.resources.settings_sp_enable_correction_sub
import dev.jdtech.jellyfin.desktop.resources.settings_sp_extra_offset
import dev.jdtech.jellyfin.desktop.resources.settings_sp_skip_to_sync
import dev.jdtech.jellyfin.desktop.resources.settings_sp_skip_to_sync_sub
import dev.jdtech.jellyfin.desktop.resources.settings_sp_speed_to_sync
import dev.jdtech.jellyfin.desktop.resources.settings_sp_speed_to_sync_sub
import dev.jdtech.jellyfin.desktop.resources.settings_subtitle_lang
import dev.jdtech.jellyfin.desktop.resources.settings_theme_dark
import dev.jdtech.jellyfin.desktop.resources.settings_theme_label
import dev.jdtech.jellyfin.desktop.resources.settings_theme_light
import dev.jdtech.jellyfin.desktop.resources.settings_theme_system
import dev.jdtech.jellyfin.desktop.resources.settings_trickplay
import dev.jdtech.jellyfin.desktop.resources.settings_trickplay_sub
import dev.jdtech.jellyfin.desktop.resources.settings_tv_show_logos
import dev.jdtech.jellyfin.desktop.resources.settings_tv_show_logos_sub
import dev.jdtech.jellyfin.desktop.resources.settings_unit_gb
import dev.jdtech.jellyfin.desktop.resources.settings_unit_mb
import dev.jdtech.jellyfin.desktop.resources.settings_unit_mbps
import dev.jdtech.jellyfin.desktop.resources.settings_unit_ms
import dev.jdtech.jellyfin.desktop.resources.settings_unit_seconds
import dev.jdtech.jellyfin.desktop.resources.window_close
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.AppPreferences.SegmentAction
import dev.jdtech.jellyfin.settings.domain.Constants.MediaSegmentType
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMediaSegmentsAutoSkip
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerResizeMode
import dev.jdtech.jellyfin.settings.domain.Constants.Theme
import java.awt.Desktop
import java.io.File
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

enum class DesktopSettingsCategory(
    val groupRes: StringResource,
    val titleRes: StringResource,
    val subtitleRes: StringResource,
    val iconRes: DrawableResource,
) {
    APPEARANCE(
        Res.string.settings_group_interface,
        Res.string.settings_cat_interface,
        Res.string.settings_cat_interface_sub,
        Res.drawable.ic_sun,
    ),
    LANGUAGE(
        Res.string.settings_group_interface,
        Res.string.settings_cat_language,
        Res.string.settings_cat_language_sub,
        Res.drawable.ic_globe,
    ),
    PLAYER(
        Res.string.settings_group_playback,
        Res.string.settings_cat_player,
        Res.string.settings_cat_player_sub,
        Res.drawable.ic_play,
    ),
    SEGMENTS(
        Res.string.settings_group_playback,
        Res.string.settings_cat_segments,
        Res.string.settings_cat_segments_sub,
        Res.drawable.ic_sparkles,
    ),
    CAST(
        Res.string.settings_group_playback,
        Res.string.settings_cat_cast,
        Res.string.settings_cat_cast_sub,
        Res.drawable.ic_cast,
    ),
    SYNCPLAY(
        Res.string.settings_group_playback,
        Res.string.settings_cat_syncplay,
        Res.string.settings_cat_syncplay_sub,
        Res.drawable.ic_syncplay,
    ),
    DOWNLOADS(
        Res.string.settings_group_downloads_storage,
        Res.string.settings_cat_downloads,
        Res.string.settings_cat_downloads_sub,
        Res.drawable.ic_download,
    ),
    SERVERS(
        Res.string.settings_group_network,
        Res.string.settings_cat_servers,
        Res.string.settings_cat_servers_sub,
        Res.drawable.ic_server,
    ),
    ABOUT(
        Res.string.settings_group_about,
        Res.string.settings_cat_cache_about,
        Res.string.settings_cat_cache_about_sub,
        Res.drawable.ic_info,
    ),
}

private data class SettingEntry(
    val id: String,
    val category: DesktopSettingsCategory,
    val groupTitle: String,
    val title: String,
    val subtitle: String?,
    val keywords: String,
    val content: @Composable () -> Unit,
)

/**
 * Centered two-pane modal Settings dialog matching Android's M3 Expressive grouped cards
 * (`SettingsGroupCard`) with Metrolist-style live individual setting search across all categories.
 */
@Composable
fun DesktopSettingsModal(
    isOpen: Boolean,
    appPreferences: AppPreferences,
    downloadsDir: String,
    versionName: String,
    onManageServers: () -> Unit,
    onClose: () -> Unit,
    initialCategory: DesktopSettingsCategory = DesktopSettingsCategory.APPEARANCE,
    modifier: Modifier = Modifier,
    onManageUsers: () -> Unit = {},
    logsDir: String = "",
) {
    AnimatedVisibility(
        visible = isOpen,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize().zIndex(120f),
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClose,
                    ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier =
                    Modifier.padding(24.dp)
                        .widthIn(max = 980.dp)
                        .heightIn(max = 720.dp)
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                shape = CentralShapes.Dialog,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp,
            ) {
                DesktopSettingsContent(
                    appPreferences = appPreferences,
                    downloadsDir = downloadsDir,
                    versionName = versionName,
                    onManageServers = {
                        onClose()
                        onManageServers()
                    },
                    onManageUsers = {
                        onClose()
                        onManageUsers()
                    },
                    onClose = onClose,
                    initialCategory = initialCategory,
                    logsDir = logsDir,
                )
            }
        }
    }
}

@Composable
private fun DesktopSettingsContent(
    appPreferences: AppPreferences,
    downloadsDir: String,
    versionName: String,
    onManageServers: () -> Unit,
    onManageUsers: () -> Unit,
    onClose: () -> Unit,
    initialCategory: DesktopSettingsCategory,
    initialSearchQuery: String = "",
    logsDir: String = "",
) {
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var searchText by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }

    // Observe all persisted preferences reactively
    val themeValue by
        appPreferences.observe(appPreferences.theme).collectAsState(Theme.SYSTEM.name.lowercase())
    val homeSuggestions by
        appPreferences.observe(appPreferences.homeSuggestions).collectAsState(true)
    val homeContinueWatching by
        appPreferences.observe(appPreferences.homeContinueWatching).collectAsState(true)
    val homeNextUp by appPreferences.observe(appPreferences.homeNextUp).collectAsState(true)
    val homeLatest by appPreferences.observe(appPreferences.homeLatest).collectAsState(true)
    val tvShowLogos by appPreferences.observe(appPreferences.tvShowLogos).collectAsState(false)
    val displayExtraInfo by
        appPreferences.observe(appPreferences.displayExtraInfo).collectAsState(false)
    val hideSpoilers by
        appPreferences.observe(appPreferences.hideEpisodeSpoilers).collectAsState(false)
    val profilePicker by
        appPreferences.observe(appPreferences.showProfilePickerOnStartup).collectAsState(true)

    val audioLang by
        appPreferences.observe(appPreferences.preferredAudioLanguage).collectAsState(null)
    val subtitleLang by
        appPreferences.observe(appPreferences.preferredSubtitleLanguage).collectAsState(null)

    val resizeModeValue by
        appPreferences
            .observe(appPreferences.playerDefaultResizeMode)
            .collectAsState(PlayerResizeMode.FIT.name.lowercase())
    val autoPlayNext by
        appPreferences.observe(appPreferences.playerAutoplayNext).collectAsState(true)
    val rememberSpeed by
        appPreferences.observe(appPreferences.playerPlaybackSpeedRemember).collectAsState(false)
    val defaultSpeed by
        appPreferences.observe(appPreferences.playerPlaybackSpeed).collectAsState(1.0f)
    val dialogueClarity by
        appPreferences.observe(appPreferences.playerDialogueClarityDefault).collectAsState(false)
    val chapterMarkers by
        appPreferences.observe(appPreferences.playerChapterMarkers).collectAsState(true)
    val controlsTimeout by
        appPreferences.observe(appPreferences.playerControlsTimeout).collectAsState(4L)
    val seekBackMs by
        appPreferences.observe(appPreferences.playerSeekBackInc).collectAsState(5_000L)
    val seekForwardMs by
        appPreferences.observe(appPreferences.playerSeekForwardInc).collectAsState(15_000L)
    val playerGestures by appPreferences.observe(appPreferences.playerGestures).collectAsState(true)
    val playerTrickplay by
        appPreferences.observe(appPreferences.playerTrickplay).collectAsState(true)
    val mpvHwdec by
        appPreferences.observe(appPreferences.playerMpvHwdec).collectAsState("auto-copy")

    val autoSkipTypes by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsAutoSkipType)
            .collectAsState(emptySet())
    val skipButtonTypes by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsSkipButtonType)
            .collectAsState(
                setOf(MediaSegmentType.INTRO.name, MediaSegmentType.OUTRO.name),
            )
    val autoSkipMode by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsAutoSkipMode)
            .collectAsState(PlayerMediaSegmentsAutoSkip.ALWAYS.name.lowercase())
    val skipButtonDuration by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsSkipButtonDuration)
            .collectAsState(5L)
    val nextEpisodeThresholdMs by
        appPreferences
            .observe(appPreferences.playerMediaSegmentsNextEpisodeThreshold)
            .collectAsState(5_000L)

    val castEnabled by appPreferences.observe(appPreferences.castEnabled).collectAsState(true)
    val castMaxBitrateKbps by
        appPreferences.observe(appPreferences.castMaxBitrateKbps).collectAsState(120_000)
    val rememberQuality by
        appPreferences.observe(appPreferences.playerRememberQuality).collectAsState(false)
    val defaultQuality by
        appPreferences.observe(appPreferences.playerDefaultQuality).collectAsState("original")

    val spAutoOpen by
        appPreferences.observe(appPreferences.syncPlayAutoOpenPlayer).collectAsState(false)
    val spEnableCorrection by
        appPreferences.observe(appPreferences.syncPlayEnableSyncCorrection).collectAsState(true)
    val spSpeedToSync by
        appPreferences.observe(appPreferences.syncPlayEnableSpeedToSync).collectAsState(true)
    val spSkipToSync by
        appPreferences.observe(appPreferences.syncPlayEnableSkipToSync).collectAsState(true)
    val spExtraOffsetMs by
        appPreferences.observe(appPreferences.syncPlayExtraTimeOffsetMs).collectAsState(0L)

    val dlSmartNext by
        appPreferences.observe(appPreferences.smartDownloadNextEpisode).collectAsState(true)
    val dlSmartCount by
        appPreferences.observe(appPreferences.smartDownloadNextEpisodesCount).collectAsState(3)
    val dlStorageLimitGb by
        appPreferences.observe(appPreferences.smartDownloadStorageLimitGb).collectAsState(20)
    val dlAutoDelete by
        appPreferences.observe(appPreferences.autoDeleteWatched).collectAsState(false)
    val dlAskPreset by
        appPreferences.observe(appPreferences.askPresetBeforeDownload).collectAsState(true)
    val dlMaxConcurrent by
        appPreferences.observe(appPreferences.maxConcurrentDownloads).collectAsState(1)

    val customDeviceName by
        appPreferences.observe(appPreferences.customDeviceName).collectAsState("")
    val requestTimeoutMs by
        appPreferences.observe(appPreferences.requestTimeout).collectAsState(30_000L)
    val connectTimeoutMs by
        appPreferences.observe(appPreferences.connectTimeout).collectAsState(6_000L)
    val socketTimeoutMs by
        appPreferences.observe(appPreferences.socketTimeout).collectAsState(10_000L)

    val imageCacheEnabled by appPreferences.observe(appPreferences.imageCache).collectAsState(true)
    val imageCacheSizeMb by appPreferences.observe(appPreferences.imageCacheSize).collectAsState(20)

    // Resolved category & group labels for search indexing
    val catTitles = DesktopSettingsCategory.entries.associateWith { stringResource(it.titleRes) }
    val catSubtitles =
        DesktopSettingsCategory.entries.associateWith { stringResource(it.subtitleRes) }

    val groupAppearance = stringResource(Res.string.settings_group_appearance)
    val groupHome = stringResource(Res.string.settings_group_home)
    val groupGeneral = stringResource(Res.string.settings_group_general)
    val groupProfiles = stringResource(Res.string.settings_group_profiles)
    val groupPlayback = stringResource(Res.string.settings_group_playback)
    val groupSeeking = stringResource(Res.string.settings_group_seeking)
    val groupMpv = stringResource(Res.string.settings_group_mpv)
    val groupSegmentActions = stringResource(Res.string.settings_group_segment_actions)
    val groupSegments = stringResource(Res.string.settings_group_segments)
    val groupTranscoding = stringResource(Res.string.settings_group_transcoding)
    val groupSyncPlayCorrection = stringResource(Res.string.settings_group_syncplay_correction)
    val groupDlStorage = stringResource(Res.string.settings_group_downloads_storage)
    val groupDlSmart = stringResource(Res.string.settings_group_downloads_smart)
    val groupNetwork = stringResource(Res.string.settings_group_network)
    val groupTimeouts = stringResource(Res.string.settings_group_timeouts)
    val groupCache = stringResource(Res.string.settings_group_cache)
    val groupAbout = stringResource(Res.string.settings_group_about)

    val langOptions: List<Pair<String?, String>> =
        listOf(
            null to stringResource(Res.string.settings_lang_default),
            "eng" to stringResource(Res.string.settings_lang_en),
            "ita" to stringResource(Res.string.settings_lang_it),
            "spa" to stringResource(Res.string.settings_lang_es),
            "fra" to stringResource(Res.string.settings_lang_fr),
            "deu" to stringResource(Res.string.settings_lang_de),
            "por" to stringResource(Res.string.settings_lang_pt),
            "jpn" to stringResource(Res.string.settings_lang_ja),
            "kor" to stringResource(Res.string.settings_lang_ko),
            "zho" to stringResource(Res.string.settings_lang_zh),
        )

    val segActionOptions: List<Pair<SegmentAction, String>> =
        listOf(
            SegmentAction.NONE to stringResource(Res.string.settings_seg_action_none),
            SegmentAction.SHOW_BUTTON to stringResource(Res.string.settings_seg_action_button),
            SegmentAction.AUTO_SKIP to stringResource(Res.string.settings_seg_action_auto),
        )

    fun currentSegmentAction(type: MediaSegmentType): SegmentAction =
        when {
            autoSkipTypes.contains(type.name) -> SegmentAction.AUTO_SKIP
            skipButtonTypes.contains(type.name) -> SegmentAction.SHOW_BUTTON
            else -> SegmentAction.NONE
        }

    // Complete indexed registry of all individual settings
    val themeTitle = stringResource(Res.string.settings_theme_label)
    val themeSystem = stringResource(Res.string.settings_theme_system)
    val themeLight = stringResource(Res.string.settings_theme_light)
    val themeDark = stringResource(Res.string.settings_theme_dark)
    val homeSuggestionsTitle = stringResource(Res.string.settings_home_suggestions)
    val homeSuggestionsSub = stringResource(Res.string.settings_home_suggestions_sub)
    val homeContinueTitle = stringResource(Res.string.settings_home_continue)
    val homeContinueSub = stringResource(Res.string.settings_home_continue_sub)
    val homeNextUpTitle = stringResource(Res.string.settings_home_next_up)
    val homeNextUpSub = stringResource(Res.string.settings_home_next_up_sub)
    val homeLatestTitle = stringResource(Res.string.settings_home_latest)
    val homeLatestSub = stringResource(Res.string.settings_home_latest_sub)
    val showLogosTitle = stringResource(Res.string.settings_tv_show_logos)
    val showLogosSub = stringResource(Res.string.settings_tv_show_logos_sub)
    val extraInfoTitle = stringResource(Res.string.settings_extra_info)
    val extraInfoSub = stringResource(Res.string.settings_extra_info_sub)
    val hideSpoilersTitle = stringResource(Res.string.settings_hide_spoilers)
    val hideSpoilersSub = stringResource(Res.string.settings_hide_spoilers_sub)
    val profilePickerTitle = stringResource(Res.string.settings_profile_picker)
    val profilePickerSub = stringResource(Res.string.settings_profile_picker_sub)

    val audioLangTitle = stringResource(Res.string.settings_audio_lang)
    val subtitleLangTitle = stringResource(Res.string.settings_subtitle_lang)

    val resizeTitle = stringResource(Res.string.settings_default_resize)
    val aspectFit = stringResource(Res.string.player_aspect_fit)
    val aspectCrop = stringResource(Res.string.player_aspect_crop)
    val aspectStretch = stringResource(Res.string.player_aspect_stretch)
    val autoPlayTitle = stringResource(Res.string.settings_auto_play_next)
    val autoPlaySub = stringResource(Res.string.settings_auto_play_next_sub)
    val rememberSpeedTitle = stringResource(Res.string.settings_remember_speed)
    val rememberSpeedSub = stringResource(Res.string.settings_remember_speed_sub)
    val defaultSpeedTitle = stringResource(Res.string.settings_default_speed)
    val dialogueTitle = stringResource(Res.string.settings_dialogue_clarity)
    val dialogueSub = stringResource(Res.string.settings_dialogue_clarity_sub)
    val chapterMarkersTitle = stringResource(Res.string.settings_chapter_markers)
    val chapterMarkersSub = stringResource(Res.string.settings_chapter_markers_sub)
    val controlsTimeoutTitle = stringResource(Res.string.settings_controls_timeout)
    val seekBackTitle = stringResource(Res.string.settings_seek_back)
    val seekForwardTitle = stringResource(Res.string.settings_seek_forward)
    val gesturesTitle = stringResource(Res.string.settings_player_gestures)
    val gesturesSub = stringResource(Res.string.settings_player_gestures_sub)
    val trickplayTitle = stringResource(Res.string.settings_trickplay)
    val trickplaySub = stringResource(Res.string.settings_trickplay_sub)
    val mpvHwdecTitle = stringResource(Res.string.settings_mpv_hwdec)
    val hwdecAutoCopy = stringResource(Res.string.settings_mpv_hwdec_auto_copy)
    val hwdecAutoSafe = stringResource(Res.string.settings_mpv_hwdec_auto_safe)
    val hwdecNo = stringResource(Res.string.settings_mpv_hwdec_no)

    val segIntroTitle = stringResource(Res.string.settings_seg_intro)
    val segOutroTitle = stringResource(Res.string.settings_seg_outro)
    val segRecapTitle = stringResource(Res.string.settings_seg_recap)
    val segPreviewTitle = stringResource(Res.string.settings_seg_preview)
    val segCommercialTitle = stringResource(Res.string.settings_seg_commercial)
    val segAutoModeTitle = stringResource(Res.string.settings_seg_auto_mode)
    val segModeAlways = stringResource(Res.string.settings_seg_mode_always)
    val segModeOnce = stringResource(Res.string.settings_seg_mode_once)
    val segBtnDurTitle = stringResource(Res.string.settings_seg_button_duration)
    val segNextThresholdTitle = stringResource(Res.string.settings_seg_next_threshold)

    val castEnabledTitle = stringResource(Res.string.settings_cast_enabled)
    val castEnabledSub = stringResource(Res.string.settings_cast_enabled_sub)
    val maxBitrateTitle = stringResource(Res.string.settings_max_bitrate)
    val rememberQualityTitle = stringResource(Res.string.settings_remember_quality)
    val rememberQualitySub = stringResource(Res.string.settings_remember_quality_sub)
    val defaultQualityTitle = stringResource(Res.string.settings_default_quality)
    val qualityOriginal = stringResource(Res.string.settings_quality_original)
    val qualityAuto = stringResource(Res.string.settings_quality_auto)
    val quality1080p = stringResource(Res.string.settings_quality_1080p)
    val quality720p = stringResource(Res.string.settings_quality_720p)
    val quality480p = stringResource(Res.string.settings_quality_480p)

    val spAutoOpenTitle = stringResource(Res.string.settings_sp_auto_open)
    val spAutoOpenSub = stringResource(Res.string.settings_sp_auto_open_sub)
    val spCorrectionTitle = stringResource(Res.string.settings_sp_enable_correction)
    val spCorrectionSub = stringResource(Res.string.settings_sp_enable_correction_sub)
    val spSpeedTitle = stringResource(Res.string.settings_sp_speed_to_sync)
    val spSpeedSub = stringResource(Res.string.settings_sp_speed_to_sync_sub)
    val spSkipTitle = stringResource(Res.string.settings_sp_skip_to_sync)
    val spSkipSub = stringResource(Res.string.settings_sp_skip_to_sync_sub)
    val spOffsetTitle = stringResource(Res.string.settings_sp_extra_offset)

    val downloadsDirTitle = stringResource(Res.string.settings_downloads_dir)
    val dlSmartNextTitle = stringResource(Res.string.settings_dl_smart_next)
    val dlSmartNextSub = stringResource(Res.string.settings_dl_smart_next_sub)
    val dlSmartCountTitle = stringResource(Res.string.settings_dl_smart_count)
    val dlStorageLimitTitle = stringResource(Res.string.settings_dl_storage_limit)
    val dlAutoDeleteTitle = stringResource(Res.string.settings_dl_auto_delete)
    val dlAutoDeleteSub = stringResource(Res.string.settings_dl_auto_delete_sub)
    val dlAskPresetTitle = stringResource(Res.string.settings_dl_ask_preset)
    val dlAskPresetSub = stringResource(Res.string.settings_dl_ask_preset_sub)
    val dlMaxConcurrentTitle = stringResource(Res.string.settings_dl_max_concurrent)

    val manageServersTitle = stringResource(Res.string.settings_manage_servers)
    val manageUsersTitle = stringResource(Res.string.settings_manage_users)
    val deviceNameTitle = stringResource(Res.string.settings_custom_device_name)
    val deviceNameSub = stringResource(Res.string.settings_custom_device_name_sub)
    val requestTimeoutTitle = stringResource(Res.string.settings_request_timeout)
    val connectTimeoutTitle = stringResource(Res.string.settings_connect_timeout)
    val socketTimeoutTitle = stringResource(Res.string.settings_socket_timeout)

    val imageCacheTitle = stringResource(Res.string.settings_image_cache)
    val imageCacheSub = stringResource(Res.string.settings_image_cache_sub)
    val imageCacheSizeTitle = stringResource(Res.string.settings_image_cache_size)
    val versionText = stringResource(Res.string.settings_about_version, versionName)
    val aboutDesc = stringResource(Res.string.settings_about_desc)
    val openLogsFolderTitle = stringResource(Res.string.settings_open_logs_folder)
    val openLogsFolderSub = stringResource(Res.string.settings_open_logs_folder_sub)

    val allEntries: List<SettingEntry> =
        listOf(
            // INTERFACE
            SettingEntry(
                id = "theme",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupAppearance,
                title = themeTitle,
                subtitle = null,
                keywords = "theme dark light system mode color appearance",
            ) {
                SettingsDropdownRow(
                    label = themeTitle,
                    selectedValue =
                        when (themeValue) {
                            Theme.LIGHT.name.lowercase() -> themeLight
                            Theme.DARK.name.lowercase() -> themeDark
                            else -> themeSystem
                        },
                    options =
                        listOf(
                            Theme.SYSTEM.name.lowercase() to themeSystem,
                            Theme.LIGHT.name.lowercase() to themeLight,
                            Theme.DARK.name.lowercase() to themeDark,
                        ),
                    onSelect = { appPreferences.setValue(appPreferences.theme, it) },
                )
            },
            SettingEntry(
                id = "home_suggestions",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupHome,
                title = homeSuggestionsTitle,
                subtitle = homeSuggestionsSub,
                keywords = "home hero carousel featured banner suggestions",
            ) {
                SettingsSwitchRow(
                    title = homeSuggestionsTitle,
                    subtitle = homeSuggestionsSub,
                    checked = homeSuggestions,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.homeSuggestions, it)
                    },
                )
            },
            SettingEntry(
                id = "home_continue",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupHome,
                title = homeContinueTitle,
                subtitle = homeContinueSub,
                keywords = "home continue watching resume progress",
            ) {
                SettingsSwitchRow(
                    title = homeContinueTitle,
                    subtitle = homeContinueSub,
                    checked = homeContinueWatching,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.homeContinueWatching, it)
                    },
                )
            },
            SettingEntry(
                id = "home_next_up",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupHome,
                title = homeNextUpTitle,
                subtitle = homeNextUpSub,
                keywords = "home next up episode series",
            ) {
                SettingsSwitchRow(
                    title = homeNextUpTitle,
                    subtitle = homeNextUpSub,
                    checked = homeNextUp,
                    onCheckedChange = { appPreferences.setValue(appPreferences.homeNextUp, it) },
                )
            },
            SettingEntry(
                id = "home_latest",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupHome,
                title = homeLatestTitle,
                subtitle = homeLatestSub,
                keywords = "home latest recently added media library",
            ) {
                SettingsSwitchRow(
                    title = homeLatestTitle,
                    subtitle = homeLatestSub,
                    checked = homeLatest,
                    onCheckedChange = { appPreferences.setValue(appPreferences.homeLatest, it) },
                )
            },
            SettingEntry(
                id = "tv_show_logos",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupGeneral,
                title = showLogosTitle,
                subtitle = showLogosSub,
                keywords = "logo title image transparent branding",
            ) {
                SettingsSwitchRow(
                    title = showLogosTitle,
                    subtitle = showLogosSub,
                    checked = tvShowLogos,
                    onCheckedChange = { appPreferences.setValue(appPreferences.tvShowLogos, it) },
                )
            },
            SettingEntry(
                id = "extra_info",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupGeneral,
                title = extraInfoTitle,
                subtitle = extraInfoSub,
                keywords = "codec badge technical extra info bitrate channel",
            ) {
                SettingsSwitchRow(
                    title = extraInfoTitle,
                    subtitle = extraInfoSub,
                    checked = displayExtraInfo,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.displayExtraInfo, it)
                    },
                )
            },
            SettingEntry(
                id = "hide_spoilers",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupGeneral,
                title = hideSpoilersTitle,
                subtitle = hideSpoilersSub,
                keywords = "spoilers blur unwatched episode thumbnail",
            ) {
                SettingsSwitchRow(
                    title = hideSpoilersTitle,
                    subtitle = hideSpoilersSub,
                    checked = hideSpoilers,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.hideEpisodeSpoilers, it)
                    },
                )
            },
            SettingEntry(
                id = "profile_picker",
                category = DesktopSettingsCategory.APPEARANCE,
                groupTitle = groupProfiles,
                title = profilePickerTitle,
                subtitle = profilePickerSub,
                keywords = "profile picker startup user account switch",
            ) {
                SettingsSwitchRow(
                    title = profilePickerTitle,
                    subtitle = profilePickerSub,
                    checked = profilePicker,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.showProfilePickerOnStartup, it)
                    },
                )
            },

            // LANGUAGE
            SettingEntry(
                id = "audio_lang",
                category = DesktopSettingsCategory.LANGUAGE,
                groupTitle = groupGeneral,
                title = audioLangTitle,
                subtitle = null,
                keywords = "audio language sound track dub default",
            ) {
                SettingsDropdownRow(
                    label = audioLangTitle,
                    selectedValue =
                        langOptions.firstOrNull { it.first == audioLang }?.second
                            ?: langOptions.first().second,
                    options = langOptions,
                    onSelect = {
                        appPreferences.setValue(appPreferences.preferredAudioLanguage, it)
                    },
                )
            },
            SettingEntry(
                id = "subtitle_lang",
                category = DesktopSettingsCategory.LANGUAGE,
                groupTitle = groupGeneral,
                title = subtitleLangTitle,
                subtitle = null,
                keywords = "subtitle language captions text default cc",
            ) {
                SettingsDropdownRow(
                    label = subtitleLangTitle,
                    selectedValue =
                        langOptions.firstOrNull { it.first == subtitleLang }?.second
                            ?: langOptions.first().second,
                    options = langOptions,
                    onSelect = {
                        appPreferences.setValue(appPreferences.preferredSubtitleLanguage, it)
                    },
                )
            },

            // PLAYER & AUDIO
            SettingEntry(
                id = "default_resize",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupPlayback,
                title = resizeTitle,
                subtitle = null,
                keywords = "aspect ratio resize fit crop zoom stretch fill",
            ) {
                SettingsDropdownRow(
                    label = resizeTitle,
                    selectedValue =
                        when (resizeModeValue) {
                            PlayerResizeMode.ZOOM.name.lowercase() -> aspectCrop
                            PlayerResizeMode.FILL.name.lowercase() -> aspectStretch
                            else -> aspectFit
                        },
                    options =
                        listOf(
                            PlayerResizeMode.FIT.name.lowercase() to aspectFit,
                            PlayerResizeMode.ZOOM.name.lowercase() to aspectCrop,
                            PlayerResizeMode.FILL.name.lowercase() to aspectStretch,
                        ),
                    onSelect = {
                        appPreferences.setValue(appPreferences.playerDefaultResizeMode, it)
                    },
                )
            },
            SettingEntry(
                id = "auto_play_next",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupPlayback,
                title = autoPlayTitle,
                subtitle = autoPlaySub,
                keywords = "autoplay next episode queue advance",
            ) {
                SettingsSwitchRow(
                    title = autoPlayTitle,
                    subtitle = autoPlaySub,
                    checked = autoPlayNext,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.playerAutoplayNext, it)
                    },
                )
            },
            SettingEntry(
                id = "remember_speed",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupPlayback,
                title = rememberSpeedTitle,
                subtitle = rememberSpeedSub,
                keywords = "remember playback speed rate keep",
            ) {
                SettingsSwitchRow(
                    title = rememberSpeedTitle,
                    subtitle = rememberSpeedSub,
                    checked = rememberSpeed,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.playerPlaybackSpeedRemember, it)
                    },
                )
            },
            SettingEntry(
                id = "default_speed",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupPlayback,
                title = defaultSpeedTitle,
                subtitle = null,
                keywords = "playback speed rate fast slow 1x 1.5x 2x",
            ) {
                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                val speedDisplay =
                    stringResource(
                        Res.string.player_speed_format,
                        "%.2f".format(defaultSpeed).trimEnd('0').trimEnd('.'),
                    )
                SettingsDropdownRow(
                    label = defaultSpeedTitle,
                    selectedValue = speedDisplay,
                    options =
                        speeds.map { spd ->
                            spd to
                                stringResource(
                                    Res.string.player_speed_format,
                                    "%.2f".format(spd).trimEnd('0').trimEnd('.'),
                                )
                        },
                    onSelect = {
                        appPreferences.setValue(appPreferences.playerPlaybackSpeed, it)
                    },
                )
            },
            SettingEntry(
                id = "dialogue_boost",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupPlayback,
                title = dialogueTitle,
                subtitle = dialogueSub,
                keywords = "dialogue boost voice clarity speech audio eq compressor",
            ) {
                SettingsSwitchRow(
                    title = dialogueTitle,
                    subtitle = dialogueSub,
                    checked = dialogueClarity,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.playerDialogueClarityDefault, it)
                    },
                )
            },
            SettingEntry(
                id = "chapter_markers",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupPlayback,
                title = chapterMarkersTitle,
                subtitle = chapterMarkersSub,
                keywords = "chapter markers seekbar timeline slices",
            ) {
                SettingsSwitchRow(
                    title = chapterMarkersTitle,
                    subtitle = chapterMarkersSub,
                    checked = chapterMarkers,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.playerChapterMarkers, it)
                    },
                )
            },
            SettingEntry(
                id = "controls_timeout",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupPlayback,
                title = controlsTimeoutTitle,
                subtitle = null,
                keywords = "controls timeout hide osd seconds",
            ) {
                SettingsStepperRow(
                    label = controlsTimeoutTitle,
                    valueText = stringResource(Res.string.settings_unit_seconds, controlsTimeout),
                    canDecrement = controlsTimeout > 2L,
                    canIncrement = controlsTimeout < 15L,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.playerControlsTimeout,
                            (controlsTimeout - 1L).coerceAtLeast(2L),
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.playerControlsTimeout,
                            (controlsTimeout + 1L).coerceAtMost(15L),
                        )
                    },
                )
            },
            SettingEntry(
                id = "seek_back",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupSeeking,
                title = seekBackTitle,
                subtitle = null,
                keywords = "seek back rewind jump duration seconds",
            ) {
                SettingsDropdownRow(
                    label = seekBackTitle,
                    selectedValue =
                        stringResource(Res.string.settings_unit_seconds, seekBackMs / 1000L),
                    options =
                        listOf(5_000L, 10_000L, 15_000L, 20_000L, 30_000L).map {
                            it to stringResource(Res.string.settings_unit_seconds, it / 1000L)
                        },
                    onSelect = { appPreferences.setValue(appPreferences.playerSeekBackInc, it) },
                )
            },
            SettingEntry(
                id = "seek_forward",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupSeeking,
                title = seekForwardTitle,
                subtitle = null,
                keywords = "seek forward fast jump duration seconds",
            ) {
                SettingsDropdownRow(
                    label = seekForwardTitle,
                    selectedValue =
                        stringResource(Res.string.settings_unit_seconds, seekForwardMs / 1000L),
                    options =
                        listOf(5_000L, 10_000L, 15_000L, 20_000L, 30_000L).map {
                            it to stringResource(Res.string.settings_unit_seconds, it / 1000L)
                        },
                    onSelect = {
                        appPreferences.setValue(appPreferences.playerSeekForwardInc, it)
                    },
                )
            },
            SettingEntry(
                id = "player_gestures",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupSeeking,
                title = gesturesTitle,
                subtitle = gesturesSub,
                keywords = "gestures pointer mouse scroll double click swipe touch",
            ) {
                SettingsSwitchRow(
                    title = gesturesTitle,
                    subtitle = gesturesSub,
                    checked = playerGestures,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.playerGestures, it)
                    },
                )
            },
            SettingEntry(
                id = "trickplay",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupSeeking,
                title = trickplayTitle,
                subtitle = trickplaySub,
                keywords = "trickplay preview thumbnail scrub timeline",
            ) {
                SettingsSwitchRow(
                    title = trickplayTitle,
                    subtitle = trickplaySub,
                    checked = playerTrickplay,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.playerTrickplay, it)
                    },
                )
            },
            SettingEntry(
                id = "mpv_hwdec",
                category = DesktopSettingsCategory.PLAYER,
                groupTitle = groupMpv,
                title = mpvHwdecTitle,
                subtitle = null,
                keywords = "mpv libmpv hardware decoding hwdec gpu vaapi dxva nvdec software",
            ) {
                SettingsDropdownRow(
                    label = mpvHwdecTitle,
                    selectedValue =
                        when (mpvHwdec) {
                            "auto-safe" -> hwdecAutoSafe
                            "no" -> hwdecNo
                            else -> hwdecAutoCopy
                        },
                    options =
                        listOf(
                            "auto-copy" to hwdecAutoCopy,
                            "auto-safe" to hwdecAutoSafe,
                            "no" to hwdecNo,
                        ),
                    onSelect = { appPreferences.setValue(appPreferences.playerMpvHwdec, it) },
                )
            },

            // MEDIA SEGMENTS
            SettingEntry(
                id = "seg_intro",
                category = DesktopSettingsCategory.SEGMENTS,
                groupTitle = groupSegmentActions,
                title = segIntroTitle,
                subtitle = null,
                keywords = "segment intro skip button auto opening",
            ) {
                val act = currentSegmentAction(MediaSegmentType.INTRO)
                SettingsDropdownRow(
                    label = segIntroTitle,
                    selectedValue = segActionOptions.first { it.first == act }.second,
                    options = segActionOptions,
                    onSelect = {
                        appPreferences.setSegmentAction(MediaSegmentType.INTRO.name, it)
                    },
                )
            },
            SettingEntry(
                id = "seg_outro",
                category = DesktopSettingsCategory.SEGMENTS,
                groupTitle = groupSegmentActions,
                title = segOutroTitle,
                subtitle = null,
                keywords = "segment outro credits skip button auto ending",
            ) {
                val act = currentSegmentAction(MediaSegmentType.OUTRO)
                SettingsDropdownRow(
                    label = segOutroTitle,
                    selectedValue = segActionOptions.first { it.first == act }.second,
                    options = segActionOptions,
                    onSelect = {
                        appPreferences.setSegmentAction(MediaSegmentType.OUTRO.name, it)
                    },
                )
            },
            SettingEntry(
                id = "seg_recap",
                category = DesktopSettingsCategory.SEGMENTS,
                groupTitle = groupSegmentActions,
                title = segRecapTitle,
                subtitle = null,
                keywords = "segment recap skip previously",
            ) {
                val act = currentSegmentAction(MediaSegmentType.RECAP)
                SettingsDropdownRow(
                    label = segRecapTitle,
                    selectedValue = segActionOptions.first { it.first == act }.second,
                    options = segActionOptions,
                    onSelect = {
                        appPreferences.setSegmentAction(MediaSegmentType.RECAP.name, it)
                    },
                )
            },
            SettingEntry(
                id = "seg_preview",
                category = DesktopSettingsCategory.SEGMENTS,
                groupTitle = groupSegmentActions,
                title = segPreviewTitle,
                subtitle = null,
                keywords = "segment preview trailer skip",
            ) {
                val act = currentSegmentAction(MediaSegmentType.PREVIEW)
                SettingsDropdownRow(
                    label = segPreviewTitle,
                    selectedValue = segActionOptions.first { it.first == act }.second,
                    options = segActionOptions,
                    onSelect = {
                        appPreferences.setSegmentAction(MediaSegmentType.PREVIEW.name, it)
                    },
                )
            },
            SettingEntry(
                id = "seg_commercial",
                category = DesktopSettingsCategory.SEGMENTS,
                groupTitle = groupSegmentActions,
                title = segCommercialTitle,
                subtitle = null,
                keywords = "segment commercial ad skip",
            ) {
                val act = currentSegmentAction(MediaSegmentType.COMMERCIAL)
                SettingsDropdownRow(
                    label = segCommercialTitle,
                    selectedValue = segActionOptions.first { it.first == act }.second,
                    options = segActionOptions,
                    onSelect = {
                        appPreferences.setSegmentAction(MediaSegmentType.COMMERCIAL.name, it)
                    },
                )
            },
            SettingEntry(
                id = "seg_auto_mode",
                category = DesktopSettingsCategory.SEGMENTS,
                groupTitle = groupSegments,
                title = segAutoModeTitle,
                subtitle = null,
                keywords = "segment auto skip mode always first time once",
            ) {
                SettingsDropdownRow(
                    label = segAutoModeTitle,
                    selectedValue =
                        if (autoSkipMode == PlayerMediaSegmentsAutoSkip.PIP.name.lowercase())
                            segModeOnce
                        else segModeAlways,
                    options =
                        listOf(
                            PlayerMediaSegmentsAutoSkip.ALWAYS.name.lowercase() to segModeAlways,
                            PlayerMediaSegmentsAutoSkip.PIP.name.lowercase() to segModeOnce,
                        ),
                    onSelect = {
                        appPreferences.setValue(
                            appPreferences.playerMediaSegmentsAutoSkipMode,
                            it,
                        )
                    },
                )
            },
            SettingEntry(
                id = "seg_btn_duration",
                category = DesktopSettingsCategory.SEGMENTS,
                groupTitle = groupSegments,
                title = segBtnDurTitle,
                subtitle = null,
                keywords = "segment skip button timeout duration seconds",
            ) {
                SettingsStepperRow(
                    label = segBtnDurTitle,
                    valueText =
                        stringResource(Res.string.settings_unit_seconds, skipButtonDuration),
                    canDecrement = skipButtonDuration > 3L,
                    canIncrement = skipButtonDuration < 15L,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.playerMediaSegmentsSkipButtonDuration,
                            (skipButtonDuration - 1L).coerceAtLeast(3L),
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.playerMediaSegmentsSkipButtonDuration,
                            (skipButtonDuration + 1L).coerceAtMost(15L),
                        )
                    },
                )
            },
            SettingEntry(
                id = "seg_next_threshold",
                category = DesktopSettingsCategory.SEGMENTS,
                groupTitle = groupSegments,
                title = segNextThresholdTitle,
                subtitle = null,
                keywords = "segment next episode threshold seconds credits",
            ) {
                val secs = nextEpisodeThresholdMs / 1000L
                SettingsStepperRow(
                    label = segNextThresholdTitle,
                    valueText = stringResource(Res.string.settings_unit_seconds, secs),
                    canDecrement = secs > 1L,
                    canIncrement = secs < 15L,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.playerMediaSegmentsNextEpisodeThreshold,
                            ((secs - 1L).coerceAtLeast(1L)) * 1000L,
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.playerMediaSegmentsNextEpisodeThreshold,
                            ((secs + 1L).coerceAtMost(15L)) * 1000L,
                        )
                    },
                )
            },

            // CAST & TRANSCODING
            SettingEntry(
                id = "cast_enabled",
                category = DesktopSettingsCategory.CAST,
                groupTitle = groupTranscoding,
                title = castEnabledTitle,
                subtitle = castEnabledSub,
                keywords = "cast remote device discovery session chromecast",
            ) {
                SettingsSwitchRow(
                    title = castEnabledTitle,
                    subtitle = castEnabledSub,
                    checked = castEnabled,
                    onCheckedChange = { appPreferences.setValue(appPreferences.castEnabled, it) },
                )
            },
            SettingEntry(
                id = "max_bitrate",
                category = DesktopSettingsCategory.CAST,
                groupTitle = groupTranscoding,
                title = maxBitrateTitle,
                subtitle = null,
                keywords = "bitrate mbps transcoding streaming limit quality",
            ) {
                val options =
                    listOf(20_000, 40_000, 80_000, 120_000).map { kbps ->
                        kbps to stringResource(Res.string.settings_unit_mbps, kbps / 1000)
                    }
                SettingsDropdownRow(
                    label = maxBitrateTitle,
                    selectedValue =
                        stringResource(Res.string.settings_unit_mbps, castMaxBitrateKbps / 1000),
                    options = options,
                    onSelect = { appPreferences.setValue(appPreferences.castMaxBitrateKbps, it) },
                )
            },
            SettingEntry(
                id = "remember_quality",
                category = DesktopSettingsCategory.CAST,
                groupTitle = groupTranscoding,
                title = rememberQualityTitle,
                subtitle = rememberQualitySub,
                keywords = "remember quality resolution streaming transcoding",
            ) {
                SettingsSwitchRow(
                    title = rememberQualityTitle,
                    subtitle = rememberQualitySub,
                    checked = rememberQuality,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.playerRememberQuality, it)
                    },
                )
            },
            SettingEntry(
                id = "default_quality",
                category = DesktopSettingsCategory.CAST,
                groupTitle = groupTranscoding,
                title = defaultQualityTitle,
                subtitle = null,
                keywords = "default streaming quality original auto 1080p 720p 480p",
            ) {
                val qualityOptions =
                    listOf(
                        "original" to qualityOriginal,
                        "auto" to qualityAuto,
                        "1080p" to quality1080p,
                        "720p" to quality720p,
                        "480p" to quality480p,
                    )
                SettingsDropdownRow(
                    label = defaultQualityTitle,
                    selectedValue =
                        qualityOptions.firstOrNull { it.first == defaultQuality }?.second
                            ?: qualityOriginal,
                    options = qualityOptions,
                    onSelect = { appPreferences.setValue(appPreferences.playerDefaultQuality, it) },
                )
            },

            // SYNCPLAY
            SettingEntry(
                id = "sp_auto_open",
                category = DesktopSettingsCategory.SYNCPLAY,
                groupTitle = groupSyncPlayCorrection,
                title = spAutoOpenTitle,
                subtitle = spAutoOpenSub,
                keywords = "syncplay auto open player watch together group",
            ) {
                SettingsSwitchRow(
                    title = spAutoOpenTitle,
                    subtitle = spAutoOpenSub,
                    checked = spAutoOpen,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.syncPlayAutoOpenPlayer, it)
                    },
                )
            },
            SettingEntry(
                id = "sp_correction",
                category = DesktopSettingsCategory.SYNCPLAY,
                groupTitle = groupSyncPlayCorrection,
                title = spCorrectionTitle,
                subtitle = spCorrectionSub,
                keywords = "syncplay correction drift clock synchronize",
            ) {
                SettingsSwitchRow(
                    title = spCorrectionTitle,
                    subtitle = spCorrectionSub,
                    checked = spEnableCorrection,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.syncPlayEnableSyncCorrection, it)
                    },
                )
            },
            SettingEntry(
                id = "sp_speed_sync",
                category = DesktopSettingsCategory.SYNCPLAY,
                groupTitle = groupSyncPlayCorrection,
                title = spSpeedTitle,
                subtitle = spSpeedSub,
                keywords = "syncplay speed sync drift subtle",
            ) {
                SettingsSwitchRow(
                    title = spSpeedTitle,
                    subtitle = spSpeedSub,
                    checked = spSpeedToSync,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.syncPlayEnableSpeedToSync, it)
                    },
                )
            },
            SettingEntry(
                id = "sp_skip_sync",
                category = DesktopSettingsCategory.SYNCPLAY,
                groupTitle = groupSyncPlayCorrection,
                title = spSkipTitle,
                subtitle = spSkipSub,
                keywords = "syncplay skip seek threshold jump",
            ) {
                SettingsSwitchRow(
                    title = spSkipTitle,
                    subtitle = spSkipSub,
                    checked = spSkipToSync,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.syncPlayEnableSkipToSync, it)
                    },
                )
            },
            SettingEntry(
                id = "sp_offset",
                category = DesktopSettingsCategory.SYNCPLAY,
                groupTitle = groupSyncPlayCorrection,
                title = spOffsetTitle,
                subtitle = null,
                keywords = "syncplay offset delay ms milliseconds latency",
            ) {
                SettingsStepperRow(
                    label = spOffsetTitle,
                    valueText = stringResource(Res.string.settings_unit_ms, spExtraOffsetMs),
                    canDecrement = spExtraOffsetMs > -500L,
                    canIncrement = spExtraOffsetMs < 500L,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.syncPlayExtraTimeOffsetMs,
                            (spExtraOffsetMs - 25L).coerceAtLeast(-500L),
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.syncPlayExtraTimeOffsetMs,
                            (spExtraOffsetMs + 25L).coerceAtMost(500L),
                        )
                    },
                )
            },

            // DOWNLOADS
            SettingEntry(
                id = "downloads_dir",
                category = DesktopSettingsCategory.DOWNLOADS,
                groupTitle = groupDlStorage,
                title = downloadsDirTitle,
                subtitle = downloadsDir,
                keywords = "downloads folder path directory storage offline",
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = downloadsDirTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = downloadsDir,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            SettingEntry(
                id = "dl_max_concurrent",
                category = DesktopSettingsCategory.DOWNLOADS,
                groupTitle = groupDlStorage,
                title = dlMaxConcurrentTitle,
                subtitle = null,
                keywords = "downloads concurrent parallel simultaneous queue",
            ) {
                SettingsStepperRow(
                    label = dlMaxConcurrentTitle,
                    valueText = dlMaxConcurrent.toString(),
                    canDecrement = dlMaxConcurrent > 1,
                    canIncrement = dlMaxConcurrent < 5,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.maxConcurrentDownloads,
                            (dlMaxConcurrent - 1).coerceAtLeast(1),
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.maxConcurrentDownloads,
                            (dlMaxConcurrent + 1).coerceAtMost(5),
                        )
                    },
                )
            },
            SettingEntry(
                id = "dl_smart_next",
                category = DesktopSettingsCategory.DOWNLOADS,
                groupTitle = groupDlSmart,
                title = dlSmartNextTitle,
                subtitle = dlSmartNextSub,
                keywords = "smart download next episode automatic queue",
            ) {
                SettingsSwitchRow(
                    title = dlSmartNextTitle,
                    subtitle = dlSmartNextSub,
                    checked = dlSmartNext,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.smartDownloadNextEpisode, it)
                    },
                )
            },
            SettingEntry(
                id = "dl_smart_count",
                category = DesktopSettingsCategory.DOWNLOADS,
                groupTitle = groupDlSmart,
                title = dlSmartCountTitle,
                subtitle = null,
                keywords = "smart download count upcoming episodes number",
            ) {
                SettingsStepperRow(
                    label = dlSmartCountTitle,
                    valueText = dlSmartCount.toString(),
                    canDecrement = dlSmartCount > 1,
                    canIncrement = dlSmartCount < 10,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.smartDownloadNextEpisodesCount,
                            (dlSmartCount - 1).coerceAtLeast(1),
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.smartDownloadNextEpisodesCount,
                            (dlSmartCount + 1).coerceAtMost(10),
                        )
                    },
                )
            },
            SettingEntry(
                id = "dl_storage_limit",
                category = DesktopSettingsCategory.DOWNLOADS,
                groupTitle = groupDlSmart,
                title = dlStorageLimitTitle,
                subtitle = null,
                keywords = "smart download storage limit gb disk space quota",
            ) {
                SettingsStepperRow(
                    label = dlStorageLimitTitle,
                    valueText = stringResource(Res.string.settings_unit_gb, dlStorageLimitGb),
                    canDecrement = dlStorageLimitGb > 5,
                    canIncrement = dlStorageLimitGb < 100,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.smartDownloadStorageLimitGb,
                            (dlStorageLimitGb - 5).coerceAtLeast(5),
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.smartDownloadStorageLimitGb,
                            (dlStorageLimitGb + 5).coerceAtMost(100),
                        )
                    },
                )
            },
            SettingEntry(
                id = "dl_auto_delete",
                category = DesktopSettingsCategory.DOWNLOADS,
                groupTitle = groupDlSmart,
                title = dlAutoDeleteTitle,
                subtitle = dlAutoDeleteSub,
                keywords = "auto delete watched remove cleanup downloads",
            ) {
                SettingsSwitchRow(
                    title = dlAutoDeleteTitle,
                    subtitle = dlAutoDeleteSub,
                    checked = dlAutoDelete,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.autoDeleteWatched, it)
                    },
                )
            },
            SettingEntry(
                id = "dl_ask_preset",
                category = DesktopSettingsCategory.DOWNLOADS,
                groupTitle = groupDlSmart,
                title = dlAskPresetTitle,
                subtitle = dlAskPresetSub,
                keywords = "ask quality preset transcode download prompt",
            ) {
                SettingsSwitchRow(
                    title = dlAskPresetTitle,
                    subtitle = dlAskPresetSub,
                    checked = dlAskPreset,
                    onCheckedChange = {
                        appPreferences.setValue(appPreferences.askPresetBeforeDownload, it)
                    },
                )
            },

            // SERVERS & NETWORK
            SettingEntry(
                id = "manage_servers",
                category = DesktopSettingsCategory.SERVERS,
                groupTitle = groupNetwork,
                title = manageServersTitle,
                subtitle = catSubtitles[DesktopSettingsCategory.SERVERS],
                keywords = "servers address host connection manage add switch",
            ) {
                SettingsActionRow(
                    title = manageServersTitle,
                    buttonLabel = manageServersTitle,
                    onClick = onManageServers,
                )
            },
            SettingEntry(
                id = "manage_users",
                category = DesktopSettingsCategory.SERVERS,
                groupTitle = groupNetwork,
                title = manageUsersTitle,
                subtitle = null,
                keywords = "users accounts profiles switch manage login",
            ) {
                SettingsActionRow(
                    title = manageUsersTitle,
                    buttonLabel = manageUsersTitle,
                    onClick = onManageUsers,
                )
            },
            SettingEntry(
                id = "custom_device_name",
                category = DesktopSettingsCategory.SERVERS,
                groupTitle = groupNetwork,
                title = deviceNameTitle,
                subtitle = deviceNameSub,
                keywords = "device name hostname client jellyfin dashboard",
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = deviceNameTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = deviceNameSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = customDeviceName,
                        onValueChange = {
                            appPreferences.setValue(appPreferences.customDeviceName, it)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            SettingEntry(
                id = "request_timeout",
                category = DesktopSettingsCategory.SERVERS,
                groupTitle = groupTimeouts,
                title = requestTimeoutTitle,
                subtitle = null,
                keywords = "network request timeout seconds http",
            ) {
                val secs = requestTimeoutMs / 1000L
                SettingsStepperRow(
                    label = requestTimeoutTitle,
                    valueText = stringResource(Res.string.settings_unit_seconds, secs),
                    canDecrement = secs > 10L,
                    canIncrement = secs < 120L,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.requestTimeout,
                            ((secs - 5L).coerceAtLeast(10L)) * 1000L,
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.requestTimeout,
                            ((secs + 5L).coerceAtMost(120L)) * 1000L,
                        )
                    },
                )
            },
            SettingEntry(
                id = "connect_timeout",
                category = DesktopSettingsCategory.SERVERS,
                groupTitle = groupTimeouts,
                title = connectTimeoutTitle,
                subtitle = null,
                keywords = "network connect timeout seconds http",
            ) {
                val secs = connectTimeoutMs / 1000L
                SettingsStepperRow(
                    label = connectTimeoutTitle,
                    valueText = stringResource(Res.string.settings_unit_seconds, secs),
                    canDecrement = secs > 3L,
                    canIncrement = secs < 30L,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.connectTimeout,
                            ((secs - 1L).coerceAtLeast(3L)) * 1000L,
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.connectTimeout,
                            ((secs + 1L).coerceAtMost(30L)) * 1000L,
                        )
                    },
                )
            },
            SettingEntry(
                id = "socket_timeout",
                category = DesktopSettingsCategory.SERVERS,
                groupTitle = groupTimeouts,
                title = socketTimeoutTitle,
                subtitle = null,
                keywords = "network socket timeout seconds http",
            ) {
                val secs = socketTimeoutMs / 1000L
                SettingsStepperRow(
                    label = socketTimeoutTitle,
                    valueText = stringResource(Res.string.settings_unit_seconds, secs),
                    canDecrement = secs > 5L,
                    canIncrement = secs < 60L,
                    onDecrement = {
                        appPreferences.setValue(
                            appPreferences.socketTimeout,
                            ((secs - 5L).coerceAtLeast(5L)) * 1000L,
                        )
                    },
                    onIncrement = {
                        appPreferences.setValue(
                            appPreferences.socketTimeout,
                            ((secs + 5L).coerceAtMost(60L)) * 1000L,
                        )
                    },
                )
            },

            // CACHE & ABOUT
            SettingEntry(
                id = "image_cache",
                category = DesktopSettingsCategory.ABOUT,
                groupTitle = groupCache,
                title = imageCacheTitle,
                subtitle = imageCacheSub,
                keywords = "image cache disk poster backdrop storage coil",
            ) {
                SettingsSwitchRow(
                    title = imageCacheTitle,
                    subtitle = imageCacheSub,
                    checked = imageCacheEnabled,
                    onCheckedChange = { appPreferences.setValue(appPreferences.imageCache, it) },
                )
            },
            SettingEntry(
                id = "image_cache_size",
                category = DesktopSettingsCategory.ABOUT,
                groupTitle = groupCache,
                title = imageCacheSizeTitle,
                subtitle = null,
                keywords = "image cache size mb megabytes limit",
            ) {
                val options =
                    listOf(20, 50, 100, 250, 500).map { mb ->
                        mb to stringResource(Res.string.settings_unit_mb, mb)
                    }
                SettingsDropdownRow(
                    label = imageCacheSizeTitle,
                    selectedValue = stringResource(Res.string.settings_unit_mb, imageCacheSizeMb),
                    options = options,
                    onSelect = { appPreferences.setValue(appPreferences.imageCacheSize, it) },
                )
            },
            SettingEntry(
                id = "about_version",
                category = DesktopSettingsCategory.ABOUT,
                groupTitle = groupAbout,
                title = versionText,
                subtitle = aboutDesc,
                keywords = "about version build findroid jellyfin kmp desktop",
            ) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = versionText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = aboutDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            SettingEntry(
                id = "open_logs_folder",
                category = DesktopSettingsCategory.ABOUT,
                groupTitle = groupAbout,
                title = openLogsFolderTitle,
                subtitle = openLogsFolderSub,
                keywords = "logs folder diagnostic debug file crash support",
            ) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_logs),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = openLogsFolderTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = openLogsFolderSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            if (logsDir.isNotBlank()) {
                                val dir = File(logsDir).apply { mkdirs() }
                                runCatching {
                                    if (Desktop.isDesktopSupported()) {
                                        Desktop.getDesktop().open(dir)
                                        Logger.i(
                                            SETTINGS_LOG_TAG,
                                            "Opened logs directory: ${dir.absolutePath}",
                                        )
                                    } else {
                                        Logger.w(
                                            SETTINGS_LOG_TAG,
                                            "Desktop API is not supported; cannot open logs directory",
                                        )
                                    }
                                }
                                    .onFailure {
                                        Logger.w(
                                            SETTINGS_LOG_TAG,
                                            "Failed to open logs directory: ${dir.absolutePath}",
                                            it,
                                        )
                                    }
                            }
                        },
                        enabled = logsDir.isNotBlank(),
                        shape = CircleShape,
                    ) {
                        Text(openLogsFolderTitle)
                    }
                }
            },
        )

    // Metrolist-style live search filtering across every individual SettingEntry
    val trimmedQuery = searchText.trim().lowercase()
    val isSearching = trimmedQuery.isNotEmpty()
    val matchingEntries =
        if (!isSearching) emptyList()
        else {
            allEntries.filter { entry ->
                val catTitle = catTitles[entry.category].orEmpty()
                entry.title.lowercase().contains(trimmedQuery) ||
                    entry.subtitle.orEmpty().lowercase().contains(trimmedQuery) ||
                    entry.groupTitle.lowercase().contains(trimmedQuery) ||
                    catTitle.lowercase().contains(trimmedQuery) ||
                    entry.keywords.lowercase().contains(trimmedQuery)
            }
        }
    val matchCountsByCategory =
        if (isSearching) matchingEntries.groupingBy { it.category }.eachCount() else emptyMap()
    val sidebarCategories =
        if (isSearching)
            DesktopSettingsCategory.entries.filter { (matchCountsByCategory[it] ?: 0) > 0 }
        else DesktopSettingsCategory.entries

    Row(modifier = Modifier.fillMaxSize()) {
        // Left navigation pane
        Column(
            modifier =
                Modifier.width(290.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth().height(42.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_search),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchText.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.settings_search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            singleLine = true,
                            textStyle =
                                MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchText.isNotEmpty()) {
                        IconButton(
                            onClick = { searchText = "" },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_x),
                                contentDescription = stringResource(Res.string.window_close),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (sidebarCategories.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.settings_no_matches, searchText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    var lastGroup: StringResource? = null
                    sidebarCategories.forEach { cat ->
                        if (cat.groupRes != lastGroup) {
                            lastGroup = cat.groupRes
                            Text(
                                text = stringResource(cat.groupRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier =
                                    Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp),
                            )
                        }
                        val isSelected = !isSearching && selectedCategory == cat
                        val matchCount = matchCountsByCategory[cat]
                        Surface(
                            onClick = {
                                if (isSearching) searchText = ""
                                selectedCategory = cat
                            },
                            shape = RoundedCornerShape(16.dp),
                            color =
                                if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                else Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    painter = painterResource(cat.iconRes),
                                    contentDescription = null,
                                    tint =
                                        if (isSelected)
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = catTitles[cat].orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight =
                                            if (isSelected) FontWeight.SemiBold
                                            else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = catSubtitles[cat].orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (matchCount != null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = matchCount.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier =
                                                Modifier.padding(
                                                    horizontal = 8.dp,
                                                    vertical = 2.dp,
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right detail pane matching Android SettingsGroupCard styling
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text =
                            if (isSearching)
                                stringResource(
                                    Res.string.settings_search_results,
                                    matchingEntries.size,
                                )
                            else catTitles[selectedCategory].orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    IconButton(onClick = onClose) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_x),
                            contentDescription = stringResource(Res.string.window_close),
                        )
                    }
                }

                Column(
                    modifier =
                        Modifier.weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (isSearching) {
                        if (matchingEntries.isEmpty()) {
                            Surface(
                                shape = CentralShapes.GroupSingle,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text =
                                        stringResource(Res.string.settings_no_matches, searchText),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        } else {
                            val grouped = matchingEntries.groupBy {
                                "${catTitles[it.category].orEmpty()} • ${it.groupTitle}"
                            }
                            grouped.forEach { (header, entries) ->
                                SettingsGroupBlock(title = header, entries = entries)
                            }
                        }
                    } else {
                        val grouped =
                            allEntries
                                .filter { it.category == selectedCategory }
                                .groupBy { it.groupTitle }
                        grouped.forEach { (header, entries) ->
                            SettingsGroupBlock(title = header, entries = entries)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupBlock(
    title: String,
    entries: List<SettingEntry>,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            entries.forEachIndexed { index, entry ->
                Surface(
                    shape = CentralShapes.getGroupShape(index, entries.size),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    entry.content()
                }
                if (index < entries.lastIndex) {
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> SettingsDropdownRow(
    label: String,
    selectedValue: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable { expanded = true }
                .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = selectedValue,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    painter = painterResource(Res.drawable.ic_chevron_down),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (value, display) ->
                    DropdownMenuItem(
                        text = { Text(display) },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsStepperRow(
    label: String,
    valueText: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalIconButton(
                onClick = onDecrement,
                enabled = canDecrement,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_minus),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.widthIn(min = 52.dp),
                maxLines = 1,
            )
            FilledTonalIconButton(
                onClick = onIncrement,
                enabled = canIncrement,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_plus),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    buttonLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        OutlinedButton(onClick = onClick, shape = CircleShape) { Text(buttonLabel) }
    }
}

private const val SETTINGS_LOG_TAG = "DesktopSettings"

@Preview
@Composable
private fun DesktopSettingsModalPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(modifier = Modifier.size(960.dp, 680.dp)) {
            DesktopSettingsContent(
                appPreferences = remember { AppPreferences.inMemory() },
                downloadsDir = "C:\\Users\\Demo\\Downloads\\Findroid",
                versionName = "1.2.1",
                onManageServers = {},
                onManageUsers = {},
                onClose = {},
                initialCategory = DesktopSettingsCategory.APPEARANCE,
                logsDir = "C:\\Users\\Demo\\AppData\\Local\\Findroid\\cache\\logs",
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSettingsModalAboutPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(modifier = Modifier.size(960.dp, 680.dp)) {
            DesktopSettingsContent(
                appPreferences = remember { AppPreferences.inMemory() },
                downloadsDir = "C:\\Users\\Demo\\Downloads\\Findroid",
                versionName = "1.2.1",
                onManageServers = {},
                onManageUsers = {},
                onClose = {},
                initialCategory = DesktopSettingsCategory.ABOUT,
                logsDir = "C:\\Users\\Demo\\AppData\\Local\\Findroid\\cache\\logs",
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSettingsModalSearchPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(modifier = Modifier.size(960.dp, 680.dp)) {
            DesktopSettingsContent(
                appPreferences = remember { AppPreferences.inMemory() },
                downloadsDir = "C:\\Users\\Demo\\Downloads\\Findroid",
                versionName = "1.2.1",
                onManageServers = {},
                onManageUsers = {},
                onClose = {},
                initialCategory = DesktopSettingsCategory.PLAYER,
                initialSearchQuery = "skip",
            )
        }
    }
}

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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_closed_caption
import dev.jdtech.jellyfin.desktop.resources.ic_download
import dev.jdtech.jellyfin.desktop.resources.ic_globe
import dev.jdtech.jellyfin.desktop.resources.ic_info
import dev.jdtech.jellyfin.desktop.resources.ic_play
import dev.jdtech.jellyfin.desktop.resources.ic_search
import dev.jdtech.jellyfin.desktop.resources.ic_server
import dev.jdtech.jellyfin.desktop.resources.ic_sun
import dev.jdtech.jellyfin.desktop.resources.ic_x
import dev.jdtech.jellyfin.desktop.resources.settings_about_desc
import dev.jdtech.jellyfin.desktop.resources.settings_about_version
import dev.jdtech.jellyfin.desktop.resources.settings_auto_play_next
import dev.jdtech.jellyfin.desktop.resources.settings_auto_play_next_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_about
import dev.jdtech.jellyfin.desktop.resources.settings_cat_about_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_appearance
import dev.jdtech.jellyfin.desktop.resources.settings_cat_appearance_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_content
import dev.jdtech.jellyfin.desktop.resources.settings_cat_content_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_downloads
import dev.jdtech.jellyfin.desktop.resources.settings_cat_downloads_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_player
import dev.jdtech.jellyfin.desktop.resources.settings_cat_player_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_servers
import dev.jdtech.jellyfin.desktop.resources.settings_cat_servers_sub
import dev.jdtech.jellyfin.desktop.resources.settings_cat_subtitles
import dev.jdtech.jellyfin.desktop.resources.settings_cat_subtitles_sub
import dev.jdtech.jellyfin.desktop.resources.settings_chapter_markers
import dev.jdtech.jellyfin.desktop.resources.settings_chapter_markers_sub
import dev.jdtech.jellyfin.desktop.resources.settings_downloads_dir
import dev.jdtech.jellyfin.desktop.resources.settings_group_interface
import dev.jdtech.jellyfin.desktop.resources.settings_group_network
import dev.jdtech.jellyfin.desktop.resources.settings_group_playback
import dev.jdtech.jellyfin.desktop.resources.settings_group_storage
import dev.jdtech.jellyfin.desktop.resources.settings_hide_spoilers
import dev.jdtech.jellyfin.desktop.resources.settings_hide_spoilers_sub
import dev.jdtech.jellyfin.desktop.resources.settings_no_matches
import dev.jdtech.jellyfin.desktop.resources.settings_search_hint
import dev.jdtech.jellyfin.desktop.resources.settings_seek_back
import dev.jdtech.jellyfin.desktop.resources.settings_seek_forward
import dev.jdtech.jellyfin.desktop.resources.settings_theme_dark
import dev.jdtech.jellyfin.desktop.resources.settings_theme_label
import dev.jdtech.jellyfin.desktop.resources.settings_theme_light
import dev.jdtech.jellyfin.desktop.resources.settings_theme_system
import dev.jdtech.jellyfin.desktop.resources.setup_servers_title
import dev.jdtech.jellyfin.desktop.resources.window_close
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.Constants.Theme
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
        Res.string.settings_cat_appearance,
        Res.string.settings_cat_appearance_sub,
        Res.drawable.ic_sun,
    ),
    CONTENT(
        Res.string.settings_group_interface,
        Res.string.settings_cat_content,
        Res.string.settings_cat_content_sub,
        Res.drawable.ic_globe,
    ),
    PLAYER(
        Res.string.settings_group_playback,
        Res.string.settings_cat_player,
        Res.string.settings_cat_player_sub,
        Res.drawable.ic_play,
    ),
    SUBTITLES(
        Res.string.settings_group_playback,
        Res.string.settings_cat_subtitles,
        Res.string.settings_cat_subtitles_sub,
        Res.drawable.ic_closed_caption,
    ),
    SERVERS(
        Res.string.settings_group_network,
        Res.string.settings_cat_servers,
        Res.string.settings_cat_servers_sub,
        Res.drawable.ic_server,
    ),
    DOWNLOADS(
        Res.string.settings_group_storage,
        Res.string.settings_cat_downloads,
        Res.string.settings_cat_downloads_sub,
        Res.drawable.ic_download,
    ),
    ABOUT(
        Res.string.settings_group_storage,
        Res.string.settings_cat_about,
        Res.string.settings_cat_about_sub,
        Res.drawable.ic_info,
    ),
}

/**
 * Centered two-pane modal Settings dialog faithfully matching the desktop mockup: live search +
 * grouped categories on the left (`280.dp`), category header + `×` close + real DataStore settings
 * cards on the right.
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
                        .widthIn(max = 920.dp)
                        .heightIn(max = 680.dp)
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
                    onClose = onClose,
                    initialCategory = initialCategory,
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
    onClose: () -> Unit,
    initialCategory: DesktopSettingsCategory,
) {
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var searchText by remember { mutableStateOf("") }

    val themeValue by
        appPreferences.observe(appPreferences.theme).collectAsState(Theme.SYSTEM.name.lowercase())
    val hideSpoilers by
        appPreferences.observe(appPreferences.hideEpisodeSpoilers).collectAsState(false)
    val chapterMarkers by
        appPreferences.observe(appPreferences.playerChapterMarkers).collectAsState(true)
    val autoPlayNext by
        appPreferences.observe(appPreferences.playerAutoplayNext).collectAsState(true)
    val seekBackMs by
        appPreferences.observe(appPreferences.playerSeekBackInc).collectAsState(5_000L)
    val seekForwardMs by
        appPreferences.observe(appPreferences.playerSeekForwardInc).collectAsState(15_000L)
    val showLogos by appPreferences.observe(appPreferences.tvShowLogos).collectAsState(false)

    val allCats =
        DesktopSettingsCategory.entries.map { cat ->
            Triple(cat, stringResource(cat.titleRes), stringResource(cat.subtitleRes))
        }
    val filteredCats =
        if (searchText.isBlank()) allCats
        else {
            val q = searchText.trim().lowercase()
            allCats.filter { (_, t, s) -> t.lowercase().contains(q) || s.lowercase().contains(q) }
        }

    Row(modifier = Modifier.fillMaxSize()) {
        // Left navigation pane
        Column(
            modifier =
                Modifier.width(280.dp)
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
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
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
                }
            }

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (filteredCats.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.settings_no_matches, searchText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    var lastGroup: StringResource? = null
                    filteredCats.forEach { (cat, title, subtitle) ->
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
                        val isSelected = selectedCategory == cat
                        Surface(
                            onClick = { selectedCategory = cat },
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
                                Column {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight =
                                            if (isSelected) FontWeight.SemiBold
                                            else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right detail pane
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
                        text = stringResource(selectedCategory.titleRes),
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
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    when (selectedCategory) {
                        DesktopSettingsCategory.APPEARANCE -> {
                            SettingsDropdownRow(
                                label = stringResource(Res.string.settings_theme_label),
                                selectedValue =
                                    when (themeValue) {
                                        Theme.LIGHT.name.lowercase() ->
                                            stringResource(Res.string.settings_theme_light)
                                        Theme.DARK.name.lowercase() ->
                                            stringResource(Res.string.settings_theme_dark)
                                        else -> stringResource(Res.string.settings_theme_system)
                                    },
                                options =
                                    listOf(
                                        Theme.SYSTEM.name.lowercase() to
                                            stringResource(Res.string.settings_theme_system),
                                        Theme.LIGHT.name.lowercase() to
                                            stringResource(Res.string.settings_theme_light),
                                        Theme.DARK.name.lowercase() to
                                            stringResource(Res.string.settings_theme_dark),
                                    ),
                                onSelect = { value ->
                                    appPreferences.setValue(appPreferences.theme, value)
                                },
                                index = 0,
                                total = 2,
                            )
                            SettingsSwitchRow(
                                title = stringResource(Res.string.settings_hide_spoilers),
                                subtitle = stringResource(Res.string.settings_hide_spoilers_sub),
                                checked = hideSpoilers,
                                onCheckedChange = {
                                    appPreferences.setValue(appPreferences.hideEpisodeSpoilers, it)
                                },
                                index = 1,
                                total = 2,
                            )
                        }
                        DesktopSettingsCategory.CONTENT -> {
                            SettingsSwitchRow(
                                title = stringResource(Res.string.settings_cat_content),
                                subtitle = stringResource(Res.string.settings_cat_content_sub),
                                checked = showLogos,
                                onCheckedChange = {
                                    appPreferences.setValue(appPreferences.tvShowLogos, it)
                                },
                                index = 0,
                                total = 1,
                            )
                        }
                        DesktopSettingsCategory.PLAYER -> {
                            SettingsSwitchRow(
                                title = stringResource(Res.string.settings_auto_play_next),
                                subtitle = stringResource(Res.string.settings_auto_play_next_sub),
                                checked = autoPlayNext,
                                onCheckedChange = {
                                    appPreferences.setValue(appPreferences.playerAutoplayNext, it)
                                },
                                index = 0,
                                total = 4,
                            )
                            SettingsSwitchRow(
                                title = stringResource(Res.string.settings_chapter_markers),
                                subtitle = stringResource(Res.string.settings_chapter_markers_sub),
                                checked = chapterMarkers,
                                onCheckedChange = {
                                    appPreferences.setValue(appPreferences.playerChapterMarkers, it)
                                },
                                index = 1,
                                total = 4,
                            )
                            SettingsDropdownRow(
                                label = stringResource(Res.string.settings_seek_back),
                                selectedValue = "${seekBackMs / 1000L}s",
                                options =
                                    listOf(5_000L, 10_000L, 15_000L, 30_000L).map {
                                        it to "${it / 1000L}s"
                                    },
                                onSelect = {
                                    appPreferences.setValue(appPreferences.playerSeekBackInc, it)
                                },
                                index = 2,
                                total = 4,
                            )
                            SettingsDropdownRow(
                                label = stringResource(Res.string.settings_seek_forward),
                                selectedValue = "${seekForwardMs / 1000L}s",
                                options =
                                    listOf(5_000L, 10_000L, 15_000L, 30_000L).map {
                                        it to "${it / 1000L}s"
                                    },
                                onSelect = {
                                    appPreferences.setValue(appPreferences.playerSeekForwardInc, it)
                                },
                                index = 3,
                                total = 4,
                            )
                        }
                        DesktopSettingsCategory.SUBTITLES -> {
                            Surface(
                                shape = CentralShapes.GroupSingle,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(Res.string.settings_cat_subtitles_sub),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp),
                                )
                            }
                        }
                        DesktopSettingsCategory.SERVERS -> {
                            Surface(
                                shape = CentralShapes.GroupSingle,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(Res.string.setup_servers_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text =
                                                stringResource(Res.string.settings_cat_servers_sub),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    OutlinedButton(onClick = onManageServers, shape = CircleShape) {
                                        Text(stringResource(Res.string.setup_servers_title))
                                    }
                                }
                            }
                        }
                        DesktopSettingsCategory.DOWNLOADS -> {
                            Surface(
                                shape = CentralShapes.GroupSingle,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.settings_downloads_dir),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = downloadsDir,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        DesktopSettingsCategory.ABOUT -> {
                            Surface(
                                shape = CentralShapes.GroupSingle,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text =
                                            stringResource(
                                                Res.string.settings_about_version,
                                                versionName,
                                            ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = stringResource(Res.string.settings_about_desc),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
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
    index: Int,
    total: Int,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = CentralShapes.getGroupShape(index, total),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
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
}

@Composable
private fun <T> SettingsDropdownRow(
    label: String,
    selectedValue: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    index: Int,
    total: Int,
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        onClick = { expanded = true },
        shape = CentralShapes.getGroupShape(index, total),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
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
}

@Preview
@Composable
private fun DesktopSettingsModalPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface(modifier = Modifier.size(920.dp, 640.dp)) {
            DesktopSettingsContent(
                appPreferences = remember { AppPreferences.inMemory() },
                downloadsDir = "C:\\Users\\Demo\\Downloads\\Findroid",
                versionName = "1.2.1",
                onManageServers = {},
                onClose = {},
                initialCategory = DesktopSettingsCategory.APPEARANCE,
            )
        }
    }
}

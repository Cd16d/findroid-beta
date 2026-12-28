package dev.jdtech.jellyfin.desktop.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.ic_check
import dev.jdtech.jellyfin.desktop.resources.ic_chevron_down
import dev.jdtech.jellyfin.desktop.resources.ic_plus
import dev.jdtech.jellyfin.desktop.resources.ic_trash
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_1080p_balanced
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_1080p_high
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_480p_data_saver
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_720p_mobile
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_add
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_audio_kbps
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_bitrate_mbps
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_delete
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_name
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_original
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_reset
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_resolution
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_save
import dev.jdtech.jellyfin.desktop.resources.settings_dl_presets_title
import dev.jdtech.jellyfin.desktop.resources.settings_file_edit_open_folder
import dev.jdtech.jellyfin.desktop.resources.settings_file_edit_placeholder
import dev.jdtech.jellyfin.desktop.resources.settings_file_edit_save
import dev.jdtech.jellyfin.desktop.resources.settings_file_edit_saved
import dev.jdtech.jellyfin.desktop.resources.settings_seg_action_auto
import dev.jdtech.jellyfin.desktop.resources.settings_seg_action_button
import dev.jdtech.jellyfin.desktop.resources.settings_seg_action_do_nothing
import dev.jdtech.jellyfin.desktop.resources.settings_seg_choose_color
import dev.jdtech.jellyfin.desktop.resources.settings_seg_color_default
import dev.jdtech.jellyfin.models.DownloadQualityPreset
import dev.jdtech.jellyfin.models.DownloadQualityPresets
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.AppPreferences.SegmentAction
import java.awt.Desktop
import java.io.File
import java.util.Locale
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val SETTINGS_DIALOG_TAG = "DesktopSettingsDialogs"

/** Palette of 16 Material swatch colors matching Android's `SegmentPalette`. */
val SEGMENT_COLOR_SWATCHES: List<Long> =
    listOf(
        0xFF4CAF50L, // Green
        0xFF8BC34AL, // Light Green
        0xFF009688L, // Teal
        0xFF00BCD4L, // Cyan
        0xFF2196F3L, // Blue
        0xFF3F51B5L, // Indigo
        0xFF9C27B0L, // Purple
        0xFFE91E63L, // Pink
        0xFFF44336L, // Red
        0xFFFF5722L, // Deep Orange
        0xFFFF9800L, // Orange
        0xFFFFC107L, // Amber
        0xFFFFEB3BL, // Yellow
        0xFF795548L, // Brown
        0xFF607D8BL, // Blue Grey
        0xFF9E9E9EL, // Grey
    )

/** Recursively calculates the total size in bytes of all regular files inside [dir]. */
fun computeDirectorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

/** Deletes all files and subdirectories inside [dir] while keeping [dir] itself intact. */
fun clearDirectoryContents(dir: File): Long {
    if (!dir.exists() || !dir.isDirectory) return 0L
    var freed = 0L
    dir.listFiles()?.forEach { child ->
        freed += computeDirectorySizeBytes(child)
        child.deleteRecursively()
    }
    return freed
}

/** Formats a byte count cleanly into B / KB / MB / GB for settings summaries. */
fun formatBytesHuman(bytes: Long): String =
    when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L ->
            String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

/** Resolves a display name for a [DownloadQualityPreset] using desktop string resources. */
@Composable
fun presetDisplayName(preset: DownloadQualityPreset): String =
    when {
        !preset.customName.isNullOrBlank() -> preset.customName!!
        preset.isOriginal || preset.id == "original" ->
            stringResource(Res.string.settings_dl_preset_original)
        preset.id == "1080p_high" -> stringResource(Res.string.settings_dl_preset_1080p_high)
        preset.id == "1080p_balanced" ->
            stringResource(Res.string.settings_dl_preset_1080p_balanced)
        preset.id == "720p_mobile" -> stringResource(Res.string.settings_dl_preset_720p_mobile)
        preset.id == "480p_data_saver" ->
            stringResource(Res.string.settings_dl_preset_480p_data_saver)
        else -> (preset.name as? UiText.DynamicString)?.value ?: preset.id
    }

/** Monospace config file editor dialog for `mpv/mpv.conf` and `mpv/input.conf`. */
@Composable
fun DesktopConfigFileEditorDialog(
    title: String,
    file: File,
    onDismiss: () -> Unit,
) {
    var text by
        remember(file.absolutePath) {
            mutableStateOf(
                runCatching { if (file.isFile) file.readText(Charsets.UTF_8) else "" }
                    .onFailure {
                        Logger.w(
                            SETTINGS_DIALOG_TAG,
                            "Failed to read config file: ${file.name}",
                            it,
                        )
                    }
                    .getOrDefault(""),
            )
        }
    var savedBanner by remember { mutableStateOf(false) }

    DesktopConfigFileEditorContent(
        title = title,
        filePath = file.absolutePath,
        text = text,
        savedBanner = savedBanner,
        onTextChange = {
            text = it
            savedBanner = false
        },
        onOpenFolder = {
            val dir = file.parentFile?.apply { mkdirs() }
            if (dir != null) {
                runCatching {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(dir)
                    }
                }
                    .onFailure {
                        Logger.w(
                            SETTINGS_DIALOG_TAG,
                            "Failed to open config folder: ${dir.absolutePath}",
                            it,
                        )
                    }
            }
        },
        onSave = {
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(text, Charsets.UTF_8)
                Logger.i(SETTINGS_DIALOG_TAG, "Saved config file: ${file.absolutePath}")
                savedBanner = true
            }
                .onFailure {
                    Logger.w(
                        SETTINGS_DIALOG_TAG,
                        "Failed to save config file: ${file.absolutePath}",
                        it,
                    )
                }
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun DesktopConfigFileEditorContent(
    title: String,
    filePath: String,
    text: String,
    savedBanner: Boolean,
    onTextChange: (String) -> Unit,
    onOpenFolder: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 540.dp, max = 720.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title)
                Text(
                    text = filePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    placeholder = {
                        Text(stringResource(Res.string.settings_file_edit_placeholder))
                    },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                    minLines = 12,
                    maxLines = 20,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (savedBanner) {
                    Text(
                        text = stringResource(Res.string.settings_file_edit_saved),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onSave, shape = CircleShape) {
                Text(stringResource(Res.string.settings_file_edit_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenFolder) {
                    Text(stringResource(Res.string.settings_file_edit_open_folder))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.cancel))
                }
            }
        },
    )
}

/** Modal manager for viewing, adding, deleting, and resetting download quality presets. */
@Composable
fun DesktopDownloadPresetsDialog(
    appPreferences: AppPreferences,
    onDismiss: () -> Unit,
) {
    var presets by remember { mutableStateOf(DownloadQualityPresets.loadPresets(appPreferences)) }
    var showAddForm by remember { mutableStateOf(false) }

    DesktopDownloadPresetsContent(
        presets = presets,
        showAddForm = showAddForm,
        onToggleAddForm = { showAddForm = !showAddForm },
        onAddPreset = { name, maxW, maxH, videoMbps, audioKbps ->
            val created =
                DownloadQualityPreset(
                    id = "custom_${Uuid.random().toString().take(8)}",
                    name = UiText.DynamicString(name),
                    maxBitrateBps = (videoMbps.coerceAtLeast(1) * 1_000_000L),
                    maxWidth = maxW,
                    maxHeight = maxH,
                    audioBitrateBps = (audioKbps.coerceAtLeast(64) * 1_000L),
                    customName = name,
                )
            val updated = presets + created
            presets = updated
            DownloadQualityPresets.savePresets(appPreferences, updated)
            Logger.i(SETTINGS_DIALOG_TAG, "Added custom download preset '${created.id}'")
            showAddForm = false
        },
        onDeletePreset = { id ->
            val updated = presets.filterNot { it.id == id && !it.isOriginal }
            presets = updated
            DownloadQualityPresets.savePresets(appPreferences, updated)
            Logger.i(SETTINGS_DIALOG_TAG, "Deleted download preset '$id'")
        },
        onResetDefaults = {
            DownloadQualityPresets.resetToDefaults(appPreferences)
            presets = DownloadQualityPresets.defaultPresets
            Logger.i(SETTINGS_DIALOG_TAG, "Reset download quality presets to defaults")
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun DesktopDownloadPresetsContent(
    presets: List<DownloadQualityPreset>,
    showAddForm: Boolean,
    onToggleAddForm: () -> Unit,
    onAddPreset: (name: String, maxW: Int, maxH: Int, videoMbps: Int, audioKbps: Int) -> Unit,
    onDeletePreset: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var resExpanded by remember { mutableStateOf(false) }
    var selectedRes by remember { mutableStateOf(Triple(1920, 1080, "1080p")) }
    var videoMbpsText by remember { mutableStateOf("6") }
    var audioKbpsText by remember { mutableStateOf("256") }

    val resolutions =
        listOf(
            Triple(854, 480, "480p"),
            Triple(1280, 720, "720p"),
            Triple(1920, 1080, "1080p"),
            Triple(3840, 2160, "2160p"),
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(min = 500.dp, max = 640.dp),
        title = { Text(stringResource(Res.string.settings_dl_presets_title)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEachIndexed { index, preset ->
                    Surface(
                        shape = CentralShapes.getGroupShape(index, presets.size),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = presetDisplayName(preset),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                val detail =
                                    if (preset.isOriginal) {
                                        stringResource(Res.string.settings_dl_preset_original)
                                    } else {
                                        "${preset.maxHeight}p • ${preset.maxBitrateBps / 1_000_000L} Mbps • ${preset.audioBitrateBps / 1_000L} kbps • ${preset.formattedGbPerHour()}"
                                    }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!preset.isOriginal) {
                                IconButton(onClick = { onDeletePreset(preset.id) }) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_trash),
                                        contentDescription =
                                            stringResource(Res.string.settings_dl_preset_delete),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (showAddForm) {
                    Surface(
                        shape = CentralShapes.MediumCard,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = {
                                    Text(stringResource(Res.string.settings_dl_preset_name))
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box {
                                    OutlinedButton(
                                        onClick = { resExpanded = true },
                                        shape = CircleShape,
                                    ) {
                                        Text(
                                            "${stringResource(Res.string.settings_dl_preset_resolution)}: ${selectedRes.third}",
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Icon(
                                            painter = painterResource(Res.drawable.ic_chevron_down),
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = resExpanded,
                                        onDismissRequest = { resExpanded = false },
                                    ) {
                                        resolutions.forEach { res ->
                                            DropdownMenuItem(
                                                text = { Text(res.third) },
                                                onClick = {
                                                    selectedRes = res
                                                    resExpanded = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = videoMbpsText,
                                    onValueChange = {
                                        videoMbpsText = it.filter { ch -> ch.isDigit() }
                                    },
                                    label = {
                                        Text(
                                            stringResource(
                                                Res.string.settings_dl_preset_bitrate_mbps,
                                            ),
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = audioKbpsText,
                                    onValueChange = {
                                        audioKbpsText = it.filter { ch -> ch.isDigit() }
                                    },
                                    label = {
                                        Text(
                                            stringResource(
                                                Res.string.settings_dl_preset_audio_kbps,
                                            ),
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Button(
                                    onClick = {
                                        val vMbps = videoMbpsText.toIntOrNull() ?: 5
                                        val aKbps = audioKbpsText.toIntOrNull() ?: 192
                                        onAddPreset(
                                            name.trim(),
                                            selectedRes.first,
                                            selectedRes.second,
                                            vMbps,
                                            aKbps,
                                        )
                                        name = ""
                                    },
                                    enabled = name.isNotBlank(),
                                    shape = CircleShape,
                                ) {
                                    Text(stringResource(Res.string.settings_dl_preset_save))
                                }
                            }
                        }
                    }
                } else {
                    OutlinedButton(onClick = onToggleAddForm, shape = CircleShape) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_plus),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(Res.string.settings_dl_preset_add))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = CircleShape) {
                Text(stringResource(Res.string.settings_file_edit_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onResetDefaults) {
                Text(stringResource(Res.string.settings_dl_preset_reset))
            }
        },
    )
}

/**
 * Unified media segment configuration row mirroring Android `SettingsSegmentConfigCard`. Clicking
 * the row opens the action selector dialog; clicking the trailing color circle opens the color
 * picker dialog (supporting `0L` for "No color").
 */
@Composable
fun DesktopSegmentConfigRow(
    title: String,
    action: SegmentAction,
    colorArgb: Long,
    onActionSelected: (SegmentAction) -> Unit,
    onColorSelected: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showActionDialog by remember { mutableStateOf(false) }
    var showColorDialog by remember { mutableStateOf(false) }

    val actionSubtitle =
        when (action) {
            SegmentAction.NONE -> stringResource(Res.string.settings_seg_action_do_nothing)
            SegmentAction.SHOW_BUTTON -> stringResource(Res.string.settings_seg_action_button)
            SegmentAction.AUTO_SKIP -> stringResource(Res.string.settings_seg_action_auto)
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable { showActionDialog = true }
                .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = actionSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        if (colorArgb == 0L) {
            Box(
                modifier =
                    Modifier.size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { showColorDialog = true },
                contentAlignment = Alignment.Center,
            ) {
                val strokeColor = MaterialTheme.colorScheme.onSurfaceVariant
                Canvas(modifier = Modifier.size(26.dp)) {
                    drawLine(
                        color = strokeColor,
                        start = Offset(size.width * 0.25f, size.height * 0.75f),
                        end = Offset(size.width * 0.75f, size.height * 0.25f),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        } else {
            Box(
                modifier =
                    Modifier.size(26.dp)
                        .clip(CircleShape)
                        .background(Color(colorArgb))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .clickable { showColorDialog = true },
            )
        }
    }

    if (showActionDialog) {
        DesktopSegmentActionDialog(
            title = title,
            currentAction = action,
            onActionSelected = { selected ->
                showActionDialog = false
                onActionSelected(selected)
            },
            onDismiss = { showActionDialog = false },
        )
    }

    if (showColorDialog) {
        DesktopSegmentColorPickerDialog(
            title = title,
            currentColorArgb = colorArgb,
            onColorSelected = { selected ->
                showColorDialog = false
                onColorSelected(selected)
            },
            onDismiss = { showColorDialog = false },
        )
    }
}

/** Dialog for selecting the action to take for a media segment type. */
@Composable
fun DesktopSegmentActionDialog(
    title: String,
    currentAction: SegmentAction,
    onActionSelected: (SegmentAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val options =
        listOf(
            SegmentAction.NONE to stringResource(Res.string.settings_seg_action_do_nothing),
            SegmentAction.SHOW_BUTTON to stringResource(Res.string.settings_seg_action_button),
            SegmentAction.AUTO_SKIP to stringResource(Res.string.settings_seg_action_auto),
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                options.forEach { (action, label) ->
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(CentralShapes.SmallCard)
                                .clickable { onActionSelected(action) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = currentAction == action,
                            onClick = { onActionSelected(action) },
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(text = label, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/** Dialog for picking a segment highlight color or "No color (use bar default)" (`0L`). */
@Composable
fun DesktopSegmentColorPickerDialog(
    title: String,
    currentColorArgb: Long,
    onColorSelected: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDefaultSelected = currentColorArgb == 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 380.dp),
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(Res.string.settings_seg_choose_color),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDefaultSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                            .border(
                                width = if (isDefaultSelected) 2.dp else 1.dp,
                                color =
                                    if (isDefaultSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            )
                            .clickable { onColorSelected(0L) },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier.size(20.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isDefaultSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                                alpha = 0.15f,
                                            )
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                alpha = 0.12f,
                                            )
                                        },
                                    )
                                    .border(
                                        1.dp,
                                        if (isDefaultSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline,
                                        CircleShape,
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            val strokeColor =
                                if (isDefaultSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            Canvas(modifier = Modifier.size(20.dp)) {
                                drawLine(
                                    color = strokeColor,
                                    start = Offset(size.width * 0.25f, size.height * 0.75f),
                                    end = Offset(size.width * 0.75f, size.height * 0.25f),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(Res.string.settings_seg_color_default),
                            color =
                                if (isDefaultSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (isDefaultSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                painter = painterResource(Res.drawable.ic_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    contentPadding = PaddingValues(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(SEGMENT_COLOR_SWATCHES) { colorLong ->
                        val isSelected = colorLong == currentColorArgb
                        val color = Color(colorLong)
                        val checkColor = if (color.luminance() > 0.5f) Color.Black else Color.White

                        Box(
                            modifier =
                                Modifier.aspectRatio(1f)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color =
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape,
                                    )
                                    .clickable { onColorSelected(colorLong) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_check),
                                    contentDescription = null,
                                    tint = checkColor,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/** Row showing a segment color label alongside selectable Material swatch circles. */
@Composable
fun DesktopSegmentColorRow(
    label: String,
    selectedColorArgb: Long,
    onSelectColor: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SEGMENT_COLOR_SWATCHES.forEach { argb ->
                val isSelected = argb == selectedColorArgb
                Box(
                    modifier =
                        Modifier.size(26.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        2.dp,
                                        MaterialTheme.colorScheme.onSurface,
                                        CircleShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelectColor(argb) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_check),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DesktopConfigFileEditorPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopConfigFileEditorContent(
            title = "Edit mpv.conf",
            filePath = "C:\\Users\\Demo\\AppData\\Roaming\\Findroid\\mpv\\mpv.conf",
            text = "hwdec=auto-copy\nsub-font-size=44\n",
            savedBanner = true,
            onTextChange = {},
            onOpenFolder = {},
            onSave = {},
            onDismiss = {},
        )
    }
}

@Preview
@Composable
private fun DesktopDownloadPresetsPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopDownloadPresetsContent(
            presets = DownloadQualityPresets.defaultPresets,
            showAddForm = true,
            onToggleAddForm = {},
            onAddPreset = { _, _, _, _, _ -> },
            onDeletePreset = {},
            onResetDefaults = {},
            onDismiss = {},
        )
    }
}

@Preview
@Composable
private fun DesktopSegmentColorRowPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopSegmentColorRow(
                label = "Intro color",
                selectedColorArgb = 0xFF4CAF50L,
                onSelectColor = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSegmentConfigRowColoredPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopSegmentConfigRow(
                title = "Intro",
                action = SegmentAction.SHOW_BUTTON,
                colorArgb = 0xFF4CAF50L,
                onActionSelected = {},
                onColorSelected = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSegmentConfigRowNoColorPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Surface {
            DesktopSegmentConfigRow(
                title = "Outro",
                action = SegmentAction.AUTO_SKIP,
                colorArgb = 0L,
                onActionSelected = {},
                onColorSelected = {},
            )
        }
    }
}

@Preview
@Composable
private fun DesktopSegmentActionDialogPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopSegmentActionDialog(
            title = "Intro",
            currentAction = SegmentAction.SHOW_BUTTON,
            onActionSelected = {},
            onDismiss = {},
        )
    }
}

@Preview
@Composable
private fun DesktopSegmentColorPickerDialogPreview() {
    SharedFindroidTheme(darkTheme = true) {
        DesktopSegmentColorPickerDialog(
            title = "Intro",
            currentColorArgb = 0L,
            onColorSelected = {},
            onDismiss = {},
        )
    }
}

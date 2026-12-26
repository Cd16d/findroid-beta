package dev.jdtech.jellyfin.desktop.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.cancel
import dev.jdtech.jellyfin.desktop.resources.download_preset_dialog_subtitle
import dev.jdtech.jellyfin.desktop.resources.download_preset_dialog_title
import dev.jdtech.jellyfin.desktop.resources.download_preset_estimated_size
import dev.jdtech.jellyfin.desktop.resources.download_preset_original_desc
import dev.jdtech.jellyfin.desktop.resources.download_preset_remember_default
import dev.jdtech.jellyfin.desktop.resources.download_preset_start
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_1080p_balanced
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_1080p_high
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_480p_data_saver
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_720p_mobile
import dev.jdtech.jellyfin.desktop.resources.settings_dl_preset_original
import dev.jdtech.jellyfin.models.DownloadQualityPreset
import dev.jdtech.jellyfin.models.DownloadQualityPresets
import dev.jdtech.jellyfin.models.UiText
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * Modal dialog allowing the user to pick a download quality preset before enqueueing a download.
 */
@Composable
fun DesktopDownloadPresetDialog(
    itemTitle: String,
    runtimeTicks: Long,
    originalSizeBytes: Long,
    presets: List<DownloadQualityPreset>,
    initialPresetId: String,
    onConfirm: (presetId: String, rememberAsDefault: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        DesktopDownloadPresetDialogContent(
            itemTitle = itemTitle,
            runtimeTicks = runtimeTicks,
            originalSizeBytes = originalSizeBytes,
            presets = presets,
            initialPresetId = initialPresetId,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun DesktopDownloadPresetDialogContent(
    itemTitle: String,
    runtimeTicks: Long,
    originalSizeBytes: Long,
    presets: List<DownloadQualityPreset>,
    initialPresetId: String,
    onConfirm: (presetId: String, rememberAsDefault: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedId by
        remember(initialPresetId, presets) {
            mutableStateOf(
                presets.firstOrNull { it.id == initialPresetId }?.id
                    ?: presets.firstOrNull()?.id
                    ?: "original",
            )
        }
    var rememberDefault by remember { mutableStateOf(false) }
    val cardBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

    Surface(
        shape = CentralShapes.Dialog,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 6.dp,
        shadowElevation = 16.dp,
        modifier = Modifier.widthIn(min = 420.dp, max = 500.dp).fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(Res.string.download_preset_dialog_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(Res.string.download_preset_dialog_subtitle, itemTitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                presets.forEachIndexed { index, preset ->
                    val isSelected = preset.id == selectedId
                    val label = resolvePresetLabel(preset)
                    val subtitle =
                        if (preset.isOriginal) {
                            stringResource(Res.string.download_preset_original_desc)
                        } else {
                            "${preset.maxHeight}p • ${preset.maxBitrateBps / 1_000_000.0} Mbps"
                        }
                    val estimatedBytes =
                        when {
                            preset.isOriginal -> originalSizeBytes
                            runtimeTicks > 0L ->
                                ((preset.totalBitrateBps * (runtimeTicks / 10_000_000.0)) / 8.0)
                                    .toLong()
                            else -> 0L
                        }
                    Surface(
                        onClick = { selectedId = preset.id },
                        shape = CentralShapes.getGroupShape(index, presets.size),
                        color =
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = cardBorder,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedId = preset.id },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (estimatedBytes > 0L) {
                                Text(
                                    text =
                                        if (preset.isOriginal) {
                                            formatBytesHuman(estimatedBytes)
                                        } else {
                                            stringResource(
                                                Res.string.download_preset_estimated_size,
                                                formatBytesHuman(estimatedBytes),
                                            )
                                        },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = rememberDefault,
                    onCheckedChange = { rememberDefault = it },
                )
                Text(
                    text = stringResource(Res.string.download_preset_remember_default),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.cancel))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onConfirm(selectedId, rememberDefault) },
                    shape = CircleShape,
                ) {
                    Text(stringResource(Res.string.download_preset_start))
                }
            }
        }
    }
}

@Composable
private fun resolvePresetLabel(preset: DownloadQualityPreset): String =
    when {
        !preset.customName.isNullOrBlank() -> preset.customName.orEmpty()
        preset.id == "original" -> stringResource(Res.string.settings_dl_preset_original)
        preset.id == "1080p_high" -> stringResource(Res.string.settings_dl_preset_1080p_high)
        preset.id == "1080p_balanced" ->
            stringResource(Res.string.settings_dl_preset_1080p_balanced)
        preset.id == "720p_mobile" -> stringResource(Res.string.settings_dl_preset_720p_mobile)
        preset.id == "480p_data_saver" ->
            stringResource(Res.string.settings_dl_preset_480p_data_saver)
        preset.name is UiText.DynamicString -> (preset.name as UiText.DynamicString).value
        else -> "${preset.maxHeight}p"
    }

@Preview
@Composable
private fun DesktopDownloadPresetDialogPreview() {
    SharedFindroidTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(24.dp)) {
            DesktopDownloadPresetDialogContent(
                itemTitle = "Interstellar",
                runtimeTicks = 10_140L * 10_000_000L,
                originalSizeBytes = 24_000_000_000L,
                presets = DownloadQualityPresets.defaultPresets,
                initialPresetId = "1080p_balanced",
                onConfirm = { _, _ -> },
                onDismiss = {},
            )
        }
    }
}

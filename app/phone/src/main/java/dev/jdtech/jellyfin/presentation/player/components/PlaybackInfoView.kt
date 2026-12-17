package dev.jdtech.jellyfin.presentation.player.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetContainer
import dev.jdtech.jellyfin.player.core.R as PlayerR
import dev.jdtech.jellyfin.player.core.domain.models.AudioStreamInfo
import dev.jdtech.jellyfin.player.core.domain.models.MediaContentInfo
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackInfoData
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackNerdStats
import dev.jdtech.jellyfin.player.core.domain.models.PlaybackSessionInfo
import dev.jdtech.jellyfin.player.core.domain.models.SyncPlayPlaybackInfo
import dev.jdtech.jellyfin.player.core.domain.models.TranscodePlaybackInfo
import dev.jdtech.jellyfin.player.core.domain.models.VideoStreamInfo
import dev.jdtech.jellyfin.player.core.presentation.PlaybackInfoFormatter
import dev.jdtech.jellyfin.player.core.presentation.drawStatGraph
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Stream statistics, transcoding details, and media metadata display view.
 *
 * @param infoData Playback statistics and stream metadata.
 * @param modifier Optional [Modifier] applied to the view.
 * @param onOpened Callback triggered when the playback info view is first displayed.
 * @param onRefresh Callback triggered periodically to refresh playback statistics.
 */
@Composable
fun PlaybackInfoView(
    infoData: PlaybackInfoData,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(bottom = 24.dp),
    onOpened: () -> Unit = {},
    onRefresh: () -> Unit = {},
) {
    LaunchedEffect(Unit) {
        onOpened()
        while (isActive) {
            onRefresh()
            delay(1000L.milliseconds)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { PlaybackSessionSectionCard(playback = infoData.playback) }

        infoData.syncPlay?.let { syncPlay ->
            item { SyncPlaySectionCard(syncPlay = syncPlay) }
        }

        infoData.transcode?.let { transcode ->
            item { TranscodeSectionCard(transcode = transcode) }
        }

        item { MediaContentSectionCard(media = infoData.media) }

        infoData.nerdStats?.let { nerdStats ->
            item { NerdStatsSectionCard(nerdStats = nerdStats) }
        }
    }
}

@Composable
private fun PlaybackSessionSectionCard(playback: PlaybackSessionInfo) {
    PlaybackInfoSectionCard(
        title = stringResource(id = PlayerR.string.playback_info_playback_section),
    ) {
        PlaybackInfoRow(
            label = stringResource(id = PlayerR.string.playback_info_player),
            value = playback.playerBackend,
        )
        PlaybackInfoRow(
            label = stringResource(id = PlayerR.string.playback_info_stream_type),
            value = playback.streamType,
        )
        if (playback.playerResolution.isNotBlank()) {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_player_dimensions),
                value = playback.playerResolution,
            )
        }
    }
}

@Composable
private fun SyncPlaySectionCard(syncPlay: SyncPlayPlaybackInfo) {
    PlaybackInfoSectionCard(
        title = stringResource(id = PlayerR.string.playback_info_syncplay_section),
    ) {
        syncPlay.syncedWith?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_syncplay_synced_with),
                value = it,
            )
        }
        syncPlay.timeOffset?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_syncplay_time_offset),
                value = it,
            )
        }
        syncPlay.timeDiff?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_syncplay_time_diff),
                value = it,
            )
        }
        syncPlay.syncMethod?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_syncplay_sync_method),
                value = it,
            )
        }
    }
}

@Composable
private fun TranscodeSectionCard(transcode: TranscodePlaybackInfo) {
    PlaybackInfoSectionCard(
        title = stringResource(id = PlayerR.string.playback_info_transcode_section),
    ) {
        transcode.videoCodec?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_transcode_video_codec),
                value = it,
            )
        }
        transcode.audioCodec?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_transcode_audio_codec),
                value = it,
            )
        }
        transcode.resolution?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_transcode_resolution),
                value = it,
            )
        }
        transcode.bitrate?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_transcode_bitrate),
                value = it,
            )
        }
        if (transcode.reasons.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(id = PlayerR.string.playback_info_transcode_reasons),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    fontWeight = FontWeight.Medium,
                )
                transcode.reasons.forEach { reason ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        if (transcode.progressRatio != null || !transcode.progressText.isNullOrBlank()) {
            ConversionProgressRow(
                ratio = transcode.progressRatio ?: 0f,
                text = transcode.progressText.orEmpty(),
            )
        }
        if (!transcode.speed.isNullOrBlank()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text =
                            stringResource(id = PlayerR.string.playback_info_transcode_speed_graph),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontWeight = FontWeight.Medium,
                    )

                    Text(
                        text = transcode.speed.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                SimpleStatGraph(
                    data = transcode.speedHistory,
                    lineColor = MaterialTheme.colorScheme.primary,
                    unit = "fps",
                )
            }
        }
    }
}

@Composable
private fun MediaContentSectionCard(media: MediaContentInfo) {
    PlaybackInfoSectionCard(
        title = stringResource(id = PlayerR.string.playback_info_original_section),
    ) {
        media.container?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_container),
                value = it,
            )
        }
        media.sizeText?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_size),
                value = it,
            )
        }
        media.bitrateText?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_bitrate),
                value = it,
            )
        }
        media.video?.let { video ->
            PlaybackInfoSubSection(
                title = stringResource(id = PlayerR.string.playback_info_video_section),
            ) {
                video.codec?.let {
                    PlaybackInfoRow(
                        label = stringResource(id = PlayerR.string.playback_info_codec),
                        value = it,
                    )
                }
                video.profile?.let {
                    PlaybackInfoRow(
                        label = stringResource(id = PlayerR.string.playback_info_profile),
                        value = it,
                    )
                }
                video.frameRate?.let {
                    PlaybackInfoRow(
                        label = stringResource(id = PlayerR.string.playback_info_framerate),
                        value = it,
                    )
                }
                video.bitDepth?.let {
                    PlaybackInfoRow(
                        label = stringResource(id = PlayerR.string.playback_info_bit_depth),
                        value = it,
                    )
                }
                video.dynamicRange?.let {
                    PlaybackInfoRow(
                        label = stringResource(id = PlayerR.string.playback_info_dynamic_range),
                        value = it,
                    )
                }
            }
        }
        media.audio?.let { audio ->
            PlaybackInfoSubSection(
                title = stringResource(id = PlayerR.string.playback_info_audio_section),
            ) {
                audio.codec?.let {
                    PlaybackInfoRow(
                        label = stringResource(id = PlayerR.string.playback_info_codec),
                        value = it,
                    )
                }
                audio.channels?.let {
                    PlaybackInfoRow(
                        label = stringResource(id = PlayerR.string.playback_info_channels),
                        value = it,
                    )
                }
                audio.sampleRate?.let {
                    PlaybackInfoRow(
                        label = stringResource(id = PlayerR.string.playback_info_sample_rate),
                        value = it,
                    )
                }
            }
        }
    }
}

@Composable
private fun NerdStatsSectionCard(nerdStats: PlaybackNerdStats) {
    PlaybackInfoSectionCard(
        title = stringResource(id = PlayerR.string.playback_info_nerd_stats_section),
    ) {
        nerdStats.playbackStatus?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_playback_status),
                value = it,
            )
        }
        nerdStats.audioOutput?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_audio_output),
                value = it,
            )
        }
        nerdStats.videoOutput?.let {
            PlaybackInfoRow(
                label = stringResource(id = PlayerR.string.playback_info_video_output),
                value = it,
            )
        }
        PlaybackInfoRow(
            label = stringResource(id = PlayerR.string.playback_info_dropped_frames),
            value = nerdStats.droppedFrames,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(id = PlayerR.string.playback_info_buffer_health_graph),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium,
            )
            SimpleStatGraph(
                data = nerdStats.bufferHealthHistory,
                lineColor = MaterialTheme.colorScheme.tertiary,
                unit = "s",
            )
        }
    }
}

/**
 * Container card for grouping playback information rows under a section header.
 *
 * @param title Section header title.
 * @param content Composable slot containing the section rows.
 */
@Composable
private fun PlaybackInfoSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CentralShapes.GroupSingle,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

/**
 * Container card for nested subsection details within a playback info section.
 *
 * @param title Subsection header title.
 * @param content Composable slot containing the subsection rows.
 */
@Composable
private fun PlaybackInfoSubSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        shape = CentralShapes.SmallCard,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

/**
 * Key-value statistic row for playback info display.
 *
 * @param label Description of the statistic field.
 * @param value Formatted string value of the statistic field.
 */
@Composable
private fun PlaybackInfoRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.45f),
        )
        Text(
            text = value.ifBlank { "-" },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.55f),
        )
    }
}

/**
 * Progress bar row showing transcode conversion progress.
 *
 * @param ratio Transcode conversion progress ratio between 0 and 1.
 * @param text Formatted conversion progress text label.
 */
@Composable
private fun ConversionProgressRow(
    ratio: Float,
    text: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    stringResource(id = PlayerR.string.playback_info_transcode_conversion_progress),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium,
            )
            if (text.isNotBlank()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
        )
    }
}

/**
 * Minimalist line and area graph for displaying statistic history over time.
 *
 * @param data List of historical stat values.
 * @param modifier Optional [Modifier] applied to the graph container.
 * @param lineColor Line and gradient fill color for the graph.
 * @param unit Measurement unit appended to value labels.
 */
@Composable
private fun SimpleStatGraph(
    data: List<Float>,
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    unit: String = "",
) {
    val maxVal = max(data.maxOrNull() ?: 0f, 0f)
    val latestVal = data.lastOrNull() ?: 0f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = PlaybackInfoFormatter.formatStatMax(maxVal, unit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
            Text(
                text = PlaybackInfoFormatter.formatStatLatest(latestVal, unit),
                style = MaterialTheme.typography.labelSmall,
                color = lineColor,
                fontWeight = FontWeight.Bold,
            )
        }
        Canvas(
            modifier =
                Modifier.fillMaxWidth()
                    .height(48.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 8.dp,
                            topEnd = 8.dp,
                            bottomStart = 16.dp,
                            bottomEnd = 16.dp,
                        ),
                    )
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)),
        ) {
            drawStatGraph(
                data = data,
                maxVal = maxVal,
                lineColor = lineColor,
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, widthDp = 400, heightDp = 600)
@Composable
private fun PlaybackInfoViewPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlaybackInfoView(
                    infoData =
                        PlaybackInfoData(
                            playback =
                                PlaybackSessionInfo(
                                    playerBackend = "ExoPlayer",
                                    streamType = "Transcode",
                                    playerResolution = "1920x1080",
                                ),
                            syncPlay =
                                SyncPlayPlaybackInfo(
                                    syncedWith = "Server",
                                    timeOffset = "791.50 ms",
                                    timeDiff = "24.36 ms",
                                    syncMethod = "SpeedToSync (×1.02)",
                                ),
                            transcode =
                                TranscodePlaybackInfo(
                                    videoCodec = "H264",
                                    audioCodec = "AAC",
                                    resolution = "1920x1080",
                                    progressRatio = 0.3f,
                                    progressText = "30.0%",
                                    speed = "1.04×",
                                    speedHistory = listOf(24f, 25f, 25.5f, 24.8f, 25.2f),
                                    reasons =
                                        listOf(
                                            "Video codec not supported",
                                            "Audio codec not supported",
                                            "Audio channels not supported",
                                        ),
                                ),
                            media =
                                MediaContentInfo(
                                    container = "mkv",
                                    sizeText = "5.1 GiB",
                                    bitrateText = "4.3 Mbps",
                                    video =
                                        VideoStreamInfo(
                                            codec = "HEVC",
                                            profile = "Main",
                                            frameRate = "23.98 fps",
                                            bitDepth = "8 Bit",
                                            dynamicRange = "SDR",
                                        ),
                                    audio =
                                        AudioStreamInfo(
                                            codec = "OPUS",
                                            channels = "2 Ch",
                                            sampleRate = "48000 Hz",
                                        ),
                                ),
                            nerdStats =
                                PlaybackNerdStats(
                                    droppedFrames = "1 / 0",
                                    bufferHealth = "15.2s",
                                    bufferHealthHistory = listOf(10f, 12f, 13.5f, 15.2f),
                                    audioOutput = "AudioTrack",
                                ),
                        ),
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10, widthDp = 400, heightDp = 600)
@Composable
private fun PlaybackInfoViewMpvHdrPreview() {
    FindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.padding(16.dp)) {
                PlaybackInfoView(
                    infoData =
                        PlaybackInfoData(
                            playback =
                                PlaybackSessionInfo(
                                    playerBackend = "MPV",
                                    streamType = "Direct Play",
                                    playerResolution = "3840x2160",
                                ),
                            media =
                                MediaContentInfo(
                                    container = "MKV",
                                    sizeText = "24.8 GiB",
                                    bitrateText = "42.5 Mbps",
                                    video =
                                        VideoStreamInfo(
                                            codec = "HEVC",
                                            profile = "Main 10",
                                            frameRate = "23.98 fps",
                                            bitDepth = "10 Bit",
                                            dynamicRange = "HDR10",
                                        ),
                                    audio =
                                        AudioStreamInfo(
                                            codec = "TRUEHD",
                                            channels = "7.1",
                                            sampleRate = "48000 Hz",
                                        ),
                                ),
                            nerdStats =
                                PlaybackNerdStats(
                                    droppedFrames = "0",
                                    bufferHealth = "18.0s",
                                    playbackStatus = "Playing",
                                    audioOutput = "AudioTrack",
                                    videoOutput = "gpu-next (EGL · HDR10)",
                                    bufferHealthHistory = listOf(14f, 16f, 17.5f, 18f),
                                ),
                        ),
                )
            }
        }
    }
}

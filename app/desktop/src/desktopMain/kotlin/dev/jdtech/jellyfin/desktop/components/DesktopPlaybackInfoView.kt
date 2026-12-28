package dev.jdtech.jellyfin.desktop.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.theme.CentralShapes
import dev.jdtech.jellyfin.core.presentation.theme.PlayerSheetContainer
import dev.jdtech.jellyfin.core.presentation.theme.SharedFindroidTheme
import dev.jdtech.jellyfin.desktop.resources.Res
import dev.jdtech.jellyfin.desktop.resources.playback_info_audio_output
import dev.jdtech.jellyfin.desktop.resources.playback_info_audio_section
import dev.jdtech.jellyfin.desktop.resources.playback_info_bit_depth
import dev.jdtech.jellyfin.desktop.resources.playback_info_bit_depth_value
import dev.jdtech.jellyfin.desktop.resources.playback_info_bitrate
import dev.jdtech.jellyfin.desktop.resources.playback_info_buffer_health_graph
import dev.jdtech.jellyfin.desktop.resources.playback_info_channels
import dev.jdtech.jellyfin.desktop.resources.playback_info_channels_value
import dev.jdtech.jellyfin.desktop.resources.playback_info_codec
import dev.jdtech.jellyfin.desktop.resources.playback_info_container
import dev.jdtech.jellyfin.desktop.resources.playback_info_direct_play
import dev.jdtech.jellyfin.desktop.resources.playback_info_direct_stream
import dev.jdtech.jellyfin.desktop.resources.playback_info_dropped_frames
import dev.jdtech.jellyfin.desktop.resources.playback_info_dynamic_range
import dev.jdtech.jellyfin.desktop.resources.playback_info_framerate
import dev.jdtech.jellyfin.desktop.resources.playback_info_nerd_stats_section
import dev.jdtech.jellyfin.desktop.resources.playback_info_original_section
import dev.jdtech.jellyfin.desktop.resources.playback_info_playback_section
import dev.jdtech.jellyfin.desktop.resources.playback_info_playback_status
import dev.jdtech.jellyfin.desktop.resources.playback_info_player
import dev.jdtech.jellyfin.desktop.resources.playback_info_player_dimensions
import dev.jdtech.jellyfin.desktop.resources.playback_info_profile
import dev.jdtech.jellyfin.desktop.resources.playback_info_sample_rate
import dev.jdtech.jellyfin.desktop.resources.playback_info_sample_rate_value
import dev.jdtech.jellyfin.desktop.resources.playback_info_size
import dev.jdtech.jellyfin.desktop.resources.playback_info_status_buffering
import dev.jdtech.jellyfin.desktop.resources.playback_info_status_ended
import dev.jdtech.jellyfin.desktop.resources.playback_info_status_idle
import dev.jdtech.jellyfin.desktop.resources.playback_info_status_paused
import dev.jdtech.jellyfin.desktop.resources.playback_info_status_playing
import dev.jdtech.jellyfin.desktop.resources.playback_info_stream_type
import dev.jdtech.jellyfin.desktop.resources.playback_info_syncplay_device
import dev.jdtech.jellyfin.desktop.resources.playback_info_syncplay_method_none
import dev.jdtech.jellyfin.desktop.resources.playback_info_syncplay_section
import dev.jdtech.jellyfin.desktop.resources.playback_info_syncplay_server
import dev.jdtech.jellyfin.desktop.resources.playback_info_syncplay_sync_method
import dev.jdtech.jellyfin.desktop.resources.playback_info_syncplay_synced_with
import dev.jdtech.jellyfin.desktop.resources.playback_info_syncplay_time_diff
import dev.jdtech.jellyfin.desktop.resources.playback_info_syncplay_time_offset
import dev.jdtech.jellyfin.desktop.resources.playback_info_transcode
import dev.jdtech.jellyfin.desktop.resources.playback_info_transcode_audio_codec
import dev.jdtech.jellyfin.desktop.resources.playback_info_transcode_bitrate
import dev.jdtech.jellyfin.desktop.resources.playback_info_transcode_reasons
import dev.jdtech.jellyfin.desktop.resources.playback_info_transcode_resolution
import dev.jdtech.jellyfin.desktop.resources.playback_info_transcode_section
import dev.jdtech.jellyfin.desktop.resources.playback_info_transcode_video_codec
import dev.jdtech.jellyfin.desktop.resources.playback_info_video_output
import dev.jdtech.jellyfin.desktop.resources.playback_info_video_section
import dev.jdtech.jellyfin.models.FindroidMediaStream
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.FindroidSource
import dev.jdtech.jellyfin.models.FindroidSourceType
import dev.jdtech.jellyfin.models.FindroidVideoRangeType
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import dev.jdtech.jellyfin.player.core.controller.PlaybackStatus
import dev.jdtech.jellyfin.player.core.controller.PlayerState
import dev.jdtech.jellyfin.player.core.controller.PlayerStatsInfo
import java.net.URLDecoder
import java.util.Locale
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val BUFFER_HISTORY_CAPACITY = 60
private const val BYTES_PER_MIB = 1024.0 * 1024.0
private const val BYTES_PER_GIB = BYTES_PER_MIB * 1024.0
private val CAMEL_CASE_BOUNDARY = Regex("([a-z0-9])([A-Z])")

/** Extracts and humanizes `TranscodeReasons` query parameters from a Jellyfin stream URL. */
fun parseDesktopTranscodeReasons(url: String?): List<String> {
    if (url.isNullOrBlank()) return emptyList()
    val query = url.substringAfter('?', missingDelimiterValue = "")
    if (query.isEmpty()) return emptyList()
    val rawParam =
        query
            .substringBefore('#')
            .split('&')
            .firstNotNullOfOrNull { pair ->
                val eqIdx = pair.indexOf('=')
                if (eqIdx <= 0) return@firstNotNullOfOrNull null
                val key = pair.substring(0, eqIdx)
                if (key.equals("TranscodeReasons", ignoreCase = true)) {
                    runCatching { URLDecoder.decode(pair.substring(eqIdx + 1), "UTF-8") }
                        .getOrNull()
                } else {
                    null
                }
            }
            ?.takeIf { it.isNotBlank() } ?: return emptyList()
    return rawParam.split(',').mapNotNull { token ->
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return@mapNotNull null
        trimmed
            .replace('_', ' ')
            .replace(CAMEL_CASE_BOUNDARY, "$1 $2")
            .lowercase(Locale.ROOT)
            .replaceFirstChar { it.uppercase(Locale.ROOT) }
    }
}

/**
 * Desktop playback info view matching Android tablet's `PlaybackInfoView` layout, styling, and
 * rolling 60-sample buffer health graph.
 */
@Composable
fun DesktopPlaybackInfoView(
    state: PlayerState,
    source: FindroidSource? = null,
    isSyncPlayActive: Boolean = false,
    syncPlayTimeOffsetMs: Double? = null,
    syncPlayDriftMs: Double? = null,
    syncPlayIsCalibrated: Boolean = true,
    syncPlaySyncMethod: String? = null,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(bottom = 24.dp),
) {
    val latestState by rememberUpdatedState(state)
    val bufferHistory = remember { mutableStateListOf<Float>() }

    LaunchedEffect(Unit) {
        while (isActive) {
            val s = latestState
            val sample =
                (s.stats.bufferHealthSeconds
                        ?: ((s.bufferedPositionMs - s.positionMs).coerceAtLeast(0L) / 1000f))
                    .coerceAtLeast(0f)
            bufferHistory.add(sample)
            if (bufferHistory.size > BUFFER_HISTORY_CAPACITY) {
                bufferHistory.removeAt(0)
            }
            delay(1000L.milliseconds)
        }
    }

    DesktopPlaybackInfoContent(
        state = state,
        source = source,
        isSyncPlayActive = isSyncPlayActive,
        syncPlayTimeOffsetMs = syncPlayTimeOffsetMs,
        syncPlayDriftMs = syncPlayDriftMs,
        syncPlayIsCalibrated = syncPlayIsCalibrated,
        syncPlaySyncMethod = syncPlaySyncMethod,
        bufferHistory = bufferHistory,
        modifier = modifier,
        contentPadding = contentPadding,
    )
}

@Composable
private fun DesktopPlaybackInfoContent(
    state: PlayerState,
    source: FindroidSource?,
    isSyncPlayActive: Boolean,
    syncPlayTimeOffsetMs: Double?,
    syncPlayDriftMs: Double?,
    syncPlayIsCalibrated: Boolean = true,
    syncPlaySyncMethod: String? = null,
    bufferHistory: List<Float>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(bottom = 24.dp),
) {
    val isTranscoding = state.stats.playMethod == FindroidPlayMethod.TRANSCODE
    val transcodeReasons =
        remember(source?.transcodingUrl, state.currentRequest?.streamUrl, isTranscoding) {
            if (isTranscoding) {
                parseDesktopTranscodeReasons(
                    source?.transcodingUrl ?: state.currentRequest?.streamUrl,
                )
            } else {
                emptyList()
            }
        }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { PlaybackSessionSectionCard(state = state) }

        if (isSyncPlayActive) {
            item {
                SyncPlaySectionCard(
                    timeOffsetMs = syncPlayTimeOffsetMs,
                    driftMs = syncPlayDriftMs,
                    isCalibrated = syncPlayIsCalibrated,
                    syncMethod = syncPlaySyncMethod,
                )
            }
        }

        if (isTranscoding) {
            item {
                TranscodeSectionCard(
                    stats = state.stats,
                    reasons = transcodeReasons,
                )
            }
        }

        item {
            MediaContentSectionCard(
                state = state,
                source = source,
                isTranscoding = isTranscoding,
            )
        }

        item {
            NerdStatsSectionCard(
                state = state,
                bufferHistory = bufferHistory,
            )
        }
    }
}

@Composable
private fun PlaybackSessionSectionCard(state: PlayerState) {
    val streamType =
        when (state.stats.playMethod) {
            FindroidPlayMethod.DIRECT_PLAY -> stringResource(Res.string.playback_info_direct_play)
            FindroidPlayMethod.DIRECT_STREAM ->
                stringResource(Res.string.playback_info_direct_stream)
            FindroidPlayMethod.TRANSCODE -> stringResource(Res.string.playback_info_transcode)
        }
    val dimensions =
        if (state.stats.width != null && state.stats.height != null) {
            "${state.stats.width}x${state.stats.height}"
        } else {
            null
        }

    DesktopPlaybackInfoSectionCard(
        title = stringResource(Res.string.playback_info_playback_section),
    ) {
        DesktopPlaybackInfoRow(
            label = stringResource(Res.string.playback_info_player),
            value = state.stats.backendName.ifBlank { "libmpv" },
        )
        DesktopPlaybackInfoRow(
            label = stringResource(Res.string.playback_info_stream_type),
            value = streamType,
        )
        dimensions?.let {
            DesktopPlaybackInfoRow(
                label = stringResource(Res.string.playback_info_player_dimensions),
                value = it,
            )
        }
    }
}

@Composable
private fun SyncPlaySectionCard(
    timeOffsetMs: Double?,
    driftMs: Double?,
    isCalibrated: Boolean,
    syncMethod: String?,
) {
    DesktopPlaybackInfoSectionCard(
        title = stringResource(Res.string.playback_info_syncplay_section),
    ) {
        DesktopPlaybackInfoRow(
            label = stringResource(Res.string.playback_info_syncplay_synced_with),
            value =
                stringResource(
                    if (isCalibrated) Res.string.playback_info_syncplay_server
                    else Res.string.playback_info_syncplay_device,
                ),
        )
        timeOffsetMs?.let {
            DesktopPlaybackInfoRow(
                label = stringResource(Res.string.playback_info_syncplay_time_offset),
                value = String.format(Locale.US, "%.2f ms", it),
            )
        }
        driftMs?.let {
            DesktopPlaybackInfoRow(
                label = stringResource(Res.string.playback_info_syncplay_time_diff),
                value = String.format(Locale.US, "%.2f ms", it),
            )
        }
        DesktopPlaybackInfoRow(
            label = stringResource(Res.string.playback_info_syncplay_sync_method),
            value = syncMethod ?: stringResource(Res.string.playback_info_syncplay_method_none),
        )
    }
}

@Composable
private fun TranscodeSectionCard(
    stats: PlayerStatsInfo,
    reasons: List<String>,
) {
    val resolution =
        if (stats.width != null && stats.height != null) {
            "${stats.width}x${stats.height}"
        } else {
            null
        }
    val bitrateBps =
        stats.bitrateBps
            ?: ((stats.videoBitrateBps ?: 0L) + (stats.audioBitrateBps ?: 0L)).takeIf { it > 0L }

    DesktopPlaybackInfoSectionCard(
        title = stringResource(Res.string.playback_info_transcode_section),
    ) {
        stats.videoCodec
            ?.takeIf { it.isNotBlank() }
            ?.let {
                DesktopPlaybackInfoRow(
                    label = stringResource(Res.string.playback_info_transcode_video_codec),
                    value = it.uppercase(Locale.ROOT),
                )
            }
        stats.audioCodec
            ?.takeIf { it.isNotBlank() }
            ?.let {
                DesktopPlaybackInfoRow(
                    label = stringResource(Res.string.playback_info_transcode_audio_codec),
                    value = it.uppercase(Locale.ROOT),
                )
            }
        resolution?.let {
            DesktopPlaybackInfoRow(
                label = stringResource(Res.string.playback_info_transcode_resolution),
                value = it,
            )
        }
        formatDesktopBitrate(bitrateBps)?.let {
            DesktopPlaybackInfoRow(
                label = stringResource(Res.string.playback_info_transcode_bitrate),
                value = it,
            )
        }
        if (reasons.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(Res.string.playback_info_transcode_reasons),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    fontWeight = FontWeight.Medium,
                )
                reasons.forEach { reason ->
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
    }
}

@Composable
private fun MediaContentSectionCard(
    state: PlayerState,
    source: FindroidSource?,
    isTranscoding: Boolean,
) {
    val videoStream = source?.mediaStreams?.firstOrNull { it.type == FindroidMediaStreamType.VIDEO }
    val audioStream =
        source?.mediaStreams?.firstOrNull {
            it.type == FindroidMediaStreamType.AUDIO &&
                state.selectedAudioTrackId != null &&
                it.index == state.selectedAudioTrackId
        }
            ?: source?.mediaStreams?.firstOrNull {
                it.type == FindroidMediaStreamType.AUDIO && it.isDefault == true
            }
            ?: source?.mediaStreams?.firstOrNull { it.type == FindroidMediaStreamType.AUDIO }

    val container =
        (source?.container ?: if (!isTranscoding) state.stats.container else null)
            ?.takeIf { it.isNotBlank() }
            ?.uppercase(Locale.ROOT)
    val sizeText = source?.size?.let(::formatDesktopFileSize)
    val bitrateText =
        formatDesktopBitrate(
            source?.bitrate?.toLong()?.takeIf { it > 0L }
                ?: if (!isTranscoding) state.stats.bitrateBps else null,
        )

    val videoCodec =
        (videoStream?.codec ?: if (!isTranscoding) state.stats.videoCodec else null)
            ?.takeIf { it.isNotBlank() }
            ?.uppercase(Locale.ROOT)
    val videoProfile =
        (videoStream?.profile ?: if (!isTranscoding) state.stats.videoProfile else null)?.takeIf {
            it.isNotBlank()
        }
    val videoFrameRate =
        formatDesktopFrameRate(
            videoStream?.frameRate ?: if (!isTranscoding) state.stats.fps?.toFloat() else null,
        )
    val videoBitDepth =
        (videoStream?.bitDepth ?: if (!isTranscoding) state.stats.bitDepth else null)
            ?.takeIf { it > 0 }
            ?.let { stringResource(Res.string.playback_info_bit_depth_value, it) }
    val videoDynamicRange =
        formatDesktopDynamicRange(videoStream)
            ?: if (!isTranscoding) state.stats.dynamicRange?.takeIf { it.isNotBlank() } else null

    val audioCodec =
        (audioStream?.codec ?: if (!isTranscoding) state.stats.audioCodec else null)
            ?.takeIf { it.isNotBlank() }
            ?.uppercase(Locale.ROOT)
    val audioChannels =
        audioStream?.channelLayout?.takeIf { it.isNotBlank() }
            ?: (audioStream?.channels ?: if (!isTranscoding) state.stats.audioChannels else null)
                ?.takeIf { it > 0 }
                ?.let { stringResource(Res.string.playback_info_channels_value, it) }
    val audioSampleRate =
        (audioStream?.sampleRate ?: if (!isTranscoding) state.stats.audioSampleRate else null)
            ?.takeIf { it > 0 }
            ?.let { stringResource(Res.string.playback_info_sample_rate_value, it) }

    val hasVideoDetails =
        listOf(videoCodec, videoProfile, videoFrameRate, videoBitDepth, videoDynamicRange).any {
            it != null
        }
    val hasAudioDetails = listOf(audioCodec, audioChannels, audioSampleRate).any { it != null }

    DesktopPlaybackInfoSectionCard(
        title = stringResource(Res.string.playback_info_original_section),
    ) {
        container?.let {
            DesktopPlaybackInfoRow(
                label = stringResource(Res.string.playback_info_container),
                value = it,
            )
        }
        sizeText?.let {
            DesktopPlaybackInfoRow(
                label = stringResource(Res.string.playback_info_size),
                value = it,
            )
        }
        bitrateText?.let {
            DesktopPlaybackInfoRow(
                label = stringResource(Res.string.playback_info_bitrate),
                value = it,
            )
        }
        if (hasVideoDetails) {
            DesktopPlaybackInfoSubSection(
                title = stringResource(Res.string.playback_info_video_section),
            ) {
                videoCodec?.let {
                    DesktopPlaybackInfoRow(
                        label = stringResource(Res.string.playback_info_codec),
                        value = it,
                    )
                }
                videoProfile?.let {
                    DesktopPlaybackInfoRow(
                        label = stringResource(Res.string.playback_info_profile),
                        value = it,
                    )
                }
                videoFrameRate?.let {
                    DesktopPlaybackInfoRow(
                        label = stringResource(Res.string.playback_info_framerate),
                        value = it,
                    )
                }
                videoBitDepth?.let {
                    DesktopPlaybackInfoRow(
                        label = stringResource(Res.string.playback_info_bit_depth),
                        value = it,
                    )
                }
                videoDynamicRange?.let {
                    DesktopPlaybackInfoRow(
                        label = stringResource(Res.string.playback_info_dynamic_range),
                        value = it,
                    )
                }
            }
        }
        if (hasAudioDetails) {
            DesktopPlaybackInfoSubSection(
                title = stringResource(Res.string.playback_info_audio_section),
            ) {
                audioCodec?.let {
                    DesktopPlaybackInfoRow(
                        label = stringResource(Res.string.playback_info_codec),
                        value = it,
                    )
                }
                audioChannels?.let {
                    DesktopPlaybackInfoRow(
                        label = stringResource(Res.string.playback_info_channels),
                        value = it,
                    )
                }
                audioSampleRate?.let {
                    DesktopPlaybackInfoRow(
                        label = stringResource(Res.string.playback_info_sample_rate),
                        value = it,
                    )
                }
            }
        }
    }
}

@Composable
private fun NerdStatsSectionCard(
    state: PlayerState,
    bufferHistory: List<Float>,
) {
    val playbackStatus =
        when {
            state.isBuffering ||
                state.status == PlaybackStatus.BUFFERING ||
                state.status == PlaybackStatus.LOADING ->
                stringResource(Res.string.playback_info_status_buffering)
            state.status == PlaybackStatus.ENDED ->
                stringResource(Res.string.playback_info_status_ended)
            state.status == PlaybackStatus.IDLE ->
                stringResource(Res.string.playback_info_status_idle)
            state.isPlaying -> stringResource(Res.string.playback_info_status_playing)
            else -> stringResource(Res.string.playback_info_status_paused)
        }
    val droppedFrames =
        when {
            state.stats.droppedFrames != null && state.stats.decoderDroppedFrames != null ->
                "${state.stats.droppedFrames} / ${state.stats.decoderDroppedFrames}"
            state.stats.droppedFrames != null -> state.stats.droppedFrames.toString()
            state.stats.decoderDroppedFrames != null -> "0 / ${state.stats.decoderDroppedFrames}"
            else -> "0"
        }

    DesktopPlaybackInfoSectionCard(
        title = stringResource(Res.string.playback_info_nerd_stats_section),
    ) {
        DesktopPlaybackInfoRow(
            label = stringResource(Res.string.playback_info_playback_status),
            value = playbackStatus,
        )
        state.stats.audioOutput
            ?.takeIf { it.isNotBlank() }
            ?.let {
                DesktopPlaybackInfoRow(
                    label = stringResource(Res.string.playback_info_audio_output),
                    value = it,
                )
            }
        state.stats.videoOutput
            ?.takeIf { it.isNotBlank() }
            ?.let {
                DesktopPlaybackInfoRow(
                    label = stringResource(Res.string.playback_info_video_output),
                    value = it,
                )
            }
        DesktopPlaybackInfoRow(
            label = stringResource(Res.string.playback_info_dropped_frames),
            value = droppedFrames,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(Res.string.playback_info_buffer_health_graph),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium,
            )
            DesktopSimpleStatGraph(
                data = bufferHistory,
                lineColor = MaterialTheme.colorScheme.tertiary,
                unit = "s",
            )
        }
    }
}

@Composable
private fun DesktopPlaybackInfoSectionCard(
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

@Composable
private fun DesktopPlaybackInfoSubSection(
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

@Composable
private fun DesktopPlaybackInfoRow(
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

@Composable
private fun DesktopSimpleStatGraph(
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
                text = String.format(Locale.US, "max: %.1f %s", maxVal, unit).trim(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
            Text(
                text = String.format(Locale.US, "%.1f %s", latestVal, unit).trim(),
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
            drawDesktopStatGraph(
                data = data,
                maxVal = maxVal,
                lineColor = lineColor,
            )
        }
    }
}

private fun DrawScope.drawDesktopStatGraph(
    data: List<Float>,
    maxVal: Float,
    lineColor: Color,
    strokeWidth: Dp = 2.dp,
    verticalPadding: Dp = 3.dp,
    historyCapacity: Int = BUFFER_HISTORY_CAPACITY,
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f || data.isEmpty()) return

    val stepX = width / (historyCapacity - 1).toFloat()
    val strokePath = Path()
    val fillPath = Path()
    val vPadPx = verticalPadding.toPx()
    val usableHeight = height - (vPadPx * 2)

    var firstX = width
    data.forEachIndexed { i, value ->
        val secondsAgo = (data.size - 1) - i
        val x = (width - (secondsAgo * stepX)).coerceIn(0f, width)
        val normalizedY = if (maxVal > 0f) (value / maxVal).coerceIn(0f, 1f) else 0f
        val y = height - (normalizedY * usableHeight) - vPadPx

        if (i == 0) {
            firstX = x
            strokePath.moveTo(x, y)
            fillPath.moveTo(x, height)
            fillPath.lineTo(x, y)
        } else {
            strokePath.lineTo(x, y)
            fillPath.lineTo(x, y)
        }
    }

    fillPath.lineTo(width, height)
    fillPath.lineTo(firstX, height)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush =
            Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent),
                startY = 0f,
                endY = height,
            ),
    )
    drawPath(
        path = strokePath,
        color = lineColor,
        style = Stroke(width = strokeWidth.toPx()),
    )
}

private fun formatDesktopFileSize(bytes: Long): String? {
    if (bytes <= 0L) return null
    return if (bytes >= BYTES_PER_GIB) {
        String.format(Locale.US, "%.1f GiB", bytes / BYTES_PER_GIB)
    } else {
        String.format(Locale.US, "%.1f MiB", bytes / BYTES_PER_MIB)
    }
}

private fun formatDesktopBitrate(bps: Long?): String? {
    if (bps == null || bps <= 0L) return null
    return if (bps >= 1_000_000L) {
        String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
    } else {
        String.format(Locale.US, "%.0f kbps", bps / 1_000.0)
    }
}

private fun formatDesktopFrameRate(fps: Float?): String? {
    if (fps == null || fps <= 0f) return null
    return String.format(Locale.US, "%.2f fps", fps)
}

private fun formatDesktopDynamicRange(stream: FindroidMediaStream?): String? {
    if (stream == null) return null
    stream.videoDoViTitle
        ?.takeIf { it.isNotBlank() }
        ?.let {
            return it
        }
    return stream.videoRangeType
        ?.takeIf { it != FindroidVideoRangeType.UNKNOWN }
        ?.name
        ?.replace('_', ' ')
}

@Preview
@Composable
private fun DesktopPlaybackInfoViewDirectPlayHdrPreview() {
    val sampleSource =
        FindroidSource(
            id = "src-1",
            name = "4K Remux",
            type = FindroidSourceType.REMOTE,
            path = "/media/movie.mkv",
            size = (24.8 * BYTES_PER_GIB).toLong(),
            container = "mkv",
            bitrate = 42_500_000,
            mediaStreams =
                listOf(
                    FindroidMediaStream(
                        title = "Video",
                        displayTitle = "4K HEVC HDR10",
                        language = "und",
                        type = FindroidMediaStreamType.VIDEO,
                        codec = "hevc",
                        isExternal = false,
                        path = null,
                        channelLayout = null,
                        videoRangeType = FindroidVideoRangeType.HDR10,
                        height = 2160,
                        width = 3840,
                        videoDoViTitle = null,
                        index = 0,
                        isDefault = true,
                        bitDepth = 10,
                        frameRate = 23.976f,
                        profile = "Main 10",
                    ),
                    FindroidMediaStream(
                        title = "English TrueHD",
                        displayTitle = "English TrueHD 7.1",
                        language = "eng",
                        type = FindroidMediaStreamType.AUDIO,
                        codec = "truehd",
                        isExternal = false,
                        path = null,
                        channelLayout = "7.1",
                        videoRangeType = null,
                        height = null,
                        width = null,
                        videoDoViTitle = null,
                        index = 1,
                        isDefault = true,
                        channels = 8,
                        sampleRate = 48_000,
                    ),
                ),
        )
    val sampleState =
        PlayerState(
            status = PlaybackStatus.READY,
            isPlaying = true,
            selectedAudioTrackId = 1,
            stats =
                PlayerStatsInfo(
                    backendName = "libmpv",
                    playMethod = FindroidPlayMethod.DIRECT_PLAY,
                    videoCodec = "hevc",
                    audioCodec = "truehd",
                    container = "mkv",
                    width = 3840,
                    height = 2160,
                    droppedFrames = 0L,
                    audioOutput = "wasapi",
                    videoOutput = "libmpv-sw (d3d11va-copy)",
                    bufferHealthSeconds = 18.0f,
                ),
        )
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.width(380.dp).padding(16.dp)) {
                DesktopPlaybackInfoContent(
                    state = sampleState,
                    source = sampleSource,
                    isSyncPlayActive = false,
                    syncPlayTimeOffsetMs = null,
                    syncPlayDriftMs = null,
                    bufferHistory = listOf(12f, 13.5f, 14f, 15.8f, 16.5f, 17.2f, 18.0f),
                )
            }
        }
    }
}

@Preview
@Composable
private fun DesktopPlaybackInfoViewTranscodeSyncPlayPreview() {
    val transcodeUrl =
        "https://jellyfin.example.com/Videos/1/master.m3u8?TranscodeReasons=VideoBitrateNotSupported,AudioCodecNotSupported"
    val sampleSource =
        FindroidSource(
            id = "src-2",
            name = "1080p Bluray",
            type = FindroidSourceType.REMOTE,
            path = "/media/show.mkv",
            size = (5.1 * BYTES_PER_GIB).toLong(),
            container = "mkv",
            bitrate = 12_400_000,
            transcodingUrl = transcodeUrl,
            mediaStreams =
                listOf(
                    FindroidMediaStream(
                        title = "Video",
                        displayTitle = "1080p HEVC",
                        language = "und",
                        type = FindroidMediaStreamType.VIDEO,
                        codec = "hevc",
                        isExternal = false,
                        path = null,
                        channelLayout = null,
                        videoRangeType = FindroidVideoRangeType.SDR,
                        height = 1080,
                        width = 1920,
                        videoDoViTitle = null,
                        index = 0,
                        isDefault = true,
                        bitDepth = 8,
                        frameRate = 23.976f,
                        profile = "Main",
                    ),
                    FindroidMediaStream(
                        title = "English DTS",
                        displayTitle = "English DTS 5.1",
                        language = "eng",
                        type = FindroidMediaStreamType.AUDIO,
                        codec = "dts",
                        isExternal = false,
                        path = null,
                        channelLayout = "5.1",
                        videoRangeType = null,
                        height = null,
                        width = null,
                        videoDoViTitle = null,
                        index = 1,
                        isDefault = true,
                        channels = 6,
                        sampleRate = 48_000,
                    ),
                ),
        )
    val sampleState =
        PlayerState(
            status = PlaybackStatus.READY,
            isPlaying = true,
            currentRequest =
                MediaPlaybackRequest(
                    itemId = Uuid.parse("00000000-0000-0000-0000-000000000001"),
                    streamUrl = transcodeUrl,
                    title = "Sample Episode",
                    playMethod = FindroidPlayMethod.TRANSCODE,
                ),
            selectedAudioTrackId = 1,
            stats =
                PlayerStatsInfo(
                    backendName = "libmpv",
                    playMethod = FindroidPlayMethod.TRANSCODE,
                    videoCodec = "h264",
                    audioCodec = "aac",
                    width = 1920,
                    height = 1080,
                    bitrateBps = 4_300_000L,
                    droppedFrames = 1L,
                    decoderDroppedFrames = 0L,
                    audioOutput = "wasapi",
                    videoOutput = "libmpv-sw (auto-copy)",
                    bufferHealthSeconds = 14.6f,
                ),
        )
    SharedFindroidTheme(darkTheme = true) {
        Surface(color = PlayerSheetContainer) {
            Box(modifier = Modifier.width(380.dp).padding(16.dp)) {
                DesktopPlaybackInfoContent(
                    state = sampleState,
                    source = sampleSource,
                    isSyncPlayActive = true,
                    syncPlayTimeOffsetMs = 791.5,
                    syncPlayDriftMs = 24.36,
                    syncPlayIsCalibrated = true,
                    syncPlaySyncMethod = "SpeedToSync (×1.02)",
                    bufferHistory = listOf(8.5f, 10.2f, 11.4f, 12.8f, 13.5f, 14.1f, 14.6f),
                )
            }
        }
    }
}

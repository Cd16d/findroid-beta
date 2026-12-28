package dev.jdtech.jellyfin.models

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.uuid.Uuid

@Entity(tableName = "mediastreams")
data class FindroidMediaStreamDto(
    @PrimaryKey val id: Uuid,
    val sourceId: String,
    val title: String,
    val displayTitle: String?,
    val language: String,
    val type: FindroidMediaStreamType,
    val codec: String,
    val isExternal: Boolean,
    val path: String,
    val channelLayout: String?,
    val videoRangeType: String?,
    val height: Int?,
    val width: Int?,
    val videoDoViTitle: String?,
    val downloadId: Long? = null,
    val isDefault: Boolean?,
    val isForced: Boolean? = false,
    val isHearingImpaired: Boolean? = false,
)

fun FindroidMediaStream.toFindroidMediaStreamDto(
    id: Uuid,
    sourceId: String,
    path: String,
): FindroidMediaStreamDto =
    FindroidMediaStreamDto(
        id = id,
        sourceId = sourceId,
        title = title,
        displayTitle = displayTitle,
        language = language,
        type = type,
        codec = codec,
        isExternal = isExternal,
        path = path,
        channelLayout = channelLayout,
        videoRangeType = videoRangeType?.name,
        height = height,
        width = width,
        videoDoViTitle = videoDoViTitle,
        isDefault = isDefault,
        isForced = isForced,
        isHearingImpaired = isHearingImpaired,
    )

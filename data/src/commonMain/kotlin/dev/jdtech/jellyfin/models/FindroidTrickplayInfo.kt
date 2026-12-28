package dev.jdtech.jellyfin.models

import kotlinx.serialization.Serializable

@Serializable
data class FindroidTrickplayInfo(
    val width: Int,
    val height: Int,
    val tileWidth: Int,
    val tileHeight: Int,
    val thumbnailCount: Int,
    val interval: Int,
    val bandwidth: Int,
)

fun FindroidTrickplayInfoDto.toFindroidTrickplayInfo(): FindroidTrickplayInfo =
    FindroidTrickplayInfo(
        width = width,
        height = height,
        tileWidth = tileWidth,
        tileHeight = tileHeight,
        thumbnailCount = thumbnailCount,
        interval = interval,
        bandwidth = bandwidth,
    )

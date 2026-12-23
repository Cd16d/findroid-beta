package dev.jdtech.jellyfin.models

import kotlin.uuid.Uuid

interface FindroidItem {
    val id: Uuid
    val name: String
    val originalTitle: String?
    val overview: String
    val played: Boolean
    val favorite: Boolean
    val canPlay: Boolean
    val canDownload: Boolean
    val sources: List<FindroidSource>
    val runtimeTicks: Long
    val playbackPositionTicks: Long
    val unplayedItemCount: Int?
    val images: FindroidImages
    val chapters: List<FindroidChapter>
    val additionalParts: List<FindroidPart>
}

fun FindroidItem.isDownloading(): Boolean =
    sources.filter { it.type == FindroidSourceType.LOCAL }.any { it.path.endsWith(".download") }

fun FindroidItem.isDownloaded(): Boolean =
    sources.filter { it.type == FindroidSourceType.LOCAL }.any { !it.path.endsWith(".download") }

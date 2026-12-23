package dev.jdtech.jellyfin.models

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import kotlin.uuid.Uuid

data class FindroidPart(
    override val id: Uuid,
    override val name: String,
    override val originalTitle: String? = null,
    override val overview: String = "",
    override val played: Boolean,
    override val favorite: Boolean,
    override val canPlay: Boolean = true,
    override val canDownload: Boolean = true,
    override val sources: List<FindroidSource>,
    override val runtimeTicks: Long,
    override val playbackPositionTicks: Long,
    override val unplayedItemCount: Int? = null,
    override val images: FindroidImages,
    override val chapters: List<FindroidChapter> = emptyList(),
    override val trickplayInfo: Map<String, FindroidTrickplayInfo>? = null,
    val parentName: String = "",
    val parentIndexNumber: Int? = null,
    val indexNumber: Int? = null,
    val indexNumberEnd: Int? = null,
    override val additionalParts: List<FindroidPart> = emptyList(),
) : FindroidItem, FindroidSources

suspend fun FindroidPartDto.toFindroidPart(
    database: ServerDatabaseDao,
    userId: Uuid,
): FindroidPart {
    val userData = database.getUserDataOrCreateNew(id, userId)
    val isDownloaded = database.isItemDownloadedForUser(userId, id)
    val sources =
        if (isDownloaded) database.getSources(id).map { it.toFindroidSource(database) }
        else emptyList()
    val trickplayInfos = mutableMapOf<String, FindroidTrickplayInfo>()
    for (source in sources) {
        database.getTrickplayInfo(source.id)?.toFindroidTrickplayInfo()?.let {
            trickplayInfos[source.id] = it
        }
    }
    return FindroidPart(
        id = id,
        name = name,
        played = userData.played,
        favorite = userData.favorite,
        sources = sources,
        runtimeTicks = runtimeTicks,
        playbackPositionTicks = userData.playbackPositionTicks,
        images = toLocalFindroidImages(itemId = id),
        trickplayInfo = trickplayInfos,
        parentName = parentName.orEmpty(),
        parentIndexNumber = parentIndexNumber,
        indexNumber = indexNumber,
        indexNumberEnd = indexNumberEnd,
    )
}

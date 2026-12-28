package dev.jdtech.jellyfin.models

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDateTime

data class FindroidEpisode(
    override val id: Uuid,
    override val name: String,
    override val originalTitle: String?,
    override val overview: String,
    val indexNumber: Int,
    val indexNumberEnd: Int?,
    val parentIndexNumber: Int,
    override val sources: List<FindroidSource>,
    override val played: Boolean,
    override val favorite: Boolean,
    override val canPlay: Boolean,
    override val canDownload: Boolean,
    override val runtimeTicks: Long,
    override val playbackPositionTicks: Long,
    val premiereDate: LocalDateTime?,
    val seriesId: Uuid,
    val seriesName: String,
    val seasonId: Uuid,
    val seasonName: String?,
    val communityRating: Float?,
    val criticRating: Float? = null,
    val providerIds: Map<String, String> = emptyMap(),
    val people: List<FindroidItemPerson>,
    override val unplayedItemCount: Int? = null,
    val missing: Boolean = false,
    override val images: FindroidImages,
    override val chapters: List<FindroidChapter>,
    override val trickplayInfo: Map<String, FindroidTrickplayInfo>?,
    override val additionalParts: List<FindroidPart> = emptyList(),
) : FindroidItem, FindroidSources

suspend fun FindroidEpisodeDto.toFindroidEpisode(
    database: ServerDatabaseDao,
    userId: Uuid,
): FindroidEpisode {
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
    val episodeImages = toLocalFindroidImages(itemId = id)
    return FindroidEpisode(
        id = id,
        name = name,
        originalTitle = "",
        overview = overview,
        indexNumber = indexNumber,
        indexNumberEnd = indexNumberEnd,
        parentIndexNumber = parentIndexNumber,
        sources = sources,
        played = userData.played,
        favorite = userData.favorite,
        canPlay = isDownloaded,
        canDownload = false,
        runtimeTicks = runtimeTicks,
        playbackPositionTicks = userData.playbackPositionTicks,
        premiereDate = premiereDate,
        seriesId = seriesId,
        seriesName = seriesName,
        seasonId = seasonId,
        seasonName = null,
        communityRating = communityRating,
        criticRating = null,
        providerIds = emptyMap(),
        people = emptyList(),
        images = episodeImages,
        chapters = chapters ?: emptyList(),
        trickplayInfo = trickplayInfos,
        additionalParts =
            additionalPartIds
                ?.takeIf { it.isNotEmpty() }
                ?.let { database.getParts(it) }
                ?.map {
                    val part =
                        it.toFindroidPart(database, userId)
                            .copy(
                                parentName = name,
                                parentIndexNumber = parentIndexNumber,
                                indexNumber = indexNumber,
                                indexNumberEnd = indexNumberEnd,
                            )
                    part.copy(
                        images =
                            if (part.images.primary == null) {
                                part.images.copy(
                                    primary = episodeImages.primary,
                                    backdrop = part.images.backdrop ?: episodeImages.backdrop,
                                    logo = part.images.logo ?: episodeImages.logo,
                                    showPrimary =
                                        part.images.showPrimary ?: episodeImages.showPrimary,
                                    showBackdrop =
                                        part.images.showBackdrop ?: episodeImages.showBackdrop,
                                    showLogo = part.images.showLogo ?: episodeImages.showLogo,
                                )
                            } else part.images,
                    )
                } ?: emptyList(),
    )
}

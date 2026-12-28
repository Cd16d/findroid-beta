package dev.jdtech.jellyfin.models

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDateTime

data class FindroidMovie(
    override val id: Uuid,
    override val name: String,
    override val originalTitle: String?,
    override val overview: String,
    override val sources: List<FindroidSource>,
    override val played: Boolean,
    override val favorite: Boolean,
    override val canPlay: Boolean,
    override val canDownload: Boolean,
    override val runtimeTicks: Long,
    override val playbackPositionTicks: Long,
    val premiereDate: LocalDateTime?,
    val people: List<FindroidItemPerson>,
    val genres: List<String>,
    val communityRating: Float?,
    val criticRating: Float? = null,
    val providerIds: Map<String, String> = emptyMap(),
    val officialRating: String?,
    val status: String,
    val productionYear: Int?,
    val endDate: LocalDateTime?,
    val trailer: String?,
    override val unplayedItemCount: Int? = null,
    override val images: FindroidImages,
    override val chapters: List<FindroidChapter>,
    override val trickplayInfo: Map<String, FindroidTrickplayInfo>?,
    override val additionalParts: List<FindroidPart> = emptyList(),
) : FindroidItem, FindroidSources

suspend fun FindroidMovieDto.toFindroidMovie(
    database: ServerDatabaseDao,
    userId: Uuid,
): FindroidMovie {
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
    val movieImages = toLocalFindroidImages(itemId = id)
    return FindroidMovie(
        id = id,
        name = name,
        originalTitle = originalTitle,
        overview = overview,
        played = userData.played,
        favorite = userData.favorite,
        runtimeTicks = runtimeTicks,
        playbackPositionTicks = userData.playbackPositionTicks,
        premiereDate = premiereDate,
        genres = emptyList(),
        people = emptyList(),
        communityRating = communityRating,
        criticRating = null,
        providerIds = emptyMap(),
        officialRating = officialRating,
        status = status,
        productionYear = productionYear,
        endDate = endDate,
        canDownload = false,
        canPlay = isDownloaded,
        sources = sources,
        trailer = null,
        images = movieImages,
        chapters = chapters ?: emptyList(),
        trickplayInfo = trickplayInfos,
        additionalParts =
            additionalPartIds
                ?.takeIf { it.isNotEmpty() }
                ?.let { database.getParts(it) }
                ?.map {
                    val part = it.toFindroidPart(database, userId).copy(parentName = name)
                    part.copy(
                        images =
                            if (part.images.primary == null) {
                                part.images.copy(
                                    primary = movieImages.primary,
                                    backdrop = part.images.backdrop ?: movieImages.backdrop,
                                    logo = part.images.logo ?: movieImages.logo,
                                )
                            } else part.images,
                    )
                } ?: emptyList(),
    )
}

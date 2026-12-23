package dev.jdtech.jellyfin.models

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.repository.JellyfinRepository
import kotlin.uuid.Uuid
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.BaseItemPerson
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.LocationType
import org.jellyfin.sdk.model.api.MediaProtocol
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.PlayAccess
import org.jellyfin.sdk.model.api.TrickplayInfoDto

private fun encodeQueryParam(value: String): String =
    java.net.URLEncoder.encode(value, Charsets.UTF_8.name())

private fun buildImageUrl(baseUrl: String, path: String, tag: String?): String {
    val clean = baseUrl.trimEnd('/')
    val cleanPath = path.trimStart('/')
    val base = "$clean/$cleanPath"
    return if (tag.isNullOrBlank()) base else "$base?tag=${encodeQueryParam(tag)}"
}

fun BaseItemDto.toFindroidImages(jellyfinRepository: JellyfinRepository): FindroidImages {
    val baseUrl = jellyfinRepository.getBaseUrl()
    val primary =
        imageTags?.get(ImageType.PRIMARY)?.let { tag ->
            FindroidImage(
                uri = buildImageUrl(baseUrl, "items/$id/Images/${ImageType.PRIMARY}", tag),
                blurHash =
                    imageBlurHashes?.get(ImageType.PRIMARY)?.let {
                        it[tag] ?: it.values.firstOrNull()
                    },
            )
        }
    val backdrop =
        (backdropImageTags?.firstOrNull() ?: imageTags?.get(ImageType.BACKDROP))?.let { tag ->
            FindroidImage(
                uri = buildImageUrl(baseUrl, "items/$id/Images/${ImageType.BACKDROP}/0", tag),
                blurHash =
                    imageBlurHashes?.get(ImageType.BACKDROP)?.let {
                        it[tag] ?: it.values.firstOrNull()
                    },
            )
        }
    val logo =
        imageTags?.get(ImageType.LOGO)?.let { tag ->
            FindroidImage(
                uri = buildImageUrl(baseUrl, "items/$id/Images/${ImageType.LOGO}", tag),
                blurHash =
                    imageBlurHashes?.get(ImageType.LOGO)?.let {
                        it[tag] ?: it.values.firstOrNull()
                    },
            )
        }
    val showPrimary = seriesPrimaryImageTag?.let { tag ->
        FindroidImage(
            uri = buildImageUrl(baseUrl, "items/$seriesId/Images/${ImageType.PRIMARY}", tag),
            blurHash =
                imageBlurHashes?.get(ImageType.PRIMARY)?.let { it[tag] ?: it.values.firstOrNull() },
        )
    }
    val showBackdrop = seriesPrimaryImageTag?.let { tag ->
        FindroidImage(
            uri = buildImageUrl(baseUrl, "items/$seriesId/Images/${ImageType.BACKDROP}/0", tag),
            blurHash =
                imageBlurHashes?.get(ImageType.BACKDROP)?.let {
                    it[tag] ?: it.values.firstOrNull()
                },
        )
    }
    val showLogo = seriesPrimaryImageTag?.let { tag ->
        FindroidImage(
            uri = buildImageUrl(baseUrl, "items/$seriesId/Images/${ImageType.LOGO}", tag),
            blurHash =
                imageBlurHashes?.get(ImageType.LOGO)?.let { it[tag] ?: it.values.firstOrNull() },
        )
    }
    return FindroidImages(
        primary = primary,
        backdrop = backdrop,
        logo = logo,
        showPrimary = showPrimary,
        showBackdrop = showBackdrop,
        showLogo = showLogo,
    )
}

fun BaseItemPerson.toFindroidImage(repository: JellyfinRepository): FindroidItemPersonImage {
    val baseUrl = repository.getBaseUrl()
    return FindroidItemPersonImage(
        uri =
            primaryImageTag?.let { tag ->
                buildImageUrl(baseUrl, "items/$id/Images/${ImageType.PRIMARY}", tag)
            },
        blurHash = imageBlurHashes?.get(ImageType.PRIMARY)?.get(primaryImageTag),
    )
}

fun BaseItemPerson.toFindroidPerson(repository: JellyfinRepository): FindroidItemPerson =
    FindroidItemPerson(
        id = id.toKotlinUuid(),
        name = name.orEmpty(),
        type = type.toDomain(),
        role = role.orEmpty(),
        image = toFindroidImage(repository),
    )

fun BaseItemDto.toFindroidChapters(): List<FindroidChapter> {
    val rawChapters = chapters ?: return emptyList()
    return rawChapters.mapIndexed { index, chapter ->
        val imageUri =
            chapter.imageTag?.let { tag ->
                if (tag.isNotBlank()) "/Items/$id/Images/Chapter/$index?tag=$tag" else null
            }
        FindroidChapter(
            startPosition = chapter.startPositionTicks / 10000,
            name = chapter.name,
            imageUri = imageUri,
        )
    }
}

fun TrickplayInfoDto.toFindroidTrickplayInfo(): FindroidTrickplayInfo =
    FindroidTrickplayInfo(
        width = width,
        height = height,
        tileWidth = tileWidth,
        tileHeight = tileHeight,
        thumbnailCount = thumbnailCount,
        interval = interval,
        bandwidth = bandwidth,
    )

private fun MediaSegmentType.toFindroidSegmentType(): FindroidSegmentType =
    when (this) {
        MediaSegmentType.UNKNOWN -> FindroidSegmentType.UNKNOWN
        MediaSegmentType.INTRO -> FindroidSegmentType.INTRO
        MediaSegmentType.OUTRO -> FindroidSegmentType.OUTRO
        MediaSegmentType.RECAP -> FindroidSegmentType.RECAP
        MediaSegmentType.PREVIEW -> FindroidSegmentType.PREVIEW
        MediaSegmentType.COMMERCIAL -> FindroidSegmentType.COMMERCIAL
    }

fun MediaSegmentDto.toFindroidSegment(): FindroidSegment =
    FindroidSegment(
        type = type.toFindroidSegmentType(),
        startTicks = startTicks / 10000,
        endTicks = endTicks / 10000,
    )

fun MediaStream.toFindroidMediaStream(jellyfinRepository: JellyfinRepository): FindroidMediaStream =
    FindroidMediaStream(
        title = title.orEmpty(),
        displayTitle = displayTitle,
        language = language.orEmpty(),
        type = type.toDomain(),
        codec = codec.orEmpty(),
        isExternal = isExternal,
        path = jellyfinRepository.getBaseUrl() + deliveryUrl,
        channelLayout = channelLayout,
        videoRangeType = videoRangeType.toDomain(),
        height = height,
        width = width,
        videoDoViTitle = videoDoViTitle,
        index = index,
        isDefault = isDefault,
        isForced = isForced,
        isHearingImpaired = isHearingImpaired,
        isOriginal = isOriginal,
        bitRate = bitRate,
        bitDepth = bitDepth,
        frameRate = realFrameRate ?: averageFrameRate,
        channels = channels,
        sampleRate = sampleRate,
        profile = profile,
        level = level,
        pixelFormat = pixelFormat,
    )

suspend fun MediaSourceInfo.toFindroidSource(
    jellyfinRepository: JellyfinRepository,
    itemId: Uuid,
    includePath: Boolean = false,
    playSessionId: String? = null,
    audioStreamIndex: Int? = null,
): FindroidSource {
    val path =
        if (includePath) {
            val transUrl = transcodingUrl
            if (!transUrl.isNullOrBlank()) {
                val cleanPath = if (transUrl.startsWith("/")) transUrl else "/$transUrl"
                jellyfinRepository.getBaseUrl().removeSuffix("/") + cleanPath
            } else {
                when (protocol) {
                    MediaProtocol.FILE -> {
                        try {
                            jellyfinRepository.getStreamUrl(itemId, id.orEmpty())
                        } catch (_: Exception) {
                            ""
                        }
                    }
                    MediaProtocol.HTTP -> this.path.orEmpty()
                    else -> ""
                }
            }
        } else {
            ""
        }
    return FindroidSource(
        id = id.orEmpty(),
        name = name.orEmpty(),
        type = FindroidSourceType.REMOTE,
        path = path,
        size = size ?: 0,
        mediaStreams =
            mediaStreams?.map { it.toFindroidMediaStream(jellyfinRepository) } ?: emptyList(),
        supportsDirectPlay = supportsDirectPlay,
        supportsDirectStream = supportsDirectStream,
        supportsTranscoding = supportsTranscoding,
        transcodingUrl = transcodingUrl,
        playSessionId = playSessionId,
        container = container,
        bitrate = bitrate,
    )
}

fun BaseItemDto.toFindroidUserView(): FindroidUserView =
    FindroidUserView(
        id = id.toString(),
        name = name.orEmpty(),
        collectionType = CollectionType.fromString(collectionType?.serialName),
    )

fun BaseItemDto.toFindroidBoxSet(jellyfinRepository: JellyfinRepository): FindroidBoxSet =
    FindroidBoxSet(
        id = id.toKotlinUuid(),
        name = name.orEmpty(),
        images = toFindroidImages(jellyfinRepository),
    )

fun BaseItemDto.toFindroidCollection(jellyfinRepository: JellyfinRepository): FindroidCollection? {
    val type = CollectionType.fromString(collectionType?.serialName)
    if (type !in CollectionType.supported) return null
    return FindroidCollection(
        id = id.toKotlinUuid(),
        name = name.orEmpty(),
        type = type,
        images = toFindroidImages(jellyfinRepository),
    )
}

fun BaseItemDto.toFindroidFolder(jellyfinRepository: JellyfinRepository): FindroidFolder =
    FindroidFolder(
        id = id.toKotlinUuid(),
        name = name.orEmpty(),
        played = userData?.played == true,
        favorite = userData?.isFavorite == true,
        unplayedItemCount = userData?.unplayedItemCount,
        images = toFindroidImages(jellyfinRepository),
    )

fun BaseItemDto.toFindroidPerson(repository: JellyfinRepository): FindroidPerson =
    FindroidPerson(
        id = id.toKotlinUuid(),
        name = name.orEmpty(),
        overview = overview.orEmpty(),
        images = toFindroidImages(repository),
        providerIds =
            providerIds?.filterValues { !it.isNullOrBlank() }?.mapValues { it.value!! }
                ?: emptyMap(),
    )

fun BaseItemDto.toFindroidShow(jellyfinRepository: JellyfinRepository): FindroidShow =
    FindroidShow(
        id = id.toKotlinUuid(),
        name = name.orEmpty(),
        originalTitle = originalTitle,
        overview = overview.orEmpty(),
        played = userData?.played == true,
        favorite = userData?.isFavorite == true,
        canPlay = playAccess != PlayAccess.NONE,
        canDownload = canDownload == true,
        unplayedItemCount = userData?.unplayedItemCount,
        sources = emptyList(),
        seasons = emptyList(),
        genres = genres ?: emptyList(),
        people = people?.map { it.toFindroidPerson(jellyfinRepository) } ?: emptyList(),
        runtimeTicks = runTimeTicks ?: 0,
        communityRating = communityRating,
        criticRating = criticRating,
        providerIds =
            providerIds?.filterValues { !it.isNullOrBlank() }?.mapValues { it.value!! }
                ?: emptyMap(),
        officialRating = officialRating,
        status = status ?: "Ended",
        productionYear = productionYear,
        endDate = endDate?.toKxLocalDateTime(),
        trailer = remoteTrailers?.getOrNull(0)?.url,
        images = toFindroidImages(jellyfinRepository),
    )

fun BaseItemDto.toFindroidSeason(jellyfinRepository: JellyfinRepository): FindroidSeason =
    FindroidSeason(
        id = id.toKotlinUuid(),
        name = name.orEmpty(),
        originalTitle = originalTitle,
        overview = overview.orEmpty(),
        premiereDate = premiereDate?.toKxLocalDateTime(),
        productionYear = productionYear,
        played = userData?.played == true,
        favorite = userData?.isFavorite == true,
        canPlay = playAccess != PlayAccess.NONE,
        canDownload = canDownload == true,
        unplayedItemCount = userData?.unplayedItemCount,
        indexNumber = indexNumber ?: 0,
        sources = emptyList(),
        episodes = emptyList(),
        seriesId = seriesId!!.toKotlinUuid(),
        seriesName = seriesName.orEmpty(),
        images = toFindroidImages(jellyfinRepository),
    )

suspend fun BaseItemDto.toFindroidMovie(
    jellyfinRepository: JellyfinRepository,
    serverDatabase: ServerDatabaseDao? = null,
): FindroidMovie {
    val itemId = id.toKotlinUuid()
    val sources = mutableListOf<FindroidSource>()
    sources.addAll(
        mediaSources?.map { it.toFindroidSource(jellyfinRepository, itemId) } ?: emptyList(),
    )
    if (serverDatabase != null) {
        val currentUserId = runCatching { jellyfinRepository.getUserId() }.getOrNull()
        if (
            currentUserId != null && serverDatabase.isItemDownloadedForUser(currentUserId, itemId)
        ) {
            sources.addAll(
                serverDatabase.getSources(itemId).map { it.toFindroidSource(serverDatabase) },
            )
        }
    }
    return FindroidMovie(
        id = itemId,
        name = name.orEmpty(),
        originalTitle = originalTitle,
        overview = overview.orEmpty(),
        sources = sources,
        played = userData?.played == true,
        favorite = userData?.isFavorite == true,
        canPlay = playAccess != PlayAccess.NONE,
        canDownload = canDownload == true,
        runtimeTicks = runTimeTicks ?: 0,
        playbackPositionTicks = userData?.playbackPositionTicks ?: 0,
        premiereDate = premiereDate?.toKxLocalDateTime(),
        communityRating = communityRating,
        criticRating = criticRating,
        providerIds =
            providerIds?.filterValues { !it.isNullOrBlank() }?.mapValues { it.value!! }
                ?: emptyMap(),
        genres = genres ?: emptyList(),
        people = people?.map { it.toFindroidPerson(jellyfinRepository) } ?: emptyList(),
        officialRating = officialRating,
        status = status ?: "Ended",
        productionYear = productionYear,
        endDate = endDate?.toKxLocalDateTime(),
        trailer = remoteTrailers?.getOrNull(0)?.url,
        images = toFindroidImages(jellyfinRepository),
        chapters = toFindroidChapters(),
        trickplayInfo =
            trickplay
                ?.mapNotNull { (key, value) ->
                    val maxKey = value?.keys?.maxOrNull() ?: return@mapNotNull null
                    val info = value[maxKey] ?: return@mapNotNull null
                    key to info.toFindroidTrickplayInfo()
                }
                ?.toMap(),
        additionalParts =
            if ((partCount ?: 0) > 1) {
                val movieImages = toFindroidImages(jellyfinRepository)
                jellyfinRepository.getAdditionalParts(itemId).map { part ->
                    part.copy(
                        parentName = name.orEmpty(),
                        images =
                            if (part.images.primary == null) {
                                part.images.copy(
                                    primary = movieImages.primary,
                                    backdrop = part.images.backdrop ?: movieImages.backdrop,
                                    logo = part.images.logo ?: movieImages.logo,
                                )
                            } else part.images,
                    )
                }
            } else {
                emptyList()
            },
    )
}

suspend fun BaseItemDto.toFindroidEpisode(
    jellyfinRepository: JellyfinRepository,
    database: ServerDatabaseDao? = null,
): FindroidEpisode? {
    val itemId = id.toKotlinUuid()
    val sources = mutableListOf<FindroidSource>()
    sources.addAll(
        mediaSources?.map { it.toFindroidSource(jellyfinRepository, itemId) } ?: emptyList(),
    )
    if (database != null) {
        val currentUserId = runCatching { jellyfinRepository.getUserId() }.getOrNull()
        if (currentUserId != null && database.isItemDownloadedForUser(currentUserId, itemId)) {
            sources.addAll(database.getSources(itemId).map { it.toFindroidSource(database) })
        }
    }
    return try {
        FindroidEpisode(
            id = itemId,
            name = name.orEmpty(),
            originalTitle = originalTitle,
            overview = overview.orEmpty(),
            indexNumber = indexNumber ?: 0,
            indexNumberEnd = indexNumberEnd,
            parentIndexNumber = parentIndexNumber ?: 0,
            sources = sources,
            played = userData?.played == true,
            favorite = userData?.isFavorite == true,
            canPlay = playAccess != PlayAccess.NONE,
            canDownload = canDownload == true,
            runtimeTicks = runTimeTicks ?: 0,
            playbackPositionTicks = userData?.playbackPositionTicks ?: 0L,
            premiereDate = premiereDate?.toKxLocalDateTime(),
            seriesId = seriesId!!.toKotlinUuid(),
            seriesName = seriesName.orEmpty(),
            seasonId = seasonId!!.toKotlinUuid(),
            seasonName = seasonName,
            communityRating = communityRating,
            criticRating = criticRating,
            providerIds =
                providerIds?.filterValues { !it.isNullOrBlank() }?.mapValues { it.value!! }
                    ?: emptyMap(),
            people = people?.map { it.toFindroidPerson(jellyfinRepository) } ?: emptyList(),
            missing = locationType == LocationType.VIRTUAL,
            images = toFindroidImages(jellyfinRepository),
            chapters = toFindroidChapters(),
            trickplayInfo =
                trickplay
                    ?.mapNotNull { (key, value) ->
                        val maxKey = value?.keys?.maxOrNull() ?: return@mapNotNull null
                        val info = value[maxKey] ?: return@mapNotNull null
                        key to info.toFindroidTrickplayInfo()
                    }
                    ?.toMap(),
            additionalParts =
                if ((partCount ?: 0) > 1) {
                    val episodeImages = toFindroidImages(jellyfinRepository)
                    jellyfinRepository.getAdditionalParts(itemId).map { part ->
                        part.copy(
                            parentName = name.orEmpty(),
                            parentIndexNumber = parentIndexNumber ?: 0,
                            indexNumber = indexNumber ?: 0,
                            indexNumberEnd = indexNumberEnd,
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
                    }
                } else {
                    emptyList()
                },
        )
    } catch (_: NullPointerException) {
        null
    }
}

suspend fun BaseItemDto.toFindroidPart(
    jellyfinRepository: JellyfinRepository,
    database: ServerDatabaseDao? = null,
): FindroidPart? {
    val itemId = id.toKotlinUuid()
    val sources = mutableListOf<FindroidSource>()
    sources.addAll(
        mediaSources?.map { it.toFindroidSource(jellyfinRepository, itemId) } ?: emptyList(),
    )
    if (database != null) {
        val currentUserId = runCatching { jellyfinRepository.getUserId() }.getOrNull()
        if (currentUserId != null && database.isItemDownloadedForUser(currentUserId, itemId)) {
            sources.addAll(database.getSources(itemId).map { it.toFindroidSource(database) })
        }
    }
    return try {
        FindroidPart(
            id = itemId,
            name = name.orEmpty(),
            played = userData?.played == true,
            favorite = userData?.isFavorite == true,
            sources = sources,
            runtimeTicks = runTimeTicks ?: 0,
            playbackPositionTicks = userData?.playbackPositionTicks ?: 0L,
            images = toFindroidImages(jellyfinRepository),
            trickplayInfo =
                trickplay
                    ?.mapNotNull { (key, value) ->
                        val maxKey = value?.keys?.maxOrNull() ?: return@mapNotNull null
                        val info = value[maxKey] ?: return@mapNotNull null
                        key to info.toFindroidTrickplayInfo()
                    }
                    ?.toMap(),
        )
    } catch (_: NullPointerException) {
        null
    }
}

suspend fun BaseItemDto.toFindroidItem(
    jellyfinRepository: JellyfinRepository,
    serverDatabase: ServerDatabaseDao? = null,
): FindroidItem? =
    when (type) {
        BaseItemKind.MOVIE -> toFindroidMovie(jellyfinRepository, serverDatabase)
        BaseItemKind.EPISODE -> toFindroidEpisode(jellyfinRepository, serverDatabase)
        BaseItemKind.SEASON -> toFindroidSeason(jellyfinRepository)
        BaseItemKind.SERIES -> toFindroidShow(jellyfinRepository)
        BaseItemKind.BOX_SET -> toFindroidBoxSet(jellyfinRepository)
        BaseItemKind.FOLDER -> toFindroidFolder(jellyfinRepository)
        else -> null
    }

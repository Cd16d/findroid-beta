package dev.jdtech.jellyfin.models

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.platform.platformFileSize

data class FindroidSource(
    val id: String,
    val name: String,
    val type: FindroidSourceType,
    val path: String,
    val size: Long,
    val mediaStreams: List<FindroidMediaStream>,
    val downloadId: Long? = null,
    val supportsDirectPlay: Boolean = true,
    val supportsDirectStream: Boolean = true,
    val supportsTranscoding: Boolean = true,
    val transcodingUrl: String? = null,
    val playSessionId: String? = null,
    val container: String? = null,
    val bitrate: Int? = null,
)

suspend fun FindroidSourceDto.toFindroidSource(
    serverDatabaseDao: ServerDatabaseDao,
): FindroidSource =
    FindroidSource(
        id = id,
        name = name,
        type = type,
        path = path,
        size = platformFileSize(path),
        mediaStreams =
            serverDatabaseDao.getMediaStreamsBySourceId(id).map { it.toFindroidMediaStream() },
        downloadId = downloadId,
    )

enum class FindroidSourceType {
    REMOTE,
    LOCAL,
}

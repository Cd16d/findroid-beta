package dev.jdtech.jellyfin.models

import kotlinx.serialization.Serializable

/** Pure KMP counterpart of Jellyfin `BaseItemKind`. */
@Serializable
enum class FindroidItemKind(val serialName: String) {
    AUDIO("Audio"),
    BOOK("Book"),
    BOX_SET("BoxSet"),
    EPISODE("Episode"),
    FOLDER("Folder"),
    MOVIE("Movie"),
    MUSIC_ALBUM("MusicAlbum"),
    MUSIC_ARTIST("MusicArtist"),
    MUSIC_VIDEO("MusicVideo"),
    PHOTO("Photo"),
    PLAYLIST("Playlist"),
    SEASON("Season"),
    SERIES("Series"),
    TRAILER("Trailer"),
    VIDEO("Video"),
    UNKNOWN("Unknown");

    companion object {
        fun fromSerialName(name: String?): FindroidItemKind =
            entries.firstOrNull { it.serialName.equals(name, ignoreCase = true) }
                ?: entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: UNKNOWN

        fun fromNameOrNull(name: String?): FindroidItemKind? =
            if (name.isNullOrBlank()) null
            else
                entries.firstOrNull {
                    it.serialName.equals(name, ignoreCase = true) ||
                        it.name.equals(name, ignoreCase = true)
                }

        fun fromName(name: String?): FindroidItemKind = fromSerialName(name)
    }
}

/** Pure KMP counterpart of Jellyfin `MediaStreamType`. Keeps exact enum names for Room DB. */
@Serializable
enum class FindroidMediaStreamType {
    AUDIO,
    VIDEO,
    SUBTITLE,
    EMBEDDED_IMAGE,
    DATA,
    LYRIC,
}

/** Pure KMP counterpart of Jellyfin `PlayMethod`. */
@Serializable
enum class FindroidPlayMethod {
    TRANSCODE,
    DIRECT_STREAM,
    DIRECT_PLAY,
}

/** Pure KMP counterpart of Jellyfin `GeneralCommandType`. */
@Serializable
enum class FindroidRemoteCommand {
    MOVE_UP,
    MOVE_DOWN,
    MOVE_LEFT,
    MOVE_RIGHT,
    SELECT,
    BACK,
    GO_HOME,
    GO_TO_SETTINGS,
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE,
    UNMUTE,
    TOGGLE_MUTE,
    SET_VOLUME,
    SET_AUDIO_STREAM_INDEX,
    SET_SUBTITLE_STREAM_INDEX,
    TOGGLE_OSD,
    DISPLAY_CONTENT,
    DISPLAY_MESSAGE,
    PLAY,
    PLAY_STATE,
    PLAY_NEXT,
    PLAY_MEDIA_SOURCE,
    UNKNOWN,
}

/** Pure KMP counterpart of Jellyfin `VideoRangeType`. */
@Serializable
enum class FindroidVideoRangeType {
    UNKNOWN,
    SDR,
    HDR10,
    HLG,
    DOVI,
    DOVI_WITH_HDR10,
    DOVI_WITH_HLG,
    DOVI_WITH_SDR,
    DOVI_WITH_EL,
    DOVI_WITH_HDR10_PLUS,
    DOVI_WITH_ELHDR10_PLUS,
    HDR10_PLUS;

    val serialName: String
        get() = name

    companion object {
        fun fromNameOrNull(name: String?): FindroidVideoRangeType? =
            if (name.isNullOrBlank()) null
            else entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

/** Pure KMP counterpart of Jellyfin `PersonKind`. */
@Serializable
enum class FindroidPersonKind {
    UNKNOWN,
    ACTOR,
    DIRECTOR,
    WRITER,
    PRODUCER,
    GUEST_STAR,
}

/** Pure KMP counterpart of Jellyfin `ItemFilter`. */
@Serializable
enum class FindroidItemFilter(val serialName: String) {
    IS_FAVORITE("IsFavorite"),
    IS_PLAYED("IsPlayed"),
    IS_RESUMABLE("IsResumable"),
    IS_UNPLAYED("IsUnplayed");

    companion object {
        fun fromNameOrNull(name: String?): FindroidItemFilter? =
            if (name.isNullOrBlank()) null
            else
                entries.firstOrNull {
                    it.serialName.equals(name, ignoreCase = true) ||
                        it.name.equals(name, ignoreCase = true)
                }
    }
}

/** Pure KMP counterpart of Jellyfin `SeriesStatus`. */
@Serializable
enum class FindroidSeriesStatus(val serialName: String) {
    CONTINUING("Continuing"),
    ENDED("Ended"),
    UNRELEASED("Unreleased");

    companion object {
        fun fromNameOrNull(name: String?): FindroidSeriesStatus? =
            if (name.isNullOrBlank()) null
            else
                entries.firstOrNull {
                    it.serialName.equals(name, ignoreCase = true) ||
                        it.name.equals(name, ignoreCase = true)
                }
    }
}

/** Pure KMP counterpart of Jellyfin `VideoType`. */
@Serializable
enum class FindroidVideoType {
    VIDEO_FILE,
    ISO,
    DVD,
    BLU_RAY,
}

/** Pure KMP counterpart of Jellyfin `ItemFields`. */
@Serializable
enum class FindroidItemField {
    CAN_DOWNLOAD,
    GENRES,
    MEDIA_SOURCES,
    OVERVIEW,
    PROVIDER_IDS,
}

/** Pure KMP counterpart of Jellyfin `GroupStateType`. */
@Serializable
enum class FindroidGroupState {
    IDLE,
    WAITING,
    PLAYING,
    PAUSED,
}

/** Pure KMP counterpart of Jellyfin `PublicSystemInfo`. */
@Serializable
data class FindroidPublicSystemInfo(
    val id: String? = null,
    val serverName: String? = null,
    val version: String? = null,
    val localAddress: String? = null,
    val productName: String? = null,
    val operatingSystem: String? = null,
    val startupWizardCompleted: Boolean? = null,
)

/** Pure KMP counterpart of Jellyfin `UserConfiguration`. */
@Serializable
data class FindroidUserConfiguration(
    val audioLanguagePreference: String? = null,
    val playDefaultAudioTrack: Boolean = true,
    val subtitleLanguagePreference: String? = null,
    val displayMissingEpisodes: Boolean = false,
    val enableNextEpisodeAutoPlay: Boolean = true,
)

/** Pure KMP counterpart of Jellyfin `TranscodingInfo`. */
@Serializable
data class FindroidTranscodingInfo(
    val audioCodec: String? = null,
    val videoCodec: String? = null,
    val container: String? = null,
    val isVideoDirect: Boolean = true,
    val isAudioDirect: Boolean = true,
    val bitrate: Int? = null,
    val framerate: Float? = null,
    val completionPercentage: Double? = null,
    val width: Int? = null,
    val height: Int? = null,
    val audioChannels: Int? = null,
    val transcodeReasons: List<String> = emptyList(),
)

/** Pure KMP counterpart of a top-level user view returned by Jellyfin. */
@Serializable
data class FindroidUserView(
    val id: String,
    val name: String,
    val collectionType: CollectionType = CollectionType.Unknown,
)

/** Marker interface for platform-specific playback device profiles passed to repositories. */
interface PlaybackDeviceProfile

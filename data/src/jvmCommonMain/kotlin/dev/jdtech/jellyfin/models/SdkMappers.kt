package dev.jdtech.jellyfin.models

import java.time.ZoneOffset
import java.util.UUID
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDateTime as KxLocalDateTime
import kotlinx.datetime.toKotlinLocalDateTime
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PublicSystemInfo
import org.jellyfin.sdk.model.api.SeriesStatus
import org.jellyfin.sdk.model.api.TranscodingInfo
import org.jellyfin.sdk.model.api.UserConfiguration
import org.jellyfin.sdk.model.api.VideoRangeType
import org.jellyfin.sdk.model.api.VideoType

/** Wrapper carrying a Jellyfin SDK [DeviceProfile] across the KMP repository boundary. */
data class JvmDeviceProfile(val sdkProfile: DeviceProfile) : PlaybackDeviceProfile

fun UUID.toKotlinUuid(): Uuid = Uuid.fromLongs(mostSignificantBits, leastSignificantBits)

fun Uuid.toJavaUuid(): UUID = toLongs { msb, lsb -> UUID(msb, lsb) }

fun java.time.LocalDateTime.toKxLocalDateTime(): KxLocalDateTime = this.toKotlinLocalDateTime()

fun KxLocalDateTime.toJavaLocalDateTime(): java.time.LocalDateTime =
    java.time.LocalDateTime.of(year, monthNumber, dayOfMonth, hour, minute, second, nanosecond)

fun KxLocalDateTime.toUtcEpochSecond(): Long = toJavaLocalDateTime().toEpochSecond(ZoneOffset.UTC)

fun BaseItemKind.toDomain(): FindroidItemKind =
    when (this) {
        BaseItemKind.AUDIO -> FindroidItemKind.AUDIO
        BaseItemKind.BOOK -> FindroidItemKind.BOOK
        BaseItemKind.BOX_SET -> FindroidItemKind.BOX_SET
        BaseItemKind.EPISODE -> FindroidItemKind.EPISODE
        BaseItemKind.FOLDER -> FindroidItemKind.FOLDER
        BaseItemKind.MOVIE -> FindroidItemKind.MOVIE
        BaseItemKind.MUSIC_ALBUM -> FindroidItemKind.MUSIC_ALBUM
        BaseItemKind.MUSIC_ARTIST -> FindroidItemKind.MUSIC_ARTIST
        BaseItemKind.MUSIC_VIDEO -> FindroidItemKind.MUSIC_VIDEO
        BaseItemKind.PHOTO -> FindroidItemKind.PHOTO
        BaseItemKind.PLAYLIST -> FindroidItemKind.PLAYLIST
        BaseItemKind.SEASON -> FindroidItemKind.SEASON
        BaseItemKind.SERIES -> FindroidItemKind.SERIES
        BaseItemKind.TRAILER -> FindroidItemKind.TRAILER
        BaseItemKind.VIDEO -> FindroidItemKind.VIDEO
        else -> FindroidItemKind.UNKNOWN
    }

fun FindroidItemKind.toSdk(): BaseItemKind =
    when (this) {
        FindroidItemKind.AUDIO -> BaseItemKind.AUDIO
        FindroidItemKind.BOOK -> BaseItemKind.BOOK
        FindroidItemKind.BOX_SET -> BaseItemKind.BOX_SET
        FindroidItemKind.EPISODE -> BaseItemKind.EPISODE
        FindroidItemKind.FOLDER -> BaseItemKind.FOLDER
        FindroidItemKind.MOVIE -> BaseItemKind.MOVIE
        FindroidItemKind.MUSIC_ALBUM -> BaseItemKind.MUSIC_ALBUM
        FindroidItemKind.MUSIC_ARTIST -> BaseItemKind.MUSIC_ARTIST
        FindroidItemKind.MUSIC_VIDEO -> BaseItemKind.MUSIC_VIDEO
        FindroidItemKind.PHOTO -> BaseItemKind.PHOTO
        FindroidItemKind.PLAYLIST -> BaseItemKind.PLAYLIST
        FindroidItemKind.SEASON -> BaseItemKind.SEASON
        FindroidItemKind.SERIES -> BaseItemKind.SERIES
        FindroidItemKind.TRAILER -> BaseItemKind.TRAILER
        FindroidItemKind.VIDEO -> BaseItemKind.VIDEO
        FindroidItemKind.UNKNOWN -> BaseItemKind.VIDEO
    }

fun MediaStreamType.toDomain(): FindroidMediaStreamType =
    when (this) {
        MediaStreamType.AUDIO -> FindroidMediaStreamType.AUDIO
        MediaStreamType.VIDEO -> FindroidMediaStreamType.VIDEO
        MediaStreamType.SUBTITLE -> FindroidMediaStreamType.SUBTITLE
        MediaStreamType.EMBEDDED_IMAGE -> FindroidMediaStreamType.EMBEDDED_IMAGE
        MediaStreamType.DATA -> FindroidMediaStreamType.DATA
        MediaStreamType.LYRIC -> FindroidMediaStreamType.LYRIC
    }

fun FindroidMediaStreamType.toSdk(): MediaStreamType =
    when (this) {
        FindroidMediaStreamType.AUDIO -> MediaStreamType.AUDIO
        FindroidMediaStreamType.VIDEO -> MediaStreamType.VIDEO
        FindroidMediaStreamType.SUBTITLE -> MediaStreamType.SUBTITLE
        FindroidMediaStreamType.EMBEDDED_IMAGE -> MediaStreamType.EMBEDDED_IMAGE
        FindroidMediaStreamType.DATA -> MediaStreamType.DATA
        FindroidMediaStreamType.LYRIC -> MediaStreamType.LYRIC
    }

fun PlayMethod.toDomain(): FindroidPlayMethod =
    when (this) {
        PlayMethod.TRANSCODE -> FindroidPlayMethod.TRANSCODE
        PlayMethod.DIRECT_STREAM -> FindroidPlayMethod.DIRECT_STREAM
        PlayMethod.DIRECT_PLAY -> FindroidPlayMethod.DIRECT_PLAY
    }

fun FindroidPlayMethod.toSdk(): PlayMethod =
    when (this) {
        FindroidPlayMethod.TRANSCODE -> PlayMethod.TRANSCODE
        FindroidPlayMethod.DIRECT_STREAM -> PlayMethod.DIRECT_STREAM
        FindroidPlayMethod.DIRECT_PLAY -> PlayMethod.DIRECT_PLAY
    }

fun GeneralCommandType.toDomain(): FindroidRemoteCommand =
    FindroidRemoteCommand.entries.firstOrNull { it.name == this.name }
        ?: FindroidRemoteCommand.UNKNOWN

fun FindroidRemoteCommand.toSdk(): GeneralCommandType? =
    GeneralCommandType.entries.firstOrNull { it.name == this.name }

fun VideoRangeType.toDomain(): FindroidVideoRangeType =
    FindroidVideoRangeType.entries.firstOrNull { it.name == this.name }
        ?: FindroidVideoRangeType.UNKNOWN

fun PersonKind.toDomain(): FindroidPersonKind =
    FindroidPersonKind.entries.firstOrNull { it.name == this.name } ?: FindroidPersonKind.UNKNOWN

fun ItemFilter.toDomain(): FindroidItemFilter? =
    FindroidItemFilter.entries.firstOrNull { it.name == this.name }

fun FindroidItemFilter.toSdk(): ItemFilter = ItemFilter.entries.first { it.name == this.name }

fun SeriesStatus.toDomain(): FindroidSeriesStatus? =
    FindroidSeriesStatus.entries.firstOrNull { it.name == this.name }

fun FindroidSeriesStatus.toSdk(): SeriesStatus = SeriesStatus.entries.first { it.name == this.name }

fun VideoType.toDomain(): FindroidVideoType? =
    FindroidVideoType.entries.firstOrNull { it.name == this.name }

fun FindroidVideoType.toSdk(): VideoType = VideoType.entries.first { it.name == this.name }

fun FindroidItemField.toSdk(): ItemFields = ItemFields.entries.first { it.name == this.name }

fun GroupStateType.toDomain(): FindroidGroupState =
    FindroidGroupState.entries.firstOrNull { it.name == this.name } ?: FindroidGroupState.IDLE

fun PublicSystemInfo.toDomain(): FindroidPublicSystemInfo =
    FindroidPublicSystemInfo(
        id = id,
        serverName = serverName,
        version = version,
        localAddress = localAddress,
        productName = productName,
        operatingSystem = operatingSystem,
        startupWizardCompleted = startupWizardCompleted,
    )

fun UserConfiguration.toDomain(): FindroidUserConfiguration =
    FindroidUserConfiguration(
        audioLanguagePreference = audioLanguagePreference,
        playDefaultAudioTrack = playDefaultAudioTrack,
        subtitleLanguagePreference = subtitleLanguagePreference,
        displayMissingEpisodes = displayMissingEpisodes,
        enableNextEpisodeAutoPlay = enableNextEpisodeAutoPlay,
    )

fun TranscodingInfo.toDomain(): FindroidTranscodingInfo =
    FindroidTranscodingInfo(
        audioCodec = audioCodec,
        videoCodec = videoCodec,
        container = container,
        isVideoDirect = isVideoDirect,
        isAudioDirect = isAudioDirect,
        bitrate = bitrate,
        framerate = framerate,
        completionPercentage = completionPercentage,
        width = width,
        height = height,
        audioChannels = audioChannels,
        transcodeReasons = transcodeReasons.map { it.name },
    )

package dev.jdtech.jellyfin.player.cast.models

import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.player.core.domain.models.PlayerItem
import dev.jdtech.jellyfin.player.core.domain.models.Track
import org.jellyfin.sdk.model.api.PlaybackInfoResponse

enum class CastConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

enum class CastPlaybackStatus {
    IDLE,
    BUFFERING,
    PAUSED,
    PLAYING,
    ENDED,
    ERROR,
}

enum class DeviceSource {
    GOOGLE_CAST,
    JELLYFIN_SESSION,
}

open class Device(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val supportsH265: Boolean = false,
    val source: DeviceSource = DeviceSource.GOOGLE_CAST,
    val subtitle: String? = null,
    val clientName: String? = null,
    val supportedCommands: Set<FindroidRemoteCommand> = emptySet(),
) {
    val supportsRemoteNavigation: Boolean
        get() =
            source == DeviceSource.JELLYFIN_SESSION &&
                REMOTE_NAV_REQUIRED_COMMANDS.all { it in supportedCommands }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Device) return false
        return id == other.id &&
            name == other.name &&
            enabled == other.enabled &&
            supportsH265 == other.supportsH265 &&
            source == other.source &&
            subtitle == other.subtitle &&
            clientName == other.clientName &&
            supportedCommands == other.supportedCommands
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + enabled.hashCode()
        result = 31 * result + supportsH265.hashCode()
        result = 31 * result + source.hashCode()
        result = 31 * result + (subtitle?.hashCode() ?: 0)
        result = 31 * result + (clientName?.hashCode() ?: 0)
        result = 31 * result + supportedCommands.hashCode()
        return result
    }

    override fun toString(): String =
        "Device(id=$id, name=$name, enabled=$enabled, supportsH265=$supportsH265, source=$source, subtitle=$subtitle)"

    companion object {
        private val REMOTE_NAV_REQUIRED_COMMANDS =
            setOf(
                FindroidRemoteCommand.MOVE_UP,
                FindroidRemoteCommand.MOVE_DOWN,
                FindroidRemoteCommand.MOVE_LEFT,
                FindroidRemoteCommand.MOVE_RIGHT,
                FindroidRemoteCommand.SELECT,
                FindroidRemoteCommand.BACK,
            )
    }
}

class JellyfinSessionDevice(
    val sessionId: String,
    val deviceId: String,
    deviceName: String,
    clientName: String,
    subtitle: String?,
    supportedCommands: Set<FindroidRemoteCommand>,
) :
    Device(
        id = "$ID_PREFIX$sessionId",
        name = deviceName,
        enabled = true,
        supportsH265 = false,
        source = DeviceSource.JELLYFIN_SESSION,
        subtitle = subtitle,
        clientName = clientName,
        supportedCommands = supportedCommands,
    ) {
    companion object {
        const val ID_PREFIX = "jf:"
    }
}

data class CastPlayerState(
    val status: CastPlaybackStatus = CastPlaybackStatus.IDLE,
    val currentPosition: Long = 0L,
    val duration: Long = 0L,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val hasNextItem: Boolean = false,
    val hasPreviousItem: Boolean = false,
    val canSeek: Boolean = true,
)

data class CastMediaItem(
    val item: PlayerItem,
    val playbackInfo: PlaybackInfoResponse? = null,
    val subtitleTracks: List<Track> = emptyList(),
    val audioTracks: List<Track> = emptyList(),
    val videoWidth: Int? = null,
    val videoHeight: Int? = null,
)

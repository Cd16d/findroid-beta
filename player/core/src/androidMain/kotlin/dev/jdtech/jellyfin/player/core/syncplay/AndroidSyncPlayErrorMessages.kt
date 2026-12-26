package dev.jdtech.jellyfin.player.core.syncplay

import android.content.Context
import dev.jdtech.jellyfin.player.core.R

/** Android resource-backed implementation of [SyncPlayErrorMessages]. */
class AndroidSyncPlayErrorMessages(private val context: Context) : SyncPlayErrorMessages {
    override val loadGroupsError: String
        get() = context.getString(R.string.syncplay_error_load_groups)

    override val createGroupError: String
        get() = context.getString(R.string.syncplay_error_create_group)

    override val joinGroupError: String
        get() = context.getString(R.string.syncplay_error_join_group)

    override val websocketConnectError: String
        get() = context.getString(R.string.syncplay_error_websocket_connect)
}

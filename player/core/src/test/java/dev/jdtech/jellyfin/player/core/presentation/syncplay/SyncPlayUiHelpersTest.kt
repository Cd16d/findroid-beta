package dev.jdtech.jellyfin.player.core.presentation.syncplay

import androidx.compose.ui.graphics.Color
import dev.jdtech.jellyfin.core.presentation.theme.PaletteAmber
import dev.jdtech.jellyfin.core.presentation.theme.PaletteRed
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayActiveGroupMedia
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayConnectionStatus
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayGroup
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayState
import java.util.UUID
import org.jellyfin.sdk.model.api.GroupStateType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPlayUiHelpersTest {
    private val playingColor = Color(0xFF3A608F)

    @Test
    fun `resolveSyncPlayIndicatorDotColor prioritizes disconnected, then reconnecting, then playing`() {
        assertEquals(
            PaletteRed,
            resolveSyncPlayIndicatorDotColor(
                isDisconnected = true,
                isReconnecting = true,
                isPlaying = true,
                playingColor = playingColor,
            ),
        )
        assertEquals(
            PaletteAmber,
            resolveSyncPlayIndicatorDotColor(
                isDisconnected = false,
                isReconnecting = true,
                isPlaying = true,
                playingColor = playingColor,
            ),
        )
        assertEquals(
            playingColor,
            resolveSyncPlayIndicatorDotColor(
                isDisconnected = false,
                isReconnecting = false,
                isPlaying = true,
                playingColor = playingColor,
            ),
        )
        assertNull(
            resolveSyncPlayIndicatorDotColor(
                isDisconnected = false,
                isReconnecting = false,
                isPlaying = false,
                playingColor = playingColor,
            ),
        )
    }

    @Test
    fun `indicator flags reflect reconnecting, disconnected, and playing room states`() {
        val groupId = UUID.randomUUID()
        val activeMedia =
            SyncPlayActiveGroupMedia(
                itemId = UUID.randomUUID(),
                playlistItemId = UUID.randomUUID(),
            )
        val waitingWhileConnected =
            SyncPlayState(
                connectionStatus = SyncPlayConnectionStatus.CONNECTED,
                activeGroup =
                    SyncPlayGroup(
                        groupId = groupId,
                        groupName = "Room",
                        state = GroupStateType.WAITING,
                        participants = listOf("David"),
                    ),
                activeGroupMedia = activeMedia,
            )
        assertTrue(waitingWhileConnected.isIndicatorPlaying)
        assertFalse(waitingWhileConnected.isIndicatorReconnecting)
        assertFalse(waitingWhileConnected.isIndicatorDisconnected)

        val reconnectingState =
            waitingWhileConnected.copy(connectionStatus = SyncPlayConnectionStatus.RECONNECTING)
        assertTrue(reconnectingState.isIndicatorReconnecting)
        assertFalse(reconnectingState.isIndicatorPlaying)
        assertFalse(reconnectingState.isIndicatorDisconnected)

        val disconnectedState =
            waitingWhileConnected.copy(connectionStatus = SyncPlayConnectionStatus.DISCONNECTED)
        assertTrue(disconnectedState.isIndicatorDisconnected)
        assertFalse(disconnectedState.isIndicatorReconnecting)
        assertFalse(disconnectedState.isIndicatorPlaying)
    }
}

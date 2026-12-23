package dev.jdtech.jellyfin.player.cast

import android.content.Context
import android.os.SystemClock
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.api.JellyfinWebSocket
import dev.jdtech.jellyfin.api.JellyfinWebSocketState
import dev.jdtech.jellyfin.models.FindroidItemKind
import dev.jdtech.jellyfin.models.FindroidMediaStreamType
import dev.jdtech.jellyfin.models.FindroidPlayMethod
import dev.jdtech.jellyfin.models.FindroidRemoteCommand
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.network.ServerConnectionState
import dev.jdtech.jellyfin.player.cast.models.CastConnectionState
import dev.jdtech.jellyfin.player.core.domain.PlaylistManager
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.operations.DeviceApi
import org.jellyfin.sdk.api.operations.SessionApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.DeviceInfoDto
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.OutboundWebSocketMessage
import org.jellyfin.sdk.model.api.PlayerStateInfo
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.SessionInfoDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JellyfinSessionControllerTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var wsMessages: MutableSharedFlow<OutboundWebSocketMessage>
    private lateinit var wsState: MutableStateFlow<JellyfinWebSocketState>
    private lateinit var sessionChanges: MutableSharedFlow<Unit>
    private lateinit var connectionState: MutableStateFlow<ServerConnectionState>

    private val ownUserId: Uuid = Uuid.parse("00000000-0000-0000-0000-000000000001")

    private lateinit var context: Context
    private lateinit var jellyfinApi: JellyfinApi
    private lateinit var apiClient: ApiClient
    private lateinit var sessionApi: SessionApi
    private lateinit var deviceApi: DeviceApi
    private lateinit var webSocket: JellyfinWebSocket
    private lateinit var playlistManager: PlaylistManager
    private lateinit var serverConnectionManager: ServerConnectionManager
    private lateinit var remoteReceiver: JellyfinRemoteReceiver
    private lateinit var appPreferences: AppPreferences
    private lateinit var controller: JellyfinSessionController

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } returns 10_000L

        wsMessages = MutableSharedFlow(extraBufferCapacity = 8)
        wsState = MutableStateFlow(JellyfinWebSocketState.Disconnected())
        sessionChanges = MutableSharedFlow(extraBufferCapacity = 8)
        connectionState = MutableStateFlow(ServerConnectionState(isOffline = false))

        context = mockk(relaxed = true)
        apiClient =
            mockk(relaxed = true) {
                every { deviceInfo.id } returns "own-phone-device-id"
                every { deviceInfo.name } returns "My Phone"
                every { clientInfo.name } returns "Findroid Beta"
                every { clientInfo.version } returns "1.2.0"
                every { accessToken } returns "test-token"
            }
        sessionApi = mockk(relaxed = true)
        coEvery { sessionApi.getSessions(any(), any(), any()) } returns
            mockk(relaxed = true) { every { content } returns emptyList() }
        deviceApi = mockk(relaxed = true)
        coEvery { deviceApi.getDevices(any()) } returns
            mockk(relaxed = true) { every { content.items } returns emptyList() }
        webSocket =
            mockk(relaxed = true) {
                every { messages } returns wsMessages
                every { state } returns wsState
            }
        jellyfinApi =
            mockk(relaxed = true) {
                every { api } returns apiClient
                every { jellyfin.deviceInfo } returns null
                every { sessionApi } returns this@JellyfinSessionControllerTest.sessionApi
                every { deviceApi } returns this@JellyfinSessionControllerTest.deviceApi
                every { webSocket } returns this@JellyfinSessionControllerTest.webSocket
                every { sessionChanges } returns this@JellyfinSessionControllerTest.sessionChanges
                every { userId } returns ownUserId
            }
        playlistManager = mockk(relaxed = true)
        serverConnectionManager =
            mockk(relaxed = true) {
                every { state } returns connectionState
            }
        remoteReceiver = mockk(relaxed = true)
        appPreferences = mockk(relaxed = true)

        controller =
            JellyfinSessionController(
                    context = context,
                    jellyfinApi = jellyfinApi,
                    playlistManager = playlistManager,
                    serverConnectionManager = serverConnectionManager,
                    remoteReceiver = remoteReceiver,
                    appPreferences = appPreferences,
                )
                .apply {
                    ioDispatcher = testDispatcher
                }
    }

    @After
    fun tearDown() {
        unmockkAll()
        Dispatchers.resetMain()
    }

    private fun mockSession(
        sessionId: String,
        deviceId: String,
        deviceName: String,
        client: String,
        supportsRemoteControl: Boolean = true,
        isActive: Boolean = true,
        supportedCommands: List<FindroidRemoteCommand> = emptyList(),
        userId: Uuid = ownUserId,
        applicationVersion: String = "1.2.0",
        remoteEndPoint: String? = null,
    ): SessionInfoDto =
        mockk(relaxed = true) {
            every { id } returns sessionId
            every { this@mockk.deviceId } returns deviceId
            every { this@mockk.deviceName } returns deviceName
            every { this@mockk.client } returns client
            every { this@mockk.supportsRemoteControl } returns supportsRemoteControl
            every { this@mockk.isActive } returns isActive
            every { this@mockk.supportedCommands } returns supportedCommands
            every { this@mockk.userId } returns userId
            every { this@mockk.applicationVersion } returns applicationVersion
            every { this@mockk.remoteEndPoint } returns remoteEndPoint
            every { nowPlayingItem } returns null
            every { playState } returns null
        }

    @Test
    fun `handleSessionsSnapshot filters own session and non-controllable sessions and detects TV nav`() {
        val ownSession =
            mockSession(
                sessionId = "s-own",
                deviceId = "own-phone-device-id",
                deviceName = "My Phone",
                client = "Findroid",
            )
        val nonControllable =
            mockSession(
                sessionId = "s-nc",
                deviceId = "other-1",
                deviceName = "Legacy Client",
                client = "DLNA",
                supportsRemoteControl = false,
            )
        val tvSession =
            mockSession(
                sessionId = "s-tv",
                deviceId = "tv-1",
                deviceName = "Shield TV",
                client = "Findroid TV",
                supportedCommands =
                    listOf(
                        FindroidRemoteCommand.MOVE_UP,
                        FindroidRemoteCommand.MOVE_DOWN,
                        FindroidRemoteCommand.MOVE_LEFT,
                        FindroidRemoteCommand.MOVE_RIGHT,
                        FindroidRemoteCommand.SELECT,
                        FindroidRemoteCommand.BACK,
                    ),
            )
        val webSession =
            mockSession(
                sessionId = "s-web",
                deviceId = "web-1",
                deviceName = "Chrome",
                client = "Jellyfin Web",
                supportedCommands = listOf(FindroidRemoteCommand.DISPLAY_MESSAGE),
            )

        controller.handleSessionsSnapshot(
            listOf(ownSession, nonControllable, tvSession, webSession),
        )

        val devices = controller.availableDevices.value
        assertEquals(2, devices.size)

        val mappedTv = devices.first { it.sessionId == "s-tv" }
        assertEquals("Shield TV", mappedTv.name)
        assertTrue(mappedTv.supportsRemoteNavigation)

        val mappedWeb = devices.first { it.sessionId == "s-web" }
        assertEquals("Chrome", mappedWeb.name)
        assertFalse(mappedWeb.supportsRemoteNavigation)
    }

    @Test
    fun `disconnect detaches without sending Stop whereas stop sends PlaystateCommand STOP`() =
        runTest(testDispatcher) {
            val tvSession =
                mockSession(
                    sessionId = "s-tv",
                    deviceId = "tv-1",
                    deviceName = "Shield TV",
                    client = "Findroid TV",
                )
            controller.handleSessionsSnapshot(listOf(tvSession))
            val tvDevice = controller.availableDevices.value.single()

            controller.connect(tvDevice)
            assertEquals(CastConnectionState.CONNECTED, controller.connectionState.value)
            assertEquals(tvDevice, controller.connectedDevice.value)

            controller.disconnect()
            assertEquals(CastConnectionState.DISCONNECTED, controller.connectionState.value)
            assertNull(controller.connectedDevice.value)
            coVerify(exactly = 0) {
                sessionApi.sendPlaystateCommand(any(), eq(PlaystateCommand.STOP), any(), any())
            }
            verify { remoteReceiver.setRemoteControlSessionActive(false) }

            // Now connect again and invoke explicit stop()
            controller.connect(tvDevice)
            controller.stop()
            coVerify(exactly = 1) {
                sessionApi.sendPlaystateCommand(
                    sessionId = "s-tv",
                    command = PlaystateCommand.STOP,
                    seekPositionTicks = any(),
                    controllingUserId = any(),
                )
            }
            controller.disconnect()
        }

    @Test
    fun `case-insensitive and trimmed deviceId filters own session`() {
        val ownUpper =
            mockSession(
                sessionId = "s-own-upper",
                deviceId = "  OWN-PHONE-DEVICE-ID ",
                deviceName = "Other Name",
                client = "Findroid Beta",
            )
        val tvSession =
            mockSession(
                sessionId = "s-tv",
                deviceId = "tv-device-id",
                deviceName = "Living Room TV",
                client = "Findroid TV",
            )

        controller.handleSessionsSnapshot(listOf(ownUpper, tvSession))

        val devices = controller.availableDevices.value
        assertEquals(1, devices.size)
        assertEquals("s-tv", devices.single().sessionId)
    }

    @Test
    fun `token-resolved server deviceId filters own session even when deviceId differs`() =
        runTest(testDispatcher) {
            val serverDevice =
                mockk<DeviceInfoDto>(relaxed = true) {
                    every { id } returns "legacy-token-device-id"
                    every { accessToken } returns "test-token"
                }
            coEvery { deviceApi.getDevices(ownUserId) } returns
                mockk(relaxed = true) { every { content.items } returns listOf(serverDevice) }

            val ownByToken =
                mockSession(
                    sessionId = "s-legacy",
                    deviceId = "legacy-token-device-id",
                    deviceName = "Renamed Phone",
                    client = "Findroid Beta",
                )
            val webSession =
                mockSession(
                    sessionId = "s-web",
                    deviceId = "web-1",
                    deviceName = "Chrome",
                    client = "Jellyfin Web",
                )

            controller.resolveOwnSessionIdentifiersIfNeeded()
            controller.handleSessionsSnapshot(listOf(ownByToken, webSession))

            val devices = controller.availableDevices.value
            assertEquals(1, devices.size)
            assertEquals("s-web", devices.single().sessionId)
        }

    @Test
    fun `non-admin metadata fallback filters own session when token deviceId mismatches`() =
        runTest(testDispatcher) {
            coEvery { deviceApi.getDevices(ownUserId) } throws SecurityException("403 Forbidden")

            val ownMismatchedDeviceId =
                mockSession(
                    sessionId = "s-mismatched",
                    deviceId = "old-token-device-id",
                    deviceName = "My Phone",
                    client = "Findroid Beta",
                    userId = ownUserId,
                    applicationVersion = "1.2.0",
                )
            val tvSessionSameDevice =
                mockSession(
                    sessionId = "s-tv",
                    deviceId = "tv-device-id",
                    deviceName = "My Phone",
                    client = "Findroid Beta",
                    supportedCommands =
                        listOf(
                            FindroidRemoteCommand.MOVE_UP,
                            FindroidRemoteCommand.MOVE_DOWN,
                            FindroidRemoteCommand.MOVE_LEFT,
                            FindroidRemoteCommand.MOVE_RIGHT,
                            FindroidRemoteCommand.SELECT,
                            FindroidRemoteCommand.BACK,
                        ),
                )
            val otherClient =
                mockSession(
                    sessionId = "s-web",
                    deviceId = "web-1",
                    deviceName = "Chrome",
                    client = "Jellyfin Web",
                )

            controller.handleSessionsSnapshot(
                listOf(ownMismatchedDeviceId, tvSessionSameDevice, otherClient),
            )

            val devices = controller.availableDevices.value
            assertEquals(2, devices.size)
            assertEquals(setOf("s-tv", "s-web"), devices.map { it.sessionId }.toSet())
        }

    @Test
    fun `sibling build on same device and IP endpoint is filtered while other identical phone stays visible`() {
        val ownCurrentBuild =
            mockSession(
                sessionId = "s-own-debug",
                deviceId = "own-phone-device-id",
                deviceName = "My Phone",
                client = "Findroid Beta",
                remoteEndPoint = "192.168.1.50",
            )
        val ownReleaseBuildSamePhone =
            mockSession(
                sessionId = "s-own-release",
                deviceId = "release-signing-key-android-id",
                deviceName = "My Phone",
                client = "Findroid Beta",
                remoteEndPoint = "192.168.1.50",
            )
        val otherIdenticalPhoneDifferentIp =
            mockSession(
                sessionId = "s-other-phone",
                deviceId = "second-phone-device-id",
                deviceName = "My Phone",
                client = "Findroid Beta",
                remoteEndPoint = "192.168.1.99",
            )
        val tvSession =
            mockSession(
                sessionId = "s-tv",
                deviceId = "tv-1",
                deviceName = "Shield TV",
                client = "Findroid TV",
                supportedCommands =
                    listOf(
                        FindroidRemoteCommand.MOVE_UP,
                        FindroidRemoteCommand.MOVE_DOWN,
                        FindroidRemoteCommand.MOVE_LEFT,
                        FindroidRemoteCommand.MOVE_RIGHT,
                        FindroidRemoteCommand.SELECT,
                        FindroidRemoteCommand.BACK,
                    ),
            )

        controller.handleSessionsSnapshot(
            listOf(
                ownCurrentBuild,
                ownReleaseBuildSamePhone,
                otherIdenticalPhoneDifferentIp,
                tvSession,
            ),
        )

        val devices = controller.availableDevices.value
        assertEquals(2, devices.size)
        assertEquals(setOf("s-other-phone", "s-tv"), devices.map { it.sessionId }.toSet())
    }

    @Test
    fun `setVolume holds optimistic volume across stale snapshots until confirmed`() {
        val itemUuid = Uuid.parse("00000000-0000-0000-0000-000000000099")
        fun playingSession(volumePercent: Int): SessionInfoDto =
            mockk(relaxed = true) {
                every { id } returns "s-tv"
                every { deviceId } returns "tv-1"
                every { deviceName } returns "Shield TV"
                every { client } returns "Findroid TV"
                every { supportsRemoteControl } returns true
                every { isActive } returns true
                every { supportedCommands } returns listOf(FindroidRemoteCommand.SET_VOLUME)
                every { userId } returns ownUserId
                every { nowPlayingItem } returns
                    mockk<BaseItemDto>(relaxed = true) {
                        every { id } returns itemUuid
                        every { type } returns FindroidItemKind.MOVIE
                        every { runTimeTicks } returns 1_000_000_000L
                        every { mediaStreams } returns emptyList()
                    }
                every { playState } returns
                    mockk<PlayerStateInfo>(relaxed = true) {
                        every { isPaused } returns false
                        every { positionTicks } returns 10_000_000L
                        every { volumeLevel } returns volumePercent
                        every { playMethod } returns FindroidPlayMethod.DIRECT_PLAY
                    }
            }

        controller.handleSessionsSnapshot(listOf(playingSession(volumePercent = 50)))
        val device = controller.availableDevices.value.single()
        controller.connect(device)
        assertEquals(0.50f, controller.playerState.value.volume, 0.01f)
        assertNull(controller.playbackInfoData.value?.nerdStats)

        // User changes volume to 80% at t = 10_000ms
        every { SystemClock.elapsedRealtime() } returns 10_000L
        controller.setVolume(0.80f)
        assertEquals(0.80f, controller.playerState.value.volume, 0.01f)

        // Stale in-flight snapshot with old 50% arrives at t = 10_800ms -> must NOT jump back
        every { SystemClock.elapsedRealtime() } returns 10_800L
        controller.handleSessionsSnapshot(listOf(playingSession(volumePercent = 50)))
        assertEquals(0.80f, controller.playerState.value.volume, 0.01f)

        // Confirmed snapshot at 80% arrives -> stays 80% and clears guard
        every { SystemClock.elapsedRealtime() } returns 11_200L
        controller.handleSessionsSnapshot(listOf(playingSession(volumePercent = 80)))
        assertEquals(0.80f, controller.playerState.value.volume, 0.01f)
    }

    @Test
    fun `idle snapshot without volumeLevel does not snap volume back to 100 percent`() {
        val idleSession =
            mockSession(
                sessionId = "s-tv",
                deviceId = "tv-1",
                deviceName = "Shield TV",
                client = "Findroid TV",
                supportedCommands = listOf(FindroidRemoteCommand.SET_VOLUME),
            )

        controller.handleSessionsSnapshot(listOf(idleSession))
        val device = controller.availableDevices.value.single()
        controller.connect(device)

        controller.setVolume(0.40f)
        assertEquals(0.40f, controller.playerState.value.volume, 0.01f)

        every { SystemClock.elapsedRealtime() } returns 20_000L
        controller.handleSessionsSnapshot(listOf(idleSession))
        assertEquals(0.40f, controller.playerState.value.volume, 0.01f)
    }

    @Test
    fun `setAudioTrack and setSubtitleTrack hold selection across stale snapshots until confirmed`() {
        val itemUuid = Uuid.parse("00000000-0000-0000-0000-000000000077")
        val streams =
            listOf(
                mockk<MediaStream>(relaxed = true) {
                    every { type } returns FindroidMediaStreamType.AUDIO
                    every { index } returns 1
                    every { title } returns "English"
                    every { isDefault } returns true
                },
                mockk<MediaStream>(relaxed = true) {
                    every { type } returns FindroidMediaStreamType.AUDIO
                    every { index } returns 2
                    every { title } returns "Italian"
                    every { isDefault } returns false
                },
                mockk<MediaStream>(relaxed = true) {
                    every { type } returns FindroidMediaStreamType.SUBTITLE
                    every { index } returns 3
                    every { title } returns "English Sub"
                    every { isDefault } returns false
                },
                mockk<MediaStream>(relaxed = true) {
                    every { type } returns FindroidMediaStreamType.SUBTITLE
                    every { index } returns 4
                    every { title } returns "Italian Sub"
                    every { isDefault } returns false
                },
            )

        fun playingSession(audioIdx: Int, subIdx: Int): SessionInfoDto =
            mockk(relaxed = true) {
                every { id } returns "s-tv"
                every { deviceId } returns "tv-1"
                every { deviceName } returns "Shield TV"
                every { client } returns "Findroid TV"
                every { supportsRemoteControl } returns true
                every { isActive } returns true
                every { supportedCommands } returns
                    listOf(
                        FindroidRemoteCommand.SET_AUDIO_STREAM_INDEX,
                        FindroidRemoteCommand.SET_SUBTITLE_STREAM_INDEX,
                    )
                every { userId } returns ownUserId
                every { nowPlayingItem } returns
                    mockk<BaseItemDto>(relaxed = true) {
                        every { id } returns itemUuid
                        every { type } returns FindroidItemKind.MOVIE
                        every { runTimeTicks } returns 1_000_000_000L
                        every { mediaStreams } returns streams
                    }
                every { playState } returns
                    mockk<PlayerStateInfo>(relaxed = true) {
                        every { isPaused } returns false
                        every { positionTicks } returns 10_000_000L
                        every { audioStreamIndex } returns audioIdx
                        every { subtitleStreamIndex } returns subIdx
                        every { playMethod } returns FindroidPlayMethod.DIRECT_PLAY
                    }
            }

        controller.handleSessionsSnapshot(listOf(playingSession(audioIdx = 1, subIdx = 3)))
        controller.connect(controller.availableDevices.value.single())

        val italianAudio = controller.currentItem.value!!.audioTracks.first { it.id == 2 }
        val italianSub = controller.currentItem.value!!.subtitleTracks.first { it.id == 4 }

        every { SystemClock.elapsedRealtime() } returns 10_000L
        controller.setAudioTrack(italianAudio)
        controller.setSubtitleTrack(italianSub)
        assertEquals(2, controller.currentItem.value!!.audioTracks.first { it.selected }.id)
        assertEquals(4, controller.currentItem.value!!.subtitleTracks.first { it.selected }.id)

        // Stale snapshot with old tracks arrives at t = 11_000ms -> must NOT revert
        every { SystemClock.elapsedRealtime() } returns 11_000L
        controller.handleSessionsSnapshot(listOf(playingSession(audioIdx = 1, subIdx = 3)))
        assertEquals(2, controller.currentItem.value!!.audioTracks.first { it.selected }.id)
        assertEquals(4, controller.currentItem.value!!.subtitleTracks.first { it.selected }.id)

        // Confirmed snapshot arrives -> remains selected
        every { SystemClock.elapsedRealtime() } returns 11_500L
        controller.handleSessionsSnapshot(listOf(playingSession(audioIdx = 2, subIdx = 4)))
        assertEquals(2, controller.currentItem.value!!.audioTracks.first { it.selected }.id)
        assertEquals(4, controller.currentItem.value!!.subtitleTracks.first { it.selected }.id)

        // Turning subtitles off (-1) also stays protected against stale snapshots
        every { SystemClock.elapsedRealtime() } returns 12_000L
        controller.setSubtitleTrack(null)
        assertTrue(controller.currentItem.value!!.subtitleTracks.none { it.selected })

        every { SystemClock.elapsedRealtime() } returns 12_800L
        controller.handleSessionsSnapshot(listOf(playingSession(audioIdx = 2, subIdx = 4)))
        assertTrue(controller.currentItem.value!!.subtitleTracks.none { it.selected })
    }
}

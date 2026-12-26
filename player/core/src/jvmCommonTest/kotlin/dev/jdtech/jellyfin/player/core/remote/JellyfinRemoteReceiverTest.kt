package dev.jdtech.jellyfin.player.core.remote

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.api.JellyfinWebSocket
import dev.jdtech.jellyfin.api.JellyfinWebSocketState
import dev.jdtech.jellyfin.models.toDomain
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.network.ServerConnectionState
import dev.jdtech.jellyfin.player.core.syncplay.SyncPlayManager
import dev.jdtech.jellyfin.repository.JellyfinRepository
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.GeneralCommand
import org.jellyfin.sdk.model.api.GeneralCommandMessage
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.OutboundWebSocketMessage
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlayMessage
import org.jellyfin.sdk.model.api.PlayRequest
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.PlaystateMessage
import org.jellyfin.sdk.model.api.PlaystateRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JellyfinRemoteReceiverTest {

    private lateinit var wsMessages: MutableSharedFlow<OutboundWebSocketMessage>
    private lateinit var wsState: MutableStateFlow<JellyfinWebSocketState>
    private lateinit var sessionChanges: MutableSharedFlow<Unit>
    private lateinit var connectionState: MutableStateFlow<ServerConnectionState>

    private lateinit var volumeController: RemoteVolumeController
    private lateinit var jellyfinApi: JellyfinApi
    private lateinit var apiClient: ApiClient
    private lateinit var webSocket: JellyfinWebSocket
    private lateinit var repository: JellyfinRepository
    private lateinit var serverConnectionManager: ServerConnectionManager
    private lateinit var syncPlayManager: SyncPlayManager

    @Before
    fun setUp() {
        wsMessages = MutableSharedFlow(extraBufferCapacity = 16)
        wsState = MutableStateFlow(JellyfinWebSocketState.Disconnected())
        sessionChanges = MutableSharedFlow(extraBufferCapacity = 4)
        connectionState = MutableStateFlow(ServerConnectionState(isOffline = false))

        volumeController =
            mockk(relaxed = true) {
                every { volumeUp() } returns true
                every { volumeDown() } returns true
                every { mute() } returns true
                every { unmute() } returns true
                every { toggleMute() } returns true
                every { setVolumePercent(any()) } returns true
            }
        apiClient =
            mockk(relaxed = true) {
                every { baseUrl } returns "https://example.com"
                every { accessToken } returns "token"
            }
        webSocket =
            mockk(relaxed = true) {
                every { messages } returns wsMessages
                every { state } returns wsState
            }
        jellyfinApi =
            mockk(relaxed = true) {
                every { api } returns apiClient
                every { webSocket } returns this@JellyfinRemoteReceiverTest.webSocket
                every { userId } returns Uuid.parse("00000000-0000-0000-0000-000000000001")
                every { sessionChanges } returns this@JellyfinRemoteReceiverTest.sessionChanges
            }
        repository = mockk(relaxed = true)
        serverConnectionManager =
            mockk(relaxed = true) {
                every { state } returns connectionState
            }
        syncPlayManager = mockk(relaxed = true)
    }

    private fun createReceiver(scope: TestScope): JellyfinRemoteReceiver =
        JellyfinRemoteReceiver(
            jellyfinApi = jellyfinApi,
            repository = repository,
            serverConnectionManager = serverConnectionManager,
            syncPlayManager = lazyOf(syncPlayManager),
            appScope = scope.backgroundScope,
            volumeController = volumeController,
        )

    @Test
    fun `PlayMessage emits LaunchPlayer when no local player target is active`() =
        runTest(UnconfinedTestDispatcher()) {
            val receiver = createReceiver(this)
            val emitted = mutableListOf<RemoteNavigationEvent>()
            backgroundScope.launch { receiver.navigationEvents.collect { emitted.add(it) } }

            val itemId = Uuid.random()
            receiver.handleWebSocketMessage(
                PlayMessage(
                    data =
                        PlayRequest(
                            itemIds = listOf(itemId.toJavaUuid()),
                            startPositionTicks = 15_000_000L, // 1500 ms
                            playCommand = PlayCommand.PLAY_NOW,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            subtitleStreamIndex = 3,
                            audioStreamIndex = 1,
                            mediaSourceId = "src-1",
                            startIndex = 0,
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )

            assertEquals(1, emitted.size)
            val launch = emitted.first() as RemoteNavigationEvent.LaunchPlayer
            assertEquals(itemId, launch.itemId)
            assertEquals(1500L, launch.startPositionMs)
            assertEquals("src-1", launch.mediaSourceId)
            assertEquals(1, launch.audioStreamIndex)
            assertEquals(3, launch.subtitleStreamIndex)
        }

    @Test
    fun `PlayMessage delegates directly to active RemotePlaybackTarget when registered`() =
        runTest(UnconfinedTestDispatcher()) {
            val receiver = createReceiver(this)
            val target = mockk<RemotePlaybackTarget>(relaxed = true)
            receiver.registerPlaybackTarget(target)

            val itemId = Uuid.random()
            receiver.handleWebSocketMessage(
                PlayMessage(
                    data =
                        PlayRequest(
                            itemIds = listOf(itemId.toJavaUuid()),
                            startPositionTicks = 20_000_000L,
                            playCommand = PlayCommand.PLAY_NEXT,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            subtitleStreamIndex = null,
                            audioStreamIndex = 2,
                            mediaSourceId = "src-2",
                            startIndex = 0,
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )

            verify {
                target.onRemotePlay(
                    itemIds = listOf(itemId),
                    startIndex = 0,
                    startPositionMs = 2000L,
                    playCommand = PlayCommand.PLAY_NEXT,
                    mediaSourceId = "src-2",
                    audioStreamIndex = 2,
                    subtitleStreamIndex = null,
                )
            }
        }

    @Test
    fun `PlaystateMessage converts ticks to ms and forwards to target`() =
        runTest(UnconfinedTestDispatcher()) {
            val receiver = createReceiver(this)
            val target = mockk<RemotePlaybackTarget>(relaxed = true)
            receiver.registerPlaybackTarget(target)

            receiver.handleWebSocketMessage(
                PlaystateMessage(
                    data =
                        PlaystateRequest(
                            command = PlaystateCommand.SEEK,
                            seekPositionTicks = 90_000_000L,
                            controllingUserId = null,
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )

            verify { target.onRemotePlaystate(PlaystateCommand.SEEK, 9000L) }
        }

    @Test
    fun `GeneralCommandMessage handles tracks, display messages, TV navigation gating, and ignores DisplayContent`() =
        runTest(UnconfinedTestDispatcher()) {
            val receiver = createReceiver(this)
            val target = mockk<RemotePlaybackTarget>(relaxed = true)
            receiver.registerPlaybackTarget(target)

            val navEvents = mutableListOf<RemoteNavigationEvent>()
            val uiEvents = mutableListOf<RemoteUiEvent>()
            backgroundScope.launch { receiver.navigationEvents.collect { navEvents.add(it) } }
            backgroundScope.launch { receiver.uiEvents.collect { uiEvents.add(it) } }

            // Phone mode (supportsTvNavigation = false): TV nav must be suppressed
            receiver.configureDeviceCapabilities(supportsTvNavigation = false)
            receiver.handleWebSocketMessage(
                GeneralCommandMessage(
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.MOVE_UP,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            arguments = emptyMap(),
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )
            assertTrue(navEvents.isEmpty())

            // TV mode (supportsTvNavigation = true): TV nav must emit
            receiver.configureDeviceCapabilities(supportsTvNavigation = true)
            receiver.handleWebSocketMessage(
                GeneralCommandMessage(
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SELECT,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            arguments = emptyMap(),
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )
            assertEquals(
                listOf(RemoteNavigationEvent.TvNavigation(GeneralCommandType.SELECT)),
                navEvents,
            )

            // DisplayMessage emits RemoteUiEvent
            receiver.handleWebSocketMessage(
                GeneralCommandMessage(
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.DISPLAY_MESSAGE,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            arguments = mapOf("Header" to "Admin", "Text" to "Server rebooting"),
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )
            assertEquals(1, uiEvents.size)
            val msg = uiEvents.first() as RemoteUiEvent.DisplayMessage
            assertEquals("Admin", msg.header)
            assertEquals("Server rebooting", msg.text)

            // Audio & subtitle track switches forward to target
            receiver.handleWebSocketMessage(
                GeneralCommandMessage(
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_AUDIO_STREAM_INDEX,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            arguments = mapOf("index" to "2"),
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )
            receiver.handleWebSocketMessage(
                GeneralCommandMessage(
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_SUBTITLE_STREAM_INDEX,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            arguments = mapOf("Index" to "-1"),
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )
            verify { target.onRemoteAudioTrackSelected(2) }
            verify { target.onRemoteSubtitleTrackSelected(-1) }

            // Volume commands delegate to RemoteVolumeController and notify active target
            receiver.handleWebSocketMessage(
                GeneralCommandMessage(
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.VOLUME_UP,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            arguments = emptyMap(),
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )
            receiver.handleWebSocketMessage(
                GeneralCommandMessage(
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.SET_VOLUME,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            arguments = mapOf("Volume" to "65"),
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )
            verify { volumeController.volumeUp() }
            verify { volumeController.setVolumePercent(65) }
            verify(exactly = 2) { target.onRemoteVolumeChanged() }

            // DisplayContent is intentionally ignored (must not emit navigation events)
            receiver.handleWebSocketMessage(
                GeneralCommandMessage(
                    data =
                        GeneralCommand(
                            name = GeneralCommandType.DISPLAY_CONTENT,
                            controllingUserId = Uuid.random().toJavaUuid(),
                            arguments = mapOf("ItemId" to Uuid.random().toString()),
                        ),
                    messageId = Uuid.random().toJavaUuid(),
                ),
            )
            assertEquals(1, navEvents.size)
            coVerify {
                repository.configureRemoteCapabilities(
                    JellyfinRemoteReceiver.TV_NAV_COMMANDS.map { it.toDomain() },
                )
            }
        }
}

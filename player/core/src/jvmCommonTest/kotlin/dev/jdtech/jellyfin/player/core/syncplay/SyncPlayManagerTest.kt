package dev.jdtech.jellyfin.player.core.syncplay

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.api.JellyfinWebSocket
import dev.jdtech.jellyfin.api.JellyfinWebSocketState
import dev.jdtech.jellyfin.models.toJavaUuid
import dev.jdtech.jellyfin.models.toKotlinUuid
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.network.ServerConnectionState
import dev.jdtech.jellyfin.platform.PlatformClock
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.NetworkConnectivity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.operations.SyncPlayApi
import org.jellyfin.sdk.api.operations.UserApi
import org.jellyfin.sdk.model.DateTime
import org.jellyfin.sdk.model.api.GroupInfoDto
import org.jellyfin.sdk.model.api.GroupStateType
import org.jellyfin.sdk.model.api.GroupStateUpdate
import org.jellyfin.sdk.model.api.IgnoreWaitRequestDto
import org.jellyfin.sdk.model.api.JoinGroupRequestDto
import org.jellyfin.sdk.model.api.OutboundWebSocketMessage
import org.jellyfin.sdk.model.api.PingRequestDto
import org.jellyfin.sdk.model.api.PlayQueueUpdate
import org.jellyfin.sdk.model.api.PlayQueueUpdateReason
import org.jellyfin.sdk.model.api.PlaybackRequestType
import org.jellyfin.sdk.model.api.SendCommand
import org.jellyfin.sdk.model.api.SendCommandType
import org.jellyfin.sdk.model.api.SyncPlayCommandMessage
import org.jellyfin.sdk.model.api.SyncPlayGroupJoinedUpdate
import org.jellyfin.sdk.model.api.SyncPlayGroupLeftUpdate
import org.jellyfin.sdk.model.api.SyncPlayGroupUpdateMessage
import org.jellyfin.sdk.model.api.SyncPlayNotInGroupUpdate
import org.jellyfin.sdk.model.api.SyncPlayPlayQueueUpdate
import org.jellyfin.sdk.model.api.SyncPlayQueueItem
import org.jellyfin.sdk.model.api.SyncPlayStateUpdate
import org.jellyfin.sdk.model.api.SyncPlayUserJoinedUpdate
import org.jellyfin.sdk.model.api.SyncPlayUserLeftUpdate
import org.jellyfin.sdk.model.api.UserDto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SyncPlayManagerTest {
    private var monoClockMs = 10_000L
    private lateinit var prevMonoMillisProvider: () -> Long

    private lateinit var wsMessages: MutableSharedFlow<OutboundWebSocketMessage>
    private lateinit var wsState: MutableStateFlow<JellyfinWebSocketState>
    private lateinit var sessionChanges: MutableSharedFlow<Unit>
    private lateinit var connectionState: MutableStateFlow<ServerConnectionState>
    private lateinit var timeTelemetry: MutableStateFlow<SyncPlayTimeTelemetry>
    private lateinit var beforeSwitchHooks: MutableList<suspend () -> Unit>

    private lateinit var jellyfinApi: JellyfinApi
    private lateinit var webSocket: JellyfinWebSocket
    private lateinit var syncPlayApi: SyncPlayApi
    private lateinit var userApi: UserApi
    private lateinit var repository: JellyfinRepository
    private lateinit var serverConnectionManager: ServerConnectionManager
    private lateinit var networkConnectivity: NetworkConnectivity
    private lateinit var timeSync: SyncPlayTimeSync
    private lateinit var queueManager: SyncPlayQueueManager

    @Before
    fun setUp() {
        prevMonoMillisProvider = PlatformClock.monotonicMillisProvider
        PlatformClock.monotonicMillisProvider = { monoClockMs }

        wsMessages = MutableSharedFlow(extraBufferCapacity = 32)
        wsState = MutableStateFlow(JellyfinWebSocketState.Connected)
        sessionChanges = MutableSharedFlow(extraBufferCapacity = 8)
        connectionState = MutableStateFlow(ServerConnectionState(activeServerId = "server-1"))
        timeTelemetry = MutableStateFlow(SyncPlayTimeTelemetry())
        beforeSwitchHooks = mutableListOf()

        syncPlayApi = mockk(relaxed = true)
        userApi = mockk(relaxed = true)
        webSocket =
            mockk(relaxed = true) {
                every { messages } returns wsMessages
                every { state } returns wsState
                coEvery { awaitConnected(any()) } returns true
            }
        val sdkApiClient =
            mockk<ApiClient>(relaxed = true) {
                every { baseUrl } returns "https://example.invalid"
                every { accessToken } returns "token-123"
            }
        jellyfinApi =
            mockk(relaxed = true) {
                every { userId } returns Uuid.random()
                every { api } returns sdkApiClient
                every { this@mockk.webSocket } returns this@SyncPlayManagerTest.webSocket
                every { this@mockk.syncPlayApi } returns this@SyncPlayManagerTest.syncPlayApi
                every { this@mockk.userApi } returns this@SyncPlayManagerTest.userApi
                every { sessionChanges } returns this@SyncPlayManagerTest.sessionChanges
                every { addBeforeSessionSwitchHook(any()) } answers
                    {
                        val hook = firstArg<suspend () -> Unit>()
                        beforeSwitchHooks.add(hook)
                    }
            }
        repository = mockk(relaxed = true)
        serverConnectionManager = mockk(relaxed = true) { every { state } returns connectionState }
        networkConnectivity =
            mockk(relaxed = true) { every { observeNetworkChanges() } returns emptyFlow() }
        timeSync =
            mockk(relaxed = true) {
                every { telemetry } returns timeTelemetry
                every { nowServerUtcMs() } answers { 1_700_000_000_000L + monoClockMs }
            }
        queueManager =
            mockk(relaxed = true) {
                every { buildParticipantsList(any(), any()) } answers
                    {
                        groupSyncPlayParticipants(
                            rawParticipants = firstArg(),
                            currentUsername = secondArg(),
                        )
                    }
                every { parsePlayQueueUpdate(any(), any()) } answers
                    {
                        val update = firstArg<PlayQueueUpdate>()
                        val anchor = update.toActiveQueueAnchor()
                        SyncPlayQueueManager.ParsedQueueUpdate(
                            entries =
                                update.playlist.map {
                                    SyncPlayQueueEntry(
                                        it.itemId.toKotlinUuid(),
                                        it.playlistItemId.toKotlinUuid(),
                                    )
                                },
                            activeMedia =
                                anchor?.let {
                                    SyncPlayActiveGroupMedia(
                                        itemId = it.itemId,
                                        playlistItemId = it.playlistItemId,
                                        isGroupPlaying = it.isPlaying,
                                        groupPositionMs = it.startPositionMs,
                                        anchorServerUtcMs = it.serverUtcMs,
                                    )
                                },
                        )
                    }
                every { applyGroupStateToActiveMedia(any(), any(), any()) } answers
                    {
                        val groupState = firstArg<GroupStateType>()
                        val currentMedia = secondArg<SyncPlayActiveGroupMedia?>()
                        if (groupState == GroupStateType.IDLE) null else currentMedia
                    }
                every { applyCommandToActiveMedia(any(), any(), any()) } answers
                    {
                        val cmd = firstArg<SendCommand>()
                        val currentMedia = secondArg<SyncPlayActiveGroupMedia?>()
                        if (cmd.command == SendCommandType.STOP) null else currentMedia
                    }
            }
    }

    @After
    fun tearDown() {
        PlatformClock.monotonicMillisProvider = prevMonoMillisProvider
        unmockkAll()
    }

    private fun createManager(
        testScope: kotlinx.coroutines.test.TestScope,
        autoOpenPlayer: Boolean = false,
    ): SyncPlayManager {
        val prefs = AppPreferences.inMemory(isTv = autoOpenPlayer)
        prefs.setValue(prefs.syncPlayAutoOpenPlayer, autoOpenPlayer)
        return SyncPlayManager(
                jellyfinApi = jellyfinApi,
                repository = repository,
                serverConnectionManager = serverConnectionManager,
                networkConnectivity = networkConnectivity,
                timeSync = timeSync,
                queueManager = queueManager,
                appPreferences = prefs,
                appScope = testScope.backgroundScope,
                errorMessages = DefaultSyncPlayErrorMessages,
            )
            .also { testScope.runCurrent() }
    }

    @Test
    fun `joining active playing group while detached shows now playing without auto-launching player`() =
        runTest {
            val manager = createManager(this)
            val navEvents = mutableListOf<SyncPlayNavigationEvent>()
            backgroundScope.launch { manager.navigationEvents.collect { navEvents.add(it) } }

            val groupId = Uuid.random()
            val itemId = Uuid.random()
            val playlistItemId = Uuid.random()

            val joinedMessage =
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("Alice", "David"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                )
            val queueUpdate =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(
                                itemId = itemId.toJavaUuid(),
                                playlistItemId = playlistItemId.toJavaUuid(),
                            ),
                        )
                    every { playingItemIndex } returns 0
                    every { startPositionTicks } returns 10_000L * 10_000L
                    every { lastUpdate } returns 1_700_000_000_000L.toSdkDateTime()
                    every { isPlaying } returns true
                    every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
                }
            val queueMessage =
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = queueUpdate),
                )

            wsMessages.tryEmit(joinedMessage)
            wsMessages.tryEmit(queueMessage)
            runCurrent()

            // Option A: must NOT auto-launch PlayerActivity when detached on join.
            assertTrue(navEvents.isEmpty())
            assertFalse(manager.state.value.isPlayerAttached)
            assertNotNull(manager.state.value.activeGroupMedia)
            assertEquals(itemId, manager.state.value.activeMediaItemId)
            coVerify { syncPlayApi.syncPlaySetIgnoreWait(IgnoreWaitRequestDto(ignoreWait = true)) }

            // Explicit user "Open player" action emits LaunchPlayer.
            manager.rejoinActiveGroupStream()
            runCurrent()
            assertEquals(1, navEvents.size)
            assertEquals(
                itemId,
                (navEvents.single() as SyncPlayNavigationEvent.LaunchPlayer).itemId,
            )
        }

    @Test
    fun `detachPlayer sends IgnoreWait true and leaves active group card open`() = runTest {
        val manager = createManager(this)
        val groupId = Uuid.random()

        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data =
                    SyncPlayGroupJoinedUpdate(
                        groupId = groupId.toJavaUuid(),
                        data =
                            GroupInfoDto(
                                groupId = groupId.toJavaUuid(),
                                groupName = "Living Room",
                                state = GroupStateType.PLAYING,
                                participants = listOf("David"),
                                lastUpdatedAt = DateTime.now(),
                            ),
                    ),
            ),
        )
        runCurrent()

        manager.setPlayerAttached(true)
        runCurrent()
        assertTrue(manager.state.value.isPlayerAttached)
        coVerify { syncPlayApi.syncPlaySetIgnoreWait(IgnoreWaitRequestDto(ignoreWait = false)) }

        manager.detachPlayer()
        runCurrent()
        assertFalse(manager.state.value.isPlayerAttached)
        assertNotNull(manager.state.value.activeGroup)
        coVerify { syncPlayApi.syncPlaySetIgnoreWait(IgnoreWaitRequestDto(ignoreWait = true)) }
    }

    @Test
    fun `beforeSessionSwitch hook leaves active group and clears state`() = runTest {
        val manager = createManager(this)
        val groupId = Uuid.random()

        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data =
                    SyncPlayGroupJoinedUpdate(
                        groupId = groupId.toJavaUuid(),
                        data =
                            GroupInfoDto(
                                groupId = groupId.toJavaUuid(),
                                groupName = "Switch Room",
                                state = GroupStateType.IDLE,
                                participants = listOf("David"),
                                lastUpdatedAt = DateTime.now(),
                            ),
                    ),
            ),
        )
        runCurrent()
        assertNotNull(manager.state.value.activeGroup)

        // Simulate user switch hook registered in init.
        assertEquals(1, beforeSwitchHooks.size)
        beforeSwitchHooks.single().invoke()
        runCurrent()

        coVerify { syncPlayApi.syncPlayLeaveGroup() }
        assertNull(manager.state.value.activeGroup)

        val userDto =
            mockk<UserDto>(relaxed = true) {
                every { id } returns Uuid.random().toJavaUuid()
                every { name } returns "NewUser"
            }
        coEvery { userApi.getCurrentUser() } returns mockk { every { content } returns userDto }
        sessionChanges.tryEmit(Unit)
        runCurrent()

        assertEquals("NewUser", manager.state.value.currentUsername)
    }

    @Test
    fun `NotInGroup schedules backoff retry on transient failure and recovers when foregrounded`() =
        runTest {
            val manager = createManager(this)
            val groupId = Uuid.random()

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Recover Room",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("David"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            runCurrent()

            // First recovery attempt fails transiently with RuntimeException -> stays active in
            // RECONNECTING.
            coEvery { syncPlayApi.syncPlayJoinGroup(any()) } throws RuntimeException("timeout")

            // Advance past initial post-join recovery cooldown window if any.
            monoClockMs += 10_000L
            val notInGroup =
                mockk<SyncPlayNotInGroupUpdate>(relaxed = true) {
                    every { this@mockk.groupId } returns groupId.toJavaUuid()
                }
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data = notInGroup,
                ),
            )
            runCurrent()

            assertNotNull(manager.state.value.activeGroup)
            assertEquals(
                SyncPlayConnectionStatus.RECONNECTING,
                manager.state.value.connectionStatus,
            )

            // Next foreground / retry succeeds cleanly.
            val recoveredGroup =
                GroupInfoDto(
                    groupId = groupId.toJavaUuid(),
                    groupName = "Recover Room",
                    state = GroupStateType.PLAYING,
                    participants = listOf("David"),
                    lastUpdatedAt = DateTime.now(),
                )
            coEvery { syncPlayApi.syncPlayJoinGroup(any()) } returns mockk(relaxed = true)
            coEvery { syncPlayApi.syncPlayGetGroup(groupId.toJavaUuid()) } returns
                mockk { every { content } returns recoveredGroup }

            advanceTimeBy(2_000L)
            runCurrent()

            assertEquals(SyncPlayConnectionStatus.CONNECTED, manager.state.value.connectionStatus)
            coVerify(atLeast = 2) { syncPlayApi.syncPlayJoinGroup(any()) }
        }

    @Test
    fun `GroupLeft for old group is ignored while joining a new group`() = runTest {
        val manager = createManager(this)
        val oldGroupId = Uuid.random()
        val newGroupId = Uuid.random()

        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data =
                    SyncPlayGroupJoinedUpdate(
                        groupId = oldGroupId.toJavaUuid(),
                        data =
                            GroupInfoDto(
                                groupId = oldGroupId.toJavaUuid(),
                                groupName = "Old Room",
                                state = GroupStateType.IDLE,
                                participants = listOf("David"),
                                lastUpdatedAt = DateTime.now(),
                            ),
                    ),
            ),
        )
        runCurrent()

        val newGroupDto =
            GroupInfoDto(
                groupId = newGroupId.toJavaUuid(),
                groupName = "New Room",
                state = GroupStateType.IDLE,
                participants = listOf("David"),
                lastUpdatedAt = DateTime.now(),
            )
        coEvery { syncPlayApi.syncPlayJoinGroup(any()) } coAnswers
            {
                val oldGroupLeft =
                    mockk<SyncPlayGroupLeftUpdate>(relaxed = true) {
                        every { this@mockk.groupId } returns oldGroupId.toJavaUuid()
                    }
                wsMessages.tryEmit(
                    SyncPlayGroupUpdateMessage(
                        messageId = Uuid.random().toJavaUuid(),
                        data = oldGroupLeft,
                    ),
                )
                wsMessages.tryEmit(
                    SyncPlayGroupUpdateMessage(
                        messageId = Uuid.random().toJavaUuid(),
                        data =
                            SyncPlayGroupJoinedUpdate(
                                groupId = newGroupId.toJavaUuid(),
                                data = newGroupDto,
                            ),
                    ),
                )
                mockk(relaxed = true)
            }

        val result = manager.joinGroup(newGroupId)
        runCurrent()

        assertTrue(result.isSuccess)
        assertEquals(newGroupId, manager.state.value.activeGroup?.groupId)
    }

    @Test
    fun `multi-session UserJoined and UserLeft update sessionCount and survive deduplicated refreshActiveGroup`() =
        runTest {
            val manager = createManager(this)
            val groupId = Uuid.random()

            coEvery { syncPlayApi.syncPlayGetGroup(groupId.toJavaUuid()) } returns
                mockk {
                    every { content } returns
                        GroupInfoDto(
                            groupId = groupId.toJavaUuid(),
                            groupName = "Movie Night",
                            state = GroupStateType.PLAYING,
                            // Simulate server REST returning deduplicated usernames in different
                            // order
                            participants = listOf("Alice", "David"),
                            lastUpdatedAt = DateTime.now(),
                        )
                }

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("David", "Alice"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            runCurrent()

            assertEquals(2, manager.state.value.totalSessionCount)
            assertEquals(
                1,
                manager.state.value.participants.first { it.username == "David" }.sessionCount,
            )

            // Same user joins from a second device
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data = SyncPlayUserJoinedUpdate(groupId = groupId.toJavaUuid(), data = "David"),
                ),
            )
            runCurrent()

            assertEquals(3, manager.state.value.totalSessionCount)
            assertEquals(
                2,
                manager.state.value.participants.first { it.username == "David" }.sessionCount,
            )

            // Explicit refreshActiveGroup with deduplicated REST snapshot must preserve
            // sessionCount == 2
            manager.refreshActiveGroup()
            runCurrent()

            assertEquals(3, manager.state.value.totalSessionCount)
            assertEquals(
                2,
                manager.state.value.participants.first { it.username == "David" }.sessionCount,
            )

            // One of David's sessions leaves
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data = SyncPlayUserLeftUpdate(groupId = groupId.toJavaUuid(), data = "David"),
                ),
            )
            runCurrent()

            assertEquals(2, manager.state.value.totalSessionCount)
            assertEquals(
                1,
                manager.state.value.participants.first { it.username == "David" }.sessionCount,
            )

            manager.refreshActiveGroup()
            runCurrent()

            assertEquals(2, manager.state.value.totalSessionCount)
            assertEquals(
                1,
                manager.state.value.participants.first { it.username == "David" }.sessionCount,
            )
        }

    @Test
    fun `refreshActiveGroup removes departed users and trusts non-deduplicated snapshots`() =
        runTest {
            val manager = createManager(this)
            val groupId = Uuid.random()

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("David", "David", "Alice"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            runCurrent()
            assertEquals(3, manager.state.value.totalSessionCount)

            // Deduplicated snapshot without Alice removes Alice while keeping David's 2 sessions
            coEvery { syncPlayApi.syncPlayGetGroup(groupId.toJavaUuid()) } returns
                mockk {
                    every { content } returns
                        GroupInfoDto(
                            groupId = groupId.toJavaUuid(),
                            groupName = "Movie Night",
                            state = GroupStateType.PLAYING,
                            participants = listOf("David", "Bob"),
                            lastUpdatedAt = DateTime.now(),
                        )
                }
            manager.refreshActiveGroup()
            runCurrent()

            assertEquals(3, manager.state.value.totalSessionCount)
            assertEquals(
                2,
                manager.state.value.participants.first { it.username == "David" }.sessionCount,
            )
            assertEquals(
                1,
                manager.state.value.participants.first { it.username == "Bob" }.sessionCount,
            )
            assertNull(manager.state.value.participants.firstOrNull { it.username == "Alice" })

            // Non-deduplicated snapshot (contains duplicates) overrides with exact server session
            // counts
            coEvery { syncPlayApi.syncPlayGetGroup(groupId.toJavaUuid()) } returns
                mockk {
                    every { content } returns
                        GroupInfoDto(
                            groupId = groupId.toJavaUuid(),
                            groupName = "Movie Night",
                            state = GroupStateType.PLAYING,
                            participants = listOf("David", "Bob", "Bob"),
                            lastUpdatedAt = DateTime.now(),
                        )
                }
            manager.refreshActiveGroup()
            runCurrent()

            assertEquals(3, manager.state.value.totalSessionCount)
            assertEquals(
                1,
                manager.state.value.participants.first { it.username == "David" }.sessionCount,
            )
            assertEquals(
                2,
                manager.state.value.participants.first { it.username == "Bob" }.sessionCount,
            )
        }

    @Test
    fun `auto-open launches player when enabled and remote member starts playback in idle group`() =
        runTest {
            val manager = createManager(this, autoOpenPlayer = true)
            val navEvents = mutableListOf<SyncPlayNavigationEvent>()
            backgroundScope.launch { manager.navigationEvents.collect { navEvents.add(it) } }

            val groupId = Uuid.random()
            val itemId = Uuid.random()
            val playlistItemId = Uuid.random()

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.IDLE,
                                    participants = listOf("Alice", "David"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            runCurrent()

            val queueUpdate =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(
                                itemId = itemId.toJavaUuid(),
                                playlistItemId = playlistItemId.toJavaUuid(),
                            ),
                        )
                    every { playingItemIndex } returns 0
                    every { startPositionTicks } returns 0L
                    every { lastUpdate } returns 1_700_000_000_000L.toSdkDateTime()
                    every { isPlaying } returns true
                    every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
                }
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = queueUpdate),
                ),
            )
            runCurrent()

            assertEquals(1, navEvents.size)
            assertEquals(
                itemId,
                (navEvents.single() as SyncPlayNavigationEvent.LaunchPlayer).itemId,
            )
        }

    @Test
    fun `auto-open does not launch player on join when room is already playing`() = runTest {
        val manager = createManager(this, autoOpenPlayer = true)
        val navEvents = mutableListOf<SyncPlayNavigationEvent>()
        backgroundScope.launch { manager.navigationEvents.collect { navEvents.add(it) } }

        val groupId = Uuid.random()
        val firstItemId = Uuid.random()
        val firstPlaylistItemId = Uuid.random()

        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data =
                    SyncPlayGroupJoinedUpdate(
                        groupId = groupId.toJavaUuid(),
                        data =
                            GroupInfoDto(
                                groupId = groupId.toJavaUuid(),
                                groupName = "Movie Night",
                                state = GroupStateType.PLAYING,
                                participants = listOf("Alice", "David"),
                                lastUpdatedAt = DateTime.now(),
                            ),
                    ),
            ),
        )
        val initialQueue =
            mockk<PlayQueueUpdate>(relaxed = true) {
                every { playlist } returns
                    listOf(
                        SyncPlayQueueItem(
                            itemId = firstItemId.toJavaUuid(),
                            playlistItemId = firstPlaylistItemId.toJavaUuid(),
                        ),
                    )
                every { playingItemIndex } returns 0
                every { startPositionTicks } returns 5_000L * 10_000L
                every { lastUpdate } returns 1_700_000_000_000L.toSdkDateTime()
                every { isPlaying } returns true
                every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
            }
        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data = SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = initialQueue),
            ),
        )
        runCurrent()

        assertTrue(navEvents.isEmpty())

        // Subsequent new content started while already in the room DOES auto-open.
        val nextItemId = Uuid.random()
        val nextPlaylistItemId = Uuid.random()
        val nextQueue =
            mockk<PlayQueueUpdate>(relaxed = true) {
                every { playlist } returns
                    listOf(
                        SyncPlayQueueItem(
                            itemId = nextItemId.toJavaUuid(),
                            playlistItemId = nextPlaylistItemId.toJavaUuid(),
                        ),
                    )
                every { playingItemIndex } returns 0
                every { startPositionTicks } returns 0L
                every { lastUpdate } returns 1_700_000_010_000L.toSdkDateTime()
                every { isPlaying } returns true
                every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
            }
        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data = SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = nextQueue),
            ),
        )
        runCurrent()

        assertEquals(1, navEvents.size)
        assertEquals(
            nextItemId,
            (navEvents.single() as SyncPlayNavigationEvent.LaunchPlayer).itemId,
        )
    }

    @Test
    fun `auto-open stays suppressed on new content after user manually exits playback`() = runTest {
        val manager = createManager(this, autoOpenPlayer = true)
        val navEvents = mutableListOf<SyncPlayNavigationEvent>()
        backgroundScope.launch { manager.navigationEvents.collect { navEvents.add(it) } }

        val groupId = Uuid.random()
        val item1 = Uuid.random()
        val playlistItem1 = Uuid.random()
        val item2 = Uuid.random()
        val playlistItem2 = Uuid.random()

        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data =
                    SyncPlayGroupJoinedUpdate(
                        groupId = groupId.toJavaUuid(),
                        data =
                            GroupInfoDto(
                                groupId = groupId.toJavaUuid(),
                                groupName = "Movie Night",
                                state = GroupStateType.IDLE,
                                participants = listOf("Alice", "David"),
                                lastUpdatedAt = DateTime.now(),
                            ),
                    ),
            ),
        )
        runCurrent()

        manager.setPlayerAttached(true)
        val queue1 =
            mockk<PlayQueueUpdate>(relaxed = true) {
                every { playlist } returns
                    listOf(
                        SyncPlayQueueItem(
                            itemId = item1.toJavaUuid(),
                            playlistItemId = playlistItem1.toJavaUuid(),
                        ),
                    )
                every { playingItemIndex } returns 0
                every { startPositionTicks } returns 0L
                every { lastUpdate } returns 1_700_000_000_000L.toSdkDateTime()
                every { isPlaying } returns true
                every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
            }
        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data = SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = queue1),
            ),
        )
        runCurrent()

        // User exits the player while staying in the room.
        manager.detachPlayer()
        runCurrent()

        // Another member starts a new item: must NOT re-open the player.
        val queue2 =
            mockk<PlayQueueUpdate>(relaxed = true) {
                every { playlist } returns
                    listOf(
                        SyncPlayQueueItem(
                            itemId = item2.toJavaUuid(),
                            playlistItemId = playlistItem2.toJavaUuid(),
                        ),
                    )
                every { playingItemIndex } returns 0
                every { startPositionTicks } returns 0L
                every { lastUpdate } returns 1_700_000_010_000L.toSdkDateTime()
                every { isPlaying } returns true
                every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
            }
        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data = SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = queue2),
            ),
        )
        runCurrent()

        assertTrue(navEvents.isEmpty())
    }

    @Test
    fun `auto-open does not duplicate launch for local start or repeated playlistItemId`() =
        runTest {
            val manager = createManager(this, autoOpenPlayer = true)
            val navEvents = mutableListOf<SyncPlayNavigationEvent>()
            backgroundScope.launch { manager.navigationEvents.collect { navEvents.add(it) } }

            val groupId = Uuid.random()
            val itemId = Uuid.random()
            val playlistItemId = Uuid.random()

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.IDLE,
                                    participants = listOf("David"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            runCurrent()

            // Local start in flight suppresses auto-launch.
            manager.markQueueStartInFlight(itemId)
            val queueUpdate =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(
                                itemId = itemId.toJavaUuid(),
                                playlistItemId = playlistItemId.toJavaUuid(),
                            ),
                        )
                    every { playingItemIndex } returns 0
                    every { startPositionTicks } returns 0L
                    every { lastUpdate } returns 1_700_000_000_000L.toSdkDateTime()
                    every { isPlaying } returns true
                    every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
                }
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = queueUpdate),
                ),
            )
            runCurrent()
            assertTrue(navEvents.isEmpty())

            // Re-receiving the same playlistItemId (e.g. shuffle/repeat/queue update) also does not
            // auto-launch.
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = queueUpdate),
                ),
            )
            runCurrent()
            assertTrue(navEvents.isEmpty())
        }

    @Test
    fun `offline transition while in group sets DISCONNECTED even if socket was already disconnected`() =
        runTest {
            val manager = createManager(this)
            val groupId = Uuid.random()

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("David"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            runCurrent()

            // Online socket drop transitions into RECONNECTING.
            wsState.value = JellyfinWebSocketState.Disconnected()
            runCurrent()
            assertEquals(
                SyncPlayConnectionStatus.RECONNECTING,
                manager.state.value.connectionStatus,
            )

            // Transitioning offline stops reconnection and marks DISCONNECTED.
            connectionState.value =
                ServerConnectionState(activeServerId = "server-1", isOffline = true)
            runCurrent()
            assertEquals(
                SyncPlayConnectionStatus.DISCONNECTED,
                manager.state.value.connectionStatus,
            )
        }

    @Test
    fun `exhausted recovery retries transition status to DISCONNECTED`() = runTest {
        val manager = createManager(this)
        val groupId = Uuid.random()

        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data =
                    SyncPlayGroupJoinedUpdate(
                        groupId = groupId.toJavaUuid(),
                        data =
                            GroupInfoDto(
                                groupId = groupId.toJavaUuid(),
                                groupName = "Movie Night",
                                state = GroupStateType.IDLE,
                                participants = listOf("David"),
                                lastUpdatedAt = DateTime.now(),
                            ),
                    ),
            ),
        )
        runCurrent()

        coEvery { syncPlayApi.syncPlayJoinGroup(any()) } throws RuntimeException("timeout")

        wsState.value = JellyfinWebSocketState.Disconnected()
        runCurrent()
        wsState.value = JellyfinWebSocketState.Connected
        runCurrent()
        assertEquals(SyncPlayConnectionStatus.RECONNECTING, manager.state.value.connectionStatus)

        // Advance through all 3 backoff retries (1.5s, 4s, 8s).
        advanceTimeBy(1_600L)
        runCurrent()
        advanceTimeBy(4_100L)
        runCurrent()
        advanceTimeBy(8_100L)
        runCurrent()

        assertEquals(SyncPlayConnectionStatus.DISCONNECTED, manager.state.value.connectionStatus)
    }

    @Test
    fun `PlayQueueUpdate transitions IDLE group to WAITING so playback indicator activates immediately`() =
        runTest {
            val manager = createManager(this)
            val groupId = Uuid.random()
            val itemId = Uuid.random()
            val playlistItemId = Uuid.random()

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.IDLE,
                                    participants = listOf("Alice", "David"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            runCurrent()
            assertEquals(GroupStateType.IDLE, manager.state.value.activeGroup?.state)

            val queueUpdate =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(
                                itemId = itemId.toJavaUuid(),
                                playlistItemId = playlistItemId.toJavaUuid(),
                            ),
                        )
                    every { playingItemIndex } returns 0
                    every { startPositionTicks } returns 0L
                    every { lastUpdate } returns 1_700_000_000_000L.toSdkDateTime()
                    every { isPlaying } returns false
                    every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
                }
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = queueUpdate),
                ),
            )
            runCurrent()

            assertEquals(GroupStateType.WAITING, manager.state.value.activeGroup?.state)
            assertNotNull(manager.state.value.activeGroupMedia)
            assertEquals(itemId, manager.state.value.activeMediaItemId)
        }

    @Test
    fun `StateUpdate PLAYING without activeGroupMedia triggers throttled queue resync`() = runTest {
        val manager = createManager(this)
        val groupId = Uuid.random()

        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data =
                    SyncPlayGroupJoinedUpdate(
                        groupId = groupId.toJavaUuid(),
                        data =
                            GroupInfoDto(
                                groupId = groupId.toJavaUuid(),
                                groupName = "Movie Night",
                                state = GroupStateType.IDLE,
                                participants = listOf("Alice", "David"),
                                lastUpdatedAt = DateTime.now(),
                            ),
                    ),
            ),
        )
        runCurrent()

        val stateUpdate =
            mockk<GroupStateUpdate>(relaxed = true) {
                every { state } returns GroupStateType.PLAYING
                every { reason } returns PlaybackRequestType.UNPAUSE
            }
        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data = SyncPlayStateUpdate(groupId = groupId.toJavaUuid(), data = stateUpdate),
            ),
        )
        runCurrent()

        coVerify(exactly = 1) {
            syncPlayApi.syncPlayJoinGroup(JoinGroupRequestDto(groupId = groupId.toJavaUuid()))
        }

        // Second StateUpdate within cooldown must not trigger duplicate resync request.
        monoClockMs += 1_000L
        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data = SyncPlayStateUpdate(groupId = groupId.toJavaUuid(), data = stateUpdate),
            ),
        )
        runCurrent()

        coVerify(exactly = 1) {
            syncPlayApi.syncPlayJoinGroup(JoinGroupRequestDto(groupId = groupId.toJavaUuid()))
        }
    }

    @Test
    fun `onAppForegrounded reconnects immediately when WebSocket keepalive is overdue`() = runTest {
        val manager = createManager(this)
        val groupId = Uuid.random()

        wsMessages.tryEmit(
            SyncPlayGroupUpdateMessage(
                messageId = Uuid.random().toJavaUuid(),
                data =
                    SyncPlayGroupJoinedUpdate(
                        groupId = groupId.toJavaUuid(),
                        data =
                            GroupInfoDto(
                                groupId = groupId.toJavaUuid(),
                                groupName = "Sleep Room",
                                state = GroupStateType.IDLE,
                                participants = listOf("David"),
                                lastUpdatedAt = DateTime.now(),
                            ),
                    ),
            ),
        )
        runCurrent()

        every { webSocket.isKeepAliveOverdue() } returns true
        manager.onAppForegrounded()
        runCurrent()

        verify(exactly = 1) { webSocket.reconnectNow("app_foregrounded") }
    }

    @Test
    fun `refreshActiveGroup probes server membership via ping so same-account zombie session recovers on NotInGroup`() =
        runTest {
            val manager = createManager(this)
            val groupId = Uuid.random()
            val groupSnapshot =
                GroupInfoDto(
                    groupId = groupId.toJavaUuid(),
                    groupName = "Shared Account Room",
                    state = GroupStateType.IDLE,
                    participants = listOf("David"),
                    lastUpdatedAt = DateTime.now(),
                )

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data = groupSnapshot,
                        ),
                ),
            )
            runCurrent()

            coEvery { syncPlayApi.syncPlayGetGroup(groupId.toJavaUuid()) } returns
                mockk { every { content } returns groupSnapshot }

            manager.refreshActiveGroup()
            runCurrent()

            coVerify(exactly = 1) { syncPlayApi.syncPlayPing(PingRequestDto(ping = 0L)) }
            coVerify(exactly = 0) { syncPlayApi.syncPlayJoinGroup(any()) }

            // Server detects orphaned session on ping and emits NotInGroup -> triggers recovery.
            val notInGroup =
                mockk<SyncPlayNotInGroupUpdate>(relaxed = true) {
                    every { this@mockk.groupId } returns groupId.toJavaUuid()
                }
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data = notInGroup,
                ),
            )
            runCurrent()

            coVerify(exactly = 1) {
                syncPlayApi.syncPlayJoinGroup(JoinGroupRequestDto(groupId = groupId.toJavaUuid()))
            }
        }

    @Test
    fun `SendCommand STOP clearing activeGroupMedia does not trigger missing queue resync`() =
        runTest {
            val manager = createManager(this)
            val groupId = Uuid.random()
            val itemId = Uuid.random()
            val playlistItemId = Uuid.random()

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupId.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupId.toJavaUuid(),
                                    groupName = "Movie Night",
                                    state = GroupStateType.PLAYING,
                                    participants = listOf("David"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            val queueUpdate =
                mockk<PlayQueueUpdate>(relaxed = true) {
                    every { playlist } returns
                        listOf(
                            SyncPlayQueueItem(
                                itemId = itemId.toJavaUuid(),
                                playlistItemId = playlistItemId.toJavaUuid(),
                            ),
                        )
                    every { playingItemIndex } returns 0
                    every { startPositionTicks } returns 0L
                    every { lastUpdate } returns 1_700_000_000_000L.toSdkDateTime()
                    every { isPlaying } returns true
                    every { reason } returns PlayQueueUpdateReason.NEW_PLAYLIST
                }
            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayPlayQueueUpdate(groupId = groupId.toJavaUuid(), data = queueUpdate),
                ),
            )
            runCurrent()
            assertNotNull(manager.state.value.activeGroupMedia)

            val stopCmd =
                mockk<SendCommand>(relaxed = true) {
                    every { this@mockk.groupId } returns groupId.toJavaUuid()
                    every { this@mockk.playlistItemId } returns playlistItemId.toJavaUuid()
                    every { command } returns SendCommandType.STOP
                }
            wsMessages.tryEmit(
                SyncPlayCommandMessage(messageId = Uuid.random().toJavaUuid(), data = stopCmd),
            )
            runCurrent()

            assertNull(manager.state.value.activeGroupMedia)
            coVerify(exactly = 0) { syncPlayApi.syncPlayJoinGroup(any()) }
        }

    @Test
    fun `joining new group with overdue WebSocket skips old group recovery and suppresses false Reconnected banner on fallback`() =
        runTest {
            val manager = createManager(this)
            val notifications = mutableListOf<SyncPlayNotification>()
            backgroundScope.launch { manager.notifications.collect { notifications.add(it) } }

            val groupA = Uuid.random()
            val groupB = Uuid.random()

            wsMessages.tryEmit(
                SyncPlayGroupUpdateMessage(
                    messageId = Uuid.random().toJavaUuid(),
                    data =
                        SyncPlayGroupJoinedUpdate(
                            groupId = groupA.toJavaUuid(),
                            data =
                                GroupInfoDto(
                                    groupId = groupA.toJavaUuid(),
                                    groupName = "Room A",
                                    state = GroupStateType.IDLE,
                                    participants = listOf("David"),
                                    lastUpdatedAt = DateTime.now(),
                                ),
                        ),
                ),
            )
            runCurrent()

            every { webSocket.isKeepAliveOverdue() } returns true
            every { webSocket.reconnectNow(any()) } answers
                {
                    wsState.value = JellyfinWebSocketState.Disconnected()
                    wsState.value = JellyfinWebSocketState.Connected
                }
            val groupBDto =
                GroupInfoDto(
                    groupId = groupB.toJavaUuid(),
                    groupName = "Room B",
                    state = GroupStateType.IDLE,
                    participants = listOf("David"),
                    lastUpdatedAt = DateTime.now(),
                )
            coEvery { syncPlayApi.syncPlayGetGroup(groupB.toJavaUuid()) } returns
                mockk { every { content } returns groupBDto }

            val result = manager.joinGroup(groupB)
            runCurrent()

            assertTrue(result.isSuccess)
            assertEquals(groupB, manager.state.value.activeGroup?.groupId)
            coVerify(exactly = 0) {
                syncPlayApi.syncPlayJoinGroup(JoinGroupRequestDto(groupId = groupA.toJavaUuid()))
            }
            assertFalse(notifications.any { it is SyncPlayNotification.Reconnected })
        }
}

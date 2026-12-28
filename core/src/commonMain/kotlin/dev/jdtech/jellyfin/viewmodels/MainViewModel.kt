package dev.jdtech.jellyfin.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.VolumeKeyEvent
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Main ViewModel managing app-wide initialization state, server/user setup status, dynamic color
 * preferences, volume key event broadcasting, and Google Cast overlay state.
 */
class MainViewModel
constructor(
    private val appPreferences: AppPreferences,
    private val database: ServerDatabaseDao,
    private val serverConnectionManager: ServerConnectionMonitor,
    private val accountSecurityManager: AccountSecurityManager,
) : ViewModel() {
    private val _state = MutableStateFlow(MainState())
    val state = _state.asStateFlow()

    // SharedFlow buffer for physical volume key press events intercepted by activities and
    // broadcast to active player components or UI volume overlays.
    private val _volumeKeyEvents = MutableSharedFlow<VolumeKeyEvent>(extraBufferCapacity = 8)
    val volumeKeyEvents = _volumeKeyEvents.asSharedFlow()

    private val _isCastPlayerOpen = MutableStateFlow(false)
    val isCastPlayerOpen = _isCastPlayerOpen.asStateFlow()

    private var hasEvaluatedInitialPicker = false
    private var pendingPickerServerId: String? = null
    private val _showProfilePicker = MutableStateFlow<Boolean?>(null)
    private val _pendingSelectedUserId = MutableStateFlow<Uuid?>(null)

    fun setCastPlayerOpen(isOpen: Boolean) {
        _isCastPlayerOpen.value = isOpen
    }

    fun dismissProfilePicker(selectedUserId: Uuid? = null) {
        pendingPickerServerId = null
        if (selectedUserId == null) {
            _pendingSelectedUserId.value = null
            _showProfilePicker.value = false
        } else {
            // Keep the picker visible until Room emits the newly selected active user so
            // NavigationRoot never flashes the previous locked user's overlay or biometrics.
            _pendingSelectedUserId.value = selectedUserId
        }
    }

    fun requestProfilePicker(serverId: String? = null) {
        _pendingSelectedUserId.value = null
        pendingPickerServerId = serverId ?: appPreferences.getValue(appPreferences.currentServer)
        _showProfilePicker.value = true
    }

    fun unlockActiveUser(userId: Uuid) {
        accountSecurityManager.markUnlocked(userId)
    }

    /**
     * Emits a physical volume key event into [volumeKeyEvents]. Uses non-blocking
     * [MutableSharedFlow.tryEmit] backed by `extraBufferCapacity` to prevent dropping key press
     * events or stalling the UI thread when hardware volume buttons are held down.
     */
    fun emitVolumeKeyEvent(isUp: Boolean, isRepeat: Boolean = false) {
        // tryEmit ensures fast key-repeat events are delivered without blocking the key event
        // handler
        _volumeKeyEvents.tryEmit(VolumeKeyEvent(isUp = isUp, isRepeat = isRepeat))
    }

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState = _uiState.asStateFlow()

    sealed class UiState {
        data class Normal(val server: Server?, val user: User?) : UiState()

        data object Loading : UiState()
    }

    init {
        check()
        loadServerAndUser()
    }

    fun loadServerAndUser() {
        viewModelScope.launch {
            val serverId = appPreferences.getValue(appPreferences.currentServer)
            serverId?.let { id ->
                database.getServerWithAddressAndUser(id)?.let { data ->
                    _uiState.emit(UiState.Normal(data.server, data.user))
                }
            }
        }
    }

    /**
     * Continuously derives [MainState] from the underlying preferences and database, so the state
     * (and anything derived from it, e.g. the setup/main navigation condition) reacts to changes as
     * soon as they happen.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun check() {
        viewModelScope.launch {
            _state.emit(MainState(isLoading = true))

            val setupFlags =
                appPreferences.observe(appPreferences.currentServer).flatMapLatest { serverId ->
                    if (serverId == null) {
                        database.observeServersCount().map { serverCount ->
                            SetupFlags(
                                serverId = null,
                                serverName = "",
                                hasServers = serverCount > 0,
                                serversCount = serverCount,
                                hasCurrentServer = false,
                                hasCurrentUser = false,
                                currentUserId = null,
                                savedUsersCount = 0,
                            )
                        }
                    } else {
                        combine(
                            database.observeServersCount(),
                            database.observeServer(serverId),
                            database.observeServerCurrentUserId(serverId),
                            database.observeUsersCount(serverId),
                        ) { serverCount, server, currentUserId, savedUsersCount ->
                            SetupFlags(
                                serverId = serverId,
                                serverName = server?.name.orEmpty(),
                                hasServers = serverCount > 0,
                                serversCount = serverCount,
                                hasCurrentServer = server != null,
                                hasCurrentUser = currentUserId != null,
                                currentUserId = currentUserId,
                                savedUsersCount = savedUsersCount,
                            )
                        }
                    }
                }

            val activeUserFlow =
                setupFlags
                    .map { it.currentUserId }
                    .distinctUntilChanged()
                    .flatMapLatest { userId ->
                        if (userId == null) flowOf(null) else database.observeUser(userId)
                    }
                    .onEach { accountSecurityManager.setActiveUserSnapshot(it) }

            combine(
                    setupFlags,
                    activeUserFlow,
                    combine(
                        accountSecurityManager.unlockedUserId,
                        accountSecurityManager.pendingSwitchUserId,
                    ) { unlocked, pendingSwitch ->
                        unlocked to pendingSwitch
                    },
                    appPreferences.observe(appPreferences.dynamicColors),
                    combine(
                        serverConnectionManager.state.map { it.isOffline }.distinctUntilChanged(),
                        _showProfilePicker,
                        _pendingSelectedUserId,
                    ) { offline, showPicker, pendingUserId ->
                        Triple(offline, showPicker, pendingUserId)
                    },
                ) {
                    flags,
                    activeUser,
                    (unlockedUserId, pendingSwitchUserId),
                    dynamicColors,
                    (offlineMode, showProfilePicker, pendingUserId) ->
                    val setupComplete =
                        flags.hasServers && flags.hasCurrentServer && flags.hasCurrentUser
                    val activeMatchesFlags =
                        activeUser != null && activeUser.id == flags.currentUserId
                    if (activeMatchesFlags && pendingSwitchUserId == activeUser.id) {
                        accountSecurityManager.markUnlocked(activeUser.id)
                    }
                    val pendingSwitchDone =
                        pendingUserId != null &&
                            (!setupComplete ||
                                (flags.currentUserId == pendingUserId &&
                                    activeUser?.id == pendingUserId))
                    if (pendingSwitchDone) {
                        _pendingSelectedUserId.value = null
                        _showProfilePicker.value = false
                    }
                    val rawShowPicker =
                        if (!hasEvaluatedInitialPicker) {
                            hasEvaluatedInitialPicker = true
                            val initialShow =
                                setupComplete &&
                                    appPreferences.getValue(
                                        appPreferences.showProfilePickerOnStartup,
                                    ) &&
                                    flags.savedUsersCount > 1
                            _showProfilePicker.value = initialShow
                            initialShow
                        } else {
                            val current = showProfilePicker ?: false
                            if (current) {
                                val pendingServerId = pendingPickerServerId
                                if (pendingServerId != null) {
                                    // Ignore stale emissions from the previous server while
                                    // switching.
                                    if (flags.serverId == pendingServerId) {
                                        pendingPickerServerId = null
                                        val stillValid =
                                            flags.hasServers &&
                                                flags.hasCurrentServer &&
                                                flags.savedUsersCount > 1
                                        if (!stillValid) _showProfilePicker.value = false
                                        stillValid
                                    } else {
                                        true
                                    }
                                } else {
                                    val stillValid =
                                        flags.hasServers &&
                                            flags.hasCurrentServer &&
                                            flags.savedUsersCount > 1
                                    if (!stillValid) _showProfilePicker.value = false
                                    stillValid
                                }
                            } else {
                                false
                            }
                        }
                    val effectiveShowProfilePicker = rawShowPicker && !pendingSwitchDone
                    val isUnlocked =
                        activeUser != null &&
                            (unlockedUserId == activeUser.id ||
                                pendingSwitchUserId == activeUser.id)
                    val lockedActiveUser =
                        if (
                            setupComplete &&
                                !effectiveShowProfilePicker &&
                                activeMatchesFlags &&
                                activeUser.isLocked &&
                                !isUnlocked
                        ) {
                            activeUser
                        } else {
                            null
                        }
                    MainState(
                        isLoading = false,
                        isDynamicColors = dynamicColors,
                        hasServers = flags.hasServers,
                        hasCurrentServer = flags.hasCurrentServer,
                        hasCurrentUser = flags.hasCurrentUser,
                        currentUserId = flags.currentUserId,
                        currentServerName = flags.serverName,
                        isOfflineMode = offlineMode,
                        showProfilePicker = effectiveShowProfilePicker,
                        lockedActiveUser = lockedActiveUser,
                        canSwitchProfileFromLock =
                            flags.savedUsersCount > 1 || flags.serversCount > 1,
                    )
                }
                .collect { mainState -> _state.emit(mainState) }
        }
    }

    private data class SetupFlags(
        val serverId: String?,
        val serverName: String,
        val hasServers: Boolean,
        val serversCount: Int,
        val hasCurrentServer: Boolean,
        val hasCurrentUser: Boolean,
        val currentUserId: Uuid?,
        val savedUsersCount: Int,
    )
}

data class MainState(
    val isLoading: Boolean = true,
    val isDynamicColors: Boolean = true,
    val hasServers: Boolean = false,
    val hasCurrentServer: Boolean = false,
    val hasCurrentUser: Boolean = false,
    val currentUserId: Uuid? = null,
    val currentServerName: String = "",
    val isOfflineMode: Boolean = false,
    val showProfilePicker: Boolean = false,
    val lockedActiveUser: User? = null,
    val canSwitchProfileFromLock: Boolean = false,
)

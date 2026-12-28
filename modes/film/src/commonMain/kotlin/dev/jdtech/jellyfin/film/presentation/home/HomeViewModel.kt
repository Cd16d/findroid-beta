package dev.jdtech.jellyfin.film.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jdtech.jellyfin.cache.CachedHomeView
import dev.jdtech.jellyfin.cache.HomeCacheSnapshot
import dev.jdtech.jellyfin.cache.HomeCacheStore
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.cache.toCachedHomeItem
import dev.jdtech.jellyfin.cache.toFindroidItem
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidBoxSet
import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidFolder
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.HomeItem
import dev.jdtech.jellyfin.models.HomeSection
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.models.UiTextKey
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.View
import dev.jdtech.jellyfin.models.getProfileImageUrl
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.CarouselImagePrefetcher
import dev.jdtech.jellyfin.utils.toView
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch

/**
 * ViewModel responsible for loading, mapping, and state management of the home screen layout.
 * Implements Stale-While-Revalidate (SWR) with disk caching, double-buffered suggestions across
 * sessions, and background tag-validated user avatar synchronization.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    val repository: JellyfinRepository,
    val appPreferences: AppPreferences,
    val database: ServerDatabaseDao,
    private val homeCacheStore: HomeCacheStore,
    private val userAvatarStore: UserAvatarStore,
    private val serverConnectionManager: ServerConnectionMonitor,
    private val carouselImagePrefetcher: CarouselImagePrefetcher,
) : ViewModel() {
    private val uuidSuggestions = Uuid.parse("31e47044-9b79-4bb0-99d0-0e477ed65420")
    private val uuidContinueWatching = Uuid.parse("44845958-8326-4e83-beb4-c4f42e9eeb95")
    private val uuidNextUp = Uuid.parse("18bfced5-f237-4d42-aa72-d9d7fed19279")
    private val uuidOfflineDownloads = Uuid.parse("92f0467e-724a-40b4-8a42-9c81f6e33f2e")

    private val uiTextContinueWatching = UiText.StringKey(UiTextKey.CONTINUE_WATCHING)
    private val uiTextNextUp = UiText.StringKey(UiTextKey.NEXT_UP)
    private val uiTextDownloads = UiText.StringKey(UiTextKey.TITLE_DOWNLOAD)

    private data class HomeSessionKey(val serverId: String, val userId: Uuid)

    private val initialOffline = serverConnectionManager.state.value.isOffline
    private val initialSnapshot =
        if (!initialOffline) homeCacheStore.getPreloadedSnapshot() else null

    private val _state =
        MutableStateFlow(
            initialSnapshot?.toHomeState(isLoading = false)
                ?: HomeState(isLoading = !initialOffline, isOffline = initialOffline),
        )
    val state = _state.asStateFlow()

    private var lastObservedOffline: Boolean = initialOffline
    private var lastObservedUrl: String? = serverConnectionManager.state.value.activeAddressUrl

    private var activeSession: HomeSessionKey? = initialSnapshot?.let { snapshot ->
        runCatching { Uuid.parse(snapshot.userId) }
            .getOrNull()
            ?.let { uid -> HomeSessionKey(snapshot.serverId, uid) }
    }
    private var loadDataJob: Job? = null
    private var bufferRefillJob: Job? = null
    private var avatarSyncJob: Job? = null

    init {
        viewModelScope.launch {
            appPreferences.observe(appPreferences.hideEpisodeSpoilers).collect { hideSpoilers ->
                _state.update { it.copy(hideEpisodeSpoilers = hideSpoilers) }
            }
        }
        viewModelScope.launch {
            appPreferences.observe(appPreferences.tvShowLogos).collect { showLogos ->
                _state.update { it.copy(showLogos = showLogos) }
            }
        }
        viewModelScope.launch {
            appPreferences
                .observe(appPreferences.currentServer)
                .flatMapLatest { serverId ->
                    if (serverId != null) {
                        database.observeServerCurrentUserId(serverId).distinctUntilChanged().let {
                            userFlow ->
                            userFlow.flatMapLatest { userId -> flowOf(serverId to userId) }
                        }
                    } else {
                        flowOf(null to null)
                    }
                }
                .distinctUntilChanged()
                .collect { (serverId, newUserId) ->
                    if (serverId != null && newUserId != null) {
                        val targetSession = HomeSessionKey(serverId, newUserId)
                        if (activeSession != null && activeSession != targetSession) {
                            Logger.i(
                                "HomeViewModel",
                                "Active session changed from $activeSession to $targetSession, reloading home screen",
                            )
                            loadDataJob?.cancel()
                            val hasCache = switchToSession(targetSession)
                            loadData(forceLoadingIndicator = !hasCache)
                        } else if (activeSession == null) {
                            activeSession = targetSession
                        }
                    }
                }
        }
        viewModelScope.launch {
            serverConnectionManager.state.collect { connState ->
                _state.update {
                    it.copy(
                        isOffline = connState.isOffline,
                        isCheckingConnection = connState.isChecking,
                    )
                }
                val offlineChanged = lastObservedOffline != connState.isOffline
                val urlChanged =
                    !connState.isOffline &&
                        connState.activeAddressUrl != null &&
                        lastObservedUrl != null &&
                        lastObservedUrl != connState.activeAddressUrl
                lastObservedOffline = connState.isOffline
                if (connState.activeAddressUrl != null) {
                    lastObservedUrl = connState.activeAddressUrl
                }
                if (offlineChanged || urlChanged) {
                    loadData(forceLoadingIndicator = false)
                }
            }
        }
    }

    private suspend fun switchToSession(target: HomeSessionKey): Boolean {
        bufferRefillJob?.cancel()
        avatarSyncJob?.cancel()
        activeSession = target
        homeCacheStore.setActiveKey(target.serverId, target.userId)

        val offline = serverConnectionManager.state.value.isOffline
        val cachedForSession =
            if (!offline) {
                homeCacheStore.loadSnapshot(target.serverId, target.userId)
            } else {
                null
            }
        return if (cachedForSession != null) {
            _state.value = cachedForSession.toHomeState(isLoading = false)
            true
        } else {
            _state.update {
                HomeState(
                    isLoading = !offline,
                    isOffline = offline,
                    hideEpisodeSpoilers = it.hideEpisodeSpoilers,
                    showLogos = it.showLogos,
                )
            }
            false
        }
    }

    fun loadData(forceLoadingIndicator: Boolean = false) {
        Logger.i("HomeViewModel", "Loading data (forceLoading=$forceLoadingIndicator)")
        loadDataJob?.cancel()
        loadDataJob =
            viewModelScope.launch(Dispatchers.Default) {
                val offline = serverConnectionManager.state.value.isOffline
                val hideEpisodeSpoilers =
                    appPreferences.getValue(appPreferences.hideEpisodeSpoilers)
                val showLogos = appPreferences.getValue(appPreferences.tvShowLogos)
                val suggestionsEnabled = appPreferences.getValue(appPreferences.homeSuggestions)

                val serverId = appPreferences.getValue(appPreferences.currentServer)
                val server = serverId?.let { database.getServer(it) }
                val user = serverId?.let { database.getServerCurrentUser(it) }
                val targetUserId = user?.id
                val targetSession =
                    if (serverId != null && targetUserId != null) {
                        HomeSessionKey(serverId, targetUserId)
                    } else {
                        null
                    }

                var effectiveForceLoading = forceLoadingIndicator
                if (targetSession != null && activeSession != targetSession) {
                    val hasCache = switchToSession(targetSession)
                    effectiveForceLoading = !hasCache
                }

                // SWR Phase 1: Immediately emit persisted disk cache if state has no sections yet
                if (
                    !effectiveForceLoading &&
                        !offline &&
                        !_state.value.hasContent() &&
                        targetSession != null
                ) {
                    homeCacheStore
                        .loadSnapshot(targetSession.serverId, targetSession.userId)
                        ?.let { snapshot -> _state.value = snapshot.toHomeState(isLoading = false) }
                }

                val hasVisibleContent = _state.value.hasContent()
                val showLoadingIndicator = !offline && (effectiveForceLoading || !hasVisibleContent)

                _state.update {
                    it.copy(
                        isLoading = showLoadingIndicator,
                        isOffline = offline,
                        error = if (showLoadingIndicator || offline) null else it.error,
                        hideEpisodeSpoilers = hideEpisodeSpoilers,
                        showLogos = showLogos,
                    )
                }

                val baseUrl = repository.getBaseUrl()
                if (user != null) {
                    val immediateAvatar =
                        userAvatarStore.getLocalAvatarPath(user.id, user.primaryImageTag)
                            ?: user.getProfileImageUrl(baseUrl)
                    _state.update {
                        it.copy(
                            server = server ?: it.server,
                            userName = user.name,
                            userImageUrl = immediateAvatar,
                        )
                    }
                    if (!offline && baseUrl.isNotBlank()) {
                        launchBackgroundAvatarSync(
                            serverId = serverId,
                            user = user,
                            baseUrl = baseUrl,
                        )
                    }
                }

                if (offline) {
                    try {
                        coroutineScope {
                            val resumeDeferred = async { fetchResumeItems() }
                            val nextUpDeferred = async { fetchNextUpItems() }
                            val downloadsDeferred = async { repository.getDownloads() }

                            val resume = resumeDeferred.await()
                            val nextUp = nextUpDeferred.await()
                            val downloads = downloadsDeferred.await()
                            val offlineDownloads =
                                if (downloads.isNotEmpty()) {
                                    HomeItem.Section(
                                        HomeSection(
                                            uuidOfflineDownloads,
                                            uiTextDownloads,
                                            downloads,
                                        ),
                                    )
                                } else {
                                    null
                                }

                            _state.update { current ->
                                current.copy(
                                    suggestionsSection = null,
                                    resumeSection = resume,
                                    nextUpSection = nextUp,
                                    offlineDownloadsSection = offlineDownloads,
                                    views = emptyList(),
                                    isLoading = false,
                                    isOffline = true,
                                    error = null,
                                )
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Logger.e("HomeViewModel", "Failed to load offline home items", e)
                        _state.update { it.copy(isLoading = false, isOffline = true, error = null) }
                    }
                    return@launch
                }

                try {
                    val hasCurrentSuggestions =
                        _state.value.suggestionsSection?.items?.isNotEmpty() == true

                    // Keep the Suggestions carousel static for the entire app session (including
                    // pull-to-refresh). It only rotates when closing and reopening the app via
                    // HomeCacheStore's double buffer promotion on startup.
                    var needsForegroundSuggestionsFetch = false
                    var needsBackgroundBufferRefill = false

                    if (suggestionsEnabled) {
                        if (!hasCurrentSuggestions) {
                            // First launch ever (empty cache): fetch current carousel and populate
                            // the next-session buffer in the background.
                            needsForegroundSuggestionsFetch = true
                            needsBackgroundBufferRefill = true
                        } else {
                            val hasBuffer =
                                serverId != null &&
                                    targetUserId != null &&
                                    homeCacheStore.hasBufferedSuggestions(serverId, targetUserId)
                            needsBackgroundBufferRefill = !hasBuffer
                        }
                    }

                    coroutineScope {
                        val suggestionsDeferred =
                            if (needsForegroundSuggestionsFetch) {
                                async {
                                    loadSectionResult { fetchSuggestions(forceRefresh = true) }
                                }
                            } else {
                                null
                            }
                        val resumeDeferred = async { loadSectionResult { fetchResumeItems() } }
                        val nextUpDeferred = async { loadSectionResult { fetchNextUpItems() } }
                        val viewsDeferred = async { loadSectionResult { fetchViews() } }

                        val suggestionsResult = suggestionsDeferred?.await()
                        val resumeResult = resumeDeferred.await()
                        val nextUpResult = nextUpDeferred.await()
                        val viewsResult = viewsDeferred.await()

                        if (targetSession != null && activeSession != targetSession) {
                            Logger.w(
                                "HomeViewModel",
                                "Discarding stale home screen data for session $targetSession (current active is $activeSession)",
                            )
                            return@coroutineScope
                        }

                        val sectionResults =
                            listOfNotNull(
                                suggestionsResult,
                                resumeResult,
                                nextUpResult,
                                viewsResult,
                            )
                        val failures = sectionResults.mapNotNull {
                            it.exceptionOrNull() as? Exception
                        }
                        val firstSectionError = failures.firstOrNull()

                        if (failures.any { isConnectivityException(it) }) {
                            serverConnectionManager.onNetworkRequestFailure()
                        }

                        val anySucceeded = sectionResults.any { it.isSuccess }
                        if (!anySucceeded) {
                            if (showLoadingIndicator) {
                                Logger.e(
                                    "HomeViewModel",
                                    "Failed to load home data",
                                    firstSectionError,
                                )
                            } else {
                                // Keep cached Home navigable while surfacing an unobtrusive
                                // error/retry status in the header
                                Logger.w(
                                    "HomeViewModel",
                                    "Background SWR refresh failed; keeping cached home state",
                                    firstSectionError,
                                )
                            }
                            _state.update { it.copy(error = firstSectionError, isLoading = false) }
                            return@coroutineScope
                        }

                        val updatedState = _state.updateAndGet { current ->
                            val resolvedSuggestions: HomeItem.Suggestions? =
                                when {
                                    !suggestionsEnabled -> null
                                    suggestionsResult != null ->
                                        suggestionsResult.getOrElse {
                                            current.suggestionsSection
                                        }
                                    else -> current.suggestionsSection
                                }
                            val resolvedResume = resumeResult.getOrElse { current.resumeSection }
                            val resolvedNextUp = nextUpResult.getOrElse { current.nextUpSection }
                            val resolvedViews = viewsResult.getOrElse { current.views }

                            current.copy(
                                suggestionsSection =
                                    if (current.suggestionsSection == resolvedSuggestions) {
                                        current.suggestionsSection
                                    } else {
                                        resolvedSuggestions
                                    },
                                resumeSection =
                                    if (current.resumeSection == resolvedResume) {
                                        current.resumeSection
                                    } else {
                                        resolvedResume
                                    },
                                nextUpSection =
                                    if (current.nextUpSection == resolvedNextUp) {
                                        current.nextUpSection
                                    } else {
                                        resolvedNextUp
                                    },
                                offlineDownloadsSection = null,
                                views =
                                    if (current.views == resolvedViews) {
                                        current.views
                                    } else {
                                        resolvedViews
                                    },
                                isLoading = false,
                                isOffline = false,
                                error = firstSectionError,
                            )
                        }

                        if (server != null && user != null) {
                            homeCacheStore.saveSnapshot(
                                server = server,
                                userId = user.id,
                                userName = user.name,
                                userPrimaryImageTag = user.primaryImageTag,
                                currentSuggestions =
                                    updatedState.suggestionsSection?.items.orEmpty(),
                                resumeItems =
                                    updatedState.resumeSection?.homeSection?.items.orEmpty(),
                                nextUpItems =
                                    updatedState.nextUpSection?.homeSection?.items.orEmpty(),
                                views =
                                    updatedState.views.map { viewItem ->
                                        CachedHomeView(
                                            id = viewItem.view.id.toString(),
                                            name = viewItem.view.name,
                                            type = viewItem.view.type.type,
                                            items =
                                                viewItem.view.items.map { it.toCachedHomeItem() },
                                        )
                                    },
                            )

                            if (needsBackgroundBufferRefill) {
                                launchBackgroundBufferRefill(
                                    serverId = server.id,
                                    userId = user.id,
                                )
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    Logger.d("HomeViewModel", "Home data loading cancelled")
                    throw e
                } catch (e: Exception) {
                    if (isConnectivityException(e)) {
                        serverConnectionManager.onNetworkRequestFailure()
                    }
                    if (showLoadingIndicator) {
                        Logger.e("HomeViewModel", "Failed to load home data", e)
                        _state.update { it.copy(error = e, isLoading = false) }
                    } else {
                        // Keep cached Home navigable while surfacing an unobtrusive error/retry
                        // status in the header
                        Logger.w(
                            "HomeViewModel",
                            "Background SWR refresh failed; keeping cached home state",
                            e,
                        )
                        _state.update { it.copy(error = e, isLoading = false) }
                    }
                }
            }
    }

    private fun isConnectivityException(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            val simpleName = current::class.simpleName.orEmpty()
            if (
                simpleName.contains("IOException") ||
                    simpleName.contains("TimeoutException") ||
                    simpleName.contains("ConnectException") ||
                    simpleName.contains("UnknownHostException") ||
                    simpleName.contains("SocketException")
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private fun launchBackgroundBufferRefill(serverId: String, userId: Uuid) {
        val targetSession = HomeSessionKey(serverId, userId)
        bufferRefillJob?.cancel()
        bufferRefillJob =
            viewModelScope.launch(Dispatchers.Default) {
                runCatching {
                    val items = repository.getSuggestions(forceRefresh = true)
                    if (items.isNotEmpty() && activeSession == targetSession) {
                        homeCacheStore.saveBufferedSuggestions(serverId, userId, items)
                        if (appPreferences.getValue(appPreferences.imageCache)) {
                            carouselImagePrefetcher.prefetch(
                                items = items,
                                includeLogos = appPreferences.getValue(appPreferences.tvShowLogos),
                            )
                        }
                    }
                }
                    .onFailure { e ->
                        if (e is CancellationException) throw e
                        Logger.w("HomeViewModel", "Failed to refill suggestions buffer", e)
                    }
            }
    }

    private fun launchBackgroundAvatarSync(serverId: String, user: User, baseUrl: String) {
        val targetSession = HomeSessionKey(serverId, user.id)
        avatarSyncJob?.cancel()
        avatarSyncJob =
            viewModelScope.launch(Dispatchers.Default) {
                runCatching {
                    userAvatarStore.syncAllUsersForServer(serverId = serverId, baseUrl = baseUrl)
                    val updatedUser = database.getUser(user.id) ?: return@runCatching
                    homeCacheStore.updateUserMetadata(
                        serverId = serverId,
                        userId = updatedUser.id,
                        userName = updatedUser.name,
                        primaryImageTag = updatedUser.primaryImageTag,
                    )
                    if (activeSession == targetSession) {
                        val syncedModel =
                            userAvatarStore.getLocalAvatarPath(
                                updatedUser.id,
                                updatedUser.primaryImageTag,
                            ) ?: updatedUser.getProfileImageUrl(baseUrl)
                        _state.update { current ->
                            if (
                                current.userName == updatedUser.name &&
                                    current.userImageUrl == syncedModel
                            ) {
                                current
                            } else {
                                current.copy(
                                    userName = updatedUser.name,
                                    userImageUrl = syncedModel,
                                )
                            }
                        }
                    }
                }
                    .onFailure { e ->
                        if (e is CancellationException) throw e
                        Logger.w("HomeViewModel", "Failed background avatar sync", e)
                    }
            }
    }

    private fun HomeCacheSnapshot.toHomeState(isLoading: Boolean = false): HomeState {
        val parsedUserId = runCatching { Uuid.parse(userId) }.getOrNull()
        val showSuggestions = appPreferences.getValue(appPreferences.homeSuggestions)
        val showContinue = appPreferences.getValue(appPreferences.homeContinueWatching)
        val showNextUp = appPreferences.getValue(appPreferences.homeNextUp)
        val showLatest = appPreferences.getValue(appPreferences.homeLatest)
        val hideSpoilers = appPreferences.getValue(appPreferences.hideEpisodeSpoilers)
        val showLogos = appPreferences.getValue(appPreferences.tvShowLogos)

        val suggestions =
            if (showSuggestions) {
                currentSuggestions
                    .mapNotNull { it.toFindroidItem() }
                    .takeIf { it.isNotEmpty() }
                    ?.let { HomeItem.Suggestions(id = uuidSuggestions, items = it) }
            } else {
                null
            }

        val resume =
            if (showContinue) {
                resumeItems
                    .mapNotNull { it.toFindroidItem() }
                    .takeIf { it.isNotEmpty() }
                    ?.let {
                        HomeItem.Section(
                            HomeSection(uuidContinueWatching, uiTextContinueWatching, it),
                        )
                    }
            } else {
                null
            }

        val nextUp =
            if (showNextUp) {
                nextUpItems
                    .mapNotNull { it.toFindroidItem() }
                    .takeIf { it.isNotEmpty() }
                    ?.let { HomeItem.Section(HomeSection(uuidNextUp, uiTextNextUp, it)) }
            } else {
                null
            }

        val viewItems =
            if (showLatest) {
                views
                    .mapNotNull { cachedView ->
                        val parsedViewId =
                            runCatching { Uuid.parse(cachedView.id) }.getOrNull()
                                ?: return@mapNotNull null
                        val items = cachedView.items.mapNotNull { it.toFindroidItem() }
                        if (items.isEmpty()) return@mapNotNull null
                        View(
                            id = parsedViewId,
                            name = cachedView.name,
                            items = items,
                            type = CollectionType.fromString(cachedView.type),
                        )
                    }
                    .map { HomeItem.ViewItem(it) }
            } else {
                emptyList()
            }

        val avatarModel: Any? = parsedUserId?.let { uid ->
            userAvatarStore.getLocalAvatarPath(uid, userPrimaryImageTag)
        }

        return HomeState(
            server =
                Server(
                    id = serverId,
                    name = serverName,
                    currentServerAddressId = null,
                    currentUserId = parsedUserId,
                ),
            userName = userName,
            userImageUrl = avatarModel,
            suggestionsSection = suggestions,
            resumeSection = resume,
            nextUpSection = nextUp,
            views = viewItems,
            showLogos = showLogos,
            hideEpisodeSpoilers = hideSpoilers,
            isLoading = isLoading,
            error = null,
        )
    }

    private fun HomeState.hasContent(): Boolean =
        suggestionsSection != null ||
            resumeSection != null ||
            nextUpSection != null ||
            views.isNotEmpty()

    private suspend fun <T> loadSectionResult(load: suspend () -> T): Result<T> {
        return try {
            Result.success(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e("HomeViewModel", "Failed to load home section", e)
            Result.failure(e)
        }
    }

    private suspend fun fetchSuggestions(forceRefresh: Boolean = false): HomeItem.Suggestions? {
        Logger.i("HomeViewModel", "Fetching suggestions")
        if (!appPreferences.getValue(appPreferences.homeSuggestions)) {
            return null
        }

        val items = repository.getSuggestions(forceRefresh)

        return if (items.isEmpty()) {
            null
        } else {
            HomeItem.Suggestions(id = uuidSuggestions, items = items)
        }
    }

    private suspend fun fetchResumeItems(): HomeItem.Section? {
        Logger.i("HomeViewModel", "Fetching resume items")
        if (!appPreferences.getValue(appPreferences.homeContinueWatching)) {
            return null
        }

        val resumeItems = repository.getResumeItems()

        return if (resumeItems.isEmpty()) {
            null
        } else {
            HomeItem.Section(HomeSection(uuidContinueWatching, uiTextContinueWatching, resumeItems))
        }
    }

    private suspend fun fetchNextUpItems(): HomeItem.Section? {
        Logger.i("HomeViewModel", "Fetching next up items")
        if (!appPreferences.getValue(appPreferences.homeNextUp)) {
            return null
        }

        val nextUpItems = repository.getNextUp()

        return if (nextUpItems.isEmpty()) {
            null
        } else {
            HomeItem.Section(HomeSection(uuidNextUp, uiTextNextUp, nextUpItems))
        }
    }

    private suspend fun fetchViews(): List<HomeItem.ViewItem> {
        Logger.i("HomeViewModel", "Fetching views")
        if (!appPreferences.getValue(appPreferences.homeLatest)) {
            return emptyList()
        }
        // Filter user library views down to only supported collection types (e.g. movies, tv shows)
        val supportedViews =
            repository.getUserViews().filter { view ->
                view.collectionType in CollectionType.supported
            }
        // Concurrently fetch latest media items for each supported library view
        return coroutineScope {
            supportedViews
                .map { view ->
                    async {
                        val latest = repository.getLatestMedia(Uuid.parse(view.id))
                        view to latest
                    }
                }
                .awaitAll()
        }
        // Exclude empty view categories and map remaining views to HomeItem.ViewItem wrappers
        .filter { (_, latest) -> latest.isNotEmpty() }
            .map { (view, latest) -> HomeItem.ViewItem(view.toView(latest)) }
    }

    fun onAction(action: HomeAction) {
        when (action) {
            is HomeAction.OnFavoriteClick -> toggleItemFavorite(action.item)
            is HomeAction.OnOfflineClick -> {
                viewModelScope.launch {
                    serverConnectionManager.probeNow()
                    loadData(forceLoadingIndicator = false)
                }
            }
            is HomeAction.OnRetryClick,
            is HomeAction.Refresh -> {
                viewModelScope.launch {
                    if (serverConnectionManager.state.value.isOffline) {
                        serverConnectionManager.probeNow()
                        loadData(forceLoadingIndicator = false)
                    } else {
                        _state.update { it.copy(isLoading = true, error = null) }
                        loadData(forceLoadingIndicator = true)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun toggleItemFavorite(item: FindroidItem) {
        val targetFavorite = !item.favorite
        updateItemFavoriteInState(item.id, targetFavorite)
        viewModelScope.launch {
            runCatching {
                if (targetFavorite) {
                    repository.markAsFavorite(item.id)
                } else {
                    repository.unmarkAsFavorite(item.id)
                }
            }
                .onFailure { e ->
                    Logger.e("HomeViewModel", "Failed to toggle favorite for item ${item.id}", e)
                    updateItemFavoriteInState(item.id, !targetFavorite)
                }
        }
    }

    private fun updateItemFavoriteInState(itemId: Uuid, favorite: Boolean) {
        _state.update { current ->
            current.copy(
                suggestionsSection =
                    current.suggestionsSection?.let { section ->
                        section.copy(
                            items =
                                section.items.map {
                                    if (it.id == itemId) it.withFavorite(favorite) else it
                                },
                        )
                    },
                resumeSection =
                    current.resumeSection?.let { section ->
                        section.copy(
                            homeSection =
                                section.homeSection.copy(
                                    items =
                                        section.homeSection.items.map {
                                            if (it.id == itemId) it.withFavorite(favorite) else it
                                        },
                                ),
                        )
                    },
                nextUpSection =
                    current.nextUpSection?.let { section ->
                        section.copy(
                            homeSection =
                                section.homeSection.copy(
                                    items =
                                        section.homeSection.items.map {
                                            if (it.id == itemId) it.withFavorite(favorite) else it
                                        },
                                ),
                        )
                    },
                views =
                    current.views.map { viewItem ->
                        viewItem.copy(
                            view =
                                viewItem.view.copy(
                                    items =
                                        viewItem.view.items.map {
                                            if (it.id == itemId) it.withFavorite(favorite) else it
                                        },
                                ),
                        )
                    },
            )
        }
    }

    private fun FindroidItem.withFavorite(favorite: Boolean): FindroidItem =
        when (this) {
            is FindroidMovie -> copy(favorite = favorite)
            is FindroidShow -> copy(favorite = favorite)
            is FindroidEpisode -> copy(favorite = favorite)
            is FindroidSeason -> copy(favorite = favorite)
            is FindroidBoxSet -> copy(favorite = favorite)
            is FindroidFolder -> copy(favorite = favorite)
            is FindroidCollection -> copy(favorite = favorite)
            else -> this
        }

    suspend fun getShow(showId: Uuid): FindroidShow = repository.getShow(showId)
}

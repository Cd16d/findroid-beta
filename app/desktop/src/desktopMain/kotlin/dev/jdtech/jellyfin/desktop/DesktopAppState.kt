package dev.jdtech.jellyfin.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.jdtech.jellyfin.desktop.components.DesktopSettingsCategory
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.player.core.controller.MediaPlaybackRequest
import kotlin.uuid.Uuid

/** All navigation destinations inside `:app:desktop`. */
sealed interface DesktopRoute {
    data object Home : DesktopRoute

    data object Libraries : DesktopRoute

    data class Library(
        val parentId: Uuid,
        val name: String,
        val collectionType: CollectionType = CollectionType.Movies,
    ) : DesktopRoute

    data class Collection(val parentId: Uuid, val name: String) : DesktopRoute

    data object Favorites : DesktopRoute

    data object Downloads : DesktopRoute

    data class ShowDownloads(val showId: Uuid, val showTitle: String) : DesktopRoute

    data class Search(val query: String) : DesktopRoute

    data class Movie(val itemId: Uuid) : DesktopRoute

    data class Show(val itemId: Uuid) : DesktopRoute

    data class Season(val seriesId: Uuid, val seasonId: Uuid, val title: String = "") : DesktopRoute

    data class Episode(val itemId: Uuid) : DesktopRoute

    data class Person(val personId: Uuid) : DesktopRoute

    data class Player(val request: MediaPlaybackRequest) : DesktopRoute

    // Setup routes (rendered on a separate full-window root without sidebar or search bar)
    data object SetupServers : DesktopRoute

    data object SetupAddServer : DesktopRoute

    data class SetupServerAddresses(val serverId: String) : DesktopRoute

    data object SetupUsers : DesktopRoute

    data class SetupLogin(val prefilledUsername: String = "") : DesktopRoute

    data class AccountManagement(val userId: Uuid) : DesktopRoute
}

fun DesktopRoute.isSetupRoute(): Boolean =
    this is DesktopRoute.SetupAddServer ||
        this is DesktopRoute.SetupServers ||
        this is DesktopRoute.SetupServerAddresses ||
        this is DesktopRoute.SetupUsers ||
        this is DesktopRoute.SetupLogin

/** Browser-style navigation + shell overlay state for `:app:desktop`. */
@Stable
class DesktopAppState(initialRoute: DesktopRoute = DesktopRoute.Home) {
    private val backStack = mutableStateListOf(initialRoute)
    private val forwardStack = mutableStateListOf<DesktopRoute>()

    val currentRoute: DesktopRoute
        get() = backStack.lastOrNull() ?: DesktopRoute.Home

    val canGoBack: Boolean
        get() = backStack.size > 1

    val canGoForward: Boolean
        get() = forwardStack.isNotEmpty()

    var isSidebarExpanded by mutableStateOf(true)
    var isAccountMenuOpen by mutableStateOf(false)
    var isSettingsOpen by mutableStateOf(false)
    var settingsCategory by mutableStateOf(DesktopSettingsCategory.APPEARANCE)
    var isSyncPlayOpen by mutableStateOf(false)
    var isRemotePickerOpen by mutableStateOf(false)
    var isSearchPopoverOpen by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    val searchHistory = mutableStateListOf<String>()
    var refreshTrigger by mutableStateOf(0)
    var isRefreshing by mutableStateOf(false)
    var isScreenLoading by mutableStateOf(false)

    fun navigate(route: DesktopRoute, clearHistory: Boolean = false) {
        if (clearHistory) {
            backStack.clear()
            forwardStack.clear()
            backStack.add(route)
            isRefreshing = false
            isScreenLoading = false
            Logger.d(TAG, "Navigate (clearHistory): ${route.logName()}")
            return
        }
        if (currentRoute == route) return
        backStack.add(route)
        forwardStack.clear()
        isRefreshing = false
        isScreenLoading = false
        Logger.d(TAG, "Navigate: ${route.logName()} (stack=${backStack.size})")
    }

    fun goBack() {
        if (backStack.size > 1) {
            val popped = backStack.removeAt(backStack.lastIndex)
            forwardStack.add(popped)
            isRefreshing = false
            isScreenLoading = false
            Logger.d(TAG, "GoBack: ${popped.logName()} -> ${currentRoute.logName()}")
        }
    }

    fun goForward() {
        if (forwardStack.isNotEmpty()) {
            val next = forwardStack.removeAt(forwardStack.lastIndex)
            backStack.add(next)
            isRefreshing = false
            isScreenLoading = false
            Logger.d(TAG, "GoForward: ${next.logName()}")
        }
    }

    fun refresh() {
        isRefreshing = true
        refreshTrigger++
        Logger.d(TAG, "Refresh requested on ${currentRoute.logName()} (trigger=$refreshTrigger)")
    }

    private fun DesktopRoute.logName(): String =
        when (this) {
            is DesktopRoute.Player -> "Player(itemId=${request.itemId})"
            is DesktopRoute.ShowDownloads -> "ShowDownloads(showId=$showId)"
            is DesktopRoute.Search -> "Search(len=${query.length})"
            is DesktopRoute.SetupLogin -> "SetupLogin"
            is DesktopRoute.AccountManagement -> "AccountManagement(userId=$userId)"
            else -> toString()
        }

    private companion object {
        const val TAG = "DesktopNav"
    }

    fun submitSearch(raw: String) {
        val trimmed = raw.trim()
        searchQuery = trimmed
        isSearchPopoverOpen = false
        if (trimmed.isNotEmpty()) {
            searchHistory.remove(trimmed)
            searchHistory.add(0, trimmed)
            while (searchHistory.size > 12) {
                searchHistory.removeAt(searchHistory.lastIndex)
            }
            navigate(DesktopRoute.Search(trimmed))
        }
    }

    fun removeHistoryEntry(entry: String) {
        searchHistory.remove(entry)
    }

    fun navigateToItem(item: FindroidItem) {
        when (item) {
            is FindroidMovie -> navigate(DesktopRoute.Movie(item.id))
            is FindroidShow -> navigate(DesktopRoute.Show(item.id))
            is FindroidSeason -> navigate(DesktopRoute.Season(item.seriesId, item.id, item.name))
            is FindroidEpisode -> navigate(DesktopRoute.Episode(item.id))
            else -> navigate(DesktopRoute.Movie(item.id))
        }
    }
}

@Composable
fun rememberDesktopAppState(initialRoute: DesktopRoute = DesktopRoute.Home): DesktopAppState =
    remember {
        DesktopAppState(initialRoute)
    }

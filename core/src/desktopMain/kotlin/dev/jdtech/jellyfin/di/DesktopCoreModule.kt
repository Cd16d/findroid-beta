package dev.jdtech.jellyfin.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import dev.jdtech.jellyfin.account.UserAccountRepository
import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.api.createDesktopJellyfinApi
import dev.jdtech.jellyfin.cache.HomeCacheStore
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.MIGRATION_6_7
import dev.jdtech.jellyfin.database.MIGRATION_9_10
import dev.jdtech.jellyfin.database.ServerDatabase
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.platform.DesktopPlatformDeviceInfo
import dev.jdtech.jellyfin.platform.DesktopPlatformPaths
import dev.jdtech.jellyfin.platform.JvmPlatformBridges
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformDeviceInfo
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.platform.Slf4jAppLogger
import dev.jdtech.jellyfin.repository.DelegatingJellyfinRepository
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.repository.JellyfinRepositoryImpl
import dev.jdtech.jellyfin.repository.JellyfinRepositoryOfflineImpl
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.createDesktopDataStore
import dev.jdtech.jellyfin.utils.CarouselImagePrefetcher
import dev.jdtech.jellyfin.utils.Downloader
import dev.jdtech.jellyfin.utils.JvmDownloader
import dev.jdtech.jellyfin.utils.JvmNetworkConnectivity
import dev.jdtech.jellyfin.utils.NetworkConnectivity
import dev.jdtech.jellyfin.utils.NoOpCarouselImagePrefetcher
import dev.jdtech.jellyfin.viewmodels.MainViewModel
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Koin module providing desktop JVM implementations for `:core`, `:data`, and `:settings`. */
val desktopCoreModule = module {
    JvmPlatformBridges.install()
    Logger.delegate = Slf4jAppLogger

    single<CoroutineScope>(ApplicationScopeQualifier) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    single<PlatformPaths> { DesktopPlatformPaths() }
    single<PlatformDeviceInfo> { DesktopPlatformDeviceInfo(get()) }

    single<DataStore<Preferences>> { createDesktopDataStore() }

    single {
        AppPreferences(
                dataStore = get(),
                isTv = false,
                scope = get(ApplicationScopeQualifier),
                onError = { message, throwable -> Logger.w("AppPreferences", message, throwable) },
            )
            .also { prefs -> runBlocking { prefs.awaitInitialized() } }
    }

    single<ServerDatabaseDao> {
        val paths: PlatformPaths = get()
        val dbFile = File(paths.filesDir.toString(), "servers.db")
        dbFile.parentFile?.mkdirs()
        Room.databaseBuilder<ServerDatabase>(name = dbFile.absolutePath)
            .setDriver(BundledSQLiteDriver())
            .addMigrations(MIGRATION_6_7, MIGRATION_9_10)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
            .getServerDatabaseDao()
    }

    single<NetworkConnectivity> { JvmNetworkConnectivity() }
    single<CarouselImagePrefetcher> { NoOpCarouselImagePrefetcher }

    single<OkHttpClient> { OkHttpClient.Builder().build() }

    single<OkHttpClient>(DownloadHttpClientQualifier) {
        OkHttpClient.Builder()
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    single<JellyfinApi> {
        val appPreferences: AppPreferences = get()
        val database: ServerDatabaseDao = get()
        val okHttpClient: OkHttpClient = get()
        val appBuildInfo: AppBuildInfo = get()
        val jellyfinApi =
            createDesktopJellyfinApi(
                deviceInfo = get(),
                versionName = appBuildInfo.versionName,
                requestTimeout = appPreferences.getValue(appPreferences.requestTimeout),
                connectTimeout = appPreferences.getValue(appPreferences.connectTimeout),
                socketTimeout = appPreferences.getValue(appPreferences.socketTimeout),
                okHttpClient = okHttpClient,
            )

        val serverId = appPreferences.getValue(appPreferences.currentServer)
        if (serverId != null) {
            runBlocking {
                val serverWithAddressAndUser =
                    database.getServerWithAddressAndUser(serverId) ?: return@runBlocking
                val serverAddress = serverWithAddressAndUser.address ?: return@runBlocking
                val user = serverWithAddressAndUser.user

                jellyfinApi.apply {
                    api.update(baseUrl = serverAddress.address, accessToken = user?.accessToken)
                    userId = user?.id
                }
            }
        }
        jellyfinApi
    }

    single { JellyfinRepositoryImpl(get(), get(), get(), get()) }
    single { JellyfinRepositoryOfflineImpl(get(), get(), get(), get()) }

    single {
        ServerConnectionManager(
            okHttpClient = get(),
            jellyfinApi = get(),
            database = get(),
            appPreferences = get(),
            networkConnectivity = get(),
            appScope = get(ApplicationScopeQualifier),
        )
    }
    single<ServerConnectionMonitor> { get<ServerConnectionManager>() }

    single<JellyfinRepository> {
        DelegatingJellyfinRepository(
            online = get<JellyfinRepositoryImpl>(),
            offline = get<JellyfinRepositoryOfflineImpl>(),
            connectionManager = get<ServerConnectionMonitor>(),
        )
    }

    single { HomeCacheStore(get(), get(), get()) }
    single {
        val jellyfinApi: JellyfinApi = get()
        UserAvatarStore(
            paths = get(),
            httpClient = jellyfinApi.httpClient,
            database = get(),
            appPreferences = get(),
            headerAvatarSizePx = 168,
        )
    }
    single { AccountSecurityManager(get()) }
    single {
        UserAccountRepository(
            database = get(),
            jellyfinApi = get(),
            okHttpClient = get(),
            userAvatarStore = get(),
            appPreferences = get(),
        )
    }

    single<Downloader> {
        JvmDownloader(
            database = get(),
            jellyfinRepository = get(),
            jellyfinApi = get(),
            appPreferences = get(),
            paths = get(),
            userAvatarStore = get(),
            scope = get(ApplicationScopeQualifier),
        )
    }

    viewModelOf(::MainViewModel)
}

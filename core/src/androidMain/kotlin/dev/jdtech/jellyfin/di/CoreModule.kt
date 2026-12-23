package dev.jdtech.jellyfin.di

import android.content.pm.PackageManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dev.jdtech.jellyfin.account.UserAccountRepository
import dev.jdtech.jellyfin.api.createAndroidJellyfinApi
import dev.jdtech.jellyfin.cache.AndroidAvatarBitmapCacheHook
import dev.jdtech.jellyfin.cache.HomeCacheStore
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.core.presentation.downloader.DownloadQueue
import dev.jdtech.jellyfin.core.presentation.downloader.DownloaderViewModel
import dev.jdtech.jellyfin.database.MIGRATION_6_7
import dev.jdtech.jellyfin.database.MIGRATION_9_10
import dev.jdtech.jellyfin.database.ServerDatabase
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.platform.AndroidPlatformDeviceInfo
import dev.jdtech.jellyfin.platform.AndroidPlatformPaths
import dev.jdtech.jellyfin.platform.JvmPlatformBridges
import dev.jdtech.jellyfin.platform.Logger
import dev.jdtech.jellyfin.platform.PlatformDeviceInfo
import dev.jdtech.jellyfin.platform.PlatformPaths
import dev.jdtech.jellyfin.platform.TimberAppLogger
import dev.jdtech.jellyfin.repository.DelegatingJellyfinRepository
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.repository.JellyfinRepositoryImpl
import dev.jdtech.jellyfin.repository.JellyfinRepositoryOfflineImpl
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppBuildInfo
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.createAndroidDataStore
import dev.jdtech.jellyfin.utils.Downloader
import dev.jdtech.jellyfin.utils.DownloaderImpl
import dev.jdtech.jellyfin.utils.NetworkConnectivity
import dev.jdtech.jellyfin.utils.NetworkConnectivityImpl
import dev.jdtech.jellyfin.utils.NetworkPrewarmer
import dev.jdtech.jellyfin.utils.NetworkPriorityManager
import dev.jdtech.jellyfin.utils.download.MediaDownloadEngine
import dev.jdtech.jellyfin.viewmodels.MainViewModel
import dev.jdtech.jellyfin.work.ImagesDownloaderWorker
import dev.jdtech.jellyfin.work.MediaAttachmentsWorker
import dev.jdtech.jellyfin.work.MpvCleanupWorker
import dev.jdtech.jellyfin.work.SyncWorker
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.worker
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import timber.log.Timber

val coreModule = module {
    JvmPlatformBridges.install()
    Logger.delegate = TimberAppLogger

    single<PlatformPaths> { AndroidPlatformPaths(androidContext()) }
    single<PlatformDeviceInfo> { AndroidPlatformDeviceInfo(androidContext()) }

    single<CoroutineScope>(ApplicationScopeQualifier) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    single<DataStore<Preferences>> { createAndroidDataStore(androidContext()) }

    single {
        val context = androidContext()
        val isTv = runCatching {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        }
            .getOrDefault(false)
        AppPreferences(
                dataStore = get(),
                isTv = isTv,
                scope = get(ApplicationScopeQualifier),
                onError = { message, throwable -> Timber.w(throwable, message) },
            )
            .also { prefs -> runBlocking { prefs.awaitInitialized() } }
    }

    single { WorkManager.getInstance(androidApplication()) }

    single<ServerDatabaseDao> {
        Room.databaseBuilder(
                androidContext().applicationContext,
                ServerDatabase::class.java,
                "servers",
            )
            .setDriver(AndroidSQLiteDriver())
            .addMigrations(MIGRATION_6_7, MIGRATION_9_10)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
            .getServerDatabaseDao()
    }

    single { NetworkPriorityManager() }

    single<NetworkConnectivity> { NetworkConnectivityImpl(androidApplication()) }

    single<OkHttpClient> {
        val priorityManager: NetworkPriorityManager = get()
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                priorityManager.onUiRequestStarted()
                try {
                    chain.proceed(chain.request())
                } finally {
                    priorityManager.onUiRequestFinished()
                }
            }
            .build()
    }

    single<OkHttpClient>(DownloadHttpClientQualifier) {
        OkHttpClient.Builder()
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    single {
        val appPreferences: AppPreferences = get()
        val database: ServerDatabaseDao = get()
        val okHttpClient: OkHttpClient = get()
        val appBuildInfo: AppBuildInfo = get()
        val jellyfinApi =
            createAndroidJellyfinApi(
                context = androidContext(),
                requestTimeout = appPreferences.getValue(appPreferences.requestTimeout),
                connectTimeout = appPreferences.getValue(appPreferences.connectTimeout),
                socketTimeout = appPreferences.getValue(appPreferences.socketTimeout),
                okHttpClient = okHttpClient,
                versionName = appBuildInfo.versionName,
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
        val workManager: WorkManager = get()
        ServerConnectionManager(
            okHttpClient = get(),
            jellyfinApi = get(),
            database = get(),
            appPreferences = get(),
            networkConnectivity = get(),
            appScope = get(ApplicationScopeQualifier),
            onOnlineSyncTrigger = {
                val constraints =
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                val syncWorkRequest =
                    OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build()
                workManager.enqueueUniqueWork(
                    uniqueWorkName = "syncUserData",
                    existingWorkPolicy = ExistingWorkPolicy.KEEP,
                    request = syncWorkRequest,
                )
            },
        )
    }
    single<ServerConnectionMonitor> { get<ServerConnectionManager>() }

    single<JellyfinRepository> {
        DelegatingJellyfinRepository(
            online = get<JellyfinRepositoryImpl>(),
            offline = get<JellyfinRepositoryOfflineImpl>(),
            connectionManager = get(),
        )
    }

    single { HomeCacheStore(get(), get(), get()) }
    single {
        val density = androidContext().resources.displayMetrics.density
        val avatarSizePx = (56f * density).roundToInt().coerceAtLeast(112)
        val jellyfinApi: dev.jdtech.jellyfin.api.JellyfinApi = get()
        UserAvatarStore(
            paths = get(),
            httpClient = jellyfinApi.httpClient,
            database = get(),
            appPreferences = get(),
            headerAvatarSizePx = avatarSizePx,
            bitmapCacheHook = AndroidAvatarBitmapCacheHook,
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

    single { NetworkPrewarmer(get(), get(), get()) }

    single {
        MediaDownloadEngine(
            client = get(DownloadHttpClientQualifier),
            connectivity = get(),
            priorityManager = get(),
        )
    }

    single<Downloader> {
        DownloaderImpl(
            context = androidApplication(),
            database = get(),
            jellyfinRepository = get(),
            appPreferences = get(),
            workManager = get(),
            engine = get(),
        )
    }

    single {
        DownloadQueue(
            downloader = get(),
            appPreferences = get(),
            repositoryProvider = { get<JellyfinRepository>() },
            database = get(),
            context = androidContext(),
            externalScope = get(ApplicationScopeQualifier),
        )
    }

    viewModelOf(::MainViewModel)
    viewModel {
        DownloaderViewModel(
            downloader = get(),
            downloadQueue = get(),
            appPreferences = get(),
            jellyfinRepository = get(),
            savedStateHandle = get(),
        )
    }

    worker { params ->
        SyncWorker(
            context = androidContext(),
            workerParams = params.get(),
            database = get(),
            appPreferences = get(),
            okHttpClient = get(),
            userAvatarStore = get(),
            appBuildInfo = get(),
        )
    }
    workerOf(::MpvCleanupWorker)
    workerOf(::ImagesDownloaderWorker)
    worker { params ->
        MediaAttachmentsWorker(
            appContext = androidContext(),
            params = params.get(),
            repository = get(),
            database = get(),
            client = get(),
        )
    }
}

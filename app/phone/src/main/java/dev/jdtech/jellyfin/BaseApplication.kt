package dev.jdtech.jellyfin

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.google.android.material.color.DynamicColors
import dev.jdtech.jellyfin.cache.HomeCacheStore
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.di.coreModule
import dev.jdtech.jellyfin.di.phoneAppModule
import dev.jdtech.jellyfin.film.di.filmModule
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.player.cast.di.castModule
import dev.jdtech.jellyfin.player.core.di.playerCoreModule
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.local.di.playerLocalModule
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.di.settingsModule
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.Constants
import dev.jdtech.jellyfin.setup.di.setupModule
import dev.jdtech.jellyfin.utils.NetworkPrewarmer
import dev.jdtech.jellyfin.utils.ReleaseTree
import dev.jdtech.jellyfin.work.MpvCleanupWorker
import dev.jdtech.jellyfin.work.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.factory.KoinWorkerFactory
import org.koin.core.context.startKoin
import timber.log.Timber

class BaseApplication :
    Application(),
    Configuration.Provider,
    SingletonImageLoader.Factory,
    Application.ActivityLifecycleCallbacks {
    private val appPreferences: AppPreferences by inject()

    private val okHttpClient: OkHttpClient by inject()

    private val applicationScope: CoroutineScope by inject(ApplicationScopeQualifier)

    private val networkPrewarmer: NetworkPrewarmer by inject()

    private val homeCacheStore: HomeCacheStore by inject()

    private val userAvatarStore: UserAvatarStore by inject()

    private val serverConnectionManager: ServerConnectionManager by inject()

    private val accountSecurityManager: AccountSecurityManager by inject()

    private val jellyfinRemoteReceiver: JellyfinRemoteReceiver by inject()

    private var startedActivities = 0

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(KoinWorkerFactory()).build()

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@BaseApplication)
            modules(
                phoneAppModule,
                settingsModule,
                coreModule,
                setupModule,
                filmModule,
                playerCoreModule,
                castModule,
                playerLocalModule,
            )
        }
        registerActivityLifecycleCallbacks(this)

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(ReleaseTree())
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val currentTheme = appPreferences.getTheme()
            val mode =
                when (currentTheme) {
                    Constants.Theme.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                    Constants.Theme.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                    Constants.Theme.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                }
            AppCompatDelegate.setDefaultNightMode(mode)
        }

        if (appPreferences.getValue(appPreferences.dynamicColors)) {
            DynamicColors.applyToActivitiesIfAvailable(this)
        }

        // Pre-warm connection monitor, remote receiver, cache, avatars, DNS/TLS sockets, and
        // background WorkManager outside the main thread.
        applicationScope.launch {
            launch { serverConnectionManager.startMonitoring() }
            launch {
                jellyfinRemoteReceiver.configureDeviceCapabilities(supportsTvNavigation = false)
            }
            launch { homeCacheStore.preloadActiveUserCache() }
            launch { userAvatarStore.preloadActiveServerAvatars() }
            launch { networkPrewarmer.prewarm() }
            launch {
                val workManager = WorkManager.getInstance(applicationContext)
                scheduleUserDataSync(workManager)
                if (!appPreferences.getValue(appPreferences.mpvMigrated)) {
                    scheduleMpvCleanup(workManager)
                }
            }
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { okHttpClient },
                        cacheStrategy = { CacheControlCacheStrategy() },
                    ),
                )
                add(SvgDecoder.Factory())
            }
            .diskCachePolicy(
                if (appPreferences.getValue(appPreferences.imageCache)) CachePolicy.ENABLED
                else CachePolicy.DISABLED,
            )
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(
                        appPreferences.getValue(appPreferences.imageCacheSize) * 1024L * 1024,
                    )
                    .build()
            }
            .crossfade(true)
            .build()
    }

    override fun onActivityStarted(activity: Activity) {
        if (startedActivities == 0) {
            accountSecurityManager.onAppForegrounded()
            applicationScope.launch { jellyfinRemoteReceiver.onAppForegrounded() }
        }
        startedActivities++
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        if (startedActivities == 0 && !activity.isChangingConfigurations) {
            accountSecurityManager.onAppBackgrounded()
            jellyfinRemoteReceiver.onAppBackgrounded()
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityResumed(activity: Activity) {}

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {}

    private fun scheduleUserDataSync(workManager: WorkManager) {
        val constraints =
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        val syncWorkRequest =
            OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(constraints).build()

        workManager.enqueueUniqueWork(
            uniqueWorkName = "syncUserData",
            existingWorkPolicy = ExistingWorkPolicy.KEEP,
            request = syncWorkRequest,
        )
    }

    private fun scheduleMpvCleanup(workManager: WorkManager) {
        val cleanupRequest = OneTimeWorkRequestBuilder<MpvCleanupWorker>().build()

        workManager.enqueueUniqueWork(
            uniqueWorkName = "mpv_cleanup",
            existingWorkPolicy = ExistingWorkPolicy.KEEP,
            request = cleanupRequest,
        )
    }
}

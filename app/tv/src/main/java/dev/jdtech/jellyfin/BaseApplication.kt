package dev.jdtech.jellyfin

import android.app.Activity
import android.app.Application
import android.os.Bundle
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
import dev.jdtech.jellyfin.di.ApplicationScopeQualifier
import dev.jdtech.jellyfin.di.coreModule
import dev.jdtech.jellyfin.di.tvAppModule
import dev.jdtech.jellyfin.film.di.filmModule
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.player.core.di.playerCoreModule
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.player.local.di.playerLocalModule
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.di.settingsModule
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.di.setupModule
import dev.jdtech.jellyfin.utils.ReleaseTree
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber

class BaseApplication :
    Application(), SingletonImageLoader.Factory, Application.ActivityLifecycleCallbacks {
    private val appPreferences: AppPreferences by inject()

    private val okHttpClient: OkHttpClient by inject()

    private val applicationScope: CoroutineScope by inject(ApplicationScopeQualifier)

    private val serverConnectionManager: ServerConnectionManager by inject()

    private val accountSecurityManager: AccountSecurityManager by inject()

    private val jellyfinRemoteReceiver: JellyfinRemoteReceiver by inject()

    private var activeActivityCount = 0

    companion object {
        var isAppInForeground: Boolean = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@BaseApplication)
            modules(
                tvAppModule,
                settingsModule,
                coreModule,
                setupModule,
                filmModule,
                playerCoreModule,
                playerLocalModule,
            )
        }
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(ReleaseTree())
        }
        registerActivityLifecycleCallbacks(this)
        applicationScope.launch {
            launch { serverConnectionManager.startMonitoring() }
            launch {
                jellyfinRemoteReceiver.configureDeviceCapabilities(supportsTvNavigation = true)
            }
        }
    }

    override fun onActivityStarted(activity: Activity) {
        if (activeActivityCount == 0) {
            accountSecurityManager.onAppForegrounded()
            applicationScope.launch { jellyfinRemoteReceiver.onAppForegrounded() }
        }
        activeActivityCount++
        isAppInForeground = activeActivityCount > 0
    }

    override fun onActivityStopped(activity: Activity) {
        activeActivityCount = (activeActivityCount - 1).coerceAtLeast(0)
        isAppInForeground = activeActivityCount > 0
        if (activeActivityCount == 0 && !activity.isChangingConfigurations) {
            accountSecurityManager.onAppBackgrounded()
            jellyfinRemoteReceiver.onAppBackgrounded()
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityResumed(activity: Activity) {}

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {}

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(this)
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
}

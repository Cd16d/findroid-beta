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
import dagger.hilt.android.HiltAndroidApp
import dev.jdtech.jellyfin.network.ServerConnectionManager
import dev.jdtech.jellyfin.player.core.remote.JellyfinRemoteReceiver
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.ReleaseTree
import javax.inject.Inject
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import timber.log.Timber

@HiltAndroidApp
class BaseApplication :
    Application(), SingletonImageLoader.Factory, Application.ActivityLifecycleCallbacks {
    @Inject lateinit var appPreferences: AppPreferences

    @Inject lateinit var okHttpClient: OkHttpClient

    @Inject lateinit var serverConnectionManager: ServerConnectionManager

    @Inject lateinit var accountSecurityManager: AccountSecurityManager

    @Inject lateinit var jellyfinRemoteReceiver: JellyfinRemoteReceiver

    private var activeActivityCount = 0

    companion object {
        var isAppInForeground: Boolean = false
            private set
    }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(ReleaseTree())
        }
        registerActivityLifecycleCallbacks(this)
        serverConnectionManager.startMonitoring()
        jellyfinRemoteReceiver.configureDeviceCapabilities(supportsTvNavigation = true)
    }

    override fun onActivityStarted(activity: Activity) {
        if (activeActivityCount == 0) {
            accountSecurityManager.onAppForegrounded()
            jellyfinRemoteReceiver.onAppForegrounded()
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

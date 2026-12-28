package dev.jdtech.jellyfin.settings.domain

/**
 * Build-time metadata supplied by each application target so shared modules stay free of
 * Android-generated `BuildConfig` classes and flavor-specific compilation.
 */
data class AppBuildInfo(
    val versionCode: Int,
    val versionName: String,
    val isProprietary: Boolean,
    val isDebug: Boolean,
)

package dev.jdtech.jellyfin.player.desktop

import com.sun.jna.Native
import dev.jdtech.jellyfin.platform.Logger
import java.io.File

/**
 * Loads `libmpv` prioritizing the self-contained directory packaged inside Compose Desktop
 * (`compose.application.resources.dir`), falling back to OS library search paths for dev runs.
 */
object MpvNativeLoader {
    private const val TAG = "MpvNativeLoader"

    @Volatile private var cached: Result<MpvNativeLibrary>? = null

    fun candidatePaths(
        resourcesDir: String? = System.getProperty("compose.application.resources.dir"),
        osName: String = System.getProperty("os.name").orEmpty(),
    ): List<String> {
        val isWindows = osName.contains("win", ignoreCase = true)
        val fileNames =
            if (isWindows) {
                listOf("libmpv-2.dll", "mpv-2.dll", "libmpv.dll")
            } else {
                listOf("libmpv.so.2", "libmpv.so")
            }

        val candidates = mutableListOf<String>()
        if (!resourcesDir.isNullOrBlank()) {
            val base = File(resourcesDir)
            for (sub in listOf("", "libmpv", "native", "lib")) {
                val dir = if (sub.isEmpty()) base else File(base, sub)
                for (name in fileNames) {
                    val file = File(dir, name)
                    if (file.isFile) {
                        candidates.add(file.absolutePath)
                    }
                }
            }
        }
        // System fallback names for dev environments / distro `.deb` packages.
        candidates.addAll(
            if (isWindows) listOf("libmpv-2", "mpv-2") else listOf("mpv", "libmpv.so.2"),
        )
        return candidates.distinct()
    }

    fun load(): Result<MpvNativeLibrary> {
        cached?.let {
            return it
        }
        synchronized(this) {
            cached?.let {
                return it
            }
            val result = runCatching {
                val candidates = candidatePaths()
                Logger.d(TAG, "Searching for libmpv in candidates: $candidates")
                val failures = mutableListOf<String>()
                for (candidate in candidates) {
                    try {
                        val lib = Native.load(candidate, MpvNativeLibrary::class.java)
                        Logger.i(TAG, "Loaded libmpv from: $candidate")
                        return@runCatching lib
                    } catch (t: Throwable) {
                        Logger.d(TAG, "Candidate libmpv failed: $candidate (${t.message})")
                        failures.add("$candidate -> ${t.message}")
                    }
                }
                val error =
                    UnsatisfiedLinkError(
                        "Unable to load libmpv native library. Tried:\n" +
                            failures.joinToString("\n"),
                    )
                Logger.e(TAG, "Failed to load libmpv from all candidates", error)
                throw error
            }
            cached = result
            return result
        }
    }
}

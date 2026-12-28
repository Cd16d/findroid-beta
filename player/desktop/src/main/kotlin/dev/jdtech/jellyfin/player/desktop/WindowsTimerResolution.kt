package dev.jdtech.jellyfin.player.desktop

import com.sun.jna.Library
import com.sun.jna.Native
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private interface WinmmLibrary : Library {
    fun timeBeginPeriod(uPeriod: Int): Int

    fun timeEndPeriod(uPeriod: Int): Int
}

/**
 * Requests a 1 ms Windows multimedia timer period during active video playback so audio/video
 * sleeps and frame presentation stay smooth under background PC load. Strictly paired and no-op on
 * non-Windows platforms.
 */
internal class WindowsTimerResolution {
    private val acquired = AtomicBoolean(false)

    private val winmm: WinmmLibrary? by lazy {
        if (!isWindows) return@lazy null
        runCatching { Native.load("winmm", WinmmLibrary::class.java) }.getOrNull()
    }

    fun acquire() {
        val lib = winmm ?: return
        if (acquired.compareAndSet(false, true)) {
            val rc = runCatching { lib.timeBeginPeriod(1) }.getOrDefault(-1)
            if (rc != 0) {
                acquired.set(false)
            }
        }
    }

    fun release() {
        val lib = winmm ?: return
        if (acquired.compareAndSet(true, false)) {
            runCatching { lib.timeEndPeriod(1) }
        }
    }

    private companion object {
        val isWindows: Boolean =
            System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).contains("win")
    }
}

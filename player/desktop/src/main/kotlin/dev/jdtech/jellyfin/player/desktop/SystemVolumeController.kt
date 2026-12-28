package dev.jdtech.jellyfin.player.desktop

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import dev.jdtech.jellyfin.platform.Logger
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/** Snapshot of the operating system's master audio output volume and mute state. */
data class SystemVolumeSnapshot(val volumePercent: Int, val isMuted: Boolean)

/** Platform-neutral bridge for reading and updating the OS master output volume. */
interface SystemVolumeController : AutoCloseable {
    val isSupported: Boolean

    fun read(): SystemVolumeSnapshot?

    fun setVolume(volumePercent: Int): Boolean

    fun setMuted(muted: Boolean): Boolean

    override fun close() = Unit

    companion object {
        private const val TAG = "SystemVolumeController"

        fun createDefault(): SystemVolumeController {
            val osName = System.getProperty("os.name").orEmpty().lowercase()
            if (!osName.contains("win")) {
                return NoOpSystemVolumeController
            }
            return try {
                WindowsCoreAudioVolumeController()
            } catch (t: Throwable) {
                Logger.w(TAG, "Windows Core Audio volume sync unavailable; falling back to mpv", t)
                NoOpSystemVolumeController
            }
        }
    }
}

/** Fallback [SystemVolumeController] used when OS volume integration is unavailable. */
object NoOpSystemVolumeController : SystemVolumeController {
    override val isSupported: Boolean = false

    override fun read(): SystemVolumeSnapshot? = null

    override fun setVolume(volumePercent: Int): Boolean = false

    override fun setMuted(muted: Boolean): Boolean = false
}

private interface Ole32CoreAudio : StdCallLibrary {
    fun CoInitializeEx(pvReserved: Pointer?, dwCoInit: Int): Int

    fun CoUninitialize()

    fun CoCreateInstance(
        rclsid: Pointer,
        pUnkOuter: Pointer?,
        dwClsContext: Int,
        riid: Pointer,
        ppv: PointerByReference,
    ): Int

    fun CoTaskMemFree(pv: Pointer?)
}

/**
 * Windows Core Audio (`IMMDeviceEnumerator` + `IAudioEndpointVolume`) implementation using JNA COM
 * vtable calls on a dedicated single-threaded MTA executor.
 */
internal class WindowsCoreAudioVolumeController : SystemVolumeController {
    private val closed = AtomicBoolean(false)
    private val probeFailed = AtomicBoolean(false)
    private val probeLogged = AtomicBoolean(false)
    private val executorLazy = lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "findroid-sysvol").apply { isDaemon = true }
        }
    }
    private val executor
        get() = executorLazy.value

    // All COM state is confined strictly to the executor thread.
    private var comInitialized = false
    private var ole32Ref: Ole32CoreAudio? = null
    private var enumeratorPtr: Pointer? = null
    private var endpointVolumePtr: Pointer? = null
    private var cachedDeviceId: String? = null
    private var lastDeviceCheckMs = 0L

    private fun ole32(): Ole32CoreAudio {
        ole32Ref?.let {
            return it
        }
        return Native.load("ole32", Ole32CoreAudio::class.java, W32APIOptions.DEFAULT_OPTIONS)
            .also {
                ole32Ref = it
            }
    }

    private val clsidMMDeviceEnumerator =
        guidMemory(
            0xBCDE0395.toInt(),
            0xE52F.toShort(),
            0x467C.toShort(),
            byteArrayOf(
                0x8E.toByte(),
                0x3D,
                0xC4.toByte(),
                0x57,
                0x92.toByte(),
                0x91.toByte(),
                0x69,
                0x2E,
            ),
        )
    private val iidIMMDeviceEnumerator =
        guidMemory(
            0xA95664D2.toInt(),
            0x9614.toShort(),
            0x4F35.toShort(),
            byteArrayOf(
                0xA7.toByte(),
                0x46,
                0xDE.toByte(),
                0x8D.toByte(),
                0xB6.toByte(),
                0x36,
                0x17,
                0xE6.toByte(),
            ),
        )
    private val iidIAudioEndpointVolume =
        guidMemory(
            0x5CDF2C82.toInt(),
            0x841E.toShort(),
            0x4546.toShort(),
            byteArrayOf(0x97.toByte(), 0x22, 0x0C, 0xF7.toByte(), 0x40, 0x78, 0x22, 0x9A.toByte()),
        )

    override val isSupported: Boolean
        get() = !probeFailed.get()

    override fun read(): SystemVolumeSnapshot? {
        if (closed.get() || !isSupported) return null
        val snapshot = runOnComThread(defaultValue = null) { readOnThread() }
        if (snapshot != null && probeLogged.compareAndSet(false, true)) {
            Logger.i(
                TAG,
                "Windows Core Audio volume sync active (initial=${snapshot.volumePercent}%, muted=${snapshot.isMuted})",
            )
        } else if (snapshot == null && !probeLogged.get()) {
            if (probeFailed.compareAndSet(false, true)) {
                Logger.w(TAG, "Windows Core Audio probe unavailable; falling back to no-op")
            }
        }
        return snapshot
    }

    override fun setVolume(volumePercent: Int): Boolean {
        if (closed.get() || !isSupported) return false
        val scalar = (volumePercent.coerceIn(0, 100) / 100f)
        return runOnComThread(defaultValue = false) {
            withEndpointRetry { endpoint ->
                val hr =
                    vtableFn(endpoint, VT_SET_MASTER_VOLUME_SCALAR)
                        .invokeInt(arrayOf<Any?>(endpoint, scalar, null))
                hr >= 0
            }
        }
    }

    override fun setMuted(muted: Boolean): Boolean {
        if (closed.get() || !isSupported) return false
        val flag = if (muted) 1 else 0
        return runOnComThread(defaultValue = false) {
            withEndpointRetry { endpoint ->
                val hr =
                    vtableFn(endpoint, VT_SET_MUTE).invokeInt(arrayOf<Any?>(endpoint, flag, null))
                hr >= 0
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        if (!executorLazy.isInitialized()) return
        try {
            executor.submit { releaseComOnThread() }.get(CLOSE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {
            // Best-effort cleanup on shutdown.
        } finally {
            executor.shutdownNow()
        }
    }

    private fun <T> runOnComThread(defaultValue: T, block: () -> T): T {
        if (closed.get()) return defaultValue
        return try {
            executor.submit<T> { if (closed.get()) defaultValue else block() }.get()
        } catch (_: Throwable) {
            defaultValue
        }
    }

    private fun readOnThread(): SystemVolumeSnapshot? {
        val volBuf = Memory(4L)
        val muteBuf = Memory(4L)
        val ok = withEndpointRetry { endpoint ->
            val hrVol =
                vtableFn(endpoint, VT_GET_MASTER_VOLUME_SCALAR)
                    .invokeInt(arrayOf<Any?>(endpoint, volBuf))
            if (hrVol < 0) return@withEndpointRetry false
            val hrMute = vtableFn(endpoint, VT_GET_MUTE).invokeInt(arrayOf<Any?>(endpoint, muteBuf))
            hrMute >= 0
        }
        if (!ok) return null
        val scalar = volBuf.getFloat(0L)
        val percent = if (scalar.isFinite()) (scalar * 100f).roundToInt().coerceIn(0, 100) else 0
        val muted = muteBuf.getInt(0L) != 0
        return SystemVolumeSnapshot(volumePercent = percent, isMuted = muted)
    }

    private fun withEndpointRetry(block: (Pointer) -> Boolean): Boolean {
        val first = ensureEndpoint(forceRefresh = false) ?: return false
        if (block(first)) return true
        val refreshed = ensureEndpoint(forceRefresh = true) ?: return false
        return block(refreshed)
    }

    private fun ensureComInitialized(): Boolean {
        if (comInitialized) return true
        val lib =
            try {
                ole32()
            } catch (t: Throwable) {
                Logger.w(TAG, "Failed to load ole32", t)
                return false
            }
        val hr = lib.CoInitializeEx(null, COINIT_MULTITHREADED)
        // S_OK (0) and S_FALSE (1) both require a matching CoUninitialize on exit.
        if (hr == 0 || hr == 1) {
            comInitialized = true
            return true
        }
        Logger.w(TAG, "CoInitializeEx failed: hr=0x${hr.toUInt().toString(16)}")
        return false
    }

    private fun ensureEnumerator(): Pointer? {
        enumeratorPtr?.let {
            return it
        }
        if (!ensureComInitialized()) return null
        val outRef = PointerByReference()
        val hr =
            ole32()
                .CoCreateInstance(
                    clsidMMDeviceEnumerator,
                    null,
                    CLSCTX_ALL,
                    iidIMMDeviceEnumerator,
                    outRef,
                )
        val ptr = outRef.value
        if (hr < 0 || ptr == null) {
            Logger.w(
                TAG,
                "CoCreateInstance(MMDeviceEnumerator) failed: hr=0x${hr.toUInt().toString(16)}",
            )
            return null
        }
        enumeratorPtr = ptr
        return ptr
    }

    private fun ensureEndpoint(forceRefresh: Boolean): Pointer? {
        val now = System.currentTimeMillis()
        val current = endpointVolumePtr
        if (
            !forceRefresh && current != null && now - lastDeviceCheckMs < DEVICE_CHECK_INTERVAL_MS
        ) {
            return current
        }

        val enumerator = ensureEnumerator() ?: return null
        lastDeviceCheckMs = now

        val devicePtr =
            getDefaultRenderDevice(enumerator)
                ?: run {
                    releaseEndpointVolume()
                    cachedDeviceId = null
                    return null
                }
        try {
            val deviceId = readDeviceId(devicePtr)
            if (
                !forceRefresh && current != null && deviceId != null && deviceId == cachedDeviceId
            ) {
                return current
            }

            val volOut = Memory(Native.POINTER_SIZE.toLong())
            val hr =
                vtableFn(devicePtr, VT_DEVICE_ACTIVATE)
                    .invokeInt(
                        arrayOf<Any?>(devicePtr, iidIAudioEndpointVolume, CLSCTX_ALL, null, volOut),
                    )
            val newEndpoint = volOut.getPointer(0L)
            if (hr < 0 || newEndpoint == null) {
                releaseEndpointVolume()
                cachedDeviceId = null
                return null
            }

            releaseEndpointVolume()
            endpointVolumePtr = newEndpoint
            cachedDeviceId = deviceId
            return newEndpoint
        } finally {
            releaseComPointer(devicePtr)
        }
    }

    private fun getDefaultRenderDevice(enumerator: Pointer): Pointer? {
        val devOut = Memory(Native.POINTER_SIZE.toLong())
        val fn = vtableFn(enumerator, VT_GET_DEFAULT_AUDIO_ENDPOINT)
        var hr = fn.invokeInt(arrayOf<Any?>(enumerator, E_RENDER, E_MULTIMEDIA, devOut))
        if (hr < 0) {
            hr = fn.invokeInt(arrayOf<Any?>(enumerator, E_RENDER, E_CONSOLE, devOut))
        }
        if (hr < 0) return null
        return devOut.getPointer(0L)
    }

    private fun readDeviceId(devicePtr: Pointer): String? {
        val idOut = Memory(Native.POINTER_SIZE.toLong())
        val hr = vtableFn(devicePtr, VT_DEVICE_GET_ID).invokeInt(arrayOf<Any?>(devicePtr, idOut))
        if (hr < 0) return null
        val wideStrPtr = idOut.getPointer(0L) ?: return null
        return try {
            wideStrPtr.getWideString(0L)
        } finally {
            ole32().CoTaskMemFree(wideStrPtr)
        }
    }

    private fun releaseEndpointVolume() {
        endpointVolumePtr?.let { releaseComPointer(it) }
        endpointVolumePtr = null
    }

    private fun releaseComOnThread() {
        releaseEndpointVolume()
        enumeratorPtr?.let { releaseComPointer(it) }
        enumeratorPtr = null
        cachedDeviceId = null
        if (comInitialized) {
            runCatching { ole32Ref?.CoUninitialize() }
            comInitialized = false
        }
    }

    private fun releaseComPointer(ptr: Pointer) {
        runCatching { vtableFn(ptr, VT_IUNKNOWN_RELEASE).invokeInt(arrayOf<Any?>(ptr)) }
    }

    private fun vtableFn(comPtr: Pointer, index: Int): Function {
        val vtable = comPtr.getPointer(0L)
        val fnPtr = vtable.getPointer(index.toLong() * Native.POINTER_SIZE)
        return Function.getFunction(fnPtr, Function.ALT_CONVENTION)
    }

    private fun guidMemory(d1: Int, d2: Short, d3: Short, d4: ByteArray): Memory {
        require(d4.size == 8)
        return Memory(16L).apply {
            setInt(0L, d1)
            setShort(4L, d2)
            setShort(6L, d3)
            write(8L, d4, 0, 8)
        }
    }

    private companion object {
        const val TAG = "WindowsCoreAudio"
        const val COINIT_MULTITHREADED = 0
        const val CLSCTX_ALL = 0x17
        const val E_RENDER = 0
        const val E_CONSOLE = 0
        const val E_MULTIMEDIA = 1

        const val VT_IUNKNOWN_RELEASE = 2
        const val VT_DEVICE_ACTIVATE = 3
        const val VT_DEVICE_GET_ID = 5
        const val VT_GET_DEFAULT_AUDIO_ENDPOINT = 4
        const val VT_SET_MASTER_VOLUME_SCALAR = 7
        const val VT_GET_MASTER_VOLUME_SCALAR = 9
        const val VT_SET_MUTE = 14
        const val VT_GET_MUTE = 15

        const val DEVICE_CHECK_INTERVAL_MS = 1_500L
        const val PROBE_TIMEOUT_MS = 1_000L
        const val CLOSE_TIMEOUT_MS = 1_000L
    }
}

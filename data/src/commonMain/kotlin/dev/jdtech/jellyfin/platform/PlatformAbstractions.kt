package dev.jdtech.jellyfin.platform

import okio.Path

/** Platform-neutral logging contract used in `commonMain` modules. */
interface AppLogger {
    fun d(tag: String, message: String)

    fun i(tag: String, message: String)

    fun w(tag: String, message: String, throwable: Throwable? = null)

    fun e(tag: String, message: String, throwable: Throwable? = null)
}

/** Lightweight global facade for logging inside pure `commonMain` code. */
object Logger {
    var delegate: AppLogger =
        object : AppLogger {
            override fun d(tag: String, message: String) = Unit

            override fun i(tag: String, message: String) = Unit

            override fun w(tag: String, message: String, throwable: Throwable?) = Unit

            override fun e(tag: String, message: String, throwable: Throwable?) = Unit
        }

    fun d(tag: String, message: String) = delegate.d(tag, message)

    fun i(tag: String, message: String) = delegate.i(tag, message)

    fun w(tag: String, message: String, throwable: Throwable? = null) =
        delegate.w(tag, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) =
        delegate.e(tag, message, throwable)
}

/** Platform-neutral filesystem directories used by shared caches, avatars, and downloads. */
interface PlatformPaths {
    val filesDir: Path
    val noBackupFilesDir: Path
    val cacheDir: Path
    val configDir: Path
    val downloadsDir: Path
}

/** Platform-neutral device metadata reported to the Jellyfin server. */
interface PlatformDeviceInfo {
    val deviceId: String
    val deviceName: String
    val clientName: String
    val languages: List<String>
}

/** Optional hook invoked when avatar files change so Android can keep its bitmap LRU warm. */
interface AvatarBitmapCacheHook {
    fun onFileReady(path: String)

    fun evictPrefix(dirPath: String)
}

object NoOpAvatarBitmapCacheHook : AvatarBitmapCacheHook {
    override fun onFileReady(path: String) = Unit

    override fun evictPrefix(dirPath: String) = Unit
}

/** Delegate contract for salted PBKDF2-HMAC-SHA256 hashing of local profile PIN/sequence locks. */
interface PasswordHasherDelegate {
    fun createSaltedHash(
        secret: String,
        iterations: Int,
        keyLengthBits: Int,
    ): Pair<String, String>

    fun verifySaltedHash(
        secret: String,
        saltB64: String,
        expectedHashB64: String,
        iterations: Int,
        keyLengthBits: Int,
    ): Boolean
}

/** Delegate contract for platform-backed file operations used by shared disk caches. */
interface PlatformFileOpsDelegate {
    fun ensureDir(dir: String)

    fun exists(path: String): Boolean

    fun fileSize(path: String): Long

    fun readText(path: String): String?

    fun writeTextAtomic(path: String, content: String)

    fun readBytes(path: String): ByteArray?

    fun writeBytesAtomic(path: String, bytes: ByteArray)

    fun delete(path: String): Boolean

    fun listFileNames(dir: String): List<String>
}

/** Global PBKDF2 facade wired by platform startup (`JvmPlatformBridges.install()`). */
object PasswordHasher {
    var delegate: PasswordHasherDelegate? = null

    fun createSaltedHash(
        secret: String,
        iterations: Int = 100_000,
        keyLengthBits: Int = 256,
    ): Pair<String, String> =
        checkNotNull(delegate) { "PasswordHasher.delegate has not been initialized" }
            .createSaltedHash(secret, iterations, keyLengthBits)

    fun verifySaltedHash(
        secret: String,
        saltB64: String,
        expectedHashB64: String,
        iterations: Int = 100_000,
        keyLengthBits: Int = 256,
    ): Boolean =
        checkNotNull(delegate) { "PasswordHasher.delegate has not been initialized" }
            .verifySaltedHash(secret, saltB64, expectedHashB64, iterations, keyLengthBits)
}

/** Global file-operations facade wired by platform startup (`JvmPlatformBridges.install()`). */
object PlatformFileOps {
    var delegate: PlatformFileOpsDelegate? = null

    private fun requireDelegate(): PlatformFileOpsDelegate =
        checkNotNull(delegate) { "PlatformFileOps.delegate has not been initialized" }

    fun ensureDir(dir: String) = requireDelegate().ensureDir(dir)

    fun exists(path: String): Boolean = requireDelegate().exists(path)

    fun fileSize(path: String): Long = requireDelegate().fileSize(path)

    fun readText(path: String): String? = requireDelegate().readText(path)

    fun writeTextAtomic(path: String, content: String) =
        requireDelegate().writeTextAtomic(path, content)

    fun readBytes(path: String): ByteArray? = requireDelegate().readBytes(path)

    fun writeBytesAtomic(path: String, bytes: ByteArray) =
        requireDelegate().writeBytesAtomic(path, bytes)

    fun delete(path: String): Boolean = requireDelegate().delete(path)

    fun listFileNames(dir: String): List<String> = requireDelegate().listFileNames(dir)
}

/** Global monotonic clock facade wired by platform startup (`JvmPlatformBridges.install()`). */
object PlatformClock {
    var monotonicMillisProvider: () -> Long = {
        kotlin.time.Clock.System.now().toEpochMilliseconds()
    }
    var monotonicNanosProvider: () -> Long = {
        kotlin.time.Clock.System.now().toEpochMilliseconds() * 1_000_000L
    }
}

/** Returns a platform file size in bytes, or `0L` if missing. */
fun platformFileSize(path: String): Long = PlatformFileOps.delegate?.fileSize(path) ?: 0L

/** Returns a monotonic millisecond timestamp suitable for elapsed-time guards. */
fun monotonicMillis(): Long = PlatformClock.monotonicMillisProvider()

/** Returns a monotonic nanosecond timestamp suitable for wire-timed RTT measurements. */
fun monotonicNanos(): Long = PlatformClock.monotonicNanosProvider()

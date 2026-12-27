package dev.jdtech.jellyfin.desktop.account

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import dev.jdtech.jellyfin.platform.Logger
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.concurrent.Volatile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Probes desktop input hardware capabilities so PIN screens can default to keyboard-first entry on
 * laptops/desktops and auto-expand the touch keypad on slate/tablet PCs without a keyboard.
 */
object DesktopDeviceCapabilities {
    private const val TAG = "DesktopDeviceCaps"
    private const val SM_CONVERTIBLESLATEMODE = 0x2003
    private const val RIM_TYPEKEYBOARD = 1

    private interface User32 : Library {
        fun GetSystemMetrics(nIndex: Int): Int

        fun GetRawInputDeviceList(
            pRawInputDeviceList: Pointer?,
            puiNumDevices: IntByReference,
            cbSize: Int,
        ): Int
    }

    private val user32: User32? by lazy {
        runCatching { Native.load("user32", User32::class.java) }
            .onFailure { Logger.w(TAG, "Failed to load user32.dll", it) }
            .getOrNull()
    }

    fun hasPhysicalKeyboard(): Boolean {
        if (!isWindowsOs()) return true
        return runCatching {
                val api = user32 ?: return@runCatching true
                // SM_CONVERTIBLESLATEMODE returns 0 in tablet/slate mode (e.g., detached Surface).
                if (api.GetSystemMetrics(SM_CONVERTIBLESLATEMODE) == 0) {
                    return@runCatching false
                }

                // RAWINPUTDEVICELIST is HANDLE + DWORD (+ 4-byte padding on 64-bit) = 2 * pointer
                // size.
                val structSize = 2 * Native.POINTER_SIZE
                val numDevicesRef = IntByReference(0)
                if (api.GetRawInputDeviceList(null, numDevicesRef, structSize) == -1) {
                    return@runCatching true
                }
                val numDevices = numDevicesRef.value
                if (numDevices == 0) return@runCatching false
                if (numDevices < 0) return@runCatching true

                val buffer = Memory(numDevices.toLong() * structSize.toLong())
                val fetched = api.GetRawInputDeviceList(buffer, numDevicesRef, structSize)
                if (fetched < 0) return@runCatching true

                var keyboardCount = 0
                for (index in 0 until fetched) {
                    val dwTypeOffset = index.toLong() * structSize.toLong() + Native.POINTER_SIZE
                    if (buffer.getInt(dwTypeOffset) == RIM_TYPEKEYBOARD) {
                        keyboardCount++
                    }
                }
                val hasKeyboard = keyboardCount > 0
                Logger.d(
                    TAG,
                    "Physical keyboard detection: hasKeyboard=$hasKeyboard (keyboardCount=$keyboardCount, totalDevices=$fetched)",
                )
                hasKeyboard
            }
            .onFailure { Logger.w(TAG, "Failed to detect physical keyboard presence", it) }
            .getOrDefault(true)
    }
}

enum class BiometricVerifyResult {
    VERIFIED,
    CANCELED,
    NOT_AVAILABLE,
    FAILED,
}

/**
 * Integrates with Windows Hello (`Windows.Security.Credentials.UI.UserConsentVerifier`) via a
 * hidden PowerShell host process without adding WinRT native bindings.
 */
object DesktopBiometricAuthenticator {
    private const val TAG = "DesktopBiometric"
    private const val AVAILABILITY_TIMEOUT_SECONDS = 10L
    private const val VERIFICATION_TIMEOUT_SECONDS = 120L
    private const val HELLO_MESSAGE_ENV = "FINDROID_HELLO_MSG"

    private val AVAILABILITY_SCRIPT =
        """
        Add-Type -AssemblyName System.Runtime.WindowsRuntime
        ${'$'}m = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { ${'$'}_.Name -eq 'AsTask' -and ${'$'}_.GetParameters().Count -eq 1 -and ${'$'}_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
        [Windows.Security.Credentials.UI.UserConsentVerifier,Windows.Security.Credentials.UI,ContentType=WindowsRuntime] | Out-Null
        ${'$'}op = [Windows.Security.Credentials.UI.UserConsentVerifier]::CheckAvailabilityAsync()
        ${'$'}t = ${'$'}m.MakeGenericMethod([Windows.Security.Credentials.UI.UserConsentVerifierAvailability]).Invoke(${'$'}null, @(${'$'}op))
        ${'$'}t.Wait()
        ${'$'}t.Result
        """
            .trimIndent()

    private val VERIFICATION_SCRIPT =
        """
        Add-Type -AssemblyName System.Runtime.WindowsRuntime
        ${'$'}m = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { ${'$'}_.Name -eq 'AsTask' -and ${'$'}_.GetParameters().Count -eq 1 -and ${'$'}_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
        [Windows.Security.Credentials.UI.UserConsentVerifier,Windows.Security.Credentials.UI,ContentType=WindowsRuntime] | Out-Null
        ${'$'}op = [Windows.Security.Credentials.UI.UserConsentVerifier]::RequestVerificationAsync(${'$'}env:$HELLO_MESSAGE_ENV)
        ${'$'}t = ${'$'}m.MakeGenericMethod([Windows.Security.Credentials.UI.UserConsentVerifierResult]).Invoke(${'$'}null, @(${'$'}op))
        ${'$'}t.Wait()
        ${'$'}t.Result
        """
            .trimIndent()

    @Volatile private var cachedAvailability: Boolean? = null

    fun parseAvailabilityOutput(stdout: String): Boolean =
        stdout.lineSequence().map { it.trim() }.any { it.equals("Available", ignoreCase = true) }

    fun parseVerificationOutput(stdout: String): BiometricVerifyResult {
        val resultLine =
            stdout.lineSequence().map { it.trim() }.lastOrNull { it.isNotEmpty() }
                ?: return BiometricVerifyResult.FAILED
        return when {
            resultLine.equals("Verified", ignoreCase = true) -> BiometricVerifyResult.VERIFIED
            resultLine.equals("Canceled", ignoreCase = true) -> BiometricVerifyResult.CANCELED
            resultLine.equals("DeviceNotPresent", ignoreCase = true) ||
                resultLine.equals("NotConfiguredForUser", ignoreCase = true) ||
                resultLine.equals("DisabledByPolicy", ignoreCase = true) ->
                BiometricVerifyResult.NOT_AVAILABLE
            else -> BiometricVerifyResult.FAILED
        }
    }

    suspend fun isAvailable(forceRefresh: Boolean = false): Boolean =
        withContext(Dispatchers.IO) {
            if (!isWindowsOs()) return@withContext false
            if (!forceRefresh) {
                cachedAvailability?.let {
                    return@withContext it
                }
            }
            val available = runCatching {
                val process =
                    ProcessBuilder(
                            "powershell.exe",
                            "-NoProfile",
                            "-NonInteractive",
                            "-WindowStyle",
                            "Hidden",
                            "-Command",
                            AVAILABILITY_SCRIPT,
                        )
                        .redirectErrorStream(true)
                        .start()
                try {
                    val completed = process.waitFor(AVAILABILITY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    if (!completed) {
                        process.destroyForcibly()
                        Logger.d(TAG, "Windows Hello availability check timed out")
                        return@runCatching false
                    }
                    val stdout = process.inputStream.bufferedReader().use { it.readText() }
                    val result = parseAvailabilityOutput(stdout)
                    Logger.d(
                        TAG,
                        "Windows Hello availability: $result (exit=${process.exitValue()})",
                    )
                    result
                } finally {
                    if (process.isAlive) {
                        process.destroyForcibly()
                    }
                }
            }
                .onFailure { Logger.w(TAG, "Windows Hello availability check failed", it) }
                .getOrDefault(false)
            cachedAvailability = available
            available
        }

    suspend fun authenticate(reason: String): BiometricVerifyResult =
        withContext(Dispatchers.IO) {
            if (!isWindowsOs()) return@withContext BiometricVerifyResult.NOT_AVAILABLE
            runCatching {
                    val builder =
                        ProcessBuilder(
                                "powershell.exe",
                                "-NoProfile",
                                "-NonInteractive",
                                "-WindowStyle",
                                "Hidden",
                                "-Command",
                                VERIFICATION_SCRIPT,
                            )
                            .redirectErrorStream(true)
                    // Pass prompt text via environment variable to avoid interpolating it into
                    // script.
                    builder.environment()[HELLO_MESSAGE_ENV] = reason
                    val process = builder.start()
                    try {
                        val completed =
                            process.waitFor(VERIFICATION_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        if (!completed) {
                            process.destroyForcibly()
                            Logger.d(TAG, "Windows Hello verification timed out")
                            return@runCatching BiometricVerifyResult.FAILED
                        }
                        val stdout = process.inputStream.bufferedReader().use { it.readText() }
                        val outcome = parseVerificationOutput(stdout)
                        Logger.d(
                            TAG,
                            "Windows Hello verification outcome=$outcome (exit=${process.exitValue()})",
                        )
                        outcome
                    } finally {
                        if (process.isAlive) {
                            process.destroyForcibly()
                        }
                    }
                }
                .onFailure { Logger.w(TAG, "Windows Hello verification failed", it) }
                .getOrDefault(BiometricVerifyResult.FAILED)
        }
}

private fun isWindowsOs(): Boolean =
    System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).contains("win")

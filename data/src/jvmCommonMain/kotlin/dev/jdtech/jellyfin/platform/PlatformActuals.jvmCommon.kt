package dev.jdtech.jellyfin.platform

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Installs JVM/Android implementations for shared `commonMain` platform facades. */
object JvmPlatformBridges {
    private val secureRandom = SecureRandom()
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val SALT_BYTES = 16

    private val passwordHasher =
        object : PasswordHasherDelegate {
            override fun createSaltedHash(
                secret: String,
                iterations: Int,
                keyLengthBits: Int,
            ): Pair<String, String> {
                val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
                val hash = pbkdf2(secret, salt, iterations, keyLengthBits)
                val encoder = Base64.getEncoder()
                return encoder.encodeToString(salt) to encoder.encodeToString(hash)
            }

            override fun verifySaltedHash(
                secret: String,
                saltB64: String,
                expectedHashB64: String,
                iterations: Int,
                keyLengthBits: Int,
            ): Boolean {
                val decoder = Base64.getDecoder()
                val salt = runCatching { decoder.decode(saltB64) }.getOrNull() ?: return false
                val expectedHash =
                    runCatching { decoder.decode(expectedHashB64) }.getOrNull() ?: return false
                val actualHash = pbkdf2(secret, salt, iterations, keyLengthBits)
                return MessageDigest.isEqual(actualHash, expectedHash)
            }

            private fun pbkdf2(
                secret: String,
                salt: ByteArray,
                iterations: Int,
                keyLengthBits: Int,
            ): ByteArray {
                val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, keyLengthBits)
                return try {
                    SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
                } finally {
                    spec.clearPassword()
                }
            }
        }

    private val fileOps =
        object : PlatformFileOpsDelegate {
            override fun ensureDir(dir: String) {
                File(dir).mkdirs()
            }

            override fun exists(path: String): Boolean = File(path).exists()

            override fun fileSize(path: String): Long = File(path).length()

            override fun readText(path: String): String? {
                val file = File(path)
                if (!file.exists() || !file.isFile) return null
                return file.readText(Charsets.UTF_8)
            }

            override fun writeTextAtomic(path: String, content: String) {
                val target = File(path)
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, "${target.name}.tmp")
                try {
                    tmp.writeText(content, Charsets.UTF_8)
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                } catch (e: Exception) {
                    runCatching { tmp.delete() }
                    throw e
                }
            }

            override fun readBytes(path: String): ByteArray? {
                val file = File(path)
                if (!file.exists() || !file.isFile) return null
                return file.readBytes()
            }

            override fun writeBytesAtomic(path: String, bytes: ByteArray) {
                val target = File(path)
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, "${target.name}.tmp")
                try {
                    tmp.writeBytes(bytes)
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                } catch (e: Exception) {
                    runCatching { tmp.delete() }
                    throw e
                }
            }

            override fun delete(path: String): Boolean = runCatching {
                File(path).delete()
            }
                .getOrDefault(false)

            override fun listFileNames(dir: String): List<String> =
                File(dir).list()?.toList().orEmpty()
        }

    fun install() {
        PasswordHasher.delegate = passwordHasher
        PlatformFileOps.delegate = fileOps
        PlatformClock.monotonicMillisProvider = { System.nanoTime() / 1_000_000L }
        PlatformClock.monotonicNanosProvider = { System.nanoTime() }
    }
}

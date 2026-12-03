package dev.jdtech.jellyfin.security

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.models.AccountLockType
import dev.jdtech.jellyfin.models.User
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

sealed interface UnlockVerifyResult {
    data object Success : UnlockVerifyResult

    data class WrongSecret(val attemptsRemaining: Int) : UnlockVerifyResult

    data class LockedOut(val lockoutUntilEpochMs: Long) : UnlockVerifyResult
}

/**
 * Manages per-account local device locks (4-digit PIN and TV D-pad sequences), salted
 * PBKDF2-HMAC-SHA256 verification, progressive 5-attempt lockout cooldowns, and session/background
 * lock state.
 */
class AccountSecurityManager(
    private val database: ServerDatabaseDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val secureRandom = SecureRandom()

    private val _unlockedUserId = MutableStateFlow<UUID?>(null)
    val unlockedUserId = _unlockedUserId.asStateFlow()

    private val _pendingSwitchUserId = MutableStateFlow<UUID?>(null)
    val pendingSwitchUserId = _pendingSwitchUserId.asStateFlow()

    @Volatile private var backgroundedAtMs: Long? = null
    @Volatile private var suppressNextBackground: Boolean = false
    @Volatile private var activeUserSnapshot: User? = null

    fun setActiveUserSnapshot(user: User?) {
        activeUserSnapshot = user
    }

    /**
     * Stages a transition to [targetUserId] while preserving the previously unlocked user until the
     * database emits the new active user, preventing lock-screen flashes mid-switch.
     */
    fun switchUnlockedUser(targetUserId: UUID) {
        _pendingSwitchUserId.value = targetUserId
        backgroundedAtMs = null
    }

    fun clearPendingSwitch() {
        _pendingSwitchUserId.value = null
    }

    fun markUnlocked(userId: UUID) {
        _pendingSwitchUserId.value = null
        _unlockedUserId.value = userId
        backgroundedAtMs = null
    }

    fun lockSession() {
        _pendingSwitchUserId.value = null
        _unlockedUserId.value = null
    }

    fun isUserUnlocked(userId: UUID): Boolean =
        _unlockedUserId.value == userId || _pendingSwitchUserId.value == userId

    /**
     * Prevents the next app background/foreground cycle (such as launching the system Photo Picker
     * or Camera) from locking the active account.
     */
    fun suppressNextBackgroundLock() {
        suppressNextBackground = true
    }

    fun onAppBackgrounded() {
        if (suppressNextBackground) return
        backgroundedAtMs = clock()
    }

    fun onAppForegrounded(activeUser: User? = activeUserSnapshot) {
        if (suppressNextBackground) {
            suppressNextBackground = false
            backgroundedAtMs = null
            return
        }
        val bgAt = backgroundedAtMs ?: return
        backgroundedAtMs = null
        if (activeUser == null || !activeUser.isLocked) return

        val timeout = activeUser.resolvedLockTimeout
        if (timeout != AccountLockTimeout.NEVER && (clock() - bgAt) >= timeout.durationMs) {
            if (_unlockedUserId.value == activeUser.id) {
                _unlockedUserId.value = null
            }
            if (_pendingSwitchUserId.value == activeUser.id) {
                _pendingSwitchUserId.value = null
            }
        }
    }

    suspend fun setLock(
        userId: UUID,
        lockType: AccountLockType,
        rawSecret: String,
        biometricEnabled: Boolean = false,
        timeout: AccountLockTimeout? = null,
    ) {
        require(lockType != AccountLockType.NONE) { "Use clearLock to remove an account lock" }
        require(rawSecret.isNotBlank()) { "Lock secret must not be blank" }

        val existing = database.getUser(userId) ?: return
        val resolvedTimeout = timeout ?: existing.resolvedLockTimeout
        val (saltB64, hashB64) = withContext(Dispatchers.Default) { createSaltedHash(rawSecret) }

        database.updateUserSecurity(
            userId = userId,
            lockType = lockType.name,
            lockHash = hashB64,
            lockSalt = saltB64,
            biometricEnabled = biometricEnabled,
            lockTimeout = resolvedTimeout.name,
        )
        if (activeUserSnapshot == null || activeUserSnapshot?.id == userId) {
            markUnlocked(userId)
        }
    }

    suspend fun clearLock(userId: UUID) {
        val existing = database.getUser(userId) ?: return
        database.updateUserSecurity(
            userId = userId,
            lockType = AccountLockType.NONE.name,
            lockHash = null,
            lockSalt = null,
            biometricEnabled = false,
            lockTimeout = existing.lockTimeout,
        )
        if (_unlockedUserId.value == userId) {
            markUnlocked(userId)
        }
    }

    suspend fun setBiometricEnabled(userId: UUID, enabled: Boolean) {
        val existing = database.getUser(userId) ?: return
        val effectiveEnabled = enabled && existing.isLocked
        database.updateUserBiometric(userId = userId, biometricEnabled = effectiveEnabled)
    }

    suspend fun setLockTimeout(userId: UUID, timeout: AccountLockTimeout) {
        database.updateUserLockTimeout(userId = userId, lockTimeout = timeout.name)
    }

    suspend fun onBiometricVerified(userId: UUID) {
        database.updateUserLockout(userId = userId, failedAttempts = 0, lockoutUntilEpochMs = 0L)
        if (activeUserSnapshot == null || activeUserSnapshot?.id == userId) {
            markUnlocked(userId)
        }
    }

    suspend fun verifySecret(userId: UUID, rawSecret: String): UnlockVerifyResult {
        val user = database.getUser(userId) ?: return UnlockVerifyResult.Success
        if (!user.isLocked) return UnlockVerifyResult.Success

        val now = clock()
        if (user.lockoutUntilEpochMs > now) {
            return UnlockVerifyResult.LockedOut(user.lockoutUntilEpochMs)
        }

        val salt = user.lockSalt
        val expectedHash = user.lockHash
        val matches =
            if (salt != null && expectedHash != null) {
                withContext(Dispatchers.Default) { verifySaltedHash(rawSecret, salt, expectedHash) }
            } else {
                false
            }

        if (matches) {
            if (user.failedUnlockAttempts != 0 || user.lockoutUntilEpochMs != 0L) {
                database.updateUserLockout(
                    userId = userId,
                    failedAttempts = 0,
                    lockoutUntilEpochMs = 0L,
                )
            }
            return UnlockVerifyResult.Success
        }

        // Every 5 failed attempts triggers a progressive cooldown (30s, 60s, 90s, ..., max 5 min).
        // Once the cooldown expires, the user gets another full set of 5 attempts.
        val newAttempts = user.failedUnlockAttempts + 1
        return if (newAttempts % ATTEMPTS_PER_LOCKOUT == 0) {
            val tier = newAttempts / ATTEMPTS_PER_LOCKOUT
            val durationMs = (tier * BASE_LOCKOUT_DURATION_MS).coerceAtMost(MAX_LOCKOUT_DURATION_MS)
            val lockoutUntil = now + durationMs
            database.updateUserLockout(
                userId = userId,
                failedAttempts = newAttempts,
                lockoutUntilEpochMs = lockoutUntil,
            )
            UnlockVerifyResult.LockedOut(lockoutUntil)
        } else {
            database.updateUserLockout(
                userId = userId,
                failedAttempts = newAttempts,
                lockoutUntilEpochMs = 0L,
            )
            val remaining = ATTEMPTS_PER_LOCKOUT - (newAttempts % ATTEMPTS_PER_LOCKOUT)
            UnlockVerifyResult.WrongSecret(attemptsRemaining = remaining)
        }
    }

    private fun createSaltedHash(secret: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val hash = pbkdf2(secret, salt)
        val encoder = Base64.getEncoder()
        return encoder.encodeToString(salt) to encoder.encodeToString(hash)
    }

    private fun verifySaltedHash(
        secret: String,
        saltB64: String,
        expectedHashB64: String,
    ): Boolean {
        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(saltB64) }.getOrNull() ?: return false
        val expectedHash =
            runCatching { decoder.decode(expectedHashB64) }.getOrNull() ?: return false
        val actualHash = pbkdf2(secret, salt)
        return MessageDigest.isEqual(actualHash, expectedHash)
    }

    private fun pbkdf2(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val PBKDF2_ITERATIONS = 100_000
        private const val KEY_LENGTH_BITS = 256
        private const val SALT_BYTES = 16
        const val ATTEMPTS_PER_LOCKOUT = 5
        const val BASE_LOCKOUT_DURATION_MS = 30_000L
        const val MAX_LOCKOUT_DURATION_MS = 300_000L
    }
}

package dev.jdtech.jellyfin.security

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.models.AccountLockType
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.platform.PasswordHasher
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.uuid.Uuid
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
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val _unlockedUserId = MutableStateFlow<Uuid?>(null)
    val unlockedUserId = _unlockedUserId.asStateFlow()

    private val _pendingSwitchUserId = MutableStateFlow<Uuid?>(null)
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
    fun switchUnlockedUser(targetUserId: Uuid) {
        _pendingSwitchUserId.value = targetUserId
        backgroundedAtMs = null
    }

    fun clearPendingSwitch() {
        _pendingSwitchUserId.value = null
    }

    fun markUnlocked(userId: Uuid) {
        _pendingSwitchUserId.value = null
        _unlockedUserId.value = userId
        backgroundedAtMs = null
    }

    fun lockSession() {
        _pendingSwitchUserId.value = null
        _unlockedUserId.value = null
    }

    fun isUserUnlocked(userId: Uuid): Boolean =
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
        userId: Uuid,
        lockType: AccountLockType,
        rawSecret: String,
        biometricEnabled: Boolean = false,
        timeout: AccountLockTimeout? = null,
    ) {
        require(lockType != AccountLockType.NONE) { "Use clearLock to remove an account lock" }
        require(rawSecret.isNotBlank()) { "Lock secret must not be blank" }

        val existing = database.getUser(userId) ?: return
        val resolvedTimeout = timeout ?: existing.resolvedLockTimeout
        val (saltB64, hashB64) =
            withContext(Dispatchers.Default) {
                PasswordHasher.createSaltedHash(rawSecret, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
            }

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

    suspend fun clearLock(userId: Uuid) {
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

    suspend fun setBiometricEnabled(userId: Uuid, enabled: Boolean) {
        val existing = database.getUser(userId) ?: return
        val effectiveEnabled = enabled && existing.isLocked
        database.updateUserBiometric(userId = userId, biometricEnabled = effectiveEnabled)
    }

    suspend fun setLockTimeout(userId: Uuid, timeout: AccountLockTimeout) {
        database.updateUserLockTimeout(userId = userId, lockTimeout = timeout.name)
    }

    suspend fun onBiometricVerified(userId: Uuid) {
        database.updateUserLockout(userId = userId, failedAttempts = 0, lockoutUntilEpochMs = 0L)
        if (activeUserSnapshot == null || activeUserSnapshot?.id == userId) {
            markUnlocked(userId)
        }
    }

    suspend fun verifySecret(userId: Uuid, rawSecret: String): UnlockVerifyResult {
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
                withContext(Dispatchers.Default) {
                    PasswordHasher.verifySaltedHash(
                        rawSecret,
                        salt,
                        expectedHash,
                        PBKDF2_ITERATIONS,
                        KEY_LENGTH_BITS,
                    )
                }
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

    companion object {
        private const val PBKDF2_ITERATIONS = 100_000
        private const val KEY_LENGTH_BITS = 256
        const val ATTEMPTS_PER_LOCKOUT = 5
        const val BASE_LOCKOUT_DURATION_MS = 30_000L
        const val MAX_LOCKOUT_DURATION_MS = 300_000L
    }
}

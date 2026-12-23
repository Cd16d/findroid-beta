package dev.jdtech.jellyfin.security

import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.models.AccountLockTimeout
import dev.jdtech.jellyfin.models.AccountLockType
import dev.jdtech.jellyfin.models.DpadDirection
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.toSecretString
import dev.jdtech.jellyfin.platform.JvmPlatformBridges
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AccountSecurityManagerTest {
    private val userId = Uuid.parse("00000000-0000-0000-0000-000000000001")
    private var currentTimeMs = 1_000_000L
    private lateinit var storedUser: User
    private lateinit var dao: ServerDatabaseDao
    private lateinit var manager: AccountSecurityManager

    @Before
    fun setup() {
        JvmPlatformBridges.install()
        currentTimeMs = 1_000_000L
        storedUser = User(id = userId, name = "Alice", serverId = "server-1")
        dao = mockk(relaxed = true)
        coEvery { dao.getUser(userId) } answers { storedUser }
        coEvery {
            dao.updateUserSecurity(any(), any(), any(), any(), any(), any())
        } answers
            {
                storedUser =
                    storedUser.copy(
                        lockType = secondArg(),
                        lockHash = thirdArg(),
                        lockSalt = arg(3),
                        biometricEnabled = arg(4),
                        lockTimeout = arg(5),
                        failedUnlockAttempts = 0,
                        lockoutUntilEpochMs = 0L,
                    )
            }
        coEvery { dao.updateUserBiometric(any(), any()) } answers
            {
                storedUser = storedUser.copy(biometricEnabled = secondArg())
            }
        coEvery { dao.updateUserLockTimeout(any(), any()) } answers
            {
                storedUser = storedUser.copy(lockTimeout = secondArg())
            }
        coEvery { dao.updateUserLockout(any(), any(), any()) } answers
            {
                storedUser =
                    storedUser.copy(
                        failedUnlockAttempts = secondArg(),
                        lockoutUntilEpochMs = thirdArg(),
                    )
            }
        every { dao.observeUser(userId) } returns kotlinx.coroutines.flow.flowOf(storedUser)

        manager = AccountSecurityManager(database = dao, clock = { currentTimeMs })
    }

    @Test
    fun `setLock and verifySecret works for 4-digit PIN with unique salts`() = runTest {
        manager.setLock(userId, AccountLockType.PIN, "1234", biometricEnabled = true)
        val firstSalt = storedUser.lockSalt
        val firstHash = storedUser.lockHash
        assertNotNull(firstSalt)
        assertNotNull(firstHash)
        assertTrue(storedUser.isLocked)
        assertTrue(storedUser.biometricEnabled)

        assertEquals(UnlockVerifyResult.Success, manager.verifySecret(userId, "1234"))
        assertTrue(manager.verifySecret(userId, "0000") is UnlockVerifyResult.WrongSecret)

        manager.setLock(userId, AccountLockType.PIN, "1234")
        assertNotEquals(firstSalt, storedUser.lockSalt)
        assertNotEquals(firstHash, storedUser.lockHash)
        assertEquals(UnlockVerifyResult.Success, manager.verifySecret(userId, "1234"))
    }

    @Test
    fun `setLock and verifySecret works for 4-direction D-pad sequence`() = runTest {
        val sequence =
            listOf(
                DpadDirection.UP,
                DpadDirection.RIGHT,
                DpadDirection.DOWN,
                DpadDirection.LEFT,
            )
        manager.setLock(userId, AccountLockType.DPAD, sequence.toSecretString())
        assertEquals(AccountLockType.DPAD, storedUser.resolvedLockType)
        assertEquals(
            UnlockVerifyResult.Success,
            manager.verifySecret(userId, sequence.toSecretString()),
        )
        assertTrue(
            manager.verifySecret(
                userId,
                listOf(
                        DpadDirection.UP,
                        DpadDirection.UP,
                        DpadDirection.DOWN,
                        DpadDirection.LEFT,
                    )
                    .toSecretString(),
            ) is UnlockVerifyResult.WrongSecret,
        )
    }

    @Test
    fun `clearLock disables PIN and biometrics`() = runTest {
        manager.setLock(userId, AccountLockType.PIN, "2580", biometricEnabled = true)
        assertTrue(storedUser.isLocked)

        manager.clearLock(userId)
        assertFalse(storedUser.isLocked)
        assertFalse(storedUser.biometricEnabled)
        assertNull(storedUser.lockHash)
        assertNull(storedUser.lockSalt)
        assertEquals(AccountLockType.NONE, storedUser.resolvedLockType)
    }

    @Test
    fun `progressive 5-attempt lockout schedule grants 5 fresh attempts after each cooldown`() =
        runTest {
            manager.setLock(userId, AccountLockType.PIN, "9999")

            // First batch of 4 wrong attempts
            assertEquals(
                UnlockVerifyResult.WrongSecret(attemptsRemaining = 4),
                manager.verifySecret(userId, "1111"),
            )
            assertEquals(
                UnlockVerifyResult.WrongSecret(attemptsRemaining = 3),
                manager.verifySecret(userId, "1111"),
            )
            assertEquals(
                UnlockVerifyResult.WrongSecret(attemptsRemaining = 2),
                manager.verifySecret(userId, "1111"),
            )
            assertEquals(
                UnlockVerifyResult.WrongSecret(attemptsRemaining = 1),
                manager.verifySecret(userId, "1111"),
            )

            // 5th attempt triggers 30s lockout
            assertEquals(
                UnlockVerifyResult.LockedOut(currentTimeMs + 30_000L),
                manager.verifySecret(userId, "1111"),
            )
            // Even correct PIN is rejected while locked out
            assertEquals(
                UnlockVerifyResult.LockedOut(currentTimeMs + 30_000L),
                manager.verifySecret(userId, "9999"),
            )

            // Advance past 30s cooldown -> 5 fresh attempts (6..10)
            currentTimeMs += 30_001L
            assertEquals(
                UnlockVerifyResult.WrongSecret(attemptsRemaining = 4),
                manager.verifySecret(userId, "1111"),
            )
            assertEquals(
                UnlockVerifyResult.WrongSecret(attemptsRemaining = 3),
                manager.verifySecret(userId, "1111"),
            )
            assertEquals(
                UnlockVerifyResult.WrongSecret(attemptsRemaining = 2),
                manager.verifySecret(userId, "1111"),
            )
            assertEquals(
                UnlockVerifyResult.WrongSecret(attemptsRemaining = 1),
                manager.verifySecret(userId, "1111"),
            )

            // 10th attempt triggers 60s lockout
            assertEquals(
                UnlockVerifyResult.LockedOut(currentTimeMs + 60_000L),
                manager.verifySecret(userId, "1111"),
            )

            // Advance past 60s cooldown -> correct PIN unlocks and resets attempts
            currentTimeMs += 60_001L
            assertEquals(UnlockVerifyResult.Success, manager.verifySecret(userId, "9999"))
            assertEquals(0, storedUser.failedUnlockAttempts)
            assertEquals(0L, storedUser.lockoutUntilEpochMs)
        }

    @Test
    fun `background timeout and suppressNextBackgroundLock behave as configured`() = runTest {
        manager.setLock(
            userId = userId,
            lockType = AccountLockType.PIN,
            rawSecret = "4321",
            timeout = AccountLockTimeout.ONE_MINUTE,
        )
        manager.markUnlocked(userId)
        assertTrue(manager.isUserUnlocked(userId))

        // Less than 1 minute -> stays unlocked
        manager.onAppBackgrounded()
        currentTimeMs += 59_999L
        manager.onAppForegrounded(storedUser)
        assertTrue(manager.isUserUnlocked(userId))

        // At 1 minute -> locks session
        manager.onAppBackgrounded()
        currentTimeMs += 60_000L
        manager.onAppForegrounded(storedUser)
        assertFalse(manager.isUserUnlocked(userId))

        // Immediate timeout with suppressNextBackgroundLock -> stays unlocked
        manager.setLockTimeout(userId, AccountLockTimeout.IMMEDIATE)
        manager.markUnlocked(userId)
        manager.suppressNextBackgroundLock()
        manager.onAppBackgrounded()
        currentTimeMs += 5_000L
        manager.onAppForegrounded(storedUser)
        assertTrue(manager.isUserUnlocked(userId))

        // NEVER timeout -> stays unlocked indefinitely
        manager.setLockTimeout(userId, AccountLockTimeout.NEVER)
        manager.onAppBackgrounded()
        currentTimeMs += 3_600_000L
        manager.onAppForegrounded(storedUser)
        assertTrue(manager.isUserUnlocked(userId))
    }

    @Test
    fun `switchUnlockedUser keeps previous user unlocked until markUnlocked promotes target`() =
        runTest {
            val secondUserId = Uuid.parse("00000000-0000-0000-0000-000000000002")
            manager.setLock(userId = userId, lockType = AccountLockType.PIN, rawSecret = "1111")
            manager.markUnlocked(userId)

            manager.switchUnlockedUser(secondUserId)
            assertTrue(manager.isUserUnlocked(userId))
            assertTrue(manager.isUserUnlocked(secondUserId))
            assertEquals(secondUserId, manager.pendingSwitchUserId.value)

            manager.markUnlocked(secondUserId)
            assertFalse(manager.isUserUnlocked(userId))
            assertTrue(manager.isUserUnlocked(secondUserId))
            assertNull(manager.pendingSwitchUserId.value)

            manager.switchUnlockedUser(userId)
            manager.clearPendingSwitch()
            assertNull(manager.pendingSwitchUserId.value)
            assertTrue(manager.isUserUnlocked(secondUserId))
        }

    @Test
    fun `onBiometricVerified and setLock for secondary user do not revoke active user unlock`() =
        runTest {
            val secondaryUserId = Uuid.parse("00000000-0000-0000-0000-000000000002")
            val secondaryUser = User(id = secondaryUserId, name = "Bob", serverId = "server-1")
            coEvery { dao.getUser(secondaryUserId) } returns secondaryUser

            manager.setLock(userId = userId, lockType = AccountLockType.PIN, rawSecret = "1111")
            manager.markUnlocked(userId)
            manager.setActiveUserSnapshot(storedUser)

            manager.onBiometricVerified(secondaryUserId)
            assertTrue(manager.isUserUnlocked(userId))

            manager.setLock(
                userId = secondaryUserId,
                lockType = AccountLockType.PIN,
                rawSecret = "2222",
            )
            assertTrue(manager.isUserUnlocked(userId))
        }
}

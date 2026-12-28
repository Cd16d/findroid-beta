package dev.jdtech.jellyfin.desktop.di

import dev.jdtech.jellyfin.account.UserAccountRepository
import dev.jdtech.jellyfin.cache.UserAvatarStore
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.desktop.account.DesktopAccountManagementViewModel
import dev.jdtech.jellyfin.desktop.account.DesktopAccountUnlockViewModel
import dev.jdtech.jellyfin.network.ServerConnectionMonitor
import dev.jdtech.jellyfin.network.ServerConnectionState
import dev.jdtech.jellyfin.player.desktop.DesktopMpvPlayerController
import dev.jdtech.jellyfin.security.AccountSecurityManager
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.koin.dsl.koinApplication
import org.koin.dsl.module

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopAppModuleTest {
    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `desktopAppModule creates account ViewModels without resolving default lambda parameters`() {
        val connectionMonitor =
            mockk<ServerConnectionMonitor>(relaxed = true) {
                every { state } returns MutableStateFlow(ServerConnectionState())
            }
        val testDeps = module {
            single { mockk<ServerDatabaseDao>(relaxed = true) }
            single { mockk<UserAccountRepository>(relaxed = true) }
            single { mockk<AccountSecurityManager>(relaxed = true) }
            single { mockk<SetupRepository>(relaxed = true) }
            single { mockk<UserAvatarStore>(relaxed = true) }
            single { mockk<AppPreferences>(relaxed = true) }
            single { connectionMonitor }
            single { mockk<DesktopMpvPlayerController>(relaxed = true) }
        }
        val koinApp = koinApplication { modules(testDeps, desktopAppModule) }
        try {
            val unlockVm = koinApp.koin.get<DesktopAccountUnlockViewModel>()
            val mgmtVm = koinApp.koin.get<DesktopAccountManagementViewModel>()
            assertNotNull(unlockVm)
            assertNotNull(mgmtVm)
        } finally {
            koinApp.close()
        }
    }
}

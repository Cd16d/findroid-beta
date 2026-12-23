package dev.jdtech.jellyfin.setup.di

import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.models.PermissionDefinitions
import dev.jdtech.jellyfin.settings.presentation.enums.DeviceType
import dev.jdtech.jellyfin.setup.data.SetupRepositoryImpl
import dev.jdtech.jellyfin.setup.domain.SetupRepository
import dev.jdtech.jellyfin.setup.presentation.addresses.ServerAddressesViewModel
import dev.jdtech.jellyfin.setup.presentation.addresses.SettingsServerNetworkViewModel
import dev.jdtech.jellyfin.setup.presentation.addserver.AddServerViewModel
import dev.jdtech.jellyfin.setup.presentation.login.LoginViewModel
import dev.jdtech.jellyfin.setup.presentation.permission.PermissionRequest
import dev.jdtech.jellyfin.setup.presentation.permission.PermissionViewModel
import dev.jdtech.jellyfin.setup.presentation.servers.ServersViewModel
import dev.jdtech.jellyfin.setup.presentation.servers.SettingsServersViewModel
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerViewModel
import dev.jdtech.jellyfin.setup.presentation.users.SettingsUsersViewModel
import dev.jdtech.jellyfin.setup.presentation.users.UsersViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val setupModule = module {
    single<SetupRepository> {
        SetupRepositoryImpl(
            jellyfinApi = get(),
            database = get(),
            appPreferences = get(),
            userAvatarStore = get(),
            homeCacheStore = get(),
            serverConnectionManager = get(),
            accountSecurityManager = get(),
        )
    }

    single<List<PermissionRequest>> {
        val appPreferences: AppPreferences = get()
        listOf(
            PermissionRequest(
                permission = PermissionDefinitions.notifications,
                decidedPreference = appPreferences.notificationsPermissionDecided,
                supportedDeviceTypes = listOf(DeviceType.PHONE),
            ),
            PermissionRequest(
                permission = PermissionDefinitions.localNetwork,
                decidedPreference = appPreferences.localNetworkPermissionDecided,
                supportedDeviceTypes = listOf(DeviceType.PHONE, DeviceType.TV),
            ),
        )
    }

    viewModelOf(::AddServerViewModel)
    viewModelOf(::LoginViewModel)
    viewModelOf(::PermissionViewModel)
    viewModelOf(::ProfilePickerViewModel)
    viewModelOf(::ServerAddressesViewModel)
    viewModelOf(::ServersViewModel)
    viewModelOf(::SettingsServerNetworkViewModel)
    viewModelOf(::SettingsServersViewModel)
    viewModelOf(::SettingsUsersViewModel)
    viewModelOf(::UsersViewModel)
}

package dev.jdtech.jellyfin.setup.di

import dev.jdtech.jellyfin.setup.presentation.addresses.ServerAddressesViewModel
import dev.jdtech.jellyfin.setup.presentation.addresses.SettingsServerNetworkViewModel
import dev.jdtech.jellyfin.setup.presentation.addserver.AddServerViewModel
import dev.jdtech.jellyfin.setup.presentation.login.LoginViewModel
import dev.jdtech.jellyfin.setup.presentation.servers.ServersViewModel
import dev.jdtech.jellyfin.setup.presentation.servers.SettingsServersViewModel
import dev.jdtech.jellyfin.setup.presentation.users.ProfilePickerViewModel
import dev.jdtech.jellyfin.setup.presentation.users.SettingsUsersViewModel
import dev.jdtech.jellyfin.setup.presentation.users.UsersViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Shared KMP Koin definitions for setup ViewModels used on Android and Desktop. */
val commonSetupModule = module {
    viewModelOf(::AddServerViewModel)
    viewModelOf(::LoginViewModel)
    viewModelOf(::ProfilePickerViewModel)
    viewModelOf(::ServerAddressesViewModel)
    viewModelOf(::ServersViewModel)
    viewModelOf(::SettingsServerNetworkViewModel)
    viewModelOf(::SettingsServersViewModel)
    viewModelOf(::SettingsUsersViewModel)
    viewModelOf(::UsersViewModel)
}

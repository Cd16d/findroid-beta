package dev.jdtech.jellyfin.settings.di

import dev.jdtech.jellyfin.settings.presentation.settings.SettingsFileEditViewModel
import dev.jdtech.jellyfin.settings.presentation.settings.SettingsViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val settingsModule = module {
    viewModelOf(::SettingsViewModel)
    viewModelOf(::SettingsFileEditViewModel)
}

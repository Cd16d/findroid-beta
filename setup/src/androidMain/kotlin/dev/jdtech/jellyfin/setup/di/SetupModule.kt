package dev.jdtech.jellyfin.setup.di

import dev.jdtech.jellyfin.models.UiTextKey
import dev.jdtech.jellyfin.models.UiTextKeyAndroidRegistry
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.settings.domain.models.PermissionDefinitions
import dev.jdtech.jellyfin.settings.presentation.enums.DeviceType
import dev.jdtech.jellyfin.setup.R as SetupR
import dev.jdtech.jellyfin.setup.presentation.permission.PermissionRequest
import dev.jdtech.jellyfin.setup.presentation.permission.PermissionViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val setupModule = module {
    UiTextKeyAndroidRegistry.register { resources, key, args ->
        val resId =
            when (key) {
                UiTextKey.ADD_SERVER_ERROR_EMPTY_ADDRESS -> SetupR.string.add_server_error_empty_address
                UiTextKey.ADD_SERVER_ERROR_NO_ID -> SetupR.string.add_server_error_no_id
                UiTextKey.ADD_SERVER_ERROR_NOT_FOUND -> SetupR.string.add_server_error_not_found
                UiTextKey.ADD_SERVER_ERROR_NOT_JELLYFIN -> SetupR.string.add_server_error_not_jellyfin
                UiTextKey.ADD_SERVER_ERROR_OUTDATED -> SetupR.string.add_server_error_outdated
                UiTextKey.ADD_SERVER_ERROR_SLOW -> SetupR.string.add_server_error_slow
                UiTextKey.ADD_SERVER_ERROR_VERSION -> SetupR.string.add_server_error_version
                UiTextKey.CANNOT_DELETE_LAST_ADDRESS -> SetupR.string.cannot_delete_last_address
                UiTextKey.LOGIN_ERROR_WRONG_USERNAME_PASSWORD ->
                    SetupR.string.login_error_wrong_username_password
                else -> null
            }
        resId?.let { resources.getString(it, *args) }
    }

    includes(jvmSetupModule)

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

    viewModelOf(::PermissionViewModel)
}

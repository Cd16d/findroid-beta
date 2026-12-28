package dev.jdtech.jellyfin.film.presentation.account

import kotlin.uuid.Uuid

sealed class AccountAction {
    data class OnQuickConnectSubmit(val code: String) : AccountAction()

    data object ClearQuickConnectStatus : AccountAction()

    data class SwitchUser(val userId: Uuid) : AccountAction()

    data object ToggleAccountList : AccountAction()
}

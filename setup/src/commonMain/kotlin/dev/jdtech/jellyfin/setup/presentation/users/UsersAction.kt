package dev.jdtech.jellyfin.setup.presentation.users

import kotlin.uuid.Uuid

sealed interface UsersAction {
    data class OnUserClick(val userId: Uuid) : UsersAction

    data class OnPublicUserClick(val username: String) : UsersAction

    data class OnDeleteUser(val userId: Uuid) : UsersAction

    data object OnChangeServerClick : UsersAction

    data object OnAddClick : UsersAction

    data object OnBackClick : UsersAction
}

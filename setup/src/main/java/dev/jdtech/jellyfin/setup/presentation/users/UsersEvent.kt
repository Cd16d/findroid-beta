package dev.jdtech.jellyfin.setup.presentation.users

import dev.jdtech.jellyfin.models.User

sealed interface UsersEvent {
    data object NavigateToHome : UsersEvent

    data class RequireUnlock(val user: User) : UsersEvent
}

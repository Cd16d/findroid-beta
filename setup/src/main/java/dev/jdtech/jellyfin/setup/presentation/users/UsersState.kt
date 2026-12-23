package dev.jdtech.jellyfin.setup.presentation.users

import dev.jdtech.jellyfin.models.User
import kotlin.uuid.Uuid

data class UsersState(
    val users: List<User> = emptyList(),
    val publicUsers: List<User> = emptyList(),
    val serverName: String? = null,
    val baseUrl: String = "",
    val currentUserId: Uuid? = null,
    val hasMultipleServers: Boolean = false,
    val avatarModels: Map<Uuid, Any?> = emptyMap(),
)

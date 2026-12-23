package dev.jdtech.jellyfin.core.presentation.dummy

import dev.jdtech.jellyfin.models.User
import kotlin.uuid.Uuid

val dummyUser = User(id = Uuid.random(), name = "Username", serverId = "")

val dummyUsers = listOf(dummyUser)

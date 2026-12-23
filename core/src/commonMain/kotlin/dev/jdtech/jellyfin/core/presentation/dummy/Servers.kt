package dev.jdtech.jellyfin.core.presentation.dummy

import dev.jdtech.jellyfin.models.DiscoveredServer
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.ServerAddress
import kotlin.uuid.Uuid

val dummyDiscoveredServer =
    DiscoveredServer(id = "", name = "Demo server", address = "https://demo.jellyfin.org/stable")

val dummyServer =
    Server(
        id = "",
        name = "Demo server",
        currentServerAddressId = Uuid.parse("6f048d8b-aab4-4c97-9b05-8e7de4e6d604"),
        currentUserId = Uuid.random(),
    )

val dummyServerAddress =
    ServerAddress(
        id = Uuid.parse("6f048d8b-aab4-4c97-9b05-8e7de4e6d604"),
        address = "http://192.168.0.10:8096",
        serverId = "",
    )

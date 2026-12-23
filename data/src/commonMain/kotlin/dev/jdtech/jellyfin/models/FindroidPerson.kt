package dev.jdtech.jellyfin.models

import kotlin.uuid.Uuid

data class FindroidPerson(
    val id: Uuid,
    val name: String,
    val overview: String,
    val images: FindroidImages,
    val providerIds: Map<String, String> = emptyMap(),
)

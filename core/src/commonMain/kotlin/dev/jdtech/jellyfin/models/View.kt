package dev.jdtech.jellyfin.models

import kotlin.uuid.Uuid

data class View(
    val id: Uuid,
    val name: String,
    val items: List<FindroidItem>,
    val type: CollectionType,
)

package dev.jdtech.jellyfin.models

import kotlin.uuid.Uuid

data class FindroidItemPersonImage(val uri: String?, val blurHash: String?)

data class FindroidItemPerson(
    val id: Uuid,
    val name: String,
    val type: FindroidPersonKind,
    val role: String,
    val image: FindroidItemPersonImage,
)

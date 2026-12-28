package dev.jdtech.jellyfin.models

import kotlinx.serialization.Serializable

@Serializable
data class FindroidChapter(
    val startPosition: Long,
    val name: String? = null,
    val imageUri: String? = null,
)

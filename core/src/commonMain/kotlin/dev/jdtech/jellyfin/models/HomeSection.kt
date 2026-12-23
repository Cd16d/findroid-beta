package dev.jdtech.jellyfin.models

import kotlin.uuid.Uuid

data class HomeSection(val id: Uuid, val name: UiText, var items: List<FindroidItem>)

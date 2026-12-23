package dev.jdtech.jellyfin.models

import kotlin.uuid.Uuid

sealed class HomeItem {
    data object OfflineCard : HomeItem() {
        override val id: Uuid = Uuid.parse("dbfef8a9-7ff0-4c36-9e36-81dfd65fdd46")
    }

    data class Suggestions(override val id: Uuid, val items: List<FindroidItem>) : HomeItem()

    data class Section(val homeSection: HomeSection) : HomeItem() {
        override val id = homeSection.id
    }

    data class ViewItem(val view: View) : HomeItem() {
        override val id = view.id
    }

    abstract val id: Uuid
}

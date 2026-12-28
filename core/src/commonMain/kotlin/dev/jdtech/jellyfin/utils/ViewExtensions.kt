package dev.jdtech.jellyfin.utils

import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidUserView
import dev.jdtech.jellyfin.models.View
import kotlin.uuid.Uuid

fun FindroidUserView.toView(items: List<FindroidItem>): View =
    View(
        id = Uuid.parse(id),
        name = name,
        items = items,
        type = collectionType,
    )

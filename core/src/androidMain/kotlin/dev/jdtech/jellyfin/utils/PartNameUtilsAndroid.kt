package dev.jdtech.jellyfin.utils

import android.content.Context
import dev.jdtech.jellyfin.core.R

fun String.getTranslatablePartName(context: Context): String {
    val parsed = parsePartName() ?: return this
    return when (parsed.type) {
        "cd" -> context.getString(R.string.cd_name, parsed.number)
        "dvd" -> context.getString(R.string.dvd_name, parsed.number)
        "disc",
        "disk" -> context.getString(R.string.disc_name, parsed.number)
        "part",
        "pt" -> context.getString(R.string.part_name, parsed.number)
        else -> this
    }
}

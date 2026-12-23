package dev.jdtech.jellyfin.settings.utils

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Formats a byte count using decimal SI units (B, kB, MB, GB, TB) in pure Kotlin. */
fun formatDecimalFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "kB", "MB", "GB", "TB")
    val digitGroups = (log10(bytes.toDouble()) / log10(1000.0)).toInt().coerceIn(0, units.lastIndex)
    if (digitGroups == 0) return "$bytes B"
    val value = bytes / 1000.0.pow(digitGroups.toDouble())
    return if (value >= 100.0 || value % 1.0 == 0.0) {
        "${value.roundToInt()} ${units[digitGroups]}"
    } else {
        val tenths = (value * 10.0).roundToInt()
        val whole = tenths / 10
        val frac = tenths % 10
        "$whole.$frac ${units[digitGroups]}"
    }
}

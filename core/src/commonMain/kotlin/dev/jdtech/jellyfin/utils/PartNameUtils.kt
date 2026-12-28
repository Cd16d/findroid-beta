package dev.jdtech.jellyfin.utils

/** Parsed media split-part token (e.g. `CD 1`, `Part 2`, `Disc A`). */
data class ParsedPartName(val type: String, val number: String)

private val partNameRegex = Regex("(?i)(cd|dvd|part|pt|disc|disk)[ .\\-_]?([0-9]+|[a-d])\\b")

fun String.parsePartName(): ParsedPartName? {
    val matchResult = partNameRegex.find(this) ?: return null
    return ParsedPartName(
        type = matchResult.groupValues[1].lowercase(),
        number = matchResult.groupValues[2].uppercase(),
    )
}

fun String.isPartName(): Boolean = partNameRegex.containsMatchIn(this)

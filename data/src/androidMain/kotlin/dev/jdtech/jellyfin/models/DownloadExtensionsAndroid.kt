package dev.jdtech.jellyfin.models

import android.content.Context

fun formatSeasonRanges(
    seasonNumbers: List<Int>,
    context: Context?,
    seasonSingleRes: Int? = null,
    seasonPairRes: Int? = null,
    seasonMultipleRes: Int? = null,
): String {
    val sorted = seasonNumbers.filter { it > 0 }.distinct().sorted()
    if (sorted.isEmpty()) return ""
    if (
        context != null &&
            seasonSingleRes != null &&
            seasonPairRes != null &&
            seasonMultipleRes != null
    ) {
        if (sorted.size == 1) return context.getString(seasonSingleRes, sorted[0])
        if (sorted.size == 2 && sorted[1] == sorted[0] + 1) {
            return context.getString(seasonPairRes, sorted[0], sorted[1])
        }
    } else {
        return formatSeasonRanges(seasonNumbers)
    }
    val ranges = buildSeasonRangesString(sorted)
    return if (seasonMultipleRes != null) {
        context.getString(seasonMultipleRes, ranges)
    } else {
        "Seasons $ranges"
    }
}

fun formatSeasonsString(
    seasonNumbers: List<Int>,
    episodeCount: Int,
    context: Context?,
    seasonSingleRes: Int? = null,
    seasonPairRes: Int? = null,
    seasonMultipleRes: Int? = null,
    episodesPluralRes: Int? = null,
): String {
    val seasonsPart =
        formatSeasonRanges(
            seasonNumbers,
            context,
            seasonSingleRes,
            seasonPairRes,
            seasonMultipleRes,
        )
    val epString =
        if (context != null && episodesPluralRes != null) {
            context.resources.getQuantityString(episodesPluralRes, episodeCount, episodeCount)
        } else {
            if (episodeCount == 1) "1 episode" else "$episodeCount episodes"
        }
    return if (seasonsPart.isEmpty()) epString else "$seasonsPart • $epString"
}

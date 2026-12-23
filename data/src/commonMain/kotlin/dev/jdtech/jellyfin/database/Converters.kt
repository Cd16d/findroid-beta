package dev.jdtech.jellyfin.database

import androidx.room3.ColumnTypeConverter
import dev.jdtech.jellyfin.models.FindroidChapter
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json

/**
 * Room database type converters for custom data types. Stores [Uuid] as standard hyphenated TEXT
 * and [LocalDateTime] as UTC epoch seconds to remain 100% compatible with existing Android DB rows.
 */
class Converters {
    @ColumnTypeConverter
    fun fromStringToUUID(value: String?): Uuid? {
        return value?.let { Uuid.parse(it) }
    }

    @ColumnTypeConverter
    fun fromUUIDToString(value: Uuid?): String? {
        return value?.toString()
    }

    @ColumnTypeConverter
    fun fromDateTimeToLong(value: LocalDateTime?): Long? {
        return value?.toInstant(TimeZone.UTC)?.epochSeconds
    }

    @ColumnTypeConverter
    fun fromLongToDatetime(value: Long?): LocalDateTime? {
        return value?.let { Instant.fromEpochSeconds(it).toLocalDateTime(TimeZone.UTC) }
    }

    @ColumnTypeConverter
    fun fromFindroidChaptersToString(value: List<FindroidChapter>?): String? {
        return value?.let { Json.encodeToString(value) }
    }

    @ColumnTypeConverter
    fun fromStringToFindroidChapters(value: String?): List<FindroidChapter>? {
        return value?.let { Json.decodeFromString<List<FindroidChapter>>(value) }
    }

    @ColumnTypeConverter
    fun fromUUIDListToString(value: List<Uuid>?): String? {
        return value?.joinToString(",") { it.toString() }
    }

    @ColumnTypeConverter
    fun fromStringToUUIDList(value: String?): List<Uuid>? {
        return value?.split(",")?.filter { it.isNotEmpty() }?.map { Uuid.parse(it) }
    }
}

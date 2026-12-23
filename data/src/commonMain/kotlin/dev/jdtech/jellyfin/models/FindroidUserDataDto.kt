package dev.jdtech.jellyfin.models

import androidx.room3.Entity
import kotlin.uuid.Uuid

@Entity(tableName = "userdata", primaryKeys = ["userId", "itemId"])
data class FindroidUserDataDto(
    val userId: Uuid,
    val itemId: Uuid,
    val played: Boolean,
    val favorite: Boolean,
    val playbackPositionTicks: Long,
    val toBeSynced: Boolean = false,
)

fun FindroidItem.toFindroidUserDataDto(userId: Uuid): FindroidUserDataDto {
    return FindroidUserDataDto(
        userId = userId,
        itemId = id,
        played = played,
        favorite = favorite,
        playbackPositionTicks = playbackPositionTicks,
    )
}

package dev.jdtech.jellyfin.models

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import kotlin.uuid.Uuid

@Entity(
    tableName = "serverAddresses",
    foreignKeys =
        [
            ForeignKey(
                entity = Server::class,
                parentColumns = arrayOf("id"),
                childColumns = arrayOf("serverId"),
                onDelete = ForeignKey.CASCADE,
            ),
        ],
)
data class ServerAddress(
    @PrimaryKey val id: Uuid,
    @ColumnInfo(index = true) val serverId: String,
    val address: String,
    @ColumnInfo(defaultValue = "0") val isLocal: Boolean = false,
    @ColumnInfo(defaultValue = "0") val priority: Int = 0,
)

package dev.jdtech.jellyfin.models

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import kotlin.uuid.Uuid

@Entity(tableName = "servers")
data class Server(
    @PrimaryKey val id: String,
    val name: String,
    var currentServerAddressId: Uuid?,
    var currentUserId: Uuid?,
    @ColumnInfo(defaultValue = "1") val autoSwitchEnabled: Boolean = true,
)

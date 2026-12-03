package com.offlinechat.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Собеседник. Идентичность — стабильный UUID, сгенерированный при первом запуске. */
@Entity(tableName = "peers")
data class PeerEntity(
    @PrimaryKey val uuid: String,
    val nickname: String,
    val isOnline: Boolean = false,
)

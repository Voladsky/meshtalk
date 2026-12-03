package com.meshtalk.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Собеседник. Идентичность — стабильный UUID, сгенерированный при первом запуске.
 * [nickname] — имя из HELLO собеседника; [localNickname] — локальное переименование
 * на этом телефоне, оно перекрывает сетевое имя и не затирается при следующем HELLO.
 */
@Entity(tableName = "peers")
data class PeerEntity(
    @PrimaryKey val uuid: String,
    val nickname: String,
    val isOnline: Boolean = false,
    val localNickname: String? = null,
)

/** Имя для отображения: локальное переименование важнее того, что прислал собеседник. */
val PeerEntity.displayName: String
    get() = localNickname?.takeIf { it.isNotBlank() } ?: nickname

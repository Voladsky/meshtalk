package com.offlinechat.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.offlinechat.protocol.DeliveryStatus

/**
 * Сообщение чата. Уникальность — по паре (senderUuid, msgId): повторные копии
 * отбрасываются на уровне БД. [status]/[attempts] значимы только для исходящих.
 */
@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["chatUuid", "lamport"]),
        Index(value = ["senderUuid", "msgId"], unique = true),
    ],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val msgId: String,
    val chatUuid: String,
    val senderUuid: String,
    val seq: Int,
    val lamport: Int,
    val text: String,
    val isOutgoing: Boolean,
    val status: DeliveryStatus = DeliveryStatus.DELIVERED,
    val attempts: Int = 0,
    val isRead: Boolean = false,
)

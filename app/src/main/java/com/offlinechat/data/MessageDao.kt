package com.offlinechat.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    /** Возвращает -1, если пара (senderUuid, msgId) уже есть — дедупликация. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: MessageEntity): Long

    @Query("UPDATE messages SET status = :status, attempts = :attempts WHERE msgId = :msgId AND isOutgoing = 1")
    suspend fun updateStatus(msgId: String, status: String, attempts: Int)

    @Query("UPDATE messages SET isRead = 1 WHERE chatUuid = :chatUuid AND isOutgoing = 0")
    suspend fun markChatRead(chatUuid: String)

    /** Неявный ACK по водяному знаку HELLO: всё отправленное до seq включительно доставлено. */
    @Query(
        "UPDATE messages SET status = 'DELIVERED' WHERE chatUuid = :chatUuid AND isOutgoing = 1 " +
            "AND seq <= :seq AND status != 'DELIVERED'"
    )
    suspend fun markDeliveredUpTo(chatUuid: String, seq: Int)

    @Query("SELECT MAX(lamport) FROM messages")
    suspend fun globalMaxLamport(): Int?

    @Query("SELECT MAX(seq) FROM messages WHERE chatUuid = :chatUuid AND isOutgoing = 0")
    suspend fun maxIncomingSeq(chatUuid: String): Int?

    /** История чата в порядке отображения: (lamport, senderUuid). */
    @Query("SELECT * FROM messages WHERE chatUuid = :chatUuid ORDER BY lamport ASC, senderUuid ASC")
    fun observeChat(chatUuid: String): Flow<List<MessageEntity>>

    @Query("SELECT MAX(seq) FROM messages WHERE chatUuid = :chatUuid AND isOutgoing = 1")
    suspend fun maxOutgoingSeq(chatUuid: String): Int?

    @Query("SELECT MAX(lamport) FROM messages WHERE chatUuid = :chatUuid")
    suspend fun maxLamport(chatUuid: String): Int?

    @Query(
        "SELECT * FROM messages WHERE chatUuid = :chatUuid AND isOutgoing = 1 " +
            "AND status != 'DELIVERED' ORDER BY seq ASC"
    )
    suspend fun pendingOutgoing(chatUuid: String): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE chatUuid = :chatUuid AND isOutgoing = 0 AND isRead = 0")
    fun observeUnread(chatUuid: String): Flow<Int>

    @Query("SELECT * FROM messages WHERE senderUuid = :senderUuid AND msgId = :msgId LIMIT 1")
    suspend fun find(senderUuid: String, msgId: String): MessageEntity?
}

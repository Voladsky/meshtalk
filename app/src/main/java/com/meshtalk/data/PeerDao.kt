package com.meshtalk.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Строка списка собеседников: собеседник + последнее сообщение + непрочитанные (F3). */
data class PeerListItem(
    val uuid: String,
    val nickname: String,
    val isOnline: Boolean,
    val lastText: String?,
    val lastLamport: Int?,
    val unreadCount: Int,
)

@Dao
interface PeerDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(peer: PeerEntity)

    @Query("SELECT * FROM peers WHERE uuid = :uuid")
    suspend fun get(uuid: String): PeerEntity?

    @Query("SELECT * FROM peers WHERE uuid = :uuid")
    fun observe(uuid: String): Flow<PeerEntity?>

    @Query("UPDATE peers SET isOnline = :online WHERE uuid = :uuid")
    suspend fun setOnline(uuid: String, online: Boolean)

    /** Локальное переименование собеседника; null — вернуться к имени из HELLO. */
    @Query("UPDATE peers SET localNickname = :name WHERE uuid = :uuid")
    suspend fun setLocalNickname(uuid: String, name: String?)

    @Query("SELECT COUNT(*) FROM peers")
    suspend fun count(): Int

    /**
     * Список собеседников с последним сообщением и счётчиком непрочитанных.
     * Имя — локальное переименование, если задано, иначе присланное в HELLO.
     */
    @Query(
        """
        SELECT p.uuid AS uuid,
               COALESCE(p.localNickname, p.nickname) AS nickname,
               p.isOnline AS isOnline,
               (SELECT m.text FROM messages m
                 WHERE m.chatUuid = p.uuid
                 ORDER BY m.lamport DESC, m.senderUuid DESC LIMIT 1) AS lastText,
               (SELECT m.lamport FROM messages m
                 WHERE m.chatUuid = p.uuid
                 ORDER BY m.lamport DESC, m.senderUuid DESC LIMIT 1) AS lastLamport,
               (SELECT COUNT(*) FROM messages m
                 WHERE m.chatUuid = p.uuid AND m.isOutgoing = 0 AND m.isRead = 0) AS unreadCount
        FROM peers p
        ORDER BY lastLamport IS NULL, lastLamport DESC, nickname ASC
        """
    )
    fun observePeerList(): Flow<List<PeerListItem>>
}

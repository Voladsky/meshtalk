package com.meshtalk.data

import com.meshtalk.protocol.DeliveryStatus
import com.meshtalk.protocol.LamportClock
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** Единая точка доступа к истории чатов и списку собеседников. */
class ChatRepository(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val clock: LamportClock,
) {

    fun peers(): Flow<List<PeerListItem>> = db.peerDao().observePeerList()

    fun messages(chatUuid: String): Flow<List<MessageEntity>> = db.messageDao().observeChat(chatUuid)

    fun peer(chatUuid: String): Flow<PeerEntity?> = db.peerDao().observe(chatUuid)

    fun unread(chatUuid: String): Flow<Int> = db.messageDao().observeUnread(chatUuid)

    suspend fun markChatRead(chatUuid: String) = db.messageDao().markChatRead(chatUuid)

    /**
     * HELLO: регистрация собеседника и его актуального ника.
     * Локальное переименование сохраняется — REPLACE не должен затирать его.
     */
    suspend fun upsertPeer(uuid: String, nickname: String, online: Boolean = true) {
        val localNickname = db.peerDao().get(uuid)?.localNickname
        db.peerDao().upsert(
            PeerEntity(uuid = uuid, nickname = nickname, isOnline = online, localNickname = localNickname)
        )
    }

    /** Локальное переименование собеседника (null — вернуть имя из HELLO). */
    suspend fun renamePeer(uuid: String, localName: String?) =
        db.peerDao().setLocalNickname(uuid, localName?.trim()?.takeIf { it.isNotEmpty() })

    suspend fun setPeerOnline(uuid: String, online: Boolean) = db.peerDao().setOnline(uuid, online)

    /**
     * Входящее сообщение. Дедупликация по (senderUuid, msgId): повтор отбрасывается,
     * возвращается false. Вызывающий в любом случае отвечает ACK (фаза 4).
     */
    suspend fun insertIncoming(
        chatUuid: String,
        msgId: String,
        senderUuid: String,
        seq: Int,
        lamport: Int,
        text: String,
    ): Boolean {
        val id = db.messageDao().insert(
            MessageEntity(
                msgId = msgId,
                chatUuid = chatUuid,
                senderUuid = senderUuid,
                seq = seq,
                lamport = lamport,
                text = text,
                isOutgoing = false,
                status = DeliveryStatus.DELIVERED,
                isRead = false,
            )
        )
        return id != -1L
    }

    /** Исходящее сообщение со статусом SENDING; метка — из общих часов Лэмпорта. */
    suspend fun insertOutgoing(
        chatUuid: String,
        text: String,
        msgId: UUID = UUID.randomUUID(),
    ): MessageEntity? {
        val identity = settings.ensureIdentity()
        val seq = (db.messageDao().maxOutgoingSeq(chatUuid) ?: 0) + 1
        // Часы не должны отставать от истории чата — иначе новая метка окажется меньше старых.
        clock.observeExternal(db.messageDao().maxLamport(chatUuid) ?: 0)
        val entity = MessageEntity(
            msgId = msgId.toString(),
            chatUuid = chatUuid,
            senderUuid = identity.uuid,
            seq = seq,
            lamport = clock.onSend(),
            text = text,
            isOutgoing = true,
            status = DeliveryStatus.SENDING,
            attempts = 0,
            isRead = true,
        )
        val id = db.messageDao().insert(entity)
        return if (id == -1L) null else entity.copy(id = id)
    }

    /** ACK: исходящее доставлено. */
    suspend fun markDelivered(msgId: String) =
        db.messageDao().updateStatus(msgId, DeliveryStatus.DELIVERED.name, 0)

    /** Неудачная попытка: счётчик растёт, после ResendPolicy.MAX_ATTEMPTS — FAILED. */
    suspend fun markAttemptFailed(msgId: String, attempts: Int, failed: Boolean) =
        db.messageDao().updateStatus(
            msgId,
            if (failed) DeliveryStatus.FAILED.name else DeliveryStatus.SENDING.name,
            attempts,
        )

    /** Неявное подтверждение по водяному знаку HELLO. */
    suspend fun markDeliveredUpTo(chatUuid: String, seq: Int) =
        db.messageDao().markDeliveredUpTo(chatUuid, seq)

    /** Что переотправить собеседнику сразу после HELLO (в порядке seq). */
    suspend fun pendingFor(chatUuid: String): List<MessageEntity> =
        db.messageDao().pendingOutgoing(chatUuid)

    /** Водяной знак полученного от собеседника — для HELLO. */
    suspend fun lastReceivedSeq(peerUuid: String): Int =
        db.messageDao().maxIncomingSeq(peerUuid) ?: 0

    /** Максимальная метка Лэмпорта в истории — для восстановления часов. */
    suspend fun globalMaxLamport(): Int = db.messageDao().globalMaxLamport() ?: 0
}

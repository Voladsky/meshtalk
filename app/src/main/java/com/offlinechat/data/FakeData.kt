package com.offlinechat.data

import com.offlinechat.protocol.DeliveryStatus
import java.util.UUID

/**
 * Демонстрационные данные для этапа 3 (UI без транспорта).
 * На этапе 4 выключены: собеседники появляются из Nearby.
 */
object FakeData {

    const val ENABLED = false

    private const val ANYA = "11111111-1111-4111-8111-111111111111"
    private const val BORIS = "22222222-2222-4222-8222-222222222222"
    private const val KATYA = "33333333-3333-4333-8333-333333333333"

    suspend fun seedIfEmpty(db: AppDatabase, ownUuid: String) {
        if (db.peerDao().count() > 0) return
        val peerDao = db.peerDao()
        val messageDao = db.messageDao()

        peerDao.upsert(PeerEntity(ANYA, "Аня", isOnline = true))
        peerDao.upsert(PeerEntity(BORIS, "Борис", isOnline = false))
        peerDao.upsert(PeerEntity(KATYA, "Катя", isOnline = false))

        // Чат с Аней: два непрочитанных входящих, на них ждём ответа.
        messageDao.insert(incoming(ANYA, 1, 1, "Привет! Ты уже вышел из дома?"))
        messageDao.insert(outgoing(ownUuid, ANYA, 2, 2, "Да, иду", DeliveryStatus.DELIVERED))
        messageDao.insert(incoming(ANYA, 3, 3, "Ок, жду тебя у входа"))

        // Чат с Борисом: исходящее ещё в пути.
        messageDao.insert(incoming(BORIS, 4, 1, "Сможешь скинуть конспект по физике?", isRead = true))
        messageDao.insert(outgoing(ownUuid, BORIS, 5, 2, "Скину через пару минут", DeliveryStatus.SENDING))

        // Чат с Катей: одно непрочитанное, одно исходящее с ошибкой.
        messageDao.insert(incoming(KATYA, 6, 1, "Привет! Есть минутка?", isRead = true))
        messageDao.insert(outgoing(ownUuid, KATYA, 7, 2, "Освобожусь через 10 минут", DeliveryStatus.FAILED))
        messageDao.insert(incoming(KATYA, 8, 3, "Срочно нужно обсудить лабу"))
    }

    private fun incoming(peer: String, lamport: Int, seq: Int, text: String, isRead: Boolean = false) =
        MessageEntity(
            msgId = UUID.randomUUID().toString(),
            chatUuid = peer,
            senderUuid = peer,
            seq = seq,
            lamport = lamport,
            text = text,
            isOutgoing = false,
            status = DeliveryStatus.DELIVERED,
            isRead = isRead,
        )

    private fun outgoing(
        ownUuid: String,
        peer: String,
        lamport: Int,
        seq: Int,
        text: String,
        status: DeliveryStatus,
    ) = MessageEntity(
        msgId = UUID.randomUUID().toString(),
        chatUuid = peer,
        senderUuid = ownUuid,
        seq = seq,
        lamport = lamport,
        text = text,
        isOutgoing = true,
        status = status,
        isRead = true,
    )
}

package com.offlinechat.protocol

import java.util.UUID

/**
 * Дедупликация входящих сообщений (T3): уникальный ключ — пара (senderUuid, msgId).
 * Повторные копии (повторная отправка после переподключения) отбрасываются,
 * но ACK на них всё равно уходит — см. планировщик в фазе 4.
 */
class MessageDeduplicator {

    private val seen = HashSet<Pair<UUID, UUID>>()

    /** True, если сообщение с этой парой уже приходило. */
    fun isDuplicate(senderUuid: UUID, msgId: UUID): Boolean = (senderUuid to msgId) in seen

    /** Запоминает пару; возвращает true, если она встретилась впервые. */
    fun register(senderUuid: UUID, msgId: UUID): Boolean = seen.add(senderUuid to msgId)
}

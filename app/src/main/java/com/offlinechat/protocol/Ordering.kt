package com.offlinechat.protocol

import java.util.UUID

/**
 * Правило упорядочивания сообщений для отображения (T3):
 * сортировка по (lamport, senderUuid). Совпадение меток разрешается UUID отправителя,
 * поэтому порядок детерминирован на обоих устройствах.
 */
object Ordering {

    fun compare(lamportA: Int, senderA: UUID, lamportB: Int, senderB: UUID): Int {
        val byLamport = lamportA.compareTo(lamportB)
        if (byLamport != 0) return byLamport
        return senderA.compareTo(senderB)
    }
}

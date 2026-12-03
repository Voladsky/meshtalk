package com.offlinechat.protocol

import java.util.UUID

/** Статус исходящего сообщения (F2). */
enum class DeliveryStatus { SENDING, DELIVERED, FAILED }

/** Исходящее сообщение вместе со счётчиком попыток доставки. */
data class OutgoingRecord(
    val msgId: UUID,
    val seq: Int,
    val status: DeliveryStatus,
    val attempts: Int,
)

/**
 * Логика повторной отправки (T2), чистый Kotlin.
 *
 * - Сообщение становится DELIVERED только по ACK (или неявно — по водяному знаку
 *   [HelloFrame.lastReceivedSeq] из HELLO переподключившегося собеседника).
 * - Каждая отправка — попытка; после [MAX_ATTEMPTS] попыток без ACK статус — FAILED.
 * - После переподключения (после HELLO) повторно отправляются все сообщения
 *   со статусом SENDING или FAILED, не покрытые водяным знаком, в порядке возрастания seq.
 */
object ResendPolicy {

    const val MAX_ATTEMPTS: Int = 3

    /** Регистрирует неудачную попытку; с [MAX_ATTEMPTS]-й сообщение переходит в FAILED. */
    fun afterFailedAttempt(record: OutgoingRecord): OutgoingRecord =
        record.copy(
            attempts = record.attempts + 1,
            status = if (record.attempts + 1 >= MAX_ATTEMPTS) DeliveryStatus.FAILED else record.status,
        )

    /** Неявное подтверждение по водяному знаку HELLO: seq ≤ lastReceivedSeq → DELIVERED. */
    fun applyImplicitAck(messages: List<OutgoingRecord>, lastReceivedSeq: Int): List<OutgoingRecord> =
        messages.map {
            if (it.seq <= lastReceivedSeq && it.status != DeliveryStatus.DELIVERED) {
                it.copy(status = DeliveryStatus.DELIVERED)
            } else {
                it
            }
        }

    /**
     * Очередь повторной отправки после переподключения: SENDING/FAILED,
     * не подтверждённые (seq > lastReceivedSeq), в исходном порядке.
     */
    fun toResend(messages: List<OutgoingRecord>, lastReceivedSeq: Int): List<OutgoingRecord> =
        messages.filter {
            (it.status == DeliveryStatus.SENDING || it.status == DeliveryStatus.FAILED) &&
                it.seq > lastReceivedSeq
        }
}

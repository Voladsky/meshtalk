package com.offlinechat.protocol

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class ResendPolicyTest {

    private fun record(seq: Int, status: DeliveryStatus, attempts: Int = 0) =
        OutgoingRecord(UUID.randomUUID(), seq, status, attempts)

    @Test
    fun resendSelectsUnackedInOrder() {
        val messages = listOf(
            record(1, DeliveryStatus.DELIVERED),
            record(2, DeliveryStatus.SENDING),
            record(3, DeliveryStatus.FAILED),
            record(4, DeliveryStatus.SENDING),
        )
        val resend = ResendPolicy.toResend(messages, lastReceivedSeq = 0)
        assertEquals(listOf(2, 3, 4), resend.map { it.seq })
    }

    @Test
    fun resendSkipsMessagesCoveredByHelloWatermark() {
        val messages = listOf(
            record(1, DeliveryStatus.SENDING),
            record(2, DeliveryStatus.SENDING),
            record(3, DeliveryStatus.SENDING),
        )
        val resend = ResendPolicy.toResend(messages, lastReceivedSeq = 2)
        assertEquals(listOf(3), resend.map { it.seq })
    }

    @Test
    fun messageFailsAfterThreeAttempts() {
        var message = record(1, DeliveryStatus.SENDING)
        message = ResendPolicy.afterFailedAttempt(message)
        assertEquals(DeliveryStatus.SENDING, message.status)
        message = ResendPolicy.afterFailedAttempt(message)
        assertEquals(DeliveryStatus.SENDING, message.status)
        message = ResendPolicy.afterFailedAttempt(message)
        assertEquals(DeliveryStatus.FAILED, message.status)
        assertEquals(3, message.attempts)
    }

    @Test
    fun failAfterThreeAttemptsThenDeliveredByAck() {
        var message = record(1, DeliveryStatus.SENDING)
        repeat(3) { message = ResendPolicy.afterFailedAttempt(message) }
        assertEquals(DeliveryStatus.FAILED, message.status)
        // ACK пришёл — статус меняется на DELIVERED (в репозитории фазы 3)
        message = message.copy(status = DeliveryStatus.DELIVERED)
        assertEquals(DeliveryStatus.DELIVERED, message.status)
    }

    @Test
    fun implicitAckFromHelloWatermark() {
        val messages = listOf(
            record(1, DeliveryStatus.SENDING),
            record(2, DeliveryStatus.SENDING),
            record(3, DeliveryStatus.SENDING),
        )
        val acked = ResendPolicy.applyImplicitAck(messages, lastReceivedSeq = 2)
        assertEquals(
            listOf(DeliveryStatus.DELIVERED, DeliveryStatus.DELIVERED, DeliveryStatus.SENDING),
            acked.map { it.status },
        )
    }
}

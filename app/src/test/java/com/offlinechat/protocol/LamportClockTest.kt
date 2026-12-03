package com.offlinechat.protocol

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class LamportClockTest {

    @Test
    fun send_incrementsFromZero() {
        val clock = LamportClock()
        assertEquals(1, clock.onSend())
        assertEquals(2, clock.onSend())
        assertEquals(3, clock.onSend())
    }

    @Test
    fun receive_usesMaxPlusOne() {
        val clock = LamportClock()
        clock.onSend()
        clock.onSend() // локальный счётчик = 2
        assertEquals(3, clock.onReceive(1)) // max(2, 1) + 1
        assertEquals(11, clock.onReceive(10)) // max(3, 10) + 1
        assertEquals(12, clock.onReceive(2)) // max(11, 2) + 1
    }

    @Test
    fun receive_onFreshClockStartsFromReceived() {
        assertEquals(8, LamportClock().onReceive(7))
    }

    @Test
    fun ordering_withSkewedWallClocks() {
        // Настенные часы телефонов могут расходиться на 10 минут, но Лэмпорт
        // строится только на метках сообщений. Сценарий:
        // A отправляет m1 -> 1; B получает m1 и шлёт m2 -> 3; A получает m2 и шлёт m3 -> 5.
        val a = UUID.fromString("00000000-0000-0000-0000-000000000001")
        val b = UUID.fromString("00000000-0000-0000-0000-000000000002")
        val clockA = LamportClock()
        val clockB = LamportClock()

        val m1 = MsgFrame(UUID.randomUUID(), a, 1, clockA.onSend(), "m1")
        clockB.onReceive(m1.lamport)
        val m2 = MsgFrame(UUID.randomUUID(), b, 1, clockB.onSend(), "m2")
        clockA.onReceive(m2.lamport)
        val m3 = MsgFrame(UUID.randomUUID(), a, 2, clockA.onSend(), "m3")

        assertEquals(1, m1.lamport)
        assertEquals(3, m2.lamport)
        assertEquals(5, m3.lamport)

        val sorted = listOf(m3, m1, m2).sortedWith(Comparator { x, y ->
            Ordering.compare(x.lamport, x.senderUuid, y.lamport, y.senderUuid)
        })
        assertEquals(listOf(m1, m2, m3), sorted)
    }
}

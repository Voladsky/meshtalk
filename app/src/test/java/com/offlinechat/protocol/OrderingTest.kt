package com.offlinechat.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class OrderingTest {

    private val a = UUID.fromString("00000000-0000-0000-0000-0000000000aa")
    private val b = UUID.fromString("00000000-0000-0000-0000-0000000000bb")

    @Test
    fun lamportIsPrimaryKey() {
        assertTrue(Ordering.compare(1, a, 2, b) < 0)
        assertTrue(Ordering.compare(2, a, 1, b) > 0)
    }

    @Test
    fun senderUuidBreaksTies() {
        assertTrue(Ordering.compare(5, a, 5, b) < 0)
        assertTrue(Ordering.compare(5, b, 5, a) > 0)
        assertEquals(0, Ordering.compare(5, a, 5, a))
    }

    @Test
    fun orderIsTransitiveAndDeterministic() {
        val msgs = (0 until 50).map { Triple(it % 7, if (it % 2 == 0) a else b, it) }
        val sorted = msgs.sortedWith(Comparator { x, y ->
            Ordering.compare(x.first, x.second, y.first, y.second)
        })
        assertEquals(msgs.size, sorted.size)
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val cur = sorted[i]
            assertTrue(Ordering.compare(prev.first, prev.second, cur.first, cur.second) <= 0)
        }
    }
}

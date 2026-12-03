package com.offlinechat.protocol

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class MessageDeduplicatorTest {

    @Test
    fun firstSeenIsNew() {
        val dedup = MessageDeduplicator()
        assertTrue(dedup.register(UUID.randomUUID(), UUID.randomUUID()))
    }

    @Test
    fun duplicateIsDropped() {
        val dedup = MessageDeduplicator()
        val sender = UUID.randomUUID()
        val msgId = UUID.randomUUID()
        assertTrue(dedup.register(sender, msgId))
        assertFalse(dedup.register(sender, msgId))
        assertFalse(dedup.register(sender, msgId))
        assertTrue(dedup.isDuplicate(sender, msgId))
    }

    @Test
    fun sameMsgIdFromDifferentSendersIsNotDuplicate() {
        val dedup = MessageDeduplicator()
        val msgId = UUID.randomUUID()
        assertTrue(dedup.register(UUID.randomUUID(), msgId))
        assertTrue(dedup.register(UUID.randomUUID(), msgId))
    }

    @Test
    fun manyDuplicatesAllDropped() {
        val dedup = MessageDeduplicator()
        val sender = UUID.randomUUID()
        val msgId = UUID.randomUUID()
        assertTrue(dedup.register(sender, msgId))
        repeat(100) { assertFalse(dedup.register(sender, msgId)) }
    }
}

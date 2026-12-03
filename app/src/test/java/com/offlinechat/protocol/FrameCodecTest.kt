package com.offlinechat.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import java.util.UUID

class FrameCodecTest {

    private val a = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000000")
    private val b = UUID.fromString("bbbbbbbb-0000-0000-0000-000000000000")

    @Test
    fun roundTrip_hello() {
        val frame = HelloFrame(a, "Петя", 41)
        assertEquals(frame, FrameCodec.decode(FrameCodec.encode(frame)))
    }

    @Test
    fun roundTrip_msg() {
        val frame = MsgFrame(a, b, 7, 42, "Привет, мир! 🎉")
        assertEquals(frame, FrameCodec.decode(FrameCodec.encode(frame)))
    }

    @Test
    fun roundTrip_msg_emptyText() {
        val frame = MsgFrame(a, b, 8, 43, "")
        assertEquals(frame, FrameCodec.decode(FrameCodec.encode(frame)))
    }

    @Test
    fun roundTrip_ack() {
        val frame = AckFrame(a)
        assertEquals(frame, FrameCodec.decode(FrameCodec.encode(frame)))
    }

    @Test
    fun roundTrip_ping() {
        assertEquals(PingFrame, FrameCodec.decode(FrameCodec.encode(PingFrame)))
    }

    @Test
    fun rejects_garbageMagic() {
        val bad = byteArrayOf(0x00, 0x00, 0x01, 0x01, 0, 0, 0, 0)
        assertThrows(FrameDecodeException::class.java) { FrameCodec.decode(bad) }
    }

    @Test
    fun rejects_truncatedHeader() {
        val full = FrameCodec.encode(MsgFrame(a, b, 1, 1, "x"))
        val cut = full.copyOfRange(0, 5)
        assertThrows(FrameDecodeException::class.java) { FrameCodec.decode(cut) }
    }

    @Test
    fun rejects_truncatedBody() {
        val full = FrameCodec.encode(MsgFrame(a, b, 1, 1, "Привет"))
        val cut = full.copyOfRange(0, full.size - 3)
        assertThrows(FrameDecodeException::class.java) { FrameCodec.decode(cut) }
    }

    @Test
    fun rejects_badVersion() {
        val bad = FrameCodec.encode(PingFrame)
        bad[2] = 0x7F
        assertThrows(FrameDecodeException::class.java) { FrameCodec.decode(bad) }
    }

    @Test
    fun rejects_badType() {
        val bad = FrameCodec.encode(PingFrame)
        bad[3] = 0x7F
        assertThrows(FrameDecodeException::class.java) { FrameCodec.decode(bad) }
    }

    @Test
    fun rejects_oversizeLength() {
        // magic, version, MSG, длина 0x7FFFFFFF
        val hdr = byteArrayOf(0x4F, 0x43, 0x01, 0x02, 0x7F, -1, -1, -1)
        assertThrows(FrameDecodeException::class.java) { FrameCodec.decode(hdr) }
    }

    @Test
    fun decode_neverCrashesOnRandomBytes() {
        val rng = Random(42)
        repeat(200) {
            val bytes = ByteArray(rng.nextInt(300))
            rng.nextBytes(bytes)
            try {
                FrameCodec.decode(bytes)
            } catch (expected: FrameDecodeException) {
                // ожидаемый отказ на мусоре
            }
        }
    }

    @Test
    fun decoder_twoFramesInOneFeed() {
        val f1 = MsgFrame(a, b, 1, 1, "один")
        val f2 = AckFrame(b)
        val frames = FrameDecoder().feed(FrameCodec.encode(f1) + FrameCodec.encode(f2))
        assertEquals(listOf<Frame>(f1, f2), frames)
    }

    @Test
    fun decoder_frameSplitAcrossFeeds() {
        val frame = HelloFrame(a, "Маша", 3)
        val bytes = FrameCodec.encode(frame)
        val decoder = FrameDecoder()
        val mid = bytes.size / 2
        assertTrue(decoder.feed(bytes.copyOfRange(0, mid)).isEmpty())
        assertEquals(listOf<Frame>(frame), decoder.feed(bytes.copyOfRange(mid, bytes.size)))
    }

    @Test
    fun decoder_partialTailKeptUntilComplete() {
        val frame = MsgFrame(a, b, 2, 2, "хвост")
        val bytes = FrameCodec.encode(frame)
        val decoder = FrameDecoder()
        assertTrue(decoder.feed(bytes.copyOfRange(0, bytes.size - 1)).isEmpty())
        assertEquals(listOf<Frame>(frame), decoder.feed(bytes.copyOfRange(bytes.size - 1, bytes.size)))
    }

    @Test
    fun decoder_garbageThrowsAndStaysUsable() {
        val decoder = FrameDecoder()
        assertThrows(FrameDecodeException::class.java) { decoder.feed(ByteArray(8) { 0x12 }) }
        assertEquals(listOf<Frame>(PingFrame), decoder.feed(FrameCodec.encode(PingFrame)))
    }
}

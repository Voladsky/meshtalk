package com.offlinechat.protocol

import java.io.ByteArrayOutputStream
import java.util.UUID

/** Ошибка декодирования: неверная магия, версия, тип, длина или тело кадра. */
class FrameDecodeException(message: String) : Exception(message)

/**
 * Кодек кадров прикладного протокола (T2), чистый Kotlin без Android-зависимостей.
 *
 * Формат кадра: `[magic 2B "OC"][version 1B = 0x01][type 1B][длина тела 4B big-endian][тело]`.
 * Тела HELLO/MSG/ACK/PING описаны в PROTOCOL.md. Декодер отвергает кадр с плохой
 * магией, версией, типом или длиной (бросает [FrameDecodeException]) и никогда не падает:
 * вызывающая сторона ловит исключение и отбрасывает повреждённый буфер.
 */
object FrameCodec {

    const val VERSION: Byte = 0x01
    const val MAX_BODY_LENGTH: Int = 1 shl 20 // 1 MiB

    /** Кодирует кадр в байты. */
    fun encode(frame: Frame): ByteArray {
        val body = when (frame) {
            is HelloFrame -> encodeHello(frame)
            is MsgFrame -> encodeMsg(frame)
            is AckFrame -> encodeAck(frame)
            is PingFrame -> ByteArray(0)
        }
        val out = ByteArray(HEADER_SIZE + body.size)
        out[0] = MAGIC_HI
        out[1] = MAGIC_LO
        out[2] = VERSION
        out[3] = frame.type.byte
        writeIntBE(out, 4, body.size)
        body.copyInto(out, HEADER_SIZE)
        return out
    }

    /** Декодирует ровно один кадр из буфера (весь буфер = один кадр). */
    fun decode(data: ByteArray): Frame {
        if (data.size < HEADER_SIZE) {
            throw FrameDecodeException("Corrupted frame: ${data.size} bytes, header is $HEADER_SIZE")
        }
        checkHeader(data)
        val bodyLen = readIntBE(data, 4)
        if (bodyLen < 0 || bodyLen > MAX_BODY_LENGTH) {
            throw FrameDecodeException("Corrupted frame: bad body length $bodyLen")
        }
        if (data.size < HEADER_SIZE + bodyLen) {
            throw FrameDecodeException("Corrupted frame: body truncated (${data.size - HEADER_SIZE}/$bodyLen bytes)")
        }
        val type = FrameType.fromByte(data[3])!!
        return decodeBody(type, data.copyOfRange(HEADER_SIZE, HEADER_SIZE + bodyLen))
    }

    private fun checkHeader(data: ByteArray) {
        if (data[0] != MAGIC_HI || data[1] != MAGIC_LO) {
            throw FrameDecodeException("Corrupted frame: bad magic")
        }
        if (data[2] != VERSION) {
            throw FrameDecodeException("Corrupted frame: bad version ${data[2].toInt() and 0xFF}")
        }
        if (FrameType.fromByte(data[3]) == null) {
            throw FrameDecodeException("Corrupted frame: bad type ${data[3].toInt() and 0xFF}")
        }
    }

    private fun decodeBody(type: FrameType, body: ByteArray): Frame = when (type) {
        FrameType.HELLO -> decodeHello(body)
        FrameType.MSG -> decodeMsg(body)
        FrameType.ACK -> decodeAck(body)
        FrameType.PING -> {
            if (body.isEmpty()) PingFrame else throw FrameDecodeException("Corrupted frame: PING body must be empty")
        }
    }

    private fun decodeHello(body: ByteArray): HelloFrame {
        val r = Reader(body)
        val uuid = r.uuid()
        val nickname = r.string()
        val lastReceivedSeq = r.int32()
        r.requireEnd()
        return HelloFrame(uuid, nickname, lastReceivedSeq)
    }

    private fun decodeMsg(body: ByteArray): MsgFrame {
        val r = Reader(body)
        val msgId = r.uuid()
        val senderUuid = r.uuid()
        val seq = r.int32()
        val lamport = r.int32()
        val text = r.string()
        r.requireEnd()
        return MsgFrame(msgId, senderUuid, seq, lamport, text)
    }

    private fun decodeAck(body: ByteArray): AckFrame {
        val r = Reader(body)
        val msgId = r.uuid()
        r.requireEnd()
        return AckFrame(msgId)
    }

    private fun encodeHello(frame: HelloFrame): ByteArray {
        val nick = frame.nickname.toByteArray(Charsets.UTF_8)
        require(nick.size <= 0xFFFF) { "nickname too long" }
        val out = ByteArray(16 + 2 + nick.size + 4)
        writeUuid(out, 0, frame.uuid)
        writeShortBE(out, 16, nick.size)
        nick.copyInto(out, 18)
        writeIntBE(out, 18 + nick.size, frame.lastReceivedSeq)
        return out
    }

    private fun encodeMsg(frame: MsgFrame): ByteArray {
        val text = frame.text.toByteArray(Charsets.UTF_8)
        require(text.size <= 0xFFFF) { "text too long" }
        val out = ByteArray(16 + 16 + 4 + 4 + 2 + text.size)
        writeUuid(out, 0, frame.msgId)
        writeUuid(out, 16, frame.senderUuid)
        writeIntBE(out, 32, frame.seq)
        writeIntBE(out, 36, frame.lamport)
        writeShortBE(out, 40, text.size)
        text.copyInto(out, 42)
        return out
    }

    private fun encodeAck(frame: AckFrame): ByteArray {
        val out = ByteArray(16)
        writeUuid(out, 0, frame.msgId)
        return out
    }

    /** Последовательный читатель тела кадра с проверкой границ. */
    private class Reader(private val data: ByteArray) {
        private var pos = 0

        fun uuid(): UUID {
            require(16)
            val msb = readLongBE(data, pos)
            val lsb = readLongBE(data, pos + 8)
            pos += 16
            return UUID(msb, lsb)
        }

        fun int32(): Int {
            require(4)
            val v = readIntBE(data, pos)
            pos += 4
            return v
        }

        fun string(): String {
            require(2)
            val len = ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
            pos += 2
            require(len)
            val s = String(data, pos, len, Charsets.UTF_8)
            pos += len
            return s
        }

        fun requireEnd() {
            if (pos != data.size) {
                throw FrameDecodeException("Corrupted frame: ${data.size - pos} trailing bytes in body")
            }
        }

        private fun require(n: Int) {
            if (pos + n > data.size) {
                throw FrameDecodeException("Corrupted frame: body too short (need $n bytes at $pos)")
            }
        }
    }
}

/**
 * Инкрементальный декодер потока: один буфер может содержать несколько кадров
 * или неполный хвост. При повреждении (плохая магия или длина) буфер сбрасывается
 * и бросается [FrameDecodeException]; сам декодер после этого можно продолжать использовать.
 */
class FrameDecoder(private val maxBodyLength: Int = FrameCodec.MAX_BODY_LENGTH) {

    private val buffer = ByteArrayOutputStream()

    /** Подаёт очередной кусок байтов и возвращает все завершённые кадры. */
    fun feed(chunk: ByteArray): List<Frame> {
        buffer.write(chunk)
        val data = buffer.toByteArray()
        val frames = ArrayList<Frame>()
        var offset = 0
        while (data.size - offset >= HEADER_SIZE) {
            if (data[offset] != MAGIC_HI || data[offset + 1] != MAGIC_LO) {
                reset()
                throw FrameDecodeException("Corrupted stream: bad magic in chunk")
            }
            val bodyLen = readIntBE(data, offset + 4)
            if (bodyLen < 0 || bodyLen > maxBodyLength) {
                reset()
                throw FrameDecodeException("Corrupted stream: bad body length $bodyLen")
            }
            if (data.size - offset - HEADER_SIZE < bodyLen) break // ждём остаток кадра
            frames.add(FrameCodec.decode(data.copyOfRange(offset, offset + HEADER_SIZE + bodyLen)))
            offset += HEADER_SIZE + bodyLen
        }
        if (offset > 0) {
            buffer.reset()
            buffer.write(data, offset, data.size - offset)
        }
        return frames
    }

    fun reset() {
        buffer.reset()
    }
}

private const val HEADER_SIZE: Int = 8
private const val MAGIC_HI: Byte = 0x4F // 'O'
private const val MAGIC_LO: Byte = 0x43 // 'C'

private fun writeUuid(out: ByteArray, offset: Int, uuid: UUID) {
    writeLongBE(out, offset, uuid.mostSignificantBits)
    writeLongBE(out, offset + 8, uuid.leastSignificantBits)
}

private fun writeShortBE(out: ByteArray, offset: Int, value: Int) {
    out[offset] = ((value ushr 8) and 0xFF).toByte()
    out[offset + 1] = (value and 0xFF).toByte()
}

private fun writeIntBE(out: ByteArray, offset: Int, value: Int) {
    out[offset] = (value ushr 24).toByte()
    out[offset + 1] = (value ushr 16).toByte()
    out[offset + 2] = (value ushr 8).toByte()
    out[offset + 3] = value.toByte()
}

private fun writeLongBE(out: ByteArray, offset: Int, value: Long) {
    for (i in 0 until 8) {
        out[offset + i] = (value ushr (56 - 8 * i)).toByte()
    }
}

private fun readIntBE(data: ByteArray, offset: Int): Int {
    if (offset < 0 || offset + 4 > data.size) {
        throw FrameDecodeException("Corrupted frame: out of bounds")
    }
    return ((data[offset].toInt() and 0xFF) shl 24) or
        ((data[offset + 1].toInt() and 0xFF) shl 16) or
        ((data[offset + 2].toInt() and 0xFF) shl 8) or
        (data[offset + 3].toInt() and 0xFF)
}

private fun readLongBE(data: ByteArray, offset: Int): Long {
    if (offset < 0 || offset + 8 > data.size) {
        throw FrameDecodeException("Corrupted frame: out of bounds")
    }
    var v = 0L
    for (i in 0 until 8) {
        v = (v shl 8) or (data[offset + i].toLong() and 0xFF)
    }
    return v
}

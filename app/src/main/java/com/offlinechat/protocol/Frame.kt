package com.offlinechat.protocol

import java.util.UUID

/** Типы кадров прикладного протокола. */
enum class FrameType(val byte: Byte) {
    HELLO(0x01),
    MSG(0x02),
    ACK(0x03),
    PING(0x04);

    companion object {
        fun fromByte(b: Byte): FrameType? = entries.firstOrNull { it.byte == b }
    }
}

/** Базовый тип всех кадров протокола. */
sealed interface Frame {
    val type: FrameType
}

/**
 * Кадр HELLO: представительство устройства при установке соединения.
 * [lastReceivedSeq] — последний номер [MsgFrame.seq], полученный от собеседника
 * (водяной знак, неявное подтверждение доставки).
 */
data class HelloFrame(
    val uuid: UUID,
    val nickname: String,
    val lastReceivedSeq: Int,
) : Frame {
    override val type: FrameType = FrameType.HELLO
}

/**
 * Кадр MSG: текстовое сообщение. [seq] — монотонный номер отправителя
 * (сверяется с [HelloFrame.lastReceivedSeq]), [lamport] — метка часов
 * Лэмпорта для упорядочивания.
 */
data class MsgFrame(
    val msgId: UUID,
    val senderUuid: UUID,
    val seq: Int,
    val lamport: Int,
    val text: String,
) : Frame {
    override val type: FrameType = FrameType.MSG
}

/** Кадр ACK: подтверждение получения [MsgFrame] по его [msgId]. */
data class AckFrame(val msgId: UUID) : Frame {
    override val type: FrameType = FrameType.ACK
}

/** Кадр PING: проверка живости соединения, тело пустое. */
data object PingFrame : Frame {
    override val type: FrameType = FrameType.PING
}

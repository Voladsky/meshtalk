package com.offlinechat.protocol

/**
 * Часы Лэмпорта (T3): логическое время для упорядочивания сообщений независимо
 * от расхождения wall-clock на разных телефонах.
 *
 * Правила:
 * - на отправку: `lamport = counter + 1`;
 * - на приём: `lamport = max(counter, received) + 1`.
 */
class LamportClock(private var counter: Int = 0) {

    /** Следующая метка для отправляемого сообщения. */
    fun onSend(): Int {
        counter += 1
        return counter
    }

    /** Метка для принятого сообщения с меткой [received] собеседника. */
    fun onReceive(received: Int): Int {
        counter = maxOf(counter, received) + 1
        return counter
    }

    /** Текущее значение счётчика. */
    fun current(): Int = counter

    /**
     * Восстанавливает счётчик из истории сообщений (максимальная метка в БД).
     * Не уменьшает значение — только поднимает до [maxLamport].
     */
    fun observeExternal(maxLamport: Int) {
        if (maxLamport > counter) counter = maxLamport
    }
}

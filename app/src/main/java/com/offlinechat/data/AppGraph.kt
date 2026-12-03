package com.offlinechat.data

import android.content.Context
import com.offlinechat.protocol.LamportClock
import com.offlinechat.transport.NearbyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Ручной DI-контейнер приложения (без сторонних библиотек). */
object AppGraph {

    /** Долгоживущий scope приложения: прогрев идентичности, сервис, фоновые операции. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AppDatabase
        private set

    lateinit var settings: SettingsRepository
        private set

    lateinit var clock: LamportClock
        private set

    lateinit var chatRepository: ChatRepository
        private set

    lateinit var nearby: NearbyManager
        private set

    fun init(context: Context) {
        if (initialized) return
        database = AppDatabase.build(context)
        settings = SettingsRepository(context)
        clock = LamportClock()
        chatRepository = ChatRepository(database, settings, clock)
        nearby = NearbyManager(context, chatRepository, settings, clock)
        initialized = true
    }

    /** Поднимает часы Лэмпорта до максимальной метки в истории. */
    fun restoreClock() {
        scope.launch {
            clock.observeExternal(chatRepository.globalMaxLamport())
        }
    }

    private var initialized = false
}

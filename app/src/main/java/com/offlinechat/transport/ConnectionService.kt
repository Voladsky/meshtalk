package com.offlinechat.transport

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.offlinechat.data.AppGraph

/**
 * Foreground-сервис (connectedDevice): владеет соединением Nearby, пока приложение
 * в фоне, и держит постоянное уведомление. UI лишь подписывается на Room.
 */
class ConnectionService : Service() {

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
        startForeground(FOREGROUND_ID, Notifications.serviceNotification(this))
        AppGraph.nearby.start()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        AppGraph.nearby.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val FOREGROUND_ID = 1
    }
}

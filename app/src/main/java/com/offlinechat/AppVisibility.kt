package com.offlinechat

/** Признак того, что приложение на экране: в фоне входящие сообщения дают уведомление. */
object AppVisibility {
    @Volatile
    var isForeground: Boolean = false
}

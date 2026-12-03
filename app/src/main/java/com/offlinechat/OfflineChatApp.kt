package com.offlinechat

import android.app.Application
import com.offlinechat.data.AppGraph
import com.offlinechat.data.FakeData
import kotlinx.coroutines.launch

class OfflineChatApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        AppGraph.restoreClock()
        AppGraph.scope.launch {
            val identity = AppGraph.settings.ensureIdentity()
            if (FakeData.ENABLED) {
                FakeData.seedIfEmpty(AppGraph.database, identity.uuid)
            }
        }
    }
}

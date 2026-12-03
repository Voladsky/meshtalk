package com.meshtalk

import android.app.Application
import com.meshtalk.data.AppGraph
import com.meshtalk.data.FakeData
import kotlinx.coroutines.launch

class MeshtalkApp : Application() {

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

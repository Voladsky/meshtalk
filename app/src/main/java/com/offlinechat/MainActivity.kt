package com.offlinechat

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.offlinechat.transport.ConnectionService
import com.offlinechat.transport.Notifications
import com.offlinechat.ui.AppNavHost
import com.offlinechat.ui.permission.PermissionScreen
import com.offlinechat.ui.permission.allGranted
import com.offlinechat.ui.theme.OfflineChatTheme

class MainActivity : ComponentActivity() {

    /** Чат, который нужно открыть по тапу на уведомление. */
    private val pendingChatUuid = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingChatUuid.value = intent?.getStringExtra(Notifications.EXTRA_CHAT_UUID)

        setContent {
            OfflineChatTheme {
                var granted by remember { mutableStateOf(allGranted(this@MainActivity)) }
                if (granted) {
                    AppNavHost(
                        pendingChatUuid = pendingChatUuid.value,
                        onChatOpened = { pendingChatUuid.value = null },
                    )
                } else {
                    PermissionScreen(onAllGranted = { granted = true })
                }
            }
        }

        if (allGranted(this)) startConnectionService()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingChatUuid.value = intent.getStringExtra(Notifications.EXTRA_CHAT_UUID)
    }

    override fun onResume() {
        super.onResume()
        AppVisibility.isForeground = true
        if (allGranted(this)) startConnectionService()
    }

    override fun onPause() {
        AppVisibility.isForeground = false
        super.onPause()
    }

    private fun startConnectionService() {
        ContextCompat.startForegroundService(this, Intent(this, ConnectionService::class.java))
    }
}

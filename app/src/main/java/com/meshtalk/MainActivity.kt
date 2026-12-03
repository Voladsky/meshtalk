package com.meshtalk

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.meshtalk.transport.ConnectionService
import com.meshtalk.transport.Notifications
import com.meshtalk.ui.AppNavHost
import com.meshtalk.ui.permission.PermissionScreen
import com.meshtalk.ui.permission.allGranted
import com.meshtalk.ui.theme.MeshtalkTheme

class MainActivity : ComponentActivity() {

    /** Чат, который нужно открыть по тапу на уведомление. */
    private val pendingChatUuid = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applySystemBarAppearance()
        pendingChatUuid.value = intent?.getStringExtra(Notifications.EXTRA_CHAT_UUID)

        setContent {
            MeshtalkTheme {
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

    /** Светлая «аэро»-подложка: тёмные системные иконки, и наоборот в тёмной теме. */
    private fun applySystemBarAppearance() {
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night
    }
}

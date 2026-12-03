package com.meshtalk.ui.permission

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.meshtalk.R

/** Разрешение и его русское объяснение для экрана-обоснования. */
internal data class PermissionItem(val permission: String, val titleRes: Int, val descRes: Int)

/**
 * Набор runtime-разрешений, необходимых именно на этом устройстве.
 * Зависит от API level: Bluetooth-разрешения — Android 12+, уведомления и Wi-Fi — Android 13+,
 * геолокация — только до Android 12 включительно.
 */
object PermissionCatalog {

    internal fun items(): List<PermissionItem> {
        val list = mutableListOf<PermissionItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list += PermissionItem(Manifest.permission.BLUETOOTH_SCAN, R.string.perm_bluetooth_title, R.string.perm_bluetooth_desc)
            list += PermissionItem(Manifest.permission.BLUETOOTH_ADVERTISE, R.string.perm_bluetooth_title, R.string.perm_bluetooth_desc)
            list += PermissionItem(Manifest.permission.BLUETOOTH_CONNECT, R.string.perm_bluetooth_title, R.string.perm_bluetooth_desc)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += PermissionItem(Manifest.permission.NEARBY_WIFI_DEVICES, R.string.perm_wifi_title, R.string.perm_wifi_desc)
            list += PermissionItem(Manifest.permission.POST_NOTIFICATIONS, R.string.perm_notifications_title, R.string.perm_notifications_desc)
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            list += PermissionItem(Manifest.permission.ACCESS_FINE_LOCATION, R.string.perm_location_title, R.string.perm_location_desc)
        }
        return list
    }

    fun permissions(): Array<String> = items().map { it.permission }.toTypedArray()
}

fun allGranted(context: Context): Boolean =
    PermissionCatalog.items().all {
        ContextCompat.checkSelfPermission(context, it.permission) == PackageManager.PERMISSION_GRANTED
    }

/**
 * Экран-обоснование: объясняет, зачем каждое разрешение, запрашивает их пакетом,
 * а при постоянном отказе ведёт в системные настройки приложения.
 */
@Composable
fun PermissionScreen(onAllGranted: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val displayItems = remember { PermissionCatalog.items().distinctBy { it.titleRes } }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var requestCount by remember { mutableIntStateOf(0) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val denied = PermissionCatalog.items().filter { grants[it.permission] != true }
        if (denied.isEmpty()) {
            permanentlyDenied = false
            onAllGranted()
        } else {
            // Если система больше не показывает обоснование — разрешение отклонено навсегда.
            permanentlyDenied = if (activity == null) {
                false
            } else {
                denied.any { !ActivityCompat.shouldShowRequestPermissionRationale(activity, it.permission) }
            }
            requestCount++
        }
    }

    // Повторная проверка при возврате из настроек системы.
    LifecycleResumeEffect(Unit) {
        if (allGranted(context)) onAllGranted()
        onPauseOrDispose { }
    }

    Scaffold(containerColor = Color.Transparent) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.perm_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.perm_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))

            displayItems.forEach { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                        // Явно: contentColorFor() не узнаёт цвет с альфой и вернул бы чёрный.
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(item.titleRes),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(item.descRes),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Spacer(Modifier.height(16.dp))

            if (permanentlyDenied) {
                Text(
                    text = stringResource(R.string.perm_permanently_denied),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = { openAppSettings(context) }) {
                    Text(stringResource(R.string.perm_open_settings))
                }
            } else {
                Button(onClick = { launcher.launch(PermissionCatalog.permissions()) }) {
                    Text(
                        stringResource(
                            if (requestCount > 0) R.string.perm_retry else R.string.perm_grant
                        )
                    )
                }
            }
        }
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    )
    context.startActivity(intent)
}

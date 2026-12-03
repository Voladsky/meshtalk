package com.meshtalk.data

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** Локальная идентичность устройства и настройки (DataStore). */
class SettingsRepository(private val context: Context) {

    private val uuidKey = stringPreferencesKey("device_uuid")
    private val nicknameKey = stringPreferencesKey("nickname")

    data class Identity(val uuid: String, val nickname: String)

    /**
     * UUID генерируется ровно один раз — при первом запуске (T1).
     * Ник по умолчанию — модель устройства, чтобы два телефона различались при тесте.
     */
    suspend fun ensureIdentity(): Identity {
        val prefs = context.settingsDataStore.data.first()
        val uuid = prefs[uuidKey] ?: run {
            val generated = UUID.randomUUID().toString()
            context.settingsDataStore.edit { it[uuidKey] = generated }
            generated
        }
        val nickname = prefs[nicknameKey] ?: run {
            val default = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Пользователь"
            context.settingsDataStore.edit { it[nicknameKey] = default }
            default
        }
        return Identity(uuid, nickname)
    }

    /** Текущий ник как поток — экран обновляется сразу после правки. */
    val nickname: Flow<String> = context.settingsDataStore.data.map { it[nicknameKey] ?: "" }

    /** Меняет собственный ник; собеседники узнают его из следующего HELLO. */
    suspend fun setNickname(value: String) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return
        context.settingsDataStore.edit { it[nicknameKey] = trimmed }
    }
}

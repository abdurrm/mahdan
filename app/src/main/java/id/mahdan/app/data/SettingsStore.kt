package id.mahdan.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class Settings(
    val driveConnected: Boolean = false,
    /** Mati secara bawaan. Selama mati, tidak ada suara yang dikirim ke server AI. */
    val aiEnabled: Boolean = false,
    val aiServerUrl: String = "",
)

class SettingsStore(private val context: Context) {
    private val driveConnected = booleanPreferencesKey("drive_connected")
    private val aiEnabled = booleanPreferencesKey("ai_enabled")
    private val aiServerUrl = stringPreferencesKey("ai_server_url")

    val settings: Flow<Settings> = context.dataStore.data.map {
        Settings(
            driveConnected = it[driveConnected] ?: false,
            aiEnabled = it[aiEnabled] ?: false,
            aiServerUrl = it[aiServerUrl].orEmpty(),
        )
    }

    suspend fun setDriveConnected(value: Boolean) {
        context.dataStore.edit { it[driveConnected] = value }
    }

    suspend fun enableAi(url: String) {
        context.dataStore.edit {
            it[aiServerUrl] = url
            it[aiEnabled] = true
        }
    }

    suspend fun disableAi() {
        context.dataStore.edit { it[aiEnabled] = false }
    }
}

package dev.stickler.settings

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.settingsFile by preferencesDataStore("settings")

enum class Theme {
    SYSTEM,
    LIGHT,
    DARK,
}

class Settings(context: Context) {
    private val store = context.settingsFile
    private val key = stringPreferencesKey("theme")
    val theme =
        store.data.map { prefs -> Theme.entries.find { it.name == prefs[key] } ?: Theme.SYSTEM }

    suspend fun setTheme(value: Theme) {
        store.edit { it[key] = value.name }
    }
}

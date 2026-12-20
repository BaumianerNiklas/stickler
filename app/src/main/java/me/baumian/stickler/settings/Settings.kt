package me.baumian.stickler.settings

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

data class PreferencesSnapshot(
    val theme: Theme = Theme.SYSTEM,
    val dynamic: Boolean = false,
    val outline: Int = 0,
    val autoCutout: Boolean = false,
)

class Settings(context: Context) {
    private val store = context.settingsFile
    private val themeKey = stringPreferencesKey("theme")
    private val dynamicKey = booleanPreferencesKey("dynamic")
    private val outlineKey = intPreferencesKey("outline")
    private val cutoutKey = booleanPreferencesKey("autoCutout")
    val values =
        store.data.map { prefs ->
            PreferencesSnapshot(
                Theme.entries.find { it.name == prefs[themeKey] } ?: Theme.SYSTEM,
                prefs[dynamicKey] ?: false,
                prefs[outlineKey] ?: 0,
                prefs[cutoutKey] ?: false,
            )
        }
    val theme = values.map { it.theme }

    suspend fun setTheme(value: Theme) {
        store.edit { it[themeKey] = value.name }
    }

    suspend fun save(value: PreferencesSnapshot) {
        require(value.outline in 0..24)
        store.edit {
            it[themeKey] = value.theme.name
            it[dynamicKey] = value.dynamic
            it[outlineKey] = value.outline
            it[cutoutKey] = value.autoCutout
        }
    }
}

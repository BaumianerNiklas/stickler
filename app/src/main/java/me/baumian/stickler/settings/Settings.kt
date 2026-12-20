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

const val DEFAULT_PUBLISHER = "Stickler"
const val MAX_PUBLISHER_LENGTH = 128

data class PreferencesSnapshot(
    val theme: Theme = Theme.SYSTEM,
    val dynamic: Boolean = false,
    val outline: Int = 0,
    val autoCutout: Boolean = false,
    val publisher: String = DEFAULT_PUBLISHER,
) {
    init {
        require(publisher.isNotBlank() && publisher.length <= MAX_PUBLISHER_LENGTH)
        require(publisher.none { it.isISOControl() })
    }
}

class Settings(context: Context, private val publisherChanged: suspend () -> Unit) {
    private val store = context.settingsFile
    private val themeKey = stringPreferencesKey("theme")
    private val dynamicKey = booleanPreferencesKey("dynamic")
    private val outlineKey = intPreferencesKey("outline")
    private val cutoutKey = booleanPreferencesKey("autoCutout")
    private val publisherKey = stringPreferencesKey("publisher")
    private val revisionKey = longPreferencesKey("publisherRevision")
    val publisherMetadata = store.data.map {
        (it[publisherKey] ?: DEFAULT_PUBLISHER) to (it[revisionKey] ?: 0L)
    }
    val values =
        store.data.map { prefs ->
            PreferencesSnapshot(
                Theme.entries.find { it.name == prefs[themeKey] } ?: Theme.SYSTEM,
                prefs[dynamicKey] ?: false,
                prefs[outlineKey] ?: 0,
                prefs[cutoutKey] ?: false,
                prefs[publisherKey] ?: DEFAULT_PUBLISHER,
            )
        }
    val theme = values.map { it.theme }

    suspend fun setTheme(value: Theme) {
        store.edit { it[themeKey] = value.name }
    }

    suspend fun save(value: PreferencesSnapshot) {
        require(value.outline in 0..24)
        var changed = false
        store.edit {
            if ((it[publisherKey] ?: DEFAULT_PUBLISHER) != value.publisher) {
                it[publisherKey] = value.publisher
                it[revisionKey] = maxOf(System.currentTimeMillis(), (it[revisionKey] ?: 0L) + 1)
                changed = true
            }
            it[themeKey] = value.theme.name
            it[dynamicKey] = value.dynamic
            it[outlineKey] = value.outline
            it[cutoutKey] = value.autoCutout
        }
        if (changed) publisherChanged()
    }
}

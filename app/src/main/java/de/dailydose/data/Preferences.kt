package de.dailydose.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class Appearance(val label: String) { SYSTEM("System"), LIGHT("Hell"), DARK("Dunkel") }
data class Settings(val appearance: Appearance = Appearance.SYSTEM, val introduced: Boolean = false)

private val Context.settingsStore by preferencesDataStore("settings")

class Preferences(context: Context) {
    private val store = context.settingsStore
    private val theme = stringPreferencesKey("appearance")
    private val introduced = booleanPreferencesKey("introduced")

    val settings = store.data.catch {
        if (it is IOException) emit(emptyPreferences()) else throw it
    }.map { p ->
        Settings(Appearance.entries.firstOrNull { it.name == p[theme] } ?: Appearance.SYSTEM,
            p[introduced] == true)
    }

    suspend fun appearance(value: Appearance) { store.edit { it[theme] = value.name } }
    suspend fun finishIntro() { store.edit { it[introduced] = true } }
}

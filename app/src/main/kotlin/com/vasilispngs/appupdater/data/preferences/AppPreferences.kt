package com.vasilispngs.appupdater.data.preferences

import android.app.UiModeManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vasilispngs.appupdater.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appPreferences: DataStore<Preferences> by preferencesDataStore(
    name = "app_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class AppPreferences(
    private val context: Context,
    private val store: DataStore<Preferences> = context.appPreferences
) {
    val includeDisabledApps: Flow<Boolean> = store.data.map { it[INCLUDE_DISABLED_APPS] ?: false }.distinctUntilChanged()

    val ignoredPackages: Flow<Set<String>> = store.data.map { it[IGNORED_PACKAGES].orEmpty() }.distinctUntilChanged()

    val themeMode: Flow<ThemeMode> = store.data.map { it.themeMode() }.distinctUntilChanged()

    suspend fun setIncludeDisabledApps(value: Boolean) {
        store.edit { it[INCLUDE_DISABLED_APPS] = value }
    }

    suspend fun ignorePackage(packageName: String) {
        store.edit { it[IGNORED_PACKAGES] = it[IGNORED_PACKAGES].orEmpty() + packageName }
    }

    suspend fun unignorePackage(packageName: String) {
        store.edit { prefs ->
            val updated = prefs[IGNORED_PACKAGES].orEmpty() - packageName
            if (updated.isEmpty()) prefs.remove(IGNORED_PACKAGES) else prefs[IGNORED_PACKAGES] = updated
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[THEME_MODE] = mode.name }
        applyNightMode(mode)
    }

    suspend fun restoreThemeMode(): ThemeMode = themeMode.first().also(::applyNightMode)

    private fun Preferences.themeMode(): ThemeMode = ThemeMode.entries.firstOrNull { it.name == this[THEME_MODE] } ?: ThemeMode.System

    private fun applyNightMode(mode: ThemeMode) {
        context.getSystemService(UiModeManager::class.java).setApplicationNightMode(mode.nightMode)
    }

    private companion object {
        val INCLUDE_DISABLED_APPS = booleanPreferencesKey("include_disabled_apps")
        val IGNORED_PACKAGES = stringSetPreferencesKey("ignored_packages")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }
}

package com.currychawal.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Theme preference, persisted across launches. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * App-wide settings backed by Jetpack DataStore. Everything here is
 * local: no values are sent anywhere.
 *
 * Keys are plain strings; there is no sensitive data, so this is safe in
 * the (non-backed-up) DataStore default location.
 */
class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) {

    // --- keys -------------------------------------------------------------
    private object Keys {
        val ACTIVE_MODEL = stringPreferencesKey("active_model_id")
        val THEME = stringPreferencesKey("theme_mode")
        val HAS_SEEN_WELCOME = booleanPreferencesKey("has_seen_welcome")
        val SELECTED_CONTEXT = intPreferencesKey("context_size")
    }

    // --- active model -----------------------------------------------------

    /** Catalog id of the model the user wants active (e.g. "q4_k_m"). */
    val activeModelId: Flow<String?> = dataStore.data.map { it[Keys.ACTIVE_MODEL] }

    suspend fun setActiveModel(id: String) {
        dataStore.edit { it[Keys.ACTIVE_MODEL] = id }
    }

    suspend fun clearActiveModel() {
        dataStore.edit { it.remove(Keys.ACTIVE_MODEL) }
    }

    // --- theme --------------------------------------------------------------

    val themeMode: Flow<ThemeMode> = dataStore.data.map { prefs ->
        ThemeMode.valueOf(prefs[Keys.THEME] ?: ThemeMode.SYSTEM.name)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME] = mode.name }
    }

    // --- onboarding ---------------------------------------------------------

    val hasSeenWelcome: Flow<Boolean> = dataStore.data.map { it[Keys.HAS_SEEN_WELCOME] ?: false }

    suspend fun markWelcomeSeen() {
        dataStore.edit { it[Keys.HAS_SEEN_WELCOME] = true }
    }

    // --- context size -------------------------------------------------------
    // The engine pins 1024 today; this persists the user's chosen value so a
    // later expansion (to 2048) applies without a schema change.

    val contextSize: Flow<Int> = dataStore.data.map { it[Keys.SELECTED_CONTEXT] ?: 1024 }

    suspend fun setContextSize(size: Int) {
        dataStore.edit { it[Keys.SELECTED_CONTEXT] = size }
    }
}

/**
 * The single process-wide settings DataStore, shared across the app.
 *
 * Usage: `val repo = SettingsRepository(context.settingsDataStore)`.
 * `by` delegates to DataStore's own lazy-initialising factory, so the file
 * is opened exactly once per process.
 */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "curry_chawal_settings",
)

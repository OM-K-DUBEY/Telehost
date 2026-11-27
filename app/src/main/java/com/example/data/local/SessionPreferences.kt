package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "telehost_prefs")

class SessionPreferences(
    private val context: Context,
) {
    private object Keys {
        val ONBOARDED = booleanPreferencesKey("onboarding_accepted")
        val THEME = stringPreferencesKey("theme_preference")
        val LOG_BUFFER = intPreferencesKey("log_buffer_limit")
        val AUTO_SCROLL_LOGS = booleanPreferencesKey("auto_scroll_logs")
    }

    val onboardingAcceptedFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDED] ?: false
    }

    val themePreferenceFlow: Flow<ThemePreference> = context.dataStore.data.map { prefs ->
        when (prefs[Keys.THEME]) {
            "LIGHT" -> ThemePreference.LIGHT
            "SYSTEM" -> ThemePreference.SYSTEM
            else -> ThemePreference.DARK
        }
    }

    val logBufferLimitFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[Keys.LOG_BUFFER] ?: 500
    }

    val autoScrollFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.AUTO_SCROLL_LOGS] ?: true
    }

    suspend fun setOnboardingAccepted(accepted: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.ONBOARDED] = accepted }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.dataStore.edit { prefs -> prefs[Keys.THEME] = theme.name }
    }

    suspend fun setLogBufferLimit(limit: Int) {
        context.dataStore.edit { prefs -> prefs[Keys.LOG_BUFFER] = limit }
    }

    suspend fun setAutoScrollLogs(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.AUTO_SCROLL_LOGS] = enabled }
    }
}

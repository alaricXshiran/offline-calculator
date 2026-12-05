package com.alaricshiran.calculator.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alaricshiran.calculator.engine.AngleMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

// The app's colour theme setting
enum class ThemeMode { SYSTEM, LIGHT, DARK }

// One small settings file stored on the phone (DataStore), shared by the whole app
private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

// Reads and saves small pieces of data: accepted Terms version, unfinished calculation, mode and DEG/RAD
class SettingsRepository(private val context: Context) {

    private object Keys {
        val ACCEPTED_TERMS = intPreferencesKey("accepted_terms_version")
        val DRAFT = stringPreferencesKey("draft_tokens")
        val ADVANCED = booleanPreferencesKey("advanced_mode")
        val ANGLE = stringPreferencesKey("angle_mode")
        val THEME = stringPreferencesKey("theme_mode")
        val DECIMALS = intPreferencesKey("decimal_places") // -1 = automatic
        val HAPTICS = booleanPreferencesKey("haptics")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val SIMPLE_TIP_SEEN = booleanPreferencesKey("simple_tip_seen")
        val ADVANCED_TIP_SEEN = booleanPreferencesKey("advanced_tip_seen")
    }

    // If the file can't be read, carry on with defaults instead of crashing
    private val prefs: Flow<Preferences> = context.dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    // 0 means the user hasn't accepted any Terms yet
    val acceptedTermsVersion: Flow<Int> = prefs.map { it[Keys.ACCEPTED_TERMS] ?: 0 }

    // The tokens of the unfinished calculation, e.g. ["1", "2", "+"]
    val draftTokens: Flow<List<String>> = prefs.map { p ->
        p[Keys.DRAFT]?.split(SEPARATOR)?.filter { it.isNotEmpty() } ?: emptyList()
    }

    // Simple or Advanced mode, remembered between launches (Simple by default)
    val advancedMode: Flow<Boolean> = prefs.map { it[Keys.ADVANCED] ?: false }

    // Degrees or radians, remembered between launches (degrees by default)
    val angleMode: Flow<AngleMode> = prefs.map { if (it[Keys.ANGLE] == "RAD") AngleMode.RAD else AngleMode.DEG }

    // Follow the phone, or always light, or always dark
    val themeMode: Flow<ThemeMode> = prefs.map { p ->
        ThemeMode.entries.firstOrNull { it.name == p[Keys.THEME] } ?: ThemeMode.SYSTEM
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME] = mode.name }
    }

    // Fixed decimal places for answers, or null for automatic (up to 12 digits)
    val decimalPlaces: Flow<Int?> = prefs.map { p -> (p[Keys.DECIMALS] ?: -1).takeIf { it >= 0 } }

    // Vibrate a little on every key press (on by default)
    val haptics: Flow<Boolean> = prefs.map { it[Keys.HAPTICS] ?: true }

    // Save each "=" to the history (on by default)
    val saveHistory: Flow<Boolean> = prefs.map { it[Keys.SAVE_HISTORY] ?: true }

    // One-time tips: shown until the user taps "Got it"
    val simpleTipSeen: Flow<Boolean> = prefs.map { it[Keys.SIMPLE_TIP_SEEN] ?: false }
    val advancedTipSeen: Flow<Boolean> = prefs.map { it[Keys.ADVANCED_TIP_SEEN] ?: false }

    suspend fun setDecimalPlaces(places: Int?) {
        context.dataStore.edit { it[Keys.DECIMALS] = places ?: -1 }
    }

    suspend fun setHaptics(on: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS] = on }
    }

    suspend fun setSaveHistory(on: Boolean) {
        context.dataStore.edit { it[Keys.SAVE_HISTORY] = on }
    }

    suspend fun markTipSeen(advanced: Boolean) {
        context.dataStore.edit { it[if (advanced) Keys.ADVANCED_TIP_SEEN else Keys.SIMPLE_TIP_SEEN] = true }
    }

    suspend fun setAdvancedMode(on: Boolean) {
        context.dataStore.edit { it[Keys.ADVANCED] = on }
    }

    suspend fun setAngleMode(mode: AngleMode) {
        context.dataStore.edit { it[Keys.ANGLE] = mode.name }
    }

    suspend fun acceptTerms(version: Int) {
        context.dataStore.edit { it[Keys.ACCEPTED_TERMS] = version }
    }

    suspend fun saveDraft(tokens: List<String>) {
        context.dataStore.edit { it[Keys.DRAFT] = tokens.joinToString(SEPARATOR) }
    }

    private companion object {
        const val SEPARATOR = "\n" // no token ever contains a line break
    }
}

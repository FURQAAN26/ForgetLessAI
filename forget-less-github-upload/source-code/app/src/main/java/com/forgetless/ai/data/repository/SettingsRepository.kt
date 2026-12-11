package com.forgetless.ai.data.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.forgetless.ai.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "forgetless_settings")

data class UserProfile(
    val name: String = "",
    val age: Int = 0,
    val purpose: String = "",
    val role: String = "",
    val wakeTime: String = "",
    val sleepTime: String = ""
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val VOICE_STYLE = stringPreferencesKey("voice_style")
        val SYNC_ENABLED = booleanPreferencesKey("sync_enabled")
        val LOCATION_FEATURES_ENABLED = booleanPreferencesKey("location_features_enabled")
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_AGE = stringPreferencesKey("profile_age")
        val PROFILE_PURPOSE = stringPreferencesKey("profile_purpose")
        val PROFILE_ROLE = stringPreferencesKey("profile_role")
        val PROFILE_WAKE = stringPreferencesKey("profile_wake")
        val PROFILE_SLEEP = stringPreferencesKey("profile_sleep")
        val GOOGLE_CALENDAR_TOKEN = stringPreferencesKey("google_calendar_token")
        val LAST_CALENDAR_SYNC = stringPreferencesKey("last_calendar_sync")
        val DEPARTURE_TIME_MINUTES = stringPreferencesKey("departure_time_minutes")
        val POMODORO_AUTO_BREAK = booleanPreferencesKey("pomodoro_auto_break")
        val POMODORO_AUTO_NEXT = booleanPreferencesKey("pomodoro_auto_next")
        val POMODORO_STRICT_MODE = booleanPreferencesKey("pomodoro_strict_mode")
        val POMODORO_LONG_BREAK_MINS = stringPreferencesKey("pomodoro_long_break_mins")
        val POMODORO_LONG_BREAK_INTERVAL = stringPreferencesKey("pomodoro_long_break_interval")
        val POMODORO_WHITE_NOISE = stringPreferencesKey("pomodoro_white_noise")
        val POMODORO_DAILY_GOAL_MINS = stringPreferencesKey("pomodoro_daily_goal_mins")
        val POMODORO_ESTIMATES = stringPreferencesKey("pomodoro_estimates")
    }

    val themePreference: Flow<ThemePreference> = context.dataStore.data.map { prefs ->
        prefs[Keys.THEME]?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() } ?: ThemePreference.DARK
    }

    val voiceEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.VOICE_ENABLED] ?: true }
    val voiceStyle: Flow<String> = context.dataStore.data.map { it[Keys.VOICE_STYLE] ?: "Friendly" }
    val syncEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.SYNC_ENABLED] ?: false }
    val locationFeaturesEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.LOCATION_FEATURES_ENABLED] ?: false }
    val onboardingComplete: Flow<Boolean> = context.dataStore.data.map { it[Keys.ONBOARDING_COMPLETE] ?: false }
    val userProfile: Flow<UserProfile> = context.dataStore.data.map { prefs ->
        UserProfile(
            name = prefs[Keys.PROFILE_NAME] ?: "",
            age = prefs[Keys.PROFILE_AGE]?.toIntOrNull() ?: 0,
            purpose = prefs[Keys.PROFILE_PURPOSE] ?: "",
            role = prefs[Keys.PROFILE_ROLE] ?: "",
            wakeTime = prefs[Keys.PROFILE_WAKE] ?: "",
            sleepTime = prefs[Keys.PROFILE_SLEEP] ?: ""
        )
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setVoiceEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOICE_ENABLED] = enabled }
    }

    suspend fun setVoiceStyle(style: String) {
        context.dataStore.edit { it[Keys.VOICE_STYLE] = style }
    }

    suspend fun setSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SYNC_ENABLED] = enabled }
    }

    suspend fun setLocationFeaturesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LOCATION_FEATURES_ENABLED] = enabled }
    }

    suspend fun saveProfile(profile: UserProfile) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PROFILE_NAME] = profile.name
            prefs[Keys.PROFILE_AGE] = profile.age.toString()
            prefs[Keys.PROFILE_PURPOSE] = profile.purpose
            prefs[Keys.PROFILE_ROLE] = profile.role
            prefs[Keys.PROFILE_WAKE] = profile.wakeTime
            prefs[Keys.PROFILE_SLEEP] = profile.sleepTime
            prefs[Keys.ONBOARDING_COMPLETE] = true
        }
    }

    suspend fun setOnboardingComplete(value: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETE] = value }
    }

    val googleCalendarToken: Flow<String?> = context.dataStore.data.map { it[Keys.GOOGLE_CALENDAR_TOKEN] }
    val lastCalendarSyncMillis: Flow<Long> = context.dataStore.data.map { it[Keys.LAST_CALENDAR_SYNC]?.toLongOrNull() ?: 0L }
    val departureTimeMinutes: Flow<Int> = context.dataStore.data.map { it[Keys.DEPARTURE_TIME_MINUTES]?.toIntOrNull() ?: (8 * 60 + 30) }

    suspend fun setGoogleCalendarToken(token: String?) {
        context.dataStore.edit { prefs ->
            if (token.isNullOrBlank()) prefs.remove(Keys.GOOGLE_CALENDAR_TOKEN)
            else prefs[Keys.GOOGLE_CALENDAR_TOKEN] = token
        }
    }

    suspend fun setLastCalendarSyncMillis(epochMillis: Long) {
        context.dataStore.edit { it[Keys.LAST_CALENDAR_SYNC] = epochMillis.toString() }
    }

    suspend fun setDepartureTimeMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.DEPARTURE_TIME_MINUTES] = minutes.coerceIn(0, 1439).toString() }
    }

    val pomodoroAutoBreak: Flow<Boolean> = context.dataStore.data.map { it[Keys.POMODORO_AUTO_BREAK] ?: false }
    val pomodoroAutoNext: Flow<Boolean> = context.dataStore.data.map { it[Keys.POMODORO_AUTO_NEXT] ?: false }
    val pomodoroStrictMode: Flow<Boolean> = context.dataStore.data.map { it[Keys.POMODORO_STRICT_MODE] ?: false }
    val pomodoroLongBreakMinutes: Flow<Int> = context.dataStore.data.map {
        it[Keys.POMODORO_LONG_BREAK_MINS]?.toIntOrNull()?.coerceIn(5, 60) ?: 15
    }
    val pomodoroLongBreakInterval: Flow<Int> = context.dataStore.data.map {
        it[Keys.POMODORO_LONG_BREAK_INTERVAL]?.toIntOrNull()?.coerceIn(2, 8) ?: 4
    }
    val pomodoroWhiteNoise: Flow<String> = context.dataStore.data.map { it[Keys.POMODORO_WHITE_NOISE] ?: "OFF" }
    val pomodoroDailyGoalMinutes: Flow<Int> = context.dataStore.data.map {
        it[Keys.POMODORO_DAILY_GOAL_MINS]?.toIntOrNull()?.coerceIn(15, 600) ?: 120
    }
    val pomodoroEstimates: Flow<Map<Long, Int>> = context.dataStore.data.map { prefs ->
        parseEstimateMap(prefs[Keys.POMODORO_ESTIMATES].orEmpty())
    }

    suspend fun setPomodoroAutoBreak(enabled: Boolean) {
        context.dataStore.edit { it[Keys.POMODORO_AUTO_BREAK] = enabled }
    }

    suspend fun setPomodoroAutoNext(enabled: Boolean) {
        context.dataStore.edit { it[Keys.POMODORO_AUTO_NEXT] = enabled }
    }

    suspend fun setPomodoroStrictMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.POMODORO_STRICT_MODE] = enabled }
    }

    suspend fun setPomodoroLongBreakMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.POMODORO_LONG_BREAK_MINS] = minutes.coerceIn(5, 60).toString() }
    }

    suspend fun setPomodoroLongBreakInterval(interval: Int) {
        context.dataStore.edit { it[Keys.POMODORO_LONG_BREAK_INTERVAL] = interval.coerceIn(2, 8).toString() }
    }

    suspend fun setPomodoroWhiteNoise(presetName: String) {
        context.dataStore.edit { it[Keys.POMODORO_WHITE_NOISE] = presetName }
    }

    suspend fun setPomodoroDailyGoalMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.POMODORO_DAILY_GOAL_MINS] = minutes.coerceIn(15, 600).toString() }
    }

    suspend fun setPomodoroEstimate(habitId: Long, estimatedCount: Int) {
        if (habitId <= 0L) return
        val clamped = estimatedCount.coerceIn(1, 20)
        context.dataStore.edit { prefs ->
            val current = parseEstimateMap(prefs[Keys.POMODORO_ESTIMATES].orEmpty()).toMutableMap()
            current[habitId] = clamped
            prefs[Keys.POMODORO_ESTIMATES] = current.entries.joinToString(",") { "${it.key}:${it.value}" }
        }
    }

    private fun parseEstimateMap(raw: String): Map<Long, Int> {
        if (raw.isBlank()) return emptyMap()
        return raw.split(",").mapNotNull { entry ->
            val parts = entry.split(":")
            val id = parts.getOrNull(0)?.toLongOrNull()
            val count = parts.getOrNull(1)?.toIntOrNull()
            if (id != null && count != null) id to count else null
        }.toMap()
    }
}

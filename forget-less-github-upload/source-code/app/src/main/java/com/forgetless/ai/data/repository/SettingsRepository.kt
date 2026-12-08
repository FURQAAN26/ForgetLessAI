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
}

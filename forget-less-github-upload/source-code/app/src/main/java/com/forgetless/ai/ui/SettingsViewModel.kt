package com.forgetless.ai.ui

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.remote.calendar.CalendarSyncOutcome
import com.forgetless.ai.data.repository.UserProfile
import com.forgetless.ai.domain.auth.CalendarAuthOutcome
import com.forgetless.ai.domain.auth.GoogleAuthHelper
import com.forgetless.ai.domain.auth.GoogleSignInOutcome
import com.forgetless.ai.ui.theme.ThemePreference
import com.forgetless.ai.worker.GoogleCalendarSyncWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AuthUiState(val isSignedIn: Boolean = false, val email: String? = null, val error: String? = null)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ForgetLessApp
    private val settings = app.services.settingsRepository
    private val sync = app.services.syncService
    private val googleAuthHelper = GoogleAuthHelper(application)
    private val googleCalendarSync = app.services.googleCalendarSyncService
    private val csvExporter = app.services.csvExporter
    private val dataManagement = app.services.dataManagementRepository
    private val habitRepository = app.services.habitRepository

    val themePreference: StateFlow<ThemePreference> =
        settings.themePreference.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePreference.DARK)
    val voiceEnabled: StateFlow<Boolean> =
        settings.voiceEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val voiceStyle: StateFlow<String> =
        settings.voiceStyle.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Friendly")
    val syncEnabled: StateFlow<Boolean> =
        settings.syncEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val locationFeaturesEnabled: StateFlow<Boolean> =
        settings.locationFeaturesEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val onboardingComplete: StateFlow<Boolean> =
        settings.onboardingComplete.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val userProfile: StateFlow<UserProfile> =
        settings.userProfile.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserProfile())
    val hasGoogleCalendarToken: StateFlow<Boolean> =
        settings.googleCalendarToken.map { !it.isNullOrBlank() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val lastCalendarSyncMillis: StateFlow<Long> =
        settings.lastCalendarSyncMillis.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _authState = MutableStateFlow(AuthUiState(sync.isSignedIn, sync.currentUserEmail))
    val authState: StateFlow<AuthUiState> = _authState

    private val _calendarSyncStatus = MutableStateFlow<String?>(null)
    val calendarSyncStatus: StateFlow<String?> = _calendarSyncStatus

    private val _calendarConsentIntent = MutableStateFlow<PendingIntent?>(null)
    val calendarConsentIntent: StateFlow<PendingIntent?> = _calendarConsentIntent

    private val _exportEvent = MutableStateFlow<Intent?>(null)
    val exportEvent: StateFlow<Intent?> = _exportEvent

    fun setTheme(theme: ThemePreference) = viewModelScope.launch { settings.setTheme(theme) }
    fun setVoiceEnabled(enabled: Boolean) = viewModelScope.launch { settings.setVoiceEnabled(enabled) }
    fun setVoiceStyle(style: String) = viewModelScope.launch { settings.setVoiceStyle(style) }
    fun setLocationFeaturesEnabled(enabled: Boolean) = viewModelScope.launch { settings.setLocationFeaturesEnabled(enabled) }
    fun saveProfile(profile: UserProfile) = viewModelScope.launch { settings.saveProfile(profile) }

    fun setSyncEnabled(enabled: Boolean) = viewModelScope.launch {
        settings.setSyncEnabled(enabled)
        if (enabled && sync.isSignedIn) sync.startListeningForRemoteChanges()
    }

    fun signInWithGoogle(activity: Activity) = viewModelScope.launch {
        when (val outcome = googleAuthHelper.signInWithCredentialManager(activity)) {
            is GoogleSignInOutcome.Success -> {
                sync.signInWithGoogleIdToken(outcome.idToken) { success, error ->
                    _authState.value = if (success) {
                        AuthUiState(isSignedIn = true, email = sync.currentUserEmail)
                    } else {
                        AuthUiState(isSignedIn = false, error = error)
                    }
                    if (success) {
                        setSyncEnabled(true)
                        requestGoogleCalendarAccess(activity)
                    }
                }
            }
            is GoogleSignInOutcome.Failure -> {
                _authState.value = AuthUiState(isSignedIn = false, error = outcome.message)
            }
        }
    }

    fun requestGoogleCalendarAccess(activity: Activity) = viewModelScope.launch {
        when (val res = googleAuthHelper.requestCalendarReadScope(activity)) {
            is CalendarAuthOutcome.Token -> {
                settings.setGoogleCalendarToken(res.accessToken)
                syncGoogleCalendarNow()
            }
            is CalendarAuthOutcome.NeedsConsent -> {
                _calendarConsentIntent.value = res.pendingIntent
            }
            is CalendarAuthOutcome.Failure -> {
                _calendarSyncStatus.value = res.message
            }
        }
    }

    fun clearCalendarConsentIntent() { _calendarConsentIntent.value = null }

    fun handleCalendarConsentResult(activity: Activity, data: Intent?) = viewModelScope.launch {
        val token = googleAuthHelper.extractCalendarToken(activity, data)
        if (!token.isNullOrBlank()) {
            settings.setGoogleCalendarToken(token)
            syncGoogleCalendarNow()
        } else {
            _calendarSyncStatus.value = "Google Calendar permission was not granted."
        }
    }

    fun syncGoogleCalendarNow() = viewModelScope.launch {
        _calendarSyncStatus.value = "Syncing Google Calendar…"
        GoogleCalendarSyncWorker.syncNow(app)
        _calendarSyncStatus.value = when (val outcome = googleCalendarSync.syncUpcomingEvents()) {
            is CalendarSyncOutcome.Success ->
                "Synced ${outcome.syncedCount} new reminder(s) (${outcome.skippedDuplicates} duplicates skipped)."
            is CalendarSyncOutcome.NotAuthorized -> outcome.reason
            is CalendarSyncOutcome.Error -> outcome.message
        }
    }

    fun refreshAuthState() {
        _authState.value = AuthUiState(sync.isSignedIn, sync.currentUserEmail)
        if (sync.isSignedIn) setSyncEnabled(true)
    }

    fun signOut() {
        sync.signOut()
        viewModelScope.launch { settings.setGoogleCalendarToken(null) }
        _authState.value = AuthUiState(isSignedIn = false)
        setSyncEnabled(false)
    }

    fun requestExport() = viewModelScope.launch {
        val habitList = habitRepository.observeAllHabits().first()
        val eventList = habitRepository.observeAllEvents().first()
        _exportEvent.value = csvExporter.exportAndGetShareIntent(habitList, eventList)
    }

    fun clearExportEvent() { _exportEvent.value = null }

    fun deleteAllData(onDone: () -> Unit) = viewModelScope.launch {
        dataManagement.deleteEverything()
        _authState.value = AuthUiState(isSignedIn = false)
        onDone()
    }
}

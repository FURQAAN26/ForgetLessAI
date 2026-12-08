package com.forgetless.ai.data.repository

import android.content.Context
import com.forgetless.ai.data.local.dao.FocusSessionDao
import com.forgetless.ai.data.local.dao.ForgettingLogDao
import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.local.dao.HabitEventDao
import com.forgetless.ai.data.local.dao.SavedDestinationDao
import com.forgetless.ai.data.local.dao.SavedRouteDao
import com.forgetless.ai.data.local.dao.SubtaskDao
import com.forgetless.ai.data.local.dao.TimetableDao
import com.forgetless.ai.data.remote.firebase.SyncService
import com.forgetless.ai.domain.notification.ReminderScheduler

/**
 * Backs the Settings screen's "Delete all my data" button. Removes everything this app
 * stores about the user: local database rows, cached settings, any scheduled reminders,
 * and — if they were signed in — signs them out (their Firestore copy can be removed from
 * the Firebase console, since a client app deleting another user's server-side collection
 * wholesale isn't something Firestore's client SDK supports safely without extra backend code).
 */
class DataManagementRepository(
    private val context: Context,
    private val habitDao: HabitDao,
    private val habitEventDao: HabitEventDao,
    private val destinationDao: SavedDestinationDao,
    private val settingsRepository: SettingsRepository,
    private val syncService: SyncService,
    private val subtaskDao: SubtaskDao? = null,
    private val focusSessionDao: FocusSessionDao? = null,
    private val savedRouteDao: SavedRouteDao? = null,
    private val timetableDao: TimetableDao? = null,
    private val forgettingLogDao: ForgettingLogDao? = null
) {
    suspend fun deleteEverything() {
        // Cancel any pending alarms for habits that are about to be deleted.
        val scheduler = ReminderScheduler(context)
        habitDao.getAllOnce().forEach { habit -> scheduler.cancelReminder(habit.id) }

        forgettingLogDao?.deleteAll()
        timetableDao?.deleteAllOverrides()
        timetableDao?.deleteAllSlots()
        savedRouteDao?.deleteAll()
        focusSessionDao?.deleteAll()
        subtaskDao?.deleteAll()
        habitEventDao.deleteAll()
        habitDao.deleteAll()
        destinationDao.deleteAll()

        settingsRepository.setGoogleCalendarToken(null)
        settingsRepository.setSyncEnabled(false)
        settingsRepository.setLocationFeaturesEnabled(false)
        if (syncService.isSignedIn) syncService.signOut()

        // Also clear the app's own CSV export files, if any were made.
        context.getExternalFilesDir(null)?.resolve("exports")?.deleteRecursively()
    }
}

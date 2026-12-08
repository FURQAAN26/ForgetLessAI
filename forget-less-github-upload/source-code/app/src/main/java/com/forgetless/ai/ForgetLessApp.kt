package com.forgetless.ai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class ForgetLessApp : Application() {

    lateinit var services: ServiceLocator
        private set

    override fun onCreate() {
        super.onCreate()
        services = ServiceLocator.getInstance(this)
        createNotificationChannels()

        // Resume cross-device sync if the user was already signed in from a previous session.
        if (services.syncService.isSignedIn) {
            services.syncService.startListeningForRemoteChanges()
        }

        // Schedule periodic Google Calendar sync (runs only when network & OAuth token are present).
        com.forgetless.ai.worker.GoogleCalendarSyncWorker.schedulePeriodic(this)
        com.forgetless.ai.worker.CommuteMonitorWorker.scheduleNextDailyCheck(this, 8 * 60 + 30)
        com.forgetless.ai.worker.TimetableChecklistWorker.scheduleDailySummaries(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)

        // Critical reminders: uses the alarm audio stream so it can be heard even when
        // the phone's ringer is silenced — the same mechanism alarm-clock apps use.
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_CRITICAL, "Critical departure reminders", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Reminders for items marked High or Critical importance, timed to when you're about to leave."
                setBypassDnd(false) // real DND bypass requires separate, explicit user-granted policy access
            }
        )

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STANDARD, "Standard reminders", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Regular habit and checklist reminders." }
        )
    }

    companion object {
        const val CHANNEL_CRITICAL = "forgetless_critical"
        const val CHANNEL_STANDARD = "forgetless_standard"
    }
}

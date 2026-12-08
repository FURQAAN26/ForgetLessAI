package com.forgetless.ai.worker

import android.content.Context
import androidx.work.*
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.remote.calendar.CalendarSyncOutcome
import java.util.concurrent.TimeUnit

class GoogleCalendarSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ForgetLessApp
        return when (app.services.googleCalendarSyncService.syncUpcomingEvents()) {
            is CalendarSyncOutcome.Success,
            is CalendarSyncOutcome.NotAuthorized -> Result.success()
            is CalendarSyncOutcome.Error -> Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "forgetless_google_calendar_sync"
        private const val ONETIME_WORK_NAME = "forgetless_google_calendar_sync_now"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<GoogleCalendarSyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun syncNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<GoogleCalendarSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONETIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}

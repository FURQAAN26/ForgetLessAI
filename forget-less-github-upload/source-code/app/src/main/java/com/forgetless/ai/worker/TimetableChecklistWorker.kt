package com.forgetless.ai.worker

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.MainActivity
import com.forgetless.ai.R
import com.forgetless.ai.domain.timetable.DailyCarryGenerator
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class TimetableChecklistWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ForgetLessApp
        val forTomorrow = inputData.getBoolean(KEY_FOR_TOMORROW, false)
        val targetDate = if (forTomorrow) LocalDate.now().plusDays(1) else LocalDate.now()
        val slots = app.services.timetableDao.getSlotsForDay(targetDate.dayOfWeek.value)
        val override = app.services.timetableDao.getDayOverrideOnce(targetDate.toString())
        val rainLikely = app.services.weatherRepository.cachedOrNull()?.isRainLikely == true

        val summary = DailyCarryGenerator.generate(slots, override, rainLikely)
        if (!summary.isHoliday && summary.items.isNotEmpty()) {
            val label = if (forTomorrow) "Things to Pack for Tomorrow" else "Things to Carry Today"
            val body = summary.items.joinToString(", ")
            postNotification(label, body, if (forTomorrow) 7002 else 7001)
        }
        return Result.success()
    }

    private fun postNotification(title: String, body: String, id: Int) {
        val intent = PendingIntent.getActivity(
            applicationContext,
            id,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, ForgetLessApp.CHANNEL_STANDARD)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        (applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(id, notification)
    }

    companion object {
        private const val KEY_FOR_TOMORROW = "for_tomorrow"

        fun scheduleDailySummaries(context: Context) {
            scheduleAt(context, "forgetless_morning_gear", LocalTime.of(7, 30), forTomorrow = false)
            scheduleAt(context, "forgetless_evening_gear", LocalTime.of(21, 0), forTomorrow = true)
        }

        private fun scheduleAt(context: Context, uniqueName: String, time: LocalTime, forTomorrow: Boolean) {
            val now = LocalDateTime.now()
            var target = LocalDateTime.of(now.toLocalDate(), time)
            if (!target.isAfter(now.plusMinutes(1))) target = target.plusDays(1)
            val delayMin = Duration.between(now, target).toMinutes().coerceAtLeast(1)

            val req = OneTimeWorkRequestBuilder<TimetableChecklistWorker>()
                .setInitialDelay(delayMin, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_FOR_TOMORROW to forTomorrow))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(uniqueName, ExistingWorkPolicy.KEEP, req)
        }
    }
}

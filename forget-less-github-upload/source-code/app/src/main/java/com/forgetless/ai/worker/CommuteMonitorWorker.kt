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
import com.forgetless.ai.data.remote.weather.WeatherState
import com.forgetless.ai.domain.location.CommuteDecisionEngine
import com.forgetless.ai.domain.location.LocationResult
import com.forgetless.ai.domain.location.LocationTracker
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class CommuteMonitorWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as ForgetLessApp
        val settings = app.services.settingsRepository
        val locResult = LocationTracker(applicationContext).getCurrentLocation()
        val origin = if (locResult is LocationResult.Success) {
            LatLng(locResult.latitude, locResult.longitude)
        } else null

        val destinations = app.services.destinationDao.observeAll().first()
        val routes = app.services.savedRouteDao.getAllOnce()
        val groupedByDest = routes.groupBy { it.destinationName }

        var anyNotified = false
        for ((destName, destRoutes) in groupedByDest) {
            val topRoutes = destRoutes.sortedBy { it.rankOrder }.take(3)
            val destEntity = destinations.firstOrNull { it.name.equals(destName, ignoreCase = true) }
            val destLatLng = when {
                destEntity != null -> LatLng(destEntity.latitude, destEntity.longitude)
                topRoutes.first().destLat != 0.0 || topRoutes.first().destLng != 0.0 ->
                    LatLng(topRoutes.first().destLat, topRoutes.first().destLng)
                else -> continue
            }

            val originWeather = origin?.let { app.services.weatherRepository.fetchWeather(it.latitude, it.longitude) }
            val destWeather = app.services.weatherRepository.fetchWeather(destLatLng.latitude, destLatLng.longitude)
            val originRain = (originWeather as? WeatherState.Success)?.snapshot?.precipitationProbability ?: 0
            val destRain = (destWeather as? WeatherState.Success)?.snapshot?.precipitationProbability ?: 0

            val evals = if (origin != null) {
                app.services.routeRepository.evaluateStackedRoutes(origin, destLatLng, topRoutes)
            } else emptyList()

            val advice = CommuteDecisionEngine.evaluate(evals, originRain, destRain)
            if (advice?.notificationTitle != null && advice.notificationBody != null) {
                postHeadsUpNotification(advice.notificationTitle, advice.notificationBody, destName.hashCode())
                anyNotified = true
            }
        }

        // Fallback weather check if user has saved a destination but no stacked routes yet
        if (!anyNotified && groupedByDest.isEmpty() && origin != null) {
            val w = app.services.weatherRepository.fetchWeather(origin.latitude, origin.longitude)
            val rainProb = (w as? WeatherState.Success)?.snapshot?.precipitationProbability ?: 0
            if (rainProb > 40) {
                postHeadsUpNotification(
                    "Rain Advisory Before Leaving",
                    "Rain expected later ($rainProb%) — carry a raincoat or umbrella.",
                    9012
                )
            }
        }

        scheduleNextDailyCheck(applicationContext, settings.departureTimeMinutes.first())
        return Result.success()
    }

    private fun postHeadsUpNotification(title: String, body: String, notificationId: Int) {
        val intent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, ForgetLessApp.CHANNEL_CRITICAL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notificationId, notification)
    }

    companion object {
        private const val DAILY_WORK_NAME = "forgetless_pre_departure_commute"
        private const val IMMEDIATE_WORK_NAME = "forgetless_commute_now"

        fun scheduleNextDailyCheck(context: Context, departureMinutes: Int) {
            val triggerMinutes = (departureMinutes - 25).let { if (it < 0) it + 1440 else it }
            val now = LocalDateTime.now()
            var target = LocalDateTime.of(now.toLocalDate(), LocalTime.of(triggerMinutes / 60, triggerMinutes % 60))
            if (!target.isAfter(now.plusMinutes(1))) target = target.plusDays(1)
            val delayMinutes = Duration.between(now, target).toMinutes().coerceAtLeast(1)

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<CommuteMonitorWorker>()
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                DAILY_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }

        fun runNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<CommuteMonitorWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}

package com.forgetless.ai.data.remote.calendar

import android.content.Context
import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.repository.SettingsRepository
import com.forgetless.ai.domain.notification.ReminderScheduler
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.time.Instant
import java.time.temporal.ChronoUnit

sealed class CalendarSyncOutcome {
    data class Success(val syncedCount: Int, val skippedDuplicates: Int) : CalendarSyncOutcome()
    data class NotAuthorized(val reason: String) : CalendarSyncOutcome()
    data class Error(val message: String) : CalendarSyncOutcome()
}

class GoogleCalendarSyncService(
    private val context: Context,
    private val habitDao: HabitDao,
    private val settingsRepository: SettingsRepository
) {
    private val api: GoogleCalendarApi by lazy {
        val logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
        val client = OkHttpClient.Builder().addInterceptor(logging).build()
        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GoogleCalendarApi::class.java)
    }

    suspend fun syncUpcomingEvents(): CalendarSyncOutcome {
        val token = settingsRepository.googleCalendarToken.first()
        if (token.isNullOrBlank()) {
            return CalendarSyncOutcome.NotAuthorized("Google Calendar OAuth access not granted yet.")
        }

        val now = Instant.now()
        val timeMin = now.toString()
        val timeMax = now.plus(14, ChronoUnit.DAYS).toString()

        return try {
            val response = api.listUpcomingEvents(
                bearerAuth = "Bearer $token",
                timeMinIso = timeMin,
                timeMaxIso = timeMax
            )
            if (response.code() == 401 || response.code() == 403) {
                settingsRepository.setGoogleCalendarToken(null)
                return CalendarSyncOutcome.NotAuthorized("Google Calendar token expired — please reconnect.")
            }
            if (!response.isSuccessful) {
                return CalendarSyncOutcome.Error("Calendar sync failed (HTTP ${response.code()}).")
            }

            val items = response.body()?.items.orEmpty()
            val scheduler = ReminderScheduler(context)
            var created = 0
            var duplicates = 0

            for (dto in items) {
                if (dto.status == "cancelled") continue
                val id = dto.id ?: continue
                val summary = dto.summary ?: continue
                val parsedTime = GoogleCalendarEventParser.parseIsoStartMillis(
                    dto.start?.dateTime,
                    dto.start?.date
                ) ?: continue

                // Deduplicate strictly by Google Calendar eventId
                if (habitDao.getByExternalEventId(id) != null) {
                    duplicates++
                    continue
                }

                val habit = GoogleCalendarEventParser.toHabitOrNull(
                    RemoteCalendarEvent(
                        id = id,
                        summary = summary,
                        description = dto.description,
                        location = dto.location,
                        startEpochMillis = parsedTime.first,
                        isAllDay = parsedTime.second
                    )
                ) ?: continue

                val newId = habitDao.upsert(habit)
                scheduler.scheduleNextReminder(habit.copy(id = newId))
                created++
            }

            settingsRepository.setLastCalendarSyncMillis(System.currentTimeMillis())
            CalendarSyncOutcome.Success(syncedCount = created, skippedDuplicates = duplicates)
        } catch (e: Exception) {
            CalendarSyncOutcome.Error("Couldn't reach Google Calendar right now.")
        }
    }
}

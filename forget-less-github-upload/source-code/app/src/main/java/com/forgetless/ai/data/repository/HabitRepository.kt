package com.forgetless.ai.data.repository

import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.local.dao.HabitEventDao
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.remote.firebase.SyncService
import kotlinx.coroutines.flow.Flow

/**
 * Room is always the source of truth the UI reads from, so the app works fully offline
 * and habits are never lost. SyncService is called *in addition*, only when the
 * user is signed in and has sync turned on — it never blocks or replaces the local write.
 */
class HabitRepository(
    private val habitDao: HabitDao,
    private val habitEventDao: HabitEventDao,
    private val syncService: SyncService
) {
    fun observeActiveHabits(): Flow<List<HabitEntity>> = habitDao.observeActiveHabits()
    fun observeAllHabits(): Flow<List<HabitEntity>> = habitDao.observeAllHabits()
    fun observeAllEvents(): Flow<List<HabitEventEntity>> = habitEventDao.observeAllEvents()

    suspend fun getHabit(id: Long): HabitEntity? = habitDao.getById(id)

    suspend fun getHabitsForDestination(destination: String): List<HabitEntity> =
        habitDao.getByDestination(destination)

    suspend fun saveHabit(habit: HabitEntity): Long {
        val id = habitDao.upsert(habit)
        syncService.pushHabit(habit.copy(id = id))
        return id
    }

    suspend fun deleteHabitPermanently(habit: HabitEntity) {
        habitDao.delete(habit) // Only called after the UI confirmation dialog
        syncService.deleteHabit(habit.id)
    }

    suspend fun markRemembered(habit: HabitEntity, weatherContext: String? = null): Boolean {
        val now = System.currentTimeMillis()
        val responsesToday = todayResponseCount(habit.id)
        if (responsesToday > 0 && habit.reminderTime2Minutes == null) return false
        if (responsesToday >= 2) return false
        // If there was a first "forgot" response, allow the second reminder to correct it.
        // The lifetime counters keep the first forgotten occurrence, while the second reminder
        // records a separate REMEMBERED event for the trend/history timeline.
        if (responsesToday > 0) {
            val second = habit.reminderTime2Minutes
            val nowCal = java.util.Calendar.getInstance()
            val nowMinutes = nowCal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + nowCal.get(java.util.Calendar.MINUTE)
            if (second != null && nowMinutes < second) return false
            habitEventDao.insert(HabitEventEntity(habitId = habit.id, type = EventType.REMEMBERED, timestampEpochMillis = now, weatherContext = weatherContext))
            syncService.pushEvent(habit.id, EventType.REMEMBERED, now)
            return true
        }
        habitDao.incrementRemembered(habit.id, now)
        habitEventDao.insert(
            HabitEventEntity(habitId = habit.id, type = EventType.REMEMBERED, timestampEpochMillis = now, weatherContext = weatherContext)
        )
        syncService.pushEvent(habit.id, EventType.REMEMBERED, now)
        return true
    }

    suspend fun markForgotten(habit: HabitEntity, weatherContext: String? = null): Boolean {
        val now = System.currentTimeMillis()
        val responsesToday = todayResponseCount(habit.id)
        val maxResponses = if (habit.reminderTime2Minutes != null) 2 else 1
        if (responsesToday >= maxResponses) return false
        if (responsesToday == 1) {
            val second = habit.reminderTime2Minutes
            val now = java.util.Calendar.getInstance()
            val nowMinutes = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
            if (second != null && nowMinutes < second) return false
        }
        // The first forgotten response is the daily forgetting occurrence used by risk; a second
        // reminder response is logged for audit but does not double-count the day's forgetting.
        if (responsesToday == 0) habitDao.incrementForgotten(habit.id, now)
        habitEventDao.insert(
            HabitEventEntity(habitId = habit.id, type = EventType.FORGOTTEN, timestampEpochMillis = now, weatherContext = weatherContext)
        )
        syncService.pushEvent(habit.id, EventType.FORGOTTEN, now)
        return true
    }

    suspend fun recordReminderSent(habitId: Long) {
        habitEventDao.insert(
            HabitEventEntity(habitId = habitId, type = EventType.REMINDER_SENT, timestampEpochMillis = System.currentTimeMillis())
        )
    }

    suspend fun recordReminderAcknowledged(habitId: Long) {
        habitEventDao.insert(
            HabitEventEntity(habitId = habitId, type = EventType.REMINDER_ACKNOWLEDGED, timestampEpochMillis = System.currentTimeMillis())
        )
    }

    suspend fun recentEvents(habitId: Long, limit: Int = 20) = habitEventDao.recentEventsForHabit(habitId, limit)

    suspend fun todayResponseCount(habitId: Long): Int {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return habitEventDao.countResponsesSince(habitId, cal.timeInMillis)
    }
}

package com.forgetless.ai.data.repository

import com.forgetless.ai.data.local.dao.ForgettingLogDao
import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.local.dao.HabitEventDao
import com.forgetless.ai.data.local.dao.SubtaskDao
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.ForgettingLogEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.local.entity.SubtaskEntity
import com.forgetless.ai.data.remote.firebase.SyncService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.time.LocalDate
import java.util.UUID

/**
 * Room is always the source of truth the UI reads from, so the app works fully offline
 * and habits are never lost. SyncService is called *in addition*, only when the
 * user is signed in and has sync turned on — it never blocks or replaces the local write.
 */
class HabitRepository(
    private val habitDao: HabitDao,
    private val habitEventDao: HabitEventDao,
    private val syncService: SyncService,
    private val subtaskDao: SubtaskDao? = null,
    private val forgettingLogDao: ForgettingLogDao? = null
) {
    fun observeActiveHabits(): Flow<List<HabitEntity>> = habitDao.observeActiveHabits()
    fun observeAllHabits(): Flow<List<HabitEntity>> = habitDao.observeAllHabits()
    fun observeAllEvents(): Flow<List<HabitEventEntity>> = habitEventDao.observeAllEvents()
    fun observeAllSubtasks(): Flow<List<SubtaskEntity>> = subtaskDao?.observeAll() ?: emptyFlow()

    suspend fun getHabit(id: Long): HabitEntity? = habitDao.getById(id)

    suspend fun getHabitsForDestination(destination: String): List<HabitEntity> =
        habitDao.getByDestination(destination)

    suspend fun saveHabit(habit: HabitEntity): Long {
        val now = System.currentTimeMillis()
        val prepared = habit.copy(
            syncUuid = habit.syncUuid.ifBlank { UUID.randomUUID().toString() },
            updatedAtEpochMillis = now
        )
        val id = habitDao.upsert(prepared)
        syncService.pushHabit(prepared.copy(id = id))
        return id
    }

    suspend fun saveHabitWithSubtasks(habit: HabitEntity, subtasks: List<SubtaskEntity>): Long {
        val id = saveHabit(habit)
        val dao = subtaskDao ?: return id
        dao.deleteForHabit(id)
        if (subtasks.isNotEmpty()) {
            dao.upsertAll(
                subtasks.mapIndexed { index, item ->
                    item.copy(id = 0, habitId = id, sortOrder = index)
                }
            )
        }
        return id
    }

    suspend fun toggleSubtask(subtask: SubtaskEntity) {
        subtaskDao?.setDone(subtask.id, !subtask.isDone)
    }

    suspend fun addSubtask(habitId: Long, title: String) {
        val trimmed = title.trim()
        if (trimmed.isBlank()) return
        subtaskDao?.upsert(SubtaskEntity(habitId = habitId, title = trimmed))
    }

    suspend fun deleteSubtask(subtask: SubtaskEntity) {
        subtaskDao?.delete(subtask)
    }

    suspend fun deleteHabitPermanently(habit: HabitEntity) {
        habitDao.delete(habit) // Only called after the UI confirmation dialog
        syncService.deleteHabit(habit.id)
    }

    suspend fun reopenTask(habit: HabitEntity) {
        val updated = habit.copy(isCompleted = false, updatedAtEpochMillis = System.currentTimeMillis())
        habitDao.upsert(updated)
        syncService.pushHabit(updated)
    }

    suspend fun markRemembered(habit: HabitEntity, weatherContext: String? = null): Boolean {
        val now = System.currentTimeMillis()
        val responsesToday = todayResponseCount(habit.id)
        if (!habit.isOneOff) {
            if (responsesToday > 0 && habit.reminderTime2Minutes == null) return false
            if (responsesToday >= 2) return false
        }
        if (responsesToday > 0 && !habit.isOneOff) {
            val second = habit.reminderTime2Minutes
            val nowCal = java.util.Calendar.getInstance()
            val nowMinutes = nowCal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + nowCal.get(java.util.Calendar.MINUTE)
            if (second != null && nowMinutes < second) return false
            habitEventDao.insert(HabitEventEntity(habitId = habit.id, type = EventType.REMEMBERED, timestampEpochMillis = now, weatherContext = weatherContext))
            syncService.pushEvent(habit.id, EventType.REMEMBERED, now)
            return true
        }
        habitDao.incrementRemembered(habit.id, now)
        if (habit.isOneOff) {
            val latest = habitDao.getById(habit.id) ?: habit
            habitDao.upsert(latest.copy(isCompleted = true, updatedAtEpochMillis = now))
            syncService.pushHabit(latest.copy(isCompleted = true, updatedAtEpochMillis = now))
        }
        habitEventDao.insert(
            HabitEventEntity(habitId = habit.id, type = EventType.REMEMBERED, timestampEpochMillis = now, weatherContext = weatherContext)
        )
        logBehavioralOutcome(habit, wasMissed = false, snoozedCount = todaySnoozeCount(habit.id), weather = weatherContext, now = now)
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
            val nowCal = java.util.Calendar.getInstance()
            val nowMinutes = nowCal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + nowCal.get(java.util.Calendar.MINUTE)
            if (second != null && nowMinutes < second) return false
        }
        if (responsesToday == 0) habitDao.incrementForgotten(habit.id, now)
        habitEventDao.insert(
            HabitEventEntity(habitId = habit.id, type = EventType.FORGOTTEN, timestampEpochMillis = now, weatherContext = weatherContext)
        )
        logBehavioralOutcome(habit, wasMissed = true, snoozedCount = todaySnoozeCount(habit.id), weather = weatherContext, now = now)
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

    suspend fun recordSnoozed(habitId: Long) {
        val now = System.currentTimeMillis()
        habitEventDao.insert(
            HabitEventEntity(habitId = habitId, type = EventType.SNOOZED, timestampEpochMillis = now)
        )
        habitDao.getById(habitId)?.let { habit ->
            logBehavioralOutcome(habit, wasMissed = false, snoozedCount = 1, weather = null, now = now)
        }
    }

    private suspend fun logBehavioralOutcome(
        habit: HabitEntity,
        wasMissed: Boolean,
        snoozedCount: Int,
        weather: String?,
        now: Long
    ) {
        forgettingLogDao?.insert(
            ForgettingLogEntity(
                itemName = habit.name,
                category = habit.category,
                dayOfWeek = LocalDate.now().dayOfWeek.value,
                weatherCondition = weather ?: "Clear",
                wasSnoozedCount = snoozedCount,
                wasMissed = wasMissed,
                timestamp = now
            )
        )
    }

    private suspend fun todaySnoozeCount(habitId: Long): Int {
        val start = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        return habitEventDao.eventsSince(start).count { it.habitId == habitId && it.type == EventType.SNOOZED }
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

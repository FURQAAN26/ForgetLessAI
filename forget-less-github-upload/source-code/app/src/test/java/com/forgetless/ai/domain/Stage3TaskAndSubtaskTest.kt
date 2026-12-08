package com.forgetless.ai.domain

import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.local.dao.HabitEventDao
import com.forgetless.ai.data.local.dao.SubtaskDao
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.local.entity.SubtaskEntity
import com.forgetless.ai.data.remote.firebase.SyncService
import com.forgetless.ai.data.repository.HabitRepository
import com.forgetless.ai.domain.notification.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private class FakeSync3 : SyncService {
    override val isSignedIn = false
    override val currentUserEmail: String? = null
    override fun pushHabit(habit: HabitEntity) {}
    override fun deleteHabit(habitId: Long) {}
    override fun pushEvent(habitId: Long, type: EventType, atEpochMillis: Long) {}
    override fun startListeningForRemoteChanges() {}
    override fun signOut() {}
    override fun signInWithGoogleIdToken(idToken: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, "noop")
}

private class FakeHabitDao3 : HabitDao {
    val map = linkedMapOf<Long, HabitEntity>()
    private var nextId = 1L
    override fun observeActiveHabits(): Flow<List<HabitEntity>> = MutableStateFlow(map.values.filter { it.isActive })
    override fun observeAllHabits(): Flow<List<HabitEntity>> = MutableStateFlow(map.values.toList())
    override suspend fun getById(id: Long): HabitEntity? = map[id]
    override suspend fun getByDestination(destination: String) = map.values.filter { it.destination == destination }
    override suspend fun getByExternalEventId(externalEventId: String) = map.values.firstOrNull { it.externalEventId == externalEventId }
    override suspend fun upsert(habit: HabitEntity): Long {
        val id = if (habit.id == 0L) nextId++ else habit.id
        map[id] = habit.copy(id = id)
        return id
    }
    override suspend fun delete(habit: HabitEntity) { map.remove(habit.id) }
    override suspend fun softDelete(id: Long) { map[id] = map[id]!!.copy(isActive = false) }
    override suspend fun incrementRemembered(id: Long, atEpochMillis: Long) {
        map[id] = map[id]!!.let { it.copy(timesRemembered = it.timesRemembered + 1, lastUsedAtEpochMillis = atEpochMillis) }
    }
    override suspend fun incrementForgotten(id: Long, atEpochMillis: Long) {
        map[id] = map[id]!!.let { it.copy(timesForgotten = it.timesForgotten + 1, lastUsedAtEpochMillis = atEpochMillis) }
    }
    override suspend fun getAllOnce(): List<HabitEntity> = map.values.toList()
    override suspend fun deleteAll() { map.clear() }
}

private class FakeEventDao3 : HabitEventDao {
    val list = mutableListOf<HabitEventEntity>()
    override suspend fun insert(event: HabitEventEntity): Long { list.add(event); return list.size.toLong() }
    override fun observeEventsForHabit(habitId: Long): Flow<List<HabitEventEntity>> = MutableStateFlow(list.filter { it.habitId == habitId })
    override fun observeAllEvents(): Flow<List<HabitEventEntity>> = MutableStateFlow(list.toList())
    override suspend fun recentEventsForHabit(habitId: Long, limit: Int) = list.filter { it.habitId == habitId }.takeLast(limit)
    override suspend fun countResponsesSince(habitId: Long, sinceEpochMillis: Long): Int =
        list.count { it.habitId == habitId && it.timestampEpochMillis >= sinceEpochMillis && (it.type == EventType.REMEMBERED || it.type == EventType.FORGOTTEN) }
    override suspend fun eventsSince(sinceEpochMillis: Long) = list.filter { it.timestampEpochMillis >= sinceEpochMillis }
    override suspend fun getAllOnce(): List<HabitEventEntity> = list.toList()
    override suspend fun deleteAll() { list.clear() }
}

private class FakeSubtaskDao3 : SubtaskDao {
    val rows = mutableListOf<SubtaskEntity>()
    private var nextId = 1L
    override fun observeForHabit(habitId: Long): Flow<List<SubtaskEntity>> =
        MutableStateFlow(rows.filter { it.habitId == habitId })
    override fun observeAll(): Flow<List<SubtaskEntity>> = MutableStateFlow(rows.toList())
    override suspend fun upsert(subtask: SubtaskEntity): Long {
        val id = if (subtask.id == 0L) nextId++ else subtask.id
        rows.removeAll { it.id == id }
        rows.add(subtask.copy(id = id))
        return id
    }
    override suspend fun upsertAll(subtasks: List<SubtaskEntity>) {
        subtasks.forEach { upsert(it) }
    }
    override suspend fun setDone(id: Long, isDone: Boolean) {
        val idx = rows.indexOfFirst { it.id == id }
        if (idx >= 0) rows[idx] = rows[idx].copy(isDone = isDone)
    }
    override suspend fun delete(subtask: SubtaskEntity) { rows.removeAll { it.id == subtask.id } }
    override suspend fun deleteForHabit(habitId: Long) { rows.removeAll { it.habitId == habitId } }
    override suspend fun deleteAll() { rows.clear() }
}

class Stage3TaskAndSubtaskTest {

    @Test
    fun `one-off task schedules on due date and returns null once completed`() {
        val zone = ZoneId.of("UTC")
        val dueDate = LocalDate.of(2026, 12, 10)
        val dueMillis = dueDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val task = HabitEntity(
            id = 1,
            name = "Submit assignment",
            category = "Study",
            destination = "College",
            reminderTimeMinutes = 9 * 60,
            createdAtEpochMillis = 0L,
            isOneOff = true,
            dueAtEpochMillis = dueMillis,
            recurrenceType = "NONE"
        )
        val now = LocalDateTime.of(2026, 12, 5, 10, 0)
        val trigger = ReminderScheduler.computeNextTrigger(task, after = now, zone = zone)
        assertEquals(LocalDateTime.of(2026, 12, 10, 9, 0), trigger)

        val completedTrigger = ReminderScheduler.computeNextTrigger(task.copy(isCompleted = true), after = now, zone = zone)
        assertNull(completedTrigger)
    }

    @Test
    fun `monthly recurrence clamps 31st to February length`() {
        val zone = ZoneId.of("UTC")
        val anchorMillis = LocalDate.of(2026, 1, 31).atStartOfDay(zone).toInstant().toEpochMilli()
        val habit = HabitEntity(
            id = 2,
            name = "Pay rent",
            category = "Finance",
            destination = "Home",
            reminderTimeMinutes = 10 * 60,
            createdAtEpochMillis = anchorMillis,
            dueAtEpochMillis = anchorMillis,
            recurrenceType = "MONTHLY"
        )
        val now = LocalDateTime.of(2026, 2, 1, 8, 0)
        val next = ReminderScheduler.computeNextTrigger(habit, after = now, zone = zone)
        assertEquals(LocalDateTime.of(2026, 2, 28, 10, 0), next)
    }

    @Test
    fun `saveHabitWithSubtasks and toggleSubtask persist correctly`() = runBlocking {
        val habitDao = FakeHabitDao3()
        val eventDao = FakeEventDao3()
        val subtaskDao = FakeSubtaskDao3()
        val repo = HabitRepository(habitDao, eventDao, FakeSync3(), subtaskDao)

        val id = repo.saveHabitWithSubtasks(
            HabitEntity(
                name = "Pack gym bag",
                category = "Health",
                destination = "Gym",
                createdAtEpochMillis = 100L,
                isOneOff = true
            ),
            listOf(
                SubtaskEntity(habitId = 0, title = "Water bottle"),
                SubtaskEntity(habitId = 0, title = "Towel")
            )
        )

        val savedSubs = repo.observeAllSubtasks().first()
        assertEquals(2, savedSubs.size)
        assertEquals(id, savedSubs[0].habitId)
        assertFalse(savedSubs[0].isDone)

        repo.toggleSubtask(savedSubs[0])
        assertTrue(subtaskDao.rows.first { it.id == savedSubs[0].id }.isDone)
    }

    @Test
    fun `marking one-off task remembered completes it and snooze logs event`() = runBlocking {
        val habitDao = FakeHabitDao3()
        val eventDao = FakeEventDao3()
        val subtaskDao = FakeSubtaskDao3()
        val repo = HabitRepository(habitDao, eventDao, FakeSync3(), subtaskDao)

        val id = repo.saveHabit(
            HabitEntity(
                name = "Renew transit pass",
                category = "Errands",
                destination = "Station",
                createdAtEpochMillis = 100L,
                isOneOff = true
            )
        )
        val saved = repo.getHabit(id)!!
        repo.recordSnoozed(id)
        assertEquals(1, eventDao.list.count { it.type == EventType.SNOOZED })

        assertTrue(repo.markRemembered(saved))
        assertTrue(repo.getHabit(id)!!.isCompleted)
    }
}

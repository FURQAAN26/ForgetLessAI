package com.forgetless.ai

import com.forgetless.ai.data.local.dao.HabitDao
import com.forgetless.ai.data.local.dao.HabitEventDao
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.remote.firebase.SyncService
import com.forgetless.ai.data.repository.HabitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** No-op fake: verifies repository logic without touching real Firebase/Android. */
private class FakeSyncService : SyncService {
    override val isSignedIn = false
    override val currentUserEmail: String? = null
    override fun pushHabit(habit: HabitEntity) {}
    override fun deleteHabit(habitId: Long) {}
    override fun pushEvent(habitId: Long, type: EventType, atEpochMillis: Long) {}
    override fun startListeningForRemoteChanges() {}
    override fun signOut() {}
    override fun signInWithGoogleIdToken(idToken: String, onResult: (Boolean, String?) -> Unit) {
        onResult(false, "Not supported in tests")
    }
}

/** A minimal in-memory fake so this test doesn't need Room/Android at all. */
private class FakeHabitDao : HabitDao {
    val table = mutableMapOf<Long, HabitEntity>()
    private var nextId = 1L
    override fun observeActiveHabits(): Flow<List<HabitEntity>> = MutableStateFlow(table.values.filter { it.isActive }.toList())
    override fun observeAllHabits(): Flow<List<HabitEntity>> = MutableStateFlow(table.values.toList())
    override suspend fun getById(id: Long): HabitEntity? = table[id]
    override suspend fun getByDestination(destination: String) = table.values.filter { it.destination == destination }
    override suspend fun getByExternalEventId(externalEventId: String) = table.values.firstOrNull { it.externalEventId == externalEventId }
    override suspend fun upsert(habit: HabitEntity): Long {
        val id = if (habit.id == 0L) nextId++ else habit.id
        table[id] = habit.copy(id = id)
        return id
    }
    override suspend fun delete(habit: HabitEntity) { table.remove(habit.id) }
    override suspend fun softDelete(id: Long) { table[id] = table[id]!!.copy(isActive = false) }
    override suspend fun incrementRemembered(id: Long, atEpochMillis: Long) {
        table[id] = table[id]!!.let { it.copy(timesRemembered = it.timesRemembered + 1, lastUsedAtEpochMillis = atEpochMillis) }
    }
    override suspend fun incrementForgotten(id: Long, atEpochMillis: Long) {
        table[id] = table[id]!!.let { it.copy(timesForgotten = it.timesForgotten + 1, lastUsedAtEpochMillis = atEpochMillis) }
    }
    override suspend fun getAllOnce(): List<HabitEntity> = table.values.toList()
    override suspend fun deleteAll() { table.clear() }
}

private class FakeHabitEventDao : HabitEventDao {
    val events = mutableListOf<HabitEventEntity>()
    override suspend fun insert(event: HabitEventEntity): Long { events.add(event); return events.size.toLong() }
    override fun observeEventsForHabit(habitId: Long): Flow<List<HabitEventEntity>> = MutableStateFlow(events.filter { it.habitId == habitId })
    override fun observeAllEvents(): Flow<List<HabitEventEntity>> = MutableStateFlow(events.toList())
    override suspend fun recentEventsForHabit(habitId: Long, limit: Int) = events.filter { it.habitId == habitId }.takeLast(limit)
    override suspend fun countResponsesSince(habitId: Long, sinceEpochMillis: Long): Int =
        events.count { it.habitId == habitId && it.timestampEpochMillis >= sinceEpochMillis && (it.type == EventType.REMEMBERED || it.type == EventType.FORGOTTEN) }
    override suspend fun eventsSince(sinceEpochMillis: Long) = events.filter { it.timestampEpochMillis >= sinceEpochMillis }
    override suspend fun getAllOnce(): List<HabitEventEntity> = events.toList()
    override suspend fun deleteAll() { events.clear() }
}

class HabitRepositoryTest {

    @Test
    fun `markForgotten increments forgotten count and logs an event`() = runBlocking {
        val habitDao = FakeHabitDao()
        val eventDao = FakeHabitEventDao()
        val sync = FakeSyncService()
        val repo = HabitRepository(habitDao, eventDao, sync)

        val id = repo.saveHabit(
            HabitEntity(name = "ID card", category = "Docs", destination = "College", createdAtEpochMillis = 0L)
        )
        val habit = repo.getHabit(id)!!

        repo.markForgotten(habit)

        val updated = repo.getHabit(id)!!
        assertEquals(1, updated.timesForgotten)
        assertEquals(1, eventDao.events.count { it.type == EventType.FORGOTTEN })
    }

    @Test
    fun `markRemembered increments remembered count`() = runBlocking {
        val habitDao = FakeHabitDao()
        val eventDao = FakeHabitEventDao()
        val sync = FakeSyncService()
        val repo = HabitRepository(habitDao, eventDao, sync)

        val id = repo.saveHabit(
            HabitEntity(name = "Umbrella", category = "Weather", destination = "College", createdAtEpochMillis = 0L)
        )
        repo.markRemembered(repo.getHabit(id)!!)

        assertEquals(1, repo.getHabit(id)!!.timesRemembered)
    }
}

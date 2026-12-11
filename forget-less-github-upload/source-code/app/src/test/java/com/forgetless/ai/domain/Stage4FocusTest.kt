package com.forgetless.ai.domain

import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.domain.focus.FocusRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage4FocusTest {

    @Test
    fun `calculateXp awards zero when incomplete or under minimum duration`() {
        assertEquals(0, FocusRules.calculateXp(focusMinutes = 25, completed = false))
        assertEquals(0, FocusRules.calculateXp(focusMinutes = 4, completed = true))
    }

    @Test
    fun `calculateXp scales with duration and caps at max`() {
        assertEquals(55, FocusRules.calculateXp(focusMinutes = 25, completed = true))
        assertEquals(FocusRules.MAX_SESSION_XP, FocusRules.calculateXp(focusMinutes = 120, completed = true))
    }

    @Test
    fun `summarize aggregates today minutes, total sessions, and focus XP`() {
        val startOfToday = 1_000_000L
        val sessions = listOf(
            FocusSessionEntity(
                id = 1,
                taskTitle = "Math",
                focusMinutes = 25,
                breakMinutes = 5,
                startedAtEpochMillis = startOfToday - 100_000L,
                completedAtEpochMillis = startOfToday - 50_000L,
                wasCompleted = true,
                xpEarned = 55
            ),
            FocusSessionEntity(
                id = 2,
                taskTitle = "Coding",
                focusMinutes = 45,
                breakMinutes = 10,
                startedAtEpochMillis = startOfToday + 1_000L,
                completedAtEpochMillis = startOfToday + 5_000L,
                wasCompleted = true,
                xpEarned = 95
            ),
            FocusSessionEntity(
                id = 3,
                taskTitle = "Cancelled",
                focusMinutes = 15,
                breakMinutes = 5,
                startedAtEpochMillis = startOfToday + 6_000L,
                completedAtEpochMillis = startOfToday + 7_000L,
                wasCompleted = false,
                xpEarned = 0
            )
        )

        val summary = FocusRules.summarize(sessions, startOfToday)
        assertEquals(2, summary.completedSessions)
        assertEquals(70, summary.totalFocusMinutes)
        assertEquals(45, summary.todayFocusMinutes)
        assertEquals(150, summary.totalFocusXp)
    }

    @Test
    fun `isLongBreakDue triggers every configured cycle interval`() {
        assertFalse(FocusRules.isLongBreakDue(completedFocusInCycle = 0, longBreakInterval = 4))
        assertFalse(FocusRules.isLongBreakDue(completedFocusInCycle = 3, longBreakInterval = 4))
        assertTrue(FocusRules.isLongBreakDue(completedFocusInCycle = 4, longBreakInterval = 4))
        assertTrue(FocusRules.isLongBreakDue(completedFocusInCycle = 8, longBreakInterval = 4))
    }

    @Test
    fun `countPomodorosByHabit and category breakdown exclude interrupted sessions`() {
        val habitA = HabitEntity(id = 10L, name = "OS Notes", category = "College", destination = "", createdAtEpochMillis = 1L)
        val habitB = HabitEntity(id = 11L, name = "LeetCode", category = "Study", destination = "", createdAtEpochMillis = 1L)
        val now = 1_700_000_000_000L
        val sessions = listOf(
            FocusSessionEntity(1, habitId = 10L, taskTitle = "OS Notes", focusMinutes = 25, breakMinutes = 5, startedAtEpochMillis = now - 2000L, completedAtEpochMillis = now - 1000L, wasCompleted = true, xpEarned = 55),
            FocusSessionEntity(2, habitId = 10L, taskTitle = "OS Notes", focusMinutes = 25, breakMinutes = 5, startedAtEpochMillis = now - 500L, completedAtEpochMillis = now, wasCompleted = true, xpEarned = 55),
            FocusSessionEntity(3, habitId = 11L, taskTitle = "LeetCode", focusMinutes = 45, breakMinutes = 5, startedAtEpochMillis = now - 500L, completedAtEpochMillis = now, wasCompleted = false, xpEarned = 0)
        )

        val counts = FocusRules.countPomodorosByHabit(sessions)
        assertEquals(2, counts[10L])
        assertEquals(null, counts[11L])

        val categories = FocusRules.categoryFocusBreakdown(sessions, listOf(habitA, habitB))
        assertEquals(1, categories.size)
        assertEquals("College", categories.first().category)
        assertEquals(50, categories.first().minutes)

        val bars = FocusRules.dailyFocusBreakdown(sessions, nowMillis = now, days = 7)
        assertEquals(7, bars.size)
        assertEquals(50, bars.last().minutes)
        assertEquals(1, FocusRules.forestStageFor(1).stageIndex)
        assertEquals(3, FocusRules.forestStageFor(6).stageIndex)
    }
}

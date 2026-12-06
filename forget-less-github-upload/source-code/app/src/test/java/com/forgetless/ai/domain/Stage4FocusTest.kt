package com.forgetless.ai.domain

import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.domain.focus.FocusRules
import org.junit.Assert.assertEquals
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
}

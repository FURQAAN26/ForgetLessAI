package com.forgetless.ai.domain

import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.domain.gamification.GamificationEvaluator
import com.forgetless.ai.domain.risk.RiskEngine
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class Stage5GamificationAndRiskTest {

    @Test
    fun `evaluator computes streaks, bonuses, focus XP, and achievements`() {
        val zone = ZoneId.of("UTC")
        val day1 = LocalDate.of(2026, 12, 3)
        val day2 = LocalDate.of(2026, 12, 4)
        val day3 = LocalDate.of(2026, 12, 5)

        fun ts(d: LocalDate, hour: Int) = d.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

        val habit = HabitEntity(
            id = 1,
            name = "ID Card",
            category = "Study",
            destination = "College",
            reminderTimeMinutes = 9 * 60,
            timesRemembered = 3,
            timesForgotten = 3,
            createdAtEpochMillis = ts(day1, 0)
        )
        val events = listOf(
            HabitEventEntity(habitId = 1, type = EventType.REMINDER_SENT, timestampEpochMillis = ts(day1, 8)),
            HabitEventEntity(habitId = 1, type = EventType.REMEMBERED, timestampEpochMillis = ts(day1, 9)),
            HabitEventEntity(habitId = 1, type = EventType.REMEMBERED, timestampEpochMillis = ts(day2, 9)),
            HabitEventEntity(habitId = 1, type = EventType.REMEMBERED, timestampEpochMillis = ts(day3, 9))
        )
        val focusSessions = listOf(
            FocusSessionEntity(
                id = 1,
                habitId = 1,
                taskTitle = "ID Card",
                focusMinutes = 30,
                breakMinutes = 5,
                startedAtEpochMillis = ts(day3, 10),
                completedAtEpochMillis = ts(day3, 10),
                wasCompleted = true,
                xpEarned = 65
            )
        )

        val summary = GamificationEvaluator.evaluate(
            habits = listOf(habit),
            events = events,
            focusSessions = focusSessions,
            today = day3,
            zone = zone
        )

        assertEquals(3, summary.currentStreak)
        assertEquals(3, summary.bestStreak)
        // Day 1: 10 + 5(reminder) + 5(prepared) = 20
        // Day 2: 10 + 5(prepared) = 15
        // Day 3: 10 + 5(prepared) + 15(3-day streak) = 30
        // Focus: +65 => Total = 130
        assertEquals(130, summary.totalXp)
        assertTrue(summary.achievements.first { it.id == "first_remember" }.unlocked)
        assertTrue(summary.achievements.first { it.id == "first_focus" }.unlocked)
        assertTrue(summary.achievements.first { it.id == "streak_3" }.unlocked)
        assertTrue(summary.achievements.first { it.id == "comeback" }.unlocked)
        assertFalse(summary.achievements.first { it.id == "streak_7" }.unlocked)
    }

    @Test
    fun `risk engine prioritizes urgent deadlines and suggests action`() {
        val engine = RiskEngine()
        val now = 1_000_000_000L
        val urgentTask = HabitEntity(
            id = 5,
            name = "Submit project report",
            category = "Study",
            importance = ImportanceLevel.HIGH,
            destination = "College",
            dueAtEpochMillis = now + 2 * 3_600_000L, // 2 hours left
            createdAtEpochMillis = 0L,
            isOneOff = true
        )
        val noDeadlineHabit = HabitEntity(
            id = 6,
            name = "Water bottle",
            category = "Health",
            importance = ImportanceLevel.MEDIUM,
            destination = "Gym",
            createdAtEpochMillis = 0L
        )

        val urgentResult = engine.evaluate(
            habit = urgentTask,
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = true,
            isRainForecast = false,
            alreadyCheckedToday = false,
            nowEpochMillis = now,
            focusSessionsForHabit = 0
        )
        val normalResult = engine.evaluate(
            habit = noDeadlineHabit,
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = false,
            isRainForecast = false,
            alreadyCheckedToday = false,
            nowEpochMillis = now,
            focusSessionsForHabit = 1
        )

        assertTrue(urgentResult.priorityScore > normalResult.priorityScore)
        assertTrue(urgentResult.reasons.any { it.contains("6 hours") })
        assertTrue(urgentResult.suggestedAction.contains("Focus"))
        assertTrue(normalResult.reasons.any { it.contains("Focus Mode") })
    }
}

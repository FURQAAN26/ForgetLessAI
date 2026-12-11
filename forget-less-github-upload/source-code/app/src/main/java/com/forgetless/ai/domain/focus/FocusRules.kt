package com.forgetless.ai.domain.focus

import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class FocusStatsSummary(
    val completedSessions: Int,
    val totalFocusMinutes: Int,
    val todayFocusMinutes: Int,
    val totalFocusXp: Int
)

data class DailyFocusBar(
    val label: String,
    val minutes: Int,
    val completedSessions: Int
)

data class CategoryFocusStat(
    val category: String,
    val minutes: Int,
    val sessions: Int
)

data class ForestStage(
    val title: String,
    val subtitle: String,
    val stageIndex: Int,
    val nextMilestoneSessions: Int
)

/**
 * Pure-Kotlin rules for Focus Mode XP calculation, Pomodoro cycle cadence,
 * Focus To-Do style analytics, and virtual Focus Forest progression.
 */
object FocusRules {
    const val MIN_XP_DURATION_MINUTES = 5
    const val XP_PER_MINUTE = 2
    const val COMPLETION_BONUS_XP = 5
    const val MAX_SESSION_XP = 150

    fun calculateXp(focusMinutes: Int, completed: Boolean): Int {
        if (!completed || focusMinutes < MIN_XP_DURATION_MINUTES) return 0
        return (focusMinutes * XP_PER_MINUTE + COMPLETION_BONUS_XP).coerceAtMost(MAX_SESSION_XP)
    }

    fun summarize(sessions: List<FocusSessionEntity>, startOfTodayEpochMillis: Long): FocusStatsSummary {
        val completed = sessions.filter { it.wasCompleted }
        val totalMin = completed.sumOf { it.focusMinutes }
        val todayMin = completed.filter { it.completedAtEpochMillis >= startOfTodayEpochMillis }
            .sumOf { it.focusMinutes }
        val totalXp = completed.sumOf { it.xpEarned }
        return FocusStatsSummary(
            completedSessions = completed.size,
            totalFocusMinutes = totalMin,
            todayFocusMinutes = todayMin,
            totalFocusXp = totalXp
        )
    }

    fun isLongBreakDue(completedFocusInCycle: Int, longBreakInterval: Int): Boolean {
        val safeInterval = longBreakInterval.coerceAtLeast(2)
        return completedFocusInCycle > 0 && completedFocusInCycle % safeInterval == 0
    }

    fun countPomodorosByHabit(sessions: List<FocusSessionEntity>): Map<Long, Int> {
        return sessions.asSequence()
            .filter { it.wasCompleted && it.habitId != null }
            .groupingBy { it.habitId!! }
            .eachCount()
    }

    fun dailyFocusBreakdown(
        sessions: List<FocusSessionEntity>,
        nowMillis: Long,
        days: Int = 7
    ): List<DailyFocusBar> {
        val completed = sessions.filter { it.wasCompleted }
        val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val bars = mutableListOf<DailyFocusBar>()
        val baseCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -(days - 1))
        }
        repeat(days) {
            val start = baseCal.timeInMillis
            val end = start + 86_400_000L
            val daySessions = completed.filter {
                it.completedAtEpochMillis in start until end
            }
            bars += DailyFocusBar(
                label = dayFmt.format(Date(start)),
                minutes = daySessions.sumOf { it.focusMinutes },
                completedSessions = daySessions.size
            )
            baseCal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return bars
    }

    fun categoryFocusBreakdown(
        sessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>
    ): List<CategoryFocusStat> {
        val byId = habits.associateBy { it.id }
        return sessions.asSequence()
            .filter { it.wasCompleted }
            .groupBy { session ->
                session.habitId?.let { byId[it]?.category }?.takeIf { it.isNotBlank() } ?: "Deep Work"
            }
            .map { (cat, list) ->
                CategoryFocusStat(
                    category = cat,
                    minutes = list.sumOf { it.focusMinutes },
                    sessions = list.size
                )
            }
            .sortedByDescending { it.minutes }
    }

    fun forestStageFor(totalCompletedSessions: Int): ForestStage {
        val count = totalCompletedSessions.coerceAtLeast(0)
        return when {
            count < 2 -> ForestStage("Seedling", "Complete 2 Pomodoros to sprout a Sapling", 1, 2)
            count < 5 -> ForestStage("Young Sapling", "Complete 5 Pomodoros to grow a Pine Tree", 2, 5)
            count < 12 -> ForestStage("Evergreen Pine", "Complete 12 Pomodoros for a Cyber Grove", 3, 12)
            count < 25 -> ForestStage("Cyber Grove", "Complete 25 Pomodoros for a Crystal Canopy", 4, 25)
            else -> ForestStage("Crystal Canopy", "Master focus garden unlocked ($count sessions)", 5, count)
        }
    }
}

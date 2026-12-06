package com.forgetless.ai.domain.focus

import com.forgetless.ai.data.local.entity.FocusSessionEntity

data class FocusStatsSummary(
    val completedSessions: Int,
    val totalFocusMinutes: Int,
    val todayFocusMinutes: Int,
    val totalFocusXp: Int
)

/**
 * Pure-Kotlin rules for Focus Mode XP calculation and summary statistics.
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
}

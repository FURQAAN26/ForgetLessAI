package com.forgetless.ai.domain.risk

import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.domain.model.Importance

enum class RiskCategory { LOW, MODERATE, HIGH, VERY_HIGH }

data class RiskResult(
    val habitId: Long,
    val habitName: String,
    val score: Int,
    val category: RiskCategory,
    val reasons: List<String>,
    val isLowConfidence: Boolean,
    val suggestedAction: String = "",
    val priorityScore: Int = score
)

// Compatibility adapter used by the UI. The core occurrence scoring model lives in OccurrenceRiskEngine.
class RiskEngine {
    fun evaluate(
        habit: HabitEntity,
        recentEvents: List<HabitEventEntity>,
        isHeadingToMatchingDestination: Boolean,
        isRainForecast: Boolean,
        alreadyCheckedToday: Boolean,
        nowEpochMillis: Long = System.currentTimeMillis(),
        focusSessionsForHabit: Int = 0
    ): RiskResult {
        // Collapse multiple reminder responses on the same calendar day into one scheduled
        // occurrence. A second reminder must never make one forgotten day count twice.
        var outcomes = recentEvents
            .filter { it.type == EventType.FORGOTTEN || it.type == EventType.REMEMBERED }
            .sortedBy { it.timestampEpochMillis }
            .groupBy { event ->
                val c = java.util.Calendar.getInstance().apply { timeInMillis = event.timestampEpochMillis }
                "${c.get(java.util.Calendar.YEAR)}-${c.get(java.util.Calendar.DAY_OF_YEAR)}"
            }
            .values
            .map { dayEvents ->
                if (dayEvents.any { it.type == EventType.FORGOTTEN }) Outcome.FORGOTTEN else Outcome.REMEMBERED
            }
            .takeLast(OccurrenceRiskEngine.WINDOW)

        // Older installs may have counters but no event log yet. Keep the risk screen useful
        // during migration instead of pretending there is no history.
        if (outcomes.isEmpty() && (habit.timesRemembered + habit.timesForgotten) > 0) {
            outcomes = (List(habit.timesForgotten) { Outcome.FORGOTTEN } +
                List(habit.timesRemembered) { Outcome.REMEMBERED })
                .takeLast(OccurrenceRiskEngine.WINDOW)
        }
        val importance = when (habit.importance) {
            ImportanceLevel.LOW -> Importance.LOW
            ImportanceLevel.MEDIUM -> Importance.NORMAL
            ImportanceLevel.HIGH -> Importance.HIGH
            ImportanceLevel.CRITICAL -> Importance.CRITICAL
        }
        val days = Integer.bitCount(habit.scheduledDaysMask).coerceAtLeast(1)
        val result = OccurrenceRiskEngine.evaluate(
            RiskInput(habit.name, importance, days, outcomes)
        )

        var score = result.score
        val extraReasons = mutableListOf<String>()

        // Deadline urgency adjustment for pending items with deadlines
        val dueAt = habit.dueAtEpochMillis
        var deadlineUrgencyBonus = 0
        if (!habit.isCompleted && dueAt != null) {
            val hoursRemaining = (dueAt - nowEpochMillis) / 3_600_000.0
            when {
                hoursRemaining < 0 -> {
                    score += 20
                    deadlineUrgencyBonus = 25
                    extraReasons.add("Deadline has passed — needs immediate attention.")
                }
                hoursRemaining <= 6.0 -> {
                    score += 15
                    deadlineUrgencyBonus = 20
                    extraReasons.add("Due within 6 hours — high priority.")
                }
                hoursRemaining <= 24.0 -> {
                    score += 10
                    deadlineUrgencyBonus = 12
                    extraReasons.add("Due within 24 hours.")
                }
            }
        }

        if (focusSessionsForHabit > 0) {
            score -= 5
            extraReasons.add("Recent Focus Mode session reinforces recall.")
        }

        if (alreadyCheckedToday) {
            score -= 30
        }

        val adjustedScore = score.coerceIn(0, 100)
        val adjustedLevel = OccurrenceRiskEngine.levelFor(adjustedScore)

        val adjustedReasons = buildList {
            addAll(extraReasons)
            addAll(result.reasons)
            if (isHeadingToMatchingDestination) add("Matches today's usual context: ${habit.destination}.")
            if (isRainForecast && isWeatherRelevant(habit)) add("Rain is forecast — keep this ready before leaving.")
            if (alreadyCheckedToday) add("Already checked today.")
        }.distinct().take(5)

        val suggestion = buildSuggestion(
            habit = habit,
            level = adjustedLevel,
            consecutiveForgotten = result.consecutiveForgotten,
            isRainRelevant = isRainForecast && isWeatherRelevant(habit),
            alreadyCheckedToday = alreadyCheckedToday,
            dueAtEpochMillis = dueAt,
            nowEpochMillis = nowEpochMillis
        )

        val importanceWeight = when (habit.importance) {
            ImportanceLevel.CRITICAL -> 15
            ImportanceLevel.HIGH -> 8
            ImportanceLevel.MEDIUM -> 0
            ImportanceLevel.LOW -> -5
        }
        val priorityScore = (adjustedScore + deadlineUrgencyBonus + importanceWeight).coerceAtLeast(0)

        return RiskResult(
            habitId = habit.id,
            habitName = habit.name,
            score = adjustedScore,
            category = when (adjustedLevel) {
                RiskLevel.LOW -> RiskCategory.LOW
                RiskLevel.MEDIUM -> RiskCategory.MODERATE
                RiskLevel.HIGH -> RiskCategory.HIGH
                RiskLevel.CRITICAL -> RiskCategory.VERY_HIGH
            },
            reasons = adjustedReasons,
            isLowConfidence = result.lowConfidence,
            suggestedAction = suggestion,
            priorityScore = priorityScore
        )
    }

    private fun buildSuggestion(
        habit: HabitEntity,
        level: RiskLevel,
        consecutiveForgotten: Int,
        isRainRelevant: Boolean,
        alreadyCheckedToday: Boolean,
        dueAtEpochMillis: Long?,
        nowEpochMillis: Long
    ): String {
        if (alreadyCheckedToday) return "Already logged today — no extra reminder needed."
        if (!habit.isCompleted && dueAtEpochMillis != null) {
            val hoursLeft = (dueAtEpochMillis - nowEpochMillis) / 3_600_000.0
            if (hoursLeft < 0) return "Overdue: complete now or reschedule in Habits."
            if (hoursLeft <= 6.0) return "Start a 25m Focus session on \"${habit.name}\" to finish before the deadline."
        }
        if (isRainRelevant) return "Place \"${habit.name}\" near your doorway or bag ahead of rain."
        if (consecutiveForgotten >= 3 && habit.reminderTime2Minutes == null) {
            return "Forgotten $consecutiveForgotten times in a row — add a 2nd reminder 15 min before leaving."
        }
        if (level == RiskLevel.CRITICAL || level == RiskLevel.HIGH) {
            return "High risk: keep High/Critical alarm enabled so it bypasses silent mode."
        }
        return "On track — keep your scheduled reminder active."
    }

    private fun isWeatherRelevant(habit: HabitEntity): Boolean {
        val text = (habit.name + " " + habit.category).lowercase()
        return listOf("umbrella", "raincoat", "jacket", "coat", "boots", "cap", "sunscreen").any(text::contains)
    }
}

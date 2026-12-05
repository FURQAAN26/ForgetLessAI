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
    val isLowConfidence: Boolean
)

// Compatibility adapter used by the UI. The actual scoring model lives in OccurrenceRiskEngine.
class RiskEngine {
    fun evaluate(
        habit: HabitEntity,
        recentEvents: List<HabitEventEntity>,
        isHeadingToMatchingDestination: Boolean,
        isRainForecast: Boolean,
        alreadyCheckedToday: Boolean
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
        val adjustedScore = if (alreadyCheckedToday) (result.score - 30).coerceAtLeast(0) else result.score
        val adjustedLevel = OccurrenceRiskEngine.levelFor(adjustedScore)
        val adjustedReasons = buildList {
            addAll(result.reasons)
            if (isHeadingToMatchingDestination) add("This item matches your usual context: ${habit.destination}.")
            if (isRainForecast && isWeatherRelevant(habit)) add("Rain may make this item more relevant today.")
            if (alreadyCheckedToday) add("Already checked today.")
        }.take(5)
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
            isLowConfidence = result.lowConfidence
        )
    }

    private fun isWeatherRelevant(habit: HabitEntity): Boolean {
        val text = (habit.name + " " + habit.category).lowercase()
        return listOf("umbrella", "raincoat", "jacket", "coat", "boots", "cap", "sunscreen").any(text::contains)
    }
}

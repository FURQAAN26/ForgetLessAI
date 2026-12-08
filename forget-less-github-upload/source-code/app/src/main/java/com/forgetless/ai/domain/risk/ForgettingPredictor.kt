package com.forgetless.ai.domain.risk

import com.forgetless.ai.data.local.entity.ForgettingLogEntity
import java.time.DayOfWeek

data class PredictorInput(
    val itemName: String,
    val category: String,
    val targetDayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val reminderMinutes: Int?,
    val weatherCondition: String?,
    val logs: List<ForgettingLogEntity>
)

data class PredictorOutput(
    val forgettingRiskScore: Double, // 0.0 to 1.0
    val shouldEscalate: Boolean,
    val escalationWarning: String?,
    val leadTimeMinutes: Int
)

/**
 * Modular prediction boundary so an on-device TFLite/ML model can replace
 * [HistoricalRiskPredictor] later without changing Room schemas or UI code.
 */
interface ForgettingPredictor {
    fun predict(input: PredictorInput): PredictorOutput
}

class HistoricalRiskPredictor : ForgettingPredictor {

    override fun predict(input: PredictorInput): PredictorOutput {
        val itemLogs = input.logs.filter {
            it.itemName.equals(input.itemName, ignoreCase = true)
        }
        if (itemLogs.isEmpty()) {
            return PredictorOutput(
                forgettingRiskScore = 0.15,
                shouldEscalate = false,
                escalationWarning = null,
                leadTimeMinutes = 0
            )
        }

        val total = itemLogs.size.toDouble()
        val missedCount = itemLogs.count { it.wasMissed }.toDouble()
        val baseMissRate = (missedCount + 0.5) / (total + 2.0) // smoothed prior

        val sameDayLogs = itemLogs.filter { it.dayOfWeek == input.targetDayOfWeek }
        val sameDayMissRate = if (sameDayLogs.isNotEmpty()) {
            sameDayLogs.count { it.wasMissed }.toDouble() / sameDayLogs.size.toDouble()
        } else {
            baseMissRate
        }

        val avgSnoozes = itemLogs.sumOf { it.wasSnoozedCount }.toDouble() / total
        val snoozePenalty = (avgSnoozes * 0.08).coerceAtMost(0.18)

        val isRushHour = input.reminderMinutes?.let { mins ->
            mins in (7 * 60)..(10 * 60) || mins in (17 * 60)..(20 * 60)
        } ?: false
        val rushHourBoost = if (isRushHour) 0.08 else 0.0

        val weatherBoost = if (!input.weatherCondition.isNullOrBlank() &&
            input.weatherCondition.equals("rain", ignoreCase = true) &&
            itemLogs.any { it.wasMissed && it.weatherCondition.equals("rain", ignoreCase = true) }
        ) 0.06 else 0.0

        val score = (0.50 * baseMissRate + 0.35 * sameDayMissRate + snoozePenalty + rushHourBoost + weatherBoost)
            .coerceIn(0.0, 1.0)

        val escalate = score >= ESCALATION_THRESHOLD
        val dayName = DayOfWeek.of(input.targetDayOfWeek.coerceIn(1, 7))
            .name.lowercase().replaceFirstChar { it.uppercase() }

        val warning = if (escalate) {
            "You usually forget ${input.itemName} on ${dayName}s — double-check your bag before leaving!"
        } else null

        return PredictorOutput(
            forgettingRiskScore = score,
            shouldEscalate = escalate,
            escalationWarning = warning,
            leadTimeMinutes = if (escalate) ESCALATION_LEAD_MINUTES else 0
        )
    }

    companion object {
        const val ESCALATION_THRESHOLD = 0.65
        const val ESCALATION_LEAD_MINUTES = 15
    }
}

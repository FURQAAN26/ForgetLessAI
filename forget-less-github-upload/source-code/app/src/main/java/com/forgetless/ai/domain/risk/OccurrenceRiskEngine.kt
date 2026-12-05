package com.forgetless.ai.domain.risk

import com.forgetless.ai.domain.model.Importance
import kotlin.math.roundToInt

enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }
enum class Trend { WORSENING, STEADY, IMPROVING, NOT_ENOUGH_DATA }
enum class Outcome { REMEMBERED, FORGOTTEN }

data class RiskInput(
    val habitName: String,
    val importance: Importance,
    val scheduledDaysPerWeek: Int,
    /** Resolved scheduled occurrences, OLDEST first. MISSED (unanswered) days are excluded by the caller. */
    val outcomes: List<Outcome>
)

data class OccurrenceRisk(
    val score: Int,                 // 0-100, an explainable ESTIMATE from the user's own history
    val level: RiskLevel,
    val observations: Int,          // size of the window actually used (max 20)
    val forgotten: Int,             // forgotten within that window
    val forgetRatePercent: Int,
    val recentObservations: Int,    // size of the "recent" window (max 5)
    val recentForgotten: Int,
    val consecutiveForgotten: Int,
    val trend: Trend,
    val lowConfidence: Boolean,
    val reasons: List<String>
)

/**
 * Transparent, testable risk model. No ML, no hidden state - a pure function of the history.
 *
 *   overall  = smoothed forget-rate over the last 20 occurrences
 *   recent   = smoothed forget-rate over the last 5 occurrences
 *   score    = 55% overall + 45% recent  (recent behaviour pulls the score strongly)
 *              + up to +10 for a run of consecutive forgotten days
 *              + importance (CRITICAL +8, HIGH +4, NORMAL 0, LOW -4)
 *              + 2 for habits scheduled 5+ days/week that are forgotten at least half the time
 *   level    = <25 LOW, <50 MEDIUM, <75 HIGH, else CRITICAL
 *
 * "Smoothed" = a gentle prior (25% forgetting, worth 2 observations; 1 for the recent window) so one
 * bad day with no history doesn't look like a crisis. With little data the level is also capped
 * (<3 observations: at most MEDIUM, <5: at most HIGH), and the result says so.
 * Improvement over time shows up because the recent window is weighted heavily: someone who forgot
 * 15 of the first 15 and then remembered 5 in a row drops out of the CRITICAL band.
 */
object OccurrenceRiskEngine {
    const val WINDOW = 20
    const val RECENT = 5
    private const val PRIOR_RATE = 0.25
    private const val PRIOR_WEIGHT_OVERALL = 2.0
    private const val PRIOR_WEIGHT_RECENT = 1.0

    fun evaluate(input: RiskInput): OccurrenceRisk {
        val window = input.outcomes.takeLast(WINDOW)
        val n = window.size
        if (n == 0) {
            return OccurrenceRisk(
                score = 10, level = RiskLevel.LOW, observations = 0, forgotten = 0, forgetRatePercent = 0,
                recentObservations = 0, recentForgotten = 0, consecutiveForgotten = 0,
                trend = Trend.NOT_ENOUGH_DATA, lowConfidence = true,
                reasons = listOf("No scheduled occurrences recorded yet \u2014 risk appears as you log results.")
            )
        }
        val forgotten = window.count { it == Outcome.FORGOTTEN }
        val recent = window.takeLast(RECENT)
        val recentForgotten = recent.count { it == Outcome.FORGOTTEN }
        val consecutive = window.reversed().takeWhile { it == Outcome.FORGOTTEN }.size

        val overall = (forgotten + PRIOR_RATE * PRIOR_WEIGHT_OVERALL) / (n + PRIOR_WEIGHT_OVERALL)
        val recentRate = (recentForgotten + PRIOR_RATE * PRIOR_WEIGHT_RECENT) / (recent.size + PRIOR_WEIGHT_RECENT)

        var score = 100.0 * (0.55 * overall + 0.45 * recentRate)
        score += ((consecutive - 2).coerceIn(0, 5)) * 2.0
        val rawRate = forgotten.toDouble() / n
        score += when (input.importance) {
            Importance.CRITICAL -> 8.0
            Importance.HIGH -> 4.0
            Importance.NORMAL -> 0.0
            Importance.LOW -> -4.0
        }
        if (input.scheduledDaysPerWeek >= 5 && rawRate >= 0.5) score += 2.0
        val finalScore = score.coerceIn(0.0, 100.0).roundToInt()

        var level = levelFor(finalScore)
        if (n < 3 && level > RiskLevel.MEDIUM) level = RiskLevel.MEDIUM
        else if (n < 5 && level > RiskLevel.HIGH) level = RiskLevel.HIGH

        val trend = trendOf(window)
        val ratePercent = (rawRate * 100).roundToInt()

        val reasons = buildList {
            if (n < 5) add("Limited history ($n recorded) \u2014 this estimate will sharpen over time.")
            add("Forgotten $forgotten of your last $n scheduled occurrences.")
            if (recentForgotten >= 2) {
                add("Forgotten $recentForgotten times in your last ${recent.size} occurrences.")
            }
            if (consecutive >= 3) add("Forgotten $consecutive scheduled days in a row.")
            if (input.importance == Importance.CRITICAL || input.importance == Importance.HIGH) {
                add("Marked as ${input.importance.name.lowercase()} importance.")
            }
            add("Your forgetting frequency is currently ${frequencyWord(rawRate)}.")
            when (trend) {
                Trend.IMPROVING -> add("You've been doing better recently.")
                Trend.WORSENING -> add("It's been getting worse recently.")
                else -> Unit
            }
        }

        return OccurrenceRisk(
            score = finalScore, level = level, observations = n, forgotten = forgotten,
            forgetRatePercent = ratePercent, recentObservations = recent.size,
            recentForgotten = recentForgotten, consecutiveForgotten = consecutive,
            trend = trend, lowConfidence = n < 5, reasons = reasons
        )
    }

    fun levelFor(score: Int): RiskLevel = when {
        score >= 75 -> RiskLevel.CRITICAL
        score >= 50 -> RiskLevel.HIGH
        score >= 25 -> RiskLevel.MEDIUM
        else -> RiskLevel.LOW
    }

    /** Last 5 vs the 5 before them. Needs at least 3 earlier observations to say anything. */
    private fun trendOf(window: List<Outcome>): Trend {
        val recent = window.takeLast(RECENT)
        val previous = window.dropLast(RECENT).takeLast(RECENT)
        if (previous.size < 3) return Trend.NOT_ENOUGH_DATA
        val now = recent.count { it == Outcome.FORGOTTEN }.toDouble() / recent.size
        val before = previous.count { it == Outcome.FORGOTTEN }.toDouble() / previous.size
        return when {
            now - before >= 0.25 -> Trend.WORSENING
            before - now >= 0.25 -> Trend.IMPROVING
            else -> Trend.STEADY
        }
    }

    private fun frequencyWord(rate: Double) = when {
        rate < 0.20 -> "low"
        rate < 0.45 -> "moderate"
        rate < 0.70 -> "high"
        else -> "very high"
    }
}

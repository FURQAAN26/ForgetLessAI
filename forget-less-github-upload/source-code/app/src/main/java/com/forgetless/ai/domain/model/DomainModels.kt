package com.forgetless.ai.domain.model

/** Pure-Kotlin domain types (no Android / Room imports) so the core rules are unit-testable on the JVM. */
enum class Importance { LOW, NORMAL, HIGH, CRITICAL }

/**
 * Lifecycle of ONE scheduled occurrence of a habit (e.g. "ID card on Monday 6 Oct").
 * PENDING   - today, not finished yet
 * REMEMBERED / FORGOTTEN - the user's final answer for that day
 * MISSED    - the day ended and the user never answered (NOT counted as forgetting in the risk
 *             engine, because we don't actually know what happened; it does break a streak)
 */
enum class OccurrenceStatus { PENDING, REMEMBERED, FORGOTTEN, MISSED }

enum class Answer { REMEMBERED, FORGOT }

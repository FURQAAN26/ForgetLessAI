package com.forgetless.ai

import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.domain.risk.RiskCategory
import com.forgetless.ai.domain.risk.RiskEngine
import org.junit.Assert.*
import org.junit.Test

class RiskEngineTest {

    private val engine = RiskEngine()

    private fun habit(
        timesRemembered: Int = 0,
        timesForgotten: Int = 0,
        importance: ImportanceLevel = ImportanceLevel.MEDIUM
    ) = HabitEntity(
        id = 1,
        name = "Test item",
        category = "Test",
        destination = "College",
        importance = importance,
        timesRemembered = timesRemembered,
        timesForgotten = timesForgotten,
        createdAtEpochMillis = 0L
    )

    @Test
    fun `score is always between 0 and 100`() {
        val result = engine.evaluate(
            habit = habit(timesRemembered = 1, timesForgotten = 9, importance = ImportanceLevel.CRITICAL),
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = true,
            isRainForecast = true,
            alreadyCheckedToday = false
        )
        assertTrue(result.score in 0..100)
    }

    @Test
    fun `frequently forgotten item scores higher than frequently remembered item`() {
        val forgetfulResult = engine.evaluate(
            habit = habit(timesRemembered = 1, timesForgotten = 9),
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = true,
            isRainForecast = false,
            alreadyCheckedToday = false
        )
        val reliableResult = engine.evaluate(
            habit = habit(timesRemembered = 9, timesForgotten = 1),
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = true,
            isRainForecast = false,
            alreadyCheckedToday = false
        )
        assertTrue(forgetfulResult.score > reliableResult.score)
    }

    @Test
    fun `already checked today reduces score significantly`() {
        val notChecked = engine.evaluate(
            habit = habit(timesRemembered = 2, timesForgotten = 8),
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = true,
            isRainForecast = false,
            alreadyCheckedToday = false
        )
        val checked = engine.evaluate(
            habit = habit(timesRemembered = 2, timesForgotten = 8),
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = true,
            isRainForecast = false,
            alreadyCheckedToday = true
        )
        assertTrue(checked.score < notChecked.score)
    }

    @Test
    fun `no history yields low-confidence flag`() {
        val result = engine.evaluate(
            habit = habit(),
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = false,
            isRainForecast = false,
            alreadyCheckedToday = false
        )
        assertTrue(result.isLowConfidence)
    }

    @Test
    fun `very high forgetting rate lands in VERY_HIGH or HIGH category, not LOW`() {
        val result = engine.evaluate(
            habit = habit(timesRemembered = 0, timesForgotten = 10, importance = ImportanceLevel.CRITICAL),
            recentEvents = emptyList(),
            isHeadingToMatchingDestination = true,
            isRainForecast = false,
            alreadyCheckedToday = false
        )
        assertTrue(result.category == RiskCategory.HIGH || result.category == RiskCategory.VERY_HIGH)
    }
}

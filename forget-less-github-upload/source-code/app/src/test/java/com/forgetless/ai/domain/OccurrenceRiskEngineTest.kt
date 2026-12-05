package com.forgetless.ai.domain

import com.forgetless.ai.domain.model.Importance
import com.forgetless.ai.domain.risk.*
import org.junit.Assert.*
import org.junit.Test

class OccurrenceRiskEngineTest {

    private fun history(forgotten: Int, remembered: Int, forgottenFirst: Boolean = true): List<Outcome> {
        val f = List(forgotten) { Outcome.FORGOTTEN }
        val r = List(remembered) { Outcome.REMEMBERED }
        return if (forgottenFirst) f + r else r + f
    }

    private fun idCard(outcomes: List<Outcome>, importance: Importance = Importance.CRITICAL) =
        OccurrenceRiskEngine.evaluate(RiskInput("ID Card", importance, scheduledDaysPerWeek = 5, outcomes = outcomes))

    @Test fun `ID card critical forgotten 17 of last 20 is never LOW`() {
        // Interleave so the 17 forgotten are spread through the window (worst case for "recent" logic).
        val spread = List(20) { i -> if (i % 20 in listOf(2, 9, 15)) Outcome.REMEMBERED else Outcome.FORGOTTEN }
        assertEquals(17, spread.count { it == Outcome.FORGOTTEN })
        val risk = idCard(spread)
        assertNotEquals(RiskLevel.LOW, risk.level)
        assertTrue(risk.level == RiskLevel.HIGH || risk.level == RiskLevel.CRITICAL)
        assertEquals(85, risk.forgetRatePercent)
        assertEquals(17, risk.forgotten)
        assertEquals(20, risk.observations)
    }

    @Test fun `17 of 20 with the forgetting recent is CRITICAL and explains why`() {
        val risk = idCard(history(forgotten = 17, remembered = 3, forgottenFirst = false))
        assertEquals(RiskLevel.CRITICAL, risk.level)
        assertTrue(risk.reasons.any { it.contains("17 of your last 20") })
        assertTrue(risk.reasons.any { it.contains("critical importance") })
        assertTrue(risk.reasons.any { it.contains("very high") })
        assertTrue(risk.consecutiveForgotten >= 3)
    }

    @Test fun `level label always matches the score band`() {
        for (f in 0..20) {
            val risk = idCard(history(f, 20 - f), Importance.NORMAL)
            val expected = OccurrenceRiskEngine.levelFor(risk.score)
            // Only the low-data cap may lower a band; with a full 20-window it must match exactly.
            assertEquals("forgotten=$f", expected, risk.level)
        }
    }

    @Test fun `more forgetting never lowers the risk`() {
        var last = -1
        for (f in 0..20) {
            val s = idCard(history(f, 20 - f, forgottenFirst = false), Importance.NORMAL).score
            assertTrue("score dropped at f=$f", s >= last)
            last = s
        }
    }

    @Test fun `rarely forgotten and recently fine is LOW`() {
        val risk = idCard(history(3, 17), Importance.NORMAL)
        assertEquals(RiskLevel.LOW, risk.level)
    }

    @Test fun `improvement over time lowers risk and is reported`() {
        val stillBad = idCard(history(15, 5, forgottenFirst = false)).score
        val recovering = idCard(history(15, 5, forgottenFirst = true))
        assertTrue(recovering.score < stillBad)
        assertEquals(Trend.IMPROVING, recovering.trend)
        assertNotEquals(RiskLevel.CRITICAL, recovering.level)
    }

    @Test fun `worsening trend is detected`() {
        val risk = idCard(history(0, 10) + history(5, 0))
        assertEquals(Trend.WORSENING, risk.trend)
    }

    @Test fun `importance raises risk for the same history`() {
        val h = history(6, 14)
        val low = idCard(h, Importance.LOW).score
        val normal = idCard(h, Importance.NORMAL).score
        val high = idCard(h, Importance.HIGH).score
        val critical = idCard(h, Importance.CRITICAL).score
        assertTrue(low < normal && normal < high && high < critical)
    }

    @Test fun `no history is LOW with low confidence and a clear reason`() {
        val risk = idCard(emptyList())
        assertEquals(RiskLevel.LOW, risk.level)
        assertTrue(risk.lowConfidence)
        assertTrue(risk.reasons.isNotEmpty())
    }

    @Test fun `a single forgotten day cannot jump straight to CRITICAL`() {
        val risk = idCard(listOf(Outcome.FORGOTTEN))
        assertTrue(risk.level <= RiskLevel.MEDIUM)
        assertTrue(risk.lowConfidence)
    }

    @Test fun `only the last 20 occurrences count`() {
        val old = List(30) { Outcome.FORGOTTEN }
        val risk = idCard(old + List(20) { Outcome.REMEMBERED }, Importance.NORMAL)
        assertEquals(20, risk.observations)
        assertEquals(0, risk.forgotten)
        assertEquals(RiskLevel.LOW, risk.level)
    }

    @Test fun `score is always 0 to 100`() {
        for (f in 0..25) for (imp in Importance.values()) {
            val s = idCard(history(f, 25 - f), imp).score
            assertTrue(s in 0..100)
        }
    }
}

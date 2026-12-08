package com.forgetless.ai.domain

import com.forgetless.ai.data.local.entity.ForgettingLogEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.data.local.entity.SavedRouteEntity
import com.forgetless.ai.data.local.entity.TimetableDayOverrideEntity
import com.forgetless.ai.data.remote.calendar.GoogleCalendarEventParser
import com.forgetless.ai.data.remote.calendar.RemoteCalendarEvent
import com.forgetless.ai.domain.location.CommuteDecisionEngine
import com.forgetless.ai.domain.location.RouteLiveEvaluation
import com.forgetless.ai.domain.risk.HistoricalRiskPredictor
import com.forgetless.ai.domain.risk.PredictorInput
import com.forgetless.ai.domain.timetable.DailyCarryGenerator
import com.forgetless.ai.domain.timetable.TimetableParser
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class Stage7ProductionSuiteTest {

    @Test
    fun `google calendar parser extracts birthday and class reminders with eventId`() {
        val zone = ZoneId.of("UTC")
        val start = LocalDateTime.of(2026, 12, 12, 10, 0).atZone(zone).toInstant().toEpochMilli()

        val bday = GoogleCalendarEventParser.toHabitOrNull(
            RemoteCalendarEvent(id = "ev_bday_1", summary = "Rahul's Birthday", startEpochMillis = start, isAllDay = true),
            zone = zone
        )!!
        assertEquals("It's Rahul's birthday today — don't forget to wish them!", bday.name)
        assertEquals(ImportanceLevel.HIGH, bday.importance)
        assertEquals("ev_bday_1", bday.externalEventId)

        val lecture = GoogleCalendarEventParser.toHabitOrNull(
            RemoteCalendarEvent(id = "ev_cls_2", summary = "DBMS Lecture", location = "Block B", startEpochMillis = start),
            zone = zone
        )!!
        assertEquals("DBMS Lecture", lecture.name)
        assertEquals("Block B", lecture.destination)
        assertEquals(9 * 60 + 30, lecture.reminderTimeMinutes) // 30 min pre-event
        assertEquals("ev_cls_2", lecture.externalEventId)
    }

    @Test
    fun `commute engine recommends faster route and appends rain advice`() {
        val r1 = SavedRouteEntity(id = 1, destinationName = "College", routeLabel = "Route 1: Main Road", avgDurationMins = 20, rankOrder = 1)
        val r2 = SavedRouteEntity(id = 2, destinationName = "College", routeLabel = "Route 2: BDA Road", avgDurationMins = 20, rankOrder = 2)
        val r3 = SavedRouteEntity(id = 3, destinationName = "College", routeLabel = "Route 3: Anantapura Gate", avgDurationMins = 24, rankOrder = 3)

        val advice = CommuteDecisionEngine.evaluate(
            evaluations = listOf(
                RouteLiveEvaluation(r1, liveDurationMins = 32, normalDurationMins = 20),
                RouteLiveEvaluation(r2, liveDurationMins = 20, normalDurationMins = 20),
                RouteLiveEvaluation(r3, liveDurationMins = 26, normalDurationMins = 24)
            ),
            originRainProb = 20,
            destRainProb = 55
        )!!

        assertTrue(advice.hasHeavyTrafficOnPrimary)
        assertEquals(2L, advice.recommendedRoute.id)
        assertEquals(12, advice.savedMinutes)
        assertTrue(advice.rainExpected)
        assertTrue(advice.notificationBody!!.contains("Heavy traffic on Route 1: Main Road. Take Route 2: BDA Road instead — saves 12 mins."))
        assertTrue(advice.notificationBody!!.contains("carry a raincoat or umbrella"))
    }

    @Test
    fun `timetable parser maps labs and carry generator honors holiday and rain`() {
        val ocrSample = """
            Monday
            09:00 AM Chemistry Lab
            11:00 AM Linear Algebra
        """.trimIndent()
        val slots = TimetableParser.parseOcrText(ocrSample)
        assertEquals(2, slots.size)
        assertEquals("LAB", slots[0].type)
        assertTrue(slots[0].requiredItems.contains("Lab Coat"))
        assertEquals("LECTURE", slots[1].type)

        val rainyDay = DailyCarryGenerator.generate(slots, override = null, rainLikely = true)
        assertTrue(rainyDay.items.contains("Lab Coat"))
        assertTrue(rainyDay.items.contains("ID Card"))
        assertTrue(rainyDay.items.contains("Raincoat / Umbrella"))

        val holiday = DailyCarryGenerator.generate(
            slots,
            override = TimetableDayOverrideEntity("2026-12-08", isHoliday = true, extraItemsCsv = "Library Book"),
            rainLikely = true
        )
        assertTrue(holiday.isHoliday)
        assertEquals(listOf("Library Book"), holiday.items)
    }

    @Test
    fun `historical risk predictor escalates high-miss Monday items and warns`() {
        val predictor = HistoricalRiskPredictor()
        val logs = List(5) { idx ->
            ForgettingLogEntity(
                itemName = "ID Card",
                category = "Study",
                dayOfWeek = 1, // Monday
                weatherCondition = "Clear",
                wasSnoozedCount = 2,
                wasMissed = true,
                timestamp = 1_000L + idx
            )
        }
        val escalated = predictor.predict(
            PredictorInput(
                itemName = "ID Card",
                category = "Study",
                targetDayOfWeek = 1,
                reminderMinutes = 8 * 60 + 30, // Rush hour
                weatherCondition = "Clear",
                logs = logs
            )
        )
        assertTrue(escalated.forgettingRiskScore >= HistoricalRiskPredictor.ESCALATION_THRESHOLD)
        assertTrue(escalated.shouldEscalate)
        assertEquals(15, escalated.leadTimeMinutes)
        assertTrue(escalated.escalationWarning!!.contains("Mondays"))

        val reliableLogs = List(5) { idx ->
            ForgettingLogEntity(
                itemName = "Keys",
                category = "Personal",
                dayOfWeek = 1,
                weatherCondition = "Clear",
                wasSnoozedCount = 0,
                wasMissed = false,
                timestamp = 2_000L + idx
            )
        }
        val safe = predictor.predict(PredictorInput("Keys", "Personal", 1, 13 * 60, "Clear", reliableLogs))
        assertFalse(safe.shouldEscalate)
        assertTrue(safe.forgettingRiskScore < HistoricalRiskPredictor.ESCALATION_THRESHOLD)
    }
}

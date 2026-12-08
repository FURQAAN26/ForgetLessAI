package com.forgetless.ai.domain

import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.data.repository.CalendarConflictChecker
import com.forgetless.ai.data.repository.CalendarEventItem
import com.forgetless.ai.domain.voice.VoiceTaskParser
import org.junit.Assert.*
import org.junit.Test

class Stage6VoiceAndCalendarTest {

    @Test
    fun `voice parser extracts title, destination, time, and tomorrow offset`() {
        val parsed = VoiceTaskParser.parse("Remind me to bring lab coat to college at 8:30 am tomorrow")
        assertEquals("Bring lab coat", parsed.title)
        assertEquals("College", parsed.destination)
        assertEquals(8 * 60 + 30, parsed.reminderMinutes)
        assertEquals(1, parsed.dueDateOffsetDays)
        assertTrue(parsed.isOneOff)
        assertTrue(parsed.clarificationNeeded.isEmpty())
    }

    @Test
    fun `voice parser flags missing destination and time for clarification`() {
        val parsed = VoiceTaskParser.parse("Buy milk")
        assertEquals("Buy milk", parsed.title)
        assertNull(parsed.destination)
        assertNull(parsed.reminderMinutes)
        assertEquals(2, parsed.clarificationNeeded.size)
    }

    @Test
    fun `voice parser detects priority keywords and pm times`() {
        val parsed = VoiceTaskParser.parse("Urgent submit project for office at 5 pm")
        assertEquals(ImportanceLevel.CRITICAL, parsed.importance)
        assertEquals("Office", parsed.destination)
        assertEquals(17 * 60, parsed.reminderMinutes)
    }

    @Test
    fun `calendar conflict checker detects overlaps and suggests free slot`() {
        val base = 1_700_000_000_000L
        val events = listOf(
            CalendarEventItem(1, "All day holiday", base, base + 86_400_000L, null, isAllDay = true),
            CalendarEventItem(2, "Team standup", base, base + 30 * 60_000L, "Office", isAllDay = false)
        )

        val conflicts = CalendarConflictChecker.findConflicts(base + 10 * 60_000L, 30, events)
        assertEquals(1, conflicts.size)
        assertEquals("Team standup", conflicts.first().title)

        val free = CalendarConflictChecker.suggestFreeSlotAfter(base + 10 * 60_000L, 30, events)
        assertTrue(free >= base + 30 * 60_000L)
        assertTrue(CalendarConflictChecker.findConflicts(free, 30, events).isEmpty())
    }
}

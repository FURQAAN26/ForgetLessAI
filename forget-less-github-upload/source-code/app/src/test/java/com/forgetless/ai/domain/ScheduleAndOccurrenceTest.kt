package com.forgetless.ai.domain

import com.forgetless.ai.domain.model.Answer
import com.forgetless.ai.domain.model.OccurrenceStatus
import com.forgetless.ai.domain.occurrence.*
import com.forgetless.ai.domain.schedule.*
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class ScheduleAndOccurrenceTest {

    // 2026-10-03 is a Saturday, 2026-10-05 a Monday.
    private val saturday = LocalDate.of(2026, 10, 3)
    private val monday = LocalDate.of(2026, 10, 5)
    private val idCardOneReminder = HabitSchedule(WeekdaySet.WEEKDAYS, listOf(LocalTime.of(7, 30)))
    private val idCardTwoReminders = HabitSchedule(WeekdaySet.WEEKDAYS, listOf(LocalTime.of(7, 30), LocalTime.of(8, 0)))

    // ---- scheduled days
    @Test fun `weekday set knows its days`() {
        assertTrue(WeekdaySet.WEEKDAYS.contains(DayOfWeek.FRIDAY))
        assertFalse(WeekdaySet.WEEKDAYS.contains(DayOfWeek.SATURDAY))
        assertEquals(5, WeekdaySet.WEEKDAYS.size)
        assertEquals("Mon\u2013Fri", WeekdaySet.WEEKDAYS.label())
        assertEquals("Mon, Wed", WeekdaySet.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY).label())
    }

    @Test fun `mask round trips`() {
        val set = WeekdaySet.of(DayOfWeek.TUESDAY, DayOfWeek.SUNDAY)
        assertEquals(set, WeekdaySet(set.mask))
    }

    // ---- daily occurrence creation: Saturday none, Monday one, history kept
    @Test fun `Saturday creates no occurrence for a Mon-Fri habit`() {
        val created = OccurrenceRules.createMissing(mapOf(1L to idCardOneReminder), saturday, emptySet())
        assertTrue(created.isEmpty())
    }

    @Test fun `Monday creates exactly one occurrence and never a second`() {
        val first = OccurrenceRules.createMissing(mapOf(1L to idCardOneReminder), monday, emptySet())
        assertEquals(1, first.size)
        assertEquals(OccurrenceStatus.PENDING, first[0].status)
        val again = OccurrenceRules.createMissing(mapOf(1L to idCardOneReminder), monday, setOf(1L))
        assertTrue(again.isEmpty())
    }

    @Test fun `Saturday active list hides the habit but history survives`() {
        val friday = LocalDate.of(2026, 10, 2)
        val history = listOf(
            Occurrence(1, friday, 1, OccurrenceStatus.FORGOTTEN, listOf(Answer.FORGOT)),
            Occurrence(1, friday.minusDays(1), 1, OccurrenceStatus.REMEMBERED, listOf(Answer.REMEMBERED))
        )
        assertTrue(OccurrenceRules.activeToday(history, saturday).isEmpty())
        assertEquals(2, history.size) // nothing was removed
    }

    @Test fun `expire turns yesterday's open occurrence into MISSED but keeps it`() {
        val open = Occurrence(1, saturday.minusDays(1), 1)
        val expired = OccurrenceRules.expire(open, saturday)
        assertEquals(OccurrenceStatus.MISSED, expired.status)
        assertEquals(open.habitId, expired.habitId)
        // today's occurrence is untouched
        assertEquals(OccurrenceStatus.PENDING, OccurrenceRules.expire(Occurrence(1, saturday, 1), saturday).status)
    }

    @Test fun `expire keeps an earlier forgot answer as FORGOTTEN`() {
        val occ = Occurrence(1, monday, 2, OccurrenceStatus.PENDING, listOf(Answer.FORGOT))
        assertEquals(OccurrenceStatus.FORGOTTEN, OccurrenceRules.expire(occ, monday.plusDays(1)).status)
    }

    // ---- reminder scheduling
    @Test fun `next reminder on Friday evening is Monday 7-30`() {
        val fridayEvening = LocalDateTime.of(2026, 10, 2, 20, 0)
        val next = idCardOneReminder.nextReminderAfter(fridayEvening)!!
        assertEquals(monday, next.date)
        assertEquals(LocalTime.of(7, 30), next.time)
        assertEquals(0, next.slotIndex)
    }

    @Test fun `next reminder walks both slots in a scheduled day`() {
        val at7 = LocalDateTime.of(2026, 10, 5, 7, 0)
        val first = idCardTwoReminders.nextReminderAfter(at7)!!
        assertEquals(LocalTime.of(7, 30), first.time)
        val second = idCardTwoReminders.nextReminderAfter(first.dateTime)!!
        assertEquals(LocalTime.of(8, 0), second.time)
        assertEquals(1, second.slotIndex)
        val third = idCardTwoReminders.nextReminderAfter(second.dateTime)!!
        assertEquals(LocalDate.of(2026, 10, 6), third.date)
    }

    @Test fun `never schedules a reminder on an unscheduled day`() {
        val s = HabitSchedule(WeekdaySet.of(DayOfWeek.MONDAY), listOf(LocalTime.of(9, 0)))
        var cursor = LocalDateTime.of(2026, 10, 1, 0, 0)
        repeat(20) {
            val n = s.nextReminderAfter(cursor)!!
            assertEquals(DayOfWeek.MONDAY, n.date.dayOfWeek)
            cursor = n.dateTime
        }
        assertTrue(s.remindersOn(saturday).isEmpty())
    }

    @Test fun `empty day selection has no next reminder`() {
        assertNull(HabitSchedule(WeekdaySet(0), listOf(LocalTime.of(7, 0))).nextReminderAfter(LocalDateTime.of(2026, 10, 1, 0, 0)))
    }

    @Test fun `reminder strictly after - exact time does not repeat`() {
        val exact = LocalDateTime.of(2026, 10, 5, 7, 30)
        assertEquals(LocalDate.of(2026, 10, 6), idCardOneReminder.nextReminderAfter(exact)!!.date)
    }

    // ---- duplicate prevention
    private fun mondayAt(h: Int, m: Int) = LocalDateTime.of(2026, 10, 5, h, m)
    private fun fresh(s: HabitSchedule) = Occurrence(1, monday, s.reminderCount)

    @Test fun `Remembered completes the occurrence and only transitions once`() {
        val r1 = OccurrenceRules.record(fresh(idCardOneReminder), Answer.REMEMBERED, mondayAt(7, 35), idCardOneReminder)
        assertTrue(r1.accepted && r1.becameRemembered)
        assertEquals(OccurrenceStatus.REMEMBERED, r1.occurrence.status)
        // spam
        var occ = r1.occurrence
        repeat(10) {
            val again = OccurrenceRules.record(occ, Answer.REMEMBERED, mondayAt(7, 36), idCardOneReminder)
            assertEquals(Rejection.ALREADY_RESOLVED, again.rejection)
            assertFalse(again.becameRemembered)
            occ = again.occurrence
        }
        assertEquals(1, occ.answers.size)
    }

    @Test fun `Forgot it cannot be spammed with one reminder`() {
        var occ = fresh(idCardOneReminder)
        var accepted = 0
        repeat(20) {
            val r = OccurrenceRules.record(occ, Answer.FORGOT, mondayAt(8, 0), idCardOneReminder)
            if (r.accepted) accepted++
            occ = r.occurrence
        }
        assertEquals(1, accepted)
        assertEquals(OccurrenceStatus.FORGOTTEN, occ.status)
    }

    @Test fun `with two reminders the second answer waits for the second reminder time`() {
        val first = OccurrenceRules.record(fresh(idCardTwoReminders), Answer.FORGOT, mondayAt(7, 31), idCardTwoReminders)
        assertTrue(first.accepted)
        assertEquals(OccurrenceStatus.PENDING, first.occurrence.status)
        val tooSoon = OccurrenceRules.record(first.occurrence, Answer.FORGOT, mondayAt(7, 45), idCardTwoReminders)
        assertEquals(Rejection.SLOT_NOT_DUE, tooSoon.rejection)
        val second = OccurrenceRules.record(first.occurrence, Answer.FORGOT, mondayAt(8, 1), idCardTwoReminders)
        assertTrue(second.accepted)
        assertEquals(OccurrenceStatus.FORGOTTEN, second.occurrence.status)
        val third = OccurrenceRules.record(second.occurrence, Answer.FORGOT, mondayAt(8, 2), idCardTwoReminders)
        assertEquals(Rejection.ALREADY_RESOLVED, third.rejection)
        assertEquals(2, third.occurrence.answers.size)
    }

    @Test fun `a forgot at reminder one can be corrected to remembered at reminder two`() {
        val first = OccurrenceRules.record(fresh(idCardTwoReminders), Answer.FORGOT, mondayAt(7, 31), idCardTwoReminders)
        val fixed = OccurrenceRules.record(first.occurrence, Answer.REMEMBERED, mondayAt(8, 5), idCardTwoReminders)
        assertTrue(fixed.becameRemembered)
        assertEquals(OccurrenceStatus.REMEMBERED, fixed.occurrence.status)
    }

    @Test fun `cannot answer yesterday or tomorrow`() {
        val yesterday = Occurrence(1, monday.minusDays(1), 1)
        assertEquals(Rejection.EXPIRED, OccurrenceRules.record(yesterday, Answer.REMEMBERED, mondayAt(9, 0), idCardOneReminder).rejection)
        val tomorrow = Occurrence(1, monday.plusDays(1), 1)
        assertEquals(Rejection.NOT_YET, OccurrenceRules.record(tomorrow, Answer.REMEMBERED, mondayAt(9, 0), idCardOneReminder).rejection)
    }

    @Test fun `reminders must be distinct and ordered, and 1 or 2`() {
        assertThrowsIllegal { HabitSchedule(WeekdaySet.WEEKDAYS, emptyList()) }
        assertThrowsIllegal { HabitSchedule(WeekdaySet.WEEKDAYS, listOf(LocalTime.of(8, 0), LocalTime.of(7, 0))) }
        assertThrowsIllegal { HabitSchedule(WeekdaySet.WEEKDAYS, listOf(LocalTime.of(7, 0), LocalTime.of(8, 0), LocalTime.of(9, 0))) }
    }

    private fun assertThrowsIllegal(block: () -> Unit) {
        try { block(); fail("expected IllegalArgumentException") } catch (_: IllegalArgumentException) { }
    }
}

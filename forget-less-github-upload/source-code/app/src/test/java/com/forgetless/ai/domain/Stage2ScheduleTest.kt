package com.forgetless.ai.domain

import com.forgetless.ai.domain.schedule.HabitSchedule
import com.forgetless.ai.domain.schedule.WeekdaySet
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class Stage2ScheduleTest {
    @Test fun `weekday schedule skips weekend`() {
        val schedule = HabitSchedule(WeekdaySet.WEEKDAYS, listOf(LocalTime.of(7,30)))
        assertTrue(schedule.occursOn(LocalDate.of(2026,10,2)))
        assertFalse(schedule.occursOn(LocalDate.of(2026,10,3)))
    }

    @Test fun `two reminders create two daily slots`() {
        val schedule = HabitSchedule(WeekdaySet.of(DayOfWeek.MONDAY), listOf(LocalTime.of(7,30), LocalTime.of(8,0)))
        assertEquals(2, schedule.reminderCount)
        assertEquals(2, schedule.remindersOn(LocalDate.of(2026,10,5)).size)
    }
}

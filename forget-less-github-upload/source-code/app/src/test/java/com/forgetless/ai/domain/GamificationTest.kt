package com.forgetless.ai.domain

import com.forgetless.ai.domain.gamification.*
import com.forgetless.ai.domain.model.Answer
import com.forgetless.ai.domain.model.OccurrenceStatus
import com.forgetless.ai.domain.model.OccurrenceStatus.*
import com.forgetless.ai.domain.occurrence.Occurrence
import com.forgetless.ai.domain.occurrence.OccurrenceRules
import com.forgetless.ai.domain.schedule.HabitSchedule
import com.forgetless.ai.domain.schedule.WeekdaySet
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class GamificationTest {
    private val today = LocalDate.of(2026, 10, 7) // Wednesday
    private fun day(offset: Int, vararg s: OccurrenceStatus) = DayRecord(today.minusDays(offset.toLong()), s.toList())

    // ---- streaks
    @Test fun `three perfect scheduled days make a 3 day streak`() {
        val r = StreakCalculator.compute(listOf(day(2, REMEMBERED), day(1, REMEMBERED), day(0, REMEMBERED)), today)
        assertEquals(3, r.current); assertEquals(3, r.best)
    }

    @Test fun `unscheduled days neither extend nor break a streak`() {
        // Fri, Mon, Tue perfect with no records for Sat/Sun
        val recs = listOf(
            DayRecord(LocalDate.of(2026, 10, 2), listOf(REMEMBERED)),
            DayRecord(LocalDate.of(2026, 10, 5), listOf(REMEMBERED)),
            DayRecord(LocalDate.of(2026, 10, 6), listOf(REMEMBERED))
        )
        assertEquals(3, StreakCalculator.compute(recs, today).current)
    }

    @Test fun `forgotten or missed breaks the streak but best is kept`() {
        val r = StreakCalculator.compute(
            listOf(day(5, REMEMBERED), day(4, REMEMBERED), day(3, REMEMBERED), day(2, FORGOTTEN), day(1, REMEMBERED)), today)
        assertEquals(1, r.current); assertEquals(3, r.best)
        val missed = StreakCalculator.compute(listOf(day(2, REMEMBERED), day(1, MISSED)), today)
        assertEquals(0, missed.current)
    }

    @Test fun `a still-open today does not break the streak`() {
        val r = StreakCalculator.compute(listOf(day(2, REMEMBERED), day(1, REMEMBERED), day(0, PENDING)), today)
        assertEquals(2, r.current)
    }

    @Test fun `a past day left pending counts as broken`() {
        assertEquals(0, StreakCalculator.compute(listOf(day(1, PENDING)), today).current)
    }

    @Test fun `streak is not earned by simply having no data`() {
        assertEquals(0, StreakCalculator.compute(emptyList(), today).current)
    }

    // ---- XP
    @Test fun `remembered awards base xp`() {
        val a = XpRules.awardForRemembered(false, false, 1, 0)
        assertEquals(10, a.total)
    }

    @Test fun `reminder, prepared and streak bonuses stack`() {
        val a = XpRules.awardForRemembered(true, true, 7, 0)
        assertEquals(10 + 5 + 5 + 40, a.total)
    }

    @Test fun `daily cap limits xp`() {
        assertEquals(0, XpRules.awardForRemembered(true, true, 7, 300).total)
        assertEquals(5, XpRules.awardForRemembered(true, true, 7, 295).total)
    }

    @Test fun `pressing Remembered repeatedly pays XP exactly once`() {
        val schedule = HabitSchedule(WeekdaySet.WEEKDAYS, listOf(LocalTime.of(7, 30)))
        var occ = Occurrence(1, LocalDate.of(2026, 10, 5), 1)
        val now = LocalDateTime.of(2026, 10, 5, 7, 35)
        var xp = 0
        repeat(25) {
            val r = OccurrenceRules.record(occ, Answer.REMEMBERED, now, schedule)
            if (r.becameRemembered) xp += XpRules.awardForRemembered(true, false, 1, xp).total
            occ = r.occurrence
        }
        assertEquals(15, xp)
        assertEquals(1, occ.answers.size)
    }

    // ---- levels
    @Test fun `level thresholds`() {
        assertEquals(1, LevelRules.levelFor(0).level)
        assertEquals(1, LevelRules.levelFor(99).level)
        assertEquals(2, LevelRules.levelFor(100).level)
        assertEquals(3, LevelRules.levelFor(250).level)
        val l = LevelRules.levelFor(130)
        assertEquals(30, l.xpIntoLevel); assertEquals(150, l.xpForThisLevel)
        assertEquals(0.2f, l.progress, 0.001f)
    }

    @Test fun `negative xp is treated as zero`() {
        assertEquals(1, LevelRules.levelFor(-50).level)
    }

    // ---- leagues
    @Test fun `league progression`() {
        assertEquals(League.BRONZE, LeagueRules.progressFor(0).league)
        assertEquals(League.SILVER, LeagueRules.progressFor(500).league)
        val gold = LeagueRules.progressFor(2430)
        assertEquals(League.GOLD, gold.league)
        assertEquals(League.PLATINUM, gold.next)
        assertEquals(0.465f, gold.progress, 0.001f)
        assertEquals(1070, gold.xpToNext)
        val master = LeagueRules.progressFor(99999)
        assertEquals(League.MASTER, master.league); assertNull(master.next); assertEquals(1f, master.progress, 0f)
    }
}

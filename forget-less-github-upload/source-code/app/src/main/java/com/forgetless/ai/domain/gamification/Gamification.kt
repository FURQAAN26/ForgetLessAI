package com.forgetless.ai.domain.gamification

import com.forgetless.ai.domain.model.OccurrenceStatus
import java.time.LocalDate

// ---------------------------------------------------------------- Streaks

/** All occurrence statuses a habit-set had on one calendar day. Days with no scheduled habit have no record. */
data class DayRecord(val date: LocalDate, val statuses: List<OccurrenceStatus>)
data class StreakResult(val current: Int, val best: Int)

/**
 * A streak counts SCHEDULED days only (opening the app earns nothing, and a weekend with nothing
 * scheduled neither extends nor breaks it).
 *  - a day is PERFECT when every occurrence that day was REMEMBERED;
 *  - FORGOTTEN or MISSED (unanswered, or a past day left PENDING) breaks the streak;
 *  - today, while still undecided (some PENDING, nothing broken), is ignored until it resolves.
 */
object StreakCalculator {
    fun compute(records: List<DayRecord>, today: LocalDate): StreakResult {
        var run = 0
        var best = 0
        for (r in records.sortedBy { it.date }) {
            if (r.statuses.isEmpty() || r.date.isAfter(today)) continue
            val broken = r.statuses.any {
                it == OccurrenceStatus.FORGOTTEN || it == OccurrenceStatus.MISSED ||
                    (it == OccurrenceStatus.PENDING && r.date.isBefore(today))
            }
            val allRemembered = r.statuses.all { it == OccurrenceStatus.REMEMBERED }
            when {
                broken -> run = 0
                allRemembered -> { run++; if (run > best) best = run }
                else -> Unit // today, still open
            }
        }
        return StreakResult(current = run, best = best)
    }
}

// ---------------------------------------------------------------- XP

data class XpAward(val base: Int, val reminderBonus: Int, val preparedBonus: Int, val streakBonus: Int) {
    val total: Int get() = base + reminderBonus + preparedBonus + streakBonus
}

/**
 * XP is only ever computed from the single transition into REMEMBERED (see OccurrenceRules.record ->
 * becameRemembered), so pressing the button again can't pay twice. A daily cap is a second safety net.
 */
object XpRules {
    const val REMEMBERED = 10
    const val REMINDER_BONUS = 5     // answered via a reminder that actually fired
    const val PREPARED_BONUS = 5     // remembered at or before the scheduled reminder time
    const val DAILY_CAP = 300

    fun streakBonus(streakDays: Int): Int = when (streakDays) {
        3 -> 15
        7 -> 40
        14 -> 80
        30 -> 150
        else -> 0
    }

    fun awardForRemembered(
        answeredViaReminder: Boolean,
        preparedBeforeLeaving: Boolean,
        streakAfter: Int,
        xpAlreadyEarnedToday: Int
    ): XpAward {
        val room = (DAILY_CAP - xpAlreadyEarnedToday).coerceAtLeast(0)
        if (room == 0) return XpAward(0, 0, 0, 0)
        val raw = XpAward(
            base = REMEMBERED,
            reminderBonus = if (answeredViaReminder) REMINDER_BONUS else 0,
            preparedBonus = if (preparedBeforeLeaving) PREPARED_BONUS else 0,
            streakBonus = streakBonus(streakAfter)
        )
        return if (raw.total <= room) raw else XpAward(room, 0, 0, 0)
    }
}

// ---------------------------------------------------------------- Levels

data class LevelInfo(val level: Int, val xpIntoLevel: Int, val xpForThisLevel: Int, val lifetimeXp: Int) {
    val progress: Float get() = if (xpForThisLevel == 0) 0f else xpIntoLevel.toFloat() / xpForThisLevel
}

/** Level L needs 100 + 50*(L-1) XP to complete (L1: 100, L2: 150, L3: 200 ...). Never fabricated - derived from lifetime XP. */
object LevelRules {
    fun xpToCompleteLevel(level: Int): Int = 100 + 50 * (level - 1)

    fun levelFor(lifetimeXp: Int): LevelInfo {
        var level = 1
        var remaining = lifetimeXp.coerceAtLeast(0)
        while (remaining >= xpToCompleteLevel(level)) {
            remaining -= xpToCompleteLevel(level)
            level++
        }
        return LevelInfo(level, remaining, xpToCompleteLevel(level), lifetimeXp.coerceAtLeast(0))
    }
}

// ---------------------------------------------------------------- Leagues

enum class League(val displayName: String, val minXp: Int, val emoji: String) {
    BRONZE("Bronze", 0, "\uD83E\uDD49"),
    SILVER("Silver", 500, "\uD83E\uDD48"),
    GOLD("Gold", 1500, "\uD83E\uDD47"),
    PLATINUM("Platinum", 3500, "\uD83D\uDCA0"),
    DIAMOND("Diamond", 7000, "\uD83D\uDC8E"),
    MASTER("Master", 12000, "\uD83D\uDC51")
}

data class LeagueProgress(val league: League, val next: League?, val progress: Float, val xpToNext: Int)

/** Personal league based only on the user's own lifetime XP - no fake global competition. */
object LeagueRules {
    fun progressFor(lifetimeXp: Int): LeagueProgress {
        val xp = lifetimeXp.coerceAtLeast(0)
        val all = League.values()
        val current = all.last { xp >= it.minXp }
        val next = all.getOrNull(current.ordinal + 1) ?: return LeagueProgress(current, null, 1f, 0)
        val span = (next.minXp - current.minXp).toFloat()
        return LeagueProgress(current, next, (xp - current.minXp) / span, next.minXp - xp)
    }
}

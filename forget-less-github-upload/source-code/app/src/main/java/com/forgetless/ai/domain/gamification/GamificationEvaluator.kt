package com.forgetless.ai.domain.gamification

import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.domain.model.OccurrenceStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val emoji: String,
    val unlocked: Boolean
)

data class GamificationSummary(
    val totalXp: Int,
    val levelInfo: LevelInfo,
    val leagueProgress: LeagueProgress,
    val currentStreak: Int,
    val bestStreak: Int,
    val achievements: List<Achievement>
) {
    val unlockedCount: Int get() = achievements.count { it.unlocked }
}

object GamificationEvaluator {

    fun evaluate(
        habits: List<HabitEntity>,
        events: List<HabitEventEntity>,
        focusSessions: List<FocusSessionEntity>,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault()
    ): GamificationSummary {
        val habitsById = habits.associateBy { it.id }

        val responseEvents = events
            .filter { it.type == EventType.REMEMBERED || it.type == EventType.FORGOTTEN }
            .sortedBy { it.timestampEpochMillis }

        val reminderSentDatesByHabit: Map<Long, Set<LocalDate>> = events
            .filter { it.type == EventType.REMINDER_SENT }
            .groupBy({ it.habitId }, {
                Instant.ofEpochMilli(it.timestampEpochMillis).atZone(zone).toLocalDate()
            })
            .mapValues { it.value.toSet() }

        // Group daily statuses per date for StreakCalculator
        val eventsByDate = responseEvents.groupBy {
            Instant.ofEpochMilli(it.timestampEpochMillis).atZone(zone).toLocalDate()
        }

        val dayRecords = eventsByDate.map { (date, dayEvents) ->
            val perHabitStatus = dayEvents.groupBy { it.habitId }.values.map { list ->
                if (list.any { it.type == EventType.REMEMBERED }) OccurrenceStatus.REMEMBERED
                else OccurrenceStatus.FORGOTTEN
            }
            DayRecord(date, perHabitStatus)
        }
        val streakResult = StreakCalculator.compute(dayRecords, today)

        // Compute habit XP with daily cap and real bonuses
        var runningStreak = 0
        var totalHabitXp = 0
        val sortedDates = eventsByDate.keys.sorted()
        for (date in sortedDates) {
            val dayEvents = eventsByDate[date].orEmpty()
            val perHabit = dayEvents.groupBy { it.habitId }
            val allRemembered = perHabit.values.all { list -> list.any { it.type == EventType.REMEMBERED } }
            val anyForgotten = perHabit.values.any { list -> list.none { it.type == EventType.REMEMBERED } }
            runningStreak = if (anyForgotten) 0 else if (allRemembered) runningStreak + 1 else runningStreak

            var earnedToday = 0
            val seenHabitToday = mutableSetOf<Long>()
            for (ev in dayEvents) {
                if (ev.type != EventType.REMEMBERED || !seenHabitToday.add(ev.habitId)) continue
                val habit = habitsById[ev.habitId]
                val viaReminder = reminderSentDatesByHabit[ev.habitId]?.contains(date) == true
                val evLocalTime = Instant.ofEpochMilli(ev.timestampEpochMillis).atZone(zone).toLocalTime()
                val evMinutes = evLocalTime.hour * 60 + evLocalTime.minute
                val preparedBefore = habit?.reminderTimeMinutes?.let { evMinutes <= it } ?: false
                val streakParam = if (seenHabitToday.size == 1 && allRemembered) runningStreak else 0
                val award = XpRules.awardForRemembered(
                    answeredViaReminder = viaReminder,
                    preparedBeforeLeaving = preparedBefore,
                    streakAfter = streakParam,
                    xpAlreadyEarnedToday = earnedToday
                )
                earnedToday += award.total
            }
            totalHabitXp += earnedToday
        }

        val focusXp = focusSessions.filter { it.wasCompleted }.sumOf { it.xpEarned }
        val totalXp = totalHabitXp + focusXp
        val levelInfo = LevelRules.levelFor(totalXp)
        val leagueProgress = LeagueRules.progressFor(totalXp)

        val rememberedCount = responseEvents.count { it.type == EventType.REMEMBERED }
        val completedFocus = focusSessions.filter { it.wasCompleted }
        val totalFocusMinutes = completedFocus.sumOf { it.focusMinutes }
        val hasComeback = habits.any { it.timesForgotten >= 3 && it.timesRemembered >= 1 }

        val achievements = listOf(
            Achievement("first_remember", "First Step", "Remember your first scheduled item", "🌱", rememberedCount >= 1),
            Achievement("first_focus", "Deep Worker", "Complete your first Focus session", "🎯", completedFocus.isNotEmpty()),
            Achievement("streak_3", "3-Day Spark", "Hold a 3-day perfect streak", "🔥", streakResult.best >= 3),
            Achievement("streak_7", "Week Warrior", "Hold a 7-day perfect streak", "⚡", streakResult.best >= 7),
            Achievement("focus_120", "Focus Master", "Log 120+ minutes in Focus Mode", "🧠", totalFocusMinutes >= 120),
            Achievement("comeback", "Comeback Kid", "Remember an item forgotten 3+ times", "🛡️", hasComeback),
            Achievement("league_silver", "Silver Climber", "Reach 500 total XP", "🥈", totalXp >= League.SILVER.minXp),
            Achievement("league_gold", "Gold Standard", "Reach 1,500 total XP", "🥇", totalXp >= League.GOLD.minXp)
        )

        return GamificationSummary(
            totalXp = totalXp,
            levelInfo = levelInfo,
            leagueProgress = leagueProgress,
            currentStreak = streakResult.current,
            bestStreak = streakResult.best,
            achievements = achievements
        )
    }
}

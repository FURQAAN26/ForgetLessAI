package com.forgetless.ai.domain.schedule

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Set of weekdays stored as a 7-bit mask: bit 0 = Monday ... bit 6 = Sunday. Easy to persist in Room. */
data class WeekdaySet(val mask: Int) {
    init { require(mask in 0..127) { "mask must be 0..127" } }

    fun contains(day: DayOfWeek): Boolean = (mask and (1 shl (day.value - 1))) != 0
    fun isScheduledOn(date: LocalDate): Boolean = contains(date.dayOfWeek)
    val days: List<DayOfWeek> get() = DayOfWeek.values().filter { contains(it) }
    val size: Int get() = Integer.bitCount(mask)
    val isEmpty: Boolean get() = mask == 0

    fun label(): String = when {
        mask == EVERY_DAY.mask -> "Every day"
        mask == WEEKDAYS.mask -> "Mon\u2013Fri"
        mask == WEEKEND.mask -> "Sat\u2013Sun"
        isEmpty -> "No days"
        else -> days.joinToString(", ") { it.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } }
    }

    companion object {
        fun of(vararg days: DayOfWeek) = WeekdaySet(days.fold(0) { acc, d -> acc or (1 shl (d.value - 1)) })
        val WEEKDAYS = of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val WEEKEND = of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        val EVERY_DAY = WeekdaySet(127)
    }
}

/** One reminder that should fire: which date, which of the habit's reminder slots (0 or 1), and when. */
data class ReminderFire(val date: LocalDate, val slotIndex: Int, val time: LocalTime) {
    val dateTime: LocalDateTime get() = LocalDateTime.of(date, time)
}

/**
 * A habit's schedule: the days it matters and 1-2 reminder times per scheduled day.
 * The habit itself is never "removed" on non-scheduled days - it simply has no occurrence and no reminder.
 */
data class HabitSchedule(val days: WeekdaySet, val reminders: List<LocalTime>) {
    init {
        require(reminders.size in 1..2) { "1 or 2 reminders per day" }
        require(reminders == reminders.sorted().distinct()) { "reminders must be distinct and in time order" }
    }

    val reminderCount: Int get() = reminders.size

    fun occursOn(date: LocalDate): Boolean = days.isScheduledOn(date)

    fun remindersOn(date: LocalDate): List<ReminderFire> =
        if (!occursOn(date)) emptyList()
        else reminders.mapIndexed { i, t -> ReminderFire(date, i, t) }

    /** The first reminder strictly after [after], looking up to 8 days ahead; null if no days are selected. */
    fun nextReminderAfter(after: LocalDateTime): ReminderFire? {
        if (days.isEmpty) return null
        for (offset in 0..8) {
            val date = after.toLocalDate().plusDays(offset.toLong())
            val hit = remindersOn(date).firstOrNull { it.dateTime.isAfter(after) }
            if (hit != null) return hit
        }
        return null
    }
}

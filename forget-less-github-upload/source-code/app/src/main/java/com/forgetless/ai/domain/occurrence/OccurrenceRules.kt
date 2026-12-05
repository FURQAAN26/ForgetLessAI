package com.forgetless.ai.domain.occurrence

import com.forgetless.ai.domain.model.Answer
import com.forgetless.ai.domain.model.OccurrenceStatus
import com.forgetless.ai.domain.schedule.HabitSchedule
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * One scheduled occurrence of a habit on one date. Room stores this with a UNIQUE (habitId, date)
 * index, so even a bug or a double-tap can never create two rows for the same day.
 */
data class Occurrence(
    val habitId: Long,
    val date: LocalDate,
    val reminderCount: Int,
    val status: OccurrenceStatus = OccurrenceStatus.PENDING,
    /** One entry per reminder slot the user has answered, in order. */
    val answers: List<Answer> = emptyList(),
    val xpAwarded: Int = 0
)

enum class Rejection {
    ALREADY_RESOLVED,   // final answer already recorded - repeated taps are ignored
    SLOT_NOT_DUE,       // 2nd reminder's answer is only accepted once the 2nd reminder time has passed
    EXPIRED,            // the day is over
    NOT_YET             // a future date
}

data class RecordResult(
    val occurrence: Occurrence,
    val rejection: Rejection? = null,
    /** True only on the single transition into REMEMBERED - the only moment XP may be awarded. */
    val becameRemembered: Boolean = false
) {
    val accepted: Boolean get() = rejection == null
}

object OccurrenceRules {

    /**
     * Creates today's occurrence for each habit that is scheduled on [date] and doesn't already have one.
     * Habits not scheduled that day produce nothing (they stay stored, they just aren't "active today").
     */
    fun createMissing(
        schedules: Map<Long, HabitSchedule>,
        date: LocalDate,
        existingHabitIds: Set<Long>
    ): List<Occurrence> =
        schedules.filter { (id, s) -> s.occursOn(date) && id !in existingHabitIds }
            .map { (id, s) -> Occurrence(habitId = id, date = date, reminderCount = s.reminderCount) }

    /**
     * Records one answer. Rules (these are what stop button-spamming):
     *  - only on the occurrence's own date;
     *  - REMEMBERED is final and can only happen once;
     *  - the Nth answer belongs to the Nth reminder: with 1 reminder there is exactly one answer;
     *    with 2 reminders a first "forgot" can still be corrected after the 2nd reminder time;
     *  - an answer for the 2nd slot is refused until the 2nd reminder time has been reached.
     */
    fun record(
        occ: Occurrence,
        answer: Answer,
        now: LocalDateTime,
        schedule: HabitSchedule
    ): RecordResult {
        val today = now.toLocalDate()
        if (occ.date.isBefore(today)) return RecordResult(occ, Rejection.EXPIRED)
        if (occ.date.isAfter(today)) return RecordResult(occ, Rejection.NOT_YET)
        if (occ.status == OccurrenceStatus.REMEMBERED ||
            occ.status == OccurrenceStatus.FORGOTTEN ||
            occ.status == OccurrenceStatus.MISSED
        ) return RecordResult(occ, Rejection.ALREADY_RESOLVED)

        val slot = occ.answers.size
        if (slot >= occ.reminderCount) return RecordResult(occ, Rejection.ALREADY_RESOLVED)
        if (slot >= 1) {
            val due = schedule.reminders.getOrNull(slot)
            if (due == null || now.toLocalTime().isBefore(due)) return RecordResult(occ, Rejection.SLOT_NOT_DUE)
        }

        val answers = occ.answers + answer
        val status = when {
            answer == Answer.REMEMBERED -> OccurrenceStatus.REMEMBERED
            answers.size >= occ.reminderCount -> OccurrenceStatus.FORGOTTEN
            else -> OccurrenceStatus.PENDING
        }
        return RecordResult(
            occurrence = occ.copy(status = status, answers = answers),
            becameRemembered = status == OccurrenceStatus.REMEMBERED
        )
    }

    /**
     * Called when a day is over. A still-open occurrence becomes FORGOTTEN if the user already said
     * "forgot" at an earlier reminder, otherwise MISSED (unanswered). Never deletes anything.
     */
    fun expire(occ: Occurrence, today: LocalDate): Occurrence {
        if (occ.status != OccurrenceStatus.PENDING || !occ.date.isBefore(today)) return occ
        val status = if (occ.answers.isNotEmpty()) OccurrenceStatus.FORGOTTEN else OccurrenceStatus.MISSED
        return occ.copy(status = status)
    }

    /** What the Home screen should list as "today's scheduled habits". */
    fun activeToday(all: List<Occurrence>, today: LocalDate): List<Occurrence> =
        all.filter { it.date == today }
}

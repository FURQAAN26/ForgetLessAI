package com.forgetless.ai.domain.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.worker.FullScreenAlarmActivity
import com.forgetless.ai.worker.ReminderAlarmReceiver
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

class ReminderScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleNextReminder(
        habit: HabitEntity,
        skipToday: Boolean = false,
        after: LocalDateTime = LocalDateTime.now(),
        leadTimeMinutes: Int = 0
    ) {
        val selected = computeNextTrigger(habit, skipToday, after) ?: return
        val effectiveTime = selected.minusMinutes(leadTimeMinutes.coerceAtLeast(0).toLong())
        val finalTrigger = if (effectiveTime.isAfter(after)) effectiveTime else selected
        val slots = listOfNotNull(habit.reminderTimeMinutes, habit.reminderTime2Minutes).sorted()
        val selectedMinutes = selected.toLocalTime().hour * 60 + selected.toLocalTime().minute
        val slot = slots.indexOf(selectedMinutes).coerceAtLeast(0)
        scheduleReminder(
            habitId = habit.id,
            habitName = habit.name,
            importance = habit.importance,
            triggerAtEpochMillis = finalTrigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            slot = slot,
            soundUri = habit.customSoundUri
        )
    }

    fun scheduleReminder(
        habitId: Long,
        habitName: String,
        importance: ImportanceLevel,
        triggerAtEpochMillis: Long,
        slot: Int = 0,
        soundUri: String? = null
    ) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra("habitId", habitId)
            putExtra("habitName", habitName)
            putExtra("importance", importance.name)
            putExtra("slot", slot)
            if (!soundUri.isNullOrBlank()) putExtra("soundUri", soundUri)
        }
        val requestCode = (habitId * 10 + slot).toInt()
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (importance == ImportanceLevel.CRITICAL || importance == ImportanceLevel.HIGH) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, FullScreenAlarmActivity::class.java)
                    .putExtra("habitId", habitId)
                    .putExtra("habitName", habitName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtEpochMillis, showIntent), pendingIntent)
        } else if (alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtEpochMillis, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtEpochMillis, pendingIntent)
        }
    }

    fun cancelReminder(habitId: Long) {
        for (slot in 0..1) {
            val intent = Intent(context, ReminderAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                (habitId * 10 + slot).toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pi)
        }
    }

    companion object {
        /** Pure date/time calculation so scheduling logic can be unit-tested on the JVM. */
        fun computeNextTrigger(
            habit: HabitEntity,
            skipToday: Boolean = false,
            after: LocalDateTime = LocalDateTime.now(),
            zone: ZoneId = ZoneId.systemDefault()
        ): LocalDateTime? {
            if (!habit.isActive || habit.isCompleted) return null
            val slots = listOfNotNull(habit.reminderTimeMinutes, habit.reminderTime2Minutes).sorted()

            if (habit.isOneOff) {
                val due = habit.dueAtEpochMillis
                if (due != null) {
                    val dueZoned = Instant.ofEpochMilli(due).atZone(zone).toLocalDateTime()
                    val candidate = if (slots.isNotEmpty()) {
                        val s = slots.first()
                        LocalDateTime.of(dueZoned.toLocalDate(), LocalTime.of(s / 60, s % 60))
                    } else {
                        dueZoned
                    }
                    return if (candidate.isAfter(after)) candidate else null
                }
                if (slots.isEmpty()) return null
                for (offset in 0..1) {
                    if (skipToday && offset == 0) continue
                    val date = after.toLocalDate().plusDays(offset.toLong())
                    for (slot in slots) {
                        val dt = LocalDateTime.of(date, LocalTime.of(slot / 60, slot % 60))
                        if (dt.isAfter(after)) return dt
                    }
                }
                return null
            }

            if (slots.isEmpty()) return null

            if (habit.recurrenceType.equals("MONTHLY", ignoreCase = true)) {
                val anchorEpoch = habit.dueAtEpochMillis ?: habit.createdAtEpochMillis
                val anchorDay = Instant.ofEpochMilli(anchorEpoch).atZone(zone).toLocalDate().dayOfMonth
                for (monthOffset in 0..2) {
                    val ym = YearMonth.from(after.toLocalDate()).plusMonths(monthOffset.toLong())
                    val day = anchorDay.coerceAtMost(ym.lengthOfMonth())
                    val date = ym.atDay(day)
                    if (skipToday && date == after.toLocalDate()) continue
                    for (slot in slots) {
                        val dt = LocalDateTime.of(date, LocalTime.of(slot / 60, slot % 60))
                        if (dt.isAfter(after)) return dt
                    }
                }
                return null
            }

            val effectiveMask = if (habit.recurrenceType.equals("DAILY", ignoreCase = true)) 127 else habit.scheduledDaysMask
            var best: LocalDateTime? = null
            for (offset in 0..7) {
                if (skipToday && offset == 0) continue
                val date = after.toLocalDate().plusDays(offset.toLong())
                val bit = 1 shl (date.dayOfWeek.value - 1)
                if ((effectiveMask and bit) == 0) continue
                for (slot in slots) {
                    val dt = LocalDateTime.of(date, LocalTime.of(slot / 60, slot % 60))
                    if (dt.isAfter(after) && (best == null || dt.isBefore(best))) {
                        best = dt
                    }
                }
            }
            return best
        }
    }
}

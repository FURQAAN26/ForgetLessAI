package com.forgetless.ai.domain.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.worker.ReminderAlarmReceiver
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

class ReminderScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleNextReminder(
        habit: HabitEntity,
        skipToday: Boolean = false,
        after: LocalDateTime = LocalDateTime.now()
    ) {
        val slots = listOfNotNull(habit.reminderTimeMinutes, habit.reminderTime2Minutes).sorted()
        if (slots.isEmpty()) return
        var best: LocalDateTime? = null
        for (offset in 0..7) {
            if (skipToday && offset == 0) continue
            val date = after.toLocalDate().plusDays(offset.toLong())
            val bit = 1 shl (date.dayOfWeek.value - 1)
            if ((habit.scheduledDaysMask and bit) == 0) continue
            for (slot in slots) {
                val dt = LocalDateTime.of(date, LocalTime.of(slot / 60, slot % 60))
                if (dt.isAfter(after) && (best == null || dt.isBefore(best))) {
                    best = dt
                }
            }
        }
        best?.let { selected ->
            val selectedMinutes = selected.toLocalTime().hour * 60 + selected.toLocalTime().minute
            val slot = slots.indexOf(selectedMinutes).coerceAtLeast(0)
            scheduleReminder(habit.id, habit.name, habit.importance, selected.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), slot)
        }
    }

    fun scheduleReminder(habitId: Long, habitName: String, importance: ImportanceLevel, triggerAtEpochMillis: Long, slot: Int = 0) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra("habitId", habitId); putExtra("habitName", habitName); putExtra("importance", importance.name); putExtra("slot", slot)
        }
        val requestCode = (habitId * 10 + slot).toInt()
        val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (importance == ImportanceLevel.CRITICAL || importance == ImportanceLevel.HIGH) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, com.forgetless.ai.worker.FullScreenAlarmActivity::class.java)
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
            val pi = PendingIntent.getBroadcast(context, (habitId * 10 + slot).toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            alarmManager.cancel(pi)
        }
    }
}

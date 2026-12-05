package com.forgetless.ai.worker

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.domain.notification.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getLongExtra("habitId", -1)
        if (habitId == -1L) return
        val app = context.applicationContext as ForgetLessApp

        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(habitId.toInt())

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = app.services.habitRepository
                when (intent.action) {
                    "ACTION_CHECKED" -> {
                        repo.getHabit(habitId)?.let { habit ->
                            val changed = repo.markRemembered(habit)
                            if (changed) {
                                ReminderScheduler(context).cancelReminder(habit.id)
                                ReminderScheduler(context).scheduleNextReminder(habit.copy(), skipToday = true)
                            }
                        }
                        repo.recordReminderAcknowledged(habitId)
                    }
                    "ACTION_SNOOZE" -> {
                        repo.getHabit(habitId)?.let { habit ->
                            val snoozeUntil = System.currentTimeMillis() + 10 * 60 * 1000
                            ReminderScheduler(context).scheduleReminder(habit.id, habit.name, habit.importance, snoozeUntil)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

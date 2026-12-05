package com.forgetless.ai.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.domain.notification.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as ForgetLessApp
        val scheduler = ReminderScheduler(context)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.services.habitRepository.observeActiveHabits().first().forEach { habit ->
                    scheduler.scheduleNextReminder(habit)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

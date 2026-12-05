package com.forgetless.ai.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.domain.notification.ReminderScheduler
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Triggered by the OS (batched, efficient — not a background polling loop) when the
 * user's device crosses a saved-destination geofence. On EXIT from Home (i.e. "leaving"),
 * this looks up habits relevant to the destination being headed to and reminds the user.
 */
class GeofenceBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return

        val app = context.applicationContext as ForgetLessApp
        val scheduler = ReminderScheduler(context)

        if (event.geofenceTransition == Geofence.GEOFENCE_TRANSITION_EXIT) {
            CoroutineScope(Dispatchers.IO).launch {
                // "Leaving home" is the most common trigger for departure reminders.
                // A fuller version could map the specific geofence ID to its destination
                // name; kept simple here so a beginner can follow and extend it.
                val list = app.services.habitRepository.observeActiveHabits().first()
                list.take(5).forEach { habit ->
                    scheduler.scheduleReminder(
                        habit.id, habit.name, habit.importance,
                        System.currentTimeMillis() + 2000
                    )
                }
            }
        }
    }
}

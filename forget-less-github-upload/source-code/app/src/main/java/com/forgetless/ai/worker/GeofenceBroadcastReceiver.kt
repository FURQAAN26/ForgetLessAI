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

        val transition = event.geofenceTransition
        if (transition != Geofence.GEOFENCE_TRANSITION_EXIT &&
            transition != Geofence.GEOFENCE_TRANSITION_ENTER
        ) return

        val triggeredIds = event.triggeringGeofences.orEmpty().mapNotNull { it.requestId.toLongOrNull() }.toSet()
        if (triggeredIds.isEmpty()) return

        val app = context.applicationContext as ForgetLessApp
        val scheduler = ReminderScheduler(context)
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val destinations = app.services.destinationDao.observeAll().first()
                    .filter { it.id in triggeredIds }
                val activeHabits = app.services.habitRepository.observeActiveHabits().first()

                val habitsToRemind = activeHabits.filter { habit ->
                    val alreadyLoggedToday = app.services.habitRepository.todayResponseCount(habit.id) > 0
                    if (alreadyLoggedToday) return@filter false
                    destinations.any { dest ->
                        when {
                            transition == Geofence.GEOFENCE_TRANSITION_EXIT && dest.name.equals("Home", ignoreCase = true) -> true
                            transition == Geofence.GEOFENCE_TRANSITION_ENTER -> habit.destination.equals(dest.name, ignoreCase = true)
                            else -> habit.destination.equals(dest.name, ignoreCase = true)
                        }
                    }
                }

                habitsToRemind.take(5).forEachIndexed { idx, habit ->
                    scheduler.scheduleReminder(
                        habit.id,
                        habit.name,
                        habit.importance,
                        System.currentTimeMillis() + 2000L + (idx * 500L)
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

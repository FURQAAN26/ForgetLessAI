package com.forgetless.ai.worker

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.MainActivity
import com.forgetless.ai.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import com.forgetless.ai.domain.voice.VoiceAssistant

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getLongExtra("habitId", -1)
        val habitName = intent.getStringExtra("habitName") ?: "an item"
        val importance = intent.getStringExtra("importance") ?: "MEDIUM"
        val soundUriExtra = intent.getStringExtra("soundUri")

        // Play the reminder tone on STREAM_ALARM specifically — this stream is not
        // silenced by the phone's ringer/silent mode, unlike STREAM_NOTIFICATION.
        try {
            val customUri = soundUriExtra?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
            val alarmSound = customUri
                ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context, alarmSound)
                ?: RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            ringtone?.let { rt ->
                rt.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                rt.play()
                // Do not leave the alarm tone running forever if the user misses the notification.
                Handler(Looper.getMainLooper()).postDelayed({
                    try { if (rt.isPlaying) rt.stop() } catch (_: Exception) { }
                }, 8_000L)
            }
        } catch (e: Exception) {
            // Non-fatal — the notification itself still shows
        }

        val channel = if (importance == "CRITICAL" || importance == "HIGH")
            ForgetLessApp.CHANNEL_CRITICAL else ForgetLessApp.CHANNEL_STANDARD

        val contentIntent = PendingIntent.getActivity(
            context, habitId.toInt(), Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val checkedAction = NotificationCompat.Action(
            R.drawable.ic_check, "Checked",
            actionPendingIntent(context, habitId, "ACTION_CHECKED")
        )
        val snoozeAction = NotificationCompat.Action(
            R.drawable.ic_snooze, "Snooze 10 min",
            actionPendingIntent(context, habitId, "ACTION_SNOOZE")
        )

        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Don't forget: $habitName")
            .setContentText("You're about to leave — check this off before you go.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(
                PendingIntent.getActivity(
                    context, habitId.toInt(),
                    Intent(context, FullScreenAlarmActivity::class.java)
                        .putExtra("habitId", habitId)
                        .putExtra("habitName", habitName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                ),
                importance == "CRITICAL" || importance == "HIGH"
            )
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .addAction(checkedAction)
            .addAction(snoozeAction)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(habitId.toInt(), notification)

        val app = context.applicationContext as ForgetLessApp
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.services.habitRepository.recordReminderSent(habitId)
                val voiceEnabled = app.services.settingsRepository.voiceEnabled.first()
                val voiceStyle = app.services.settingsRepository.voiceStyle.first()
                if (voiceEnabled) {
                    val voice = VoiceAssistant(context)
                    voice.initTts { ready ->
                        if (ready) {
                            val message = when (voiceStyle) {
                                "Concise" -> "Reminder: don't forget $habitName."
                                "Coach" -> "You've got this. Take $habitName with you before you leave."
                                else -> "Quick reminder: you usually need $habitName around this time."
                            }
                            voice.speak(message)
                            Handler(Looper.getMainLooper()).postDelayed({ voice.shutdown() }, 5000L)
                        }
                    }
                }
                app.services.habitRepository.getHabit(habitId)?.let {
                    if (!it.isOneOff && !it.isCompleted) {
                        com.forgetless.ai.domain.notification.ReminderScheduler(context)
                            .scheduleNextReminder(it, after = java.time.LocalDateTime.now().plusMinutes(1))
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun actionPendingIntent(context: Context, habitId: Long, action: String): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra("habitId", habitId)
        }
        return PendingIntent.getBroadcast(
            context, (habitId.toInt() * 10) + action.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

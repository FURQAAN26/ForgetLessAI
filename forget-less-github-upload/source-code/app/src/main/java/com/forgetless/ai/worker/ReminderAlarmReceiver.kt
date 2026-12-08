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
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.domain.notification.ReminderScheduler
import com.forgetless.ai.domain.voice.VoiceAssistant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getLongExtra("habitId", -1)
        val habitName = intent.getStringExtra("habitName") ?: "an item"
        val importance = intent.getStringExtra("importance") ?: "MEDIUM"
        val soundUriExtra = intent.getStringExtra("soundUri")
        if (habitId == -1L) return

        val app = context.applicationContext as ForgetLessApp
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = app.services.habitRepository
                val habit = repo.getHabit(habitId)
                if (habit == null || !habit.isActive || habit.isCompleted) return@launch

                // Anti-spam check: skip if already remembered today or if a reminder fired < 4 min ago.
                val recent = repo.recentEvents(habitId, 10)
                val now = System.currentTimeMillis()
                val startOfToday = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }.timeInMillis
                val rememberedToday = recent.any {
                    it.type == EventType.REMEMBERED && it.timestampEpochMillis >= startOfToday
                }
                if (rememberedToday) return@launch

                val sentVeryRecently = recent.any {
                    it.type == EventType.REMINDER_SENT && (now - it.timestampEpochMillis) < 4 * 60_000L
                }
                if (sentVeryRecently) return@launch

                repo.recordReminderSent(habitId)

                val logs = app.services.forgettingLogDao.getLogsForItem(habit.name)
                val prediction = app.services.forgettingPredictor.predict(
                    com.forgetless.ai.domain.risk.PredictorInput(
                        itemName = habit.name,
                        category = habit.category,
                        targetDayOfWeek = java.time.LocalDate.now().dayOfWeek.value,
                        reminderMinutes = habit.reminderTimeMinutes,
                        weatherCondition = app.services.weatherRepository.cachedOrNull()?.let {
                            if (it.isRainLikely) "Rain" else "Clear"
                        },
                        logs = logs
                    )
                )
                val effectiveImportance = if (prediction.shouldEscalate) "HIGH" else importance
                val customBody = prediction.escalationWarning

                withContext(Dispatchers.Main) {
                    playReminderSound(context, soundUriExtra)
                    postReminderNotification(context, habitId, habitName, effectiveImportance, customBody)
                }

                val voiceEnabled = app.services.settingsRepository.voiceEnabled.first()
                val voiceStyle = app.services.settingsRepository.voiceStyle.first()
                if (voiceEnabled) {
                    withContext(Dispatchers.Main) {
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
                }

                if (!habit.isOneOff && !habit.isCompleted) {
                    ReminderScheduler(context).scheduleNextReminder(
                        habit,
                        after = java.time.LocalDateTime.now().plusMinutes(1),
                        leadTimeMinutes = prediction.leadTimeMinutes
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun playReminderSound(context: Context, soundUriExtra: String?) {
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
                Handler(Looper.getMainLooper()).postDelayed({
                    try { if (rt.isPlaying) rt.stop() } catch (_: Exception) { }
                }, 8_000L)
            }
        } catch (_: Exception) {
            // Non-fatal — the notification itself still shows
        }
    }

    private fun postReminderNotification(
        context: Context,
        habitId: Long,
        habitName: String,
        importance: String,
        customBody: String? = null
    ) {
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

        val bodyText = customBody ?: "Check this off or snooze if you're not ready yet."
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Don't forget: $habitName")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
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

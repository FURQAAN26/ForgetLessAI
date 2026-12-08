package com.forgetless.ai.data.remote.calendar

import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

data class RemoteCalendarEvent(
    val id: String,
    val summary: String,
    val description: String? = null,
    val location: String? = null,
    val startEpochMillis: Long,
    val isAllDay: Boolean = false
)

/**
 * Pure-Kotlin parser converting Google Calendar events into deduplicated ForgetLess reminders.
 */
object GoogleCalendarEventParser {

    fun toHabitOrNull(
        event: RemoteCalendarEvent,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): HabitEntity? {
        if (event.id.isBlank() || event.summary.isBlank()) return null
        val combined = "${event.summary} ${event.description.orEmpty()}".lowercase()
        val startLocal = Instant.ofEpochMilli(event.startEpochMillis).atZone(zone)

        if (combined.contains("birthday") || combined.contains("bday")) {
            val person = extractBirthdayName(event.summary)
            val title = if (person.isNotBlank()) {
                "It's $person's birthday today — don't forget to wish them!"
            } else {
                "Birthday today (${event.summary.trim()}) — don't forget to wish them!"
            }
            val reminderAt9Am = startLocal.toLocalDate().atTime(9, 0)
            return HabitEntity(
                name = title,
                category = "Birthday",
                importance = ImportanceLevel.HIGH,
                destination = "Social",
                reminderTimeMinutes = 9 * 60,
                scheduledDaysMask = 127,
                notes = event.description?.takeIf { it.isNotBlank() },
                createdAtEpochMillis = nowMillis,
                isOneOff = true,
                dueAtEpochMillis = reminderAt9Am.atZone(zone).toInstant().toEpochMilli(),
                recurrenceType = "NONE",
                externalEventId = event.id
            )
        }

        // Pre-event reminder: 30 minutes before start (or 9:00 AM for all-day events)
        val reminderDt = if (event.isAllDay) {
            startLocal.toLocalDate().atTime(9, 0)
        } else {
            startLocal.toLocalDateTime().minusMinutes(30)
        }
        val reminderMinutes = reminderDt.hour * 60 + reminderDt.minute
        val highPriority = listOf("exam", "interview", "deadline", "doctor", "flight", "viva", "test")
            .any(combined::contains)

        return HabitEntity(
            name = event.summary.trim(),
            category = classifyCategory(combined),
            importance = if (highPriority) ImportanceLevel.HIGH else ImportanceLevel.MEDIUM,
            destination = event.location?.takeIf { it.isNotBlank() } ?: "Calendar",
            reminderTimeMinutes = reminderMinutes,
            scheduledDaysMask = 127,
            notes = event.description?.takeIf { it.isNotBlank() },
            createdAtEpochMillis = nowMillis,
            isOneOff = true,
            dueAtEpochMillis = event.startEpochMillis,
            recurrenceType = "NONE",
            externalEventId = event.id
        )
    }

    fun extractBirthdayName(summary: String): String {
        val cleaned = summary.trim()
        val possessive = Regex("""^(.+?)'s\s+(?:birthday|bday)\b""", RegexOption.IGNORE_CASE).find(cleaned)
        if (possessive != null) return possessive.groupValues[1].trim()

        val prefix = Regex("""^(?:birthday|bday)\s*[-:of]*\s*(.+)$""", RegexOption.IGNORE_CASE).find(cleaned)
        if (prefix != null) return prefix.groupValues[1].trim()

        return cleaned
            .replace(Regex("""\b(?:happy\s+)?(?:birthday|bday|party)\b""", RegexOption.IGNORE_CASE), "")
            .trim(' ', '-', ':', '\'')
    }

    private fun classifyCategory(lowerText: String): String = when {
        listOf("class", "lecture", "lab", "exam", "college").any(lowerText::contains) -> "Study"
        listOf("meeting", "standup", "sync", "call", "interview").any(lowerText::contains) -> "Work"
        listOf("doctor", "dentist", "clinic", "gym").any(lowerText::contains) -> "Health"
        else -> "Calendar"
    }

    fun parseIsoStartMillis(dateTimeIso: String?, dateOnlyIso: String?, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Boolean>? {
        if (!dateTimeIso.isNullOrBlank()) {
            return runCatching {
                OffsetDateTime.parse(dateTimeIso).toInstant().toEpochMilli() to false
            }.getOrNull()
        }
        if (!dateOnlyIso.isNullOrBlank()) {
            return runCatching {
                LocalDate.parse(dateOnlyIso).atStartOfDay(zone).toInstant().toEpochMilli() to true
            }.getOrNull()
        }
        return null
    }
}

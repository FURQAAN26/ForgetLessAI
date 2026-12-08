package com.forgetless.ai.data.repository

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.util.TimeZone
import kotlin.math.abs

data class CalendarEventItem(
    val id: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val location: String?,
    val isAllDay: Boolean
)

/**
 * Pure conflict-detection logic (JVM unit-testable).
 */
object CalendarConflictChecker {
    fun findConflicts(
        candidateEpochMillis: Long,
        windowMinutes: Int = 30,
        events: List<CalendarEventItem>
    ): List<CalendarEventItem> {
        val candidateEnd = candidateEpochMillis + windowMinutes * 60_000L
        return events.filter { ev ->
            if (ev.isAllDay) return@filter false
            ev.startMillis < candidateEnd && ev.endMillis > candidateEpochMillis
        }
    }

    fun suggestFreeSlotAfter(
        candidateEpochMillis: Long,
        windowMinutes: Int = 30,
        events: List<CalendarEventItem>
    ): Long {
        var attempt = candidateEpochMillis
        repeat(12) {
            if (findConflicts(attempt, windowMinutes, events).isEmpty()) return attempt
            val blocking = findConflicts(attempt, windowMinutes, events).maxOf { it.endMillis }
            attempt = maxOf(attempt + 15 * 60_000L, blocking + 5 * 60_000L)
        }
        return attempt
    }
}

class CalendarRepository(private val context: Context) {

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun getUpcomingEvents(daysAhead: Int = 7): List<CalendarEventItem> {
        if (!hasReadPermission()) return emptyList()
        val now = System.currentTimeMillis()
        val end = now + daysAhead * 86_400_000L
        val results = mutableListOf<CalendarEventItem>()
        try {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            android.content.ContentUris.appendId(builder, now)
            android.content.ContentUris.appendId(builder, end)

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.ALL_DAY
            )
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
                val idxLoc = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                while (cursor.moveToNext() && results.size < 40) {
                    val title = cursor.getString(idxTitle) ?: "Calendar event"
                    val begin = cursor.getLong(idxBegin)
                    val finish = cursor.getLong(idxEnd)
                    val loc = if (idxLoc >= 0) cursor.getString(idxLoc) else null
                    val allDay = idxAllDay >= 0 && cursor.getInt(idxAllDay) == 1
                    val id = if (idxId >= 0) cursor.getLong(idxId) else abs(begin)
                    results.add(CalendarEventItem(id, title, begin, finish, loc, allDay))
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        return results
    }

    @SuppressLint("MissingPermission")
    fun addTaskToDeviceCalendar(
        title: String,
        description: String?,
        location: String?,
        startEpochMillis: Long,
        durationMinutes: Int = 30
    ): Boolean {
        if (!hasWritePermission()) return false
        val calendarId = findWritableCalendarId() ?: return false
        return try {
            val values = ContentValues().apply {
                put(CalendarContract.Events.DTSTART, startEpochMillis)
                put(CalendarContract.Events.DTEND, startEpochMillis + durationMinutes * 60_000L)
                put(CalendarContract.Events.TITLE, title)
                if (!description.isNullOrBlank()) put(CalendarContract.Events.DESCRIPTION, description)
                if (!location.isNullOrBlank()) put(CalendarContract.Events.EVENT_LOCATION, location)
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            }
            context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) != null
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun findWritableCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())
        return try {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${CalendarContract.Calendars.IS_PRIMARY} DESC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}

package com.forgetless.ai.domain.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes the user's own data to a CSV file and hands it to Android's share sheet, so they
 * can save it to Drive, email it, or move it to Downloads themselves. This deliberately
 * avoids requesting broad storage permissions: writing to the app's own external-files
 * directory needs no runtime permission on any Android version, and Play Store policy
 * discourages apps from requesting legacy WRITE_EXTERNAL_STORAGE when scoped storage works.
 */
class CsvExporter(private val context: Context) {

    fun exportAndGetShareIntent(habits: List<HabitEntity>, events: List<HabitEventEntity>): Intent {
        val file = writeCsv(habits, events)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun writeCsv(habits: List<HabitEntity>, events: List<HabitEventEntity>): File {
        val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val file = File(dir, "forgetless_export_$stamp.csv")
        val habitNameById = habits.associateBy({ it.id }, { it.name })

        FileWriter(file).use { writer ->
            writer.append("Habits\n")
            writer.append("id,name,category,importance,destination,timesRemembered,timesForgotten,isActive\n")
            habits.forEach { h ->
                writer.append("${h.id},${csvSafe(h.name)},${csvSafe(h.category)},${h.importance},${csvSafe(h.destination)},${h.timesRemembered},${h.timesForgotten},${h.isActive}\n")
            }
            writer.append("\nEvents\n")
            writer.append("habitId,habitName,type,timestamp\n")
            events.forEach { e ->
                val name = habitNameById[e.habitId] ?: "(deleted habit)"
                writer.append("${e.habitId},${csvSafe(name)},${e.type},${Date(e.timestampEpochMillis)}\n")
            }
        }
        return file
    }

    private fun csvSafe(value: String): String =
        if (value.contains(",") || value.contains("\"")) "\"${value.replace("\"", "\"\"")}\"" else value
}

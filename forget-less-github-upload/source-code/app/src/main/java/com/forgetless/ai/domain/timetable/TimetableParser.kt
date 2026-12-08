package com.forgetless.ai.domain.timetable

import com.forgetless.ai.data.local.entity.TimetableDayOverrideEntity
import com.forgetless.ai.data.local.entity.TimetableSlotEntity

data class DailyCarrySummary(
    val isHoliday: Boolean,
    val activeSlots: List<TimetableSlotEntity>,
    val items: List<String>
)

/**
 * Pure-Kotlin timetable OCR text parser, gear mapper, and daily carry generator.
 */
object TimetableParser {

    private val dayMap = mapOf(
        "mon" to 1, "monday" to 1,
        "tue" to 2, "tues" to 2, "tuesday" to 2,
        "wed" to 3, "wednesday" to 3,
        "thu" to 4, "thur" to 4, "thurs" to 4, "thursday" to 4,
        "fri" to 5, "friday" to 5,
        "sat" to 6, "saturday" to 6,
        "sun" to 7, "sunday" to 7
    )

    private val timePattern = Regex("""\b(\d{1,2}:\d{2})\s*(am|pm)?\b""", RegexOption.IGNORE_CASE)

    fun parseOcrText(rawText: String, defaultDayOfWeek: Int = 1): List<TimetableSlotEntity> {
        val slots = mutableListOf<TimetableSlotEntity>()
        var currentDay = defaultDayOfWeek

        for (rawLine in rawText.lines()) {
            val line = rawLine.trim()
            if (line.length < 3) continue

            val lower = line.lowercase()
            val detectedDay = dayMap.entries.firstOrNull { (key, _) ->
                Regex("""\b${Regex.escape(key)}\b""").containsMatchIn(lower)
            }?.value
            if (detectedDay != null) {
                currentDay = detectedDay
            }

            val timeMatch = timePattern.find(line)
            val startTime = timeMatch?.let { normalizeTime(it.groupValues[1], it.groupValues[2]) } ?: "09:00"

            var subject = line
            dayMap.keys.forEach { k ->
                subject = subject.replace(Regex("""\b${Regex.escape(k)}\b""", RegexOption.IGNORE_CASE), " ")
            }
            if (timeMatch != null) {
                subject = subject.replace(timeMatch.value, " ")
            }
            subject = subject.replace(Regex("""[-|:•]+"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()

            if (subject.length < 3) continue
            val type = classifyType(subject)
            val gear = mapRequiredItems(subject, type)
            slots.add(
                TimetableSlotEntity(
                    dayOfWeek = currentDay,
                    subjectName = subject.replaceFirstChar { it.uppercase() },
                    type = type,
                    startTime = startTime,
                    requiredItems = gear
                )
            )
        }
        return slots.distinctBy { "${it.dayOfWeek}|${it.startTime}|${it.subjectName.lowercase()}" }
    }

    fun classifyType(subjectName: String): String {
        val lower = subjectName.lowercase()
        return when {
            listOf("lab", "workshop", "practical").any(lower::contains) -> "LAB"
            listOf("sports", "pt", "gym", "pe", "games").any(lower::contains) -> "SPORTS"
            else -> "LECTURE"
        }
    }

    fun mapRequiredItems(subjectName: String, type: String): String {
        val lower = subjectName.lowercase()
        return when {
            lower.contains("chemistry") && type == "LAB" -> "Lab Coat, Observation Book"
            lower.contains("workshop") -> "Apron, Tools"
            lower.contains("drawing") || lower.contains("cad") || lower.contains("graphics") -> "Drawing Kit, Sketchbook"
            type == "LAB" -> "Lab Coat, Lab Manual, Calculator"
            type == "SPORTS" -> "Sports Shoes, Water Bottle"
            else -> "Notebook, ID Card"
        }
    }

    private fun normalizeTime(hhMm: String, amPmRaw: String): String {
        val parts = hhMm.split(":")
        val hRaw = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 0).coerceIn(0, 59)
        val amPm = amPmRaw.lowercase()
        val h24 = when {
            amPm == "pm" && hRaw in 1..11 -> hRaw + 12
            amPm == "am" && hRaw == 12 -> 0
            else -> hRaw.coerceIn(0, 23)
        }
        return "%02d:%02d".format(h24, m)
    }
}

object DailyCarryGenerator {
    fun generate(
        slotsForDay: List<TimetableSlotEntity>,
        override: TimetableDayOverrideEntity?,
        rainLikely: Boolean
    ): DailyCarrySummary {
        val extraItems = override?.extraItemsCsv
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            .orEmpty()

        if (override?.isHoliday == true) {
            return DailyCarrySummary(
                isHoliday = true,
                activeSlots = emptyList(),
                items = extraItems.distinct()
            )
        }

        val activeSlots = slotsForDay.filter { !it.isOverriddenCancelled }
        val items = buildList {
            activeSlots.forEach { slot ->
                val raw = slot.customOverrideItems?.takeIf { it.isNotBlank() } ?: slot.requiredItems
                raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach(::add)
            }
            addAll(extraItems)
            if (rainLikely && activeSlots.isNotEmpty()) {
                add("Raincoat / Umbrella")
            }
        }.distinct()

        return DailyCarrySummary(
            isHoliday = false,
            activeSlots = activeSlots,
            items = items
        )
    }
}

package com.forgetless.ai.domain.voice

import com.forgetless.ai.data.local.entity.ImportanceLevel

data class ParsedVoiceTask(
    val rawText: String,
    val title: String,
    val destination: String?,
    val reminderMinutes: Int?,
    val dueDateOffsetDays: Int?,
    val isOneOff: Boolean,
    val importance: ImportanceLevel,
    val clarificationNeeded: List<String>
)

/**
 * Pure-Kotlin natural-language parser for spoken or typed task commands.
 * Extracts title, time, destination, priority, and due date offset, and flags
 * missing fields so the UI can ask the user for clarification.
 */
object VoiceTaskParser {

    private val timeRegex = Regex(
        """\b(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm|a\.m\.|p\.m\.)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val destinationRegex = Regex(
        """\b(?:to|at|for|in)\s+(college|work|office|gym|home|school|library|class|market|store|hospital|station|airport)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(input: String): ParsedVoiceTask {
        val trimmed = input.trim()
        val lower = trimmed.lowercase()

        val importance = when {
            listOf("critical", "urgent", "asap", "emergency").any(lower::contains) -> ImportanceLevel.CRITICAL
            listOf("important", "high priority", "priority").any(lower::contains) -> ImportanceLevel.HIGH
            listOf("low priority", "whenever", "optional").any(lower::contains) -> ImportanceLevel.LOW
            else -> ImportanceLevel.MEDIUM
        }

        val isDaily = lower.contains("every day") || lower.contains("everyday") || lower.contains("daily")
        val dueOffset = when {
            isDaily -> null
            lower.contains("tomorrow") -> 1
            lower.contains("today") || lower.contains("tonight") -> 0
            else -> null
        }
        val isOneOff = dueOffset != null || lower.contains("submit") || lower.contains("buy") || lower.contains("call")

        var reminderMinutes: Int? = null
        var matchedTimeText: String? = null
        for (match in timeRegex.findAll(lower)) {
            val hourRaw = match.groupValues[1].toIntOrNull() ?: continue
            val minRaw = match.groupValues[2].toIntOrNull() ?: 0
            val amPm = match.groupValues[3].replace(".", "").lowercase()
            val hasColon = match.groupValues[2].isNotEmpty()
            val hasAtPrefix = match.value.trimStart().startsWith("at ")
            if (amPm.isEmpty() && !hasColon && !hasAtPrefix) continue
            if (hourRaw !in 0..23 || minRaw !in 0..59) continue

            val hour24 = when {
                amPm == "pm" && hourRaw in 1..11 -> hourRaw + 12
                amPm == "am" && hourRaw == 12 -> 0
                amPm.isEmpty() && hourRaw in 1..6 && !hasColon -> hourRaw + 12
                else -> hourRaw
            }
            reminderMinutes = hour24 * 60 + minRaw
            matchedTimeText = match.value
            break
        }

        if (reminderMinutes == null) {
            reminderMinutes = when {
                lower.contains("morning") -> 8 * 60
                lower.contains("afternoon") -> 14 * 60
                lower.contains("evening") -> 18 * 60
                lower.contains("night") || lower.contains("tonight") -> 20 * 60
                else -> null
            }
        }

        val destMatch = destinationRegex.find(lower)
        val destination = destMatch?.groupValues?.get(1)?.replaceFirstChar { it.uppercase() }

        var cleanedTitle = trimmed
        val prefixes = listOf(
            "remind me to ", "remind me ", "don't forget to ", "dont forget to ",
            "remember to ", "add task to ", "add task ", "create reminder to ",
            "create reminder ", "schedule "
        )
        for (p in prefixes) {
            if (cleanedTitle.lowercase().startsWith(p)) {
                cleanedTitle = cleanedTitle.substring(p.length)
                break
            }
        }

        if (matchedTimeText != null) {
            cleanedTitle = cleanedTitle.replace(Regex(Regex.escape(matchedTimeText), RegexOption.IGNORE_CASE), " ")
        }
        if (destMatch != null) {
            cleanedTitle = cleanedTitle.replace(Regex(Regex.escape(destMatch.value), RegexOption.IGNORE_CASE), " ")
        }

        val noiseWords = listOf(
            "tomorrow", "today", "tonight", "every day", "everyday", "daily",
            "in the morning", "in the afternoon", "in the evening", "at night",
            "urgent", "critical", "asap", "important", "high priority", "low priority"
        )
        for (word in noiseWords) {
            cleanedTitle = cleanedTitle.replace(Regex("""\b${Regex.escape(word)}\b""", RegexOption.IGNORE_CASE), " ")
        }

        cleanedTitle = cleanedTitle
            .replace(Regex("""\s+"""), " ")
            .trim(' ', ',', '.', '-', ':')
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

        val clarifications = buildList {
            if (cleanedTitle.isBlank()) add("What is the task or item name?")
            if (destination == null) add("Where do you need it? (e.g. Home, College, Work)")
            if (reminderMinutes == null) add("What time should I remind you?")
        }

        return ParsedVoiceTask(
            rawText = trimmed,
            title = cleanedTitle,
            destination = destination,
            reminderMinutes = reminderMinutes,
            dueDateOffsetDays = dueOffset,
            isOneOff = isOneOff,
            importance = importance,
            clarificationNeeded = clarifications
        )
    }
}

package com.forgetless.ai.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.local.entity.TimetableDayOverrideEntity
import com.forgetless.ai.data.local.entity.TimetableSlotEntity
import com.forgetless.ai.domain.timetable.DailyCarryGenerator
import com.forgetless.ai.domain.timetable.DailyCarrySummary
import com.forgetless.ai.domain.timetable.TimetableOcrProcessor
import com.forgetless.ai.domain.timetable.TimetableParser
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate

class TimetableViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ForgetLessApp
    private val dao = app.services.timetableDao

    val allSlots: StateFlow<List<TimetableSlotEntity>> = dao.observeAllSlots()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val todayDateIso = LocalDate.now().toString()
    private val todayDayOfWeek = LocalDate.now().dayOfWeek.value

    val todayOverride: StateFlow<TimetableDayOverrideEntity?> = dao.observeDayOverride(todayDateIso)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val todayCarrySummary: StateFlow<DailyCarrySummary> = combine(allSlots, todayOverride) { slots, ov ->
        val rainLikely = app.services.weatherRepository.cachedOrNull()?.isRainLikely == true
        DailyCarryGenerator.generate(
            slotsForDay = slots.filter { it.dayOfWeek == todayDayOfWeek },
            override = ov,
            rainLikely = rainLikely
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DailyCarrySummary(false, emptyList(), emptyList()))

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage
    fun clearStatus() { _statusMessage.value = null }

    fun importTimetableUri(uri: Uri, defaultDayOfWeek: Int) = viewModelScope.launch {
        _statusMessage.value = "Scanning timetable with ML Kit OCR…"
        runCatching {
            TimetableOcrProcessor.extractSlotsFromUri(app, uri, defaultDayOfWeek)
        }.onSuccess { parsed ->
            if (parsed.isEmpty()) {
                _statusMessage.value = "No clear classes detected — try a clearer photo or add manually."
            } else {
                dao.upsertSlots(parsed)
                _statusMessage.value = "Imported ${parsed.size} timetable slot(s) into your carry list!"
            }
        }.onFailure {
            _statusMessage.value = "Could not read that file — try another image/PDF or manual entry."
        }
    }

    fun addManualSlot(dayOfWeek: Int, subjectName: String, startTime: String, customType: String? = null) = viewModelScope.launch {
        val trimmed = subjectName.trim()
        if (trimmed.isBlank()) return@launch
        val type = customType ?: TimetableParser.classifyType(trimmed)
        val items = TimetableParser.mapRequiredItems(trimmed, type)
        dao.upsertSlot(
            TimetableSlotEntity(
                dayOfWeek = dayOfWeek,
                subjectName = trimmed,
                type = type,
                startTime = startTime.ifBlank { "09:00" },
                requiredItems = items
            )
        )
        _statusMessage.value = "Added $trimmed ($items)"
    }

    fun toggleCancelSlot(slot: TimetableSlotEntity) = viewModelScope.launch {
        dao.upsertSlot(slot.copy(isOverriddenCancelled = !slot.isOverriddenCancelled))
    }

    fun deleteSlot(slot: TimetableSlotEntity) = viewModelScope.launch {
        dao.deleteSlot(slot)
    }

    fun toggleTodayHoliday() = viewModelScope.launch {
        val current = todayOverride.value ?: TimetableDayOverrideEntity(dateIso = todayDateIso)
        dao.upsertDayOverride(current.copy(isHoliday = !current.isHoliday))
    }

    fun addExtraItemForToday(item: String) = viewModelScope.launch {
        val trimmed = item.trim()
        if (trimmed.isBlank()) return@launch
        val current = todayOverride.value ?: TimetableDayOverrideEntity(dateIso = todayDateIso)
        val updated = (current.extraItemsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() } + trimmed)
            .distinct()
            .joinToString(", ")
        dao.upsertDayOverride(current.copy(extraItemsCsv = updated))
    }
}

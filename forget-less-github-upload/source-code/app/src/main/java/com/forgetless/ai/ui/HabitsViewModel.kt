package com.forgetless.ai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.data.local.entity.SubtaskEntity
import com.forgetless.ai.data.remote.weather.WeatherState
import com.forgetless.ai.data.repository.CalendarConflictChecker
import com.forgetless.ai.data.repository.CalendarEventItem
import com.forgetless.ai.domain.gamification.GamificationEvaluator
import com.forgetless.ai.domain.gamification.GamificationSummary
import com.forgetless.ai.domain.gamification.LeagueRules
import com.forgetless.ai.domain.gamification.LevelRules
import com.forgetless.ai.domain.location.GeofenceHelper
import com.forgetless.ai.domain.location.LocationResult
import com.forgetless.ai.domain.location.LocationTracker
import com.forgetless.ai.domain.notification.ReminderScheduler
import com.forgetless.ai.domain.risk.PredictorInput
import com.forgetless.ai.domain.risk.PredictorOutput
import com.forgetless.ai.domain.risk.RiskResult
import com.forgetless.ai.domain.voice.ParsedVoiceTask
import com.forgetless.ai.domain.voice.VoiceCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar

class HabitsViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ForgetLessApp
    private val repo = app.services.habitRepository
    private val riskEngine = app.services.riskEngine
    private val weatherRepo = app.services.weatherRepository
    private val locationTracker = LocationTracker(application)
    private val reminderScheduler = ReminderScheduler(application)
    private val geofenceHelper = GeofenceHelper(application)
    private val settingsRepository = app.services.settingsRepository
    private val calendarRepo = app.services.calendarRepository

    private val _hasCalendarPermission = MutableStateFlow(calendarRepo.hasReadPermission())
    val hasCalendarPermission: StateFlow<Boolean> = _hasCalendarPermission

    private val _hasCalendarWritePermission = MutableStateFlow(calendarRepo.hasWritePermission())
    val hasCalendarWritePermission: StateFlow<Boolean> = _hasCalendarWritePermission

    private val _upcomingCalendarEvents = MutableStateFlow<List<CalendarEventItem>>(emptyList())
    val upcomingCalendarEvents: StateFlow<List<CalendarEventItem>> = _upcomingCalendarEvents

    val activeHabits: StateFlow<List<HabitEntity>> =
        repo.observeActiveHabits().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allEvents: StateFlow<List<HabitEventEntity>> =
        repo.observeAllEvents().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subtasksByHabit: StateFlow<Map<Long, List<SubtaskEntity>>> =
        repo.observeAllSubtasks()
            .map { list -> list.groupBy { it.habitId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val focusXp: StateFlow<Int> =
        app.services.focusSessionDao.observeTotalFocusXp()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val focusSessions: StateFlow<List<FocusSessionEntity>> =
        app.services.focusSessionDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val gamificationSummary: StateFlow<GamificationSummary> =
        combine(activeHabits, allEvents, focusSessions) { habits, events, sessions ->
            GamificationEvaluator.evaluate(habits, events, sessions)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            GamificationSummary(
                totalXp = 0,
                levelInfo = LevelRules.levelFor(0),
                leagueProgress = LeagueRules.progressFor(0),
                currentStreak = 0,
                bestStreak = 0,
                achievements = emptyList()
            )
        )

    val todayHabits: StateFlow<List<HabitEntity>> = combine(activeHabits, allEvents) { habits, events ->
        val now = Calendar.getInstance()
        val todayMask = 1 shl ((now.get(Calendar.DAY_OF_WEEK) + 5) % 7)
        habits.filter { habit ->
            if (habit.isCompleted) return@filter false
            if (habit.isOneOff) {
                val due = habit.dueAtEpochMillis
                due == null || isTodayOrPast(due)
            } else {
                (habit.scheduledDaysMask and todayMask) != 0 && !isResolvedForToday(habit, events)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())


    private val _weatherState = MutableStateFlow<WeatherState>(WeatherState.Loading)
    val weatherState: StateFlow<WeatherState> = _weatherState

    private val _locationResult = MutableStateFlow<LocationResult?>(null)
    val locationResult: StateFlow<LocationResult?> = _locationResult

    private val _riskResults = MutableStateFlow<List<RiskResult>>(emptyList())
    val riskResults: StateFlow<List<RiskResult>> = _riskResults

    private val _behavioralPredictions = MutableStateFlow<Map<Long, PredictorOutput>>(emptyMap())
    val behavioralPredictions: StateFlow<Map<Long, PredictorOutput>> = _behavioralPredictions

    private val forgettingPredictor = app.services.forgettingPredictor
    private val forgettingLogDao = app.services.forgettingLogDao

    val geofenceRemindersEnabled: StateFlow<Boolean> =
        settingsRepository.locationFeaturesEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun hasBackgroundLocationPermission(): Boolean = geofenceHelper.hasBackgroundLocationPermission()

    /** Called after the permission is granted (or destinations change) to (re)register fences. */
    fun refreshGeofences() = viewModelScope.launch {
        if (geofenceRemindersEnabled.value && geofenceHelper.hasBackgroundLocationPermission()) {
            geofenceHelper.registerGeofences(savedDestinations.value)
        }
    }

    fun setGeofenceRemindersEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setLocationFeaturesEnabled(enabled)
        if (enabled) {
            refreshGeofences()
        } else {
            geofenceHelper.removeAllGeofences()
        }
    }

    // One-off celebration message for the UI to show as a Snackbar, then clear.
    private val _celebrationMessage = MutableStateFlow<String?>(null)
    val celebrationMessage: StateFlow<String?> = _celebrationMessage
    fun clearCelebration() { _celebrationMessage.value = null }

    private val destinationDao = app.services.destinationDao

    val savedDestinations = destinationDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveCurrentLocationAsDestination(name: String) = viewModelScope.launch {
        val loc = _locationResult.value
        if (loc is LocationResult.Success) {
            destinationDao.upsert(
                com.forgetless.ai.data.local.entity.SavedDestinationEntity(
                    name = name, latitude = loc.latitude, longitude = loc.longitude
                )
            )
            refreshGeofences() // picks up the newly saved destination if reminders are already on
        }
    }

    init {
        refreshLocationAndWeather()
        refreshGeofences() // re-arm in case they were cleared (e.g. after a reboot)
        refreshCalendarEvents()
        viewModelScope.launch {
            combine(activeHabits, allEvents, focusSessions) { _, _, _ -> Unit }.collect { recomputeRisk() }
        }
    }

    fun refreshCalendarEvents() = viewModelScope.launch {
        val canRead = calendarRepo.hasReadPermission()
        _hasCalendarPermission.value = canRead
        _hasCalendarWritePermission.value = calendarRepo.hasWritePermission()
        if (canRead) {
            _upcomingCalendarEvents.value = withContext(Dispatchers.IO) {
                calendarRepo.getUpcomingEvents(daysAhead = 7)
            }
        } else {
            _upcomingCalendarEvents.value = emptyList()
        }
    }

    fun candidateTriggerEpochMillis(dueAtMillis: Long?, reminderTimeMinutes: Int?): Long? {
        val minutes = reminderTimeMinutes ?: return dueAtMillis
        val zone = ZoneId.systemDefault()
        val date = if (dueAtMillis != null) {
            Instant.ofEpochMilli(dueAtMillis).atZone(zone).toLocalDate()
        } else {
            val nowTime = LocalTime.now()
            val candidateTime = LocalTime.of(minutes / 60, minutes % 60)
            if (candidateTime.isAfter(nowTime)) LocalDate.now() else LocalDate.now().plusDays(1)
        }
        return date.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli()
    }

    fun findSchedulingConflicts(dueAtMillis: Long?, reminderTimeMinutes: Int?): List<CalendarEventItem> {
        val candidate = candidateTriggerEpochMillis(dueAtMillis, reminderTimeMinutes) ?: return emptyList()
        return CalendarConflictChecker.findConflicts(candidate, 30, _upcomingCalendarEvents.value)
    }

    fun suggestConflictFreeMinutes(dueAtMillis: Long?, reminderTimeMinutes: Int?): Int? {
        val candidate = candidateTriggerEpochMillis(dueAtMillis, reminderTimeMinutes) ?: return null
        val freeEpoch = CalendarConflictChecker.suggestFreeSlotAfter(candidate, 30, _upcomingCalendarEvents.value)
        val local = Instant.ofEpochMilli(freeEpoch).atZone(ZoneId.systemDefault()).toLocalTime()
        return local.hour * 60 + local.minute
    }

    fun syncHabitToCalendar(habit: HabitEntity) = viewModelScope.launch {
        if (!calendarRepo.hasWritePermission()) {
            _celebrationMessage.value = "Calendar write permission is needed to add events."
            return@launch
        }
        val start = candidateTriggerEpochMillis(habit.dueAtEpochMillis, habit.reminderTimeMinutes)
            ?: (System.currentTimeMillis() + 3_600_000L)
        val ok = withContext(Dispatchers.IO) {
            calendarRepo.addTaskToDeviceCalendar(
                title = habit.name,
                description = habit.notes ?: "ForgetLess AI (${habit.category})",
                location = habit.destination,
                startEpochMillis = start
            )
        }
        if (ok) {
            refreshCalendarEvents()
            _celebrationMessage.value = "Added \"${habit.name}\" to your device calendar."
        } else {
            _celebrationMessage.value = "No writable calendar found on this device."
        }
    }

    fun createTaskFromVoice(
        parsed: ParsedVoiceTask,
        titleOverride: String,
        destinationOverride: String,
        reminderMinutesOverride: Int,
        alsoSyncCalendar: Boolean
    ) = viewModelScope.launch {
        val zone = ZoneId.systemDefault()
        val dueAtMillis = parsed.dueDateOffsetDays?.let { offset ->
            LocalDate.now().plusDays(offset.toLong())
                .atTime(reminderMinutesOverride / 60, reminderMinutesOverride % 60)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        }
        val entity = HabitEntity(
            name = titleOverride.trim(),
            category = "Voice",
            importance = parsed.importance,
            destination = destinationOverride.trim(),
            reminderTimeMinutes = reminderMinutesOverride,
            scheduledDaysMask = 127,
            createdAtEpochMillis = System.currentTimeMillis(),
            isOneOff = parsed.isOneOff,
            dueAtEpochMillis = dueAtMillis,
            recurrenceType = if (parsed.isOneOff) "NONE" else "DAILY"
        )
        val id = repo.saveHabit(entity)
        val saved = entity.copy(id = id)
        reminderScheduler.scheduleNextReminder(saved)
        if (alsoSyncCalendar && calendarRepo.hasWritePermission()) {
            syncHabitToCalendar(saved)
        } else {
            _celebrationMessage.value = "Created \"${saved.name}\" via Voice Assistant."
        }
    }

    fun executeVoiceStatusCommand(command: VoiceCommand): String {
        return when (command) {
            is VoiceCommand.MarkRemembered -> {
                val match = activeHabits.value.firstOrNull {
                    it.name.contains(command.itemName, ignoreCase = true)
                }
                if (match != null) {
                    markRemembered(match)
                    "Marked ${match.name} as remembered."
                } else {
                    "I couldn't find an item named ${command.itemName}."
                }
            }
            VoiceCommand.WhatsMyRisk -> {
                val top = riskResults.value.firstOrNull()
                if (top == null) "You have no habits tracked yet."
                else "Highest risk is ${top.habitName} at ${top.score} percent. ${top.suggestedAction}"
            }
            VoiceCommand.ReadTodayChecklist -> {
                val today = todayHabits.value
                if (today.isEmpty()) "You are all caught up for today."
                else "Today you still have ${today.take(5).joinToString(", ") { it.name }}."
            }
            is VoiceCommand.CreateTask -> "Ready to create ${command.parsed.title}."
            is VoiceCommand.Unknown -> "I didn't understand: ${command.heardText}"
        }
    }

    fun refreshLocationAndWeather() {
        viewModelScope.launch {
            if (!locationTracker.hasLocationPermission()) {
                _locationResult.value = LocationResult.PermissionDenied
                return@launch
            }
            _weatherState.value = WeatherState.Loading
            val result = locationTracker.getCurrentLocation()
            _locationResult.value = result
            if (result is LocationResult.Success) {
                _weatherState.value = weatherRepo.fetchWeather(result.latitude, result.longitude)
            }
        }
    }

    fun saveHabit(habit: HabitEntity, subtasks: List<SubtaskEntity>? = null) = viewModelScope.launch {
        if (habit.id != 0L) reminderScheduler.cancelReminder(habit.id)
        val id = if (subtasks != null) {
            repo.saveHabitWithSubtasks(habit, subtasks)
        } else {
            repo.saveHabit(habit)
        }
        val saved = habit.copy(id = id)
        if (!saved.isCompleted) {
            val logs = forgettingLogDao.getLogsForItem(saved.name)
            val pred = forgettingPredictor.predict(
                PredictorInput(
                    itemName = saved.name,
                    category = saved.category,
                    targetDayOfWeek = LocalDate.now().dayOfWeek.value,
                    reminderMinutes = saved.reminderTimeMinutes,
                    weatherCondition = null,
                    logs = logs
                )
            )
            reminderScheduler.scheduleNextReminder(saved, leadTimeMinutes = pred.leadTimeMinutes)
        }
    }

    fun toggleSubtask(subtask: SubtaskEntity) = viewModelScope.launch {
        repo.toggleSubtask(subtask)
    }

    fun addSubtask(habitId: Long, title: String) = viewModelScope.launch {
        repo.addSubtask(habitId, title)
    }

    fun deleteSubtask(subtask: SubtaskEntity) = viewModelScope.launch {
        repo.deleteSubtask(subtask)
    }

    fun reopenTask(habit: HabitEntity) = viewModelScope.launch {
        repo.reopenTask(habit)
        reminderScheduler.scheduleNextReminder(habit.copy(isCompleted = false))
    }

    fun snoozeOrReschedule(habit: HabitEntity, triggerAtEpochMillis: Long, label: String) = viewModelScope.launch {
        reminderScheduler.cancelReminder(habit.id)
        reminderScheduler.scheduleReminder(
            habitId = habit.id,
            habitName = habit.name,
            importance = habit.importance,
            triggerAtEpochMillis = triggerAtEpochMillis,
            soundUri = habit.customSoundUri
        )
        repo.recordSnoozed(habit.id)
        _celebrationMessage.value = "Rescheduled \"${habit.name}\" for $label"
    }

    fun deleteHabit(habit: HabitEntity) = viewModelScope.launch {
        reminderScheduler.cancelReminder(habit.id)
        repo.deleteHabitPermanently(habit)
    }

    fun markRemembered(habit: HabitEntity) = viewModelScope.launch {
        val weather = (_weatherState.value as? WeatherState.Success)?.snapshot
        // Celebrate BEFORE incrementing — we want "you've forgotten this often before, nice job"
        // based on history up to now, not after this event is already counted.
        if (habit.timesForgotten >= 3) {
            _celebrationMessage.value = "Nice! You've forgotten \"${habit.name}\" ${habit.timesForgotten} times before — not today 🎉"
        }
        val changed = repo.markRemembered(habit, if (weather?.isRainLikely == true) "rain" else null)
        if (changed) {
            reminderScheduler.cancelReminder(habit.id)
            if (!habit.isOneOff) {
                reminderScheduler.scheduleNextReminder(habit, skipToday = true)
            }
        } else _celebrationMessage.value = "Already logged for today. One tap is enough 😄"
    }

    fun markForgotten(habit: HabitEntity) = viewModelScope.launch {
        val weather = (_weatherState.value as? WeatherState.Success)?.snapshot
        val changed = repo.markForgotten(habit, if (weather?.isRainLikely == true) "rain" else null)
        if (changed && repo.todayResponseCount(habit.id) >= if (habit.reminderTime2Minutes != null) 2 else 1) {
            reminderScheduler.cancelReminder(habit.id)
            reminderScheduler.scheduleNextReminder(habit, skipToday = true)
        } else if (!changed) _celebrationMessage.value = "Today's reminder limit is already logged for this item."
    }

    private fun recomputeRisk() = viewModelScope.launch {
        val habits = activeHabits.value.filter { !it.isCompleted }
        val weather = (_weatherState.value as? WeatherState.Success)?.snapshot
        val recentLogs = forgettingLogDao.getRecentOnce()
        val completedFocusByHabit = focusSessions.value
            .filter { it.wasCompleted && it.habitId != null }
            .groupingBy { it.habitId!! }
            .eachCount()
        val today = Calendar.getInstance()
        val todayDow = LocalDate.now().dayOfWeek.value
        val weatherLabel = weather?.let { if (it.isRainLikely) "Rain" else "Clear" }
        val nowMillis = System.currentTimeMillis()
        val predictions = mutableMapOf<Long, PredictorOutput>()

        val results = habits.map { habit ->
            val recent = repo.recentEvents(habit.id, 20)
            val todayMask = 1 shl ((today.get(Calendar.DAY_OF_WEEK) + 5) % 7)
            val isMatchingDay = (habit.scheduledDaysMask and todayMask) != 0
            val pred = forgettingPredictor.predict(
                PredictorInput(
                    itemName = habit.name,
                    category = habit.category,
                    targetDayOfWeek = todayDow,
                    reminderMinutes = habit.reminderTimeMinutes,
                    weatherCondition = weatherLabel,
                    logs = recentLogs
                )
            )
            predictions[habit.id] = pred
            riskEngine.evaluate(
                habit = habit,
                recentEvents = recent,
                isHeadingToMatchingDestination = isMatchingDay,
                isRainForecast = weather?.isRainLikely ?: false,
                alreadyCheckedToday = habit.lastUsedAtEpochMillis?.let { isToday(it) } ?: false,
                nowEpochMillis = nowMillis,
                focusSessionsForHabit = completedFocusByHabit[habit.id] ?: 0
            )
        }.sortedByDescending { it.priorityScore }
        _behavioralPredictions.value = predictions
        _riskResults.value = results
    }

    private fun isToday(epochMillis: Long): Boolean {
        val a = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val b = Calendar.getInstance()
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    private fun isTodayOrPast(epochMillis: Long): Boolean {
        val endOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        return epochMillis <= endOfToday
    }

    private fun isResolvedForToday(habit: HabitEntity, events: List<HabitEventEntity>): Boolean {
        val start = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0) }.timeInMillis
        val responses = events.count { it.habitId == habit.id && it.timestampEpochMillis >= start && (it.type == com.forgetless.ai.data.local.entity.EventType.REMEMBERED || it.type == com.forgetless.ai.data.local.entity.EventType.FORGOTTEN) }
        val max = if (habit.reminderTime2Minutes != null) 2 else 1
        return responses >= max || events.any { it.habitId == habit.id && it.timestampEpochMillis >= start && it.type == com.forgetless.ai.data.local.entity.EventType.REMEMBERED }
    }

    private fun nextTriggerFor(minutesSinceMidnight: Int): Long {
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, minutesSinceMidnight / 60); set(Calendar.MINUTE, minutesSinceMidnight % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        if (cal.before(Calendar.getInstance())) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }
}
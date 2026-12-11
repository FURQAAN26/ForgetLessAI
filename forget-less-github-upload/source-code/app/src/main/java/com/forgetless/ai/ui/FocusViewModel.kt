package com.forgetless.ai.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.domain.focus.AmbientSoundEngine
import com.forgetless.ai.domain.focus.CategoryFocusStat
import com.forgetless.ai.domain.focus.DailyFocusBar
import com.forgetless.ai.domain.focus.FocusRules
import com.forgetless.ai.domain.focus.FocusStatsSummary
import com.forgetless.ai.domain.focus.ForestStage
import com.forgetless.ai.domain.focus.WhiteNoisePreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

enum class FocusPhase { IDLE, FOCUS, FOCUS_DONE, BREAK }

enum class FocusTaskDue(val label: String) {
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    DAILY("Daily Habit")
}

data class FocusUiState(
    val phase: FocusPhase = FocusPhase.IDLE,
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val longBreakInterval: Int = 4,
    val completedCycleCount: Int = 0,
    val isLongBreakActive: Boolean = false,
    val autoStartBreak: Boolean = false,
    val autoStartNextPomodoro: Boolean = false,
    val strictMode: Boolean = false,
    val whiteNoise: WhiteNoisePreset = WhiteNoisePreset.OFF,
    val whiteNoiseVolume: Float = 0.45f,
    val isPreviewingSound: Boolean = false,
    val dailyGoalMinutes: Int = 120,
    val remainingSeconds: Int = 25 * 60,
    val totalPhaseSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val distractionFree: Boolean = false,
    val selectedHabit: HabitEntity? = null,
    val lastAwardedXp: Int? = null
) {
    val progress: Float
        get() = if (totalPhaseSeconds <= 0) 0f
        else 1f - (remainingSeconds.toFloat() / totalPhaseSeconds.toFloat())
}

class FocusViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ForgetLessApp
    private val focusDao = app.services.focusSessionDao
    private val habitRepository = app.services.habitRepository
    private val settingsRepository = app.services.settingsRepository
    private val soundEngine = AmbientSoundEngine()

    val availableTasks: StateFlow<List<HabitEntity>> = habitRepository.observeActiveHabits()
        .map { list -> list.filter { !it.isCompleted } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allHabits: StateFlow<List<HabitEntity>> = habitRepository.observeAllHabits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<FocusSessionEntity>> = focusDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val statsSummary: StateFlow<FocusStatsSummary> = sessions
        .map { list -> FocusRules.summarize(list, startOfTodayMillis()) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            FocusStatsSummary(0, 0, 0, 0)
        )

    val pomodoroEstimates: StateFlow<Map<Long, Int>> = settingsRepository.pomodoroEstimates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val completedPomodorosByHabit: StateFlow<Map<Long, Int>> = sessions
        .map { list -> FocusRules.countPomodorosByHabit(list) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val weeklyBars: StateFlow<List<DailyFocusBar>> = sessions
        .map { list -> FocusRules.dailyFocusBreakdown(list, System.currentTimeMillis(), days = 7) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categoryStats: StateFlow<List<CategoryFocusStat>> = combine(sessions, allHabits) { s, h ->
        FocusRules.categoryFocusBreakdown(s, h)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val forestStage: StateFlow<ForestStage> = statsSummary
        .map { FocusRules.forestStageFor(it.completedSessions) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FocusRules.forestStageFor(0))

    private val _uiState = MutableStateFlow(FocusUiState())
    val uiState: StateFlow<FocusUiState> = _uiState

    private var tickerJob: Job? = null
    private var targetEndElapsedMs: Long = 0L
    private var sessionStartEpochMs: Long = 0L

    init {
        viewModelScope.launch {
            settingsRepository.pomodoroAutoBreak.collect { v ->
                _uiState.value = _uiState.value.copy(autoStartBreak = v)
            }
        }
        viewModelScope.launch {
            settingsRepository.pomodoroAutoNext.collect { v ->
                _uiState.value = _uiState.value.copy(autoStartNextPomodoro = v)
            }
        }
        viewModelScope.launch {
            settingsRepository.pomodoroStrictMode.collect { v ->
                _uiState.value = _uiState.value.copy(strictMode = v)
            }
        }
        viewModelScope.launch {
            settingsRepository.pomodoroLongBreakMinutes.collect { v ->
                _uiState.value = _uiState.value.copy(longBreakMinutes = v)
            }
        }
        viewModelScope.launch {
            settingsRepository.pomodoroLongBreakInterval.collect { v ->
                _uiState.value = _uiState.value.copy(longBreakInterval = v)
            }
        }
        viewModelScope.launch {
            settingsRepository.pomodoroDailyGoalMinutes.collect { v ->
                _uiState.value = _uiState.value.copy(dailyGoalMinutes = v)
            }
        }
        viewModelScope.launch {
            settingsRepository.pomodoroWhiteNoise.collect { raw ->
                val preset = runCatching { WhiteNoisePreset.valueOf(raw) }.getOrDefault(WhiteNoisePreset.OFF)
                _uiState.value = _uiState.value.copy(whiteNoise = preset)
            }
        }
    }

    fun selectTask(habit: HabitEntity?) {
        if (_uiState.value.phase != FocusPhase.IDLE) return
        _uiState.value = _uiState.value.copy(selectedHabit = habit)
    }

    fun startFocusForTask(habit: HabitEntity) {
        if (_uiState.value.phase != FocusPhase.IDLE) return
        _uiState.value = _uiState.value.copy(selectedHabit = habit)
        startFocus(enterDistractionFree = true)
    }

    fun setFocusMinutes(minutes: Int) {
        if (_uiState.value.phase != FocusPhase.IDLE) return
        val clamped = minutes.coerceIn(1, 180)
        _uiState.value = _uiState.value.copy(
            focusMinutes = clamped,
            remainingSeconds = clamped * 60,
            totalPhaseSeconds = clamped * 60
        )
    }

    fun setBreakMinutes(minutes: Int) {
        if (_uiState.value.phase != FocusPhase.IDLE) return
        _uiState.value = _uiState.value.copy(breakMinutes = minutes.coerceIn(1, 60))
    }

    fun setLongBreakMinutes(minutes: Int) = viewModelScope.launch {
        settingsRepository.setPomodoroLongBreakMinutes(minutes)
    }

    fun setLongBreakInterval(interval: Int) = viewModelScope.launch {
        settingsRepository.setPomodoroLongBreakInterval(interval)
    }

    fun setAutoStartBreak(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setPomodoroAutoBreak(enabled)
    }

    fun setAutoStartNextPomodoro(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setPomodoroAutoNext(enabled)
    }

    fun setStrictMode(enabled: Boolean) = viewModelScope.launch {
        if (_uiState.value.phase == FocusPhase.FOCUS && _uiState.value.strictMode && !enabled) return@launch
        settingsRepository.setPomodoroStrictMode(enabled)
    }

    fun setDailyGoalMinutes(minutes: Int) = viewModelScope.launch {
        settingsRepository.setPomodoroDailyGoalMinutes(minutes)
    }

    fun selectWhiteNoise(preset: WhiteNoisePreset) {
        viewModelScope.launch { settingsRepository.setPomodoroWhiteNoise(preset.name) }
        val state = _uiState.value
        val activeFocus = state.phase == FocusPhase.FOCUS && state.isRunning
        _uiState.value = state.copy(whiteNoise = preset, isPreviewingSound = !activeFocus && preset != WhiteNoisePreset.OFF)
        if (preset == WhiteNoisePreset.OFF) {
            soundEngine.stop()
        } else {
            soundEngine.start(preset)
        }
    }

    fun stopSoundPreview() {
        val state = _uiState.value
        if (state.isPreviewingSound) {
            _uiState.value = state.copy(isPreviewingSound = false)
            if (state.phase != FocusPhase.FOCUS || !state.isRunning) {
                soundEngine.stop()
            }
        }
    }

    fun setWhiteNoiseVolume(volume: Float) {
        val clamped = volume.coerceIn(0.05f, 1.0f)
        soundEngine.updateVolume(clamped)
        _uiState.value = _uiState.value.copy(whiteNoiseVolume = clamped)
    }

    fun setDistractionFree(enabled: Boolean) {
        val state = _uiState.value
        if (state.phase == FocusPhase.FOCUS && state.strictMode && !enabled) return
        _uiState.value = state.copy(distractionFree = enabled)
    }

    fun clearLastAwardedXp() {
        _uiState.value = _uiState.value.copy(lastAwardedXp = null)
    }

    fun quickAddTask(
        title: String,
        category: String,
        importance: ImportanceLevel,
        estimatedPomodoros: Int,
        dueOption: FocusTaskDue
    ) = viewModelScope.launch {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return@launch
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val dueAtMillis = when (dueOption) {
            FocusTaskDue.TODAY -> LocalDate.now().atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
            FocusTaskDue.TOMORROW -> LocalDate.now().plusDays(1).atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
            FocusTaskDue.DAILY -> null
        }
        val entity = HabitEntity(
            name = cleanTitle,
            category = category.trim().ifBlank { "Focus" },
            importance = importance,
            destination = "",
            scheduledDaysMask = 127,
            createdAtEpochMillis = now,
            isOneOff = dueOption != FocusTaskDue.DAILY,
            dueAtEpochMillis = dueAtMillis,
            recurrenceType = if (dueOption == FocusTaskDue.DAILY) "DAILY" else "NONE"
        )
        val savedId = habitRepository.saveHabit(entity)
        settingsRepository.setPomodoroEstimate(savedId, estimatedPomodoros)
        if (_uiState.value.phase == FocusPhase.IDLE && _uiState.value.selectedHabit == null) {
            _uiState.value = _uiState.value.copy(selectedHabit = entity.copy(id = savedId))
        }
    }

    fun setTaskEstimatedPomodoros(habitId: Long, count: Int) = viewModelScope.launch {
        settingsRepository.setPomodoroEstimate(habitId, count)
    }

    fun completeTask(habit: HabitEntity) = viewModelScope.launch {
        habitRepository.markRemembered(habit)
        if (_uiState.value.selectedHabit?.id == habit.id && _uiState.value.phase == FocusPhase.IDLE) {
            _uiState.value = _uiState.value.copy(selectedHabit = null)
        }
    }

    fun startFocus(enterDistractionFree: Boolean = true) {
        val current = _uiState.value
        val totalSecs = current.focusMinutes * 60
        sessionStartEpochMs = System.currentTimeMillis()
        targetEndElapsedMs = SystemClock.elapsedRealtime() + totalSecs * 1000L
        _uiState.value = current.copy(
            phase = FocusPhase.FOCUS,
            remainingSeconds = totalSecs,
            totalPhaseSeconds = totalSecs,
            isRunning = true,
            isLongBreakActive = false,
            isPreviewingSound = false,
            distractionFree = enterDistractionFree || current.strictMode,
            lastAwardedXp = null
        )
        if (current.whiteNoise != WhiteNoisePreset.OFF) {
            soundEngine.updateVolume(current.whiteNoiseVolume)
            soundEngine.start(current.whiteNoise)
        }
        startTicker()
    }

    fun togglePause() {
        val current = _uiState.value
        if (current.phase == FocusPhase.FOCUS && current.strictMode) return
        if (current.phase != FocusPhase.FOCUS && current.phase != FocusPhase.BREAK) return
        if (current.isRunning) {
            tickerJob?.cancel()
            soundEngine.stop()
            val rem = ((targetEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000L).toInt()
            _uiState.value = current.copy(isRunning = false, remainingSeconds = rem)
        } else {
            targetEndElapsedMs = SystemClock.elapsedRealtime() + current.remainingSeconds * 1000L
            _uiState.value = current.copy(isRunning = true)
            if (current.phase == FocusPhase.FOCUS && current.whiteNoise != WhiteNoisePreset.OFF) {
                soundEngine.start(current.whiteNoise)
            }
            startTicker()
        }
    }

    fun stopSession(markCompleted: Boolean = false) {
        tickerJob?.cancel()
        soundEngine.stop()
        val current = _uiState.value
        if (current.phase == FocusPhase.FOCUS && markCompleted) {
            val elapsedMinutes = ((current.totalPhaseSeconds - current.remainingSeconds) / 60)
                .coerceAtLeast(1)
            persistCompletedSession(current, actualMinutes = elapsedMinutes)
            return
        }
        if (current.phase == FocusPhase.FOCUS && !markCompleted) {
            val elapsedMinutes = ((current.totalPhaseSeconds - current.remainingSeconds) / 60).coerceAtLeast(0)
            if (elapsedMinutes >= 1) {
                val taskTitle = current.selectedHabit?.name ?: "Deep Focus"
                viewModelScope.launch {
                    focusDao.insert(
                        FocusSessionEntity(
                            habitId = current.selectedHabit?.id,
                            taskTitle = taskTitle,
                            focusMinutes = elapsedMinutes,
                            breakMinutes = current.breakMinutes,
                            startedAtEpochMillis = if (sessionStartEpochMs > 0L) sessionStartEpochMs else System.currentTimeMillis(),
                            completedAtEpochMillis = System.currentTimeMillis(),
                            wasCompleted = false,
                            xpEarned = 0
                        )
                    )
                }
            }
        }
        resetToIdle()
    }

    fun startBreak() {
        val current = _uiState.value
        val useLong = FocusRules.isLongBreakDue(current.completedCycleCount, current.longBreakInterval)
        val mins = if (useLong) current.longBreakMinutes else current.breakMinutes
        val breakSecs = mins * 60
        targetEndElapsedMs = SystemClock.elapsedRealtime() + breakSecs * 1000L
        soundEngine.stop()
        _uiState.value = current.copy(
            phase = FocusPhase.BREAK,
            remainingSeconds = breakSecs,
            totalPhaseSeconds = breakSecs,
            isRunning = true,
            isLongBreakActive = useLong,
            distractionFree = false
        )
        startTicker()
    }

    fun skipBreak() {
        tickerJob?.cancel()
        soundEngine.stop()
        resetToIdle()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (true) {
                val remainingMs = targetEndElapsedMs - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) {
                    onTimerFinished()
                    break
                }
                val remSec = ((remainingMs + 999L) / 1000L).toInt()
                if (remSec != _uiState.value.remainingSeconds) {
                    _uiState.value = _uiState.value.copy(remainingSeconds = remSec)
                }
                delay(250L)
            }
        }
    }

    private fun onTimerFinished() {
        val current = _uiState.value
        when (current.phase) {
            FocusPhase.FOCUS -> {
                soundEngine.stop()
                soundEngine.playCompletionChime(app, isBreakDone = false)
                persistCompletedSession(current, actualMinutes = current.focusMinutes)
            }
            FocusPhase.BREAK -> {
                soundEngine.playCompletionChime(app, isBreakDone = true)
                if (current.autoStartNextPomodoro) {
                    startFocus(enterDistractionFree = true)
                } else {
                    resetToIdle()
                }
            }
            else -> Unit
        }
    }

    private fun persistCompletedSession(state: FocusUiState, actualMinutes: Int) {
        val xp = FocusRules.calculateXp(actualMinutes, completed = true)
        val taskTitle = state.selectedHabit?.name ?: "Deep Focus"
        val nextCycleCount = state.completedCycleCount + 1
        viewModelScope.launch {
            focusDao.insert(
                FocusSessionEntity(
                    habitId = state.selectedHabit?.id,
                    taskTitle = taskTitle,
                    focusMinutes = actualMinutes,
                    breakMinutes = state.breakMinutes,
                    startedAtEpochMillis = if (sessionStartEpochMs > 0L) sessionStartEpochMs else System.currentTimeMillis(),
                    completedAtEpochMillis = System.currentTimeMillis(),
                    wasCompleted = true,
                    xpEarned = xp
                )
            )
        }
        val updated = state.copy(
            phase = FocusPhase.FOCUS_DONE,
            remainingSeconds = 0,
            isRunning = false,
            distractionFree = false,
            completedCycleCount = nextCycleCount,
            lastAwardedXp = xp
        )
        _uiState.value = updated
        if (updated.autoStartBreak) {
            startBreak()
        }
    }

    private fun resetToIdle() {
        val current = _uiState.value
        val totalSecs = current.focusMinutes * 60
        _uiState.value = current.copy(
            phase = FocusPhase.IDLE,
            remainingSeconds = totalSecs,
            totalPhaseSeconds = totalSecs,
            isRunning = false,
            isLongBreakActive = false,
            distractionFree = false
        )
    }

    private fun startOfTodayMillis(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    override fun onCleared() {
        super.onCleared()
        tickerJob?.cancel()
        soundEngine.stop()
    }
}

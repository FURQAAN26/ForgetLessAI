package com.forgetless.ai.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.domain.focus.FocusRules
import com.forgetless.ai.domain.focus.FocusStatsSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class FocusPhase { IDLE, FOCUS, FOCUS_DONE, BREAK }

data class FocusUiState(
    val phase: FocusPhase = FocusPhase.IDLE,
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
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

    val availableTasks: StateFlow<List<HabitEntity>> = app.services.habitRepository.observeActiveHabits()
        .map { list -> list.filter { !it.isCompleted } }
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

    private val _uiState = MutableStateFlow(FocusUiState())
    val uiState: StateFlow<FocusUiState> = _uiState

    private var tickerJob: Job? = null
    private var targetEndElapsedMs: Long = 0L
    private var sessionStartEpochMs: Long = 0L

    fun selectTask(habit: HabitEntity?) {
        if (_uiState.value.phase != FocusPhase.IDLE) return
        _uiState.value = _uiState.value.copy(selectedHabit = habit)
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

    fun setDistractionFree(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(distractionFree = enabled)
    }

    fun clearLastAwardedXp() {
        _uiState.value = _uiState.value.copy(lastAwardedXp = null)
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
            distractionFree = enterDistractionFree,
            lastAwardedXp = null
        )
        startTicker()
    }

    fun togglePause() {
        val current = _uiState.value
        if (current.phase != FocusPhase.FOCUS && current.phase != FocusPhase.BREAK) return
        if (current.isRunning) {
            tickerJob?.cancel()
            val rem = ((targetEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) / 1000L).toInt()
            _uiState.value = current.copy(isRunning = false, remainingSeconds = rem)
        } else {
            targetEndElapsedMs = SystemClock.elapsedRealtime() + current.remainingSeconds * 1000L
            _uiState.value = current.copy(isRunning = true)
            startTicker()
        }
    }

    fun stopSession(markCompleted: Boolean = false) {
        tickerJob?.cancel()
        val current = _uiState.value
        if (current.phase == FocusPhase.FOCUS && markCompleted) {
            val elapsedMinutes = ((current.totalPhaseSeconds - current.remainingSeconds) / 60)
                .coerceAtLeast(1)
            persistCompletedSession(current, actualMinutes = elapsedMinutes)
            return
        }
        resetToIdle()
    }

    fun startBreak() {
        val current = _uiState.value
        val breakSecs = current.breakMinutes * 60
        targetEndElapsedMs = SystemClock.elapsedRealtime() + breakSecs * 1000L
        _uiState.value = current.copy(
            phase = FocusPhase.BREAK,
            remainingSeconds = breakSecs,
            totalPhaseSeconds = breakSecs,
            isRunning = true,
            distractionFree = false
        )
        startTicker()
    }

    fun skipBreak() {
        tickerJob?.cancel()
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
            FocusPhase.FOCUS -> persistCompletedSession(current, actualMinutes = current.focusMinutes)
            FocusPhase.BREAK -> resetToIdle()
            else -> Unit
        }
    }

    private fun persistCompletedSession(state: FocusUiState, actualMinutes: Int) {
        val xp = FocusRules.calculateXp(actualMinutes, completed = true)
        val taskTitle = state.selectedHabit?.name ?: "Deep Focus"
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
        _uiState.value = state.copy(
            phase = FocusPhase.FOCUS_DONE,
            remainingSeconds = 0,
            isRunning = false,
            distractionFree = false,
            lastAwardedXp = xp
        )
    }

    private fun resetToIdle() {
        val current = _uiState.value
        val totalSecs = current.focusMinutes * 60
        _uiState.value = current.copy(
            phase = FocusPhase.IDLE,
            remainingSeconds = totalSecs,
            totalPhaseSeconds = totalSecs,
            isRunning = false,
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
    }
}

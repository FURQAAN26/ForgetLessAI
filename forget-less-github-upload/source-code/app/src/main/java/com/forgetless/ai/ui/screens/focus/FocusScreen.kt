package com.forgetless.ai.ui.screens.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.domain.focus.CategoryFocusStat
import com.forgetless.ai.domain.focus.DailyFocusBar
import com.forgetless.ai.domain.focus.FocusRules
import com.forgetless.ai.domain.focus.WhiteNoisePreset
import com.forgetless.ai.ui.FocusPhase
import com.forgetless.ai.ui.FocusTaskDue
import com.forgetless.ai.ui.FocusUiState
import com.forgetless.ai.ui.FocusViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.theme.CyanAccent
import com.forgetless.ai.ui.theme.Indigo40
import com.forgetless.ai.ui.theme.RiskHigh
import com.forgetless.ai.ui.theme.RiskLow
import com.forgetless.ai.ui.theme.RiskModerate
import com.forgetless.ai.ui.theme.Teal40
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class FocusTab(val label: String) {
    TIMER("Pomodoro"),
    TASKS("Tasks"),
    REPORT("Report")
}

private enum class TaskFilter(val label: String) {
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    ALL("All Tasks")
}

@Composable
fun FocusScreen(viewModel: FocusViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val tasks by viewModel.availableTasks.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val stats by viewModel.statsSummary.collectAsState()
    val estimates by viewModel.pomodoroEstimates.collectAsState()
    val completedCounts by viewModel.completedPomodorosByHabit.collectAsState()
    val weeklyBars by viewModel.weeklyBars.collectAsState()
    val categoryStats by viewModel.categoryStats.collectAsState()
    val forestStage by viewModel.forestStage.collectAsState()

    var activeTab by remember { mutableStateOf(FocusTab.TIMER) }
    var taskFilter by remember { mutableStateOf(TaskFilter.TODAY) }
    var showSoundDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var quickTaskText by remember { mutableStateOf("") }
    var estimateEditTask by remember { mutableStateOf<HabitEntity?>(null) }
    var showGiveUpConfirm by remember { mutableStateOf(false) }

    if (uiState.distractionFree && (uiState.phase == FocusPhase.FOCUS || uiState.phase == FocusPhase.BREAK)) {
        DistractionFreeFocusSurface(
            state = uiState,
            onTogglePause = viewModel::togglePause,
            onExitDistractionFree = { viewModel.setDistractionFree(false) },
            onCompleteEarly = { viewModel.stopSession(markCompleted = true) },
            onStop = {
                if (uiState.strictMode && uiState.phase == FocusPhase.FOCUS) {
                    showGiveUpConfirm = true
                } else {
                    viewModel.stopSession(markCompleted = false)
                }
            },
            onOpenWhiteNoise = { showSoundDialog = true }
        )

        if (showSoundDialog) {
            WhiteNoiseDialog(
                selected = uiState.whiteNoise,
                volume = uiState.whiteNoiseVolume,
                onSelect = viewModel::selectWhiteNoise,
                onVolumeChange = viewModel::setWhiteNoiseVolume,
                onDismiss = {
                    viewModel.stopSoundPreview()
                    showSoundDialog = false
                }
            )
        }

        if (showGiveUpConfirm) {
            AlertDialog(
                onDismissRequest = { showGiveUpConfirm = false },
                title = { Text("Give up Strict Pomodoro?") },
                text = { Text("Strict Mode is active. Quitting now earns 0 XP and logs this session as interrupted.") },
                confirmButton = {
                    TextButton(onClick = {
                        showGiveUpConfirm = false
                        viewModel.stopSession(markCompleted = false)
                    }) { Text("Give Up", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { showGiveUpConfirm = false }) { Text("Keep Focusing") }
                }
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Focus To-Do Studio",
                subtitle = "Pomodoro cycles, ambient white noise, task estimates & analytics"
            )
        }

        // Top 3-tab bar inspired by Focus To-Do
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FocusTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeTab = tab }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (tab) {
                                    FocusTab.TASKS -> "${tab.label} (${tasks.size})"
                                    else -> tab.label
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        uiState.lastAwardedXp?.let { xp ->
            item {
                FuturisticCard(accentColor = RiskLow) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Pomodoro Complete!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Earned +$xp XP • Cycle ${uiState.completedCycleCount}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = viewModel::clearLastAwardedXp) { Text("Dismiss") }
                    }
                }
            }
        }

        when (activeTab) {
            FocusTab.TIMER -> {
                item {
                    val goalPct = (stats.todayFocusMinutes.toFloat() / uiState.dailyGoalMinutes.coerceAtLeast(1))
                        .coerceIn(0f, 1f)
                    FuturisticCard(accentColor = CyanAccent.copy(alpha = 0.45f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Today: ${stats.todayFocusMinutes}m / ${uiState.dailyGoalMinutes}m goal",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                "${sessions.count { it.wasCompleted && isToday(it.completedAtEpochMillis) }} Pomodoros",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanAccent
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { goalPct },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                        )
                    }
                }

                item {
                    FuturisticCard(accentColor = MaterialTheme.colorScheme.primary) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val currentCycleNumber = (uiState.completedCycleCount % uiState.longBreakInterval) + 1
                            val phaseLabel = when (uiState.phase) {
                                FocusPhase.IDLE -> if (uiState.strictMode) "POMODORO #$currentCycleNumber • STRICT" else "POMODORO #$currentCycleNumber"
                                FocusPhase.FOCUS -> if (uiState.isRunning) {
                                    if (uiState.strictMode) "STRICT FOCUS LOCKED" else "DEEP FOCUS"
                                } else "PAUSED"
                                FocusPhase.FOCUS_DONE -> "POMODORO COMPLETE"
                                FocusPhase.BREAK -> if (uiState.isLongBreakActive) "LONG BREAK" else "SHORT BREAK"
                            }
                            val ringColor = when (uiState.phase) {
                                FocusPhase.BREAK -> Teal40
                                FocusPhase.FOCUS_DONE -> RiskLow
                                else -> if (uiState.strictMode) RiskModerate else Indigo40
                            }

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(phaseLabel, ringColor)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { showSoundDialog = true }) {
                                        Icon(
                                            Icons.Filled.MusicNote,
                                            contentDescription = "White Noise",
                                            tint = if (uiState.whiteNoise != WhiteNoisePreset.OFF) CyanAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { showSettingsDialog = true }) {
                                        Icon(Icons.Filled.Settings, contentDescription = "Pomodoro Settings")
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            // Selected task banner
                            val sel = uiState.selectedHabit
                            val selDone = sel?.let { completedCounts[it.id] ?: 0 } ?: 0
                            val selEst = sel?.let { estimates[it.id] ?: 1 } ?: 0
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.clickable(enabled = uiState.phase == FocusPhase.IDLE) {
                                    activeTab = FocusTab.TASKS
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp), tint = CyanAccent)
                                    Text(
                                        text = if (sel != null) "${sel.name} ($selDone/$selEst Pomodoros)" else "General Deep Focus — Tap to pick a task",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            FocusTimerRing(
                                progress = if (uiState.phase == FocusPhase.IDLE) 0f else uiState.progress,
                                timeText = formatMmSs(uiState.remainingSeconds),
                                subtitle = if (uiState.phase == FocusPhase.BREAK) {
                                    if (uiState.isLongBreakActive) "Recharge (${uiState.longBreakMinutes}m)" else "Rest eyes (${uiState.breakMinutes}m)"
                                } else {
                                    uiState.selectedHabit?.name ?: "Stay locked in"
                                },
                                color = ringColor
                            )

                            Spacer(Modifier.height(12.dp))

                            // Cycle indicator dots toward Long Break
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val filledInCycle = uiState.completedCycleCount % uiState.longBreakInterval
                                repeat(uiState.longBreakInterval) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (idx < filledInCycle) CyanAccent
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            )
                                    )
                                }
                                Text(
                                    "Long break every ${uiState.longBreakInterval}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            // Quick Focus To-Do Feature Pills: White Noise + Strict Mode
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                            ) {
                                AssistChip(
                                    onClick = { showSoundDialog = true },
                                    leadingIcon = { Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Sound: ${uiState.whiteNoise.label}") }
                                )
                                FilterChip(
                                    selected = uiState.strictMode,
                                    enabled = uiState.phase != FocusPhase.FOCUS,
                                    onClick = { viewModel.setStrictMode(!uiState.strictMode) },
                                    leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Strict Mode") }
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            when (uiState.phase) {
                                FocusPhase.IDLE -> {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.startFocus(enterDistractionFree = true) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Start Focus")
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.startFocus(enterDistractionFree = false) }
                                        ) {
                                            Text("Standard")
                                        }
                                    }
                                }
                                FocusPhase.FOCUS -> {
                                    if (uiState.strictMode) {
                                        TextButton(onClick = { showGiveUpConfirm = true }) {
                                            Text("Emergency Give Up", color = MaterialTheme.colorScheme.error)
                                        }
                                    } else {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = viewModel::togglePause,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    if (uiState.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                    contentDescription = null
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (uiState.isRunning) "Pause" else "Resume")
                                            }
                                            OutlinedButton(onClick = { viewModel.setDistractionFree(true) }) {
                                                Icon(Icons.Filled.Fullscreen, contentDescription = "Distraction-free")
                                            }
                                            OutlinedButton(onClick = { viewModel.stopSession(markCompleted = true) }) {
                                                Text("Finish")
                                            }
                                        }
                                        TextButton(onClick = { viewModel.stopSession(markCompleted = false) }) {
                                            Text("Cancel session", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                                FocusPhase.FOCUS_DONE -> {
                                    val nextBreakIsLong = FocusRules.isLongBreakDue(uiState.completedCycleCount, uiState.longBreakInterval)
                                    val nextBreakMins = if (nextBreakIsLong) uiState.longBreakMinutes else uiState.breakMinutes
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = viewModel::startBreak,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Start ${nextBreakMins}m ${if (nextBreakIsLong) "Long " else ""}Break")
                                        }
                                        OutlinedButton(onClick = viewModel::skipBreak) {
                                            Text("Done")
                                        }
                                    }
                                }
                                FocusPhase.BREAK -> {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = viewModel::togglePause,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (uiState.isRunning) "Pause Break" else "Resume Break")
                                        }
                                        OutlinedButton(onClick = viewModel::skipBreak) {
                                            Text("Skip Break")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (uiState.phase == FocusPhase.IDLE) {
                    item {
                        FuturisticCard {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Quick Task Switcher", style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { showAddTaskDialog = true }) { Text("+ New Task") }
                            }
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = uiState.selectedHabit == null,
                                    onClick = { viewModel.selectTask(null) },
                                    label = { Text("General Focus") }
                                )
                                tasks.forEach { task ->
                                    val done = completedCounts[task.id] ?: 0
                                    val est = estimates[task.id] ?: 1
                                    FilterChip(
                                        selected = uiState.selectedHabit?.id == task.id,
                                        onClick = { viewModel.selectTask(task) },
                                        label = { Text("${task.name} ($done/$est)") }
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Text("Duration: ${uiState.focusMinutes}m focus / ${uiState.breakMinutes}m break", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(15, 25, 45, 60, 90).forEach { mins ->
                                    FilterChip(
                                        selected = uiState.focusMinutes == mins,
                                        onClick = { viewModel.setFocusMinutes(mins) },
                                        label = { Text("${mins}m") }
                                    )
                                }
                            }
                            Slider(
                                value = uiState.focusMinutes.toFloat(),
                                onValueChange = { viewModel.setFocusMinutes(it.toInt()) },
                                valueRange = 5f..120f
                            )
                        }
                    }
                }
            }

            FocusTab.TASKS -> {
                item {
                    FuturisticCard(accentColor = CyanAccent.copy(alpha = 0.55f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = quickTaskText,
                                onValueChange = { quickTaskText = it },
                                placeholder = { Text("Quick add task (e.g. Revise DBMS)...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (quickTaskText.isNotBlank()) {
                                        viewModel.quickAddTask(
                                            title = quickTaskText,
                                            category = "Study",
                                            importance = ImportanceLevel.MEDIUM,
                                            estimatedPomodoros = 2,
                                            dueOption = when (taskFilter) {
                                                TaskFilter.TOMORROW -> FocusTaskDue.TOMORROW
                                                else -> FocusTaskDue.TODAY
                                            }
                                        )
                                        quickTaskText = ""
                                    } else {
                                        showAddTaskDialog = true
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.AddCircle, contentDescription = "Add focus task", tint = CyanAccent, modifier = Modifier.size(32.dp))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TaskFilter.entries.forEach { f ->
                                    FilterChip(
                                        selected = taskFilter == f,
                                        onClick = { taskFilter = f },
                                        label = { Text(f.label) }
                                    )
                                }
                            }
                            TextButton(onClick = { showAddTaskDialog = true }) { Text("Options") }
                        }
                    }
                }

                val filteredTasks = filterTasks(tasks, taskFilter)
                if (filteredTasks.isEmpty()) {
                    item {
                        FuturisticCard {
                            Text(
                                "No active tasks in ${taskFilter.label}. Add one above and tap Play to launch a Pomodoro.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredTasks, key = { it.id }) { task ->
                        val done = completedCounts[task.id] ?: 0
                        val est = estimates[task.id] ?: 1
                        FocusToDoTaskCard(
                            habit = task,
                            completedPomodoros = done,
                            estimatedPomodoros = est,
                            isSelected = uiState.selectedHabit?.id == task.id,
                            canStart = uiState.phase == FocusPhase.IDLE,
                            onComplete = { viewModel.completeTask(task) },
                            onEditEstimate = { estimateEditTask = task },
                            onStartFocus = {
                                viewModel.startFocusForTask(task)
                                activeTab = FocusTab.TIMER
                            }
                        )
                    }
                }
            }

            FocusTab.REPORT -> {
                item {
                    val goalTarget = forestStage.nextMilestoneSessions.coerceAtLeast(1)
                    val stagePct = if (forestStage.stageIndex >= 5) 1f else {
                        (stats.completedSessions.toFloat() / goalTarget.toFloat()).coerceIn(0f, 1f)
                    }
                    FuturisticCard(accentColor = Teal40.copy(alpha = 0.7f)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                StatusPill("FOCUS FOREST • LVL ${forestStage.stageIndex}", Teal40)
                                Spacer(Modifier.height(6.dp))
                                Text(forestStage.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(forestStage.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Filled.Park, contentDescription = null, tint = RiskLow, modifier = Modifier.size(44.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { stagePct },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                        )
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FocusStatTile("Today", "${stats.todayFocusMinutes}m", CyanAccent, Modifier.weight(1f))
                        FocusStatTile("Pomodoros", "${stats.completedSessions}", RiskLow, Modifier.weight(1f))
                        FocusStatTile("Focus XP", "+${stats.totalFocusXp}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                    }
                }

                item {
                    FuturisticCard {
                        Text("Last 7 Days Focus Time", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        WeeklyFocusBarChart(bars = weeklyBars)
                    }
                }

                if (categoryStats.isNotEmpty()) {
                    item {
                        CategoryBreakdownCard(stats = categoryStats)
                    }
                }

                item {
                    SectionHeader(
                        title = "Session History",
                        subtitle = if (sessions.isEmpty()) "Completed Pomodoros appear here" else "${stats.totalFocusMinutes} total focus minutes logged"
                    )
                }

                if (sessions.isEmpty()) {
                    item {
                        FuturisticCard {
                            Text(
                                "Start your first Pomodoro to grow your Focus Forest and track daily stats.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(sessions.take(20), key = { it.id }) { session ->
                        FocusHistoryCard(session)
                    }
                }
            }
        }
    }

    if (showSoundDialog) {
        WhiteNoiseDialog(
            selected = uiState.whiteNoise,
            volume = uiState.whiteNoiseVolume,
            onSelect = viewModel::selectWhiteNoise,
            onVolumeChange = viewModel::setWhiteNoiseVolume,
            onDismiss = {
                viewModel.stopSoundPreview()
                showSoundDialog = false
            }
        )
    }

    if (showSettingsDialog) {
        PomodoroSettingsDialog(
            state = uiState,
            onFocusMinutes = viewModel::setFocusMinutes,
            onBreakMinutes = viewModel::setBreakMinutes,
            onLongBreakMinutes = viewModel::setLongBreakMinutes,
            onLongBreakInterval = viewModel::setLongBreakInterval,
            onDailyGoalMinutes = viewModel::setDailyGoalMinutes,
            onAutoBreak = viewModel::setAutoStartBreak,
            onAutoNext = viewModel::setAutoStartNextPomodoro,
            onStrictMode = viewModel::setStrictMode,
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showAddTaskDialog) {
        AddFocusTaskDialog(
            onCreate = { title, category, importance, est, due ->
                viewModel.quickAddTask(title, category, importance, est, due)
                showAddTaskDialog = false
            },
            onDismiss = { showAddTaskDialog = false }
        )
    }

    estimateEditTask?.let { task ->
        val currentEst = estimates[task.id] ?: 1
        var estCount by remember(task.id) { mutableIntStateOf(currentEst) }
        AlertDialog(
            onDismissRequest = { estimateEditTask = null },
            title = { Text("Estimated Pomodoros") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(task.name, style = MaterialTheme.typography.titleSmall)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        OutlinedButton(onClick = { if (estCount > 1) estCount-- }) { Text("-") }
                        Text("$estCount x ${uiState.focusMinutes}m", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { if (estCount < 20) estCount++ }) { Text("+") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setTaskEstimatedPomodoros(task.id, estCount)
                    estimateEditTask = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { estimateEditTask = null }) { Text("Cancel") }
            }
        )
    }

    if (showGiveUpConfirm) {
        AlertDialog(
            onDismissRequest = { showGiveUpConfirm = false },
            title = { Text("Give up Strict Pomodoro?") },
            text = { Text("Strict Mode is active. Quitting early earns 0 XP and marks this session as interrupted.") },
            confirmButton = {
                TextButton(onClick = {
                    showGiveUpConfirm = false
                    viewModel.stopSession(markCompleted = false)
                }) { Text("Give Up", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showGiveUpConfirm = false }) { Text("Keep Focusing") }
            }
        )
    }
}

@Composable
private fun FocusToDoTaskCard(
    habit: HabitEntity,
    completedPomodoros: Int,
    estimatedPomodoros: Int,
    isSelected: Boolean,
    canStart: Boolean,
    onComplete: () -> Unit,
    onEditEstimate: () -> Unit,
    onStartFocus: () -> Unit
) {
    val priorityColor = when (habit.importance) {
        ImportanceLevel.CRITICAL -> RiskHigh
        ImportanceLevel.HIGH -> RiskModerate
        ImportanceLevel.MEDIUM -> CyanAccent
        ImportanceLevel.LOW -> RiskLow
    }
    FuturisticCard(
        accentColor = if (isSelected) CyanAccent else priorityColor.copy(alpha = 0.45f)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onComplete, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Filled.RadioButtonUnchecked,
                    contentDescription = "Mark done",
                    tint = priorityColor
                )
            }
            Column(Modifier.weight(1f)) {
                Text(habit.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(habit.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable(onClick = onEditEstimate)
                    ) {
                        Text(
                            "$completedPomodoros/$estimatedPomodoros Pomodoros",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            FilledTonalIconButton(
                onClick = onStartFocus,
                enabled = canStart
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Start Pomodoro for ${habit.name}")
            }
        }
    }
}

@Composable
private fun WeeklyFocusBarChart(bars: List<DailyFocusBar>) {
    val maxMins = (bars.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(30)
    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
        ) {
            if (bars.isEmpty()) return@Canvas
            val barSlot = size.width / bars.size
            val barWidth = (barSlot * 0.48f).coerceAtMost(34.dp.toPx())
            val usableHeight = size.height - 8.dp.toPx()
            bars.forEachIndexed { idx, bar ->
                val ratio = (bar.minutes.toFloat() / maxMins.toFloat()).coerceIn(0f, 1f)
                val barHeight = (usableHeight * ratio).coerceAtLeast(if (bar.minutes > 0) 6.dp.toPx() else 2.dp.toPx())
                val left = idx * barSlot + (barSlot - barWidth) / 2f
                val top = size.height - barHeight
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        if (bar.minutes > 0) listOf(CyanAccent, Indigo40)
                        else listOf(Color.Gray.copy(alpha = 0.25f), Color.Gray.copy(alpha = 0.25f))
                    ),
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            bars.forEach { bar ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        if (bar.minutes > 0) "${bar.minutes}m" else "-",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bar.minutes > 0) CyanAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        bar.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(stats: List<CategoryFocusStat>) {
    val total = stats.sumOf { it.minutes }.coerceAtLeast(1)
    FuturisticCard {
        Text("Focus Time by Category", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        stats.take(6).forEach { item ->
            val pct = (item.minutes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            Column(Modifier.padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${item.category} (${item.sessions}x)", style = MaterialTheme.typography.bodySmall)
                    Text("${item.minutes} min", style = MaterialTheme.typography.bodySmall, color = CyanAccent)
                }
                Spacer(Modifier.height(3.dp))
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                )
            }
        }
    }
}

@Composable
private fun WhiteNoiseDialog(
    selected: WhiteNoisePreset,
    volume: Float,
    onSelect: (WhiteNoisePreset) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Focus White Noise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Ambient sound plays softly during focus sessions (tap to preview).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                WhiteNoisePreset.entries.forEach { preset ->
                    val isSel = preset == selected
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = if (isSel) BorderStroke(1.dp, CyanAccent) else null,
                        color = if (isSel) CyanAccent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(preset) }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(preset.label, style = MaterialTheme.typography.bodyMedium)
                            if (isSel) Icon(Icons.Filled.Check, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (selected != WhiteNoisePreset.OFF) {
                    Text("Volume: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(value = volume, onValueChange = onVolumeChange, valueRange = 0.1f..1f)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun PomodoroSettingsDialog(
    state: FocusUiState,
    onFocusMinutes: (Int) -> Unit,
    onBreakMinutes: (Int) -> Unit,
    onLongBreakMinutes: (Int) -> Unit,
    onLongBreakInterval: (Int) -> Unit,
    onDailyGoalMinutes: (Int) -> Unit,
    onAutoBreak: (Boolean) -> Unit,
    onAutoNext: (Boolean) -> Unit,
    onStrictMode: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pomodoro Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val editable = state.phase == FocusPhase.IDLE
                Text("Pomodoro Length: ${state.focusMinutes} min", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = state.focusMinutes.toFloat(),
                    enabled = editable,
                    onValueChange = { onFocusMinutes(it.toInt()) },
                    valueRange = 5f..120f
                )
                Text("Short Break: ${state.breakMinutes} min", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = state.breakMinutes.toFloat(),
                    enabled = editable,
                    onValueChange = { onBreakMinutes(it.toInt()) },
                    valueRange = 1f..30f
                )
                Text("Long Break: ${state.longBreakMinutes} min (every ${state.longBreakInterval} cycles)", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = state.longBreakMinutes.toFloat(),
                    onValueChange = { onLongBreakMinutes(it.toInt()) },
                    valueRange = 5f..45f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 3, 4, 6).forEach { n ->
                        FilterChip(
                            selected = state.longBreakInterval == n,
                            onClick = { onLongBreakInterval(n) },
                            label = { Text("${n}x") }
                        )
                    }
                }
                Text("Daily Focus Goal: ${state.dailyGoalMinutes} min", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = state.dailyGoalMinutes.toFloat(),
                    onValueChange = { onDailyGoalMinutes(it.toInt()) },
                    valueRange = 30f..360f
                )
                SettingsToggleRow("Auto-start Break", state.autoStartBreak, onAutoBreak)
                SettingsToggleRow("Auto-start Next Pomodoro", state.autoStartNextPomodoro, onAutoNext)
                SettingsToggleRow("Strict Mode (Lock Pause & Exit)", state.strictMode && editable || state.strictMode) {
                    if (editable) onStrictMode(it)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun SettingsToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AddFocusTaskDialog(
    onCreate: (String, String, ImportanceLevel, Int, FocusTaskDue) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Study") }
    var importance by remember { mutableStateOf(ImportanceLevel.MEDIUM) }
    var estCount by remember { mutableIntStateOf(2) }
    var due by remember { mutableStateOf(FocusTaskDue.TODAY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Focus Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task title") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Project / Category") },
                    singleLine = true
                )
                Text("Estimated Pomodoros: $estCount", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { if (estCount > 1) estCount-- }) { Text("-") }
                    Text("$estCount", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { if (estCount < 16) estCount++ }) { Text("+") }
                }
                Text("Schedule", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FocusTaskDue.entries.forEach { d ->
                        FilterChip(selected = due == d, onClick = { due = d }, label = { Text(d.label) })
                    }
                }
                Text("Priority", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ImportanceLevel.entries.forEach { level ->
                        FilterChip(selected = importance == level, onClick = { importance = level }, label = { Text(level.name) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = { onCreate(title, category, importance, estCount, due) }
            ) { Text("Add Task") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DistractionFreeFocusSurface(
    state: FocusUiState,
    onTogglePause: () -> Unit,
    onExitDistractionFree: () -> Unit,
    onCompleteEarly: () -> Unit,
    onStop: () -> Unit,
    onOpenWhiteNoise: () -> Unit
) {
    val accent = when {
        state.phase == FocusPhase.BREAK -> Teal40
        state.strictMode -> RiskModerate
        else -> Indigo40
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF05070F)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    when {
                        state.phase == FocusPhase.BREAK -> if (state.isLongBreakActive) "LONG BREAK" else "BREAK"
                        state.strictMode -> "STRICT MODE LOCKED"
                        else -> "DISTRACTION-FREE"
                    },
                    accent
                )
                Row {
                    IconButton(onClick = onOpenWhiteNoise) {
                        Icon(
                            Icons.Filled.MusicNote,
                            contentDescription = "White noise",
                            tint = if (state.whiteNoise != WhiteNoisePreset.OFF) CyanAccent else Color.White
                        )
                    }
                    if (!state.strictMode || state.phase == FocusPhase.BREAK) {
                        IconButton(onClick = onExitDistractionFree) {
                            Icon(Icons.Filled.FullscreenExit, contentDescription = "Exit distraction-free", tint = Color.White)
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    state.selectedHabit?.name ?: "Deep Focus",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Spacer(Modifier.height(28.dp))
                FocusTimerRing(
                    progress = state.progress,
                    timeText = formatMmSs(state.remainingSeconds),
                    subtitle = when {
                        state.strictMode && state.phase == FocusPhase.FOCUS -> "Pause disabled in Strict Mode"
                        state.isRunning -> "Stay locked in"
                        else -> "Paused"
                    },
                    color = accent
                )
            }

            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.phase == FocusPhase.FOCUS) {
                    if (!state.strictMode) {
                        Button(
                            onClick = onTogglePause,
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Text(if (state.isRunning) "Pause" else "Resume", fontSize = 16.sp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onCompleteEarly, modifier = Modifier.weight(1f)) {
                                Text("Finish & Claim XP")
                            }
                            TextButton(onClick = onStop, modifier = Modifier.weight(1f)) {
                                Text("Discard", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else {
                        TextButton(onClick = onStop) {
                            Text("Emergency Give Up", color = MaterialTheme.colorScheme.error)
                        }
                    }
                } else {
                    Button(
                        onClick = onTogglePause,
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text(if (state.isRunning) "Pause Break" else "Resume Break", fontSize = 16.sp)
                    }
                    TextButton(onClick = onStop) {
                        Text("Skip Break", color = Color.White.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusTimerRing(
    progress: Float,
    timeText: String,
    subtitle: String,
    color: Color
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300),
        label = "focusTimerRing"
    )
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 12.dp.toPx()
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(color, CyanAccent, color)),
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 40.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FocusStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    FuturisticCard(modifier = modifier, accentColor = color.copy(alpha = 0.55f)) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FocusHistoryCard(session: FocusSessionEntity) {
    val timeLabel = remember(session.completedAtEpochMillis) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(session.completedAtEpochMillis))
    }
    FuturisticCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(session.taskTitle, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${session.focusMinutes} min • $timeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (session.wasCompleted && session.xpEarned > 0) {
                StatusPill("+${session.xpEarned} XP", RiskLow)
            } else if (!session.wasCompleted) {
                StatusPill("Interrupted", RiskHigh)
            }
        }
    }
}

private fun filterTasks(tasks: List<HabitEntity>, filter: TaskFilter): List<HabitEntity> {
    if (filter == TaskFilter.ALL) return tasks
    val cal = Calendar.getInstance()
    val startToday = cal.apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val endToday = startToday + 86_400_000L
    val endTomorrow = endToday + 86_400_000L
    val todayMask = 1 shl ((Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7)
    val tomorrowMask = 1 shl (((Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 6) % 7))

    return when (filter) {
        TaskFilter.TODAY -> tasks.filter { h ->
            if (h.isOneOff) h.dueAtEpochMillis == null || h.dueAtEpochMillis < endToday
            else (h.scheduledDaysMask and todayMask) != 0
        }
        TaskFilter.TOMORROW -> tasks.filter { h ->
            if (h.isOneOff) h.dueAtEpochMillis != null && h.dueAtEpochMillis in endToday until endTomorrow
            else (h.scheduledDaysMask and tomorrowMask) != 0
        }
        TaskFilter.ALL -> tasks
    }
}

private fun isToday(epochMillis: Long): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = epochMillis }
    val b = Calendar.getInstance()
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

private fun formatMmSs(totalSeconds: Int): String {
    val clamped = totalSeconds.coerceAtLeast(0)
    val m = clamped / 60
    val s = clamped % 60
    return "%02d:%02d".format(m, s)
}

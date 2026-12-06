package com.forgetless.ai.ui.screens.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import com.forgetless.ai.ui.FocusPhase
import com.forgetless.ai.ui.FocusUiState
import com.forgetless.ai.ui.FocusViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.theme.CyanAccent
import com.forgetless.ai.ui.theme.Indigo40
import com.forgetless.ai.ui.theme.RiskLow
import com.forgetless.ai.ui.theme.Teal40
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FocusScreen(viewModel: FocusViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val tasks by viewModel.availableTasks.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val stats by viewModel.statsSummary.collectAsState()

    if (uiState.distractionFree && (uiState.phase == FocusPhase.FOCUS || uiState.phase == FocusPhase.BREAK)) {
        DistractionFreeFocusSurface(
            state = uiState,
            onTogglePause = viewModel::togglePause,
            onExitDistractionFree = { viewModel.setDistractionFree(false) },
            onCompleteEarly = { viewModel.stopSession(markCompleted = true) },
            onStop = { viewModel.stopSession(markCompleted = false) }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Focus Mode",
                subtitle = "Distraction-free deep work sessions with XP rewards"
            )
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
                            Text("Focus session complete!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Earned +$xp XP toward your Memory League.", style = MaterialTheme.typography.bodyMedium)
                        }
                        TextButton(onClick = viewModel::clearLastAwardedXp) { Text("Dismiss") }
                    }
                }
            }
        }

        item {
            FuturisticCard(accentColor = MaterialTheme.colorScheme.primary) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val phaseLabel = when (uiState.phase) {
                        FocusPhase.IDLE -> "READY TO FOCUS"
                        FocusPhase.FOCUS -> if (uiState.isRunning) "DEEP FOCUS" else "PAUSED"
                        FocusPhase.FOCUS_DONE -> "SESSION COMPLETE"
                        FocusPhase.BREAK -> "BREAK TIME"
                    }
                    val ringColor = when (uiState.phase) {
                        FocusPhase.BREAK -> Teal40
                        FocusPhase.FOCUS_DONE -> RiskLow
                        else -> Indigo40
                    }

                    StatusPill(phaseLabel, ringColor)
                    Spacer(Modifier.height(14.dp))

                    FocusTimerRing(
                        progress = if (uiState.phase == FocusPhase.IDLE) 0f else uiState.progress,
                        timeText = formatMmSs(uiState.remainingSeconds),
                        subtitle = uiState.selectedHabit?.name ?: "Deep Focus",
                        color = ringColor
                    )

                    Spacer(Modifier.height(16.dp))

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
                        FocusPhase.FOCUS_DONE -> {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = viewModel::startBreak,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Start ${uiState.breakMinutes}m Break")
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
                    Text("Active Task", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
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
                            FilterChip(
                                selected = uiState.selectedHabit?.id == task.id,
                                onClick = { viewModel.selectTask(task) },
                                label = { Text(task.name) }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Focus Duration: ${uiState.focusMinutes} min", style = MaterialTheme.typography.titleMedium)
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

                    Spacer(Modifier.height(6.dp))
                    Text("Break Duration: ${uiState.breakMinutes} min", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { mins ->
                            FilterChip(
                                selected = uiState.breakMinutes == mins,
                                onClick = { viewModel.setBreakMinutes(mins) },
                                label = { Text("${mins}m") }
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FocusStatTile("Today", "${stats.todayFocusMinutes}m", CyanAccent, Modifier.weight(1f))
                FocusStatTile("Sessions", "${stats.completedSessions}", RiskLow, Modifier.weight(1f))
                FocusStatTile("Focus XP", "+${stats.totalFocusXp}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            }
        }

        item {
            SectionHeader(
                title = "Session History",
                subtitle = if (sessions.isEmpty()) "Completed sessions appear here" else "${stats.totalFocusMinutes} total focus minutes logged"
            )
        }

        if (sessions.isEmpty()) {
            item {
                FuturisticCard {
                    Text(
                        "Start your first focus session above to build focus streaks and earn XP.",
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

@Composable
private fun DistractionFreeFocusSurface(
    state: FocusUiState,
    onTogglePause: () -> Unit,
    onExitDistractionFree: () -> Unit,
    onCompleteEarly: () -> Unit,
    onStop: () -> Unit
) {
    val accent = if (state.phase == FocusPhase.BREAK) Teal40 else Indigo40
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
                    if (state.phase == FocusPhase.BREAK) "BREAK" else "DISTRACTION-FREE",
                    accent
                )
                IconButton(onClick = onExitDistractionFree) {
                    Icon(Icons.Filled.FullscreenExit, contentDescription = "Exit distraction-free", tint = Color.White)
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
                    subtitle = if (state.isRunning) "Stay locked in" else "Paused",
                    color = accent
                )
            }

            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onTogglePause,
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Text(if (state.isRunning) "Pause" else "Resume", fontSize = 16.sp)
                }
                if (state.phase == FocusPhase.FOCUS) {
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
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 40.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
            if (session.xpEarned > 0) {
                StatusPill("+${session.xpEarned} XP", RiskLow)
            }
        }
    }
}

private fun formatMmSs(totalSeconds: Int): String {
    val clamped = totalSeconds.coerceAtLeast(0)
    val m = clamped / 60
    val s = clamped % 60
    return "%02d:%02d".format(m, s)
}

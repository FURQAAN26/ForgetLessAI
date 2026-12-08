package com.forgetless.ai.ui.screens.home

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.remote.weather.WeatherState
import com.forgetless.ai.domain.location.LocationResult
import com.forgetless.ai.domain.risk.RiskCategory
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.SettingsViewModel
import com.forgetless.ai.ui.components.AnimatedScoreRing
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.components.VoiceTaskDialog
import com.forgetless.ai.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeScreen(viewModel: HabitsViewModel, settingsViewModel: SettingsViewModel) {
    val habits by viewModel.todayHabits.collectAsState()
    val risks by viewModel.riskResults.collectAsState()
    val weather by viewModel.weatherState.collectAsState()
    val location by viewModel.locationResult.collectAsState()
    val events by viewModel.allEvents.collectAsState()
    val summary by viewModel.gamificationSummary.collectAsState()
    val profile by settingsViewModel.userProfile.collectAsState()
    val hasCalendarPermission by viewModel.hasCalendarPermission.collectAsState()
    val calendarEvents by viewModel.upcomingCalendarEvents.collectAsState()
    var showVoiceDialog by remember { mutableStateOf(false) }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshCalendarEvents() }

    val today = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date()) }
    val greeting = remember { greetingForNow() }

    val todaysEvents = remember(events) {
        events.filter {
            isToday(it.timestampEpochMillis) &&
                (it.type == EventType.REMEMBERED || it.type == EventType.FORGOTTEN)
        }
    }
    val dailyScore = remember(todaysEvents) {
        if (todaysEvents.isEmpty()) null
        else (todaysEvents.count { it.type == EventType.REMEMBERED } * 100) / todaysEvents.size
    }
    val xp = summary.totalXp
    val level = summary.levelInfo
    val animatedLevelProgress by animateFloatAsState(
        targetValue = level.progress,
        animationSpec = tween(durationMillis = 600),
        label = "xpProgress"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        today.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (profile.role.isNotBlank()) {
                        StatusPill(profile.role, MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (profile.name.isBlank()) greeting else "$greeting, ${profile.name}",
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Memory Command Center",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            FuturisticCard(accentColor = MaterialTheme.colorScheme.primary) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Level ${level.level}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "$xp XP • ${summary.currentStreak}d streak • ${summary.unlockedCount}/${summary.achievements.size} badges",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { animatedLevelProgress },
                            modifier = Modifier.fillMaxWidth().height(7.dp)
                        )
                    }
                    if (dailyScore != null) {
                        Spacer(Modifier.width(16.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AnimatedScoreRing(
                                progress = dailyScore / 100f,
                                centerText = "$dailyScore%",
                                color = if (dailyScore >= 70) RiskLow else RiskModerate,
                                size = 62.dp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("Today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item { WeatherLocationCard(weather, location) }

        item {
            FuturisticCard(
                accentColor = Indigo40.copy(alpha = 0.6f),
                onClick = { showVoiceDialog = true }
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Voice Assistant", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Speak to create a task, check risk, or hear today's items",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalIconButton(onClick = { showVoiceDialog = true }) {
                        Icon(Icons.Filled.Mic, contentDescription = "Open Voice Assistant")
                    }
                }
            }
        }

        item {
            FuturisticCard(accentColor = Teal40.copy(alpha = 0.5f)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = Teal40, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upcoming Calendar", style = MaterialTheme.typography.titleMedium)
                    }
                    if (hasCalendarPermission) {
                        TextButton(onClick = { viewModel.refreshCalendarEvents() }) { Text("Refresh") }
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (!hasCalendarPermission) {
                    Text(
                        "Connect your device calendar to see upcoming events and detect scheduling conflicts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        calendarPermissionLauncher.launch(
                            arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                        )
                    }) { Text("Connect Calendar") }
                } else if (calendarEvents.isEmpty()) {
                    Text(
                        "No upcoming events in the next 7 days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val fmt = remember { SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()) }
                    calendarEvents.take(3).forEach { ev ->
                        Text(
                            "• ${ev.title} (${fmt.format(Date(ev.startMillis))})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Highest Forgetting Risk",
                subtitle = "Items most likely to slip your mind right now"
            )
        }
        if (risks.isEmpty()) {
            item {
                FuturisticCard {
                    Text(
                        "Add a habit from the Habits tab to unlock real-time forgetting risk predictions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(risks.take(3), key = { "risk_${it.habitId}" }) { risk ->
                val color = when (risk.category) {
                    RiskCategory.LOW -> RiskLow
                    RiskCategory.MODERATE -> RiskModerate
                    RiskCategory.HIGH -> RiskHigh
                    RiskCategory.VERY_HIGH -> RiskVeryHigh
                }
                FuturisticCard(accentColor = color.copy(alpha = 0.65f)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(risk.habitName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusPill("${risk.score}%", color)
                    }
                    risk.reasons.firstOrNull()?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (risk.suggestedAction.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "AI Tip: ${risk.suggestedAction}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Due Today",
                subtitle = if (habits.isEmpty()) "Nothing pending right now" else "${habits.size} scheduled item(s) remaining"
            )
        }
        if (habits.isEmpty()) {
            item {
                FuturisticCard {
                    Text(
                        "You're all caught up for today — or tap Habits below to add a new item.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(habits, key = { "today_${it.id}" }) { habit ->
                FuturisticCard {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(habit.name, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${habit.destination} • ${habit.category}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = { viewModel.markRemembered(habit) }) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Done")
                        }
                    }
                }
            }
        }
    }

    if (showVoiceDialog) {
        VoiceTaskDialog(
            viewModel = viewModel,
            onDismiss = { showVoiceDialog = false },
            onOpenManualEditor = { showVoiceDialog = false }
        )
    }
}

@Composable
private fun WeatherLocationCard(weather: WeatherState, location: LocationResult?) {
    FuturisticCard(accentColor = CyanAccent.copy(alpha = 0.5f)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Place, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Context", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    when (location) {
                        is LocationResult.Success -> "GPS active"
                        LocationResult.PermissionDenied -> "Location permission needed"
                        LocationResult.LocationUnavailable -> "Location unavailable"
                        LocationResult.Timeout -> "Location timed out"
                        null -> "Checking GPS…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                when (weather) {
                    is WeatherState.Loading -> Text("Loading weather…", style = MaterialTheme.typography.bodySmall)
                    is WeatherState.Success -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.WbSunny, contentDescription = null, tint = Amber40, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${weather.snapshot.temperatureC.toInt()}°C • ${weather.snapshot.forecastSummary}",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        if (weather.snapshot.isRainLikely) {
                            Spacer(Modifier.height(4.dp))
                            StatusPill("Rain ${weather.snapshot.precipitationProbability}%", CyanAccent)
                        } else if (weather.isStale) {
                            Text("Stale data", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    is WeatherState.Error -> Text(
                        weather.message,
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun isToday(epochMillis: Long): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = epochMillis }
    val b = Calendar.getInstance()
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

private fun greetingForNow(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}

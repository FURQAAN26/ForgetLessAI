package com.forgetless.ai.ui.screens.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.remote.weather.WeatherState
import com.forgetless.ai.domain.location.LocationResult
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.SettingsViewModel
import com.forgetless.ai.domain.gamification.LevelRules
import com.forgetless.ai.data.local.entity.EventType
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeScreen(viewModel: HabitsViewModel, settingsViewModel: com.forgetless.ai.ui.SettingsViewModel) {
    val habits by viewModel.todayHabits.collectAsState()
    val risks by viewModel.riskResults.collectAsState()
    val weather by viewModel.weatherState.collectAsState()
    val location by viewModel.locationResult.collectAsState()
    val events by viewModel.allEvents.collectAsState()
    val profile by settingsViewModel.userProfile.collectAsState()

    val today = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date()) }
    val greeting = remember { greetingForNow() }

    val todaysEvents = remember(events) {
        events.filter { isToday(it.timestampEpochMillis) && (it.type == com.forgetless.ai.data.local.entity.EventType.REMEMBERED || it.type == com.forgetless.ai.data.local.entity.EventType.FORGOTTEN) }
    }
    val dailyScore = remember(todaysEvents) {
        if (todaysEvents.isEmpty()) null
        else (todaysEvents.count { it.type == EventType.REMEMBERED } * 100) / todaysEvents.size
    }
    val xp = events.count { it.type == EventType.REMEMBERED } * 10
    val level = remember(xp) { LevelRules.levelFor(xp) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(if (profile.name.isBlank()) greeting else "$greeting, ${profile.name} 👋", style = MaterialTheme.typography.headlineMedium)
                Text(today, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                Text("Your memory command center 🧠", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("Level ${level.level} ⚡", style = MaterialTheme.typography.titleMedium); Text("$xp XP", style = MaterialTheme.typography.bodyMedium) }
                        Text("${(level.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { level.progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        dailyScore?.let { score ->
            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Today's memory score", style = MaterialTheme.typography.titleMedium)
                        Text("$score%", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }

        item { WeatherLocationCard(weather, location) }

        item {
            Text("Highest forgetting risk right now", style = MaterialTheme.typography.titleMedium)
        }
        if (risks.isEmpty()) {
            item { Text("Add a habit to start seeing risk estimates.", style = MaterialTheme.typography.bodyMedium) }
        } else {
            items(risks.take(3)) { risk ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(risk.habitName, style = MaterialTheme.typography.titleMedium)
                            Text("${risk.score}%", style = MaterialTheme.typography.titleMedium)
                        }
                        risk.reasons.firstOrNull()?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        item { Text("Today's habits", style = MaterialTheme.typography.titleMedium) }
        if (habits.isEmpty()) {
            item { Text("No habits yet — add your first one from the Habits tab.") }
        } else {
            items(habits) { habit ->
                ListItem(
                    headlineContent = { Text(habit.name) },
                    supportingContent = { Text(habit.destination) }
                )
            }
        }
    }
}

@Composable
private fun WeatherLocationCard(weather: WeatherState, location: LocationResult?) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Location", style = MaterialTheme.typography.labelLarge)
                Text(
                    when (location) {
                        is LocationResult.Success -> "Updated just now"
                        LocationResult.PermissionDenied -> "Permission needed"
                        LocationResult.LocationUnavailable -> "Unavailable"
                        LocationResult.Timeout -> "Timed out"
                        null -> "Loading…"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                when (weather) {
                    is WeatherState.Loading -> Text("Loading weather…")
                    is WeatherState.Success -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.WbSunny, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("${weather.snapshot.temperatureC.toInt()}°C — ${weather.snapshot.forecastSummary}")
                        }
                        if (weather.isStale) Text("Stale data", style = MaterialTheme.typography.bodyMedium)
                    }
                    is WeatherState.Error -> Text(weather.message, textAlign = TextAlign.End)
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

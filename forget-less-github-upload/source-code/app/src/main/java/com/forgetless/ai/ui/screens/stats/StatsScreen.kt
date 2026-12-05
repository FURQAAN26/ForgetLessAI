package com.forgetless.ai.ui.screens.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.theme.RiskHigh
import com.forgetless.ai.ui.theme.RiskLow
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun StatsScreen(viewModel: HabitsViewModel) {
    val events by viewModel.allEvents.collectAsState()
    val habits by viewModel.activeHabits.collectAsState()

    val remembered = events.count { it.type == EventType.REMEMBERED }
    val forgotten = events.count { it.type == EventType.FORGOTTEN }

    val mostForgotten = remember(events) {
        events.filter { it.type == EventType.FORGOTTEN }
            .groupingBy { it.habitId }.eachCount()
            .entries.sortedByDescending { it.value }.take(3)
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Memory statistics", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatBox("Remembered", remembered, RiskLow, Modifier.weight(1f))
            StatBox("Forgotten", forgotten, RiskHigh, Modifier.weight(1f))
        }

        Spacer(Modifier.height(20.dp))
        Text("Last 14 days", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        DailyBarChart(events)

        Spacer(Modifier.height(20.dp))
        Text("Most frequently forgotten", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        if (mostForgotten.isEmpty()) {
            Text("No forgotten events recorded yet.")
        } else {
            mostForgotten.forEach { (habitId, count) ->
                val name = habits.find { it.id == habitId }?.name ?: "Deleted habit"
                Text("$name — forgotten $count time(s)")
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    ElevatedCard(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text("$value", style = MaterialTheme.typography.headlineMedium, color = color)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DailyBarChart(events: List<com.forgetless.ai.data.local.entity.HabitEventEntity>) {
    val dayFormat = remember { SimpleDateFormat("MM/dd", Locale.getDefault()) }
    val today = Calendar.getInstance()
    val days = (13 downTo 0).map { offset ->
        (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
    }

    val rememberedByDay = days.map { day ->
        events.count { it.type == EventType.REMEMBERED && isSameDay(it.timestampEpochMillis, day) }
    }
    val forgottenByDay = days.map { day ->
        events.count { it.type == EventType.FORGOTTEN && isSameDay(it.timestampEpochMillis, day) }
    }
    val maxVal = (rememberedByDay + forgottenByDay).maxOrNull()?.coerceAtLeast(1) ?: 1

    val rememberedColor = RiskLow
    val forgottenColor = RiskHigh

    Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
        val barGroupWidth = size.width / days.size
        days.forEachIndexed { index, _ ->
            val x = index * barGroupWidth
            val rHeight = (rememberedByDay[index].toFloat() / maxVal) * size.height
            val fHeight = (forgottenByDay[index].toFloat() / maxVal) * size.height
            drawRect(
                color = rememberedColor,
                topLeft = Offset(x + 2, size.height - rHeight),
                size = androidx.compose.ui.geometry.Size(barGroupWidth / 2 - 4, rHeight)
            )
            drawRect(
                color = forgottenColor,
                topLeft = Offset(x + barGroupWidth / 2 + 2, size.height - fHeight),
                size = androidx.compose.ui.geometry.Size(barGroupWidth / 2 - 4, fHeight)
            )
        }
    }
    Row {
        LegendDot(rememberedColor, "Remembered")
        Spacer(Modifier.width(16.dp))
        LegendDot(forgottenColor, "Forgotten")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, androidx.compose.foundation.shape.CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun isSameDay(epochMillis: Long, cal: Calendar): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = epochMillis }
    return a.get(Calendar.YEAR) == cal.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
}

package com.forgetless.ai.ui.screens.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.HabitEventEntity
import com.forgetless.ai.domain.focus.FocusRules
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.theme.CyanAccent
import com.forgetless.ai.ui.theme.RiskHigh
import com.forgetless.ai.ui.theme.RiskLow
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun StatsScreen(viewModel: HabitsViewModel) {
    val events by viewModel.allEvents.collectAsState()
    val habits by viewModel.activeHabits.collectAsState()
    val focusSessions by viewModel.focusSessions.collectAsState()

    val startOfToday = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val focusStats = remember(focusSessions, startOfToday) {
        FocusRules.summarize(focusSessions, startOfToday)
    }

    val remembered = events.count { it.type == EventType.REMEMBERED }
    val forgotten = events.count { it.type == EventType.FORGOTTEN }

    val mostForgotten = remember(events) {
        events.filter { it.type == EventType.FORGOTTEN }
            .groupingBy { it.habitId }.eachCount()
            .entries.sortedByDescending { it.value }.take(3)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionHeader(
            title = "Productivity & Memory Stats",
            subtitle = "Real activity logged across habits and Focus Mode"
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatBox("Remembered", remembered, RiskLow, Modifier.weight(1f))
            StatBox("Forgotten", forgotten, RiskHigh, Modifier.weight(1f))
        }

        FuturisticCard(accentColor = CyanAccent.copy(alpha = 0.55f)) {
            Text("Focus Productivity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("${focusStats.completedSessions}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Sessions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column {
                    Text("${focusStats.totalFocusMinutes}m", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Total Focus", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column {
                    Text("+${focusStats.totalFocusXp} XP", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = RiskLow)
                    Text("Earned", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        FuturisticCard {
            Text("Last 14 Days", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            DailyBarChart(events)
        }

        SectionHeader(title = "Most Frequently Forgotten")
        if (mostForgotten.isEmpty()) {
            FuturisticCard {
                Text(
                    "No forgotten events recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            mostForgotten.forEach { (habitId, count) ->
                val name = habits.find { it.id == habitId }?.name ?: "Deleted habit"
                FuturisticCard(accentColor = RiskHigh.copy(alpha = 0.5f)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        StatusPill("${count}x forgotten", RiskHigh)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    FuturisticCard(modifier = modifier, accentColor = color.copy(alpha = 0.55f)) {
        Text("$value", style = MaterialTheme.typography.headlineMedium, color = color, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DailyBarChart(events: List<HabitEventEntity>) {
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
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)

    Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
        drawLine(gridColor, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 1.dp.toPx())
        drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())

        val barGroupWidth = size.width / days.size
        val radius = CornerRadius(4f, 4f)
        days.forEachIndexed { index, _ ->
            val x = index * barGroupWidth
            val rHeight = (rememberedByDay[index].toFloat() / maxVal) * size.height
            val fHeight = (forgottenByDay[index].toFloat() / maxVal) * size.height
            if (rHeight > 0f) {
                drawRoundRect(
                    color = RiskLow,
                    topLeft = Offset(x + 2, size.height - rHeight),
                    size = Size((barGroupWidth / 2 - 4).coerceAtLeast(2f), rHeight),
                    cornerRadius = radius
                )
            }
            if (fHeight > 0f) {
                drawRoundRect(
                    color = RiskHigh,
                    topLeft = Offset(x + barGroupWidth / 2 + 2, size.height - fHeight),
                    size = Size((barGroupWidth / 2 - 4).coerceAtLeast(2f), fHeight),
                    cornerRadius = radius
                )
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(dayFormat.format(days.first().time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(dayFormat.format(days[days.size / 2].time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(10.dp))
    Row {
        LegendDot(RiskLow, "Remembered")
        Spacer(Modifier.width(16.dp))
        LegendDot(RiskHigh, "Forgotten")
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun isSameDay(epochMillis: Long, cal: Calendar): Boolean {
    val a = Calendar.getInstance().apply { timeInMillis = epochMillis }
    return a.get(Calendar.YEAR) == cal.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
}

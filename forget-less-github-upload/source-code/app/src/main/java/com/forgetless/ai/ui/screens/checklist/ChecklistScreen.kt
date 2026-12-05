package com.forgetless.ai.ui.screens.checklist

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.EventType
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.ui.HabitsViewModel
import java.util.Calendar

/**
 * The checklist is generated from the user's OWN saved habits grouped by destination —
 * never a fixed generic list — matching "do not assume every user needs the same items".
 */
@Composable
fun ChecklistScreen(viewModel: HabitsViewModel) {
    val activeHabits by viewModel.activeHabits.collectAsState()
    val allEvents by viewModel.allEvents.collectAsState()

    val startOfDayMillis = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayMask = remember {
        val now = Calendar.getInstance()
        1 shl ((now.get(Calendar.DAY_OF_WEEK) + 5) % 7)
    }

    val habits = remember(activeHabits, todayMask, startOfDayMillis) {
        activeHabits.filter { habit ->
            if (habit.isOneOff) {
                !habit.isCompleted && (habit.dueAtEpochMillis == null || habit.dueAtEpochMillis <= startOfDayMillis + 86_400_000L)
            } else {
                (habit.scheduledDaysMask and todayMask) != 0
            }
        }
    }
    val rememberedTodayIds = remember(allEvents, startOfDayMillis) {
        allEvents.asSequence()
            .filter { it.timestampEpochMillis >= startOfDayMillis && it.type == EventType.REMEMBERED }
            .map { it.habitId }
            .toSet()
    }

    val destinations = remember(habits) { habits.map { it.destination }.distinct() }
    var selectedDestination by remember(destinations) {
        mutableStateOf(destinations.firstOrNull())
    }
    if (selectedDestination !in destinations) {
        selectedDestination = destinations.firstOrNull()
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (destinations.isEmpty()) {
            Text("Add habits scheduled for today with a destination (e.g. \"College\") to generate a checklist here.")
            return@Column
        }

        ScrollableTabRowOrChips(destinations, selectedDestination) { selectedDestination = it }
        Spacer(Modifier.height(12.dp))

        val itemsForDestination = habits.filter { it.destination == selectedDestination }
        val checkedCount = itemsForDestination.count { it.id in rememberedTodayIds }
        val progress = if (itemsForDestination.isEmpty()) 0f else checkedCount / itemsForDestination.size.toFloat()

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Text("$checkedCount of ${itemsForDestination.size} checked", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))

        LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(itemsForDestination, key = { it.id }) { habit ->
                val isChecked = habit.id in rememberedTodayIds
                ChecklistRow(
                    habit = habit,
                    isChecked = isChecked,
                    onToggle = { checked ->
                        if (checked && !isChecked) {
                            viewModel.markRemembered(habit)
                        }
                    }
                )
            }
        }

        if (itemsForDestination.isNotEmpty() && checkedCount == itemsForDestination.size) {
            Spacer(Modifier.height(12.dp))
            Text("All set for $selectedDestination! 🎉", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ScrollableTabRowOrChips(destinations: List<String>, selected: String?, onSelect: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        destinations.forEach { dest ->
            FilterChip(
                selected = dest == selected,
                onClick = { onSelect(dest) },
                label = { Text(dest) },
                modifier = Modifier.padding(end = 6.dp)
            )
        }
    }
}

@Composable
private fun ChecklistRow(habit: HabitEntity, isChecked: Boolean, onToggle: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(habit.name) },
        supportingContent = { habit.notes?.let { Text(it) } },
        leadingContent = { Checkbox(checked = isChecked, onCheckedChange = onToggle) }
    )
    HorizontalDivider()
}

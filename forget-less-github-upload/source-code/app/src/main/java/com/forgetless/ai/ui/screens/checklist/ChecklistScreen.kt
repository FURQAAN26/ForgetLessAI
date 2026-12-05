package com.forgetless.ai.ui.screens.checklist

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.ui.HabitsViewModel

/**
 * The checklist is generated from the user's OWN saved habits grouped by destination —
 * never a fixed generic list — matching "do not assume every user needs the same items".
 */
@Composable
fun ChecklistScreen(viewModel: HabitsViewModel) {
    val habits by viewModel.todayHabits.collectAsState()
    val destinations = remember(habits) { habits.map { it.destination }.distinct() }
    var selectedDestination by remember(destinations) { mutableStateOf(destinations.firstOrNull()) }
    val checkedIds = remember { mutableStateListOf<Long>() }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (destinations.isEmpty()) {
            Text("Add habits with a destination (e.g. \"College\") to generate a checklist here.")
            return@Column
        }

        ScrollableTabRowOrChips(destinations, selectedDestination) { selectedDestination = it }
        Spacer(Modifier.height(12.dp))

        val itemsForDestination = habits.filter { it.destination == selectedDestination }
        val checkedCount = itemsForDestination.count { it.id in checkedIds }

        LinearProgressIndicator(
            progress = if (itemsForDestination.isEmpty()) 0f else checkedCount / itemsForDestination.size.toFloat(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Text("$checkedCount of ${itemsForDestination.size} checked", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(itemsForDestination, key = { it.id }) { habit ->
                ChecklistRow(
                    habit = habit,
                    isChecked = habit.id in checkedIds,
                    onToggle = { checked ->
                        if (checked) {
                            checkedIds.add(habit.id)
                            viewModel.markRemembered(habit)
                        } else {
                            checkedIds.remove(habit.id)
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
    Row {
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
    Divider()
}

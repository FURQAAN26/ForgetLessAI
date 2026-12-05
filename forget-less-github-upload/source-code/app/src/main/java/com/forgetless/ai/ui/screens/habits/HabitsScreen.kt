package com.forgetless.ai.ui.screens.habits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.ui.HabitsViewModel
import java.time.DayOfWeek

@Composable
fun HabitsScreen(viewModel: HabitsViewModel) {
    val todayHabits by viewModel.todayHabits.collectAsState()
    val allHabits by viewModel.activeHabits.collectAsState()
    var showAll by remember { mutableStateOf(false) }
    var editingHabit by remember { mutableStateOf<HabitEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<HabitEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val celebration by viewModel.celebrationMessage.collectAsState()
    LaunchedEffect(celebration) { celebration?.let { snackbarHostState.showSnackbar(it); viewModel.clearCelebration() } }

    val baseList = if (showAll) allHabits else todayHabits
    val filtered = remember(baseList, searchQuery) {
        if (searchQuery.isBlank()) baseList else baseList.filter {
            it.name.contains(searchQuery, true) ||
                it.destination.contains(searchQuery, true) ||
                it.category.contains(searchQuery, true)
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }, floatingActionButton = {
        FloatingActionButton(onClick = { showAddDialog = true }) { Icon(Icons.Filled.Add, "Add habit") }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (allHabits.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showAll, onClick = { showAll = false }, label = { Text("Today (${todayHabits.size})") })
                    FilterChip(selected = showAll, onClick = { showAll = true }, label = { Text("All (${allHabits.size})") })
                }
                OutlinedTextField(
                    searchQuery,
                    { searchQuery = it },
                    label = { Text(if (showAll) "Search all habits" else "Search today's habits") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            if (allHabits.isNotEmpty() && filtered.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text(if (showAll) "No matching habits found." else "Nothing scheduled right now. Switch to All to view or edit other days.")
                }
            } else if (allHabits.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text("No habits yet. Tap + to add the first thing you keep forgetting.")
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filtered, key = { it.id }) { habit ->
                        HabitCard(habit,
                            onRemembered = { viewModel.markRemembered(habit) },
                            onForgotten = { viewModel.markForgotten(habit) },
                            onEdit = { editingHabit = habit },
                            onDeleteRequest = { pendingDelete = habit })
                    }
                }
            }
        }
    }

    if (showAddDialog) HabitEditDialog(null, { showAddDialog = false }, { viewModel.saveHabit(it); showAddDialog = false })
    editingHabit?.let { HabitEditDialog(it, { editingHabit = null }, { viewModel.saveHabit(it); editingHabit = null }) }
    pendingDelete?.let { habit -> AlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text("Delete ${habit.name}?") }, text = { Text("This removes the habit and its history from this device.") }, confirmButton = { TextButton(onClick = { viewModel.deleteHabit(habit); pendingDelete = null }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }) }
}

@Composable
private fun HabitCard(habit: HabitEntity, onRemembered: () -> Unit, onForgotten: () -> Unit, onEdit: () -> Unit, onDeleteRequest: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(habit.name, style = MaterialTheme.typography.titleMedium)
                    Text("${dayLabel(habit.scheduledDaysMask)} • ${timeLabel(habit.reminderTimeMinutes)}${habit.reminderTime2Minutes?.let { " + ${timeLabel(it)}" } ?: ""}", style = MaterialTheme.typography.bodyMedium)
                    Text("${habit.destination} • ${habit.importance.name.lowercase()}", style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onDeleteRequest) { Icon(Icons.Filled.Delete, "Delete") }
            }
            Spacer(Modifier.height(8.dp))
            Text("Remembered ${habit.timesRemembered} • Forgotten ${habit.timesForgotten} lifetime", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRemembered) { Text("Remembered ✓") }
                OutlinedButton(onClick = onForgotten) { Text("Forgot it") }
                TextButton(onClick = onEdit) { Text("Edit") }
            }
        }
    }
}

@Composable
private fun HabitEditDialog(initial: HabitEntity?, onDismiss: () -> Unit, onSave: (HabitEntity) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "Personal") }
    var destination by remember { mutableStateOf(initial?.destination ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var importance by remember { mutableStateOf(initial?.importance ?: ImportanceLevel.MEDIUM) }
    var mask by remember { mutableIntStateOf(initial?.scheduledDaysMask ?: 127) }
    var firstTime by remember { mutableStateOf(initial?.reminderTimeMinutes ?: 450) }
    var secondEnabled by remember { mutableStateOf(initial?.reminderTime2Minutes != null) }
    var secondTime by remember { mutableStateOf(initial?.reminderTime2Minutes ?: 1050) }
    var showFirstPicker by remember { mutableStateOf(false) }
    var showSecondPicker by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(20.dp).heightIn(max = 700.dp)) {
                Text(if (initial == null) "What do you keep forgetting?" else "Edit memory", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(name, { name = it }, label = { Text("Item") }, placeholder = { Text("ID card, keys, charger...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(destination, { destination = it }, label = { Text("Where do you need it?") }, placeholder = { Text("College, gym, work...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(category, { category = it }, label = { Text("Category") }, placeholder = { Text("Personal, Study, Health...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text("Which days do you usually need to remember it?", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DayOfWeek.values().forEach { day ->
                        val selected = mask and (1 shl (day.value - 1)) != 0
                        FilterChip(selected = selected, onClick = { mask = if (selected) mask and (1 shl (day.value - 1)).inv() else mask or (1 shl (day.value - 1)) }, label = { Text(day.name.take(1)) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Reminder schedule", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("1st reminder: ${timeLabel(firstTime)}")
                    TextButton(onClick = { showFirstPicker = true }) { Text("Change") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (secondEnabled) "2nd reminder: ${timeLabel(secondTime)}" else "One reminder is enough")
                    TextButton(onClick = { if (secondEnabled) showSecondPicker = true else secondEnabled = true }) { Text(if (secondEnabled) "Change" else "Add") }
                }
                if (secondEnabled) TextButton(onClick = { secondEnabled = false }) { Text("Remove second reminder") }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Importance", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { ImportanceLevel.values().forEach { level -> FilterChip(selected = importance == level, onClick = { importance = level }, label = { Text(level.name.lowercase().replaceFirstChar { it.uppercase() }) }) } }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(enabled = name.isNotBlank() && destination.isNotBlank() && mask != 0, onClick = {
                        val base = initial ?: HabitEntity(name = "", category = "General", destination = "", createdAtEpochMillis = System.currentTimeMillis())
                        onSave(base.copy(name = name.trim(), category = category.trim().ifBlank { "Personal" }, destination = destination.trim(), notes = notes.trim().ifBlank { null }, importance = importance, scheduledDaysMask = mask, reminderTimeMinutes = firstTime, reminderTime2Minutes = if (secondEnabled) maxOf(firstTime + 1, secondTime) else null))
                    }) { Text("Save") }
                }
            }
        }
    }
    if (showFirstPicker) TimePickerDialog("First reminder", firstTime, { firstTime = it; showFirstPicker = false }, { showFirstPicker = false })
    if (showSecondPicker) TimePickerDialog("Second reminder", secondTime, { secondTime = it; showSecondPicker = false }, { showSecondPicker = false })
}

@Composable
private fun TimePickerDialog(title: String, initial: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var hour by remember { mutableIntStateOf(initial / 60) }
    var minute by remember { mutableIntStateOf(initial % 60) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(hour.toString().padStart(2, '0'), { hour = it.filter(Char::isDigit).toIntOrNull()?.coerceIn(0,23) ?: hour }, label = { Text("Hour") }, singleLine = true, modifier = Modifier.weight(1f)); OutlinedTextField(minute.toString().padStart(2, '0'), { minute = it.filter(Char::isDigit).toIntOrNull()?.coerceIn(0,59) ?: minute }, label = { Text("Minute") }, singleLine = true, modifier = Modifier.weight(1f)) } }, confirmButton = { TextButton(onClick = { onSave(hour * 60 + minute) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

private fun timeLabel(minutes: Int?): String {
    if (minutes == null) return "Not set"
    val h24 = minutes / 60
    val m = minutes % 60
    val suffix = if (h24 >= 12) "PM" else "AM"
    val h = when (h24 % 12) { 0 -> 12; else -> h24 % 12 }
    return "%02d:%02d %s".format(h, m, suffix)
}

private fun dayLabel(mask: Int): String {
    if (mask == 127) return "Every day"
    if (mask == 31) return "Mon–Fri"
    return DayOfWeek.values().filter { mask and (1 shl (it.value - 1)) != 0 }.joinToString(", ") { it.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } }
}

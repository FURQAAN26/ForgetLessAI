package com.forgetless.ai.ui.screens.habits

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.IntentCompat
import com.forgetless.ai.data.local.entity.HabitEntity
import com.forgetless.ai.data.local.entity.ImportanceLevel
import com.forgetless.ai.data.local.entity.SubtaskEntity
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.components.VoiceTaskDialog
import com.forgetless.ai.ui.theme.CyanAccent
import com.forgetless.ai.ui.theme.RiskHigh
import com.forgetless.ai.ui.theme.RiskLow
import com.forgetless.ai.ui.theme.RiskModerate
import com.forgetless.ai.ui.theme.RiskVeryHigh
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private enum class HabitFilter { TODAY, ALL, COMPLETED }

@Composable
fun HabitsScreen(viewModel: HabitsViewModel) {
    val todayHabits by viewModel.todayHabits.collectAsState()
    val allHabits by viewModel.activeHabits.collectAsState()
    val subtasksMap by viewModel.subtasksByHabit.collectAsState()
    val hasCalendarWrite by viewModel.hasCalendarWritePermission.collectAsState()
    var filterMode by remember { mutableStateOf(HabitFilter.TODAY) }
    var editingHabit by remember { mutableStateOf<HabitEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<HabitEntity?>(null) }
    var reschedulingHabit by remember { mutableStateOf<HabitEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }
    val celebration by viewModel.celebrationMessage.collectAsState()
    LaunchedEffect(celebration) { celebration?.let { snackbarHostState.showSnackbar(it); viewModel.clearCelebration() } }

    val openHabits = remember(allHabits) { allHabits.filter { !it.isCompleted } }
    val completedHabits = remember(allHabits) { allHabits.filter { it.isCompleted } }
    val baseList = when (filterMode) {
        HabitFilter.TODAY -> todayHabits
        HabitFilter.ALL -> openHabits
        HabitFilter.COMPLETED -> completedHabits
    }
    val filtered = remember(baseList, searchQuery) {
        if (searchQuery.isBlank()) baseList else baseList.filter {
            it.name.contains(searchQuery, true) ||
                it.destination.contains(searchQuery, true) ||
                it.category.contains(searchQuery, true)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { showVoiceDialog = true },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Icon(Icons.Filled.Mic, "Add by voice")
                }
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Filled.Add, "Add habit")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (allHabits.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterMode == HabitFilter.TODAY,
                        onClick = { filterMode = HabitFilter.TODAY },
                        label = { Text("Today (${todayHabits.size})") }
                    )
                    FilterChip(
                        selected = filterMode == HabitFilter.ALL,
                        onClick = { filterMode = HabitFilter.ALL },
                        label = { Text("All (${openHabits.size})") }
                    )
                    FilterChip(
                        selected = filterMode == HabitFilter.COMPLETED,
                        onClick = { filterMode = HabitFilter.COMPLETED },
                        label = { Text("Done (${completedHabits.size})") }
                    )
                }
                OutlinedTextField(
                    searchQuery,
                    { searchQuery = it },
                    label = { Text("Search tasks & habits") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            if (allHabits.isNotEmpty() && filtered.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        when (filterMode) {
                            HabitFilter.TODAY -> "Nothing scheduled right now. Switch to All to view other days."
                            HabitFilter.ALL -> "No matching tasks or habits found."
                            HabitFilter.COMPLETED -> "No completed one-off tasks yet."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (allHabits.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "No habits or tasks yet. Tap + to add the first thing you keep forgetting.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filtered, key = { it.id }) { habit ->
                        HabitCard(
                            habit = habit,
                            subtasks = subtasksMap[habit.id].orEmpty(),
                            onToggleSubtask = { viewModel.toggleSubtask(it) },
                            onRemembered = { viewModel.markRemembered(habit) },
                            onForgotten = { viewModel.markForgotten(habit) },
                            onReopen = { viewModel.reopenTask(habit) },
                            onReschedule = { reschedulingHabit = habit },
                            onSyncCalendar = if (hasCalendarWrite && !habit.isCompleted) {
                                { viewModel.syncHabitToCalendar(habit) }
                            } else null,
                            onEdit = { editingHabit = habit },
                            onDeleteRequest = { pendingDelete = habit }
                        )
                    }
                }
            }
        }
    }

    if (showVoiceDialog) {
        VoiceTaskDialog(
            viewModel = viewModel,
            onDismiss = { showVoiceDialog = false },
            onOpenManualEditor = { showAddDialog = true }
        )
    }

    if (showAddDialog) {
        HabitEditDialog(
            viewModel = viewModel,
            initial = null,
            initialSubtasks = emptyList(),
            onDismiss = { showAddDialog = false },
            onSave = { saved, subs ->
                viewModel.saveHabit(saved, subs)
                showAddDialog = false
            }
        )
    }
    editingHabit?.let { current ->
        HabitEditDialog(
            viewModel = viewModel,
            initial = current,
            initialSubtasks = subtasksMap[current.id].orEmpty(),
            onDismiss = { editingHabit = null },
            onSave = { saved, subs ->
                viewModel.saveHabit(saved, subs)
                editingHabit = null
            }
        )
    }
    reschedulingHabit?.let { habit ->
        RescheduleDialog(
            habit = habit,
            onDismiss = { reschedulingHabit = null },
            onPick = { triggerAt, label ->
                viewModel.snoozeOrReschedule(habit, triggerAt, label)
                reschedulingHabit = null
            }
        )
    }
    pendingDelete?.let { habit ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${habit.name}?") },
            text = { Text("This removes the item, its subtasks, and its history from this device.") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteHabit(habit); pendingDelete = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HabitCard(
    habit: HabitEntity,
    subtasks: List<SubtaskEntity>,
    onToggleSubtask: (SubtaskEntity) -> Unit,
    onRemembered: () -> Unit,
    onForgotten: () -> Unit,
    onReopen: () -> Unit,
    onReschedule: () -> Unit,
    onSyncCalendar: (() -> Unit)?,
    onEdit: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val importanceColor = when (habit.importance) {
        ImportanceLevel.LOW -> RiskLow
        ImportanceLevel.MEDIUM -> RiskModerate
        ImportanceLevel.HIGH -> RiskHigh
        ImportanceLevel.CRITICAL -> RiskVeryHigh
    }
    val dueLabel = habit.dueAtEpochMillis?.let { due ->
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
        "Due ${fmt.format(Date(due))}"
    }
    val isOverdue = habit.dueAtEpochMillis != null && !habit.isCompleted && habit.dueAtEpochMillis < System.currentTimeMillis()

    FuturisticCard(accentColor = importanceColor.copy(alpha = 0.55f)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    Text(
                        habit.name,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (habit.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    )
                    StatusPill(habit.importance.name.lowercase().replaceFirstChar { it.uppercase() }, importanceColor)
                    if (dueLabel != null) {
                        StatusPill(
                            if (isOverdue) "Overdue" else dueLabel,
                            if (isOverdue) RiskVeryHigh else CyanAccent
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "${scheduleSummary(habit)} • ${timeLabel(habit.reminderTimeMinutes)}${habit.reminderTime2Minutes?.let { " + ${timeLabel(it)}" } ?: ""}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "${habit.destination} • ${habit.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Row {
                if (onSyncCalendar != null) {
                    IconButton(onClick = onSyncCalendar) { Icon(Icons.Filled.CalendarMonth, "Add to Calendar") }
                }
                if (!habit.isCompleted) {
                    IconButton(onClick = onReschedule) { Icon(Icons.Filled.Schedule, "Reschedule") }
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit") }
                IconButton(onClick = onDeleteRequest) { Icon(Icons.Filled.Delete, "Delete") }
            }
        }

        if (subtasks.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            val doneCount = subtasks.count { it.isDone }
            Text(
                "Checklist ($doneCount/${subtasks.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )
            subtasks.forEach { step ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Checkbox(
                        checked = step.isDone,
                        onCheckedChange = { onToggleSubtask(step) }
                    )
                    Text(
                        step.title,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (step.isDone) TextDecoration.LineThrough else TextDecoration.None
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            "Remembered ${habit.timesRemembered} • Forgotten ${habit.timesForgotten} lifetime",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (habit.isCompleted) {
                OutlinedButton(onClick = onReopen) { Text("Reopen task") }
            } else {
                Button(onClick = onRemembered) { Text(if (habit.isOneOff) "Complete ✓" else "Remembered ✓") }
                if (!habit.isOneOff) {
                    OutlinedButton(onClick = onForgotten) { Text("Forgot it") }
                }
            }
        }
    }
}

@Composable
private fun RescheduleDialog(
    habit: HabitEntity,
    onDismiss: () -> Unit,
    onPick: (Long, String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reschedule \"${habit.name}\"") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onPick(System.currentTimeMillis() + 15 * 60_000L, "15 minutes") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("In 15 minutes") }
                OutlinedButton(
                    onClick = { onPick(System.currentTimeMillis() + 60 * 60_000L, "1 hour") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("In 1 hour") }
                OutlinedButton(
                    onClick = {
                        val tomorrow9 = LocalDate.now().plusDays(1)
                            .atTime(9, 0)
                            .atZone(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                        onPick(tomorrow9, "tomorrow 9:00 AM")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Tomorrow 9:00 AM") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HabitEditDialog(
    viewModel: HabitsViewModel,
    initial: HabitEntity?,
    initialSubtasks: List<SubtaskEntity>,
    onDismiss: () -> Unit,
    onSave: (HabitEntity, List<SubtaskEntity>) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "Personal") }
    var destination by remember { mutableStateOf(initial?.destination ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var importance by remember { mutableStateOf(initial?.importance ?: ImportanceLevel.MEDIUM) }
    var isOneOff by remember { mutableStateOf(initial?.isOneOff ?: false) }
    var recurrenceType by remember { mutableStateOf(initial?.recurrenceType ?: "WEEKDAYS") }
    var mask by remember { mutableIntStateOf(initial?.scheduledDaysMask ?: 127) }
    var firstTime by remember { mutableStateOf(initial?.reminderTimeMinutes ?: 450) }
    var secondEnabled by remember { mutableStateOf(initial?.reminderTime2Minutes != null) }
    var secondTime by remember { mutableStateOf(initial?.reminderTime2Minutes ?: 1050) }
    var dueAtMillis by remember { mutableStateOf(initial?.dueAtEpochMillis) }
    var customSoundUri by remember { mutableStateOf(initial?.customSoundUri) }
    var subtasks by remember { mutableStateOf(initialSubtasks) }
    var newSubtaskTitle by remember { mutableStateOf("") }

    var showFirstPicker by remember { mutableStateOf(false) }
    var showSecondPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val ringtonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            customSoundUri = uri?.toString()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(
                Modifier
                    .padding(20.dp)
                    .heightIn(max = 700.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(if (initial == null) "New task or habit" else "Edit item", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isOneOff,
                        onClick = { isOneOff = false; if (recurrenceType == "NONE") recurrenceType = "WEEKDAYS" },
                        label = { Text("Recurring Habit") }
                    )
                    FilterChip(
                        selected = isOneOff,
                        onClick = { isOneOff = true; recurrenceType = "NONE"; secondEnabled = false },
                        label = { Text("One-off Task") }
                    )
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(name, { name = it }, label = { Text("Item / Task") }, placeholder = { Text("ID card, submit assignment...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(destination, { destination = it }, label = { Text("Where do you need it?") }, placeholder = { Text("College, gym, home...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(category, { category = it }, label = { Text("Category") }, placeholder = { Text("Personal, Study, Health...") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    val dateLabel = dueAtMillis?.let {
                        "Deadline: ${SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(it))}"
                    } ?: "No deadline set"
                    Text(dateLabel, style = MaterialTheme.typography.bodyMedium)
                    Row {
                        if (dueAtMillis != null) {
                            TextButton(onClick = { dueAtMillis = null }) { Text("Clear") }
                        }
                        TextButton(onClick = { showDatePicker = true }) { Text("Set date") }
                    }
                }

                if (!isOneOff) {
                    Spacer(Modifier.height(8.dp))
                    Text("Repeat", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("DAILY" to "Daily", "WEEKDAYS" to "Custom days", "MONTHLY" to "Monthly").forEach { (key, label) ->
                            FilterChip(
                                selected = recurrenceType == key,
                                onClick = {
                                    recurrenceType = key
                                    if (key == "DAILY") mask = 127
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (recurrenceType == "WEEKDAYS") {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DayOfWeek.values().forEach { day ->
                                val selected = mask and (1 shl (day.value - 1)) != 0
                                FilterChip(
                                    selected = selected,
                                    onClick = { mask = if (selected) mask and (1 shl (day.value - 1)).inv() else mask or (1 shl (day.value - 1)) },
                                    label = { Text(day.name.take(3).lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Reminder schedule", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("1st reminder: ${timeLabel(firstTime)}")
                    TextButton(onClick = { showFirstPicker = true }) { Text("Pick time") }
                }
                if (!isOneOff) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (secondEnabled) "2nd reminder: ${timeLabel(secondTime)}" else "One reminder is enough")
                        TextButton(onClick = { if (secondEnabled) showSecondPicker = true else secondEnabled = true }) {
                            Text(if (secondEnabled) "Pick time" else "Add 2nd")
                        }
                    }
                    if (secondEnabled) TextButton(onClick = { secondEnabled = false }) { Text("Remove second reminder") }
                }

                val conflicts = remember(dueAtMillis, firstTime) {
                    viewModel.findSchedulingConflicts(dueAtMillis, firstTime)
                }
                if (conflicts.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FuturisticCard(accentColor = RiskModerate) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = RiskModerate, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Calendar conflict: ${conflicts.first().title}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = {
                            viewModel.suggestConflictFreeMinutes(dueAtMillis, firstTime)?.let { firstTime = it }
                        }) { Text("Use conflict-free time") }
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (customSoundUri.isNullOrBlank()) "Sound: Default alarm" else "Sound: Custom tone", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row {
                        if (!customSoundUri.isNullOrBlank()) {
                            TextButton(onClick = { customSoundUri = null }) { Text("Reset") }
                        }
                        TextButton(onClick = {
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select reminder tone")
                                customSoundUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
                            }
                            ringtonePicker.launch(intent)
                        }) { Text("Choose") }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Subtasks / Checklist", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newSubtaskTitle,
                        onValueChange = { newSubtaskTitle = it },
                        label = { Text("Add step") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        enabled = newSubtaskTitle.isNotBlank(),
                        onClick = {
                            subtasks = subtasks + SubtaskEntity(habitId = initial?.id ?: 0L, title = newSubtaskTitle.trim())
                            newSubtaskTitle = ""
                        }
                    ) { Icon(Icons.Filled.Add, "Add subtask") }
                }
                subtasks.forEachIndexed { index, sub ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("• ${sub.title}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { subtasks = subtasks.toMutableList().apply { removeAt(index) } }) {
                            Icon(Icons.Filled.Close, "Remove step", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Text("Importance", style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ImportanceLevel.values().forEach { level ->
                        FilterChip(
                            selected = importance == level,
                            onClick = { importance = level },
                            label = { Text(level.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(enabled = name.isNotBlank() && destination.isNotBlank() && (isOneOff || mask != 0), onClick = {
                        val base = initial ?: HabitEntity(name = "", category = "General", destination = "", createdAtEpochMillis = System.currentTimeMillis())
                        onSave(
                            base.copy(
                                name = name.trim(),
                                category = category.trim().ifBlank { "Personal" },
                                destination = destination.trim(),
                                notes = notes.trim().ifBlank { null },
                                importance = importance,
                                scheduledDaysMask = if (recurrenceType == "DAILY") 127 else mask,
                                reminderTimeMinutes = firstTime,
                                reminderTime2Minutes = if (!isOneOff && secondEnabled) maxOf(firstTime + 1, secondTime) else null,
                                isOneOff = isOneOff,
                                dueAtEpochMillis = dueAtMillis,
                                recurrenceType = if (isOneOff) "NONE" else recurrenceType,
                                customSoundUri = customSoundUri
                            ),
                            subtasks
                        )
                    }) { Text("Save") }
                }
            }
        }
    }
    if (showFirstPicker) MaterialTimePickerDialog("First reminder", firstTime, { firstTime = it; showFirstPicker = false }, { showFirstPicker = false })
    if (showSecondPicker) MaterialTimePickerDialog("Second reminder", secondTime, { secondTime = it; showSecondPicker = false }, { showSecondPicker = false })
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dueAtMillis ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dueAtMillis = datePickerState.selectedDateMillis
                    showDatePicker = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialTimePickerDialog(title: String, initial: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(
        initialHour = (initial / 60).coerceIn(0, 23),
        initialMinute = (initial % 60).coerceIn(0, 59),
        is24Hour = false
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onSave(state.hour * 60 + state.minute) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun scheduleSummary(habit: HabitEntity): String = when {
    habit.isOneOff -> "One-off task"
    habit.recurrenceType == "MONTHLY" -> "Monthly"
    habit.recurrenceType == "DAILY" -> "Daily"
    else -> dayLabel(habit.scheduledDaysMask)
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

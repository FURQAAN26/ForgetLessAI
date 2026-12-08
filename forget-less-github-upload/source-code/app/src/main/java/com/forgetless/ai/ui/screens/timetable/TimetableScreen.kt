package com.forgetless.ai.ui.screens.timetable

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.TimetableSlotEntity
import com.forgetless.ai.ui.TimetableViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.theme.CyanAccent
import com.forgetless.ai.ui.theme.RiskLow
import com.forgetless.ai.ui.theme.RiskModerate
import com.forgetless.ai.ui.theme.Teal40
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun TimetableScreen(viewModel: TimetableViewModel) {
    val allSlots by viewModel.allSlots.collectAsState()
    val todayCarry by viewModel.todayCarrySummary.collectAsState()
    val status by viewModel.statusMessage.collectAsState()

    var selectedDay by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var showAddDialog by remember { mutableStateOf(false) }
    var customCarryItem by remember { mutableStateOf("") }
    val checkedTodayItems = remember { mutableStateListOf<String>() }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.importTimetableUri(it, selectedDay) }
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.importTimetableUri(it, selectedDay) }
    }

    val slotsForSelectedDay = remember(allSlots, selectedDay) {
        allSlots.filter { it.dayOfWeek == selectedDay }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "College Timetable & Gear",
                subtitle = "Upload an Image/PDF or enter classes to auto-build your carry list"
            )
        }

        status?.let { msg ->
            item {
                FuturisticCard(accentColor = CyanAccent) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::clearStatus) { Text("OK") }
                    }
                }
            }
        }

        item {
            FuturisticCard(accentColor = MaterialTheme.colorScheme.primary) {
                Text("Upload Timetable (ML Kit OCR)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { imagePicker.launch("image/*") }) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Image")
                    }
                    OutlinedButton(onClick = { pdfPicker.launch("application/pdf") }) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF")
                    }
                    OutlinedButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Manual Slot")
                    }
                }
            }
        }

        item {
            FuturisticCard(accentColor = if (todayCarry.isHoliday) RiskModerate else Teal40) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Things to Carry Today", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (todayCarry.isHoliday) "Holiday override active — regular classes skipped"
                            else "${todayCarry.items.size} item(s) required today",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilterChip(
                        selected = todayCarry.isHoliday,
                        onClick = viewModel::toggleTodayHoliday,
                        label = { Text(if (todayCarry.isHoliday) "Holiday ✓" else "Mark Holiday") }
                    )
                }

                if (todayCarry.items.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    todayCarry.items.forEach { gear ->
                        val checked = gear in checkedTodayItems
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) checkedTodayItems.add(gear) else checkedTodayItems.remove(gear)
                                }
                            )
                            Text(
                                gear,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customCarryItem,
                        onValueChange = { customCarryItem = it },
                        label = { Text("Add extra item today") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        enabled = customCarryItem.isNotBlank(),
                        onClick = {
                            viewModel.addExtraItemForToday(customCarryItem)
                            customCarryItem = ""
                        }
                    ) { Text("Add") }
                }
            }
        }

        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..6).forEach { dayVal ->
                    val name = DayOfWeek.of(dayVal).name.take(3).lowercase().replaceFirstChar { it.uppercase() }
                    FilterChip(
                        selected = selectedDay == dayVal,
                        onClick = { selectedDay = dayVal },
                        label = { Text(name) }
                    )
                }
            }
        }

        if (slotsForSelectedDay.isEmpty()) {
            item {
                FuturisticCard {
                    Text(
                        "No classes saved for ${DayOfWeek.of(selectedDay).name.lowercase().replaceFirstChar { it.uppercase() }}. Upload an image/PDF or tap Manual Slot.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(slotsForSelectedDay, key = { it.id }) { slot ->
                TimetableSlotCard(
                    slot = slot,
                    onToggleCancel = { viewModel.toggleCancelSlot(slot) },
                    onDelete = { viewModel.deleteSlot(slot) }
                )
            }
        }
    }

    if (showAddDialog) {
        var subject by remember { mutableStateOf("") }
        var startTime by remember { mutableStateOf("09:00") }
        var selectedType by remember { mutableStateOf("LECTURE") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Timetable Class") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(subject, { subject = it }, label = { Text("Subject (e.g. Chemistry Lab)") }, singleLine = true)
                    OutlinedTextField(startTime, { startTime = it }, label = { Text("Start time (HH:mm)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("LECTURE", "LAB", "SPORTS").forEach { t ->
                            FilterChip(selected = selectedType == t, onClick = { selectedType = t }, label = { Text(t) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = subject.isNotBlank(), onClick = {
                    viewModel.addManualSlot(selectedDay, subject, startTime, selectedType)
                    showAddDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TimetableSlotCard(
    slot: TimetableSlotEntity,
    onToggleCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = when {
        slot.isOverriddenCancelled -> RiskModerate
        slot.type == "LAB" -> CyanAccent
        else -> RiskLow
    }
    FuturisticCard(accentColor = accent.copy(alpha = 0.55f)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        slot.subjectName,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (slot.isOverriddenCancelled) TextDecoration.LineThrough else TextDecoration.None
                    )
                    StatusPill(if (slot.isOverriddenCancelled) "Cancelled" else slot.type, accent)
                }
                Spacer(Modifier.height(4.dp))
                Text("${slot.startTime} • Carry: ${slot.requiredItems}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row {
                TextButton(onClick = onToggleCancel) {
                    Text(if (slot.isOverriddenCancelled) "Restore" else "Cancel")
                }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete") }
            }
        }
    }
}

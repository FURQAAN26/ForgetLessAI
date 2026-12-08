package com.forgetless.ai.ui.components

import android.app.Activity
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.forgetless.ai.domain.voice.ParsedVoiceTask
import com.forgetless.ai.domain.voice.VoiceAssistant
import com.forgetless.ai.domain.voice.VoiceCommand
import com.forgetless.ai.domain.voice.VoiceTaskParser
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.theme.RiskModerate
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceTaskDialog(
    viewModel: HabitsViewModel,
    onDismiss: () -> Unit,
    onOpenManualEditor: () -> Unit
) {
    val context = LocalContext.current
    val voiceAssistant = remember { VoiceAssistant(context) }
    val speechAvailable = remember { voiceAssistant.isSpeechRecognitionAvailable() }
    val hasCalendarWrite by viewModel.hasCalendarWritePermission.collectAsState()

    var ttsReady by remember { mutableStateOf(false) }
    LaunchedEffect(voiceAssistant) {
        voiceAssistant.initTts { ready -> ttsReady = ready }
    }
    DisposableEffect(voiceAssistant) {
        onDispose { voiceAssistant.shutdown() }
    }

    var inputText by remember { mutableStateOf("") }
    var parsedTask by remember { mutableStateOf<ParsedVoiceTask?>(null) }
    var titleField by remember { mutableStateOf("") }
    var destinationField by remember { mutableStateOf("") }
    var reminderMinutes by remember { mutableIntStateOf(9 * 60) }
    var syncToCalendar by remember { mutableStateOf(false) }
    var statusFeedback by remember { mutableStateOf<String?>(null) }
    var showTimePicker by remember { mutableStateOf(false) }

    fun processTranscript(text: String) {
        inputText = text
        statusFeedback = null
        when (val cmd = voiceAssistant.parseCommand(text)) {
            is VoiceCommand.CreateTask -> {
                val p = cmd.parsed
                parsedTask = p
                titleField = p.title
                destinationField = p.destination ?: ""
                reminderMinutes = p.reminderMinutes ?: (9 * 60)
                if (p.clarificationNeeded.isNotEmpty() && ttsReady) {
                    voiceAssistant.speak(p.clarificationNeeded.first())
                }
            }
            else -> {
                parsedTask = null
                val reply = viewModel.executeVoiceStatusCommand(cmd)
                statusFeedback = reply
                if (ttsReady) voiceAssistant.speak(reply)
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                processTranscript(spoken)
            }
        }
    }

    val duePreviewMillis = remember(parsedTask, reminderMinutes) {
        parsedTask?.dueDateOffsetDays?.let { offset ->
            LocalDate.now().plusDays(offset.toLong())
                .atTime(reminderMinutes / 60, reminderMinutes % 60)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }
    }
    val conflicts = remember(duePreviewMillis, reminderMinutes, parsedTask) {
        if (parsedTask == null) emptyList()
        else viewModel.findSchedulingConflicts(duePreviewMillis, reminderMinutes)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(
                Modifier
                    .padding(20.dp)
                    .heightIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Voice Assistant", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Speak a task like \"Remind me to take umbrella to college at 8:30 am tomorrow\" or ask \"What's my risk?\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))

                if (speechAvailable) {
                    Button(
                        onClick = {
                            runCatching { speechLauncher.launch(voiceAssistant.buildRecognizerIntent()) }
                                .onFailure { statusFeedback = "Speech prompt unavailable — use manual entry below." }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Tap to Speak")
                    }
                } else {
                    Text(
                        "On-device speech recognition isn't available here — type your command below or open the manual form.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskModerate
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = { Text("Or type command / task") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        enabled = inputText.isNotBlank(),
                        onClick = { processTranscript(inputText) }
                    ) { Text("Parse") }
                }

                statusFeedback?.let { msg ->
                    Spacer(Modifier.height(12.dp))
                    FuturisticCard(accentColor = MaterialTheme.colorScheme.secondary) {
                        Text(msg, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                parsedTask?.let { parsed ->
                    Spacer(Modifier.height(14.dp))
                    if (parsed.clarificationNeeded.isNotEmpty()) {
                        FuturisticCard(accentColor = RiskModerate) {
                            Text("Clarification needed", style = MaterialTheme.typography.labelLarge, color = RiskModerate)
                            Spacer(Modifier.height(4.dp))
                            parsed.clarificationNeeded.forEach { q ->
                                Text("• $q", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = titleField,
                        onValueChange = { titleField = it },
                        label = { Text("Task / Item") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = destinationField,
                        onValueChange = { destinationField = it },
                        label = { Text("Destination (required)") },
                        placeholder = { Text("Home, College, Work...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reminder: ${formatMinutes(reminderMinutes)}", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { showTimePicker = true }) { Text("Change time") }
                    }

                    if (conflicts.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        FuturisticCard(accentColor = RiskModerate) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = RiskModerate, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Conflicts with \"${conflicts.first().title}\"", style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = {
                                viewModel.suggestConflictFreeMinutes(duePreviewMillis, reminderMinutes)?.let {
                                    reminderMinutes = it
                                }
                            }) { Text("Shift to conflict-free time") }
                        }
                    }

                    if (hasCalendarWrite) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = syncToCalendar, onCheckedChange = { syncToCalendar = it })
                            Text("Also add to device calendar", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {
                        onDismiss()
                        onOpenManualEditor()
                    }) { Text("Manual Form") }
                    Row {
                        TextButton(onClick = onDismiss) { Text("Close") }
                        if (parsedTask != null) {
                            Spacer(Modifier.width(6.dp))
                            Button(
                                enabled = titleField.isNotBlank() && destinationField.isNotBlank(),
                                onClick = {
                                    viewModel.createTaskFromVoice(
                                        parsed = parsedTask!!,
                                        titleOverride = titleField,
                                        destinationOverride = destinationField,
                                        reminderMinutesOverride = reminderMinutes,
                                        alsoSyncCalendar = syncToCalendar
                                    )
                                    onDismiss()
                                }
                            ) { Text("Save Task") }
                        }
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = reminderMinutes / 60,
            initialMinute = reminderMinutes % 60,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pick reminder time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    reminderMinutes = state.hour * 60 + state.minute
                    showTimePicker = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } }
        )
    }
}

private fun formatMinutes(minutes: Int): String {
    val h24 = minutes / 60
    val m = minutes % 60
    val suffix = if (h24 >= 12) "PM" else "AM"
    val h = when (h24 % 12) { 0 -> 12; else -> h24 % 12 }
    return "%02d:%02d %s".format(h, m, suffix)
}

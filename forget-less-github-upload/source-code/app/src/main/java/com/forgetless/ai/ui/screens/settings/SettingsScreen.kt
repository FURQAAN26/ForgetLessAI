package com.forgetless.ai.ui.screens.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forgetless.ai.domain.auth.FacebookAuthHelper
import com.forgetless.ai.domain.voice.VoiceAssistant
import com.forgetless.ai.ui.SettingsViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.theme.ThemePreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val theme by viewModel.themePreference.collectAsState()
    val voiceEnabled by viewModel.voiceEnabled.collectAsState()
    val voiceStyle by viewModel.voiceStyle.collectAsState()
    val syncEnabled by viewModel.syncEnabled.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val hasCalendarToken by viewModel.hasGoogleCalendarToken.collectAsState()
    val lastCalSync by viewModel.lastCalendarSyncMillis.collectAsState()
    val calendarStatus by viewModel.calendarSyncStatus.collectAsState()
    val calendarConsentIntent by viewModel.calendarConsentIntent.collectAsState()
    val exportIntent by viewModel.exportEvent.collectAsState()
    val profile by viewModel.userProfile.collectAsState()
    val context = LocalContext.current
    val voiceAssistant = remember { VoiceAssistant(context) }
    val facebookAuth = remember { FacebookAuthHelper(context) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var facebookError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(voiceAssistant) {
        onDispose { voiceAssistant.shutdown() }
    }

    val calendarConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val activity = context as? Activity
        if (result.resultCode == Activity.RESULT_OK && activity != null) {
            viewModel.handleCalendarConsentResult(activity, result.data)
        }
    }

    LaunchedEffect(calendarConsentIntent) {
        calendarConsentIntent?.let { pending ->
            calendarConsentLauncher.launch(IntentSenderRequest.Builder(pending).build())
            viewModel.clearCalendarConsentIntent()
        }
    }

    // Whenever the ViewModel prepares a CSV share Intent, hand it to Android's share sheet.
    LaunchedEffect(exportIntent) {
        exportIntent?.let { intent ->
            context.startActivity(Intent.createChooser(intent, "Export ForgetLess data"))
            viewModel.clearExportEvent()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionHeader(
            title = "Settings",
            subtitle = "Theme, voice reminders, cloud sync, privacy, and diagnostics"
        )

        FuturisticCard {
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            SingleChoiceRow(
                options = listOf("System" to ThemePreference.SYSTEM, "Light" to ThemePreference.LIGHT, "Dark" to ThemePreference.DARK),
                selected = theme,
                onSelect = viewModel::setTheme
            )
        }

        FuturisticCard {
            Text("Voice reminders", style = MaterialTheme.typography.titleMedium)
            SwitchRow("Speak reminders aloud", voiceEnabled) { viewModel.setVoiceEnabled(it) }
            Button(onClick = {
                voiceAssistant.initTts { ready ->
                    if (ready) voiceAssistant.speak("${voiceStyle}. This is your ForgetLess reminder voice. Don't leave without the thing you need.")
                }
            }) { Text("Test voice") }
            Spacer(Modifier.height(10.dp))
            Text("Reminder voice", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Concise", "Friendly", "Coach").forEach { style ->
                    FilterChip(selected = voiceStyle == style, onClick = { viewModel.setVoiceStyle(style) }, label = { Text(style) })
                }
            }
        }

        FuturisticCard {
            Text("Cross-device sync", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                if (authState.isSignedIn) "Signed in as ${authState.email}" else "Not signed in — sync is off",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            authState.error?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            facebookError?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(10.dp))

            if (authState.isSignedIn) {
                SwitchRow("Sync habits across your devices", syncEnabled) { viewModel.setSyncEnabled(it) }
                Spacer(Modifier.height(6.dp))
                if (hasCalendarToken) {
                    val lastText = if (lastCalSync > 0L) {
                        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(lastCalSync))
                    } else "Never"
                    Text("Google Calendar connected • Last sync: $lastText", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    FilledTonalButton(onClick = { viewModel.syncGoogleCalendarNow() }) {
                        Text("Sync Google Calendar Now")
                    }
                } else {
                    OutlinedButton(onClick = {
                        (context as? Activity)?.let { viewModel.requestGoogleCalendarAccess(it) }
                    }) { Text("Connect Google Calendar Sync") }
                }
                calendarStatus?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { viewModel.signOut() }) { Text("Sign out") }
            } else {
                Button(onClick = {
                    val activity = context as? Activity
                    if (activity != null) {
                        viewModel.signInWithGoogle(activity)
                    }
                }) { Text("Continue with Google") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    val activity = context as? Activity
                    if (activity == null) {
                        facebookError = "Unable to launch Facebook sign-in from this context."
                        return@OutlinedButton
                    }
                    facebookError = null
                    facebookAuth.launch(activity) { success, error ->
                        if (success) {
                            viewModel.refreshAuthState()
                        } else {
                            facebookError = error
                        }
                    }
                }) { Text("Continue with Facebook") }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Requires google-services.json + Google/Calendar OAuth configured in Google Cloud Console (see README).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        FuturisticCard {
            Text("Privacy & Data", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "All habit data is stored on this device by default. Turning on sync copies it to " +
                    "your own Firebase account so your other signed-in devices can see it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.requestExport() }) {
                    Text("Export CSV")
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete all data")
                }
            }
        }

        FuturisticCard {
            Text("Profile & About", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                if (profile.name.isBlank()) "No profile yet" else "${profile.name} • ${profile.role.ifBlank { "Personal use" }}",
                style = MaterialTheme.typography.bodyMedium
            )
            if (profile.purpose.isNotBlank()) {
                Text("Goal: ${profile.purpose}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            DiagnosticsPanel()
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete everything?") },
            text = {
                Text(
                    "This permanently deletes every habit, all history, and signs you out. " +
                        "This cannot be undone. Consider exporting a CSV backup first."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAllData { showDeleteConfirm = false }
                }) { Text("Delete everything") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

/** Satisfies the "app version and diagnostics" item from the Settings screen spec —
 *  real values read from the running app and device, nothing hardcoded. */
@Composable
private fun DiagnosticsPanel() {
    val context = LocalContext.current
    val info = remember {
        try {
            val pkg = context.packageManager.getPackageInfo(context.packageName, 0)
            val versionCode = if (android.os.Build.VERSION.SDK_INT >= 28) pkg.longVersionCode else @Suppress("DEPRECATION") pkg.versionCode.toLong()
            "Version ${pkg.versionName} (build $versionCode)\n" +
                "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})\n" +
                "Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
        } catch (e: Exception) {
            "Diagnostics unavailable"
        }
    }
    Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> SingleChoiceRow(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Row {
        options.forEach { (label, value) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(label) },
                modifier = Modifier.padding(end = 8.dp)
            )
        }
    }
}

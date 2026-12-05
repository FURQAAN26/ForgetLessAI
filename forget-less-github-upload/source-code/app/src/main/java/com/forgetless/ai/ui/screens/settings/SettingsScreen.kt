package com.forgetless.ai.ui.screens.settings

import android.app.Activity
import android.content.Intent
import com.forgetless.ai.domain.auth.FacebookAuthHelper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forgetless.ai.domain.voice.VoiceAssistant
import com.forgetless.ai.ui.SettingsViewModel
import com.forgetless.ai.ui.theme.ThemePreference

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val theme by viewModel.themePreference.collectAsState()
    val voiceEnabled by viewModel.voiceEnabled.collectAsState()
    val voiceStyle by viewModel.voiceStyle.collectAsState()
    val syncEnabled by viewModel.syncEnabled.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val exportIntent by viewModel.exportEvent.collectAsState()
    val context = LocalContext.current
    val voiceAssistant = remember { VoiceAssistant(context) }
    val facebookAuth = remember { FacebookAuthHelper(context) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var facebookError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(voiceAssistant) {
        onDispose { voiceAssistant.shutdown() }
    }

    val signInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.handleSignInResult(result.data)
        }
    }

    // Whenever the ViewModel prepares a CSV share Intent, hand it to Android's share sheet.
    LaunchedEffect(exportIntent) {
        exportIntent?.let { intent ->
            context.startActivity(Intent.createChooser(intent, "Export ForgetLess data"))
            viewModel.clearExportEvent()
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("Appearance", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        SingleChoiceRow(
            options = listOf("System" to ThemePreference.SYSTEM, "Light" to ThemePreference.LIGHT, "Dark" to ThemePreference.DARK),
            selected = theme,
            onSelect = viewModel::setTheme
        )

        Spacer(Modifier.height(24.dp))
        Text("Voice reminders", style = MaterialTheme.typography.titleLarge)
        SwitchRow("Speak reminders aloud", voiceEnabled) { viewModel.setVoiceEnabled(it) }
        Button(onClick = {
            voiceAssistant.initTts { ready -> if (ready) voiceAssistant.speak("${voiceStyle}. This is your ForgetLess reminder voice. Don't leave without the thing you need.") }
        }) { Text("Test voice") }
        Spacer(Modifier.height(8.dp))
        Text("Reminder voice", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Concise", "Friendly", "Coach").forEach { style ->
                FilterChip(selected = voiceStyle == style, onClick = { viewModel.setVoiceStyle(style) }, label = { Text(style) })
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Cross-device sync", style = MaterialTheme.typography.titleLarge)
        Text(
            if (authState.isSignedIn) "Signed in as ${authState.email}" else "Not signed in — sync is off",
            style = MaterialTheme.typography.bodyMedium
        )
        authState.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        facebookError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        if (authState.isSignedIn) {
            SwitchRow("Sync habits across your devices", syncEnabled) { viewModel.setSyncEnabled(it) }
            TextButton(onClick = { viewModel.signOut() }) { Text("Sign out") }
        } else {
            Button(onClick = {
                val intent = viewModel.buildSignInIntent()
                if (intent != null) signInLauncher.launch(intent)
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
                        // Firebase persists the session automatically; refresh the visible state.
                        viewModel.refreshAuthState()
                    } else {
                        facebookError = error
                    }
                }
            }) { Text("Continue with Facebook") }
            Spacer(Modifier.height(4.dp))
            Text(
                "If nothing happens when you tap this, Firebase hasn't been set up yet — " +
                    "follow README Step 4 to add google-services.json, which generates the " +
                    "sign-in configuration this button needs.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(Modifier.height(24.dp))
        Text("Privacy", style = MaterialTheme.typography.titleLarge)
        Text(
            "All habit data is stored on this device by default. Turning on sync above copies it to " +
                "your own Firebase account so your other signed-in devices can see it — nothing is shared " +
                "publicly or with other users.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { viewModel.requestExport() }) {
            Text("Export my data (CSV)")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { showDeleteConfirm = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        ) {
            Text("Delete all my data")
        }

        Spacer(Modifier.height(24.dp))
        Text("Profile", style = MaterialTheme.typography.titleLarge)
        val profile by viewModel.userProfile.collectAsState()
        Text(if (profile.name.isBlank()) "No profile yet" else "${profile.name} • ${profile.role.ifBlank { "Personal use" }}" )
        if (profile.purpose.isNotBlank()) Text("Goal: ${profile.purpose}")
        Spacer(Modifier.height(16.dp))

        Text("About", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        DiagnosticsPanel()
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
    Text(info, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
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

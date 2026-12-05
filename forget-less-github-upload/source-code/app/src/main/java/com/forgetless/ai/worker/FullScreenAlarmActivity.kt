package com.forgetless.ai.worker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.ui.theme.ForgetLessTheme

class FullScreenAlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val habitId = intent.getLongExtra("habitId", -1L)
        val habitName = intent.getStringExtra("habitName") ?: "an item"
        setContent {
            ForgetLessTheme {
                AlarmScreen(
                    habitName = habitName,
                    canAct = habitId != -1L,
                    onChecked = {
                        sendAction(habitId, "ACTION_CHECKED")
                        finish()
                    },
                    onSnooze = {
                        sendAction(habitId, "ACTION_SNOOZE")
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }

    private fun sendAction(habitId: Long, action: String) {
        if (habitId == -1L) return
        sendBroadcast(
            Intent(this, NotificationActionReceiver::class.java).apply {
                this.action = action
                putExtra("habitId", habitId)
            }
        )
    }
}

@Composable
private fun AlarmScreen(
    habitName: String,
    canAct: Boolean,
    onChecked: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Don't forget:", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(habitName, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(32.dp))
            if (canAct) {
                Button(onClick = onChecked, modifier = Modifier.fillMaxWidth()) {
                    Text("Remembered ✓")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth()) {
                    Text("Snooze 10 min")
                }
                Spacer(Modifier.height(10.dp))
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Dismiss")
            }
        }
    }
}

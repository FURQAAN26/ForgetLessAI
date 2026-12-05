package com.forgetless.ai.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.repository.UserProfile
import com.forgetless.ai.ui.SettingsViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.StatusPill

@Composable
fun OnboardingScreen(viewModel: SettingsViewModel) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Student") }
    var wake by remember { mutableStateOf("07:00") }
    var sleep by remember { mutableStateOf("23:00") }

    val progress by animateFloatAsState(
        targetValue = (step + 1) / 3f,
        animationSpec = tween(durationMillis = 300),
        label = "onboardingProgress"
    )

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("FORGETLESS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                StatusPill("Step ${step + 1} / 3", MaterialTheme.colorScheme.secondary)
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(5.dp))
            Spacer(Modifier.height(20.dp))

            AnimatedContent(targetState = step, label = "onboardingStep") { currentStep ->
                FuturisticCard(accentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) {
                    Text(
                        when (currentStep) {
                            0 -> "Welcome 👋"
                            1 -> "Let's personalize it"
                            else -> "Build your daily rhythm"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when (currentStep) {
                            0 -> "ForgetLess learns from your own routine and helps you remember the things humans mysteriously forget despite owning brains."
                            1 -> "A few basics are enough. You can change them later in Settings."
                            else -> "These times help ForgetLess choose sensible reminder windows. Nothing is sent anywhere by default."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))

                    when (currentStep) {
                        0 -> {
                            OutlinedTextField(name, { name = it }, label = { Text("What should we call you?") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(age, { age = it.filter(Char::isDigit).take(3) }, label = { Text("Age") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        1 -> {
                            OutlinedTextField(purpose, { purpose = it }, label = { Text("What do you want ForgetLess to help with?") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                            Spacer(Modifier.height(12.dp))
                            Text("You are", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Student", "Working", "Other").forEach { option ->
                                    FilterChip(selected = role == option, onClick = { role = option }, label = { Text(option) })
                                }
                            }
                        }
                        else -> {
                            OutlinedTextField(wake, { wake = it }, label = { Text("Typical wake-up time (HH:mm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(sleep, { sleep = it }, label = { Text("Typical sleep time (HH:mm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (step > 0) TextButton(onClick = { step-- }) { Text("Back") } else Spacer(Modifier.width(1.dp))
                Button(
                    enabled = when (step) {
                        0 -> name.isNotBlank() && age.isNotBlank()
                        1 -> purpose.isNotBlank()
                        else -> true
                    },
                    onClick = {
                        if (step < 2) step++
                        else viewModel.saveProfile(UserProfile(name.trim(), age.toIntOrNull() ?: 0, purpose.trim(), role, wake.trim(), sleep.trim()))
                    }
                ) { Text(if (step == 2) "Start ForgetLess 🚀" else "Continue") }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "You can change these details later. Login/sync is optional and available in Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

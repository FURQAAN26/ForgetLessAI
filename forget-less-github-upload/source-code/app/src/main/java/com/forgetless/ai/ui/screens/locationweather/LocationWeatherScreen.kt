package com.forgetless.ai.ui.screens.locationweather

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.remote.weather.WeatherState
import com.forgetless.ai.domain.location.LocationResult
import com.forgetless.ai.ui.HabitsViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.theme.CyanAccent

@Composable
fun LocationWeatherScreen(viewModel: HabitsViewModel) {
    val location by viewModel.locationResult.collectAsState()
    val weather by viewModel.weatherState.collectAsState()
    val geofenceEnabled by viewModel.geofenceRemindersEnabled.collectAsState()
    val saved by viewModel.savedDestinations.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshLocationAndWeather() }

    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) viewModel.setGeofenceRemindersEnabled(true) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionHeader(
            title = "Location & Weather",
            subtitle = "On-demand GPS context, local forecast, and geofence places"
        )

        FuturisticCard(accentColor = CyanAccent.copy(alpha = 0.5f)) {
            Text("Location", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Used only to fetch local weather and detect when you're near a saved place. " +
                    "Location is never tracked continuously in the background unless you enable geofence reminders below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            when (location) {
                LocationResult.PermissionDenied -> {
                    Button(onClick = {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    }) { Text("Grant location permission") }
                }
                is LocationResult.Success -> {
                    val loc = location as LocationResult.Success
                    Text("Coordinates: %.4f, %.4f".format(loc.latitude, loc.longitude))
                    TextButton(onClick = { viewModel.refreshLocationAndWeather() }) { Text("Refresh") }
                }
                LocationResult.LocationUnavailable -> Text("Location unavailable right now — check GPS is on.")
                LocationResult.Timeout -> Text("Location request timed out.")
                null -> Text("Loading…")
            }
        }

        FuturisticCard {
            Text("Weather", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            when (weather) {
                WeatherState.Loading -> Text("Loading weather…")
                is WeatherState.Success -> {
                    val w = weather as WeatherState.Success
                    Text("${w.snapshot.temperatureC.toInt()}°C, ${w.snapshot.forecastSummary}", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Text("Rain chance: ${w.snapshot.precipitationProbability}%", style = MaterialTheme.typography.bodyMedium)
                    if (w.isStale) Text("This data may be out of date.", style = MaterialTheme.typography.bodySmall)
                }
                is WeatherState.Error -> {
                    val e = weather as WeatherState.Error
                    Text(e.message)
                    e.cached?.let { Text("Last known: ${it.temperatureC.toInt()}°C, ${it.forecastSummary}") }
                }
            }
        }

        FuturisticCard {
            Text("Geofence departure reminders", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "When this is on, ForgetLess can remind you about relevant items when you leave or arrive at a " +
                    "saved place — even if the app isn't open. This needs \"Allow all the time\" " +
                    "location access. The OS watches saved points and wakes the app only when you cross one.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Enable geofence reminders", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = geofenceEnabled,
                    onCheckedChange = { wantsOn ->
                        if (!wantsOn) {
                            viewModel.setGeofenceRemindersEnabled(false)
                        } else if (viewModel.hasBackgroundLocationPermission()) {
                            viewModel.setGeofenceRemindersEnabled(true)
                        } else if (android.os.Build.VERSION.SDK_INT >= 29) {
                            backgroundPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        } else {
                            viewModel.setGeofenceRemindersEnabled(true)
                        }
                    }
                )
            }
        }

        FuturisticCard {
            Text("Save a destination", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Saves your current coordinates under a name (e.g. \"Home\" or \"College\") so the Route screen " +
                    "and geofence reminders can use it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            var newDestinationName by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newDestinationName,
                    onValueChange = { newDestinationName = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = newDestinationName.isNotBlank() && location is LocationResult.Success,
                    onClick = {
                        viewModel.saveCurrentLocationAsDestination(newDestinationName.trim())
                        newDestinationName = ""
                    }
                ) { Text("Save here") }
            }

            if (saved.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Saved places", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                saved.forEach { dest -> Text("• ${dest.name}", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

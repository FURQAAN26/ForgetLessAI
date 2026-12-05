package com.forgetless.ai.ui.screens.locationweather

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.remote.weather.WeatherState
import com.forgetless.ai.domain.location.LocationResult
import com.forgetless.ai.ui.HabitsViewModel

@Composable
fun LocationWeatherScreen(viewModel: HabitsViewModel) {
    val location by viewModel.locationResult.collectAsState()
    val weather by viewModel.weatherState.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshLocationAndWeather() }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Location", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Used only to fetch local weather and detect when you're near a saved place. " +
                "Location is never tracked continuously in the background unless you enable geofence reminders below.",
            style = MaterialTheme.typography.bodyMedium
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

        Spacer(Modifier.height(24.dp))
        Text("Weather", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        when (weather) {
            WeatherState.Loading -> Text("Loading weather…")
            is WeatherState.Success -> {
                val w = weather as WeatherState.Success
                Text("${w.snapshot.temperatureC.toInt()}°C, ${w.snapshot.forecastSummary}")
                Text("Rain chance: ${w.snapshot.precipitationProbability}%")
                if (w.isStale) Text("This data may be out of date.")
            }
            is WeatherState.Error -> {
                val e = weather as WeatherState.Error
                Text(e.message)
                e.cached?.let { Text("Last known: ${it.temperatureC.toInt()}°C, ${it.forecastSummary}") }
            }
        }

        Spacer(Modifier.height(24.dp))
        Text("Geofence departure reminders", style = MaterialTheme.typography.titleLarge)
        val geofenceEnabled by viewModel.geofenceRemindersEnabled.collectAsState()
        val backgroundPermissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted -> if (granted) viewModel.setGeofenceRemindersEnabled(true) }

        Text(
            "When this is on, ForgetLess can remind you about relevant items when you leave a " +
                "saved place — even if the app isn't open. This needs \"Allow all the time\" " +
                "location access, which is more than the basic weather lookup above uses. " +
                "Nothing is tracked continuously; the OS itself watches the saved points and " +
                "wakes the app only when you cross one.",
            style = MaterialTheme.typography.bodyMedium
        )
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Enable geofence reminders")
            Switch(
                checked = geofenceEnabled,
                onCheckedChange = { wantsOn ->
                    if (!wantsOn) {
                        viewModel.setGeofenceRemindersEnabled(false)
                    } else if (viewModel.hasBackgroundLocationPermission()) {
                        viewModel.setGeofenceRemindersEnabled(true)
                    } else if (android.os.Build.VERSION.SDK_INT >= 29) {
                        backgroundPermissionLauncher.launch(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    } else {
                        viewModel.setGeofenceRemindersEnabled(true) // pre-Android 10: foreground permission is enough
                    }
                }
            )
        }

        Spacer(Modifier.height(16.dp))
        Text("Save a destination", style = MaterialTheme.typography.titleMedium)
        Text(
            "Saves your current coordinates under a name (e.g. \"College\") so the Route screen " +
                "and geofence reminders can use it.",
            style = MaterialTheme.typography.bodyMedium
        )
        var newDestinationName by remember { mutableStateOf("") }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            OutlinedTextField(
                value = newDestinationName,
                onValueChange = { newDestinationName = it },
                label = { Text("Name") },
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

        val saved by viewModel.savedDestinations.collectAsState()
        if (saved.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            saved.forEach { dest -> Text("• ${dest.name}", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

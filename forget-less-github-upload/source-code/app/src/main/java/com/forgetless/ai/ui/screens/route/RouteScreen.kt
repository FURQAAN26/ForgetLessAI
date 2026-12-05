package com.forgetless.ai.ui.screens.route

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.data.remote.route.RouteState
import com.forgetless.ai.ui.RouteViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*

@Composable
fun RouteScreen(viewModel: RouteViewModel) {
    val destinations by viewModel.savedDestinations.collectAsState()
    val routeState by viewModel.routeState.collectAsState()
    val currentLocation by viewModel.currentLocation.collectAsState()
    var selectedDestination by remember { mutableStateOf<SavedDestinationEntity?>(null) }

    LaunchedEffect(Unit) { viewModel.loadCurrentLocation() }

    if (!viewModel.hasMapsKey) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text("Map isn't set up yet", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "Add your free Google Maps API key to local.properties — see README Step 5. " +
                    "Everything else in the app (location, weather, reminders) already works without it.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        if (destinations.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No saved destinations yet. Add one from the Location & Weather screen, " +
                        "or add a habit with a destination — routes need a saved place to aim for."
                )
            }
            return
        }

        Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)) {
            destinations.forEach { dest ->
                FilterChip(
                    selected = dest.id == selectedDestination?.id,
                    onClick = { selectedDestination = dest; viewModel.fetchRouteTo(dest) },
                    label = { Text(dest.name) },
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
        }

        val camera = rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(
                currentLocation ?: LatLng(0.0, 0.0), if (currentLocation != null) 13f else 1f
            )
        }

        LaunchedEffect(currentLocation, selectedDestination) {
            val target = selectedDestination?.let { LatLng(it.latitude, it.longitude) } ?: currentLocation
            if (target != null) {
                camera.animate(CameraUpdateFactory.newLatLngZoom(target, 13f))
            }
        }

        Box(Modifier.weight(1f)) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = camera
            ) {
                currentLocation?.let { Marker(state = MarkerState(it), title = "You") }
                selectedDestination?.let {
                    Marker(state = MarkerState(LatLng(it.latitude, it.longitude)), title = it.name)
                }
                if (routeState is RouteState.Success) {
                    Polyline(points = (routeState as RouteState.Success).points)
                }
            }
        }

        when (val state = routeState) {
            is RouteState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is RouteState.Success -> {
                Surface(tonalElevation = 2.dp) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${(state.distanceMeters / 1000.0).let { "%.1f".format(it) }} km")
                        Text("${state.durationSeconds / 60} min")
                    }
                }
            }
            is RouteState.Error -> Text(state.message, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            RouteState.Idle -> Text("Pick a destination above to see the route.", modifier = Modifier.padding(16.dp))
        }
    }
}

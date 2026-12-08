package com.forgetless.ai.ui.screens.route

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.data.local.entity.SavedRouteEntity
import com.forgetless.ai.data.remote.route.RouteState
import com.forgetless.ai.ui.RouteViewModel
import com.forgetless.ai.ui.components.FuturisticCard
import com.forgetless.ai.ui.components.SectionHeader
import com.forgetless.ai.ui.components.StatusPill
import com.forgetless.ai.ui.theme.CyanAccent
import com.forgetless.ai.ui.theme.RiskHigh
import com.forgetless.ai.ui.theme.RiskLow
import com.forgetless.ai.ui.theme.RiskModerate
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteScreen(viewModel: RouteViewModel) {
    val destinations by viewModel.savedDestinations.collectAsState()
    val savedRoutes by viewModel.savedRoutes.collectAsState()
    val routeState by viewModel.routeState.collectAsState()
    val currentLocation by viewModel.currentLocation.collectAsState()
    val liveEvals by viewModel.liveEvaluations.collectAsState()
    val commuteAdvice by viewModel.commuteAdvice.collectAsState()
    val checkMessage by viewModel.commuteCheckMessage.collectAsState()
    val departureMinutes by viewModel.departureTimeMinutes.collectAsState()

    var selectedDestination by remember(destinations) { mutableStateOf(destinations.firstOrNull()) }
    if (selectedDestination !in destinations) selectedDestination = destinations.firstOrNull()

    var showAddRouteDialog by remember { mutableStateOf(false) }
    var renamingRoute by remember { mutableStateOf<SavedRouteEntity?>(null) }
    var showDeparturePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.loadCurrentLocation() }

    val stackedForSelected = remember(savedRoutes, selectedDestination) {
        val target = selectedDestination ?: return@remember emptyList()
        savedRoutes.filter { it.destinationName.equals(target.name, ignoreCase = true) }
            .sortedBy { it.rankOrder }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Smart Commute & Stacked Routes",
                subtitle = "Route 1, Route 2, Route 3 traffic comparison & rain alerts"
            )
        }

        if (destinations.isEmpty()) {
            item {
                FuturisticCard {
                    Text(
                        "No saved destinations yet. Save a place (like \"College\" or \"Office\") from Location & Weather first.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            return@LazyColumn
        }

        item {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                destinations.forEach { dest ->
                    FilterChip(
                        selected = dest.id == selectedDestination?.id,
                        onClick = {
                            selectedDestination = dest
                            if (viewModel.hasMapsKey) viewModel.fetchRouteTo(dest)
                        },
                        label = { Text(dest.name) },
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
        }

        item {
            FuturisticCard(accentColor = CyanAccent.copy(alpha = 0.5f)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Pre-departure check", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Runs 25 min before ${formatTime(departureMinutes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { showDeparturePicker = true }) { Text("Set time") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = selectedDestination != null,
                        onClick = { selectedDestination?.let { viewModel.evaluateCommuteNow(it) } }
                    ) {
                        Icon(Icons.Filled.Traffic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check Traffic & Weather")
                    }
                    OutlinedButton(onClick = { showAddRouteDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Route")
                    }
                }
                checkMessage?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        commuteAdvice?.let { advice ->
            if (advice.hasHeavyTrafficOnPrimary || advice.rainExpected) {
                item {
                    FuturisticCard(accentColor = if (advice.hasHeavyTrafficOnPrimary) RiskHigh else RiskModerate) {
                        Text(advice.notificationTitle ?: "Commute Advisory", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(advice.notificationBody ?: "", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Stacked Routes (${stackedForSelected.size}/3)",
                subtitle = "Ranked by usage & speed; promote any route to Route 1"
            )
        }

        if (stackedForSelected.isEmpty()) {
            item {
                FuturisticCard {
                    Text(
                        "Tap \"Add Route\" to add Route 1 (e.g. Main Road), Route 2 (BDA Road), and Route 3 for ${selectedDestination?.name}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(stackedForSelected.take(3), key = { it.id }) { route ->
                val eval = liveEvals.firstOrNull { it.route.id == route.id }
                FuturisticCard(
                    accentColor = if (route.rankOrder == 1) RiskLow.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill("Route ${route.rankOrder}", if (route.rankOrder == 1) RiskLow else CyanAccent)
                                Text(route.routeLabel, style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(4.dp))
                            val etaText = if (eval != null) {
                                "Live ${eval.liveDurationMins} min (usual ${eval.normalDurationMins} min)"
                            } else {
                                "Avg ${route.avgDurationMins} min • used ${route.usageCount}x"
                            }
                            Text(etaText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row {
                            IconButton(onClick = { viewModel.logTripCompleted(route, eval?.liveDurationMins ?: route.avgDurationMins) }) {
                                Icon(Icons.Filled.Check, "Log trip")
                            }
                            if (route.rankOrder > 1) {
                                IconButton(onClick = { viewModel.promoteRouteToPrimary(route) }) {
                                    Icon(Icons.Filled.ArrowUpward, "Make Route 1")
                                }
                            }
                            IconButton(onClick = { renamingRoute = route }) {
                                Icon(Icons.Filled.Edit, "Rename")
                            }
                            IconButton(onClick = { viewModel.deleteRoute(route) }) {
                                Icon(Icons.Filled.Delete, "Delete")
                            }
                        }
                    }
                }
            }
        }

        item {
            if (!viewModel.hasMapsKey) {
                FuturisticCard {
                    Text("Live Google Map Preview", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Add MAPS_API_KEY in local.properties (see README Step 5) to render interactive traffic polylines on Google Maps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val camera = rememberCameraPositionState {
                    position = CameraPosition.fromLatLngZoom(
                        currentLocation ?: LatLng(0.0, 0.0), if (currentLocation != null) 13f else 1f
                    )
                }
                LaunchedEffect(currentLocation, selectedDestination) {
                    val target = selectedDestination?.let { LatLng(it.latitude, it.longitude) } ?: currentLocation
                    if (target != null) camera.animate(CameraUpdateFactory.newLatLngZoom(target, 13f))
                }
                FuturisticCard {
                    Box(Modifier.fillMaxWidth().height(260.dp)) {
                        GoogleMap(modifier = Modifier.fillMaxSize(), cameraPositionState = camera) {
                            currentLocation?.let { Marker(state = MarkerState(it), title = "You") }
                            selectedDestination?.let {
                                Marker(state = MarkerState(LatLng(it.latitude, it.longitude)), title = it.name)
                            }
                            if (routeState is RouteState.Success) {
                                val s = routeState as RouteState.Success
                                Polyline(points = s.points)
                                s.alternativePolylines.forEach { alt -> Polyline(points = alt) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRouteDialog && selectedDestination != null) {
        var label by remember { mutableStateOf("") }
        var avgMins by remember { mutableStateOf("25") }
        AlertDialog(
            onDismissRequest = { showAddRouteDialog = false },
            title = { Text("Add route to ${selectedDestination!!.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Route name (e.g. Main Road, BDA Road)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = avgMins,
                        onValueChange = { avgMins = it.filter(Char::isDigit).take(3) },
                        label = { Text("Typical duration (minutes)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = label.isNotBlank(),
                    onClick = {
                        viewModel.addManualRoute(
                            destination = selectedDestination!!,
                            label = label,
                            avgDurationMins = avgMins.toIntOrNull() ?: 25
                        )
                        showAddRouteDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddRouteDialog = false }) { Text("Cancel") } }
        )
    }

    renamingRoute?.let { route ->
        var newName by remember { mutableStateOf(route.routeLabel) }
        AlertDialog(
            onDismissRequest = { renamingRoute = null },
            title = { Text("Rename route") },
            text = {
                OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Route label") }, singleLine = true)
            },
            confirmButton = {
                TextButton(enabled = newName.isNotBlank(), onClick = {
                    viewModel.renameRoute(route, newName)
                    renamingRoute = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renamingRoute = null }) { Text("Cancel") } }
        )
    }

    if (showDeparturePicker) {
        val state = rememberTimePickerState(
            initialHour = departureMinutes / 60,
            initialMinute = departureMinutes % 60,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showDeparturePicker = false },
            title = { Text("Usual departure time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setDepartureTime(state.hour * 60 + state.minute)
                    showDeparturePicker = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showDeparturePicker = false }) { Text("Cancel") } }
        )
    }
}

private fun formatTime(minutes: Int): String {
    val h24 = minutes / 60
    val m = minutes % 60
    val suffix = if (h24 >= 12) "PM" else "AM"
    val h = when (h24 % 12) { 0 -> 12; else -> h24 % 12 }
    return "%02d:%02d %s".format(h, m, suffix)
}

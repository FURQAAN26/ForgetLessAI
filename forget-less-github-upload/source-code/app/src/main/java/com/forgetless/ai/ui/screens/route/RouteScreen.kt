package com.forgetless.ai.ui.screens.route

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.data.local.entity.SavedRouteEntity
import com.forgetless.ai.data.remote.route.MapRouteOption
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
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*

private enum class MapInteractionMode {
    PICK_ROUTE,
    DROP_DESTINATION,
    DROP_VIA_PIN
}

private val FallbackMapCenter = LatLng(12.9716, 77.5946)

private val AltRouteColors = listOf(
    Color(0xFFFFB300),
    Color(0xFF00E676),
    Color(0xFFE040FB)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteScreen(viewModel: RouteViewModel) {
    val destinations by viewModel.savedDestinations.collectAsState()
    val savedRoutes by viewModel.savedRoutes.collectAsState()
    val routeState by viewModel.routeState.collectAsState()
    val selectedOptionIndex by viewModel.selectedOptionIndex.collectAsState()
    val currentLocation by viewModel.currentLocation.collectAsState()
    val liveEvals by viewModel.liveEvaluations.collectAsState()
    val commuteAdvice by viewModel.commuteAdvice.collectAsState()
    val checkMessage by viewModel.commuteCheckMessage.collectAsState()
    val departureMinutes by viewModel.departureTimeMinutes.collectAsState()

    var selectedDestination by remember(destinations) { mutableStateOf(destinations.firstOrNull()) }
    if (selectedDestination !in destinations) selectedDestination = destinations.firstOrNull()

    var mapMode by remember {
        mutableStateOf(
            if (destinations.isEmpty()) MapInteractionMode.DROP_DESTINATION else MapInteractionMode.PICK_ROUTE
        )
    }

    var pendingDestinationPin by remember { mutableStateOf<LatLng?>(null) }
    var pendingViaPin by remember { mutableStateOf<LatLng?>(null) }
    var showAddDestinationDialog by remember { mutableStateOf(false) }
    var showAddRouteDialog by remember { mutableStateOf(false) }
    var renamingRoute by remember { mutableStateOf<SavedRouteEntity?>(null) }
    var standardRoutePromptOption by remember { mutableStateOf<MapRouteOption?>(null) }
    var showDeparturePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadCurrentLocation()
    }

    LaunchedEffect(destinations.isEmpty()) {
        if (destinations.isNotEmpty() && mapMode == MapInteractionMode.DROP_DESTINATION && pendingDestinationPin == null) {
            mapMode = MapInteractionMode.PICK_ROUTE
        }
    }

    LaunchedEffect(selectedDestination?.id, currentLocation, viewModel.hasMapsKey) {
        val dest = selectedDestination
        if (dest != null && currentLocation != null && viewModel.hasMapsKey && routeState is RouteState.Idle) {
            viewModel.fetchRouteTo(dest)
        }
    }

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
                title = "Interactive Route Picker",
                subtitle = "Drop pins, compare Google Maps routes & lock your Standard Route"
            )
        }

        // Destination chips + quick "+ Pin Place" button
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                destinations.forEach { dest ->
                    FilterChip(
                        selected = dest.id == selectedDestination?.id,
                        onClick = {
                            selectedDestination = dest
                            mapMode = MapInteractionMode.PICK_ROUTE
                            if (viewModel.hasMapsKey) viewModel.fetchRouteTo(dest)
                        },
                        label = { Text(dest.name) }
                    )
                }
                AssistChip(
                    onClick = {
                        if (viewModel.hasMapsKey) {
                            mapMode = MapInteractionMode.DROP_DESTINATION
                        } else {
                            showAddDestinationDialog = true
                        }
                    },
                    leadingIcon = { Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (destinations.isEmpty()) "Pin First Destination" else "New Destination") }
                )
            }
        }

        // Game-like Google Maps panel
        item {
            if (!viewModel.hasMapsKey) {
                FuturisticCard(accentColor = RiskModerate.copy(alpha = 0.6f)) {
                    Text("Google Maps Key Needed for Interactive Map", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Add MAPS_API_KEY in local.properties to drop pins and compare live colored routes on Google Maps. You can still manage destinations and Route 1/2/3 manually below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { showAddDestinationDialog = true }) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Current GPS / Place")
                    }
                }
            } else {
                FuturisticCard(accentColor = CyanAccent.copy(alpha = 0.7f)) {
                    // Mode selector bar
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = mapMode == MapInteractionMode.PICK_ROUTE,
                            onClick = { mapMode = MapInteractionMode.PICK_ROUTE },
                            leadingIcon = { Icon(Icons.Filled.Route, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Pick Route") }
                        )
                        FilterChip(
                            selected = mapMode == MapInteractionMode.DROP_DESTINATION,
                            onClick = { mapMode = MapInteractionMode.DROP_DESTINATION },
                            leadingIcon = { Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Drop Destination Pin") }
                        )
                        FilterChip(
                            selected = mapMode == MapInteractionMode.DROP_VIA_PIN,
                            enabled = selectedDestination != null,
                            onClick = { mapMode = MapInteractionMode.DROP_VIA_PIN },
                            leadingIcon = { Icon(Icons.Filled.AltRoute, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Drop Via-Road Pin") }
                        )
                        AssistChip(
                            onClick = {
                                viewModel.loadCurrentLocation()
                                selectedDestination?.let { viewModel.fetchRouteTo(it) }
                            },
                            leadingIcon = { Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Refresh GPS") }
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    val modeHint = when (mapMode) {
                        MapInteractionMode.PICK_ROUTE -> if (selectedDestination == null) {
                            "Switch to \"Drop Destination Pin\" and tap the map to mark College or Work."
                        } else {
                            "Tap any colored line on the map (or card below) to pick your route to ${selectedDestination?.name}."
                        }
                        MapInteractionMode.DROP_DESTINATION -> "Tap anywhere on the map to drop your Destination pin (e.g. College)."
                        MapInteractionMode.DROP_VIA_PIN -> "Tap a road/junction on the map to force a custom route to ${selectedDestination?.name}."
                    }
                    Text(
                        modeHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanAccent
                    )
                    Spacer(Modifier.height(8.dp))

                    val startCenter = currentLocation
                        ?: selectedDestination?.let { LatLng(it.latitude, it.longitude) }
                        ?: FallbackMapCenter
                    val camera = rememberCameraPositionState {
                        position = CameraPosition.fromLatLngZoom(
                            startCenter,
                            if (currentLocation != null || selectedDestination != null) 13.5f else 11f
                        )
                    }

                    LaunchedEffect(currentLocation, selectedDestination?.id) {
                        val target = selectedDestination?.let { LatLng(it.latitude, it.longitude) } ?: currentLocation
                        if (target != null) {
                            camera.animate(CameraUpdateFactory.newLatLngZoom(target, 13.5f))
                        }
                    }

                    val hasLocPerm = remember(currentLocation) { viewModel.hasLocationPermission() }

                    Box(Modifier.fillMaxWidth().height(340.dp)) {
                        GoogleMap(
                            modifier = Modifier.fillMaxSize(),
                            cameraPositionState = camera,
                            properties = MapProperties(isMyLocationEnabled = hasLocPerm),
                            uiSettings = MapUiSettings(
                                zoomControlsEnabled = true,
                                myLocationButtonEnabled = hasLocPerm
                            ),
                            onMapClick = { tappedLatLng ->
                                when (mapMode) {
                                    MapInteractionMode.DROP_DESTINATION -> pendingDestinationPin = tappedLatLng
                                    MapInteractionMode.DROP_VIA_PIN -> {
                                        if (selectedDestination != null) pendingViaPin = tappedLatLng
                                    }
                                    MapInteractionMode.PICK_ROUTE -> {
                                        if (selectedDestination == null) pendingDestinationPin = tappedLatLng
                                    }
                                }
                            }
                        ) {
                            currentLocation?.let { loc ->
                                Marker(
                                    state = remember(loc) { MarkerState(position = loc) },
                                    title = "You (Start)",
                                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                                )
                            }

                            destinations.forEach { dest ->
                                val isSel = dest.id == selectedDestination?.id
                                val pos = LatLng(dest.latitude, dest.longitude)
                                Marker(
                                    state = remember(dest.id, pos) { MarkerState(position = pos) },
                                    title = dest.name,
                                    snippet = if (isSel) "Selected Destination" else "Tap to select",
                                    icon = BitmapDescriptorFactory.defaultMarker(
                                        if (isSel) BitmapDescriptorFactory.HUE_RED else BitmapDescriptorFactory.HUE_ORANGE
                                    ),
                                    onClick = {
                                        selectedDestination = dest
                                        viewModel.fetchRouteTo(dest)
                                        false
                                    }
                                )
                            }

                            pendingDestinationPin?.let { pin ->
                                Marker(
                                    state = remember(pin) { MarkerState(position = pin) },
                                    title = "New Destination",
                                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
                                )
                            }

                            pendingViaPin?.let { pin ->
                                Marker(
                                    state = remember(pin) { MarkerState(position = pin) },
                                    title = "Via-Road Waypoint",
                                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_VIOLET)
                                )
                            }

                            val success = routeState as? RouteState.Success
                            success?.options?.forEach { option ->
                                val isSelected = option.index == selectedOptionIndex
                                val strokeColor = if (isSelected) {
                                    CyanAccent
                                } else {
                                    AltRouteColors[option.index % AltRouteColors.size].copy(alpha = 0.72f)
                                }
                                Polyline(
                                    points = option.points,
                                    color = strokeColor,
                                    width = if (isSelected) 16f else 10f,
                                    zIndex = if (isSelected) 2f else 1f,
                                    clickable = true,
                                    onClick = { viewModel.selectOption(option.index) }
                                )
                            }
                        }

                        // Small floating legend badge
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = when (mapMode) {
                                    MapInteractionMode.PICK_ROUTE -> "MODE: PICK ROUTE"
                                    MapInteractionMode.DROP_DESTINATION -> "TAP MAP: PLACE DESTINATION"
                                    MapInteractionMode.DROP_VIA_PIN -> "TAP ROAD: ADD VIA PIN"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = CyanAccent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Route options fetched from Google Maps right under the map
                    Spacer(Modifier.height(10.dp))
                    when (val state = routeState) {
                        is RouteState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Finding Google Maps routes…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is RouteState.Error -> {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RiskHigh,
                                    modifier = Modifier.weight(1f)
                                )
                                selectedDestination?.let { dest ->
                                    TextButton(onClick = { viewModel.fetchRouteTo(dest) }) {
                                        Text("Retry")
                                    }
                                }
                            }
                        }
                        is RouteState.Success -> {
                            if (state.options.isNotEmpty() && selectedDestination != null) {
                                Text(
                                    "Choose Route on Map (${state.options.size} found)",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Spacer(Modifier.height(6.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    state.options.forEach { option ->
                                        val isSelected = option.index == selectedOptionIndex
                                        val liveMins = (option.durationSeconds / 60).coerceAtLeast(1)
                                        val normalMins = (option.staticDurationSeconds / 60).coerceAtLeast(liveMins)
                                        val delayMins = (liveMins - normalMins).coerceAtLeast(0)
                                        val km = option.distanceMeters / 1000.0
                                        val pillColor = if (isSelected) CyanAccent else AltRouteColors[option.index % AltRouteColors.size]

                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            tonalElevation = if (isSelected) 4.dp else 1.dp,
                                            border = if (isSelected) {
                                                androidx.compose.foundation.BorderStroke(1.5.dp, CyanAccent)
                                            } else null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { viewModel.selectOption(option.index) }
                                        ) {
                                            Row(
                                                Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        StatusPill(option.label, pillColor)
                                                        if (isSelected) {
                                                            Text("Selected", style = MaterialTheme.typography.labelSmall, color = CyanAccent)
                                                        }
                                                    }
                                                    Spacer(Modifier.height(4.dp))
                                                    val distancePart = if (option.distanceMeters > 0) " • %.1f km".format(km) else ""
                                                    val delayPart = if (delayMins >= 3) " • +$delayMins min traffic" else ""
                                                    Text(
                                                        "$liveMins min$distancePart$delayPart",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (delayMins >= 5) RiskHigh else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                FilledTonalButton(
                                                    onClick = { standardRoutePromptOption = option }
                                                ) {
                                                    Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Set Standard")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        RouteState.Idle -> {
                            selectedDestination?.let { dest ->
                                OutlinedButton(onClick = { viewModel.fetchRouteTo(dest) }) {
                                    Icon(Icons.Filled.Route, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Load Routes to ${dest.name}")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (destinations.isEmpty()) {
            item {
                FuturisticCard {
                    Text(
                        "No saved destinations yet. Tap \"Drop Destination Pin\" on the map above (or \"Save Current GPS / Place\") to pin College, Office, or Gym.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            return@LazyColumn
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
                        Text("Add Manual")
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
                title = "Your Stacked Routes (${stackedForSelected.size}/3)",
                subtitle = "Route 1 is your Standard Route — tap a card to preview on map"
            )
        }

        if (stackedForSelected.isEmpty()) {
            item {
                FuturisticCard {
                    Text(
                        "Pick any route on the map above and tap \"Set Standard\", or tap \"Drop Via-Road Pin\" to record your preferred road.",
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
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedDestination?.let { dest -> viewModel.previewSavedRouteOnMap(dest, route) }
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(
                                    if (route.rankOrder == 1) "Route 1 • Standard" else "Route ${route.rankOrder}",
                                    if (route.rankOrder == 1) RiskLow else CyanAccent
                                )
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
                                    Icon(Icons.Filled.ArrowUpward, "Make Standard (Route 1)")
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
    }

    // Dialog: Name destination dropped on Google Map
    pendingDestinationPin?.let { pin ->
        var name by remember { mutableStateOf("College") }
        AlertDialog(
            onDismissRequest = { pendingDestinationPin = null },
            title = { Text("Name Pinned Destination") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Lat ${"%.5f".format(pin.latitude)}, Lng ${"%.5f".format(pin.longitude)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Place name (e.g. College, Gym, Office)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        viewModel.saveDestinationFromMap(name, pin)
                        pendingDestinationPin = null
                        mapMode = MapInteractionMode.PICK_ROUTE
                    }
                ) { Text("Pin & Load Routes") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDestinationPin = null }) { Text("Cancel") }
            }
        )
    }

    // Dialog: Name custom via-road dropped on Google Map
    pendingViaPin?.let { pin ->
        val dest = selectedDestination
        if (dest != null) {
            var label by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { pendingViaPin = null },
                title = { Text("Name Road / Via Pin") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Google Maps will route to ${dest.name} via this point.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text("Road name (e.g. BDA Road, Anantapura Gate)") },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = label.isNotBlank(),
                        onClick = {
                            viewModel.addCustomRouteFromMap(dest, pin, label)
                            pendingViaPin = null
                            mapMode = MapInteractionMode.PICK_ROUTE
                        }
                    ) { Text("Map Route") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingViaPin = null }) { Text("Cancel") }
                }
            )
        }
    }

    // Dialog: Name & lock a chosen Google Maps route option as Standard Route (Route 1)
    standardRoutePromptOption?.let { option ->
        val dest = selectedDestination
        if (dest != null) {
            var customName by remember(option) { mutableStateOf(option.label) }
            AlertDialog(
                onDismissRequest = { standardRoutePromptOption = null },
                title = { Text("Set Standard Route (Route 1)") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "We'll monitor this route first before departure to ${dest.name} and compare alternatives.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = customName,
                            onValueChange = { customName = it },
                            label = { Text("Route nickname (e.g. Main Road, Highway)") },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = customName.isNotBlank(),
                        onClick = {
                            viewModel.selectOptionAsStandardRoute(dest, option, customName)
                            standardRoutePromptOption = null
                        }
                    ) { Text("Set as Standard") }
                },
                dismissButton = {
                    TextButton(onClick = { standardRoutePromptOption = null }) { Text("Cancel") }
                }
            )
        }
    }

    // Fallback manual/GPS destination dialog (especially if MAPS_API_KEY isn't set)
    if (showAddDestinationDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDestinationDialog = false },
            title = { Text("Save Current GPS as Destination") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (currentLocation != null) {
                            "Current GPS: ${"%.4f".format(currentLocation!!.latitude)}, ${"%.4f".format(currentLocation!!.longitude)}"
                        } else {
                            "Waiting for GPS fix — make sure Location permission is granted."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Destination name (e.g. College)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank() && currentLocation != null,
                    onClick = {
                        currentLocation?.let { viewModel.saveDestinationFromMap(name, it) }
                        showAddDestinationDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDestinationDialog = false }) { Text("Cancel") } }
        )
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

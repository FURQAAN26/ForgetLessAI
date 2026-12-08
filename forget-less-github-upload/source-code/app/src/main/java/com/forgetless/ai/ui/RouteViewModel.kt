package com.forgetless.ai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.data.local.entity.SavedRouteEntity
import com.forgetless.ai.data.remote.route.MapRouteOption
import com.forgetless.ai.data.remote.route.RouteState
import com.forgetless.ai.data.remote.weather.WeatherState
import com.forgetless.ai.domain.location.CommuteAdvice
import com.forgetless.ai.domain.location.CommuteDecisionEngine
import com.forgetless.ai.domain.location.CommuteRouteLearner
import com.forgetless.ai.domain.location.LocationResult
import com.forgetless.ai.domain.location.LocationTracker
import com.forgetless.ai.domain.location.RouteLiveEvaluation
import com.forgetless.ai.worker.CommuteMonitorWorker
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RouteViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ForgetLessApp
    private val routeRepository = app.services.routeRepository
    private val weatherRepository = app.services.weatherRepository
    private val savedRouteDao = app.services.savedRouteDao
    private val settingsRepository = app.services.settingsRepository
    private val locationTracker = LocationTracker(application)

    val savedDestinations: StateFlow<List<SavedDestinationEntity>> =
        app.services.destinationDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedRoutes: StateFlow<List<SavedRouteEntity>> =
        savedRouteDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val departureTimeMinutes: StateFlow<Int> =
        settingsRepository.departureTimeMinutes
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 8 * 60 + 30)

    private val _routeState = MutableStateFlow<RouteState>(RouteState.Idle)
    val routeState: StateFlow<RouteState> = _routeState

    private val _currentLocation = MutableStateFlow<LatLng?>(null)
    val currentLocation: StateFlow<LatLng?> = _currentLocation

    private val _liveEvaluations = MutableStateFlow<List<RouteLiveEvaluation>>(emptyList())
    val liveEvaluations: StateFlow<List<RouteLiveEvaluation>> = _liveEvaluations

    private val _commuteAdvice = MutableStateFlow<CommuteAdvice?>(null)
    val commuteAdvice: StateFlow<CommuteAdvice?> = _commuteAdvice

    private val _selectedOptionIndex = MutableStateFlow(0)
    val selectedOptionIndex: StateFlow<Int> = _selectedOptionIndex

    private val _commuteCheckMessage = MutableStateFlow<String?>(null)
    val commuteCheckMessage: StateFlow<String?> = _commuteCheckMessage

    val hasMapsKey: Boolean get() = app.services.mapsApiKey.isNotBlank()

    fun hasLocationPermission(): Boolean = locationTracker.hasLocationPermission()

    fun selectOption(index: Int) {
        _selectedOptionIndex.value = index
    }

    fun clearMessage() {
        _commuteCheckMessage.value = null
    }

    fun loadCurrentLocation() = viewModelScope.launch {
        val result = locationTracker.getCurrentLocation()
        if (result is LocationResult.Success) {
            _currentLocation.value = LatLng(result.latitude, result.longitude)
        }
    }

    private suspend fun resolveOrigin(): LatLng? {
        _currentLocation.value?.let { return it }
        val result = locationTracker.getCurrentLocation()
        if (result is LocationResult.Success) {
            val latLng = LatLng(result.latitude, result.longitude)
            _currentLocation.value = latLng
            return latLng
        }
        return null
    }

    fun fetchRouteTo(destination: SavedDestinationEntity) = viewModelScope.launch {
        _selectedOptionIndex.value = 0
        val origin = resolveOrigin()
        if (origin == null) {
            _routeState.value = RouteState.Error("Current location not available yet — allow location permission and tap Refresh GPS.")
            return@launch
        }
        _routeState.value = RouteState.Loading
        _routeState.value = routeRepository.getRoute(origin, LatLng(destination.latitude, destination.longitude))
    }

    fun previewSavedRouteOnMap(destination: SavedDestinationEntity, route: SavedRouteEntity) = viewModelScope.launch {
        _selectedOptionIndex.value = 0
        if (route.encodedPolyline.isNotBlank()) {
            val pts = routeRepository.decodePolylineSafe(route.encodedPolyline)
            if (pts.isNotEmpty()) {
                val secs = route.avgDurationMins * 60
                val option = MapRouteOption(
                    index = 0,
                    label = route.routeLabel,
                    points = pts,
                    encodedPolyline = route.encodedPolyline,
                    distanceMeters = 0,
                    durationSeconds = secs,
                    staticDurationSeconds = secs
                )
                _routeState.value = RouteState.Success(
                    points = pts,
                    distanceMeters = 0,
                    durationSeconds = secs,
                    staticDurationSeconds = secs,
                    alternativePolylines = emptyList(),
                    options = listOf(option)
                )
                return@launch
            }
        }
        if (hasMapsKey) {
            val origin = resolveOrigin() ?: return@launch
            val wp = if (route.waypointLat != null && route.waypointLng != null) {
                LatLng(route.waypointLat, route.waypointLng)
            } else null
            _routeState.value = RouteState.Loading
            _routeState.value = routeRepository.getRoute(origin, LatLng(destination.latitude, destination.longitude), waypoint = wp)
        }
    }

    fun saveDestinationFromMap(name: String, latLng: LatLng) = viewModelScope.launch {
        val cleanName = name.trim().ifBlank { "Destination" }
        val entity = SavedDestinationEntity(
            name = cleanName,
            latitude = latLng.latitude,
            longitude = latLng.longitude
        )
        val insertedId = app.services.destinationDao.upsert(entity)
        val saved = entity.copy(id = insertedId)
        _commuteCheckMessage.value = "Pinned \"$cleanName\" on map."
        if (hasMapsKey) {
            fetchRouteTo(saved)
        }
    }

    fun addCustomRouteFromMap(
        destination: SavedDestinationEntity,
        waypoint: LatLng,
        label: String
    ) = viewModelScope.launch {
        val cleanLabel = label.trim().ifBlank { "Custom Road" }
        val origin = resolveOrigin()
        val fetched = if (hasMapsKey && origin != null) {
            _routeState.value = RouteState.Loading
            routeRepository.getRoute(
                origin = origin,
                destination = LatLng(destination.latitude, destination.longitude),
                waypoint = waypoint
            )
        } else null

        val option = (fetched as? RouteState.Success)?.options?.firstOrNull()
        val durationMins = ((option?.durationSeconds ?: 1500) / 60).coerceAtLeast(1)

        CommuteRouteLearner.recordTripAndRank(
            dao = savedRouteDao,
            destinationName = destination.name,
            routeLabel = cleanLabel,
            destLat = destination.latitude,
            destLng = destination.longitude,
            durationMins = durationMins,
            waypointLat = waypoint.latitude,
            waypointLng = waypoint.longitude,
            encodedPolyline = option?.encodedPolyline ?: ""
        )

        if (fetched is RouteState.Success) {
            val renamed = fetched.options.mapIndexed { idx, opt ->
                if (idx == 0) opt.copy(label = cleanLabel) else opt
            }
            _selectedOptionIndex.value = 0
            _routeState.value = fetched.copy(options = renamed)
            _commuteCheckMessage.value = "Mapped \"$cleanLabel\" ($durationMins min via pinned road). Tap 'Set as Standard' to make it Route 1."
        } else {
            _commuteCheckMessage.value = "Saved via-pin route \"$cleanLabel\" for ${destination.name}."
        }
    }

    fun selectOptionAsStandardRoute(
        destination: SavedDestinationEntity,
        option: MapRouteOption,
        customLabel: String? = null
    ) = viewModelScope.launch {
        val cleanLabel = customLabel?.trim()?.takeIf { it.isNotBlank() } ?: option.label
        val durationMins = (option.durationSeconds / 60).coerceAtLeast(1)
        val existingForDest = savedRouteDao.getAllOnce()
            .filter { it.destinationName.equals(destination.name, ignoreCase = true) }

        val match = existingForDest.firstOrNull {
            (option.encodedPolyline.isNotBlank() && it.encodedPolyline == option.encodedPolyline) ||
                it.routeLabel.equals(cleanLabel, ignoreCase = true)
        }

        val now = System.currentTimeMillis()
        val primaryId = if (match != null) {
            savedRouteDao.upsert(
                match.copy(
                    routeLabel = cleanLabel,
                    encodedPolyline = option.encodedPolyline.ifBlank { match.encodedPolyline },
                    avgDurationMins = durationMins,
                    destLat = destination.latitude,
                    destLng = destination.longitude,
                    rankOrder = 1,
                    lastUsedEpochMillis = now
                )
            )
            match.id
        } else {
            savedRouteDao.upsert(
                SavedRouteEntity(
                    destinationName = destination.name,
                    routeLabel = cleanLabel,
                    encodedPolyline = option.encodedPolyline,
                    destLat = destination.latitude,
                    destLng = destination.longitude,
                    usageCount = 1,
                    avgDurationMins = durationMins,
                    rankOrder = 1,
                    lastUsedEpochMillis = now
                )
            )
        }

        var nextRank = 2
        existingForDest
            .filter { it.id != primaryId }
            .sortedBy { it.rankOrder }
            .forEach { other ->
                savedRouteDao.upsert(other.copy(rankOrder = nextRank++))
            }

        _commuteCheckMessage.value = "\"$cleanLabel\" is now your Standard Route (Route 1) to ${destination.name}."
    }

    fun addManualRoute(
        destination: SavedDestinationEntity,
        label: String,
        avgDurationMins: Int,
        waypointLat: Double? = null,
        waypointLng: Double? = null
    ) = viewModelScope.launch {
        CommuteRouteLearner.recordTripAndRank(
            dao = savedRouteDao,
            destinationName = destination.name,
            routeLabel = label.trim(),
            destLat = destination.latitude,
            destLng = destination.longitude,
            durationMins = avgDurationMins.coerceAtLeast(1),
            waypointLat = waypointLat,
            waypointLng = waypointLng
        )
    }

    fun renameRoute(route: SavedRouteEntity, newLabel: String) = viewModelScope.launch {
        if (newLabel.isNotBlank()) {
            savedRouteDao.upsert(route.copy(routeLabel = newLabel.trim()))
        }
    }

    fun promoteRouteToPrimary(route: SavedRouteEntity) = viewModelScope.launch {
        val sameDest = savedRoutes.value.filter { it.destinationName == route.destinationName }
        savedRouteDao.upsert(route.copy(rankOrder = 1))
        var nextRank = 2
        sameDest.filter { it.id != route.id }.sortedBy { it.rankOrder }.forEach { other ->
            savedRouteDao.upsert(other.copy(rankOrder = nextRank++))
        }
    }

    fun deleteRoute(route: SavedRouteEntity) = viewModelScope.launch {
        savedRouteDao.delete(route)
        CommuteRouteLearner.rebalanceRanks(savedRouteDao, route.destinationName)
    }

    fun logTripCompleted(route: SavedRouteEntity, actualMinutes: Int = route.avgDurationMins) = viewModelScope.launch {
        CommuteRouteLearner.recordTripAndRank(
            dao = savedRouteDao,
            destinationName = route.destinationName,
            routeLabel = route.routeLabel,
            destLat = route.destLat,
            destLng = route.destLng,
            durationMins = actualMinutes,
            waypointLat = route.waypointLat,
            waypointLng = route.waypointLng,
            encodedPolyline = route.encodedPolyline
        )
        _commuteCheckMessage.value = "Logged trip on ${route.routeLabel} and updated route rankings."
    }

    fun setDepartureTime(minutes: Int) = viewModelScope.launch {
        settingsRepository.setDepartureTimeMinutes(minutes)
        CommuteMonitorWorker.scheduleNextDailyCheck(app, minutes)
    }

    fun evaluateCommuteNow(destination: SavedDestinationEntity) = viewModelScope.launch {
        val origin = resolveOrigin()
        if (origin == null) {
            _commuteCheckMessage.value = "Current location unavailable — enable GPS first."
            return@launch
        }
        val destRoutes = savedRoutes.value
            .filter { it.destinationName.equals(destination.name, ignoreCase = true) }
            .sortedBy { it.rankOrder }
            .take(3)
        if (destRoutes.isEmpty()) {
            _commuteCheckMessage.value = "Add at least one stacked route below to compare traffic."
            return@launch
        }

        _commuteCheckMessage.value = "Checking live traffic & weather…"
        val originW = weatherRepository.fetchWeather(origin.latitude, origin.longitude)
        val destW = weatherRepository.fetchWeather(destination.latitude, destination.longitude)
        val originRain = (originW as? WeatherState.Success)?.snapshot?.precipitationProbability ?: 0
        val destRain = (destW as? WeatherState.Success)?.snapshot?.precipitationProbability ?: 0

        val evals = if (hasMapsKey) {
            routeRepository.evaluateStackedRoutes(origin, LatLng(destination.latitude, destination.longitude), destRoutes)
        } else {
            destRoutes.map { RouteLiveEvaluation(it, it.avgDurationMins, it.avgDurationMins) }
        }
        _liveEvaluations.value = evals
        val advice = CommuteDecisionEngine.evaluate(evals, originRain, destRain)
        _commuteAdvice.value = advice
        _commuteCheckMessage.value = advice?.notificationBody
            ?: if (!hasMapsKey) "Add MAPS_API_KEY in local.properties for live traffic ETAs (Rain check: ${maxOf(originRain, destRain)}%)."
            else "All routes look clear (Rain chance: ${maxOf(originRain, destRain)}%)."

        CommuteMonitorWorker.runNow(app)
    }

    fun saveDestination(name: String, latLng: LatLng) = viewModelScope.launch {
        app.services.destinationDao.upsert(
            SavedDestinationEntity(name = name, latitude = latLng.latitude, longitude = latLng.longitude)
        )
    }
}

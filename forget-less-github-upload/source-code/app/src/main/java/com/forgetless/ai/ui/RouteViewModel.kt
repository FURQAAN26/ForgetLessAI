package com.forgetless.ai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.data.local.entity.SavedRouteEntity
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

    private val _commuteCheckMessage = MutableStateFlow<String?>(null)
    val commuteCheckMessage: StateFlow<String?> = _commuteCheckMessage

    val hasMapsKey: Boolean get() = app.services.mapsApiKey.isNotBlank()

    fun loadCurrentLocation() = viewModelScope.launch {
        val result = locationTracker.getCurrentLocation()
        if (result is LocationResult.Success) {
            _currentLocation.value = LatLng(result.latitude, result.longitude)
        }
    }

    fun fetchRouteTo(destination: SavedDestinationEntity) = viewModelScope.launch {
        val origin = _currentLocation.value
        if (origin == null) {
            _routeState.value = RouteState.Error("Current location not available yet.")
            return@launch
        }
        _routeState.value = RouteState.Loading
        _routeState.value = routeRepository.getRoute(origin, LatLng(destination.latitude, destination.longitude))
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
        val origin = _currentLocation.value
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

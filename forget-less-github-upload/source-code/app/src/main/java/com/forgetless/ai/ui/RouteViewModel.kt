package com.forgetless.ai.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forgetless.ai.ForgetLessApp
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.data.remote.route.RouteState
import com.forgetless.ai.domain.location.LocationResult
import com.forgetless.ai.domain.location.LocationTracker
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RouteViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ForgetLessApp
    private val routeRepository = app.services.routeRepository
    private val locationTracker = LocationTracker(application)

    val savedDestinations: StateFlow<List<SavedDestinationEntity>> =
        app.services.destinationDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _routeState = MutableStateFlow<RouteState>(RouteState.Idle)
    val routeState: StateFlow<RouteState> = _routeState

    private val _currentLocation = MutableStateFlow<LatLng?>(null)
    val currentLocation: StateFlow<LatLng?> = _currentLocation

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

    fun saveDestination(name: String, latLng: LatLng) = viewModelScope.launch {
        app.services.destinationDao.upsert(
            SavedDestinationEntity(name = name, latitude = latLng.latitude, longitude = latLng.longitude)
        )
    }
}

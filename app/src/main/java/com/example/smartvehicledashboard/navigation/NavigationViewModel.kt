package com.example.smartvehicledashboard.navigation

import android.app.Application
import android.location.Location
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartvehicledashboard.AppConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class NavPhase {
    /** From and To not both chosen yet. */
    Idle,
    /** Both chosen, the route is being worked out. */
    Planning,
    /** The route is on the map, waiting for Start. */
    RouteReady,
    Navigating,
    Arrived,
}

/** Everything the Navigate screen shows. */
data class NavUiState(
    val hasLocationPermission: Boolean = false,
    val myLocation: LatLng? = null,
    val accuracyMeters: Float = 0f,
    /** Direction of travel in degrees, or null when standing still. */
    val bearing: Float? = null,

    // The trip: From starts as "My location", To is empty
    val from: Endpoint = Endpoint.MyLocation,
    val to: Endpoint? = null,

    /** The box being typed in, or null when neither is. */
    val editing: TripField? = null,
    /** What is typed in the box being edited. */
    val query: String = "",
    val searching: Boolean = false,
    val results: List<Place> = emptyList(),
    val searchMessage: String? = null,

    /** Waiting for a tap on the map to set this end of the trip. */
    val picking: TripField? = null,

    val route: Route? = null,
    val phase: NavPhase = NavPhase.Idle,
    val status: NavigationStatus? = null,
    val rerouting: Boolean = false,
    val routeMessage: String? = null,

    val voiceOn: Boolean = true,
    /** Turns are being sent to the car's Display Unit. */
    val sendingToDisplay: Boolean = false,
    /** The map follows the driver (turned off when they pan the map by hand). */
    val following: Boolean = true,
) {
    /** Where an end of the trip is now: a place, or the GPS position. */
    fun locationOf(endpoint: Endpoint?): LatLng? = when (endpoint) {
        Endpoint.MyLocation -> myLocation
        is Endpoint.At -> endpoint.place.location
        null -> null
    }

    fun labelOf(endpoint: Endpoint?): String = when (endpoint) {
        Endpoint.MyLocation -> "My location"
        is Endpoint.At -> endpoint.place.name
        null -> ""
    }

    val fromPoint: LatLng? get() = locationOf(from)
    val toPoint: LatLng? get() = locationOf(to)
    val toName: String get() = labelOf(to).ifEmpty { "your destination" }

    /** Metres between the phone and a From place, or null when From is "My location". */
    val distanceToStart: Double?
        get() {
            val start = (from as? Endpoint.At)?.place?.location ?: return null
            return myLocation?.distanceTo(start)
        }

    /** Turn-by-turn follows the phone's GPS, so it needs the phone at the start of the route. */
    val canStart: Boolean
        get() = route != null && myLocation != null && to != Endpoint.MyLocation &&
            (distanceToStart ?: 0.0) <= AppConfig.START_NEAR_METERS
}

/**
 * Runs navigation for as long as the app is open, whichever tab is showing:
 * GPS, From/To search, the route, turn-by-turn progress and the voice.
 */
class NavigationViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(NavUiState())
    val state: StateFlow<NavUiState> = _state.asStateFlow()

    private val tracker = LocationTracker(application)
    private val voice = VoiceGuide(application)
    private val routes = RouteRepository()
    private val places = PlaceSearchRepository()
    private val manager = NavigationManager()
    private val announcer = AnnouncementPlanner()
    private val display = DisplayLink()

    private var searchJob: Job? = null
    private var routeJob: Job? = null
    private var nameJob: Job? = null
    private var lastRerouteMs = 0L
    private var inForeground = true
    private var screenShown = false
    private var displayJob: Job? = null

    // ---- Location ----------------------------------------------------------

    /** The screen asked for the location permission; [granted] is the answer. */
    fun onLocationPermission(granted: Boolean) {
        _state.update { it.copy(hasLocationPermission = granted) }
        updateTracking()
    }

    /** The app went to the background or came back. GPS stays on in the background only while navigating. */
    fun setForeground(foreground: Boolean) {
        inForeground = foreground
        updateTracking()
        updateDisplayLink()
    }

    /** The Navigate screen opened or closed (switched to GATT). */
    fun setScreenShown(shown: Boolean) {
        screenShown = shown
        updateDisplayLink()
    }

    // ---- The car's Display Unit --------------------------------------------

    /**
     * Turn-by-turn goes to the display only while navigating with the
     * Navigate screen open and the app in front. Otherwise the display is
     * told to hide it.
     */
    private fun updateDisplayLink() {
        val phase = _state.value.phase
        val wanted = screenShown && inForeground && (phase == NavPhase.Navigating || phase == NavPhase.Arrived)
        if (wanted == (displayJob?.isActive == true)) return

        displayJob?.cancel()
        if (wanted) {
            _state.update { it.copy(sendingToDisplay = true) }
            displayJob = viewModelScope.launch {
                while (true) {
                    _state.value.status?.let { display.send(DisplayPacket.of(it)) }
                    delay(AppConfig.DISPLAY_SEND_MS)
                }
            }
        } else {
            _state.update { it.copy(sendingToDisplay = false) }
            // A few times, in case one is lost
            displayJob = viewModelScope.launch {
                repeat(3) {
                    display.send(DisplayPacket.off())
                    delay(300)
                }
            }
        }
    }

    private fun updateTracking() {
        val s = _state.value
        val wanted = s.hasLocationPermission && (inForeground || s.phase == NavPhase.Navigating)
        if (wanted && !tracker.isRunning) {
            if (!tracker.start(::onLocation)) _state.update { it.copy(hasLocationPermission = false) }
        } else if (!wanted && tracker.isRunning) {
            tracker.stop()
        }
    }

    private fun onLocation(location: Location) {
        val here = LatLng(location.latitude, location.longitude)
        val bearing = if (location.hasBearing() && location.hasSpeed() && location.speed > 1.5f) location.bearing else null
        _state.update { it.copy(myLocation = here, accuracyMeters = location.accuracy, bearing = bearing) }

        if (_state.value.phase != NavPhase.Navigating) return
        val status = manager.update(here, location.accuracy) ?: return
        _state.update { it.copy(status = status) }

        when {
            status.arrived -> arrive()
            status.offRoute -> reroute(here)
            else -> announcer.next(status)?.let(voice::speak)
        }
    }

    // ---- From / To boxes ---------------------------------------------------

    /** A box was tapped: its text becomes editable and results go to it. */
    fun startEditing(field: TripField) {
        if (_state.value.editing == field) return
        searchJob?.cancel()
        val s = _state.value
        val current = if (field == TripField.From) s.from else s.to
        _state.update {
            it.copy(
                editing = field,
                query = (current as? Endpoint.At)?.place?.name.orEmpty(),
                results = emptyList(), searching = false, searchMessage = null, picking = null,
            )
        }
    }

    /** Close the suggestions without changing anything. */
    fun stopEditing() {
        searchJob?.cancel()
        _state.update { it.copy(editing = null, query = "", results = emptyList(), searching = false, searchMessage = null) }
    }

    /** Text typed in the box being edited: searches once typing pauses. */
    fun onQueryChange(text: String) {
        _state.update { it.copy(query = text, searchMessage = null) }
        searchJob?.cancel()
        if (text.trim().length < 3) {
            _state.update { it.copy(results = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_PAUSE_MS)
            runSearch(text)
        }
    }

    /** The search key on the keyboard. */
    fun searchNow() {
        val text = _state.value.query
        if (text.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(text) }
    }

    private suspend fun runSearch(text: String) {
        _state.update { it.copy(searching = true, searchMessage = null) }
        try {
            val found = places.search(text, _state.value.myLocation)
            _state.update {
                it.copy(results = found, searchMessage = if (found.isEmpty()) "No places found for \"${text.trim()}\"" else null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(results = emptyList(), searchMessage = e.message ?: "Search failed") }
        } finally {
            _state.update { it.copy(searching = false) }
        }
    }

    /** A search result was tapped for the box being edited. */
    fun choosePlace(place: Place) {
        setEndpoint(_state.value.editing ?: TripField.To, Endpoint.At(place))
    }

    /** "Your location" was tapped for the box being edited. */
    fun chooseMyLocation() {
        setEndpoint(_state.value.editing ?: TripField.From, Endpoint.MyLocation)
    }

    /** "Choose on map": the next tap on the map sets the box being edited. */
    fun startPicking() {
        val field = _state.value.editing ?: TripField.To
        searchJob?.cancel()
        _state.update {
            it.copy(picking = field, editing = null, query = "", results = emptyList(), searching = false, following = false)
        }
    }

    fun cancelPicking() {
        _state.update { it.copy(picking = null) }
    }

    /** A tap on the map: used only while choosing a point. */
    fun onMapTap(point: LatLng) {
        val field = _state.value.picking ?: return
        val pin = Place(
            name = "Dropped pin",
            detail = String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude),
            location = point,
        )
        _state.update { it.copy(picking = null) }
        setEndpoint(field, Endpoint.At(pin))

        // Look up a name for the point; keep it only if that end is still this pin
        nameJob?.cancel()
        nameJob = viewModelScope.launch {
            val named = places.nameOf(point)
            val s = _state.value
            val current = if (field == TripField.From) s.from else s.to
            if (current == Endpoint.At(pin)) {
                _state.update {
                    if (field == TripField.From) it.copy(from = Endpoint.At(named)) else it.copy(to = Endpoint.At(named))
                }
            }
        }
    }

    /** Swap From and To. */
    fun swap() {
        val s = _state.value
        val to = s.to ?: return
        _state.update { it.copy(from = to, to = s.from, editing = null, query = "", results = emptyList(), route = null, status = null) }
        calculateRoute()
    }

    /** The ✕ in a box: From goes back to "My location", To is emptied. */
    fun clearField(field: TripField) {
        if (field == TripField.From) {
            setEndpoint(TripField.From, Endpoint.MyLocation)
        } else {
            routeJob?.cancel()
            manager.clear()
            _state.update {
                it.copy(
                    to = null, route = null, status = null, phase = NavPhase.Idle, routeMessage = null,
                    editing = null, query = "", results = emptyList(), following = true,
                )
            }
        }
    }

    private fun setEndpoint(field: TripField, endpoint: Endpoint) {
        searchJob?.cancel()
        _state.update {
            val updated = if (field == TripField.From) it.copy(from = endpoint) else it.copy(to = endpoint)
            updated.copy(
                editing = null, query = "", results = emptyList(), searching = false, searchMessage = null,
                route = null, status = null, routeMessage = null, following = false,
            )
        }
        calculateRoute()
    }

    // ---- Route -------------------------------------------------------------

    /** Works out (or retries) the route from From to To. */
    fun calculateRoute() {
        routeJob?.cancel()
        val s = _state.value
        if (s.to == null) {
            manager.clear()
            _state.update { it.copy(phase = NavPhase.Idle, route = null, status = null) }
            return
        }
        val start = s.fromPoint
        val end = s.toPoint
        if (start == null || end == null) {
            // "My location" without a GPS fix yet: try again once a position arrives
            _state.update { it.copy(phase = NavPhase.Planning, routeMessage = "Waiting for your GPS position…") }
            routeJob = viewModelScope.launch {
                while (_state.value.myLocation == null) delay(500)
                _state.update { it.copy(routeMessage = null) }
                calculateRoute()
            }
            return
        }
        if (start.distanceTo(end) < 20) {
            _state.update { it.copy(phase = NavPhase.Idle, route = null, routeMessage = "From and To are the same place") }
            return
        }

        _state.update { it.copy(phase = NavPhase.Planning, routeMessage = null) }
        routeJob = viewModelScope.launch {
            try {
                val route = routes.route(start, end)
                manager.setRoute(route)
                announcer.reset()
                _state.update { it.copy(route = route, phase = NavPhase.RouteReady, status = manager.update(start, 0f)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(phase = NavPhase.Idle, routeMessage = e.message ?: "Couldn't find a route") }
            }
        }
    }

    fun startNavigation() {
        val s = _state.value
        val here = s.myLocation
        if (!s.canStart || here == null) return
        announcer.reset()
        val status = manager.update(here, s.accuracyMeters)
        _state.update { it.copy(phase = NavPhase.Navigating, following = true, status = status, editing = null, picking = null) }
        updateTracking()
        updateDisplayLink()
        voice.speak("Starting navigation to ${s.toName}. " + (status?.instruction ?: ""))
    }

    /** End navigation but keep the route on the map. */
    fun stopNavigation() {
        voice.stop()
        _state.update { it.copy(phase = if (it.route != null) NavPhase.RouteReady else NavPhase.Idle, rerouting = false) }
        updateTracking()
        updateDisplayLink()
    }

    /** Start again: From back to "My location", To emptied. */
    fun clearRoute() {
        routeJob?.cancel()
        nameJob?.cancel()
        voice.stop()
        manager.clear()
        announcer.reset()
        _state.update {
            it.copy(
                from = Endpoint.MyLocation, to = null, route = null, status = null, phase = NavPhase.Idle,
                rerouting = false, routeMessage = null, editing = null, query = "", results = emptyList(),
                picking = null, following = true,
            )
        }
        updateTracking()
        updateDisplayLink()
    }

    private fun arrive() {
        if (_state.value.phase == NavPhase.Arrived) return
        voice.speak("You have arrived at ${_state.value.toName}")
        _state.update { it.copy(phase = NavPhase.Arrived, rerouting = false) }
        updateTracking()
        updateDisplayLink()
    }

    /** Off the route while navigating: a new route from where the driver is now. */
    private fun reroute(from: LatLng) {
        val end = _state.value.toPoint ?: return
        val now = SystemClock.elapsedRealtime()
        if (_state.value.rerouting || now - lastRerouteMs < AppConfig.REROUTE_MIN_INTERVAL_MS) return
        lastRerouteMs = now

        _state.update { it.copy(rerouting = true) }
        voice.speak("Recalculating route")
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            try {
                val route = routes.route(from, end)
                manager.setRoute(route)
                announcer.reset()
                _state.update { it.copy(route = route, routeMessage = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep the old route; another try after the interval
                _state.update { it.copy(routeMessage = "Couldn't recalculate: ${e.message ?: "no connection"}") }
            } finally {
                _state.update { it.copy(rerouting = false) }
            }
        }
    }

    // ---- Map and voice -----------------------------------------------------

    fun setFollowing(follow: Boolean) {
        if (_state.value.following != follow) _state.update { it.copy(following = follow) }
    }

    fun toggleVoice() {
        val on = !_state.value.voiceOn
        voice.enabled = on
        if (!on) voice.stop()
        _state.update { it.copy(voiceOn = on) }
    }

    fun dismissRouteMessage() {
        _state.update { it.copy(routeMessage = null) }
    }

    override fun onCleared() {
        tracker.stop()
        voice.release()
        display.close()
    }

    private companion object {
        const val SEARCH_PAUSE_MS = 600L
    }
}

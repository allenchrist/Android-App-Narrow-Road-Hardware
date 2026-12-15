package com.example.smartvehicledashboard.navigation

import kotlin.math.cos
import kotlin.math.sqrt

// Plain Kotlin, no Android or map classes, so the route logic is tested on
// the computer (app/src/test/.../navigation).

/** A position on the map. */
data class LatLng(val latitude: Double, val longitude: Double) {

    /** Approximate distance to [other] in metres: accurate for the short hops along a route. */
    fun distanceTo(other: LatLng): Double {
        val dLat = Math.toRadians(other.latitude - latitude)
        val dLon = Math.toRadians(other.longitude - longitude) *
            cos(Math.toRadians((latitude + other.latitude) / 2.0))
        return EARTH_RADIUS_M * sqrt(dLat * dLat + dLon * dLon)
    }

    private companion object {
        const val EARTH_RADIUS_M = 6_371_000.0
    }
}

/** The shape of a manoeuvre, for its arrow on screen. */
enum class ManeuverKind {
    Depart, Straight, SlightLeft, Left, SharpLeft, SlightRight, Right, SharpRight, UTurn, Roundabout, Arrive
}

/** A place found by search. */
data class Place(
    val name: String,
    /** The rest of the address, such as "Gandhipuram, Coimbatore, Tamil Nadu". */
    val detail: String,
    val location: LatLng,
)

/** One end of the trip: the phone's GPS position, or a chosen place. */
sealed interface Endpoint {
    data object MyLocation : Endpoint
    data class At(val place: Place) : Endpoint
}

/** The two boxes at the top of the Navigate screen. */
enum class TripField { From, To }

/** One instruction along a route, at the point where the driver acts on it. */
data class RouteInstruction(
    val text: String,
    val kind: ManeuverKind,
    val type: String,
    val location: LatLng,
)

/** A driving route from the routing server. */
data class Route(
    val points: List<LatLng>,
    val instructions: List<RouteInstruction>,
    val distanceMeters: Double,
    val durationSeconds: Double,
)

/** Where the driver is along the route, worked out from one GPS reading. */
data class NavigationStatus(
    val instruction: String,
    val kind: ManeuverKind,
    /** Along the road to the next manoeuvre. */
    val distanceToTurn: Double,
    val arrived: Boolean,
    /** Which instruction is next (instructions.size once only the destination is left). */
    val stepIndex: Int,
    val remainingMeters: Double,
    val remainingSeconds: Double,
    /** Several readings in a row away from the route: time to re-route. */
    val offRoute: Boolean,
)

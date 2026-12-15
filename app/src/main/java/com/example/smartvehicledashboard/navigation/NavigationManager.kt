package com.example.smartvehicledashboard.navigation

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Follows the driver along a route, one GPS reading at a time:
 *  - snaps the position onto the route line (projection onto each segment,
 *    not just the nearest corner), searching near the last position first
 *  - the distance along the road to the next manoeuvre, and what's left
 *  - off-route: several readings in a row too far from the line
 *  - arrival
 *
 * Plain Kotlin: tested on the computer in NavigationManagerTest.
 */
class NavigationManager {

    private data class Snap(val segment: Int, val t: Double, val distance: Double)

    private var route: Route? = null
    private var cumulative = DoubleArray(0)   // distance from the start to each point of the line
    private var stepDistances = DoubleArray(0) // distance from the start to each instruction
    private var lastSegment = 0
    private var offRouteCount = 0

    fun setRoute(newRoute: Route) {
        route = newRoute
        val pts = newRoute.points

        cumulative = DoubleArray(pts.size)
        for (i in 1 until pts.size) cumulative[i] = cumulative[i - 1] + pts[i - 1].distanceTo(pts[i])

        // Place every instruction on the line, moving forward only, so a road
        // that passes the same spot twice keeps its order
        stepDistances = DoubleArray(newRoute.instructions.size)
        var from = 0
        newRoute.instructions.forEachIndexed { index, instruction ->
            var bestIndex = from
            var bestDistance = Double.MAX_VALUE
            for (i in from until pts.size) {
                val d = instruction.location.distanceTo(pts[i])
                if (d < bestDistance) {
                    bestDistance = d
                    bestIndex = i
                }
                if (d < 1.0) break
            }
            stepDistances[index] = cumulative[bestIndex]
            from = bestIndex
        }

        lastSegment = 0
        offRouteCount = 0
    }

    fun clear() {
        route = null
        cumulative = DoubleArray(0)
        stepDistances = DoubleArray(0)
        lastSegment = 0
        offRouteCount = 0
    }

    /** Progress for a GPS reading at [position], [accuracyMeters] as the GPS reports it. */
    fun update(position: LatLng, accuracyMeters: Float): NavigationStatus? {
        val current = route ?: return null
        val pts = current.points
        if (pts.size < 2) return null

        // Search near the last position first (fast), then the whole route
        val threshold = max(MIN_OFF_ROUTE_M, accuracyMeters * 1.5)
        var best = snap(pts, position, max(0, lastSegment - 3), min(pts.size - 2, lastSegment + 400))
        if (best.distance > threshold) {
            val full = snap(pts, position, 0, pts.size - 2)
            if (full.distance < best.distance) best = full
        }

        if (best.distance > threshold) {
            offRouteCount++
        } else {
            offRouteCount = 0
            lastSegment = best.segment
        }
        val offRoute = offRouteCount >= OFF_ROUTE_READINGS

        val segmentLength = cumulative[best.segment + 1] - cumulative[best.segment]
        val progress = cumulative[best.segment] + best.t * segmentLength
        val total = cumulative.last()
        val remaining = max(0.0, total - progress)
        val remainingSeconds = if (total > 0) current.durationSeconds * remaining / total else 0.0

        if (remaining < ARRIVED_M || position.distanceTo(pts.last()) < ARRIVED_M) {
            return NavigationStatus(
                instruction = "You have arrived",
                kind = ManeuverKind.Arrive,
                distanceToTurn = 0.0,
                arrived = true,
                stepIndex = current.instructions.size,
                remainingMeters = 0.0,
                remainingSeconds = 0.0,
                offRoute = false,
            )
        }

        // The next manoeuvre ahead
        val next = current.instructions.indices.firstOrNull { i ->
            current.instructions[i].type != "depart" && stepDistances[i] > progress + 10
        }

        if (next == null) {
            return NavigationStatus(
                instruction = "Continue to your destination",
                kind = ManeuverKind.Straight,
                distanceToTurn = remaining,
                arrived = false,
                stepIndex = current.instructions.size,
                remainingMeters = remaining,
                remainingSeconds = remainingSeconds,
                offRoute = offRoute,
            )
        }

        val instruction = current.instructions[next]
        return NavigationStatus(
            instruction = instruction.text,
            kind = instruction.kind,
            distanceToTurn = max(0.0, stepDistances[next] - progress),
            arrived = false,
            stepIndex = next,
            remainingMeters = remaining,
            remainingSeconds = remainingSeconds,
            offRoute = offRoute,
        )
    }

    /** Projects [p] onto each segment in [from]..[to] and returns the closest. */
    private fun snap(pts: List<LatLng>, p: LatLng, from: Int, to: Int): Snap {
        val metresPerDegLon = 111_320.0 * cos(Math.toRadians(p.latitude))
        val metresPerDegLat = 110_540.0

        var best = Snap(from, 0.0, Double.MAX_VALUE)
        for (i in from..to) {
            val a = pts[i]
            val b = pts[i + 1]
            val ax = (a.longitude - p.longitude) * metresPerDegLon
            val ay = (a.latitude - p.latitude) * metresPerDegLat
            val bx = (b.longitude - p.longitude) * metresPerDegLon
            val by = (b.latitude - p.latitude) * metresPerDegLat
            val dx = bx - ax
            val dy = by - ay
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0 else ((-ax * dx - ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
            val px = ax + t * dx
            val py = ay + t * dy
            val distance = sqrt(px * px + py * py)
            if (distance < best.distance) best = Snap(i, t, distance)
        }
        return best
    }

    private companion object {
        const val MIN_OFF_ROUTE_M = 40.0
        const val OFF_ROUTE_READINGS = 3
        const val ARRIVED_M = 30.0
    }
}

/**
 * Decides what to say, so each instruction is announced once at each
 * distance: about 800 m, 300 m, 120 m before, and as the driver reaches it.
 * With 1-second GPS readings, the last call comes about 40 m before the turn.
 */
class AnnouncementPlanner {

    private var lastKey = ""

    fun reset() {
        lastKey = ""
    }

    /** The sentence to speak for [status] now, or null for nothing new. */
    fun next(status: NavigationStatus): String? {
        if (status.arrived || status.offRoute || status.kind == ManeuverKind.Depart) return null
        val d = status.distanceToTurn
        val band = when {
            d <= 45 -> 0
            d <= 130 -> 120
            d <= 320 -> 300
            d <= 850 -> 800
            else -> return null
        }
        val key = "${status.stepIndex}-$band"
        if (key == lastKey) return null
        lastKey = key

        // Reaching the destination is announced on arrival instead
        if (band == 0 && status.kind == ManeuverKind.Straight && status.instruction.startsWith("Continue to")) return null

        if (band == 0) return status.instruction
        val rounded = maxOf(50, Math.round(d / 50.0).toInt() * 50)
        return "In $rounded metres, ${status.instruction.replaceFirstChar { it.lowercase() }}"
    }
}

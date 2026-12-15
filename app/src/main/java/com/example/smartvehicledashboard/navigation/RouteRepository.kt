package com.example.smartvehicledashboard.navigation

import com.example.smartvehicledashboard.AppConfig
import com.example.smartvehicledashboard.core.Http
import com.example.smartvehicledashboard.core.HttpException
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Driving routes from OSRM. */
class RouteRepository {

    /** The driving route from [from] to [to]. Throws [HttpException] with a readable reason. */
    suspend fun route(from: LatLng, to: LatLng): Route {
        // OSRM wants longitude,latitude
        val coordinates = String.format(
            Locale.US, "%.6f,%.6f;%.6f,%.6f", from.longitude, from.latitude, to.longitude, to.latitude
        )
        val url = AppConfig.ROUTING_URL + coordinates +
            "?steps=true&geometries=geojson&overview=full&alternatives=false"
        return OsrmParser.parse(Http.getJson(url))
    }
}

/** Reads OSRM's reply. Separate from the network so it's tested on the computer. */
object OsrmParser {

    fun parse(body: JSONObject): Route {
        if (body.optString("code") != "Ok") {
            throw HttpException(body.optString("message").ifBlank { "No route found" })
        }
        val routes = body.optJSONArray("routes")
        if (routes == null || routes.length() == 0) throw HttpException("No driving route between these places")
        val route = routes.getJSONObject(0)

        val points = parseLine(
            route.optJSONObject("geometry")?.optJSONArray("coordinates")
                ?: throw HttpException("The route has no shape")
        )
        if (points.size < 2) throw HttpException("The route is too short to follow")

        val instructions = mutableListOf<RouteInstruction>()
        val legs = route.optJSONArray("legs") ?: JSONArray()
        for (l in 0 until legs.length()) {
            val steps = legs.getJSONObject(l).optJSONArray("steps") ?: continue
            for (s in 0 until steps.length()) {
                val step = steps.getJSONObject(s)
                val maneuver = step.optJSONObject("maneuver") ?: continue
                val location = maneuver.optJSONArray("location") ?: continue
                if (location.length() < 2) continue

                val type = maneuver.optString("type", "continue")
                val modifier = maneuver.optString("modifier").ifBlank { null }
                if (InstructionText.isMinor(type, modifier)) continue

                val exit = if (maneuver.has("exit")) maneuver.optInt("exit") else null
                instructions += RouteInstruction(
                    text = InstructionText.build(type, modifier, step.optString("name"), exit),
                    kind = InstructionText.kind(type, modifier),
                    type = type,
                    location = LatLng(location.getDouble(1), location.getDouble(0)),
                )
            }
        }

        return Route(
            points = points,
            instructions = instructions,
            distanceMeters = route.optDouble("distance", 0.0),
            durationSeconds = route.optDouble("duration", 0.0),
        )
    }

    /** GeoJSON [longitude, latitude] pairs, skipping anything that isn't a real position. */
    private fun parseLine(coordinates: JSONArray): List<LatLng> {
        val points = ArrayList<LatLng>(coordinates.length())
        for (i in 0 until coordinates.length()) {
            val pair = coordinates.optJSONArray(i) ?: continue
            if (pair.length() < 2) continue
            val lon = pair.optDouble(0)
            val lat = pair.optDouble(1)
            if (lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                points += LatLng(lat, lon)
            }
        }
        return points
    }
}

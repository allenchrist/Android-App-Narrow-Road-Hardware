package com.example.smartvehicledashboard.navigation

import com.example.smartvehicledashboard.AppConfig
import com.example.smartvehicledashboard.core.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** Finds places with Photon, preferring ones near the driver. */
class PlaceSearchRepository {

    private val mutex = Mutex()
    private var lastRequestMs = 0L

    /**
     * Up to [limit] places for [query]. With [near] (the driver's position)
     * nearby places come first, so "bus stand" finds the local one.
     */
    suspend fun search(query: String, near: LatLng?, limit: Int = 6): List<Place> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()

        val url = buildString {
            append(AppConfig.PLACE_SEARCH_URL)
            append("?q=").append(URLEncoder.encode(text, "UTF-8"))
            append("&limit=").append(limit)
            append("&lang=en")
            if (near != null) {
                append(String.format(Locale.US, "&lat=%.5f&lon=%.5f", near.latitude, near.longitude))
            }
        }

        // The free service asks for at most one request a second
        val body = mutex.withLock {
            val wait = 1_000L - (System.currentTimeMillis() - lastRequestMs)
            if (wait > 0) delay(wait)
            lastRequestMs = System.currentTimeMillis()
            Http.getJson(url)
        }
        return PhotonParser.parse(body)
    }

    /**
     * A name for a point tapped on the map, such as "Gandhipuram, Coimbatore".
     * Falls back to its coordinates when there is no name or no connection.
     */
    suspend fun nameOf(point: LatLng): Place {
        val fallback = Place(
            name = "Dropped pin",
            detail = String.format(Locale.US, "%.5f, %.5f", point.latitude, point.longitude),
            location = point,
        )
        val url = AppConfig.REVERSE_SEARCH_URL +
            String.format(Locale.US, "?lat=%.6f&lon=%.6f&lang=en&limit=1", point.latitude, point.longitude)
        return try {
            val body = mutex.withLock {
                val wait = 1_000L - (System.currentTimeMillis() - lastRequestMs)
                if (wait > 0) delay(wait)
                lastRequestMs = System.currentTimeMillis()
                Http.getJson(url)
            }
            // Keep the exact point that was tapped, only borrow the name
            PhotonParser.parse(body).firstOrNull()?.copy(location = point) ?: fallback
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fallback
        }
    }
}

/** Reads Photon's reply. Separate from the network so it's tested on the computer. */
object PhotonParser {

    fun parse(body: JSONObject): List<Place> {
        val features = body.optJSONArray("features") ?: return emptyList()
        val places = mutableListOf<Place>()
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (coordinates.length() < 2) continue
            // Photon gives [longitude, latitude]
            val lon = coordinates.optDouble(0)
            val lat = coordinates.optDouble(1)
            if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue

            val p = feature.optJSONObject("properties") ?: JSONObject()
            val street = listOf(p.text("street"), p.text("housenumber")).filter { it.isNotEmpty() }.joinToString(" ")
            val name = p.text("name").ifEmpty { street }.ifEmpty { p.text("city") }
            if (name.isEmpty()) continue

            val detail = listOf(street, p.text("district"), p.text("city"), p.text("state"), p.text("country"))
                .filter { it.isNotEmpty() && it != name }
                .distinct()
                .joinToString(", ")

            places += Place(name = name, detail = detail, location = LatLng(lat, lon))
        }
        // The same place can come back twice (a node and a way)
        return places.distinctBy { it.name + "|" + it.detail }
    }

    private fun JSONObject.text(key: String): String = optString(key).trim()
}

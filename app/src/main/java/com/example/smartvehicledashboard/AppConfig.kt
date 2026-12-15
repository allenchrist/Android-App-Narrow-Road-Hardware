package com.example.smartvehicledashboard

import java.util.UUID

/** Everything you might need to change in the app, in one place. */
object AppConfig {

    // ── Vehicle server ──────────────────────────────────────────────────────

    /**
     * The Smart Vehicle server, with no slash at the end.
     * On your laptop: http://<laptop's Wi-Fi address>:3000
     * Deployed: https://<name>.onrender.com
     */
    const val SERVER_URL = "https://smartvechiledashboard-server-code.onrender.com"

    /** Only if the server has an API_KEY set; otherwise leave it empty. */
    const val API_KEY = ""

    /** Which vehicle this phone uploads and shows. */
    const val VEHICLE_ID = "Vehicle_01"

    /** How often the app uploads a Bluetooth reading (the health unit sends every second). */
    const val UPLOAD_INTERVAL_MS = 5_000L

    /** How often the app reads the server. */
    const val SERVER_POLL_MS = 3_000L

    // ── GATT: the health unit over Bluetooth ────────────────────────────────
    // These must match health-unit/src/ble_link.cpp in the hardware repo.

    const val DEVICE_NAME = "NarrowRoad-Health"
    val VEHICLE_SERVICE_UUID: UUID = UUID.fromString("08f821dd-4b05-433a-b4ec-f73fd42c7b6b")
    val STATUS_CHARACTERISTIC_UUID: UUID = UUID.fromString("93a58b6e-b555-4e1f-a6b6-35ab39fa532e")
    val CLIENT_CONFIG_DESCRIPTOR_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** A Bluetooth reading older than this no longer counts as live. */
    const val LIVE_TIMEOUT_MS = 5_000L

    /** At or below this, fuel and battery are LOW (the health unit sends its own flags too). */
    const val LOW_PERCENT = 20

    // ── Navigate ────────────────────────────────────────────────────────────
    // Free services, fine for a project and testing. For a published app,
    // use your own routing server or a paid provider.

    /** Place search (Photon, from OpenStreetMap data). */
    const val PLACE_SEARCH_URL = "https://photon.komoot.io/api/"

    /** Place name for a point tapped on the map (Photon reverse search). */
    const val REVERSE_SEARCH_URL = "https://photon.komoot.io/reverse"

    /** Driving routes (OSRM's public demo server). */
    const val ROUTING_URL = "https://router.project-osrm.org/route/v1/driving/"

    /**
     * The map's look. OpenStreetMap is the standard OSM map (the same tiles
     * as the Leaflet page). If the map stays grey or shows "403", OSM is
     * refusing this app: change this to MapTiles.Esri.
     */
    val MAP_TILES = MapTiles.OpenStreetMap

    /** "Start" works only when you are this close to the From point. */
    const val START_NEAR_METERS = 300.0

    /** Where the map opens before the GPS has a fix: Coimbatore. */
    const val DEFAULT_LATITUDE = 11.0168
    const val DEFAULT_LONGITUDE = 76.9558

    /** How often the GPS reports while the app is open. */
    const val GPS_INTERVAL_MS = 1_000L

    /** Wait at least this long between two automatic re-routes. */
    const val REROUTE_MIN_INTERVAL_MS = 10_000L

    // ── Updates ─────────────────────────────────────────────────────────────
    /**
     * The GitHub repository whose Releases hold the APK, as "owner/name".
     * The app checks it for a newer version. Leave it empty to turn the
     * check off.
     */
    const val GITHUB_REPO =  "allenchrist/Android-App-Narrow-Road-Hardware"


    /** The APK's file name in each release (the workflow names it this). */
    const val UPDATE_APK_NAME = "DrivePulse.apk"

    /** How often to check while the app is open. */
    const val UPDATE_CHECK_MS = 6 * 60 * 60 * 1000L

    // ── The car's Display Unit ──────────────────────────────────────────────
    /** The port the display listens on (LOCAL_UDP_PORT in display-unit/include/config.h). */
    const val DISPLAY_UDP_PORT = 4210

    /** How often the next turn is sent while navigating. */
    const val DISPLAY_SEND_MS = 1_000L

    /** Sent with every request to the free map services, as they ask. */
    const val USER_AGENT = "DrivePulse/2.0 (Android; Narrow Road Navigation student project)"
}

/** Which map pictures (tiles) the Navigate tab uses. */
enum class MapTiles { OpenStreetMap, Esri }

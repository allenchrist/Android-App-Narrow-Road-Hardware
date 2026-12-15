package com.example.smartvehicledashboard.gatt

import com.example.smartvehicledashboard.AppConfig
import com.example.smartvehicledashboard.core.Http
import com.example.smartvehicledashboard.core.HttpException
import org.json.JSONObject
import java.net.URLEncoder

/** Talks to the Smart Vehicle server: uploads readings and reads the latest one. */
object ServerApi {

    private val authHeaders: Map<String, String>
        get() = if (AppConfig.API_KEY.isNotEmpty()) mapOf("x-api-key" to AppConfig.API_KEY) else emptyMap()

    /** GET /api/vehicle-data. Throws [HttpException] with a readable message if it fails. */
    suspend fun fetchVehicleData(vehicleId: String = AppConfig.VEHICLE_ID): VehicleData {
        val id = URLEncoder.encode(vehicleId, "UTF-8")
        val json = Http.getJson("${AppConfig.SERVER_URL}/api/vehicle-data?vehicleId=$id", authHeaders)
        if (!json.optBoolean("success", false)) {
            throw HttpException(json.optString("message").ifBlank { "The server has no reading" })
        }
        return parseVehicleData(json.getJSONObject("data"))
    }

    /** POST /api/vehicle-data. Returns null when it worked, otherwise why not. */
    suspend fun uploadReading(reading: HealthReading, vehicleId: String = AppConfig.VEHICLE_ID): String? =
        try {
            Http.postJson("${AppConfig.SERVER_URL}/api/vehicle-data", uploadJson(reading, vehicleId), authHeaders)
            null
        } catch (e: HttpException) {
            e.message ?: "Upload failed"
        }

    /** The body the server expects for one reading. */
    fun uploadJson(r: HealthReading, vehicleId: String): JSONObject = JSONObject().apply {
        put("vehicleId", vehicleId)
        put("fuelPercentage", r.fuelPercent ?: JSONObject.NULL)
        put("fuelLitres", r.fuelLitres ?: JSONObject.NULL)
        put("soc", if (r.batteryConnected) r.soc ?: JSONObject.NULL else JSONObject.NULL)
        put("soh", if (r.batteryConnected) r.soh ?: JSONObject.NULL else JSONObject.NULL)
        put("sohMeasured", r.sohMeasured)
        put("voltage", if (r.batteryConnected) r.batteryVolts else JSONObject.NULL)
        put("current", if (r.currentSensorOk) r.currentAmps else JSONObject.NULL)
        put("minutesLeft", r.minutesLeft ?: JSONObject.NULL)
        put("cells", r.cells)
        put("fuelSensorOk", r.fuelSensorOk)
        put("tankCalibrated", r.tankCalibrated)
        put("batteryConnected", r.batteryConnected)
        put("currentSensorOk", r.currentSensorOk)
        put("fuelLow", r.fuelLow)
        put("batteryLow", r.batteryLow)
        put("source", "Health unit via Bluetooth")
    }

    /** The server's "data" object, as the dashboard shows it. */
    fun parseVehicleData(d: JSONObject) = VehicleData(
        vehicleId = d.optString("vehicleId", AppConfig.VEHICLE_ID),
        batteryPercentage = d.intOrNull("batteryPercentage"),
        fuelPercentage = d.intOrNull("fuelPercentage"),
        current = d.doubleOrNull("current"),
        soc = d.doubleOrNull("soc"),
        dod = d.doubleOrNull("dod"),
        soh = d.intOrNull("soh"),
        sohMeasured = d.optBoolean("sohMeasured", false),
        voltage = d.doubleOrNull("voltage"),
        fuelLitres = d.doubleOrNull("fuelLitres"),
        minutesLeft = d.intOrNull("minutesLeft"),
        chargingStatus = d.optString("chargingStatus", "Unknown"),
        batteryAlert = d.optString("batteryAlert", "Unknown"),
        fuelAlert = d.optString("fuelAlert", "Unknown"),
        dataSource = d.optString("dataSource", "Server"),
        lastUpdated = d.optString("lastUpdated", ""),
        isLive = d.optBoolean("isLive", false)
    )

    private fun JSONObject.doubleOrNull(name: String): Double? =
        if (!has(name) || isNull(name)) null else optDouble(name).takeIf { !it.isNaN() }

    private fun JSONObject.intOrNull(name: String): Int? = doubleOrNull(name)?.let { Math.round(it).toInt() }
}

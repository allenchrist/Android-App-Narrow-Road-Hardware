package com.example.smartvehicledashboard.gatt

import com.example.smartvehicledashboard.AppConfig

// What the dashboard shows: from the server, or live from the health unit
// over Bluetooth. Null means "unknown" (shown as --).
data class VehicleData(
    val vehicleId: String = AppConfig.VEHICLE_ID,
    val batteryPercentage: Int? = null,   // the SOC, rounded
    val fuelPercentage: Int? = null,
    val current: Double? = null,          // amps, + while discharging
    val soc: Double? = null,
    val dod: Double? = null,
    val soh: Int? = null,
    val sohMeasured: Boolean = false,
    val voltage: Double? = null,
    val fuelLitres: Double? = null,
    val minutesLeft: Int? = null,
    val chargingStatus: String = "Unknown",
    val batteryAlert: String = "Unknown",
    val fuelAlert: String = "Unknown",
    val dataSource: String = "Unknown",
    val lastUpdated: String = "",
    val isLive: Boolean = false
)

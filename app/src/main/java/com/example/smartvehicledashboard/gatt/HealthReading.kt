package com.example.smartvehicledashboard.gatt

import com.example.smartvehicledashboard.AppConfig

// One reading from the health unit, decoded from its Bluetooth packet.
// Plain Kotlin (no Android classes), so it's tested on the computer:
// app/src/test/.../HealthPacketTest.kt
data class HealthReading(
    val fuelSensorOk: Boolean,
    val tankCalibrated: Boolean,
    val batteryConnected: Boolean,
    val currentSensorOk: Boolean,
    val sohMeasured: Boolean,
    val fuelLow: Boolean,
    val batteryLow: Boolean,
    val fuelPercent: Double?,   // null: unknown (no sensor, or tank not calibrated)
    val fuelLitres: Double?,
    val batteryVolts: Double,
    val currentAmps: Double,    // + while discharging, - while charging
    val soc: Double?,           // state of charge, the battery %
    val soh: Int?,              // state of health %
    val cells: Int,
    val minutesLeft: Int?       // null when not discharging
)

// The health unit's "Vehicle Status" packet: 16 bytes, little-endian.
// Mirrors encodeVehicleStatus() in health-unit/src/health_math.cpp.
//
//   byte  0      version (1)
//   byte  1      flags: bit 0 fuel sensor answers, 1 tank calibrated,
//                2 battery connected, 3 current sensor answers,
//                4 SOH measured, 5 fuel low, 6 battery low
//   bytes 2-3    fuel %        x 10    (0xFFFF unknown)
//   bytes 4-5    fuel litres   x 100   (0xFFFF unknown)
//   bytes 6-7    battery mV
//   bytes 8-9    current mA, signed
//   bytes 10-11  SOC %         x 10    (0xFFFF unknown)
//   byte  12     SOH %                 (0xFF unknown)
//   byte  13     cells in series
//   bytes 14-15  minutes left, signed  (-1 unknown)
object HealthPacket {

    const val VERSION = 1
    const val SIZE = 16

    private const val UNKNOWN_16 = 0xFFFF

    // Null if the packet is too short or from a version this app doesn't know
    fun parse(bytes: ByteArray): HealthReading? {
        if (bytes.size < SIZE) return null
        if (bytes[0].toInt() and 0xFF != VERSION) return null

        fun u8(i: Int) = bytes[i].toInt() and 0xFF
        fun u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
        fun s16(i: Int) = u16(i).toShort().toInt()
        fun scaled(i: Int, scale: Double): Double? {
            val v = u16(i)
            return if (v == UNKNOWN_16 || v == UNKNOWN_16 - 1) null else v / scale
        }

        val flags = u8(1)
        fun flag(bit: Int) = flags and (1 shl bit) != 0

        val soh = u8(12)
        val minutes = s16(14)

        return HealthReading(
            fuelSensorOk = flag(0),
            tankCalibrated = flag(1),
            batteryConnected = flag(2),
            currentSensorOk = flag(3),
            sohMeasured = flag(4),
            fuelLow = flag(5),
            batteryLow = flag(6),
            fuelPercent = scaled(2, 10.0),
            fuelLitres = scaled(4, 100.0),
            batteryVolts = u16(6) / 1000.0,
            currentAmps = s16(8) / 1000.0,
            soc = scaled(10, 10.0),
            soh = if (soh == 0xFF) null else soh,
            cells = u8(13),
            minutesLeft = if (minutes < 0) null else minutes
        )
    }
}

// Same rules as the server, so live Bluetooth data looks the same as the server's
fun chargingStatusFor(currentAmps: Double?, currentSensorOk: Boolean = true): String = when {
    currentAmps == null || !currentSensorOk -> "Unknown"
    currentAmps > 0.05 -> "Discharging"
    currentAmps < -0.05 -> "Charging"
    else -> "Idle"
}

fun HealthReading.toVehicleData(vehicleId: String, receivedAt: String): VehicleData {
    val socOrNull = if (batteryConnected) soc else null
    return VehicleData(
        vehicleId = vehicleId,
        batteryPercentage = socOrNull?.let { Math.round(it).toInt() },
        fuelPercentage = fuelPercent?.let { Math.round(it).toInt() },
        current = if (currentSensorOk) currentAmps else null,
        soc = socOrNull,
        dod = socOrNull?.let { 100.0 - it },
        soh = if (batteryConnected) soh else null,
        sohMeasured = sohMeasured,
        voltage = if (batteryConnected) batteryVolts else null,
        fuelLitres = fuelLitres,
        minutesLeft = minutesLeft,
        chargingStatus = chargingStatusFor(currentAmps, currentSensorOk),
        batteryAlert = when {
            socOrNull == null -> "No reading"
            batteryLow || socOrNull <= AppConfig.LOW_PERCENT -> "Low Battery"
            else -> "Normal"
        },
        fuelAlert = when {
            fuelPercent == null -> "No reading"
            fuelLow || fuelPercent <= AppConfig.LOW_PERCENT -> "Low Fuel"
            else -> "Normal"
        },
        dataSource = "Live via Bluetooth",
        lastUpdated = receivedAt,
        isLive = true
    )
}

package com.example.smartvehicledashboard.gatt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The health unit's own test packs the same example into the same bytes
// (health-unit/host-tests/test_health_math.cpp), so these two must agree.
class HealthPacketTest {

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    private val example = bytes(
        0x01, 0x1F, 0x71, 0x02, 0x3E, 0x00, 0x54, 0x2E,
        0xA4, 0x01, 0xD4, 0x02, 0x60, 0x03, 0x4A, 0x01
    )

    @Test
    fun decodesTheExample() {
        val r = HealthPacket.parse(example)!!
        assertTrue(r.fuelSensorOk && r.tankCalibrated && r.batteryConnected && r.currentSensorOk && r.sohMeasured)
        assertFalse(r.fuelLow || r.batteryLow)
        assertEquals(62.5, r.fuelPercent!!, 1e-9)
        assertEquals(0.62, r.fuelLitres!!, 1e-9)
        assertEquals(11.86, r.batteryVolts, 1e-9)
        assertEquals(0.42, r.currentAmps, 1e-9)
        assertEquals(72.4, r.soc!!, 1e-9)
        assertEquals(96, r.soh)
        assertEquals(3, r.cells)
        assertEquals(330, r.minutesLeft)
    }

    @Test
    fun unknownValuesAreNull() {
        val r = HealthPacket.parse(
            bytes(0x01, 0x00, 0xFF, 0xFF, 0xFF, 0xFF, 0x00, 0x00, 0x00, 0x00, 0xFF, 0xFF, 0xFF, 0x03, 0xFF, 0xFF)
        )!!
        assertNull(r.fuelPercent)
        assertNull(r.fuelLitres)
        assertNull(r.soc)
        assertNull(r.soh)
        assertNull(r.minutesLeft)
    }

    @Test
    fun negativeCurrentIsCharging() {
        val r = HealthPacket.parse(bytes(0x01, 0x60, 0, 0, 0, 0, 0, 0, 0xA8, 0xFD, 0, 0, 0, 3, 0xFF, 0xFF))!!
        assertEquals(-0.6, r.currentAmps, 1e-9)
        assertTrue(r.fuelLow && r.batteryLow)
        assertEquals("Charging", chargingStatusFor(r.currentAmps))
    }

    @Test
    fun refusesShortOrUnknownPackets() {
        assertNull(HealthPacket.parse(ByteArray(10)))
        assertNull(HealthPacket.parse(bytes(2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
    }

    @Test
    fun becomesDashboardData() {
        val v = HealthPacket.parse(example)!!.toVehicleData("Vehicle_01", "2026-12-12T10:00:00Z")
        assertEquals(72, v.batteryPercentage)
        assertEquals(63, v.fuelPercentage)
        assertEquals(27.6, v.dod!!, 1e-6)
        assertEquals("Discharging", v.chargingStatus)
        assertEquals("Normal", v.batteryAlert)
        assertTrue(v.isLive)
    }
}

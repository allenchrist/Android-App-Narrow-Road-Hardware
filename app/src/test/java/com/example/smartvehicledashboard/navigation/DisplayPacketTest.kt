package com.example.smartvehicledashboard.navigation

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayPacketTest {

    private fun status(
        instruction: String = "Turn right onto MG Road",
        kind: ManeuverKind = ManeuverKind.Right,
        arrived: Boolean = false,
    ) = NavigationStatus(
        instruction = instruction, kind = kind, distanceToTurn = 352.4, arrived = arrived,
        stepIndex = 1, remainingMeters = 4210.0, remainingSeconds = 470.0, offRoute = false,
    )

    @Test
    fun theNextTurnWithItsDistance() {
        val json = JSONObject(DisplayPacket.of(status()))
        assertEquals("nav", json.getString("type"))
        assertTrue(json.getBoolean("on"))
        assertEquals("right", json.getString("turn"))
        assertEquals(352, json.getInt("dist"))
        assertEquals("Turn right onto MG Road", json.getString("text"))
        assertEquals(4210, json.getInt("left"))
        assertEquals(8, json.getInt("min"))
    }

    @Test
    fun arrivalHasNoDistance() {
        val json = JSONObject(DisplayPacket.of(status("You have arrived", ManeuverKind.Arrive, arrived = true)))
        assertEquals("arrive", json.getString("turn"))
        assertEquals(0, json.getInt("dist"))
    }

    @Test
    fun offTellsTheDisplayToHideIt() {
        val json = JSONObject(DisplayPacket.off())
        assertEquals("nav", json.getString("type"))
        assertFalse(json.getBoolean("on"))
    }

    @Test
    fun textFitsTheDisplay() {
        assertEquals("Turn left onto Road", DisplayPacket.screenText("Turn left onto சா Road"))
        val long = DisplayPacket.screenText("Turn left onto " + "Very Long Road Name ".repeat(10))
        assertEquals(80, long.length)
        assertTrue(long.endsWith("..."))
        // Every packet fits the display's 256-byte buffer
        val worst = DisplayPacket.of(status("x".repeat(500), ManeuverKind.SharpRight))
        assertTrue(worst.toByteArray().size < 256)
    }
}

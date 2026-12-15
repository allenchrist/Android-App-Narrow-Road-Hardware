package com.example.smartvehicledashboard.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstructionTextTest {

    @Test
    fun turnsNameTheRoad() {
        assertEquals("Turn left onto Avinashi Road", InstructionText.build("turn", "left", "Avinashi Road", null))
        assertEquals("Turn slightly right", InstructionText.build("turn", "slight right", "", null))
        assertEquals("Make a U-turn", InstructionText.build("turn", "uturn", "", null))
    }

    @Test
    fun roundaboutsGiveTheExit() {
        assertEquals(
            "At the roundabout, take the second exit onto Trichy Road",
            InstructionText.build("roundabout", "right", "Trichy Road", 2),
        )
        assertEquals("Enter the roundabout", InstructionText.build("rotary", null, "", null))
    }

    @Test
    fun arrivalIgnoresTheRoadName() {
        assertEquals("Your destination is ahead", InstructionText.build("arrive", null, "MG Road", null))
    }

    @Test
    fun straightOnIsMinor() {
        assertTrue(InstructionText.isMinor("new name", "straight"))
        assertTrue(InstructionText.isMinor("continue", null))
        assertTrue(InstructionText.isMinor("exit roundabout", "right"))
        assertFalse(InstructionText.isMinor("turn", "left"))
        assertFalse(InstructionText.isMinor("continue", "left"))
    }

    @Test
    fun kindsMatchTheArrow() {
        assertEquals(ManeuverKind.SharpRight, InstructionText.kind("turn", "sharp right"))
        assertEquals(ManeuverKind.Roundabout, InstructionText.kind("roundabout", "left"))
        assertEquals(ManeuverKind.UTurn, InstructionText.kind("continue", "uturn"))
        assertEquals(ManeuverKind.Arrive, InstructionText.kind("arrive", null))
        assertEquals(ManeuverKind.Straight, InstructionText.kind("merge", null))
    }
}

class AnnouncementPlannerTest {

    private fun status(distance: Double, step: Int = 1, instruction: String = "Turn right onto MG Road") =
        NavigationStatus(
            instruction = instruction, kind = ManeuverKind.Right, distanceToTurn = distance, arrived = false,
            stepIndex = step, remainingMeters = 2000.0, remainingSeconds = 200.0, offRoute = false,
        )

    @Test
    fun eachDistanceIsSpokenOnce() {
        val planner = AnnouncementPlanner()
        assertNull(planner.next(status(1500.0)))
        assertEquals("In 800 metres, turn right onto MG Road", planner.next(status(790.0)))
        assertNull(planner.next(status(760.0)))
        assertEquals("In 300 metres, turn right onto MG Road", planner.next(status(290.0)))
        assertEquals("In 100 metres, turn right onto MG Road", planner.next(status(110.0)))
        assertEquals("Turn right onto MG Road", planner.next(status(35.0)))
        assertNull(planner.next(status(20.0)))
    }

    @Test
    fun theNextStepStartsAgain() {
        val planner = AnnouncementPlanner()
        planner.next(status(35.0, step = 1))
        assertEquals("In 300 metres, keep left at the fork", planner.next(status(300.0, step = 2, instruction = "Keep left at the fork")))
    }

    @Test
    fun nothingWhileOffRoute() {
        val planner = AnnouncementPlanner()
        assertNull(planner.next(status(100.0).copy(offRoute = true)))
    }
}

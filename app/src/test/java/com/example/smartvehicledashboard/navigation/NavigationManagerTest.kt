package com.example.smartvehicledashboard.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * A straight road north, about 1.1 km, with a right turn half-way:
 * enough to check snapping, distances, off-route and arrival.
 */
class NavigationManagerTest {

    private val lon = 76.95
    private val start = LatLng(11.000, lon)
    private val turn = LatLng(11.005, lon)
    private val end = LatLng(11.010, lon)

    private val route = Route(
        points = (0..10).map { LatLng(11.000 + it * 0.001, lon) },
        instructions = listOf(
            RouteInstruction("Start your journey", ManeuverKind.Depart, "depart", start),
            RouteInstruction("Turn right onto MG Road", ManeuverKind.Right, "turn", turn),
            RouteInstruction("Your destination is ahead", ManeuverKind.Arrive, "arrive", end),
        ),
        distanceMeters = 1112.0,
        durationSeconds = 120.0,
    )

    private lateinit var manager: NavigationManager

    @Before
    fun setUp() {
        manager = NavigationManager()
        manager.setRoute(route)
    }

    @Test
    fun atTheStartTheTurnIsNext() {
        val s = manager.update(start, 10f)!!
        assertEquals(1, s.stepIndex)
        assertEquals("Turn right onto MG Road", s.instruction)
        assertEquals(ManeuverKind.Right, s.kind)
        assertEquals(556.0, s.distanceToTurn, 5.0)
        assertEquals(1112.0, s.remainingMeters, 5.0)
        assertEquals(120.0, s.remainingSeconds, 1.0)
        assertFalse(s.arrived)
        assertFalse(s.offRoute)
    }

    @Test
    fun aPositionBesideTheRoadIsSnappedOntoIt() {
        // About 22 m east of the road, 333 m from the start
        val s = manager.update(LatLng(11.003, lon + 0.0002), 10f)!!
        assertEquals(1, s.stepIndex)
        assertEquals(222.0, s.distanceToTurn, 5.0)
        assertFalse(s.offRoute)
    }

    @Test
    fun afterTheTurnTheDestinationIsNext() {
        val s = manager.update(LatLng(11.007, lon), 10f)!!
        assertEquals(2, s.stepIndex)
        assertEquals(333.0, s.distanceToTurn, 5.0)
    }

    @Test
    fun offRouteNeedsThreeReadingsInARow() {
        val far = LatLng(11.003, 76.96) // about 1 km east
        assertFalse(manager.update(far, 10f)!!.offRoute)
        assertFalse(manager.update(far, 10f)!!.offRoute)
        assertTrue(manager.update(far, 10f)!!.offRoute)

        // Back on the road: no longer off route
        assertFalse(manager.update(LatLng(11.003, lon), 10f)!!.offRoute)
    }

    @Test
    fun poorGpsAccuracyWidensTheOffRouteLimit() {
        // 100 m away, but the GPS says it's only good to 80 m: limit is 120 m
        val near = LatLng(11.003, lon + 0.000915)
        repeat(5) { assertFalse(manager.update(near, 80f)!!.offRoute) }
    }

    @Test
    fun arrivesWithin30Metres() {
        val s = manager.update(LatLng(11.0098, lon), 10f)!!
        assertTrue(s.arrived)
        assertEquals(0.0, s.remainingMeters, 0.0)
    }

    @Test
    fun noRouteMeansNoStatus() {
        manager.clear()
        assertEquals(null, manager.update(start, 10f))
    }
}

package com.example.smartvehicledashboard.navigation

import com.example.smartvehicledashboard.core.HttpException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OsrmParserTest {

    private val reply = """
        {"code":"Ok","routes":[{
          "distance":1100.5,"duration":120.0,
          "geometry":{"type":"LineString","coordinates":[[76.95,11.0],[76.95,11.005],[76.955,11.005]]},
          "legs":[{"steps":[
            {"name":"Race Course Road","maneuver":{"type":"depart","location":[76.95,11.0]}},
            {"name":"Race Course Road","maneuver":{"type":"new name","modifier":"straight","location":[76.95,11.002]}},
            {"name":"MG Road","maneuver":{"type":"turn","modifier":"right","location":[76.95,11.005]}},
            {"name":"","maneuver":{"type":"arrive","location":[76.955,11.005]}}
          ]}]
        }]}
    """.trimIndent()

    @Test
    fun readsTheRoute() {
        val route = OsrmParser.parse(JSONObject(reply))
        assertEquals(3, route.points.size)
        assertEquals(LatLng(11.005, 76.95), route.points[1])
        assertEquals(1100.5, route.distanceMeters, 0.0)
        assertEquals(120.0, route.durationSeconds, 0.0)

        // "new name, straight" is skipped
        assertEquals(listOf("depart", "turn", "arrive"), route.instructions.map { it.type })
        val turn = route.instructions[1]
        assertEquals("Turn right onto MG Road", turn.text)
        assertEquals(ManeuverKind.Right, turn.kind)
        assertEquals(LatLng(11.005, 76.95), turn.location)
    }

    @Test
    fun noRouteGivesTheServersReason() {
        val e = assertThrows(HttpException::class.java) {
            OsrmParser.parse(JSONObject("""{"code":"NoRoute","message":"Impossible route between points"}"""))
        }
        assertEquals("Impossible route between points", e.message)
    }
}

class PhotonParserTest {

    private val reply = """
        {"features":[
          {"geometry":{"coordinates":[76.9629,11.0176]},
           "properties":{"name":"Gandhipuram Bus Stand","district":"Gandhipuram","city":"Coimbatore","state":"Tamil Nadu","country":"India"}},
          {"geometry":{"coordinates":[76.9629,11.0176]},
           "properties":{"name":"Gandhipuram Bus Stand","district":"Gandhipuram","city":"Coimbatore","state":"Tamil Nadu","country":"India"}},
          {"geometry":{"coordinates":[76.95,11.01]},
           "properties":{"street":"Avinashi Road","housenumber":"12","city":"Coimbatore"}},
          {"geometry":{"coordinates":[200.0,11.0]},
           "properties":{"name":"Nowhere"}},
          {"properties":{"name":"No position"}}
        ]}
    """.trimIndent()

    @Test
    fun readsPlacesAndSkipsBadOnes() {
        val places = PhotonParser.parse(JSONObject(reply))
        assertEquals(2, places.size)

        val bus = places[0]
        assertEquals("Gandhipuram Bus Stand", bus.name)
        assertEquals("Gandhipuram, Coimbatore, Tamil Nadu, India", bus.detail)
        assertEquals(LatLng(11.0176, 76.9629), bus.location)

        // No name: the street address is the name
        assertEquals("Avinashi Road 12", places[1].name)
        assertEquals("Coimbatore", places[1].detail)
    }

    @Test
    fun emptyReplyIsNoPlaces() {
        assertEquals(emptyList<Place>(), PhotonParser.parse(JSONObject("{}")))
    }
}

package de.hubiplan.app

import de.hubiplan.app.data.RideDay
import de.hubiplan.app.data.json
import de.hubiplan.app.data.rideDay
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fahrgemeinschaften zu Terminen (hubiplan/docs/fahrgemeinschaften.md); erfundene Daten. */
class FahrtenTest {
    @Test
    fun uebersichtAusDerSchnittstelle() {
        val d = json.decodeFromString<RideDay>(
            """
            {"date":"2099-06-13","offers":[{"id":4,"driver_name":"Anna Muster","seats":3,"free":2,
              "meeting_point":"Vereinsheim","departs_at":"17:30","note":"Rückfahrt 23 Uhr",
              "passengers":["Ben Beispiel"],"mine":false,"joined":true},
              {"id":5,"driver_name":"Cara Muster","seats":1,"free":0,"meeting_point":"",
               "departs_at":null,"note":"","passengers":["Dora"],"mine":false,"joined":false}],
             "requests":[{"id":7,"name":"Emil Muster","place":"Nordstadt","note":"","mine":false}],
             "driving":false,"seat":4,"searching":false,"open":true,"closed_reason":""}
            """.trimIndent(),
        )
        assertEquals(2, d.offers.size)
        assertEquals("2 von 3 Plätzen frei · Abfahrt 17:30 · Treffpunkt: Vereinsheim", d.offers[0].summary())
        assertEquals("voll", d.offers[1].summary())
        // Wer schon mitfährt, bietet nichts an und fährt nicht noch einmal mit
        assertFalse(d.free)
        assertEquals(4, d.seat)
        assertEquals("Nordstadt", d.requests[0].place)
        val leer = json.decodeFromString<RideDay>("""{"date":"2099-06-13","offers":[],"requests":[],"open":true}""")
        assertTrue(leer.free && leer.empty)
        assertNull(leer.seat)
    }

    @Test
    fun tagInDeutscherOrtszeit() {
        // 23:30 UTC im Sommer ist in Deutschland schon der nächste Tag
        assertEquals("2099-06-14", rideDay("2099-06-13T23:30:00Z"))
        assertEquals("2099-06-13", rideDay("2099-06-13T19:00:00+02:00"))
    }
}

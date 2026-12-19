package de.hubiplan.app

import de.hubiplan.app.data.AnlassItem
import de.hubiplan.app.data.AnlassListe
import de.hubiplan.app.logik.Anlass
import de.hubiplan.app.logik.AnlassSchritt
import de.hubiplan.app.ui.REITER_ICH
import de.hubiplan.app.ui.REITER_START
import de.hubiplan.app.ui.merkbarerReiter
import de.hubiplan.app.ui.startReiter
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * Teile aus Konzept C: Anlasskarten in „Zu tun“ und „Bereich merken“. Dieselben Fälle prüft
 * die iOS-App in AnlassTests.
 */
class AnlassTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun liestDieAntwortDesServers() {
        val liste = json.decodeFromString(
            AnlassListe.serializer(),
            """{"items": [{"kind": "meeting", "title": "Jahreshauptversammlung", "event_id": 7,
              "starts_at": "2026-12-19T19:00:00+01:00", "ends_at": "2026-12-19T21:00:00+01:00",
              "original_start": null, "all_day": false, "running": false, "meeting_id": 3,
              "checkin": false, "till": false, "neu": 1}]}""",
        )
        val a = liste.items.single()
        assertEquals(7, a.eventId)
        assertEquals(3, a.meetingId)
        assertNull(a.originalStart)
    }

    @Test
    fun karteOeffnetVersammlungSonstTermin() {
        assertEquals(AnlassSchritt.VERSAMMLUNG, Anlass.ziel(AnlassItem(meetingId = 3)))
        assertEquals(AnlassSchritt.TERMIN, Anlass.ziel(AnlassItem()))
    }

    @Test
    fun knoepfeNachRechtenEinlassVorKasse() {
        assertEquals(emptyList<AnlassSchritt>(), Anlass.knoepfe(AnlassItem()))
        assertEquals(listOf(AnlassSchritt.KASSE), Anlass.knoepfe(AnlassItem(till = true)))
        assertEquals(listOf(AnlassSchritt.EINLASS, AnlassSchritt.KASSE), Anlass.knoepfe(AnlassItem(checkin = true, till = true)))
    }

    @Test
    fun wannLaeuftGanztaegigOderUhrzeit() {
        val berlin = ZoneId.of("Europe/Berlin")
        assertEquals("Läuft gerade", Anlass.wann(AnlassItem(running = true, allDay = true), berlin))
        assertEquals("Heute ganztägig", Anlass.wann(AnlassItem(allDay = true), berlin))
        assertEquals("Heute 18:00 Uhr", Anlass.wann(AnlassItem(startsAt = "2026-12-19T17:00:00Z"), berlin))
        assertEquals("Heute", Anlass.wann(AnlassItem(startsAt = "kaputt"), berlin))
    }

    @Test
    fun bereichMerkenOhneIch() {
        assertEquals(REITER_START, startReiter(null))
        assertEquals("s:FINANCE", startReiter("s:FINANCE"))
        assertEquals(REITER_START, startReiter(REITER_ICH))
        assertTrue(merkbarerReiter("g:finanzen"))
        assertFalse(merkbarerReiter(REITER_ICH))
    }
}

package de.hubiplan.app

import de.hubiplan.app.data.Occurrence
import de.hubiplan.app.widget.WidgetRegeln
import java.time.OffsetDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Widgets (V7): welcher Termin im Widget steht und wann es Zusagen und Absagen anbietet.
 * Dieselben Fälle prüft die iOS-App in WidgetTests.
 */
class WidgetTest {
    private val jetzt = OffsetDateTime.parse("2026-12-20T12:00:00+01:00")

    private fun termin(
        key: String,
        beginn: String,
        ende: String,
        abgesagt: Boolean = false,
        rsvp: Boolean = false,
        antwort: String? = null,
        frist: String? = null,
    ) = Occurrence(
        key = key, eventId = 7, title = "Termin $key", startsAt = beginn, endsAt = ende,
        isCancelled = abgesagt, rsvpEnabled = rsvp, myResponse = antwort, rsvpDeadline = frist,
    )

    @Test
    fun naechsterLaufendOderKommend() {
        val termine = listOf(
            termin("vorbei", "2026-12-20T08:00:00+01:00", "2026-12-20T10:00:00+01:00"),
            termin("laeuft", "2026-12-20T11:00:00+01:00", "2026-12-20T13:00:00+01:00"),
            termin("spaeter", "2026-12-21T18:00:00+01:00", "2026-12-21T20:00:00+01:00"),
        )
        assertEquals("laeuft", WidgetRegeln.naechster(termine, jetzt)?.key)
    }

    @Test
    fun abgesagteZaehlenNicht() {
        val termine = listOf(
            termin("abgesagt", "2026-12-21T18:00:00+01:00", "2026-12-21T20:00:00+01:00", abgesagt = true),
            termin("danach", "2026-12-22T18:00:00+01:00", "2026-12-22T20:00:00+01:00"),
        )
        assertEquals("danach", WidgetRegeln.naechster(termine, jetzt)?.key)
        assertNull(WidgetRegeln.naechster(emptyList(), jetzt))
    }

    @Test
    fun antwortenNurMitOffenerFrist() {
        val b = "2026-12-21T18:00:00+01:00"
        val e = "2026-12-21T20:00:00+01:00"
        assertTrue(WidgetRegeln.antworten(termin("a", b, e, rsvp = true), jetzt))
        assertTrue(WidgetRegeln.antworten(termin("a", b, e, rsvp = true, frist = "2026-12-21T12:00:00+01:00"), jetzt))
        assertFalse(WidgetRegeln.antworten(termin("a", b, e, rsvp = true, frist = "2026-12-20T11:00:00+01:00"), jetzt))
        assertFalse(WidgetRegeln.antworten(termin("a", b, e, rsvp = true, antwort = "yes"), jetzt))
        assertFalse(WidgetRegeln.antworten(termin("a", b, e, rsvp = false), jetzt))
    }

    @Test
    fun nachDerAntwortKeineKnoepfe() {
        val t = termin("a", "2026-12-21T18:00:00+01:00", "2026-12-21T20:00:00+01:00", rsvp = true)
        val stand = WidgetRegeln.stand(0, "konto", 3, "SV Musterstadt", listOf(t), jetzt)
        assertTrue(requireNotNull(stand.termin).antworten)
        val danach = requireNotNull(WidgetRegeln.beantwortet(stand, "a", "no").termin)
        assertFalse(danach.antworten)
        assertEquals("no", danach.antwort)
        // Ein anderer Termin ändert nichts
        assertEquals(stand, WidgetRegeln.beantwortet(stand, "b", "yes"))
    }

    @Test
    fun ohneTerminBleibtDerVerein() {
        val stand = WidgetRegeln.stand(0, "konto", 3, "SV Musterstadt", emptyList(), jetzt)
        assertNull(stand.termin)
        assertEquals("SV Musterstadt", stand.verein)
    }
}

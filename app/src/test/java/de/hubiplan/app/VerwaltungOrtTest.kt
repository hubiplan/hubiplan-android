package de.hubiplan.app

import de.hubiplan.app.ui.Section
import de.hubiplan.app.ui.VerwaltungOrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wo die Person in der Verwaltung ist: „Zurück“ geht eine Ebene zurück, nie mehrere. */
class VerwaltungOrtTest {
    @Test
    fun zurueckSchliesstErstDenEinlassDannDenTerminDannDenBereich() {
        val ort = VerwaltungOrt()
        ort.section = Section.EVENTS
        ort.eventId = 7
        ort.eventStart = "2031-05-01T10:00:00"
        ort.checkInOpen = true
        assertTrue(ort.nested)

        assertFalse(ort.zurueck(null))
        assertFalse(ort.checkInOpen)
        assertEquals(7, ort.eventId)

        assertFalse(ort.zurueck(null))
        assertNull(ort.eventId)
        assertNull(ort.eventStart)
        assertFalse(ort.nested)
        assertEquals(Section.EVENTS, ort.section)

        assertFalse(ort.zurueck(null))
        assertNull(ort.section)
    }

    @Test
    fun zurueckAusRechnungQuittungAufgabeUndAntragLaedtDieListeNeu() {
        val ort = VerwaltungOrt()
        ort.invoiceId = 3
        assertTrue(ort.zurueck(null))
        ort.newReceipt = true
        assertTrue(ort.zurueck(null))
        ort.todoId = 4
        assertTrue(ort.zurueck(null))
        ort.applicationId = 5
        assertTrue(ort.zurueck(null))
        ort.member = 6
        assertFalse(ort.zurueck(null))
        assertFalse(ort.nested)
    }

    @Test
    fun rechnungAusDemEinlassLiegtUeberDemTermin() {
        val ort = VerwaltungOrt()
        ort.eventId = 7
        ort.checkInOpen = true
        ort.invoiceId = 9
        ort.zurueck(null)
        assertNull(ort.invoiceId)
        assertTrue(ort.checkInOpen)
        assertEquals(7, ort.eventId)
    }

    @Test
    fun andererTerminSchliesstDenEinlass() {
        val ort = VerwaltungOrt()
        ort.eventId = 7
        ort.checkInOpen = true
        ort.eventId = 8
        assertFalse(ort.checkInOpen)
    }

    @Test
    fun reiterMitEinemBereichKehrtZuDiesemZurueck() {
        val ort = VerwaltungOrt()
        ort.section = Section.MEMBERS
        ort.zurueck(Section.FINANCE)
        assertEquals(Section.FINANCE, ort.section)
    }

    @Test
    fun formulareGeltenAlsFormular() {
        val ort = VerwaltungOrt()
        assertFalse(ort.inForm)
        ort.creatingEvent = false
        assertTrue(ort.inForm)
        ort.schliessen()
        assertFalse(ort.inForm)
        ort.member = 1
        assertFalse(ort.inForm)
        assertTrue(ort.nested)
    }

    @Test
    fun schliessenLaesstDenBereichStehen() {
        val ort = VerwaltungOrt()
        ort.section = Section.FINANCE
        ort.bookingId = 2
        ort.newBooking = true
        ort.todoId = 3
        ort.schliessen()
        assertFalse(ort.nested)
        assertEquals(Section.FINANCE, ort.section)
    }
}

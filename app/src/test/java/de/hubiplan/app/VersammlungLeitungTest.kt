package de.hubiplan.app

import de.hubiplan.app.data.LeadLive
import de.hubiplan.app.data.LeadPoll
import de.hubiplan.app.ui.LEAD_REFRESH_MS
import de.hubiplan.app.ui.leadWait
import org.junit.Assert.assertEquals
import org.junit.Test

/** „Versammlung leiten“: wie oft der Stand neu geladen wird. */
class VersammlungLeitungTest {
    @Test
    fun ohneOffeneAnmeldungUndAbstimmungWirdSeltenGeladen() {
        assertEquals(LEAD_REFRESH_MS * 3, leadWait(null))
        assertEquals(LEAD_REFRESH_MS * 3, leadWait(LeadLive(polls = listOf(LeadPoll(id = 1, status = "closed")))))
    }

    @Test
    fun laufendeAbstimmungZaehltMit() {
        assertEquals(LEAD_REFRESH_MS, leadWait(LeadLive(polls = listOf(LeadPoll(id = 1, status = "open")))))
    }

    @Test
    fun offeneAnmeldungLaedtSpaetestensZumWechselDesCodes() {
        assertEquals(2_000L, leadWait(LeadLive(checkinOpen = true, refreshIn = 2)))
        assertEquals(LEAD_REFRESH_MS, leadWait(LeadLive(checkinOpen = true, refreshIn = 30)))
        // Nie ohne Pause, auch wenn der Server 0 Sekunden meldet
        assertEquals(1_000L, leadWait(LeadLive(checkinOpen = true, refreshIn = 0)))
    }
}

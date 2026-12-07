package de.hubiplan.app

import de.hubiplan.app.data.MyTab
import de.hubiplan.app.data.PortalAccess
import de.hubiplan.app.ui.IchBereich
import de.hubiplan.app.ui.ichBereiche
import de.hubiplan.app.ui.tabEntryText
import de.hubiplan.app.ui.tabSummary
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verzehrkonto unter „Ich“: Antwort lesen, Kurzstand, Zeilen (erfundene Beträge). */
class VerzehrkontoTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun antwortLesen() {
        val tab = json.decodeFromString(
            MyTab.serializer(),
            """{"balance":"4.40","limit":null,
               "open":[{"id":1,"day":"2030-03-01","name":"Pils 0,3 l","price":"2.20","quantity":2,
                        "total":"4.40","event":3,"event_title":"Sommerfest","state":"open",
                        "invoice":null,"invoice_number":"","created_at":"2030-03-01T20:00:00Z"}],
               "invoices":[{"id":5,"number":"R-2030-0005","date":"2030-02-01","subject":"Verzehr","total":"8.80"}]}""",
        )
        assertEquals("4.40", tab.balance)
        assertNull(tab.limit)
        assertEquals(2, tab.open.single().quantity)
        assertEquals("Sommerfest", tab.open.single().eventTitle)
        assertEquals("R-2030-0005", tab.invoices.single().number)
        assertTrue(tabEntryText(tab.open.single()).contains("2 × Pils 0,3 l"))
        assertTrue(tabEntryText(tab.open.single()).endsWith("· Sommerfest"))
    }

    @Test
    fun kurzstand() {
        assertEquals("Nichts offen", tabSummary(null))
        assertEquals("Nichts offen", tabSummary("0.00"))
        assertTrue(tabSummary("4.40").endsWith("offen"))
    }

    @Test
    fun nurMitModul() {
        val access = json.decodeFromString(
            PortalAccess.serializer(),
            """{"id":1,"club_name":"Musterverein","tabs_enabled":true,"tabs_balance":"4.40"}""",
        )
        assertTrue(IchBereich.VERZEHRKONTO in ichBereiche(access))
        assertFalse(IchBereich.VERZEHRKONTO in ichBereiche(access.copy(tabsEnabled = false)))
    }
}

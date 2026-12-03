package de.hubiplan.app

import de.hubiplan.app.ui.Tab
import de.hubiplan.app.ui.TerminTeilen
import de.hubiplan.app.ui.TodoSprung
import de.hubiplan.app.ui.detailTitel
import de.hubiplan.app.ui.reiterKorrektur
import de.hubiplan.app.ui.terminTeilen
import de.hubiplan.app.ui.todoSprung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Sprünge zwischen den Reitern (ui/Reiterfuehrung.kt); dieselben Fälle in der iOS-App (ReiterfuehrungTests). */
class ReiterfuehrungTest {
    private fun korrektur(
        tab: Tab,
        leer: Boolean = false,
        admin: Boolean = true,
        noten: Boolean = true,
        nurVerwaltung: Boolean = false,
        ich: Boolean = false,
    ) = reiterKorrektur(tab, leer, admin, noten, nurVerwaltung, ich)

    @Test
    fun reiterBleibtWennEsIhnGibt() {
        assertNull(korrektur(Tab.START))
        assertNull(korrektur(Tab.VERWALTUNG))
        assertNull(korrektur(Tab.NOTEN))
        assertNull(korrektur(Tab.KONTO, leer = true))
    }

    @Test
    fun nurVerwaltungFolgtDemReiterIch() {
        assertEquals(Tab.VERWALTUNG, korrektur(Tab.START, nurVerwaltung = true))
        assertEquals(Tab.KONTO, korrektur(Tab.VERWALTUNG, nurVerwaltung = true, ich = true))
        assertNull(korrektur(Tab.KONTO, nurVerwaltung = true, ich = true))
    }

    @Test
    fun entzogeneReiterFuehrenZuStart() {
        assertEquals(Tab.START, korrektur(Tab.TERMINE, leer = true))
        assertEquals(Tab.START, korrektur(Tab.VERWALTUNG, admin = false))
        assertEquals(Tab.START, korrektur(Tab.NOTEN, noten = false))
        assertNull(korrektur(Tab.TERMINE, admin = false, noten = false))
    }

    @Test
    fun aufgabeAusBenachrichtigung() {
        assertEquals(TodoSprung.WECHSELN, todoSprung(bereit = false, scope = "p", gleichesKonto = true, tab = Tab.START))
        assertEquals(TodoSprung.AUFGABEN, todoSprung(bereit = true, scope = "p", gleichesKonto = true, tab = Tab.START))
        assertEquals(TodoSprung.VERWERFEN, todoSprung(bereit = true, scope = "p", gleichesKonto = false, tab = Tab.START))
        assertEquals(TodoSprung.VERWALTUNG, todoSprung(bereit = true, scope = "o", gleichesKonto = false, tab = Tab.ICH))
        assertEquals(TodoSprung.NICHTS, todoSprung(bereit = true, scope = "o", gleichesKonto = true, tab = Tab.VERWALTUNG))
    }

    @Test
    fun geteilteKalenderdatei() {
        assertEquals(TerminTeilen.WARTEN, terminTeilen(Tab.VERWALTUNG, adminVisible = true, adminGeladen = true))
        assertEquals(TerminTeilen.VERWALTUNG, terminTeilen(Tab.START, adminVisible = true, adminGeladen = true))
        assertEquals(TerminTeilen.HINWEIS, terminTeilen(Tab.START, adminVisible = false, adminGeladen = true))
        assertEquals(TerminTeilen.WARTEN, terminTeilen(Tab.START, adminVisible = false, adminGeladen = false))
    }

    @Test
    fun titelUeberDetailansicht() {
        assertEquals("Probe", detailTitel("Probe", Tab.VERWALTUNG, "Jägerzug"))
        assertEquals(Tab.VERWALTUNG.label, detailTitel(null, Tab.VERWALTUNG, "Jägerzug"))
        assertEquals(Tab.KONTO.label, detailTitel(null, Tab.KONTO, null))
        assertEquals("Jägerzug", detailTitel(null, Tab.TERMINE, "Jägerzug"))
        assertEquals("HUBIplan", detailTitel(null, Tab.START, null))
    }
}

package de.hubiplan.app

import de.hubiplan.app.data.CircularItem
import de.hubiplan.app.data.Occurrence
import de.hubiplan.app.ui.IchBereich
import de.hubiplan.app.ui.SUCHE_JE_GRUPPE
import de.hubiplan.app.ui.SuchZiel
import de.hubiplan.app.ui.appSuche
import de.hubiplan.app.ui.suchRang
import de.hubiplan.app.ui.suchZiele
import de.hubiplan.app.ui.sucht
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suche auf „Start“ (V6): Bereiche, Termine und Mitteilungen auf dem Gerät. Dieselben Fälle prüft
 * die iOS-App in AppSucheTests.
 */
class AppSucheTest {
    private fun termin(key: String, titel: String, ort: String = "") =
        Occurrence(key = key, eventId = 1, title = titel, startsAt = "2026-12-20T18:00:00+01:00", endsAt = "2026-12-20T20:00:00+01:00", location = ort)

    private fun mitteilung(id: Int, betreff: String, absender: String = "") = CircularItem(id = id, subject = betreff, sender = absender)

    @Test
    fun rangTitelVorWortVorWeiteren() {
        assertEquals(0, suchRang("jahres", "Jahreshauptversammlung"))
        assertEquals(1, suchRang("fest", "Großes Fest im Juni"))
        assertEquals(2, suchRang("schützenhaus", "Probe", listOf("Schützenhaus Musterstadt")))
        assertNull(suchRang("zelt", "Probe", listOf("Schützenhaus")))
    }

    @Test
    fun umlauteUndGrossschreibungEgal() {
        assertEquals(0, suchRang("SCHUETZENFEST", "Schützenfest"))
        assertEquals(0, suchRang("schützenfest", "Schuetzenfest"))
    }

    @Test
    fun erstAbZweiZeichen() {
        assertNull(suchRang("j", "Jahreshauptversammlung"))
        assertNull(suchRang("  ", "Jahreshauptversammlung"))
        assertEquals(0, suchRang("ja", "Jahreshauptversammlung"))
        assertFalse(sucht("j "))
        assertTrue(sucht("ja"))
    }

    @Test
    fun stichwortFindetBereich() {
        val ziele = suchZiele(listOf(IchBereich.VERSAMMLUNGEN, IchBereich.RECHNUNGEN), aufgaben = false, noten = false, ausweis = false)
        assertEquals(listOf<SuchZiel>(SuchZiel.Bereich(IchBereich.VERSAMMLUNGEN)), appSuche("protokoll", ziele, emptyList(), emptyList()).ziele)
        assertEquals(listOf<SuchZiel>(SuchZiel.Bereich(IchBereich.RECHNUNGEN)), appSuche("beitrag", ziele, emptyList(), emptyList()).ziele)
    }

    @Test
    fun zieleWieUnterVerein() {
        val ziele = suchZiele(listOf(IchBereich.HELFERDIENSTE, IchBereich.TRAINING), aufgaben = true, noten = true, ausweis = true)
        assertEquals(
            listOf(SuchZiel.Ausweis, SuchZiel.Bereich(IchBereich.TRAINING), SuchZiel.Aufgaben, SuchZiel.Noten),
            ziele,
        )
        // Ohne Aufgaben bleibt „Helferdienste“
        assertTrue(SuchZiel.Bereich(IchBereich.HELFERDIENSTE) in suchZiele(listOf(IchBereich.HELFERDIENSTE), false, false, false))
    }

    @Test
    fun termineNachRangDannDatumJedenNurEinmal() {
        val termine = listOf(
            termin("a", "Probe", ort = "Festzelt"),
            termin("b", "Festumzug"),
            termin("b", "Festumzug"),
            termin("c", "Großes Fest"),
        )
        assertEquals(listOf("b", "c", "a"), appSuche("fest", emptyList(), termine, emptyList()).termine.map { it.key })
    }

    @Test
    fun hoechstensFuenfJeGruppe() {
        val termine = (1..8).map { termin("k$it", "Training $it") }
        val mitteilungen = (1..8).map { mitteilung(it, "Training fällt aus") }
        val ergebnis = appSuche("training", emptyList(), termine, mitteilungen)
        assertEquals(SUCHE_JE_GRUPPE, ergebnis.termine.size)
        assertEquals(SUCHE_JE_GRUPPE, ergebnis.mitteilungen.size)
        assertEquals("k1", ergebnis.termine.first().key)
    }

    @Test
    fun mitteilungUeberAbsender() {
        val mitteilungen = listOf(mitteilung(1, "Einladung", absender = "Vorstand"), mitteilung(2, "Kassenbericht"))
        assertEquals(listOf(1), appSuche("vorst", emptyList(), emptyList(), mitteilungen).mitteilungen.map { it.id })
    }

    @Test
    fun nichtsGefunden() {
        assertTrue(appSuche("xyz", suchZiele(IchBereich.entries, true, true, true), listOf(termin("a", "Probe")), emptyList()).leer)
    }
}

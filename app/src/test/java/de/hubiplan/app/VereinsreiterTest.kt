package de.hubiplan.app

import de.hubiplan.app.ui.FESTE_REITER
import de.hubiplan.app.ui.IchBereich
import de.hubiplan.app.ui.IchGruppe
import de.hubiplan.app.ui.Tab
import de.hubiplan.app.ui.VereinZeile
import de.hubiplan.app.ui.backTarget
import de.hubiplan.app.ui.bereichsReiter
import de.hubiplan.app.ui.ichReiterGruppen
import de.hubiplan.app.ui.leistenReiter
import de.hubiplan.app.ui.vereinGruppen
import de.hubiplan.app.ui.vereinGruppenTitel
import de.hubiplan.app.ui.verwaltungsModus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Leiste „Heute und Verein“: dieselben fünf Reiter für alle, „Ich“ kurz, „Verein“ mit Mitmachen,
 * Noten und Aufgaben. Dieselben Fälle prüft die iOS-App in VereinsreiterTests.
 */
class VereinsreiterTest {
    @Test
    fun fuenfReiterFuerAlle() {
        assertEquals(listOf(Tab.START, Tab.TERMINE, Tab.MITTEILUNGEN, Tab.VEREIN, Tab.ICH), FESTE_REITER)
        assertEquals("Verein", Tab.VEREIN.short)
    }

    @Test
    fun jederBereichHatGenauEinenOrt() {
        val orte = IchBereich.entries.associateWith(::bereichsReiter)
        assertEquals(Tab.MITTEILUNGEN, orte[IchBereich.PINNWAND])
        assertEquals(Tab.MITTEILUNGEN, orte[IchBereich.UMFRAGEN])
        listOf(IchBereich.RECHNUNGEN, IchBereich.NACHWEISE, IchBereich.AUSLAGEN, IchBereich.BESTELLUNGEN, IchBereich.VERZEHRKONTO, IchBereich.DATEN, IchBereich.MITARBEITER)
            .forEach { assertEquals(it.name, Tab.ICH, orte[it]) }
        listOf(IchBereich.TRAINING, IchBereich.MANNSCHAFTEN, IchBereich.ERGEBNISSE, IchBereich.HELFERDIENSTE, IchBereich.ABWESENHEITEN, IchBereich.BELEGUNG, IchBereich.VERSAMMLUNGEN, IchBereich.DOKUMENTE)
            .forEach { assertEquals(it.name, Tab.VEREIN, orte[it]) }
    }

    @Test
    fun ichNurGeldUndDaten() {
        assertEquals(listOf(IchGruppe.GELD, IchGruppe.DATEN), ichReiterGruppen(IchBereich.entries).map { it.first })
        assertEquals(listOf(IchGruppe.DATEN), ichReiterGruppen(listOf(IchBereich.TRAINING, IchBereich.DATEN)).map { it.first })
    }

    @Test
    fun vereinMitAufgabenVornUndNotenHinten() {
        val gruppen = vereinGruppen(IchBereich.entries, aufgaben = true, noten = true)
        assertEquals(listOf(IchGruppe.MITMACHEN, IchGruppe.VEREIN), gruppen.map { it.first })
        val mitmachen = gruppen.first().second
        assertEquals(VereinZeile.Aufgaben, mitmachen.first())
        assertEquals(VereinZeile.Noten, mitmachen.last())
        // Helferdienste führen in „Aufgaben“: nicht doppelt
        assertTrue(VereinZeile.Bereich(IchBereich.HELFERDIENSTE) !in mitmachen)
        assertEquals(
            listOf(VereinZeile.Bereich(IchBereich.VERSAMMLUNGEN), VereinZeile.Bereich(IchBereich.DOKUMENTE)),
            gruppen.last().second,
        )
    }

    @Test
    fun vereinOhneAufgabenZeigtHelferdienste() {
        val mitmachen = vereinGruppen(listOf(IchBereich.HELFERDIENSTE, IchBereich.DATEN), aufgaben = false, noten = false)
        assertEquals(listOf(IchGruppe.MITMACHEN to listOf(VereinZeile.Bereich(IchBereich.HELFERDIENSTE))), mitmachen)
    }

    @Test
    fun vereinNurNotenOhneMitgliederbereich() {
        assertEquals(listOf(IchGruppe.MITMACHEN to listOf(VereinZeile.Noten)), vereinGruppen(emptyList(), aufgaben = false, noten = true))
        assertEquals(emptyList<Pair<IchGruppe, List<VereinZeile>>>(), vereinGruppen(listOf(IchBereich.DATEN), aufgaben = false, noten = false))
    }

    @Test
    fun gruppenTitelOhneDoppeltesVerein() {
        assertEquals("Versammlungen und Dokumente", vereinGruppenTitel(IchGruppe.VEREIN))
        assertEquals("Mitmachen", vereinGruppenTitel(IchGruppe.MITMACHEN))
    }

    @Test
    fun notenUndAufgabenGehoerenZuVerein() {
        assertEquals(Tab.VEREIN, leistenReiter(Tab.NOTEN))
        assertEquals(Tab.VEREIN, leistenReiter(Tab.AUFGABEN))
        assertEquals(Tab.ICH, leistenReiter(Tab.ICH))
        assertEquals(Tab.VEREIN, backTarget(Tab.NOTEN, Tab.START))
        assertEquals(Tab.START, backTarget(Tab.VEREIN, Tab.START))
    }

    /** N3: Verwaltung als eigener Arbeitsbereich mit eigener Leiste. */
    @Test
    fun verwaltungAlsArbeitsbereich() {
        // Nur Verwaltung: immer
        assertTrue(verwaltungsModus(verwaltungAllein = true, tab = Tab.START, adminVisible = true))
        // Sonst nur mit gewähltem Reiter „Verwaltung“ und Rechten
        assertTrue(verwaltungsModus(verwaltungAllein = false, tab = Tab.VERWALTUNG, adminVisible = true))
        assertFalse(verwaltungsModus(verwaltungAllein = false, tab = Tab.VERWALTUNG, adminVisible = false))
        assertFalse(verwaltungsModus(verwaltungAllein = false, tab = Tab.VEREIN, adminVisible = true))
    }
}

package de.hubiplan.app

import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.data.MenuGroup
import de.hubiplan.app.ui.NeuAktion
import de.hubiplan.app.ui.REITER_START
import de.hubiplan.app.ui.Section
import de.hubiplan.app.ui.Strich
import de.hubiplan.app.ui.VerwaltungGruppe
import de.hubiplan.app.ui.VerwaltungReiter
import de.hubiplan.app.ui.gewaehlteEinheit
import de.hubiplan.app.ui.neuAktionen
import de.hubiplan.app.ui.sectionGroup
import de.hubiplan.app.ui.sectionGroups
import de.hubiplan.app.ui.sectionGroupsFor
import de.hubiplan.app.ui.sectionModule
import de.hubiplan.app.ui.sectionSearch
import de.hubiplan.app.ui.sectionSymbol
import de.hubiplan.app.ui.verwaltungOberste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gestaltung „Frisch mobil“, Etappe U5: Startliste der Verwaltung als Arbeitsplatz (wie in der iOS-App). */
class VerwaltungStartTest {
    private val verein = AdminUnit(
        1,
        "Verein",
        permissions = listOf("todos.view", "members.view", "events.view", "finance.view", "finance.edit", "billing.view"),
    )

    @Test
    fun bereicheInVierGruppen() {
        val gruppen = sectionGroups(Section.entries)
        assertEquals(
            listOf(VerwaltungGruppe.PLANEN, VerwaltungGruppe.VEREIN, VerwaltungGruppe.VEREINSLEBEN, VerwaltungGruppe.VERWALTUNG),
            gruppen.map { it.first },
        )
        // „Zu erledigen“ steht für sich; alles andere hat genau eine Gruppe
        assertNull(sectionGroup(Section.TASKS))
        assertEquals(Section.entries.size - 1, gruppen.sumOf { it.second.size })
        assertEquals(listOf(Section.FINANCE, Section.BILLING, Section.PARTNERS), gruppen[3].second)
        // Leere Gruppen fallen weg, die Reihenfolge der Bereiche bleibt
        assertEquals(
            listOf(VerwaltungGruppe.PLANEN to listOf(Section.EVENTS, Section.TODOS), VerwaltungGruppe.VEREIN to listOf(Section.MEMBERS)),
            sectionGroups(listOf(Section.TASKS, Section.EVENTS, Section.TODOS, Section.MEMBERS)),
        )
        // Jeder Bereich hat ein eigenes Symbol
        assertEquals(Section.entries.size, Section.entries.map(::sectionSymbol).toSet().size)
    }

    @Test
    fun gruppenNachHauptmenuepunktenDerEinheit() {
        // Ohne Angabe vom Server: die festen Gruppen
        assertEquals(
            listOf("Planen", "Verein", "Vereinsleben", "Verwaltung"),
            sectionGroupsFor(Section.entries, emptyList()).map { it.label },
        )
        // Mit Angabe: Hauptmenüpunkte in Leistenreihenfolge, leere entfallen
        val gruppen = listOf(
            MenuGroup("start", "Start", listOf("start")),
            MenuGroup("mitglieder", "Mitglieder", listOf("mitglieder")),
            MenuGroup("b1", "Schießsport", listOf("wettbewerbe", "termine")),
            MenuGroup("finanzen", "Finanzen", listOf("finanzen")),
            MenuGroup("verein", "Verein", listOf("geschaeftspartner")),
        )
        val bereiche = listOf(Section.TASKS, Section.EVENTS, Section.MEMBERS, Section.COMPETITIONS, Section.FINANCE, Section.PARTNERS, Section.OBLIGATIONS)
        val ergebnis = sectionGroupsFor(bereiche, gruppen)
        assertEquals(listOf("Mitglieder", "Schießsport", "Finanzen", "Verein", "Weitere"), ergebnis.map { it.label })
        assertEquals(listOf(Section.EVENTS, Section.COMPETITIONS), ergebnis[1].sections)
        // Fristen hat keinen Platz in den Gruppen: unter „Weitere“, „Zu erledigen“ nie in einer Gruppe
        assertEquals(listOf(Section.OBLIGATIONS), ergebnis.last().sections)
        // Jeder Bereich außer „Zu erledigen“ gehört zu einem Menüpunkt der Web-Oberfläche
        assertEquals(listOf(Section.TASKS), Section.entries.filter { sectionModule(it) == null })
    }

    @Test
    fun sucheNachNameUndBeschreibung() {
        val alle = Section.entries.toList()
        assertEquals(alle, sectionSearch(alle, "  "))
        assertEquals(listOf(Section.FINANCE), sectionSearch(alle, "kassenbuch"))
        // Beschreibung zählt mit, Groß- und Kleinschreibung nicht
        assertEquals(listOf(Section.FINANCE), sectionSearch(alle, "QUITTUNGEN"))
        // Alle Wörter müssen vorkommen
        assertEquals(listOf(Section.OCCASIONS), sectionSearch(alle, "geburtstage jubiläen"))
        assertEquals(emptyList<Section>(), sectionSearch(alle, "gibt es nicht"))
    }

    @Test
    fun neuJeNachRechten() {
        assertEquals(listOf(NeuAktion.QUITTUNG, NeuAktion.BUCHUNG, NeuAktion.TERMIN, NeuAktion.AUFGABE), neuAktionen(verein))
        // Ohne „Kasse bearbeiten“ keine Quittung und keine Buchung
        val ohneKasse = verein.copy(permissions = listOf("todos.view", "events.view", "finance.view"))
        assertEquals(listOf(NeuAktion.TERMIN, NeuAktion.AUFGABE), neuAktionen(ohneKasse))
        // Untereinheit: nie Kasse
        val zug = AdminUnit(4, "Zug", scope = "d", permissions = listOf("todos.view", "events.view", "finance.edit"))
        assertEquals(listOf(NeuAktion.TERMIN, NeuAktion.AUFGABE), neuAktionen(zug))
        assertEquals(emptyList<NeuAktion>(), neuAktionen(AdminUnit(2, "Verein", permissions = listOf("members.view"))))
    }

    @Test
    fun obersteEbeneOhneReiterIstDieStartliste() {
        val sections = listOf(Section.TASKS, Section.MEMBERS, Section.FINANCE)
        val oben = verwaltungOberste(sections, null)
        assertNull(oben.einzelBereich)
        assertTrue(oben.istStart)
        assertEquals(sections, oben.bereiche)
    }

    @Test
    fun reiterMitEinemBereichOeffnetIhnDirekt() {
        val kasse = VerwaltungReiter("finance", "Kasse", Strich.START, listOf(Section.FINANCE), einzeln = true)
        val oben = verwaltungOberste(listOf(Section.TASKS, Section.FINANCE), kasse)
        assertEquals(Section.FINANCE, oben.einzelBereich)
        assertFalse(oben.istStart)
        // Ohne Recht auf den Bereich öffnet der Reiter nichts direkt
        assertNull(verwaltungOberste(listOf(Section.TASKS), kasse).einzelBereich)
    }

    @Test
    fun reiterStartUndGruppen() {
        val sections = listOf(Section.TASKS, Section.FINANCE, Section.BILLING)
        val start = VerwaltungReiter(REITER_START, "Start", Strich.START, listOf(Section.TASKS))
        assertTrue(verwaltungOberste(sections, start).istStart)
        val geld = VerwaltungReiter("geld", "Geld", Strich.START, listOf(Section.FINANCE, Section.BILLING, Section.PARTNERS))
        val oben = verwaltungOberste(sections, geld)
        assertFalse(oben.istStart)
        assertNull(oben.einzelBereich)
        assertEquals(listOf(Section.FINANCE, Section.BILLING), oben.bereiche)
    }

    @Test
    fun gewaehlteEinheitSonstDieErste() {
        val zug = AdminUnit(4, "Zug", scope = "d")
        assertEquals(zug, gewaehlteEinheit(listOf(verein, zug), "d:4"))
        assertEquals(verein, gewaehlteEinheit(listOf(verein, zug), "u:99"))
        assertEquals(verein, gewaehlteEinheit(listOf(verein, zug), null))
    }
}

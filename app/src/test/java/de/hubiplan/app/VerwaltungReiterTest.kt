package de.hubiplan.app

import de.hubiplan.app.data.AdminOverview
import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.data.MenuGroup
import de.hubiplan.app.push.PushMessage
import de.hubiplan.app.ui.MITTLERE_REITER
import de.hubiplan.app.ui.REITER_MEHR
import de.hubiplan.app.ui.REITER_START
import de.hubiplan.app.ui.LEERE_REITER
import de.hubiplan.app.ui.Section
import de.hubiplan.app.ui.Tab
import de.hubiplan.app.ui.adminChanged
import de.hubiplan.app.ui.ohneInhalt
import de.hubiplan.app.ui.standAlt
import de.hubiplan.app.ui.tasksHint
import de.hubiplan.app.ui.gewaehlterReiter
import de.hubiplan.app.ui.nurVerwaltung
import de.hubiplan.app.ui.verwaltungReiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Konten ohne Mitgliederbereich: Reiter der Verwaltung statt Start, Termine, Neues (wie in der iOS-App). */
class VerwaltungReiterTest {
    @Test
    fun nurOhneMitgliederbereichUndMitVerwaltung() {
        assertTrue(nurVerwaltung(meGeladen = true, zugaenge = 0, adminVisible = true))
        // Mit Mitgliederbereich bleibt es bei Start, Termine, Neues, Ich und dem fünften Reiter
        assertFalse(nurVerwaltung(meGeladen = true, zugaenge = 1, adminVisible = true))
        assertFalse(nurVerwaltung(meGeladen = true, zugaenge = 0, adminVisible = false))
        assertFalse(nurVerwaltung(meGeladen = false, zugaenge = 0, adminVisible = true))
    }

    @Test
    fun kontoOhneInhaltZeigtNurStartUndKonto() {
        // Rolle entzogen, kein Mitgliederbereich: keine Reiter „Termine“ und „Neues“
        assertTrue(ohneInhalt(meGeladen = true, zugaenge = 0, adminGeladen = true, adminVisible = false))
        assertEquals(listOf(Tab.START, Tab.KONTO), LEERE_REITER)
        // Solange die Übersicht der Verwaltung fehlt (z. B. ohne Netz), steht noch nichts fest
        assertFalse(ohneInhalt(meGeladen = true, zugaenge = 0, adminGeladen = false, adminVisible = false))
        assertFalse(ohneInhalt(meGeladen = true, zugaenge = 0, adminGeladen = true, adminVisible = true))
        assertFalse(ohneInhalt(meGeladen = true, zugaenge = 1, adminGeladen = true, adminVisible = false))
        assertFalse(ohneInhalt(meGeladen = false, zugaenge = 0, adminGeladen = true, adminVisible = false))
    }

    @Test
    fun zuErledigenNenntImKassenbuchKeineTermineUndFotos() {
        assertEquals("Was in der Verwaltung auf dich wartet", tasksHint(listOf(Section.TASKS, Section.FINANCE)))
        assertEquals(Section.TASKS.hint, tasksHint(listOf(Section.TASKS, Section.MEMBERS, Section.FINANCE)))
        assertEquals(Section.TASKS.hint, tasksHint(listOf(Section.TASKS, Section.EVENTS)))
    }

    @Test
    fun geschlosseneVerwaltungMerktRollenentzugUndZweitenFaktor() {
        val kasse = AdminUnit(id = 1, name = "Musterverein", permissions = listOf("finance.view"))
        val vorher = AdminOverview(units = listOf(kasse), twoFactor = false)
        // Unverändert (auch mit neuer Ablaufzeit): nichts neu aufbauen
        assertFalse(adminChanged(vorher, vorher.copy(until = "2026-12-28T10:00:00Z")))
        // Rolle entzogen, zweiter Faktor eingerichtet, Rechte geändert: neu aufbauen
        assertTrue(adminChanged(vorher, vorher.copy(units = emptyList())))
        assertTrue(adminChanged(vorher, vorher.copy(twoFactor = true)))
        assertTrue(adminChanged(vorher, vorher.copy(units = listOf(kasse.copy(permissions = emptyList())))))
        assertTrue(adminChanged(null, vorher))
    }

    @Test
    fun zurueckInDerAppLaedtNurBeiAltemStandNeu() {
        // Stand zwei Minuten alt, App war im Hintergrund: neu laden
        assertTrue(standAlt(now = 200_000, standVon = 80_000, imHintergrundSeit = 150_000))
        // Stand jünger als eine Minute: nichts
        assertFalse(standAlt(now = 200_000, standVon = 150_000, imHintergrundSeit = 190_000))
        // Kein Wechsel aus dem Hintergrund (z. B. Drehen des Geräts): nichts
        assertFalse(standAlt(now = 200_000, standVon = 80_000, imHintergrundSeit = 0))
    }

    @Test
    fun kassenbuchJeBereichEinReiter() {
        val nurKasse = verwaltungReiter(listOf(Section.TASKS, Section.FINANCE), emptyList())
        assertEquals(listOf(REITER_START, "s:FINANCE"), nurKasse.map { it.key })
        assertEquals(listOf(Section.TASKS), nurKasse[0].sections)
        assertTrue(nurKasse[1].einzeln)
        val mitRechnungen = verwaltungReiter(listOf(Section.TASKS, Section.FINANCE, Section.BILLING, Section.PARTNERS), emptyList())
        assertEquals(listOf(REITER_START, "s:FINANCE", "s:BILLING", "s:PARTNERS"), mitRechnungen.map { it.key })
        assertEquals(listOf("Zu tun", "Kassenbuch", "Rechnungen", "Partner"), mitRechnungen.map { it.label })
        assertTrue(mitRechnungen.drop(1).all { it.einzeln })
    }

    @Test
    fun mehrBereicheWerdenGruppen() {
        val drei = verwaltungReiter(
            listOf(Section.TASKS, Section.EVENTS, Section.TODOS, Section.MEMBERS, Section.FINANCE, Section.BILLING),
            emptyList(),
        )
        assertEquals(listOf(REITER_START, "g:PLANUNG", "s:MEMBERS", "g:FINANZEN"), drei.map { it.key })
        // Gruppe mit genau einem Bereich öffnet ihn direkt
        assertTrue(drei[2].einzeln)
        assertEquals(listOf(Section.FINANCE, Section.BILLING), drei[3].sections)
    }

    @Test
    fun vierGruppenLetzteUnterMehr() {
        val alle = verwaltungReiter(Section.entries, emptyList())
        assertEquals(listOf(REITER_START, "g:PLANUNG", "g:VEREIN", REITER_MEHR), alle.map { it.key })
        assertEquals(MITTLERE_REITER + 1, alle.size)
        assertEquals(
            listOf(Section.MEETINGS, Section.BOOKINGS, Section.COMPETITIONS, Section.FINANCE, Section.BILLING, Section.PARTNERS).toSet(),
            alle.last().sections.toSet(),
        )
        // Jeder Bereich außer „Zu erledigen“ steht in genau einem Reiter
        assertEquals(Section.entries.size - 1, alle.drop(1).sumOf { it.sections.size })
    }

    @Test
    fun hauptmenuepunkteDerEinheit() {
        val menue = listOf(MenuGroup("geld", "Geld", listOf("finanzen")), MenuGroup("leute", "Leute", listOf("mitglieder", "termine")))
        val reiter = verwaltungReiter(
            listOf(Section.TASKS, Section.EVENTS, Section.MEMBERS, Section.APPLICATIONS, Section.FINANCE, Section.BILLING),
            menue,
        )
        assertEquals(listOf(REITER_START, "g:m:geld", "g:m:leute"), reiter.map { it.key })
        assertEquals(listOf("Zu tun", "Geld", "Leute"), reiter.map { it.label })
    }

    @Test
    fun gewaehlterReiterFaelltAufStartZurueck() {
        val reiter = verwaltungReiter(listOf(Section.TASKS, Section.FINANCE), emptyList())
        assertEquals("s:FINANCE", gewaehlterReiter(reiter, "s:FINANCE")?.key)
        // Einheit gewechselt, den Reiter gibt es dort nicht
        assertEquals(REITER_START, gewaehlterReiter(reiter, "s:BILLING")?.key)
    }

    @Test
    fun hinweisDerVerwaltungAusDemPush() {
        val m = PushMessage.parse("""{"v":1,"t":"admin","unit":7,"kind":"incoming_review","title":"Neue Eingangsrechnung","text":"Verein"}""")
        assertEquals("admin", m?.type)
        assertEquals(7, m?.unit)
        assertEquals("incoming_review", m?.kind)
    }
}

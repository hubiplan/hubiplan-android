package de.hubiplan.app

import de.hubiplan.app.data.AdminOverview
import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.data.json
import de.hubiplan.app.ui.nurVerwaltung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Konto nur mit Verwaltung: Die gemerkte Übersicht trägt den Start ohne Netz. */
class VerwaltungOhneNetzTest {
    @Test
    fun uebersichtLaesstSichMerkenUndWiederLesen() {
        val overview = AdminOverview(
            units = listOf(AdminUnit(1, "Förderverein Musterstadt", permissions = listOf("finance.view", "finance.edit"))),
            twoFactor = true,
            unlocked = true,
        )
        val gelesen = json.decodeFromString(AdminOverview.serializer(), json.encodeToString(AdminOverview.serializer(), overview))
        assertEquals(overview, gelesen)
        assertEquals(listOf("finance.view", "finance.edit"), gelesen.allUnits.single().permissions)
    }

    @Test
    fun gemerkterStandOhneZugangZeigtNurDieVerwaltung() {
        // Ohne Netz ist „Ich“ nicht geladen; der gemerkte Stand (kein Zugang) zählt wie geladen
        assertTrue(nurVerwaltung(meGeladen = true, zugaenge = 0, adminVisible = true))
        assertFalse(nurVerwaltung(meGeladen = false, zugaenge = 0, adminVisible = true))
        assertFalse(nurVerwaltung(meGeladen = true, zugaenge = 0, adminVisible = false))
    }
}

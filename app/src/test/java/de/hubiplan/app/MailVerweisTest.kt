package de.hubiplan.app

import de.hubiplan.app.logik.mailVerweis
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mail-Verweise aus Vereinsdaten: Die Angabe bleibt eine Adresse, mehr nicht. */
class MailVerweisTest {
    @Test
    fun adresseBleibtLesbar() {
        assertEquals("mailto:erika@example.org", mailVerweis(" erika@example.org "))
        assertEquals("mailto:erika+verein@example.org", mailVerweis("erika+verein@example.org"))
    }

    @Test
    fun vorgabenFuerBetreffUndTextWerdenKodiert() {
        assertEquals(
            "mailto:erika@example.org%3Fsubject%3DHallo%26body%3DText",
            mailVerweis("erika@example.org?subject=Hallo&body=Text"),
        )
        assertEquals("mailto:erika@example.org%2Cmax@example.org", mailVerweis("erika@example.org,max@example.org"))
        assertEquals("mailto:m%C3%BCller@example.org", mailVerweis("müller@example.org"))
    }
}

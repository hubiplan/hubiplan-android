package de.hubiplan.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Verwaltungsentwürfe überleben weder das Abmelden noch den Kontowechsel. */
class EntwurfsstandTest {
    private val entwurf = mapOf("quittung" to listOf<Any?>("Erika Beispiel"))

    @Test
    fun entwurfBleibtOhneAbmelden() {
        val speicher = ArbeitsspeicherEntwuerfe()
        speicher.merken(Entwurfsstand.nummer, entwurf)
        assertEquals(entwurf, speicher.lesen())
    }

    @Test
    fun verwerfenLeertDenSpeicher() {
        val speicher = ArbeitsspeicherEntwuerfe()
        speicher.merken(Entwurfsstand.nummer, entwurf)
        Entwurfsstand.verwerfen()
        assertNull(speicher.lesen())
        // Auch danach kommt der alte Entwurf nicht zurück
        assertNull(speicher.lesen())
    }

    @Test
    fun spaetGemerkterAlterEntwurfBleibtDraussen() {
        val speicher = ArbeitsspeicherEntwuerfe()
        val entstanden = Entwurfsstand.nummer
        Entwurfsstand.verwerfen()
        // Die Ansicht räumt erst nach dem Abmelden auf und will ihren Stand noch merken
        speicher.merken(entstanden, entwurf)
        assertNull(speicher.lesen())
    }

    @Test
    fun abmeldenUndKontowechselVerwerfen() {
        val vm = File("src/main/java/de/hubiplan/app/ui/AppViewModel.kt").readText()
        val abmelden = vm.substringAfter("fun logout()").substringBefore("\n    fun ")
        assertTrue("Entwurfsstand.verwerfen()" in abmelden)
        val wechsel = vm.substringAfter("private suspend fun switchTo(slot: Int)").substringBefore("\n    }")
        assertTrue("Entwurfsstand.verwerfen()" in wechsel)
    }
}

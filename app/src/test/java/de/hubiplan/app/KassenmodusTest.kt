package de.hubiplan.app

import de.hubiplan.app.logik.KassenOrt
import de.hubiplan.app.logik.KassenZurueck
import de.hubiplan.app.logik.Kassenmodus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kassenmodus am Fest (V9). Dieselben Fälle prüft die iOS-App in KassenmodusTests. */
class KassenmodusTest {
    @Test
    fun bleibtNurEntsperrtUndBeiDerAnsicht() {
        assertTrue(Kassenmodus.bleibtAn(KassenOrt.QUITTUNG, entsperrt = true, quittungOffen = true, einlassOffen = false))
        assertFalse(Kassenmodus.bleibtAn(KassenOrt.QUITTUNG, entsperrt = false, quittungOffen = true, einlassOffen = false))
        assertFalse(Kassenmodus.bleibtAn(KassenOrt.QUITTUNG, entsperrt = true, quittungOffen = false, einlassOffen = true))
        assertTrue(Kassenmodus.bleibtAn(KassenOrt.EINLASS, entsperrt = true, quittungOffen = false, einlassOffen = true))
        assertFalse(Kassenmodus.bleibtAn(KassenOrt.EINLASS, entsperrt = true, quittungOffen = true, einlassOffen = false))
        assertFalse(Kassenmodus.bleibtAn(null, entsperrt = true, quittungOffen = true, einlassOffen = true))
    }

    @Test
    fun ohneLeisteNurImKassenmodus() {
        assertTrue(Kassenmodus.zeigtLeiste(null))
        assertFalse(Kassenmodus.zeigtLeiste(KassenOrt.QUITTUNG))
        assertFalse(Kassenmodus.zeigtLeiste(KassenOrt.EINLASS))
    }

    @Test
    fun zurueckFuehrtNichtHinaus() {
        assertEquals(KassenZurueck.VERLASSEN, Kassenmodus.zurueck(null))
        assertEquals(KassenZurueck.NAECHSTE, Kassenmodus.zurueck(KassenOrt.QUITTUNG))
        assertEquals(KassenZurueck.BLEIBEN, Kassenmodus.zurueck(KassenOrt.EINLASS))
    }
}

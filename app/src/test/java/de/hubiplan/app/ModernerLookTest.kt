package de.hubiplan.app

import de.hubiplan.app.logik.BLACK
import de.hubiplan.app.logik.FLAECHE_TON_DUNKEL
import de.hubiplan.app.logik.FLAECHE_TON_HELL
import de.hubiplan.app.logik.NEUTRAL_DUNKEL
import de.hubiplan.app.logik.NEUTRAL_HELL
import de.hubiplan.app.logik.WHITE
import de.hubiplan.app.logik.contrast
import de.hubiplan.app.logik.mix
import de.hubiplan.app.logik.parseHexColor
import de.hubiplan.app.logik.vereinsFlaechen
import de.hubiplan.app.logik.withContrast
import de.hubiplan.app.ui.ANZEIGE_GROESSE
import de.hubiplan.app.ui.ANZEIGE_ZEILE
import de.hubiplan.app.ui.LEISTE_RAND
import de.hubiplan.app.ui.gruppenForm
import de.hubiplan.app.ui.startDatum
import de.hubiplan.app.ui.startGruss
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Moderner Look: Grund und Flächen in Tönen der Vereinsfarbe, lesbar bei jeder Vereinsfarbe. */
class ModernerLookTest {
    private val farben = listOf("#0e7c66", "#ffd700", "#e0a526", "#7fb3d5", "#4caf50", "#00a0e0", "#1f4e79", "#560000", "#8c1f2f", "#7b2cbf", "#000000", "#ffffff")

    @Test
    fun tonStimmtMitDerWerteDatei() {
        val werte = Json.parseToJsonElement(File("src/main/assets/design/werte.json").readText()).jsonObject
        val flaeche = werte.getValue("marke").jsonObject.getValue("flaeche").jsonObject
        assertEquals(flaeche.getValue("hell").jsonPrimitive.double, FLAECHE_TON_HELL.toDouble(), 0.0001)
        assertEquals(flaeche.getValue("dunkel").jsonPrimitive.double, FLAECHE_TON_DUNKEL.toDouble(), 0.0001)
        assertEquals(werte.getValue("leiste").jsonObject.getValue("rand").jsonPrimitive.int, LEISTE_RAND)
        val anzeige = werte.getValue("schrift").jsonObject.getValue("stufen").jsonObject.getValue("anzeige").jsonObject
        assertEquals(anzeige.getValue("groesse").jsonPrimitive.int, ANZEIGE_GROESSE)
        assertEquals(anzeige.getValue("zeile").jsonPrimitive.int, ANZEIGE_ZEILE)
    }

    @Test
    fun getoenteFlaechenBleibenLesbar() {
        for (hex in farben) {
            val primary = requireNotNull(parseHexColor(hex))
            for (dark in listOf(false, true)) {
                val n = vereinsFlaechen(if (dark) NEUTRAL_DUNKEL else NEUTRAL_HELL, primary, dark)
                for (f in n.flaechen) {
                    assertTrue("$hex $dark Schrift", contrast(n.onSurface, f) >= 4.5)
                    assertTrue("$hex $dark Nebenschrift", contrast(n.onSurfaceVariant, f) >= 4.5)
                    assertTrue("$hex $dark Rahmen", contrast(n.outline, f) >= 3.0)
                }
                // Vereinsfarbe als Schrift bleibt wie bisher auf jeder Fläche lesbar
                val ui = if (dark) withContrast(mix(primary, WHITE, 0.45f), n.flaechen, WHITE) else withContrast(primary, n.flaechen, BLACK)
                n.flaechen.forEach { assertTrue("$hex $dark Vereinsfarbe", contrast(ui, it) >= 4.5) }
            }
        }
    }

    @Test
    fun hellBleibenKartenWeissDunkelNieSchwarz() {
        val gruen = requireNotNull(parseHexColor("#0e7c66"))
        val hell = vereinsFlaechen(NEUTRAL_HELL, gruen, false)
        assertEquals(WHITE, hell.containerLowest)
        assertNotEquals(NEUTRAL_HELL.surface, hell.surface)
        val dunkel = vereinsFlaechen(NEUTRAL_DUNKEL, gruen, true)
        dunkel.flaechen.forEach { assertNotEquals(BLACK, it) }
        // Grün getönt: Grünanteil des Grunds über Rot
        assertTrue(((dunkel.surface shr 8) and 0xFF) > ((dunkel.surface shr 16) and 0xFF))
    }

    @Test
    fun startGruesstMitVornamenUndDatum() {
        assertEquals("Hallo Anna", startGruss(" Anna "))
        assertEquals("Hallo", startGruss(""))
        assertEquals("Samstag, 19. Dezember", startDatum(LocalDate.of(2026, 12, 19), english = false))
        assertEquals("Saturday, 19 December", startDatum(LocalDate.of(2026, 12, 19), english = true))
    }

    @Test
    fun gruppeAussenGrossInnenKlein() {
        // Eine Zeile allein: rundum groß; mehrere: nur oben die erste und unten die letzte
        val einzeln = gruppenForm(0, 1)
        val erste = gruppenForm(0, 3)
        val mitte = gruppenForm(1, 3)
        val letzte = gruppenForm(2, 3)
        assertEquals(einzeln.topStart, erste.topStart)
        assertEquals(einzeln.bottomEnd, letzte.bottomEnd)
        assertNotEquals(erste.topStart, erste.bottomStart)
        assertEquals(mitte.topStart, mitte.bottomEnd)
        assertNotEquals(mitte.topStart, erste.topStart)
    }
}

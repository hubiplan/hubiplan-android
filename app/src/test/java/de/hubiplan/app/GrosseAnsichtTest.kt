package de.hubiplan.app

import de.hubiplan.app.ui.GROSSE_ANSICHT_TEXT
import de.hubiplan.app.ui.GROSSE_ANSICHT_ZIEL
import de.hubiplan.app.ui.TEXT_GROESSE
import de.hubiplan.app.ui.schriftFaktor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * „Große Ansicht“ (V8): Text 17 statt 15 sp, zusätzlich zur Schriftgröße des Geräts, Tippziele 56 dp.
 * Dieselben Fälle prüft die iOS-App in GrosseAnsichtTests.
 */
class GrosseAnsichtTest {
    @Test
    fun ausLaesstDasGeraet() {
        assertEquals(1f, schriftFaktor(1f, false), 0f)
        assertEquals(1.3f, schriftFaktor(1.3f, false), 0f)
    }

    @Test
    fun anMachtTextSiebzehnStattFuenfzehn() {
        assertEquals(17f, TEXT_GROESSE * schriftFaktor(1f, true), 0.001f)
        assertEquals(1.3f * 17 / 15, schriftFaktor(1.3f, true), 0.001f)
    }

    @Test
    fun hoechstensZweiAberNieKleinerAlsDasGeraet() {
        assertEquals(2f, schriftFaktor(1.9f, true), 0f)
        assertEquals(2f, schriftFaktor(2f, true), 0f)
        assertEquals(2.2f, schriftFaktor(2.2f, true), 0f)
    }

    @Test
    fun werteWieInDerWerteDatei() {
        val schrift = Json.parseToJsonElement(File("src/main/assets/design/werte.json").readText()).jsonObject.getValue("schrift").jsonObject
        val gross = schrift.getValue("grosseAnsicht").jsonObject
        assertEquals(GROSSE_ANSICHT_TEXT, gross.getValue("text").jsonPrimitive.int)
        assertEquals(GROSSE_ANSICHT_ZIEL, gross.getValue("ziel").jsonPrimitive.int)
        assertEquals(TEXT_GROESSE, schrift.getValue("stufen").jsonObject.getValue("text").jsonObject.getValue("groesse").jsonPrimitive.int)
    }
}

package de.hubiplan.app

import androidx.compose.ui.unit.dp
import de.hubiplan.app.ui.TWO_PANE_MIN_WIDTH
import de.hubiplan.app.ui.detailAlsBlatt
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Details als Blatt (V10): auf dem Telefon liegt das Detail als hohes Blatt über der Liste, auf
 * breiten Bildschirmen bleibt es daneben. Die iOS-App zeigt dasselbe als `.sheet` mit Rastpunkten.
 */
class BlattTest {
    @Test
    fun blattNurAufSchmalenBildschirmen() {
        assertTrue(detailAlsBlatt(400.dp, blatt = true))
        assertFalse(detailAlsBlatt(TWO_PANE_MIN_WIDTH, blatt = true))
        assertFalse(detailAlsBlatt(1000.dp, blatt = true))
    }

    @Test
    fun ohneWunschKeinBlatt() {
        assertFalse(detailAlsBlatt(400.dp, blatt = false))
    }
}

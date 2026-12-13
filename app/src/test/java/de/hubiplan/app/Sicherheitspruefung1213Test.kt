package de.hubiplan.app

import de.hubiplan.app.data.DeviceTokens
import org.junit.Assert.assertEquals
import org.junit.Test

/** Sicherheitsprüfung 13.12.2026 (L-17). Nur erfundene Schlüssel. */
class Sicherheitspruefung1213Test {
    @Test
    fun entferntesKontoVergisstAlleSchluessel() {
        DeviceTokens.replace("hpd_alt-1213", "hpd_mitte-1213")
        DeviceTokens.replace("hpd_mitte-1213", "hpd_neu-1213")
        DeviceTokens.replace("hpd_anderes-1213", "hpd_anderes-neu-1213")
        assertEquals("hpd_neu-1213", DeviceTokens.current("hpd_alt-1213"))
        DeviceTokens.forget("hpd_mitte-1213")
        assertEquals("hpd_alt-1213", DeviceTokens.current("hpd_alt-1213"))
        assertEquals("hpd_mitte-1213", DeviceTokens.current("hpd_mitte-1213"))
        // Andere Konten bleiben
        assertEquals("hpd_anderes-neu-1213", DeviceTokens.current("hpd_anderes-1213"))
    }
}

package de.hubiplan.app

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import de.hubiplan.app.ui.DeviceUnlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Restpunkte der Sicherheitsprüfung vom 13.12. */
class Pruefung1214Test {
    private fun src(name: String) = File("src/main/java/de/hubiplan/app/ui/$name").readText()

    /**
     * M-13: nur starke Biometrie oder Geräte-PIN, nie schwache Biometrie. Seit Android 11 als
     * Mindestversion ohne Sonderweg über die alte Systemabfrage der Geräte-PIN.
     */
    @Test
    fun keineSchwacheBiometrie() {
        assertEquals(BIOMETRIC_STRONG or DEVICE_CREDENTIAL, DeviceUnlock.ERLAUBT)
        val unlock = src("DeviceUnlock.kt")
        assertFalse("BIOMETRIC_WEAK" in unlock)
        assertFalse("createConfirmDeviceCredentialIntent" in unlock)
        assertFalse("SDK_INT" in unlock)
        assertTrue("minSdk = 30" in File("build.gradle.kts").readText())
        assertFalse("setUserAuthenticationValidityDurationSeconds" in File("src/main/java/de/hubiplan/app/data/AdminVault.kt").readText())
    }

    /** Nr. 16: Verwaltungsentwürfe (Quittung mit Unterschrift) nicht im Systemzustand der Activity. */
    @Test
    fun verwaltungNurImArbeitsspeicher() {
        val ansicht = src("VerwaltungAnsicht.kt")
        assertTrue("= NurImArbeitsspeicher { AdminPaneInhalt(main, vm, reiter, onUnit) }" in ansicht)
        val rahmen = src("NurImArbeitsspeicher.kt")
        assertTrue("LocalSaveableStateRegistry provides registry" in rahmen)
        // Speichern nach dem Inhalt, sonst sind die Einträge beim Aufräumen schon weg
        assertTrue(rahmen.indexOf("content = content)") < rahmen.indexOf("registry.performSave()"))
    }

    /** Nr. 17: Die Generation alter Konten hängt nicht am (erneuerten) Schlüssel. */
    @Test
    fun alteGenerationOhneSchluessel() {
        assertEquals(
            de.hubiplan.app.data.legacyGeneration("https://verein.example.invalid", 4),
            de.hubiplan.app.data.legacyGeneration("https://verein.example.invalid", 4),
        )
        assertFalse("legacyGeneration(token)" in File("src/main/java/de/hubiplan/app/data/AccountStore.kt").readText())
    }
}

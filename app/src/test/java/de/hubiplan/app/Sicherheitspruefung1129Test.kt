package de.hubiplan.app

import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.DeviceTokens
import de.hubiplan.app.data.Passkeys
import de.hubiplan.app.data.apiOrigin
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sicherheitsprüfung 29.11.2026 (App-Teil); nur erfundene Adressen und Schlüssel. */
class Sicherheitspruefung1129Test {
    private fun optionen(rpId: String?, verpackt: Boolean = false): String {
        val innen = if (rpId == null) """{"challenge":"abc"}""" else """{"challenge":"abc","rpId":"$rpId"}"""
        return if (verpackt) """{"publicKey":$innen}""" else innen
    }

    @Test
    fun passkeyNurFuerDieVerbundeneInstanz() {
        Texte.setzeFuerTest("de", emptyMap())
        // AND-H01: gleiche Adresse oder Domain darüber
        Passkeys.checkRpId("https://verein.example.org", optionen("verein.example.org"))
        Passkeys.checkRpId("https://verein.example.org", optionen("example.org"))
        Passkeys.checkRpId("https://Verein.Example.org/", optionen("VEREIN.example.org", verpackt = true))
        // Fremde Instanz reicht die Aufgabe einer anderen durch: abbrechen
        for (falsch in listOf("anderer-verein.example.org", "beispiel.example", "org", "erein.example.org", "")) {
            assertThrows(ApiException::class.java) { Passkeys.checkRpId("https://verein.example.org", optionen(falsch)) }
        }
        assertThrows(ApiException::class.java) { Passkeys.checkRpId("https://verein.example.org", optionen(null)) }
        assertThrows(ApiException::class.java) { Passkeys.checkRpId("https://verein.example.org", "kein json") }
    }

    @Test
    fun ablehnungNachErneuertemGeraeteschluesselGehoertZumKonto() {
        // AND-M02: Das Objekt trägt noch den alten Schlüssel, gespeichert ist schon der neue
        val alt = "hpd_erfunden-alt-1129"
        val neu = "hpd_erfunden-neu-1129"
        val server = "https://verein.example.org"
        assertNotEquals(apiOrigin(server, alt), apiOrigin(server, neu))
        DeviceTokens.replace(alt, neu)
        assertEquals(apiOrigin(server, neu), apiOrigin(server, alt))
        // Anderer Server bleibt ein anderes Konto
        assertNotEquals(apiOrigin("https://andere.example.org", alt), apiOrigin(server, neu))
    }

    private fun quelle(pfad: String) = File("src/main/java/de/hubiplan/app/$pfad").readText()

    @Test
    fun standUndPultSperrenDieVerwaltung() {
        // AND-H02: Beim Öffnen sofort sperren, Tippen dort verlängert nicht, keine Frist für Kamera
        val vm = quelle("ui/AppViewModel.kt")
        val stand = vm.substringAfter("fun openStand(").substringBefore("fun closeStand")
        val pult = vm.substringAfter("fun openPult(").substringBefore("fun closePult")
        assertTrue(stand.contains("verwaltung.lockNow()"))
        assertTrue(pult.contains("verwaltung.lockNow()"))
        assertTrue(quelle("MainActivity.kt").contains("vm.userInteracted()"))
        assertFalse(quelle("ui/StandAnsicht.kt").contains("AdminAway.allow"))
    }

    @Test
    fun neuVerbindenRaeumtDasAlteKontoAuf() {
        // AND-H03: dieselbe Instanz neu verbunden
        val vm = quelle("ui/AppViewModel.kt")
        val run = vm.substringAfter("private fun run(server: String").substringBefore("target.save(server, paired")
        assertTrue(run.contains("Kontobereinigung.local(context, old, byServer = true)"))
        assertTrue(run.contains("resetAdmin()"))
        val danach = vm.substringAfter("target.save(server, paired").substringBefore("LocalAccountData.adopt")
        assertTrue(danach.contains("Kontobereinigung.webData("))
    }

    @Test
    fun hintergrundNotenSchreibenNurFuerVerbundenesKonto() {
        // AND-L01: jedes Schreiben des Hintergrund-Abgleichs über ifCurrent
        val worker = File("src/main/java/de/hubiplan/app/sync/SyncWorker.kt").readText()
        assertTrue(worker.contains("NotenSync(api, notes, id, writeIf)"))
        assertTrue(worker.contains("store.ifCurrent(account) { write() }"))
        val sync = quelle("data/NotenSync.kt")
        assertFalse(sync.contains("\n        withContext(Dispatchers.IO) { runCatching { store.save("))
    }

    @Test
    fun abmeldenLoeschtExport() {
        // AND-L02: Klartext-Export nicht bis zum nächsten Aufräumen
        val daten = quelle("data/LocalAccountData.kt")
        val forget = daten.substringAfter("private fun forgetShared(").substringBefore("\n    }")
        assertTrue(forget.contains("File(context.cacheDir, EXPORT).deleteRecursively()"))
    }
}

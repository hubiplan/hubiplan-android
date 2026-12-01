package de.hubiplan.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Schichten der App: Daten, Abgleich und Logik kennen die Oberfläche nicht. Was ohne Oberfläche
 * auskommt (Formate, Rechte, Abläufe mit Netz und Speicher), liegt außerhalb von `ui` und lässt
 * sich ohne Gerät prüfen. Die Richtung ist: ui → logik → data.
 */
class PaketgrenzenTest {
    private val wurzel = File("src/main/java/de/hubiplan/app")
    private val ohneOberflaeche = listOf("data", "sync", "push", "calendar", "photo", "shortcut", "logik")

    private fun importe(paket: String): List<Pair<String, String>> =
        File(wurzel, paket).walkTopDown().filter { it.extension == "kt" }.flatMap { datei ->
            datei.readLines().filter { it.startsWith("import ") }.map { "$paket/${datei.name}" to it.removePrefix("import ").trim() }
        }.toList()

    @Test
    fun allePaketeSindDa() {
        for (paket in ohneOberflaeche) assertTrue(paket, File(wurzel, paket).isDirectory)
    }

    @Test
    fun ohneOberflaecheHeisstOhneUiUndOhneCompose() {
        val gefunden = ohneOberflaeche.flatMap { importe(it) }
            .filter { (_, ziel) -> ziel.startsWith("de.hubiplan.app.ui") || ziel.startsWith("androidx.compose") }
            .map { (datei, ziel) -> "$datei -> $ziel" }
        assertEquals("Diese Dateien gehören nach ui, oder das Gebrauchte gehört nach logik:", emptyList<String>(), gefunden)
    }

    @Test
    fun datenKennenDieLogikNicht() {
        val gefunden = importe("data").filter { (_, ziel) -> ziel.startsWith("de.hubiplan.app.logik") }
            .map { (datei, ziel) -> "$datei -> $ziel" }
        assertEquals(emptyList<String>(), gefunden)
    }
}

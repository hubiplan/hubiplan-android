package de.hubiplan.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Testdateien heißen nach Bereich oder Ablauf (`AuslagenTest`), nicht nach der Prüfung, aus der
 * sie stammen (`UxAudit0811bTest`): Wer die Tests eines Bereichs sucht, findet sie sonst nicht,
 * und die Testlisten von Android und iOS lassen sich nicht vergleichen. Die Prüfkennung steht
 * als Kommentar im Test. Der Bestand unten darf nur schrumpfen.
 */
class TestnamenTest {
    private val wurzel = File("src/test/java")
    private val pruefname = Regex("audit|fachfrage|(?<![0-9])[0-9]{4}(?![0-9])", RegexOption.IGNORE_CASE)

    private val gefunden =
        wurzel.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && pruefname.containsMatchIn(it.name) }
            .map { it.relativeTo(wurzel).invariantSeparatorsPath }
            .toSortedSet()

    @Test
    fun neueTestsHeissenNachIhremThema() {
        assertEquals("Nach dem Thema benennen, nicht nach Prüfung oder Datum", emptySet<String>(), gefunden - BESTAND)
    }

    @Test
    fun umbenannteSindAusDemBestandGestrichen() {
        assertEquals("Aus BESTAND streichen", emptySet<String>(), BESTAND - gefunden)
    }

    private companion object {
        val BESTAND = setOf(
            "de/hubiplan/app/Audit0211Test.kt",
            "de/hubiplan/app/Audit3110bTest.kt",
            "de/hubiplan/app/Gesamtaudit0111Test.kt",
            "de/hubiplan/app/Gesamtaudit0311Test.kt",
            "de/hubiplan/app/Gesamtaudit1111Test.kt",
            "de/hubiplan/app/Gesamtaudit1119Test.kt",
            "de/hubiplan/app/Pruefung1214Test.kt",
            "de/hubiplan/app/Sicherheitspruefung1126Test.kt",
            "de/hubiplan/app/Sicherheitspruefung1129Test.kt",
            "de/hubiplan/app/Sicherheitspruefung1213Test.kt",
            "de/hubiplan/app/UxAudit0511Test.kt",
            "de/hubiplan/app/UxAudit0811Test.kt",
            "de/hubiplan/app/UxAudit0811bTest.kt",
            "de/hubiplan/app/UxAudit0811cTest.kt",
            "de/hubiplan/app/UxAudit1116FarbenFormulareTest.kt",
            "de/hubiplan/app/UxAudit1116Test.kt",
            "de/hubiplan/app/UxAudit1116bTest.kt",
            "de/hubiplan/app/UxAudit1116cTest.kt",
            "de/hubiplan/app/UxAudit1118Test.kt",
            "de/hubiplan/app/UxAudit3110Test.kt",
        )
    }
}

package de.hubiplan.app

import de.hubiplan.app.data.chooseSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Platzwahl beim Verbinden: je Instanz genau ein Platz (Sicherheitsprüfung 01.12.2026, AND-H1). */
class KontoplatzTest {
    private val a = "https://verein.example.de"
    private val b = "https://kapelle.example.org"

    @Test fun sameServerKeepsItsSlotEvenBehindAnEmptyOne() {
        // Platz 0 ist nach einer Abmeldung leer, die Instanz liegt auf Platz 1
        assertEquals(1, chooseSlot(listOf(0 to null, 1 to b), b))
    }

    @Test fun newServerTakesFirstEmptySlot() {
        assertEquals(0, chooseSlot(listOf(0 to null, 1 to b), a))
        assertEquals(2, chooseSlot(listOf(0 to a, 1 to b, 2 to null), "https://dritter.example.net"))
    }

    @Test fun noFreeSlotMeansNewSlot() {
        assertNull(chooseSlot(listOf(0 to a, 1 to b), "https://dritter.example.net"))
        assertNull(chooseSlot(emptyList(), a))
    }
}

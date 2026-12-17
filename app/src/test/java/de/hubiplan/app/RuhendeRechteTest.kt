package de.hubiplan.app

import de.hubiplan.app.data.AdminOverview
import de.hubiplan.app.data.json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * UI-/UX-Prüfung 17.12.2026, S4: Ruhen alle Verwaltungsrechte, weil der zweite Faktor fehlt,
 * bleibt der Reiter „Verwaltung“ und nennt den Grund (wie die iOS-App).
 */
class RuhendeRechteTest {
    private fun lesen(text: String) = json.decodeFromString(AdminOverview.serializer(), text)

    @Test
    fun aeltererServerOhneAngabe() {
        val overview = lesen("{}")
        assertFalse(overview.rightsPaused)
        assertFalse(overview.zeigtVerwaltung)
    }

    @Test
    fun ruhendeRechteZeigenDenReiter() {
        val ruhend = lesen("""{"units":[],"departments":[],"two_factor":false,"rights_paused":true}""")
        assertTrue(ruhend.zeigtVerwaltung)
        assertTrue(ruhend.nurRuhend)
        val teils = lesen("""{"units":[{"id":1,"name":"Verein","type":"club","permissions":["events.edit"]}],"rights_paused":true}""")
        assertTrue(teils.zeigtVerwaltung)
        assertFalse(teils.nurRuhend)
    }
}

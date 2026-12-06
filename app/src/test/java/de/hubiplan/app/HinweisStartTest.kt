package de.hubiplan.app

import de.hubiplan.app.sync.Notifications
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sicherheitsprüfung 06.12.2026, L-06: Sprünge aus Hinweisen nur mit dem Wert dieser Installation. */
class HinweisStartTest {
    @Test
    fun nurDerEigeneWertZaehlt() {
        val eigen = "0123456789abcdef0123456789abcdef"
        assertTrue(Notifications.fromOwnNotification(eigen, eigen))
        assertFalse(Notifications.fromOwnNotification(null, eigen))
        assertFalse(Notifications.fromOwnNotification("", eigen))
        assertFalse(Notifications.fromOwnNotification("0123456789abcdef0123456789abcdee", eigen))
    }
}

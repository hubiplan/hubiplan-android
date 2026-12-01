package de.hubiplan.app

import de.hubiplan.app.data.AdminDepartment
import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.logik.canEditDeptMembers
import de.hubiplan.app.logik.canEditPhotos
import de.hubiplan.app.logik.showsEvents
import de.hubiplan.app.logik.showsMembers
import de.hubiplan.app.logik.showsPartners
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rechte als Bereiche mit Stufen (HUBIplan ab November 2026). */
class RechteTest {
    @Test
    fun termineNurMitLesen() {
        assertTrue(showsEvents(AdminUnit(1, "Verein", permissions = listOf("events.view"))))
        assertFalse(showsEvents(AdminUnit(1, "Verein", permissions = listOf("finance.view"))))
    }

    @Test
    fun zugMitglieder() {
        val mit = AdminDepartment(3, "1. Zug", permissions = listOf("members.view")).asUnit()
        assertTrue(showsMembers(mit))
        val ohne = AdminDepartment(3, "1. Zug", permissions = listOf("events.edit")).asUnit()
        assertFalse(showsMembers(ohne))
    }

    @Test
    fun bearbeiten() {
        assertTrue(canEditPhotos(listOf("photos.edit")))
        assertFalse(canEditPhotos(listOf("photos.view")))
        assertTrue(canEditDeptMembers(listOf("members.edit")))
        assertFalse(canEditDeptMembers(listOf("members.view")))
    }

    @Test
    fun geschaeftspartnerNurMitEigenemRecht() {
        assertTrue(showsPartners(AdminUnit(1, "Verein", permissions = listOf("partners.view"))))
        // Kasse allein zeigt den Bereich nicht
        assertFalse(showsPartners(AdminUnit(1, "Verein", permissions = listOf("finance.view"))))
        assertFalse(showsPartners(AdminUnit(1, "Verein", permissions = listOf("events.view"))))
        val zug = AdminDepartment(3, "1. Zug", permissions = listOf("partners.view")).asUnit()
        assertFalse(showsPartners(zug))
    }
}

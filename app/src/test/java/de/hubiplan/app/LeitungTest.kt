package de.hubiplan.app

import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.data.CourseParticipant
import de.hubiplan.app.data.LeadingEntry
import de.hubiplan.app.data.LedCourse
import de.hubiplan.app.data.LedCourseRow
import de.hubiplan.app.data.Me
import de.hubiplan.app.data.StaffItem
import de.hubiplan.app.logik.showsStaff
import de.hubiplan.app.ui.LeitungBereich
import de.hubiplan.app.ui.kursZeile
import de.hubiplan.app.ui.leitungBereiche
import de.hubiplan.app.ui.staffLine
import de.hubiplan.app.ui.staffPeriod
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** „Meine Leitung“ und Mitarbeitende nachsehen; dieselben Fälle in der iOS-App (LeitungTests). Erfundene Personen. */
class LeitungTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun mitarbeitendeOhneMitgliederbereich() {
        val me = json.decodeFromString<Me>(
            """{"user":{"email":"petra.beispiel@example.org","display":"Petra Beispiel"},
             "device":{"id":1,"name":"Telefon"},"portal":[],
             "leading":[{"kind":"staff","id":7,"org_id":1,"org_name":"SV Musterstadt","activity":"Übungsleiterin",
              "base":"/api/leading/7/","areas":["helpers","training","unbekannt"]}]}""",
        )
        val e = me.leading.single()
        assertEquals("/api/leading/7/", e.base)
        assertEquals("SV Musterstadt · Übungsleiterin", e.title)
        // Feste Reihenfolge; was die App nicht kennt, fällt weg
        assertEquals(listOf(LeitungBereich.TRAINING, LeitungBereich.DIENSTE), leitungBereiche(e))
    }

    @Test
    fun mitgliedLeitetUeberSeinenZugang() {
        val e = LeadingEntry("member", 3, "SV Musterstadt", areas = listOf("courses"))
        assertEquals("/api/portal/3/", e.base)
        assertEquals("SV Musterstadt", e.title)
    }

    @Test
    fun aeltererServerSendetKeineLeitung() {
        val me = json.decodeFromString<Me>("""{"user":{"email":"a@example.org","display":"A"},"device":{"id":1,"name":"Telefon"},"portal":[]}""")
        assertTrue(me.leading.isEmpty())
    }

    @Test
    fun anwesenheitErsetztDenKurstag() {
        val kurs = LedCourse(
            event = 1,
            days = listOf("2027-01-05", "2027-01-12"),
            today = "2027-01-05",
            dateToday = "2027-01-06",
            participants = listOf(
                CourseParticipant(1, "Gerd Gast", listOf("2027-01-05")),
                CourseParticipant(2, "Mia Muster"),
            ),
        )
        assertEquals("2027-01-05", kurs.startDay)
        assertEquals(listOf(1, 2), kurs.presentOn("2027-01-05", 2, true))
        assertEquals(emptyList<Int>(), kurs.presentOn("2027-01-05", 1, false))
        assertFalse(kurs.isFuture("2027-01-05"))
        assertTrue(kurs.isFuture("2027-01-12"))
        assertEquals("2027-01-05", kurs.copy(today = null).startDay)
        assertEquals("", LedCourse().startDay)
    }

    @Test
    fun kurszeile() {
        assertEquals("nächster Kurstag 05.01.2027 · Vereinsheim", kursZeile(LedCourseRow(1, "Yoga", "Vereinsheim", "2027-01-05")))
        assertEquals("alle Kurstage vorbei", kursZeile(LedCourseRow(1, "Yoga")))
    }

    @Test
    fun mitarbeitendeNachsehen() {
        val petra = StaffItem(1, "Petra Beispiel", "Übungsleiterin", validFrom = "2026-03-01", active = true)
        assertTrue(petra.matches(""))
        assertTrue(petra.matches("übungs petra"))
        assertFalse(petra.matches("Hausmeister"))
        assertEquals("seit 01.03.2026", staffPeriod(petra))
        assertEquals("Übungsleiterin", staffLine(petra))
        assertEquals("bis 31.12.2027", staffPeriod(petra.copy(validUntil = "2027-12-31")))
        val frueher = petra.copy(validUntil = "2025-12-31", active = false, ended = true)
        assertEquals("Übungsleiterin · beendet am 31.12.2025", staffLine(frueher))
    }

    @Test
    fun bereichMitarbeitendeNurMitModulUndRecht() {
        val verein = AdminUnit(1, "Verein", permissions = listOf("roles.view"), modules = listOf("staff"))
        assertTrue(showsStaff(verein))
        assertFalse(showsStaff(verein.copy(modules = emptyList())))
        assertFalse(showsStaff(verein.copy(permissions = listOf("members.view"))))
        assertFalse(showsStaff(verein.copy(scope = "d")))
    }
}

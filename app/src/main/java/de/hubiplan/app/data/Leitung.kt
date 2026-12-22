package de.hubiplan.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * „Meine Leitung“ (`leading` in GET /api/app/v1/me/, Beschreibung in hubiplan/docs/app.md): was das
 * Konto selbst leitet. Mitarbeitende ohne Mitgliedschaft haben keinen Mitgliederbereich und
 * erreichen ihre Trainings, Kurse, Mannschaften und Dienste nur hierüber; Mitglieder sehen
 * Trainings und Kurse. Ältere Server senden das Feld nicht.
 */
@Serializable
data class LeadingEntry(
    /** staff: Beschäftigung, member: Zugang zum Mitgliederbereich */
    val kind: String = "",
    val id: Int,
    @SerialName("org_name") val orgName: String = "",
    val activity: String = "",
    /** training, courses, teams, helpers; unbekannte Bereiche übergeht die App */
    val areas: List<String> = emptyList(),
) {
    val key: String get() = "$kind:$id"

    /** Anfang der Adressen; selbst gebildet, damit die App nur bekannte Pfade abruft. */
    val base: String get() = if (kind == STAFF) "/api/leading/$id/" else "/api/portal/$id/"

    /** „Schützenverein Musterstadt · Übungsleiterin“ */
    val title: String get() = listOf(orgName, activity).filter { it.isNotBlank() }.joinToString(" · ")

    companion object {
        const val STAFF = "staff"
    }
}

/** Kurse, die das Konto leitet (GET …/courses/). */
@Serializable
data class LedCourses(val courses: List<LedCourseRow> = emptyList())

@Serializable
data class LedCourseRow(
    val event: Int,
    val title: String = "",
    val location: String = "",
    @SerialName("next_day") val nextDay: String? = null,
    val days: Int = 0,
)

/** Teilnehmende eines Kurses mit Anwesenheit je Kurstag (GET, PUT …/courses/<Termin>/). */
@Serializable
data class LedCourse(
    val event: Int = 0,
    val title: String = "",
    @SerialName("can_edit") val canEdit: Boolean = false,
    /** Kurstage als ISO-Daten, aufsteigend */
    val days: List<String> = emptyList(),
    /** laufender oder letzter Kurstag; null, solange keiner war */
    val today: String? = null,
    @SerialName("date_today") val dateToday: String = "",
    val participants: List<CourseParticipant> = emptyList(),
) {
    /** Kurstag, mit dem die Ansicht beginnt */
    val startDay: String get() = today ?: days.firstOrNull() ?: ""

    /** Anwesende am [day], wenn sich [id] auf [present] ändert (der Server ersetzt den ganzen Tag) */
    fun presentOn(day: String, id: Int, present: Boolean): List<Int> =
        participants.filter { if (it.id == id) present else day in it.attended }.map { it.id }

    /** Anwesenheit gibt es erst am Kurstag */
    fun isFuture(day: String): Boolean = day > dateToday
}

@Serializable
data class CourseParticipant(
    val id: Int,
    val name: String = "",
    val attended: List<String> = emptyList(),
    /** Zahl der Kurstage, an denen die Person da war */
    val count: Int = 0,
)

/** Eigene Dienste einer Beschäftigung (GET /api/leading/<Beschäftigung>/helpers/). */
@Serializable
data class LedDuties(val mine: List<MyShift> = emptyList())

/** Mitarbeitende der Einheit (GET …/staff/), in der App nur zum Nachsehen. */
@Serializable
data class StaffList(val employments: List<StaffItem> = emptyList())

@Serializable
data class StaffItem(
    val id: Int,
    val name: String = "",
    val activity: String = "",
    @SerialName("kind_label") val kindLabel: String = "",
    val email: String = "",
    val phone: String = "",
    @SerialName("valid_from") val validFrom: String? = null,
    @SerialName("valid_until") val validUntil: String? = null,
    val active: Boolean = false,
    val ended: Boolean = false,
    val roles: List<StaffRole> = emptyList(),
) {
    /** Suche nach Name und Tätigkeit: alle Wörter müssen vorkommen */
    fun matches(search: String): Boolean {
        val hay = "$name $activity".lowercase()
        return search.trim().lowercase().split(Regex("\\s+")).all { it in hay }
    }
}

@Serializable
data class StaffRole(val name: String = "")

package de.hubiplan.app.logik

import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.data.canReadTodos

// Rechte der Verwaltung in der App. HUBIplan hat je Bereich die Stufen „lesen“
// (<bereich>.view) und „bearbeiten“ (<bereich>.edit), auch in Untereinheiten
// (hubiplan docs/berechtigungen.md).

const val EVENTS_VIEW = "events.view"
const val EVENTS_EDIT = "events.edit"
const val PHOTOS_EDIT = "photos.edit"
const val MEMBERS_EDIT = "members.edit"
const val FINANCE_VIEW = "finance.view"
const val FINANCE_EDIT = "finance.edit"
const val BILLING_VIEW = "billing.view"
const val BILLING_EDIT = "billing.edit"

fun showsTodos(unit: AdminUnit): Boolean = canReadTodos(unit.permissions)
/** Bereich „Mitglieder“ zeigen: mindestens lesen. */
fun showsMembers(unit: AdminUnit): Boolean = unit.permissions.any { it.startsWith("members.") }

/** Bereich „Termine“ zeigen: mindestens lesen. */
fun showsEvents(unit: AdminUnit): Boolean =
    EVENTS_VIEW in unit.permissions || EVENTS_EDIT in unit.permissions

/** Fotos ändern: „bearbeiten“ im Bereich Fotos. */
fun canEditPhotos(permissions: List<String>): Boolean = PHOTOS_EDIT in permissions

/** Kontaktdaten im Zug ändern: Mitglieder „bearbeiten“. */
fun canEditDeptMembers(permissions: List<String>): Boolean = MEMBERS_EDIT in permissions

// Wettbewerbe (Schießen in der App): Standmodus mit „Ergebnisse erfassen“ (results.edit) oder
// „Wettbewerbe verwalten“ (competitions.edit)
private val COMPETITION_RIGHTS = setOf("competitions.edit", "results.edit")

/** Bereich „Wettbewerbe“: Modul an (Server ab 08.11.2026 melden Module) und Recht zum Erfassen. */
fun showsCompetitions(unit: AdminUnit): Boolean =
    !unit.isDepartment && "competitions" in unit.modules && unit.permissions.any { it in COMPETITION_RIGHTS }

// Geschäftspartner (hubiplan konzepte/geschaeftspartner.md): nur Server mit Geschäftspartnern
// melden partners.view/.edit (Kasse und Beiträge bekommen es dort per Migration dazu); so zeigt
// die App den Bereich bei älteren Servern nicht
private val PARTNER_RIGHTS = setOf("partners.view", "partners.edit")

/** Bereich „Geschäftspartner“: nur in der Einheit selbst, mit Recht auf Geschäftspartner. */
fun showsPartners(unit: AdminUnit): Boolean =
    !unit.isDepartment && unit.permissions.any { it in PARTNER_RIGHTS }

/** Bereich „Qualifikationen“: Modul an, Mitglieder lesen, nur in der Einheit selbst. */
fun showsQualifications(unit: AdminUnit): Boolean =
    !unit.isDepartment && "qualifications" in unit.modules && unit.permissions.any { it.startsWith("members.") }

private val ROLE_RIGHTS = setOf("roles.view", "roles.edit")

/** Bereich „Mitarbeitende“ (nur nachsehen): Modul an und „Rollen und Rechte sehen“, nur in der Einheit selbst. */
fun showsStaff(unit: AdminUnit): Boolean =
    !unit.isDepartment && "staff" in unit.modules && unit.permissions.any { it in ROLE_RIGHTS }

private val OBLIGATION_RIGHTS = setOf("obligations.view", "obligations.edit")

/** Bereich „Fristen“ (Fristenkalender): Modul an und Recht zum Lesen, nur Verein oder Dachverband. */
fun showsObligations(unit: AdminUnit): Boolean =
    !unit.isDepartment && "obligations" in unit.modules && unit.permissions.any { it in OBLIGATION_RIGHTS }

/** Bereich „Beitrittsanträge“: Verein mit Mitgliederverwaltung und Recht zum Lesen der Mitglieder. */
fun showsApplications(unit: AdminUnit): Boolean =
    !unit.isDepartment && "members" in unit.modules && unit.permissions.any { it.startsWith("members.") }

/** Bereich „Belegung freigeben“: Modul Belegung an und Recht zum Freigeben. */
fun showsBookings(unit: AdminUnit): Boolean = "bookings" in unit.modules && "bookings.edit" in unit.permissions

/** Bereich „Versammlung leiten“: Modul Versammlungen an und Recht zum Bearbeiten. */
fun showsMeetings(unit: AdminUnit): Boolean = "meetings" in unit.modules && "meetings.edit" in unit.permissions

/** Anwesenheit und Einlass brauchen zusätzlich das Recht, Mitglieder zu lesen. */
fun canMeetingAttendance(unit: AdminUnit): Boolean = unit.permissions.any { it.startsWith("members.") }

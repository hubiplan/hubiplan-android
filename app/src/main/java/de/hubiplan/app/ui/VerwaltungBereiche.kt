package de.hubiplan.app.ui

import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.data.MenuGroup
import de.hubiplan.app.tr
import de.hubiplan.app.logik.BILLING_EDIT
import de.hubiplan.app.logik.BILLING_VIEW
import de.hubiplan.app.logik.FINANCE_EDIT
import de.hubiplan.app.logik.FINANCE_VIEW
import de.hubiplan.app.logik.showsApplications
import de.hubiplan.app.logik.showsBookings
import de.hubiplan.app.logik.showsCompetitions
import de.hubiplan.app.logik.showsEvents
import de.hubiplan.app.logik.showsMeetings
import de.hubiplan.app.logik.showsMembers
import de.hubiplan.app.logik.showsObligations
import de.hubiplan.app.logik.showsPartners
import de.hubiplan.app.logik.showsQualifications
import de.hubiplan.app.logik.showsStaff
import de.hubiplan.app.logik.showsTodos

/**
 * Untertitel von „Zu erledigen“: Datenänderungen, Fotos und Termine nennt er nur, wenn die
 * Einheit Mitglieder oder Termine verwaltet (nicht im reinen Kassenbuch).
 */
internal fun tasksHint(sections: List<Section>): String =
    if (Section.MEMBERS in sections || Section.EVENTS in sections) Section.TASKS.hint else tr("Was in der Verwaltung auf dich wartet")

/**
 * Bereiche der Verwaltung. Sie stehen untereinander in einer Startliste statt als waagerecht
 * scrollende Filterchips (UX-Audit 05.11. A-03); „Zu erledigen“ hebt sich von „Aufgaben“ ab (Begriff wie auf der Web-Startseite).
 */
// Übersetzt beim Anzeigen (AND-11)
internal enum class Section(private val labelText: () -> String, private val hintText: () -> String) {
    TASKS({ tr("Zu erledigen") }, { tr("Datenänderungen, Fotos und Termine, die auf dich warten") }),
    // „Aufgaben verteilen“: der Reiter „Aufgaben“ zeigt die eigenen (UX-Audit 08.11. A-04)
    TODOS({ tr("Aufgaben verteilen") }, { tr("Aufgaben anlegen, verteilen und erledigen") }),
    MEMBERS({ tr("Mitglieder") }, { tr("Suchen, anrufen, Mitgliedsakte öffnen") }),
    // Name wie der Menüpunkt im Browser, die Handlung steht darunter (UI-/UX-Audit 17.12.2026, M-03)
    APPLICATIONS({ tr("Mitgliedsanträge") }, { tr("Anträge prüfen, zustimmen, aufnehmen oder ablehnen") }),
    BOOKINGS({ tr("Belegung") }, { tr("Anfragen für Räume, Stand und Material freigeben") }),
    MEETINGS({ tr("Versammlungen") }, { tr("Versammlung leiten: Anwesenheit, Anmeldung per QR-Code, Abstimmungen") }),
    EVENTS({ tr("Termine") }, { tr("Termine anlegen, Zu- und Absagen eintragen") }),
    FINANCE({ tr("Kassenbuch") }, { tr("Buchungen und Quittungen") }),
    BILLING({ tr("Rechnungen") }, { tr("Offene und bezahlte Rechnungen der Mitglieder") }),
    OCCASIONS({ tr("Jubiläen und Geburtstage") }, { tr("Geburtstage und Jubiläen der nächsten Wochen") }),
    COMPETITIONS({ tr("Wettbewerbe") }, { tr("Ergebnisse am Stand erfassen, auch ohne Empfang") }),
    PARTNERS({ tr("Geschäftspartner") }, { tr("Lieferanten, Sponsoren und Ansprechpartner nachschlagen") }),
    QUALIFICATIONS({ tr("Qualifikationen") }, { tr("Nachweise, die bald ablaufen") }),
    STAFF({ tr("Mitarbeitende") }, { tr("Tätigkeit, Rufnummer und E-Mail nachschlagen") }),
    OBLIGATIONS({ tr("Fristenkalender") }, { tr("Vereinspflichten mit Frist und Zuständigkeit") });

    val label: String get() = labelText()
    val hint: String get() = hintText()
}

/**
 * Bereiche je nach Rechten; Untereinheiten (Zugführung) haben Aufgaben, Mitglieder und Termine,
 * aber keine gemeinsame Liste offener Punkte. Die Reihenfolge folgt den Gruppen des Hauptmenüs im
 * Browser (Planung, Verein, Vereinsleben, Finanzen), damit sich beide gleich lesen. Liefert der
 * Server eigene Gruppen, gelten diese; die Gruppen hier sind nur der Rückfall.
 */
internal fun sectionsFor(unit: AdminUnit): List<Section> {
    val p = unit.permissions
    if (unit.isDepartment) {
        return listOfNotNull(
            Section.EVENTS.takeIf { showsEvents(unit) },
            Section.TODOS.takeIf { showsTodos(unit) },
            Section.MEMBERS.takeIf { showsMembers(unit) },
            Section.MEETINGS.takeIf { showsMeetings(unit) },
            Section.BOOKINGS.takeIf { showsBookings(unit) },
        )
    }
    val members = showsMembers(unit)
    return listOfNotNull(
        Section.TASKS,
        // Planung
        Section.EVENTS.takeIf { showsEvents(unit) },
        Section.TODOS.takeIf { showsTodos(unit) },
        Section.OBLIGATIONS.takeIf { showsObligations(unit) },
        // Verein
        Section.MEMBERS.takeIf { members },
        Section.APPLICATIONS.takeIf { showsApplications(unit) },
        Section.OCCASIONS.takeIf { members },
        Section.QUALIFICATIONS.takeIf { showsQualifications(unit) },
        Section.STAFF.takeIf { showsStaff(unit) },
        // Vereinsleben
        Section.MEETINGS.takeIf { showsMeetings(unit) },
        Section.BOOKINGS.takeIf { showsBookings(unit) },
        Section.COMPETITIONS.takeIf { showsCompetitions(unit) },
        // Finanzen: Geschäftspartner gleich nach Kasse und Rechnungen
        Section.FINANCE.takeIf { FINANCE_VIEW in p || FINANCE_EDIT in p },
        Section.BILLING.takeIf { BILLING_VIEW in p || BILLING_EDIT in p },
        Section.PARTNERS.takeIf { showsPartners(unit) },
    )
}

/** Gruppen der Startliste, wie die Gruppen des Hauptmenüs im Browser (Gestaltung „Frisch mobil“). */
internal enum class VerwaltungGruppe(private val labelText: () -> String) {
    PLANUNG({ tr("Planung") }),
    VEREIN({ tr("Verein") }),
    VEREINSLEBEN({ tr("Vereinsleben") }),
    FINANZEN({ tr("Finanzen") });

    val label: String get() = labelText()
}

/** Gruppe eines Bereichs; null: „Zu erledigen“ steht für sich über den Gruppen. */
internal fun sectionGroup(s: Section): VerwaltungGruppe? = when (s) {
    Section.TASKS -> null
    Section.EVENTS, Section.TODOS, Section.OBLIGATIONS -> VerwaltungGruppe.PLANUNG
    Section.MEMBERS, Section.APPLICATIONS, Section.OCCASIONS, Section.QUALIFICATIONS, Section.STAFF -> VerwaltungGruppe.VEREIN
    Section.MEETINGS, Section.BOOKINGS, Section.COMPETITIONS -> VerwaltungGruppe.VEREINSLEBEN
    Section.FINANCE, Section.BILLING, Section.PARTNERS -> VerwaltungGruppe.FINANZEN
}

/** Bereiche in ihren Gruppen, Reihenfolge wie in [sectionsFor]; leere Gruppen fallen weg. */
internal fun sectionGroups(sections: List<Section>): List<Pair<VerwaltungGruppe, List<Section>>> =
    VerwaltungGruppe.entries.map { g -> g to sections.filter { sectionGroup(it) == g } }.filter { it.second.isNotEmpty() }

/** Menüpunkt der Web-Oberfläche, zu dem ein Bereich der App gehört (Menü frei anordnen). */
internal fun sectionModule(s: Section): String? = when (s) {
    Section.TASKS -> null
    Section.TODOS -> "aufgaben"
    Section.MEMBERS, Section.APPLICATIONS, Section.OCCASIONS, Section.QUALIFICATIONS, Section.STAFF -> "mitglieder"
    Section.BOOKINGS -> "belegung"
    Section.MEETINGS -> "versammlungen"
    Section.EVENTS -> "termine"
    Section.FINANCE, Section.BILLING -> "finanzen"
    Section.COMPETITIONS -> "wettbewerbe"
    Section.PARTNERS -> "geschaeftspartner"
    Section.OBLIGATIONS -> "fristenkalender"
}

/** Gruppe der Startliste: Name und Bereiche. */
internal data class BereichsGruppe(val key: String, val label: String, val sections: List<Section>)

/**
 * Gruppen der Startliste: nach den Hauptmenüpunkten der Einheit, wie sie der Server liefert
 * ([menuGroups]); ohne sie (älterer Server) die festen Gruppen. Bereiche ohne Platz in den
 * Hauptmenüpunkten stehen in „Weitere“. Reihenfolge der Bereiche wie in [sectionsFor].
 */
internal fun sectionGroupsFor(sections: List<Section>, menuGroups: List<MenuGroup>): List<BereichsGruppe> {
    if (menuGroups.isEmpty()) {
        return sectionGroups(sections).map { (g, liste) -> BereichsGruppe(g.name, g.label, liste) }
    }
    val rest = sections.filter { it != Section.TASKS }.toMutableList()
    val result = menuGroups.mapNotNull { g ->
        val liste = rest.filter { sectionModule(it) in g.items }
        rest.removeAll(liste)
        if (liste.isEmpty()) null else BereichsGruppe("m:${g.id}", g.label.ifBlank { g.id }, liste)
    }
    return if (rest.isEmpty()) result else result + BereichsGruppe("weitere", tr("Weitere"), rest)
}

/** Suche auf der Startliste: Bereiche, deren Name oder Beschreibung alle Wörter enthält. */
internal fun sectionSearch(sections: List<Section>, text: String): List<Section> {
    val words = text.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return sections
    return sections.filter { s ->
        val hay = "${s.label} ${s.hint}".lowercase()
        words.all { it in hay }
    }
}

/** Strichsymbol eines Bereichs (gemeinsamer Symbolsatz beider Apps). */
internal fun sectionSymbol(s: Section): Strich = when (s) {
    Section.TASKS -> Strich.ZU_ERLEDIGEN
    Section.TODOS -> Strich.AUFGABEN
    Section.MEMBERS -> Strich.MITGLIEDER
    Section.APPLICATIONS -> Strich.ANTRAG
    Section.BOOKINGS -> Strich.BELEGUNG
    Section.MEETINGS -> Strich.VERSAMMLUNG
    Section.EVENTS -> Strich.TERMINE
    Section.FINANCE -> Strich.KASSENBUCH
    Section.BILLING -> Strich.RECHNUNG
    Section.OCCASIONS -> Strich.JUBILAEUM
    Section.COMPETITIONS -> Strich.WETTBEWERB
    Section.PARTNERS -> Strich.PARTNER
    Section.QUALIFICATIONS -> Strich.QUALIFIKATION
    Section.STAFF -> Strich.AUSWEIS
    Section.OBLIGATIONS -> Strich.FRIST
}

/** Was der Knopf „Neu“ auf der Startliste anlegen kann. */
internal enum class NeuAktion(private val labelText: () -> String, val symbol: Strich) {
    QUITTUNG({ tr("Neue Quittung") }, Strich.RECHNUNG),
    BUCHUNG({ tr("Neue Buchung") }, Strich.KASSENBUCH),
    TERMIN({ tr("Neuer Termin") }, Strich.TERMINE),
    AUFGABE({ tr("Neue Aufgabe") }, Strich.AUFGABEN);

    val label: String get() = labelText()
}

/**
 * Aktionen unter „Neu“ je nach Rechten. Ob Termine angelegt werden dürfen, weiß erst der Server;
 * die App fragt beim Antippen nach.
 */
internal fun neuAktionen(unit: AdminUnit): List<NeuAktion> = listOfNotNull(
    NeuAktion.QUITTUNG.takeIf { !unit.isDepartment && FINANCE_EDIT in unit.permissions },
    NeuAktion.BUCHUNG.takeIf { !unit.isDepartment && FINANCE_EDIT in unit.permissions },
    NeuAktion.TERMIN.takeIf { showsEvents(unit) },
    NeuAktion.AUFGABE.takeIf { showsTodos(unit) },
)

package de.hubiplan.app.ui

import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.data.MenuGroup
import de.hubiplan.app.tr

/**
 * Reiter des Arbeitsbereichs Verwaltung: für Konten ohne Mitgliederbereich (z. B. Kassierer ohne
 * eigene Mitgliedschaft oder eine Einheit, die nur das Kassenbuch nutzt) immer, für alle anderen
 * nach „Verwaltung“ oben ([verwaltungsModus]). In der Leiste stehen dann „Zu tun“ (Zu erledigen,
 * Neu), bis zu [MITTLERE_REITER] Reiter aus den Rechten und „Ich“ bzw. „Mitglied“ zurück in den
 * Mitgliederbereich. Gleiche Regel in beiden Apps.
 */
internal data class VerwaltungReiter(
    val key: String,
    val label: String,
    val symbol: Strich,
    /** Bereiche dieses Reiters, Reihenfolge wie in [sectionsFor] */
    val sections: List<Section>,
    /** Genau ein Bereich: Der Reiter öffnet ihn direkt, ohne Liste davor */
    val einzeln: Boolean = false,
)

internal const val REITER_START = "start"
internal const val REITER_ICH = "ich"
internal const val REITER_MEHR = "mehr"

/** Plätze zwischen „Start“ und „Ich“: zusammen höchstens fünf Reiter auf dem Telefon. */
internal const val MITTLERE_REITER = 3

/** Kurzer Name eines Bereichs für die Leiste (einzeilig). */
internal fun sectionShort(s: Section): String = when (s) {
    Section.TODOS -> tr("Aufgaben")
    Section.APPLICATIONS -> tr("Anträge")
    Section.BOOKINGS -> tr("Belegung")
    Section.MEETINGS -> tr("Versammlung")
    Section.OCCASIONS -> tr("Jubiläen")
    Section.PARTNERS -> tr("Partner")
    Section.QUALIFICATIONS -> tr("Nachweise")
    Section.STAFF -> tr("Personal")
    else -> s.label
}

private fun reiterAus(g: BereichsGruppe): VerwaltungReiter =
    if (g.sections.size == 1) {
        val s = g.sections.first()
        VerwaltungReiter("s:${s.name}", sectionShort(s), sectionSymbol(s), g.sections, einzeln = true)
    } else {
        VerwaltungReiter("g:${g.key}", g.label, sectionSymbol(g.sections.first()), g.sections)
    }

/**
 * Reiter der Verwaltung ohne „Ich“: zuerst „Start“, dann je Bereich ein Reiter, solange es
 * höchstens [MITTLERE_REITER] Bereiche sind; sonst die Gruppen der Startliste
 * ([sectionGroupsFor]), bei mehr als [MITTLERE_REITER] Gruppen die letzten unter „Mehr“.
 */
internal fun verwaltungReiter(sections: List<Section>, menuGroups: List<MenuGroup>): List<VerwaltungReiter> {
    val start = VerwaltungReiter(REITER_START, tr("Zu tun"), Strich.ZU_ERLEDIGEN, sections.filter { it == Section.TASKS })
    val bereiche = sections.filter { it != Section.TASKS }
    val mitte = if (bereiche.size <= MITTLERE_REITER) {
        bereiche.map { VerwaltungReiter("s:${it.name}", sectionShort(it), sectionSymbol(it), listOf(it), einzeln = true) }
    } else {
        val gruppen = sectionGroupsFor(bereiche, menuGroups)
        if (gruppen.size <= MITTLERE_REITER) {
            gruppen.map(::reiterAus)
        } else {
            gruppen.take(MITTLERE_REITER - 1).map(::reiterAus) +
                VerwaltungReiter(REITER_MEHR, tr("Mehr"), Strich.ORDNER, gruppen.drop(MITTLERE_REITER - 1).flatMap { it.sections })
        }
    }
    return listOf(start) + mitte
}

/**
 * Leiste der Verwaltung statt der fünf Reiter: bei Konten nur mit Verwaltung immer, sonst solange
 * der Reiter „Verwaltung“ gewählt ist (Symbol oben, Aufgabe aus einer Benachrichtigung, geteilte
 * Kalenderdatei) und das Konto verwalten darf.
 */
internal fun verwaltungsModus(verwaltungAllein: Boolean, tab: Tab, adminVisible: Boolean): Boolean =
    verwaltungAllein || (tab == Tab.VERWALTUNG && adminVisible)

/** Nur die Verwaltung: Konto ohne Zugang zum Mitgliederbereich, aber mit etwas zu verwalten. */
internal fun nurVerwaltung(meGeladen: Boolean, zugaenge: Int, adminVisible: Boolean): Boolean =
    meGeladen && zugaenge == 0 && adminVisible

/**
 * „Bereich merken“ (Teile aus Konzept C): Die Verwaltung öffnet im zuletzt genutzten Reiter.
 * „Ich“ zählt nicht, das ist kein Bereich der Verwaltung. Gibt es den gemerkten Reiter nicht
 * mehr (Rechte geändert), gilt [gewaehlterReiter].
 */
internal fun merkbarerReiter(key: String): Boolean = key != REITER_ICH

/** Reiter beim Öffnen der Verwaltung: der gemerkte, sonst „Zu tun“. */
internal fun startReiter(gemerkt: String?): String = gemerkt?.takeIf(::merkbarerReiter) ?: REITER_START

/** Gewählter Reiter, solange es ihn gibt; sonst „Start“. */
internal fun gewaehlterReiter(reiter: List<VerwaltungReiter>, key: String): VerwaltungReiter? =
    reiter.firstOrNull { it.key == key } ?: reiter.firstOrNull()

/**
 * Oberste Ebene der Verwaltung im gewählten Reiter (gleiche Regel wie `VerwaltungOberste` in
 * der iOS-App): Ein Reiter mit genau einem Bereich öffnet diesen direkt, „Start“ (oder kein
 * Reiter) zeigt die Startliste mit Kacheln und Neu-Aktionen, sonst die Bereiche des Reiters.
 */
internal data class VerwaltungOberste(
    val einzelBereich: Section?,
    val istStart: Boolean,
    val bereiche: List<Section>,
)

internal fun verwaltungOberste(sections: List<Section>, reiter: VerwaltungReiter?): VerwaltungOberste =
    VerwaltungOberste(
        einzelBereich = reiter?.takeIf { it.einzeln }?.sections?.firstOrNull()?.takeIf { it in sections },
        istStart = reiter == null || reiter.key == REITER_START,
        bereiche = reiter?.sections?.filter { it in sections } ?: sections,
    )

/** Gewählte Einheit, sonst die erste. */
internal fun gewaehlteEinheit(units: List<AdminUnit>, key: String?): AdminUnit =
    units.firstOrNull { it.key == key } ?: units.first()

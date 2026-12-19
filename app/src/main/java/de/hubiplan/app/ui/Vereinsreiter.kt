package de.hubiplan.app.ui

import de.hubiplan.app.tr

/*
 * Leiste „Heute und Verein“ ohne Oberfläche: welche Reiter unten stehen, welcher Bereich unter
 * „Ich“ und welcher unter „Verein“ steht und wohin Zurück führt. MainScreenContent, IchPane und
 * VereinPane rufen diese Funktionen nur auf (VereinsreiterTest; dieselben Fälle prüft die iOS-App
 * in VereinsreiterTests).
 */

/**
 * Die fünf Reiter der Leiste, für alle gleich: Start, Termine, Neues, Verein, Ich. Kein Reiter je
 * Rolle mehr; Noten und Aufgaben stehen unter „Verein“, die Verwaltung erreicht man über das
 * Symbol im Kopf.
 */
internal val FESTE_REITER = listOf(Tab.START, Tab.TERMINE, Tab.MITTEILUNGEN, Tab.VEREIN, Tab.ICH)

/** Reiter eines Kontos, für das es in der App nichts gibt: der Hinweis und das Konto selbst. */
internal val LEERE_REITER = listOf(Tab.START, Tab.KONTO)

/** Welcher Reiter der Leiste markiert ist: Noten und Aufgaben gehören zu „Verein“. */
internal fun leistenReiter(tab: Tab): Tab = when (tab) {
    Tab.NOTEN, Tab.AUFGABEN -> Tab.VEREIN
    else -> tab
}

/** Reiter, in dem eine Gruppe steht: Geld und Meine Daten unter „Ich“, der Rest unter „Verein“. */
internal fun gruppenReiter(gruppe: IchGruppe): Tab = when (gruppe) {
    IchGruppe.GELD, IchGruppe.DATEN -> Tab.ICH
    IchGruppe.MITMACHEN, IchGruppe.VEREIN -> Tab.VEREIN
}

/** Reiter, in dem ein Bereich steht; Pinnwand und Umfragen stehen im Reiter „Neues“. */
internal fun bereichsReiter(bereich: IchBereich): Tab = ichGruppe(bereich)?.let(::gruppenReiter) ?: Tab.MITTEILUNGEN

/** Gruppen unter „Ich“: Geld und Meine Daten; leere Gruppen fallen weg. */
internal fun ichReiterGruppen(bereiche: List<IchBereich>): List<Pair<IchGruppe, List<IchBereich>>> =
    ichGruppen(bereiche).filter { gruppenReiter(it.first) == Tab.ICH }

/** Eine Zeile unter „Verein“: ein Bereich des Mitgliederbereichs oder ein eigener Reiter. */
internal sealed interface VereinZeile {
    data class Bereich(val bereich: IchBereich) : VereinZeile

    /** Eigene Aufgaben und Helferdienste (Reiter „Aufgaben“) */
    data object Aufgaben : VereinZeile

    /** Notenmappen (Reiter „Noten“) */
    data object Noten : VereinZeile
}

/**
 * Gruppen unter „Verein“: „Mitmachen“ mit Aufgaben vorn und Noten hinten, dann Versammlungen und
 * Dokumente. „Helferdienste“ entfällt, wenn „Aufgaben“ dasteht: Sie führen dorthin.
 */
internal fun vereinGruppen(bereiche: List<IchBereich>, aufgaben: Boolean, noten: Boolean): List<Pair<IchGruppe, List<VereinZeile>>> =
    ichGruppen(bereiche).filter { gruppenReiter(it.first) == Tab.VEREIN }
        .associate { (gruppe, liste) -> gruppe to liste.filter { !(aufgaben && it == IchBereich.HELFERDIENSTE) }.map { VereinZeile.Bereich(it) } }
        .let { gruppen ->
            listOf(IchGruppe.MITMACHEN, IchGruppe.VEREIN).map { gruppe ->
                val zeilen = gruppen[gruppe].orEmpty()
                gruppe to if (gruppe == IchGruppe.MITMACHEN) {
                    listOfNotNull(VereinZeile.Aufgaben.takeIf { aufgaben }) + zeilen + listOfNotNull(VereinZeile.Noten.takeIf { noten })
                } else {
                    zeilen
                }
            }.filter { it.second.isNotEmpty() }
        }

/** Überschrift einer Gruppe im Reiter „Verein“: dort nicht noch einmal „Verein“. */
internal fun vereinGruppenTitel(gruppe: IchGruppe): String =
    if (gruppe == IchGruppe.VEREIN) tr("Versammlungen und Dokumente") else gruppe.label

/**
 * Wohin System-Zurück auf oberster Ebene führt (A-04): aus „Mein Konto“ zum vorherigen Reiter,
 * aus Noten und Aufgaben zu „Verein“, aus jedem anderen Reiter zu „Start“; nur dort beendet
 * Zurück die App.
 */
internal fun backTarget(tab: Tab, previous: Tab): Tab? = when (tab) {
    Tab.START -> null
    Tab.KONTO -> previous.takeIf { it != Tab.KONTO } ?: Tab.START
    Tab.NOTEN, Tab.AUFGABEN -> Tab.VEREIN
    else -> Tab.START
}

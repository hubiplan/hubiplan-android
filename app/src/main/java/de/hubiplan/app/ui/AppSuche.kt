package de.hubiplan.app.ui

import de.hubiplan.app.data.CircularItem
import de.hubiplan.app.data.NotenSuche
import de.hubiplan.app.data.Occurrence
import de.hubiplan.app.tr

/*
 * Suche auf „Start“ ohne Oberfläche (V6): findet Bereiche der App, Termine und Mitteilungen in
 * dem, was auf dem Gerät liegt. StartPane ruft nur [appSuche] auf (AppSucheTest; dieselben Fälle
 * prüft die iOS-App in AppSucheTests).
 */

/** Ab so vielen Buchstaben oder Ziffern sucht die App. */
internal const val SUCHE_MINDESTENS = 2

/** Höchstens so viele Termine und Mitteilungen je Gruppe. */
internal const val SUCHE_JE_GRUPPE = 5

/** Ob die Eingabe lang genug ist, dass die App sucht (sonst bleibt „Start“ stehen). */
internal fun sucht(anfrage: String): Boolean = NotenSuche.words(anfrage).sumOf { it.length } >= SUCHE_MINDESTENS

/**
 * Rang eines Eintrags für die Anfrage, kleiner ist besser; null: kein Treffer. Ohne Groß- und
 * Kleinschreibung, Umlaute tolerant, Wortanfänge.
 * 0 Titel beginnt so · 1 alle Wörter als Wortanfang im Titel · 2 alle Wörter als Wortanfang in
 * Titel und [weitere] (Ort, Absender, Stichworte).
 */
internal fun suchRang(anfrage: String, titel: String, weitere: List<String> = emptyList()): Int? {
    if (!sucht(anfrage)) return null
    val tokens = NotenSuche.words(anfrage)
    val worte = NotenSuche.words(titel)
    if (worte.joinToString(" ").startsWith(tokens.joinToString(" "))) return 0
    if (tokens.all { t -> worte.any { it.startsWith(t) } }) return 1
    val alle = worte + weitere.flatMap(NotenSuche::words)
    return if (tokens.all { t -> alle.any { it.startsWith(t) } }) 2 else null
}

/** Ein Ort der App, den die Suche findet. */
internal sealed interface SuchZiel {
    data class Bereich(val bereich: IchBereich) : SuchZiel

    /** Reiter „Aufgaben“ unter „Verein“ */
    data object Aufgaben : SuchZiel

    /** Reiter „Noten“ unter „Verein“ */
    data object Noten : SuchZiel

    /** Mitgliedsausweis */
    data object Ausweis : SuchZiel
}

/**
 * Orte, die dieses Konto hat: Ausweis, die Bereiche des Mitgliederbereichs, Aufgaben und Noten.
 * „Helferdienste“ entfällt, wenn „Aufgaben“ dasteht, wie unter „Verein“.
 */
internal fun suchZiele(bereiche: List<IchBereich>, aufgaben: Boolean, noten: Boolean, ausweis: Boolean): List<SuchZiel> =
    listOfNotNull(SuchZiel.Ausweis.takeIf { ausweis }) +
        bereiche.filter { !(aufgaben && it == IchBereich.HELFERDIENSTE) }.map { SuchZiel.Bereich(it) } +
        listOfNotNull(SuchZiel.Aufgaben.takeIf { aufgaben }, SuchZiel.Noten.takeIf { noten })

internal fun zielTitel(ziel: SuchZiel): String = when (ziel) {
    is SuchZiel.Bereich -> ziel.bereich.label
    SuchZiel.Aufgaben -> tr("Aufgaben")
    SuchZiel.Noten -> tr("Noten")
    SuchZiel.Ausweis -> tr("Ausweis")
}

/** Wörter, unter denen man einen Ort auch sucht („Protokoll“ findet „Versammlungen“). */
internal fun zielStichworte(ziel: SuchZiel): List<String> = when (ziel) {
    SuchZiel.Ausweis -> listOf(tr("Mitgliedsausweis"))
    SuchZiel.Aufgaben -> listOf(tr("Dienst"), tr("Schicht"))
    SuchZiel.Noten -> listOf(tr("Notenpult"), tr("Mappe"))
    is SuchZiel.Bereich -> when (ziel.bereich) {
        IchBereich.VERSAMMLUNGEN -> listOf(tr("Protokoll"), tr("Sitzung"), tr("Abstimmung"))
        IchBereich.DOKUMENTE -> listOf(tr("Satzung"), tr("Datei"))
        IchBereich.RECHNUNGEN -> listOf(tr("Beitrag"), tr("Zahlung"))
        IchBereich.NACHWEISE -> listOf(tr("Ermäßigung"), tr("Bescheinigung"))
        IchBereich.TRAINING -> listOf(tr("Anwesenheit"), tr("Schießbuch"))
        IchBereich.BELEGUNG -> listOf(tr("Raum"), tr("Vereinsheim"), tr("Reservieren"))
        IchBereich.VERZEHRKONTO -> listOf(tr("Getränke"), tr("Strichliste"))
        IchBereich.AUSLAGEN -> listOf(tr("Erstattung"), tr("Kassenbon"))
        IchBereich.DATEN -> listOf(tr("Adresse"), tr("Bankverbindung"), tr("Telefon"))
        IchBereich.HELFERDIENSTE -> listOf(tr("Dienst"), tr("Schicht"))
        IchBereich.ABWESENHEITEN -> listOf(tr("Urlaub"))
        IchBereich.ERGEBNISSE -> listOf(tr("Rangliste"))
        IchBereich.MANNSCHAFTEN -> listOf(tr("Spiel"), tr("Aufstellung"))
        IchBereich.BESTELLUNGEN -> listOf(tr("Kleidung"))
        else -> emptyList()
    }
}

/** Ergebnis der Suche, in dieser Reihenfolge gezeigt: Bereiche, Termine, Mitteilungen. */
internal data class SuchErgebnis(
    val ziele: List<SuchZiel> = emptyList(),
    val termine: List<Occurrence> = emptyList(),
    val mitteilungen: List<CircularItem> = emptyList(),
) {
    val leer: Boolean get() = ziele.isEmpty() && termine.isEmpty() && mitteilungen.isEmpty()
}

/** Sortiert nach Rang; bei gleichem Rang bleibt die Reihenfolge der Liste (Termine nach Datum). */
private fun <T> treffer(liste: List<T>, rang: (T) -> Int?): List<T> =
    liste.mapNotNull { eintrag -> rang(eintrag)?.let { eintrag to it } }.sortedBy { it.second }.map { it.first }

/**
 * Sucht [anfrage] in [ziele], [termine] und [mitteilungen]. Termine und Mitteilungen höchstens
 * [SUCHE_JE_GRUPPE] je Gruppe, jeder Termin nur einmal.
 */
internal fun appSuche(
    anfrage: String,
    ziele: List<SuchZiel>,
    termine: List<Occurrence>,
    mitteilungen: List<CircularItem>,
): SuchErgebnis = SuchErgebnis(
    ziele = treffer(ziele) { suchRang(anfrage, zielTitel(it), zielStichworte(it)) },
    termine = treffer(termine.distinctBy { it.key }) {
        suchRang(anfrage, it.title, listOf(it.location, it.category?.name.orEmpty()))
    }.take(SUCHE_JE_GRUPPE),
    mitteilungen = treffer(mitteilungen.distinctBy { it.id }) {
        suchRang(anfrage, it.subject, listOf(it.sender, it.kindLabel))
    }.take(SUCHE_JE_GRUPPE),
)

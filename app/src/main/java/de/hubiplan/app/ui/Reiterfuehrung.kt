package de.hubiplan.app.ui

/*
 * Sprünge zwischen den Reitern ohne Oberfläche: welcher Reiter gilt, wenn sich Rechte oder Inhalte
 * ändern, wohin eine Aufgabe aus einer Benachrichtigung führt, was mit einer geteilten
 * Kalenderdatei geschieht und was die Kopfleiste zeigt. MainScreenContent ruft diese Funktionen nur
 * auf (ReiterfuehrungTest; dieselben Fälle prüft die iOS-App in ReiterfuehrungTests).
 */

/**
 * Reiter, auf den [tab] wechseln muss, oder null, wenn er bleiben kann.
 * - Nur Verwaltung: Kopfleiste und Zurück richten sich nach „Verwaltung“ bzw. „Mein Konto“ (Reiter „Ich“).
 * - Konto ohne Inhalt: nur „Start“ und „Mein Konto“.
 * - Verwaltung oder Noten nicht mehr sichtbar (Rolle entzogen, Konto gewechselt): zurück zu „Start“.
 */
internal fun reiterKorrektur(
    tab: Tab,
    leer: Boolean,
    adminVisible: Boolean,
    notesVisible: Boolean,
    verwaltungAllein: Boolean,
    verwaltungIch: Boolean,
): Tab? {
    val soll = when {
        verwaltungAllein -> if (verwaltungIch) Tab.KONTO else Tab.VERWALTUNG
        leer && tab !in LEERE_REITER -> Tab.START
        tab == Tab.VERWALTUNG && !adminVisible -> Tab.START
        tab == Tab.NOTEN && !notesVisible -> Tab.START
        else -> tab
    }
    return soll.takeIf { it != tab }
}

/** Was eine Aufgabe aus einer Benachrichtigung auslöst. */
internal enum class TodoSprung {
    /** Konto oder Zugang erst noch wechseln, dann die Benachrichtigung neu öffnen */
    WECHSELN,
    /** gehört zu einem anderen Konto als dem angezeigten: verwerfen */
    VERWERFEN,
    /** eigene Aufgabe im Mitgliederbereich: Reiter „Aufgaben“ mit dieser Aufgabe */
    AUFGABEN,
    /** Aufgabe der Verwaltung: Reiter „Verwaltung“ (sie öffnet die Aufgabe selbst) */
    VERWALTUNG,
    /** schon in der Verwaltung: nichts zu tun */
    NICHTS,
}

/** [scope] „p“ ist der Mitgliederbereich, alles andere die Verwaltung. */
internal fun todoSprung(bereit: Boolean, scope: String, gleichesKonto: Boolean, tab: Tab): TodoSprung = when {
    !bereit -> TodoSprung.WECHSELN
    scope == "p" -> if (gleichesKonto) TodoSprung.AUFGABEN else TodoSprung.VERWERFEN
    tab != Tab.VERWALTUNG -> TodoSprung.VERWALTUNG
    else -> TodoSprung.NICHTS
}

/** Was mit einer geteilten Kalenderdatei geschieht (W4). */
internal enum class TerminTeilen {
    /** schon in der Verwaltung, oder ihre Übersicht lädt noch: abwarten */
    WARTEN,
    /** zur Verwaltung, dort „Neuer Termin“ vorausgefüllt */
    VERWALTUNG,
    /** Konto ohne Verwaltungsrechte: Hinweis, dass nur die Verwaltung Termine anlegt */
    HINWEIS,
}

internal fun terminTeilen(tab: Tab, adminVisible: Boolean, adminGeladen: Boolean): TerminTeilen = when {
    tab == Tab.VERWALTUNG -> TerminTeilen.WARTEN
    adminVisible -> TerminTeilen.VERWALTUNG
    adminGeladen -> TerminTeilen.HINWEIS
    else -> TerminTeilen.WARTEN
}

/**
 * Titel der Kopfleiste über einer Detailansicht: ihr eigener Titel, sonst in Verwaltung und „Mein
 * Konto“ der Name des Reiters, sonst der gewählte Zugang. Nie der persönliche Zugang über der
 * Verwaltung (UX-Audit 31.10. A04).
 */
internal fun detailTitel(eigener: String?, tab: Tab, zugang: String?): String =
    eigener ?: if (tab == Tab.VERWALTUNG || tab == Tab.KONTO) tab.label else zugang ?: "HUBIplan"

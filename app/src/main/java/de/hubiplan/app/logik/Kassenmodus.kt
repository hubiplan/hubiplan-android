package de.hubiplan.app.logik

/*
 * Kassenmodus am Fest (V9, UI-/UX-Prüfung M-05): Kasse oder Einlass im Vollbild, ohne Reiterleiste
 * und Kopf, damit zwischen zwei Gästen nichts aus Versehen woandershin führt. Beendet wird er mit
 * einem Tipp auf „Kassenmodus beenden“. Die Sperre der Verwaltung nach 5 Minuten Pause gilt
 * unverändert; die Frist für den Kassenmodus wird erst nach der Beobachtung am Fest festgelegt.
 * Dieselben Regeln prüft die iOS-App (Kern `Kassenmodus`, `KassenmodusTests`).
 */

/** Wo der Kassenmodus läuft. */
enum class KassenOrt { QUITTUNG, EINLASS }

object Kassenmodus {
    /**
     * Bleibt der Kassenmodus an? Nur solange die Verwaltung entsperrt ist und die Ansicht offen,
     * für die er gestartet wurde. Nach der Sperre zeigt die App wieder alles; nach dem Entsperren
     * startet man ihn neu.
     */
    fun bleibtAn(ort: KassenOrt?, entsperrt: Boolean, quittungOffen: Boolean, einlassOffen: Boolean): Boolean = when (ort) {
        null -> false
        KassenOrt.QUITTUNG -> entsperrt && quittungOffen
        KassenOrt.EINLASS -> entsperrt && einlassOffen
    }

    /** Reiterleiste und Kopf der App zeigen? Im Kassenmodus nicht. */
    fun zeigtLeiste(ort: KassenOrt?): Boolean = ort == null

    /**
     * Was „Zurück“ oder „Fertig“ tut: im Kassenmodus an der Quittung eine neue, leere Quittung für
     * den nächsten Gast, am Einlass nichts (die Liste bleibt). Sonst wie bisher zurück.
     */
    fun zurueck(ort: KassenOrt?): KassenZurueck = when (ort) {
        null -> KassenZurueck.VERLASSEN
        KassenOrt.QUITTUNG -> KassenZurueck.NAECHSTE
        KassenOrt.EINLASS -> KassenZurueck.BLEIBEN
    }
}

enum class KassenZurueck { VERLASSEN, NAECHSTE, BLEIBEN }

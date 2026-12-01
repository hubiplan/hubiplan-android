package de.hubiplan.app.logik

import de.hubiplan.app.data.BookingItem
import de.hubiplan.app.data.FinanceAccount
import de.hubiplan.app.data.FinanceCategory

/** Zuletzt geladener Stand des Kassenbuchs einer Einheit. */
data class KassenStand(
    val konto: String,
    val unitId: Int,
    val accounts: List<FinanceAccount>,
    val categories: List<FinanceCategory>,
    val bookings: List<BookingItem>,
    val count: Int,
    val page: Int,
    val hasMore: Boolean,
    val withoutReceipt: Boolean,
    /** Uhrzeit des Ladens, für „Offline – du siehst den Stand von …“ */
    val geladen: Long,
    /** Eben erst geladen und seither durchgehend sichtbar: nach dem Drehen ohne neue Abfrage zeigen */
    val frisch: Boolean = true,
)

/**
 * Merkt den letzten Stand des Kassenbuchs, damit das Drehen des Geräts nicht neu lädt und ohne
 * Netz die letzte Liste stehen bleibt. Nur im Arbeitsspeicher, nie auf dem Gerät abgelegt; zu
 * sehen ist der Stand weiterhin erst nach dem Entsperren der Verwaltung.
 */
class KassenMerker {
    private var stand: KassenStand? = null

    fun fuer(konto: String, unitId: Int): KassenStand? = stand?.takeIf { it.konto == konto && it.unitId == unitId }

    fun merken(neu: KassenStand) {
        stand = neu
    }

    /** Die Ansicht wurde verlassen (anderer Reiter, Sperre, Unteransicht): beim nächsten Öffnen neu laden. */
    fun verlassen() {
        stand = stand?.copy(frisch = false)
    }

    /** Konto gewechselt oder getrennt. */
    fun vergessen() {
        stand = null
    }
}

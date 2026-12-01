package de.hubiplan.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Mehrere Konten auf einem Gerät (Schritt A7), je HUBIplan-Instanz eines. Jedes Konto hat
 * einen eigenen Speicherplatz („Platz“) mit Geräteschlüssel, Push-Schlüsseln und
 * Einstellungen. Platz 0 ist der Speicher der früheren Versionen mit nur einem Konto.
 */
class Accounts(private val context: Context) {
    private val prefs = context.getSharedPreferences("konten", Context.MODE_PRIVATE)
    private val stores = mutableMapOf<Int, AccountStore>()
    private val slotLock = Mutex()

    private val _active = MutableStateFlow(prefs.getInt(ACTIVE, 0))

    /** Platz des Kontos, das die App gerade zeigt. */
    val active: StateFlow<Int> = _active

    @Synchronized
    fun store(slot: Int): AccountStore = stores.getOrPut(slot) { AccountStore(context, slot) }

    fun activeStore(): AccountStore = store(_active.value)

    /** Belegte Plätze (ohne Konto gespeicherte Plätze fallen beim Lesen des Kontos heraus). */
    fun slots(): List<Int> =
        prefs.getString(SLOTS, null)?.split(",")?.mapNotNull { it.toIntOrNull() }?.distinct() ?: listOf(0)

    fun allStores(): List<AccountStore> = slots().map { store(it) }

    fun setActive(slot: Int) {
        prefs.edit().putInt(ACTIVE, slot).apply()
        _active.value = slot
    }

    /** Platz für ein neues Konto auf [server]: derselbe Server nimmt seinen bisherigen Platz. */
    suspend fun slotFor(server: String): Int = slotLock.withLock {
        val known = slots().map { slot -> slot to store(slot).currentAccount()?.server }
        chooseSlot(known, server)?.let { return@withLock it }
        val next = (slots().maxOrNull() ?: -1) + 1
        prefs.edit().putString(SLOTS, (slots() + next).joinToString(",")).apply()
        next
    }

    /** Konto entfernen (Speicher leeren); der Platz wird frei. */
    suspend fun remove(slot: Int, expected: Account? = null, before: suspend () -> Unit = {}): Boolean {
        val current = expected ?: store(slot).currentAccount() ?: return false
        if (!store(slot).clearIfCurrent(current, before)) return false
        // Platz registriert lassen: Eine zeitgleiche neue Kopplung kann ihn schon
        // wieder belegen. list() blendet leere Plätze aus; slotFor() verwendet sie wieder.
        return true
    }

    /** Alle Konten mit Platz, in der Reihenfolge des Verbindens. */
    suspend fun list(): List<Pair<Int, Account>> =
        slots().mapNotNull { slot -> store(slot).currentAccount()?.let { slot to it } }

    private companion object {
        const val SLOTS = "plaetze"
        const val ACTIVE = "aktiv"
    }
}

/**
 * Platz für [server] unter den bekannten Plätzen ([known]: Platz und Instanz des Kontos dort,
 * null: leer). Zuerst zählt der Platz, auf dem die Instanz schon liegt, auch wenn davor ein
 * leerer steht: Sonst zeigten zwei Plätze auf dieselbe Instanz, und das alte Gerät bliebe
 * angemeldet. Erst danach der erste leere Platz; null: neuen Platz anlegen.
 */
internal fun chooseSlot(known: List<Pair<Int, String?>>, server: String): Int? =
    known.firstOrNull { it.second == server }?.first ?: known.firstOrNull { it.second == null }?.first

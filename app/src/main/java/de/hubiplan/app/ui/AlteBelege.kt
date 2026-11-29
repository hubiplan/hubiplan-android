package de.hubiplan.app.ui

import android.content.Context
import de.hubiplan.app.data.Accounts
import de.hubiplan.app.data.LocalAccountData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Nicht gesendete Belege früherer Anmeldungen (Quarantäne; Fachfrage 16, Audit 31.10., und
 * FQ24): nach erneuter Anmeldung zurückgeholt (Hinweis), nach 90 Tagen Rückfrage mit Export,
 * nach 120 Tagen oder wenn unlesbar endgültig gelöscht (Hinweis). Teil des [AppViewModel].
 */
class AlteBelege(
    private val context: Context,
    private val scope: CoroutineScope,
    private val accounts: Accounts,
) {
    private val _restored = MutableStateFlow(0)
    /** So viele Belege wurden nach erneuter Anmeldung zurückgeholt. */
    val restored: StateFlow<Int> = _restored
    private val _stale = MutableStateFlow(0)
    /** So viele alte Belege liegen in der Quarantäne (Rückfrage vor dem Löschen). */
    val stale: StateFlow<Int> = _stale

    /** Wann die App die alten Belege endgültig löscht (Fachfrage FQ24). */
    private val _deadline = MutableStateFlow<Long?>(null)
    val deadline: StateFlow<Long?> = _deadline

    /** Beim Start endgültig gelöscht: nach der Frist bzw. weil unlesbar (Hinweis). */
    private val _swept = MutableStateFlow<LocalAccountData.Sweep?>(null)
    val swept: StateFlow<LocalAccountData.Sweep?> = _swept

    /** Wie viele der alten Belege einem gerade angemeldeten Konto gehören: nur die lassen sich exportieren (SEC-02). */
    private val _exportable = MutableStateFlow(0)
    val exportable: StateFlow<Int> = _exportable

    private suspend fun signedInAccounts(): List<Pair<String, String>> =
        accounts.list().map { it.second.server to it.second.email }

    /** Beim Start der App: Abgelaufenes und Unlesbares endgültig löschen, dann den Stand lesen. */
    suspend fun checkAtStart() {
        val sweep = withContext(Dispatchers.IO) { runCatching { LocalAccountData.sweep(context) }.getOrNull() }
        if (sweep != null && (sweep.expired > 0 || sweep.unreadable > 0)) _swept.value = sweep
        _stale.value = withContext(Dispatchers.IO) {
            runCatching { LocalAccountData.staleCount(context) }.getOrDefault(0)
        }
        val mine = runCatching { signedInAccounts() }.getOrDefault(emptyList())
        _exportable.value = withContext(Dispatchers.IO) {
            runCatching { LocalAccountData.exportableStaleCount(context, mine) }.getOrDefault(0)
        }
        _deadline.value = withContext(Dispatchers.IO) {
            runCatching { LocalAccountData.finalDeletion(context) }.getOrNull()
        }
    }

    /** Nach erneuter Anmeldung desselben Mitglieds zurückgeholt. */
    fun restored(count: Int) {
        if (count > 0) _restored.value = count
    }

    fun dismissSwept() {
        _swept.value = null
    }

    fun dismissRestored() {
        _restored.value = 0
    }

    /** Alte Belege der angemeldeten Konten als Datei; erst nach dem Entsperren des Geräts aufrufen. */
    suspend fun export(): Pair<java.io.File, Int>? {
        val mine = signedInAccounts()
        return withContext(Dispatchers.IO) { runCatching { LocalAccountData.exportStale(context, mine) }.getOrNull() }
    }

    /** Alte Belege behalten: erst beim nächsten Start wieder fragen. */
    fun keep() {
        _stale.value = 0
    }

    fun discard() {
        _stale.value = 0
        scope.launch(Dispatchers.IO) { runCatching { LocalAccountData.discardStale(context) } }
    }
}

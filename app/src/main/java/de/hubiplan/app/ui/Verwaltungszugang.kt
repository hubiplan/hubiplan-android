package de.hubiplan.app.ui

import android.content.Context
import android.os.SystemClock
import de.hubiplan.app.data.Account
import de.hubiplan.app.data.AccountStore
import de.hubiplan.app.data.Accounts
import de.hubiplan.app.data.AdminOverview
import de.hubiplan.app.data.AdminUnlock
import de.hubiplan.app.data.AdminVault
import de.hubiplan.app.data.Api
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.DeviceKeys
import de.hubiplan.app.data.LocalAccountData
import de.hubiplan.app.data.Passkeys
import de.hubiplan.app.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import de.hubiplan.app.logik.KassenMerker
import de.hubiplan.app.logik.KassenOrt
import de.hubiplan.app.logik.userText

/** Verwaltung in der App (Schritt A8). [token] ist der entsperrte Vorstandsschlüssel im Speicher. */
data class AdminState(
    val overview: AdminOverview? = null,
    val sealed: Boolean = false,
    val token: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    // Härtung H7: Vorstandsanfragen mit diesem Schlüsselpaar unterschreiben
    val keyAlias: String? = null,
    // Konto, zu dem dieser Zustand gehört (Audit 02.11., WA-S02); siehe [accountKey]
    val owner: String? = null,
) {
    val visible: Boolean get() = overview?.zeigtVerwaltung == true
}

/** Abstand, in dem die geschlossene Verwaltung ihre Übersicht höchstens neu liest. */
internal const val ADMIN_RECHECK_MS = 60_000L

/** Hat sich an der Übersicht etwas geändert, das die geschlossene Verwaltung anders zeigen muss? */
internal fun adminChanged(shown: AdminOverview?, fresh: AdminOverview): Boolean =
    shown == null || shown.copy(until = fresh.until) != fresh

/**
 * Zugang zur Verwaltung auf diesem Gerät: Übersicht lesen, freischalten, entsperren, nach Pause
 * oder im Hintergrund sperren. Teil des [AppViewModel]; [screen] sagt, welches Konto gezeigt
 * wird, [reload] lädt dieses Konto ganz neu.
 */
class Verwaltungszugang(
    private val context: Context,
    private val scope: CoroutineScope,
    private val accounts: Accounts,
    private val screen: StateFlow<Screen>,
    private val reload: () -> Unit,
) {
    private val _state = MutableStateFlow(AdminState())
    val state: StateFlow<AdminState> = _state

    /** Steigt bei jedem Kontowechsel und Entfernen des aktiven Kontos. */
    val generation: Int get() = adminGeneration

    private var adminUsedAt = 0L
    private var adminCheckedAt = 0L

    /**
     * Konto, für das eine Verwaltungsaktion gestartet wurde (Audit 02.11., WA-S02). Antworten,
     * die nach einem Kontowechsel, Abmelden oder Neuverbinden ankommen, schreiben weder in den
     * Speicher noch in den Zustand eines anderen Kontos.
     */
    private inner class AdminTarget(val slot: Int, val account: Account, val store: AccountStore) {
        private val generation = adminGeneration

        suspend fun current(): Boolean {
            if (generation != adminGeneration || accounts.active.value != slot) return false
            val now = store.currentAccount() ?: return false
            return now.server == account.server && now.deviceId == account.deviceId
        }
    }

    // Steigt bei jedem Kontowechsel und Entfernen des aktiven Kontos
    private var adminGeneration = 0

    private fun adminTarget(): AdminTarget? {
        val main = screen.value as? Screen.Main ?: return null
        val slot = accounts.active.value
        return AdminTarget(slot, main.account, accounts.store(slot))
    }

    /** Letzter Stand des Kassenbuchs, nur im Arbeitsspeicher (Drehen, ohne Netz). */
    val kassenMerker = KassenMerker()

    private val _kassenmodus = MutableStateFlow<KassenOrt?>(null)

    /** Kassenmodus am Fest (V9): Quittung oder Einlass im Vollbild; null = aus. */
    val kassenmodus: StateFlow<KassenOrt?> = _kassenmodus

    fun kassenmodusSetzen(ort: KassenOrt?) {
        _kassenmodus.value = ort
    }

    /** Verwaltungszustand verwerfen: anderes Konto gewählt oder Konto entfernt. */
    fun reset() {
        _kassenmodus.value = null
        kassenMerker.vergessen()
        adminGeneration++
        _state.value = AdminState()
    }

    /**
     * [token]: der gerade frisch erhaltene Verwaltungsschlüssel. Er kommt im selben Schritt in den
     * Zustand, sonst sähe die Oberfläche kurz „versiegelt, aber zu“ und fragte gleich noch einmal
     * nach Fingerabdruck oder PIN.
     */
    suspend fun load(
        account: Account,
        target: AccountStore,
        token: String? = null,
        stillCurrent: suspend () -> Boolean,
    ) {
        adminCheckedAt = SystemClock.elapsedRealtime()
        val overview = runCatching { Api(account.server, account.token).adminOverview() }.getOrNull()
        if (!stillCurrent()) return
        val sealed = target.sealedAdminToken()
        if (overview != null && !overview.unlocked && sealed != null) target.setSealedAdminToken(null)
        val signed = target.adminSigned()
        if (!stillCurrent()) return
        val signedAlias = account.keyAlias?.takeIf { signed }?.let(DeviceKeys::adminAlias)
        _state.value = AdminState(
            overview = overview,
            sealed = overview?.unlocked == true && sealed != null,
            keyAlias = signedAlias,
            owner = accountKey(account),
            token = token,
        )
        // Für den Start ohne Netz merken (Konto nur mit Verwaltung), auch nach dem Freischalten:
        // Die gemerkte Übersicht muss wissen, dass am Gerät entsperrt werden darf
        val zugaenge = (screen.value as? Screen.Main)?.takeIf { it.account == account }?.me?.portal?.size
        if (overview != null && zugaenge != null) {
            withContext(Dispatchers.IO) {
                de.hubiplan.app.data.OfflineStore(context, LocalAccountData.key(account.server, account.deviceId))
                    .saveVerwaltung(overview, zugaenge)
            }
        }
    }

    /** Start ohne Netz: die zuletzt gelesene Übersicht zeigen; entsperrt wird wie sonst am Gerät. */
    suspend fun showSaved(account: Account, target: AccountStore, overview: AdminOverview, stillCurrent: suspend () -> Boolean) {
        val sealed = target.sealedAdminToken()
        val signed = target.adminSigned()
        if (!stillCurrent()) return
        _state.value = AdminState(
            overview = overview,
            sealed = overview.unlocked && sealed != null,
            keyAlias = account.keyAlias?.takeIf { signed }?.let(DeviceKeys::adminAlias),
            owner = accountKey(account),
        )
    }

    private suspend fun load(target: AdminTarget, token: String? = null) =
        load(target.account, target.store, token) { target.current() }

    /**
     * Solange die Verwaltung zu ist (Hinweis, Freischalten, Entsperren), fragt sonst nichts den
     * Server: Ein Rollenentzug oder die inzwischen eingerichtete Zwei-Faktor-Anmeldung fiele erst
     * beim nächsten Start auf. Beim Öffnen des Reiters und bei der Rückkehr in die App darum die
     * Übersicht neu lesen, höchstens einmal je Minute.
     */
    fun recheck() {
        val target = adminTarget() ?: return
        val state = _state.value
        val now = SystemClock.elapsedRealtime()
        if (state.token != null || state.busy || now - adminCheckedAt < ADMIN_RECHECK_MS) return
        adminCheckedAt = now
        scope.launch {
            val account = target.account
            val fresh = try {
                Api(account.server, account.token).adminOverview()
            } catch (e: ApiException) {
                // Gerät abgemeldet oder ohne Recht: die ganze Aktualisierung räumt auf. Ohne Netz
                // oder bei einem Serverfehler bleibt alles, wie es ist.
                if ((e.status == 401 || e.status == 403) && target.current()) reload()
                return@launch
            }
            if (!target.current()) return@launch
            val shown = _state.value
            if (shown.token != null || shown.busy) return@launch
            if (adminChanged(shown.overview, fresh)) load(target)
        }
    }

    /** Nach Fingerabdruck/PIN: Vorstandsschlüssel aus dem Tresor holen. */
    fun open() {
        val target = adminTarget() ?: return
        scope.launch {
            val sealed = target.store.sealedAdminToken() ?: return@launch
            try {
                val token = AdminVault.open(sealed)
                if (!target.current() || _state.value.owner != accountKey(target.account)) return@launch
                adminUsedAt = SystemClock.elapsedRealtime()
                _state.value = _state.value.copy(token = token, error = null)
            } catch (e: AdminVault.LockedException) {
                if (!target.current()) return@launch
                _state.value = _state.value.copy(error = tr("Bitte mit Fingerabdruck oder Geräte-PIN entsperren."))
            } catch (e: AdminVault.GoneException) {
                target.store.setSealedAdminToken(null)
                if (!target.current()) return@launch
                _state.value = _state.value.copy(sealed = false, error = tr("Bitte die Verwaltung neu freischalten."))
            }
        }
    }

    /** Freischalten mit Passwort und Code (direkt nach Fingerabdruck/PIN aufrufen). */
    fun unlock(password: String, code: String) =
        unlockWith { api, adminKey -> api.unlockAdmin(password, code.trim(), adminKey) }

    /**
     * Freischalten mit Passkey statt Passwort und Code (direkt nach Fingerabdruck/PIN aufrufen,
     * [activity] für die Auswahl des Passkeys). Bricht die Person ab, passiert nichts.
     */
    fun unlockWithPasskey(activity: Context) = unlockWith { api, adminKey ->
        val start = api.passkeyBegin()
        val answer = try {
            Passkeys.get(activity, api.server, start.options)
        } catch (e: Passkeys.Cancelled) {
            return@unlockWith null
        }
        api.unlockAdminWithPasskey(start, answer, adminKey)
    }

    private fun unlockWith(call: suspend (Api, DeviceKeys.PublicKeys) -> AdminUnlock?) {
        val target = adminTarget() ?: return
        val account = target.account
        _state.value = _state.value.copy(busy = true, error = null)
        scope.launch {
            try {
                // Härtung H7: neues Vorstands-Schlüsselpaar, nur bei entsperrtem Telefon nutzbar
                val alias = account.keyAlias?.let(DeviceKeys::adminAlias)
                val adminKey = alias?.let {
                    withContext(Dispatchers.Default) {
                        runCatching {
                            DeviceKeys.create(it, admin = true, strongBox = DeviceKeys.hasStrongBox(context.packageManager))
                        }.getOrNull()
                    }
                } ?: DeviceKeys.PublicKeys()
                val result = call(Api(account.server, account.token), adminKey)
                if (result == null) {
                    if (target.current()) _state.value = _state.value.copy(busy = false)
                    return@launch
                }
                if (!target.current()) {
                    // Inzwischen anderes Konto: den neuen Schlüssel nicht aufbewahren, sondern
                    // bei seiner eigenen Instanz gleich wieder sperren (WA-S02)
                    runCatching { Api(account.server, account.token).lockAdmin() }
                    return@launch
                }
                try {
                    target.store.setSealedAdminToken(AdminVault.seal(result.token), signed = result.signed && adminKey.key.isNotEmpty())
                } catch (e: Exception) {
                    // Ohne Tresor (keine Bildschirmsperre) nicht speichern und gleich wieder sperren
                    runCatching { Api(account.server, account.token).lockAdmin() }
                    if (target.current()) {
                        _state.value = _state.value.copy(
                            busy = false,
                            error = tr("Für die Verwaltung braucht das Gerät eine Bildschirmsperre (PIN, Muster oder Fingerabdruck)."),
                        )
                    }
                    return@launch
                }
                adminUsedAt = SystemClock.elapsedRealtime()
                load(target, token = result.token)
            } catch (e: ApiException) {
                if (target.current()) _state.value = _state.value.copy(busy = false, error = e.userText())
            }
        }
    }

    /**
     * Mehr als 5 Minuten ohne Verwaltung (monotone Uhr, unabhängig von der Uhrzeit des Telefons).
     * Solange der große QR-Code zum Anmelden im Saal offen ist, zählt das als Bedienung
     * (Ralf 04.12.2026, UX-Evaluation): Der Code soll ohne Tippen stehen bleiben.
     */
    private fun idle(): Boolean {
        if (SaalQr.offen && _state.value.token != null) {
            adminUsedAt = SystemClock.elapsedRealtime()
            return false
        }
        return SystemClock.elapsedRealtime() - adminUsedAt > AdminVault.UNLOCK_SECONDS * 1000L
    }

    /** Nach mehr als 5 Minuten ohne Verwaltung: Schlüssel aus dem Speicher nehmen (neu entsperren). */
    fun checkIdle() {
        if (_state.value.token != null && idle()) {
            _kassenmodus.value = null
            _state.value = _state.value.copy(token = null)
        }
    }

    /** Api mit dem Vorstandsschlüssel (null: gesperrt oder zu lange nicht benutzt). */
    fun api(): Api? {
        val main = screen.value as? Screen.Main ?: return null
        checkIdle()
        val state = _state.value
        val token = state.token ?: return null
        // Vorstandsschlüssel nur mit Server und Gerät des Kontos, dem er gehört (WA-S02)
        if (state.owner != accountKey(main.account)) return null
        return Api(main.account.server, token, main.account.token, state.keyAlias)
    }

    /**
     * Echte Bedienung (Tippen, Tasten) verlängert die 5 Minuten; automatisches Nachladen nicht
     * (Fachfrage 18, 31.10.b).
     */
    fun userInteracted() {
        if (_state.value.token != null && !idle()) adminUsedAt = SystemClock.elapsedRealtime()
    }

    /** Verwaltung sofort sperren (Bildschirm aus, Telefon gesperrt). */
    fun lockNow() {
        _kassenmodus.value = null
        if (_state.value.token != null) _state.value = _state.value.copy(token = null)
    }

    /**
     * Vor jeder Anfrage der Verwaltung: die Pause prüfen (verlängert wird nur durch Bedienung).
     * Nach mehr als 5 Minuten (auch bei offener Ansicht im Vordergrund) wird der Schlüssel
     * verworfen und die Anfrage nicht gesendet (Gesamtaudit 30.10., AND-S01).
     */
    fun use() {
        if (_state.value.token == null || idle()) {
            _kassenmodus.value = null
            _state.value = _state.value.copy(token = null)
            throw ApiException(ADMIN_IDLE, tr("Die Verwaltung wurde nach 5 Minuten Pause gesperrt. Bitte neu entsperren."))
        }
    }

    /** Server meldet 401 für die Verwaltung: abgelaufen oder im Browser gesperrt. */
    fun rejected() {
        val target = adminTarget() ?: return
        scope.launch {
            if (!target.current()) return@launch
            target.store.setSealedAdminToken(null)
            load(target)
        }
    }

    /** Verwaltung auf diesem Gerät sperren (Gerät bleibt angemeldet). */
    fun lock() {
        val target = adminTarget() ?: return
        // Erst auf dem Gerät sperren, dann dem Server Bescheid geben (wie iOS): Ohne Netz dauert
        // die Antwort bis zu zwei Minuten, so lange bliebe die Verwaltung sonst offen
        // (Sicherheitsprüfung 13.12.2026, M-12)
        kassenMerker.vergessen()
        lockNow()
        scope.launch {
            // Gesperrt ist der Schlüssel dieses Kontos, auch wenn inzwischen gewechselt wurde
            target.store.setSealedAdminToken(null)
            runCatching { Api(target.account.server, target.account.token).lockAdmin() }
            if (target.current()) load(target)
        }
    }
}

/**
 * Die Verwaltung öffnet gleich selbst eine andere Ansicht (Kamera für den Beleg, QR-Scanner,
 * Bildauswahl, PDF-Betrachter). Nur dann bleibt sie im Hintergrund bis zu [BACKGROUND_LOCK_MS]
 * offen; bei jedem anderen Wechsel aus der App wird der Vorstandsschlüssel sofort verworfen.
 */
object AdminAway {
    /** So lange nach [allow] darf der Wechsel in den Hintergrund kommen. */
    internal const val WINDOW_MS = 10_000L

    @Volatile
    private var allowedAt = 0L

    fun allow(now: Long = SystemClock.elapsedRealtime()) {
        allowedAt = now
    }

    /** Gilt die Erlaubnis für diesen Wechsel? Sie wird dabei verbraucht. */
    internal fun consume(now: Long): Boolean {
        val at = allowedAt
        allowedAt = 0L
        return at > 0L && now - at in 0..WINDOW_MS
    }
}

/** Status der Ausnahme, wenn die Verwaltung wegen Pause gesperrt wurde (kein Serverfehler). */
const val ADMIN_IDLE = 423

/**
 * Der große QR-Code einer Live-Versammlung ist im Vordergrund zu sehen. Nur diese Anzeige hält die
 * Sperre nach fünf Minuten auf; Bildschirm aus oder App im Hintergrund beenden das.
 */
object SaalQr {
    @Volatile
    var offen: Boolean = false
}

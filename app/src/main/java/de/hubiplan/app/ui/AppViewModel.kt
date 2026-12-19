package de.hubiplan.app.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.hubiplan.app.BuildConfig
import de.hubiplan.app.HubiplanApp
import de.hubiplan.app.calendar.DeviceCalendar
import de.hubiplan.app.data.Account
import de.hubiplan.app.data.minAndroidVersion
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.AccountStore
import de.hubiplan.app.data.Api
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.apiOrigin
import de.hubiplan.app.data.ClubLogo
import de.hubiplan.app.data.DeviceKeys
import de.hubiplan.app.data.Passkeys
import de.hubiplan.app.data.DraftStore
import de.hubiplan.app.data.KeyMaintenance
import de.hubiplan.app.data.LocalAccountData
import de.hubiplan.app.data.LoginStep
import de.hubiplan.app.data.Me
import de.hubiplan.app.data.Paired
import de.hubiplan.app.data.BrowserLogin
import de.hubiplan.app.data.BrowserLoginStore
import de.hubiplan.app.data.PairingLink
import de.hubiplan.app.data.PendingBrowserLogin
import de.hubiplan.app.data.PortalAccess
import de.hubiplan.app.data.ReceiptStore
import de.hubiplan.app.data.Theme
import de.hubiplan.app.data.normalizeServer
import de.hubiplan.app.push.PushSetup
import de.hubiplan.app.shortcut.ClubShortcut
import de.hubiplan.app.sync.SyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import de.hubiplan.app.tr
import de.hubiplan.app.trn
import de.hubiplan.app.logik.Problem
import de.hubiplan.app.logik.problem
import de.hubiplan.app.logik.sendDrafts
import de.hubiplan.app.logik.sendReceipts
import de.hubiplan.app.logik.userText

sealed interface Screen {
    data object Loading : Screen
    data object Connect : Screen
    /**
     * [problem]: warum [offline] gilt (keine Verbindung, Zeitüberschreitung, Serverfehler), damit
     * der Hinweis HUBIplan nennt und nicht das Internet, wenn der Server streikt (AND-07).
     */
    data class Main(
        val account: Account,
        val me: Me?,
        val access: PortalAccess?,
        val offline: Boolean,
        val problem: Problem? = null,
        /** Ohne Netz gestartet: Das Konto hatte zuletzt keinen Zugang zum Mitgliederbereich. */
        val ohneZugang: Boolean = false,
    ) : Screen
}

/** Schritte beim Verbinden (QR-Code oder Passwort mit 2FA). */
data class ConnectState(
    val busy: Boolean = false,
    val error: String? = null,
    val server: String = "",
    // Zweiter Faktor: Sitzung der Anmeldung, bis der Code eingegeben ist
    val pendingSession: String? = null,
    // Weiteres Konto verbinden (zurück zum bisherigen möglich)
    val adding: Boolean = false,
    // Gescannter QR-Code, wartet auf „Ja, verbinden“ (Adresse sichtbar, Härtung H3)
    val pendingPairing: PairingLink? = null,
    // Link hubiplan://anmelden einer noch unbekannten Adresse: erst nachfragen (APP-01)
    val pendingBrowserStart: String? = null,
)

/** Kennung eines Kontos für den Verwaltungszustand: Server und Gerät. */
fun accountKey(account: Account): String = "${account.server}#${account.deviceId}"

data class TodoOpenRequest(val accountId: String, val target: de.hubiplan.app.data.TodoTarget, val ready: Boolean = true)

/** Konto, mit dem die App gerade über einen Link verbunden wurde. */
data class PairedNotice(val name: String, val email: String, val server: String)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val accounts = (app as HubiplanApp).accounts
    private val store get() = accounts.activeStore()

    /** Alle Konten auf dem Gerät (Platz, Konto), für den Wechsel unter „Konto“. */
    private val _accountList = MutableStateFlow<List<Pair<Int, Account>>>(emptyList())
    val accountList: StateFlow<List<Pair<Int, Account>>> = _accountList

    val activeSlot: StateFlow<Int> = accounts.active

    private val _screen = MutableStateFlow<Screen>(Screen.Loading)
    val screen: StateFlow<Screen> = _screen

    private val _connect = MutableStateFlow(ConnectState())
    val connect: StateFlow<ConnectState> = _connect

    /** Nicht gesendete Belege früherer Anmeldungen (Quarantäne). */
    val belege = AlteBelege(app, viewModelScope, accounts)

    /**
     * Nach dem Verbinden über einen Link oder QR-Code: mit welchem Konto die App jetzt verbunden
     * ist. Wer einen fremden Link bekommen hat, sieht so, dass es nicht das eigene Konto ist, und
     * kann sofort trennen (Gesamtaudit 13.11.2026, H-07).
     */
    private val _pairedAs = MutableStateFlow<PairedNotice?>(null)
    val pairedAs: StateFlow<PairedNotice?> = _pairedAs

    fun dismissPairedAs() {
        _pairedAs.value = null
    }

    /** „Das bin ich nicht“: Konto auf diesem Gerät sofort wieder trennen. */
    fun rejectPairedAs() {
        _pairedAs.value = null
        // Nicht logout(): Die Hauptansicht ist direkt nach dem Verbinden vielleicht noch nicht da
        val slot = accounts.active.value
        val slotStore = accounts.store(slot)
        viewModelScope.launch {
            val account = slotStore.currentAccount() ?: return@launch
            if (!loggingOut.add(slot)) return@launch
            try {
                runCatching { PushSetup.disable(context, slotStore) }
                runCatching { Api(account.server, account.token).logout(account.deviceId) }
                dropSlot(slot, account, null)
            } finally {
                loggingOut.remove(slot)
            }
        }
    }

    private val _theme = MutableStateFlow<Theme?>(null)
    val theme: StateFlow<Theme?> = _theme

    /** Wappen der gewählten Einheit (Kopfzeile); null, solange keins gespeichert ist. */
    private val _logo = MutableStateFlow<Bitmap?>(null)
    val logo: StateFlow<Bitmap?> = _logo

    /** Angebot „Verein auf den Startbildschirm legen“ für den gewählten Zugang zeigen? */
    /**
     * Ein Konto wurde vom Server abgemeldet, während ein anderes übrig blieb: einmal erklären,
     * statt still zum anderen Verein zu wechseln (UX-Audit 16.11. AND-16).
     */
    data class SignedOut(val dropped: String, val now: String)

    private val _signedOut = MutableStateFlow<SignedOut?>(null)
    val signedOut: StateFlow<SignedOut?> = _signedOut

    fun signedOutSeen() {
        _signedOut.value = null
    }

    // --- Ohne Netz lesen und ungelesene Mitteilungen (UX-Audit 16.11. AND-07, AND-15) ---

    private fun accountKey(): String? =
        (screen.value as? Screen.Main)?.account?.let { LocalAccountData.key(it.server, it.deviceId) }

    /** Kennung des gezeigten Kontos für seine Ordner auf dem Gerät ([LocalAccountData.key]). */
    fun localAccountKey(): String? = accountKey()

    /** Zuletzt geladene Termine und Mitteilungen dieses Kontos. */
    fun offlineStore(): de.hubiplan.app.data.OfflineStore? =
        accountKey()?.let { de.hubiplan.app.data.OfflineStore(context, it) }

    private val _unreadCirculars = MutableStateFlow<Set<Int>>(emptySet())
    /** Nummern ungelesener Mitteilungen des gewählten Zugangs (Plakette an der Leiste). */
    val unreadCirculars: StateFlow<Set<Int>> = _unreadCirculars

    /** Nach dem Laden der Mitteilungen: für ohne Netz speichern, Ungelesenes zählen. */
    suspend fun circularsLoaded(accessId: Int, items: List<de.hubiplan.app.data.CircularItem>) {
        val key = accountKey() ?: return
        _unreadCirculars.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            de.hubiplan.app.data.OfflineStore(context, key).saveCirculars(accessId, items)
            de.hubiplan.app.data.ReadStore(context, key).unread(accessId, items.map { it.id })
        }
    }

    /** Mitteilung geöffnet: gilt auf diesem Gerät als gelesen. */
    fun circularOpened(accessId: Int, id: Int) {
        val key = accountKey() ?: return
        _unreadCirculars.value = _unreadCirculars.value - id
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { de.hubiplan.app.data.ReadStore(context, key).markRead(accessId, id) }
    }

    /** Nach dem Laden der Termine: für ohne Netz speichern. */
    suspend fun eventsLoaded(accessId: Int, items: List<de.hubiplan.app.data.Occurrence>) {
        val store = offlineStore() ?: return
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.saveEvents(accessId, items) }
        // Widgets zeigen den gewählten Zugang des Kontos, das gerade offen ist
        val main = screen.value as? Screen.Main ?: return
        if (main.access?.id != accessId) return
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            de.hubiplan.app.widget.WidgetSpeicher.schreiben(
                context,
                de.hubiplan.app.widget.WidgetRegeln.stand(
                    activeSlot.value, de.hubiplan.app.sync.RsvpActionReceiver.accountId(main.account), accessId,
                    main.access.title, items, java.time.OffsetDateTime.now(),
                ),
            )
        }
    }

    private val _shortcutOffer = MutableStateFlow(false)
    val shortcutOffer: StateFlow<Boolean> = _shortcutOffer

    /** Einstellungen des aktiven Kontos und die Sprache ([Einstellungen]). */
    val einstellungen = Einstellungen(app, viewModelScope, accounts)

    private val context get() = getApplication<Application>()

    /** Zugang zur Verwaltung: freischalten, entsperren, sperren ([Verwaltungszugang]). */
    val verwaltung = Verwaltungszugang(app, viewModelScope, accounts, screen) { reload() }
    val admin: StateFlow<AdminState> = verwaltung.state
    // Standmodus eingebettet (Schießen in der App); liegt über allen Reitern, damit die
    // Sperre der Verwaltung nach 5 Minuten Pause ihn nicht schließt
    private val _stand = MutableStateFlow<StandSession?>(null)
    val stand: StateFlow<StandSession?> = _stand
    // Stand und Pult gehen durch fremde Hände: die Verwaltung wird beim Öffnen gesperrt und
    // Tippen dort verlängert sie nicht (Sicherheitsprüfung 29.11.2026, AND-H02)
    fun openStand(session: StandSession) {
        verwaltung.lockNow()
        _stand.value = session
    }
    fun closeStand() { _stand.value = null }

    // Notenpult im Vollbild statt der Reiter (Noten in der App, N4), wie der Standmodus
    private val _pult = MutableStateFlow<PultSession?>(null)
    val pult: StateFlow<PultSession?> = _pult
    fun openPult(session: PultSession) {
        verwaltung.lockNow()
        _pult.value = session
    }

    /** Echte Bedienung zählt für die Verwaltung nur, solange weder Stand noch Pult offen ist. */
    fun userInteracted() {
        if (_stand.value == null && _pult.value == null) verwaltung.userInteracted()
    }
    fun closePult() { _pult.value = null }

    /** Stand und Pult gehören zum Konto, das sie geöffnet hat: beim Wechsel, Abmelden und
     *  Neuverbinden schließen, auch wenn das nächste Konto auf derselben Instanz liegt. */
    private fun closeFullscreen() {
        _stand.value = null
        _pult.value = null
    }
    private val _openTodo = MutableStateFlow<TodoOpenRequest?>(null)
    val openTodo: StateFlow<TodoOpenRequest?> = _openTodo
    private val _selectedTodo = MutableStateFlow<de.hubiplan.app.data.TodoTarget?>(null)
    val selectedTodo: StateFlow<de.hubiplan.app.data.TodoTarget?> = _selectedTodo
    val todoFormActive = MutableStateFlow(false)
    private val _deferredCircular = MutableStateFlow<DeferredCircular?>(null)
    val deferredCircular: StateFlow<DeferredCircular?> = _deferredCircular

    fun selectTodo(target: de.hubiplan.app.data.TodoTarget?) { _selectedTodo.value = target }
    fun todoHandled() { _openTodo.value = null }

    /** Konto an die aktuelle Verbindung binden, vor dem Öffnen Übersicht frisch laden. */
    fun openTodoNotification(accountId: String, target: de.hubiplan.app.data.TodoTarget) {
        if (todoFormActive.value) {
            _openTodo.value = TodoOpenRequest(accountId, target, ready = false)
            return
        }
        viewModelScope.launch {
            val (slot, account) = accounts.list().firstOrNull { (_, account) ->
                de.hubiplan.app.sync.RsvpActionReceiver.accountId(account) == accountId
            } ?: return@launch
            accounts.store(slot).ifCurrent(account) { accounts.setActive(slot) } ?: return@launch
            resetAdmin()
            val generation = verwaltung.generation
            refresh(account)
            if (generation == verwaltung.generation && accounts.store(slot).currentAccount()?.generation == account.generation && accounts.active.value == slot) {
                _openTodo.value = TodoOpenRequest(accountId, target)
            }
        }
    }

    /** Anderes Konto gewählt oder Konto entfernt: Verwaltung und offene Aufgabe verwerfen. */
    private fun resetAdmin() {
        _openTodo.value = null
        _selectedTodo.value = null
        todoFormActive.value = false
        verwaltung.reset()
    }

    private var backgroundSince = 0L

    /** Zählt Rückkehren in die App mit einem Stand älter als eine Minute; die Ansichten laden dann neu. */
    private val _wiederDa = MutableStateFlow(0)
    val wiederDa: StateFlow<Int> = _wiederDa

    /** Wann zuletzt alles geladen oder neu geladen wurde (monotone Uhr). */
    private var standVon = SystemClock.elapsedRealtime()

    /**
     * App geht in den Hintergrund (auch beim Sperren des Telefons). Die Verwaltung wird sofort
     * gesperrt, außer sie hat selbst gerade Kamera, Scanner, Bildauswahl oder einen Betrachter
     * geöffnet ([AdminAway.allow]); nur dann gilt die kurze Frist (Sicherheitsprüfung
     * 26.11.2026, SEC-07).
     */
    fun wentToBackground() {
        backgroundSince = SystemClock.elapsedRealtime()
        if (!AdminAway.consume(backgroundSince)) verwaltung.lockNow()
    }

    /**
     * Zurück im Vordergrund: Nach mehr als einer Minute im Hintergrund ist die Verwaltung
     * gesperrt. Die kurze Frist erlaubt das Belegfoto mit der Kamera-App.
     */
    fun cameToForeground() {
        val since = backgroundSince
        backgroundSince = 0L
        if (since > 0 && SystemClock.elapsedRealtime() - since > BACKGROUND_LOCK_MS) verwaltung.lockNow()
        verwaltung.checkIdle()
        val now = SystemClock.elapsedRealtime()
        if (standAlt(now, standVon, since)) {
            standVon = now
            _wiederDa.value++
        }
    }


    /** Darf dieses Konto Kurzmitteilungen senden (Vorstand, Zugführung)? */
    private val _canSend = MutableStateFlow(false)
    val canSend: StateFlow<Boolean> = _canSend

    /** Termin aus dem Widget „Nächster Termin“ (Konto-Kennung, Schlüssel des Termins). */
    private val _widgetTermin = MutableStateFlow<Pair<String, String>?>(null)
    val widgetTermin: StateFlow<Pair<String, String>?> = _widgetTermin
    fun openWidgetTermin(konto: String, key: String) { _widgetTermin.value = konto to key }
    fun widgetTerminHandled() { _widgetTermin.value = null }

    /** Mitteilung, die aus einer Benachrichtigung geöffnet werden soll (Zugang, Nummer). */
    private val _openRequest = MutableStateFlow<Pair<Int, Int>?>(null)
    val openRequest: StateFlow<Pair<Int, Int>?> = _openRequest

    data class DeferredCircular(val slot: Int?, val accountId: String?, val accessId: Int, val circularId: Int)
    fun clearDeferredCircular() { _deferredCircular.value = null }
    fun resumeCircular(request: DeferredCircular) {
        _deferredCircular.value = null
        if (request.accountId != null) openNotification(request.accountId, request.accessId, request.circularId)
        else request.slot?.let { openCircular(it, request.accessId, request.circularId) }
    }

    fun openCircular(slot: Int, accessId: Int, circularId: Int) {
        if (todoFormActive.value) {
            _deferredCircular.value = DeferredCircular(slot, null, accessId, circularId)
            return
        }
        _openRequest.value = accessId to circularId
        if (slot != accounts.active.value) {
            // Mitteilung eines anderen Kontos: dorthin wechseln, mit dem Zugang der Mitteilung
            viewModelScope.launch {
                accounts.store(slot).currentAccount() ?: return@launch
                accounts.store(slot).selectAccess(accessId, null)
                switchTo(slot)
            }
            return
        }
        val main = screen.value as? Screen.Main ?: return
        main.me?.portal?.firstOrNull { it.id == accessId }?.let { if (main.access?.id != it.id) selectAccess(it) }
    }

    /** Ein alter Hinweis darf keinen neu belegten Speicherplatz öffnen. */
    fun openNotification(accountId: String, accessId: Int, circularId: Int) {
        if (todoFormActive.value) {
            _deferredCircular.value = DeferredCircular(null, accountId, accessId, circularId)
            return
        }
        viewModelScope.launch {
            val (slot, account) = accounts.list().firstOrNull { (_, account) ->
                de.hubiplan.app.sync.RsvpActionReceiver.accountId(account) == accountId
            } ?: return@launch
            accounts.store(slot).ifCurrent(account) {
                if (accessId > 0) accounts.store(slot).selectAccess(accessId, null)
                accounts.setActive(slot)
            } ?: return@launch
            refresh(account)
            if (accounts.store(slot).currentAccount()?.generation == account.generation &&
                accounts.active.value == slot && accessId > 0 && circularId > 0
            ) _openRequest.value = accessId to circularId
        }
    }

    fun openHandled() {
        _openRequest.value = null
    }

    /** App-Verknüpfung „Ausweis zeigen“: Reiter „Ich“ mit großem Ausweis öffnen (Konzept app-ich). */
    private val _openCard = MutableStateFlow(false)
    val openCard: StateFlow<Boolean> = _openCard

    fun openCard() {
        _openCard.value = true
    }

    fun cardHandled() {
        _openCard.value = false
    }

    /** Geteilte Kalenderdatei (.ics): „Neuer Termin“ in der Verwaltung vorausfüllen (W4). */
    private val _sharedEvent = MutableStateFlow<de.hubiplan.app.data.IcsTermin?>(null)
    val sharedEvent: StateFlow<de.hubiplan.app.data.IcsTermin?> = _sharedEvent

    /** Meldung, wenn die geteilte Datei keinen Termin enthält. */
    private val _sharedEventError = MutableStateFlow<String?>(null)
    val sharedEventError: StateFlow<String?> = _sharedEventError

    fun openSharedEvent(text: String?) {
        viewModelScope.launch {
            // Bis 1 MB fremder Text: nicht auf dem Hauptthread lesen (AND-L03)
            val termin = text?.let { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { de.hubiplan.app.data.IcsLeser.lesen(it) } }
            if (termin == null) {
                _sharedEventError.value = tr("In der Datei ist kein Termin, den HUBIplan übernehmen kann.")
            } else {
                _sharedEvent.value = termin
            }
        }
    }

    fun sharedEventHandled() {
        _sharedEvent.value = null
    }

    fun sharedEventErrorShown() {
        _sharedEventError.value = null
    }

    /** Nach Änderungen (Rückmeldung, Einstellung) Kalender und Hinweise aktualisieren. */
    fun syncSoon() = SyncWorker.now(context)

    /** Hinweise der Verwaltung auf diesem Gerät; der Schalter gilt am Server je Gerät. */
    fun setAdminPush(enabled: Boolean) {
        val main = screen.value as? Screen.Main ?: return
        val account = main.account
        viewModelScope.launch {
            val device = runCatching { Api(account.server, account.token).setAdminPush(enabled) }.getOrNull() ?: return@launch
            val now = screen.value as? Screen.Main ?: return@launch
            if (now.account.server == account.server && now.account.deviceId == account.deviceId && now.me != null) {
                _screen.value = now.copy(me = now.me.copy(device = device))
            }
        }
    }

    // Verbinden-Link, der vor dem Laden des Kontos ankam (App über den Link gestartet)
    private var started = false
    private var startLink: String? = null

    init {
        viewModelScope.launch {
            // Gemerkte Vereinsfarben zuerst, vor allen Aufräumarbeiten: sonst zeigt der
            // Ladebildschirm kurz Hubi-Grün und dann die Vereinsfarbe (Ralf 10.12.2026)
            _theme.value = store.cachedTheme.first()
            // Aktives Konto fehlt (abgemeldet), aber andere sind da: zum ersten wechseln
            if (store.currentAccount() == null) {
                accounts.list().firstOrNull()?.let { accounts.setActive(it.first) }
                _theme.value = store.cachedTheme.first()
            }
            // Fachfrage FQ24: nach 120 Tagen und Unlesbares endgültig löschen, dann fragen
            belege.checkAtStart()
            loadAccounts()
            val account = store.account.first()
            started = true
            val link = startLink
            startLink = null
            when {
                link != null -> showPairingLink(link, adding = account != null)
                account == null -> _screen.value = Screen.Connect
                else -> refresh(account)
            }
        }
    }

    private suspend fun loadAccounts() {
        _accountList.value = accounts.list()
    }

    private suspend fun switchTo(slot: Int) {
        accounts.setActive(slot)
        Entwurfsstand.verwerfen()
        closeFullscreen()
        _canSend.value = false
        _unreadCirculars.value = emptySet()
        resetAdmin()
        _theme.value = store.cachedTheme.first()
        _logo.value = null
        _shortcutOffer.value = false
        loadAccounts()
        val account = store.currentAccount()
        if (account == null) _screen.value = Screen.Connect else refresh(account)
    }

    /** Zu einem anderen Konto (andere Instanz) wechseln. */
    fun switchAccount(slot: Int) {
        if (slot == accounts.active.value) return
        viewModelScope.launch { switchTo(slot) }
    }

    /** Weiteres Konto verbinden (QR-Code oder Anmeldung einer anderen Instanz). */
    fun addAccount() {
        _connect.value = ConnectState(adding = true)
        _screen.value = Screen.Connect
    }

    /** Verbinden abbrechen: zurück zum bisherigen Konto. */
    fun cancelAdd() {
        viewModelScope.launch {
            _connect.value = ConnectState()
            val account = store.currentAccount()
            if (account == null) _screen.value = Screen.Connect else refresh(account)
        }
    }

    /** Konto ist weg (abgemeldet, ungültig): zum nächsten wechseln oder Verbinden zeigen. */
    /**
     * Konto auf [slot] entfernen. Mit [expected] nur, wenn dort noch genau dieses Konto liegt:
     * Eine verspätete Abmeldung von A darf nie das inzwischen gewählte Konto B löschen
     * (Gesamtaudit 01.11., GA-F03). War [slot] nicht mehr aktiv, bleibt das aktive Konto stehen.
     */
    private suspend fun dropSlot(slot: Int, expected: Account?, error: String?) {
        val slotStore = accounts.store(slot)
        val current = slotStore.currentAccount() ?: return
        if (expected != null &&
            current.generation != expected.generation
        ) {
            return
        }
        val wasActive = accounts.active.value == slot
        val server = current.server
        var pushCleanup: (suspend () -> Unit)? = null
        val removed = accounts.remove(slot, current) {
            // Selbst abgemeldet (nach der Rückfrage „senden oder verwerfen“): alle lokalen Daten
            // und Schlüssel löschen (AND-S02). Vom Server abgemeldet: ungesendete Belege in die
            // Quarantäne, sie kommen nach erneuter Anmeldung zurück (Fachfrage 16, Audit 31.10.)
            de.hubiplan.app.sync.Kontobereinigung.local(context, current, byServer = error != null)
            if (wasActive) resetAdmin()
            pushCleanup = PushSetup.detach(context, slotStore)
            runCatching { DeviceCalendar(context).removeCalendarsExcept(emptySet(), server) }
        }
        if (!removed) return
        if (wasActive) closeFullscreen()
        runCatching { pushCleanup?.invoke() }
        // Speicher der eingebetteten Webansicht (Standmodus) nicht über die Abmeldung hinaus
        // behalten (Gesamtaudit 19.11.2026, S-09)
        de.hubiplan.app.sync.Kontobereinigung.webData(context, server, accounts.list().map { it.second })
        if (!wasActive) {
            loadAccounts()
            return
        }
        val next = accounts.list().firstOrNull()
        if (next != null) {
            // Vom Server abgemeldet (nicht selbst): sagen, warum jetzt ein anderes Konto zu sehen ist
            if (error != null) _signedOut.value = SignedOut(accountLabel(current), accountLabel(next.second))
            switchTo(next.first)
        } else {
            SyncWorker.cancel(context)
            loadAccounts()
            _theme.value = null
            _logo.value = null
            _shortcutOffer.value = false
            _connect.value = ConnectState(error = error, server = server)
            _screen.value = Screen.Connect
        }
    }

    private fun accountLabel(a: Account): String =
        "${a.display.ifBlank { a.email }} · ${a.server.removePrefix("https://")}"

    fun api(): Api? = (screen.value as? Screen.Main)?.account?.let { Api(it.server, it.token) }

    private val deviceName: String
        get() = listOf(Build.MANUFACTURER.replaceFirstChar { it.uppercase() }, Build.MODEL)
            .distinct().joinToString(" ").take(100)

    // Jede Aktualisierung bekommt eine Nummer; eine ältere (z. B. vor einem Kontowechsel
    // gestartet) schreibt nach ihren Netzaufrufen nichts mehr (Gesamtaudit 31.10.b, C-F03)
    private var refreshGeneration = 0

    private suspend fun refresh(account: Account) {
        standVon = SystemClock.elapsedRealtime()
        val target = store // Konto dieser Aktualisierung, auch wenn inzwischen gewechselt wird
        // Ohne Netz in der gemerkten Verwaltung: beim erneuten Laden dort bleiben
        val ohneZugang = (_screen.value as? Screen.Main)?.takeIf { it.account == account }?.ohneZugang == true
        val generation = target.ifCurrent(account) {
            ++refreshGeneration
            _screen.value = Screen.Main(account, null, null, offline = false, ohneZugang = ohneZugang)
            refreshGeneration
        } ?: return
        val current: suspend () -> Boolean = {
            generation == refreshGeneration && accounts.active.value == target.slot &&
                target.currentAccount()?.generation == account.generation
        }
        try {
            val me = Api(account.server, account.token).me()
            if (!current()) return
            val access = me.portal.firstOrNull { it.id == account.selectedAccess } ?: me.portal.firstOrNull()
            target.ifCurrent(account) {
                if (generation != refreshGeneration || accounts.active.value != target.slot) return@ifCurrent
                _screen.value = Screen.Main(account, me, access, offline = false)
                access?.let { applyAccess(it, target) }
            } ?: return
            updateLogos(account, me.portal, target)
            if (!current()) return
            target.ifCurrent(account) { access?.let { showLogo(account, it) } }
            // Ungelesene Mitteilungen für die Leiste, ohne den Reiter zu öffnen (AND-15)
            access?.let { a ->
                runCatching { Api(account.server, account.token).circulars(a.id) }.getOrNull()
                    ?.let { if (current()) circularsLoaded(a.id, it) }
            }
            if (!current()) return
            SyncWorker.schedule(context)
            SyncWorker.now(context)
            einstellungen.syncLanguage()
            for (s in accounts.allStores()) runCatching { PushSetup.refresh(context, s) }
            val canSend = runCatching { Api(account.server, account.token).senders().senders.isNotEmpty() }.getOrDefault(false)
            if (!current()) return
            _canSend.value = canSend
            verwaltung.load(account, target) { current() }
            // Härtung H7: Schlüsselpaar nachmelden, Geräteschlüssel erneuern, wenn fällig
            runCatching { KeyMaintenance(context, accounts).maintain(target, me.device, account) }
        } catch (e: ApiException) {
            if (e.status == 401) {
                // Gerät abgemeldet (im Browser, Passwort geändert, lange nicht genutzt). Nur
                // dieses Konto entfernen, nie ein inzwischen gewähltes anderes.
                if (current()) dropSlot(target.slot, account, e.message)
            } else if (current()) {
                // Konto nur mit Verwaltung: mit der gemerkten Übersicht bleibt sie ohne Netz erreichbar
                val gemerkt = withContext(Dispatchers.IO) {
                    de.hubiplan.app.data.OfflineStore(context, LocalAccountData.key(account.server, account.deviceId)).verwaltung()
                }?.takeIf { it.zugaenge == 0 && it.overview.allUnits.isNotEmpty() }
                if (!current()) return
                _screen.value = Screen.Main(account, null, null, offline = true, problem = e.problem(), ohneZugang = gemerkt != null)
                if (gemerkt != null && verwaltung.state.value.let { it.owner != accountKey(account) || it.overview == null }) {
                    verwaltung.showSaved(account, target, gemerkt.overview) { current() }
                }
            }
        }
    }

    fun reload() {
        val main = screen.value as? Screen.Main ?: return
        viewModelScope.launch { refresh(main.account) }
    }

    private suspend fun applyAccess(access: PortalAccess, target: AccountStore = store) {
        target.selectAccess(access.id, access.theme)
        if (target.slot == accounts.active.value) {
            _theme.value = access.theme
            target.currentAccount()?.let { showLogo(it, access) }
        }
    }

    /** Wappen aller Zugänge dieses Kontos laden, wenn neu oder geändert; Verknüpfungen anpassen. */
    private suspend fun updateLogos(account: Account, accesses: List<PortalAccess>, target: AccountStore) {
        val api = Api(account.server, account.token)
        withContext(Dispatchers.IO) {
            for (a in accesses) {
                val url = a.theme?.logoUrl
                if (ClubLogo.isCurrent(context, account, a.id, url)) continue
                val bytes = url?.let { api.image(it) }
                // Nicht erreichbar: beim nächsten Mal erneut versuchen
                if (url != null && bytes == null) continue
                target.ifCurrent(account) { runCatching { ClubLogo.save(context, account, a.id, url, bytes) } }
            }
            target.ifCurrent(account) {
                runCatching { ClubShortcut.refresh(context, account, accesses) }
                runCatching { de.hubiplan.app.shortcut.CardShortcut.update(context, accesses.any { it.hasCard }) }
            }
        }
    }

    private suspend fun showLogo(account: Account, access: PortalAccess) {
        _logo.value = withContext(Dispatchers.IO) { ClubLogo.load(context, account, access.id) }
        val id = ClubShortcut.id(account, access.id)
        _shortcutOffer.value = ClubShortcut.supported(context) &&
            !ClubShortcut.isPinned(context, account, access.id) &&
            !shortcutDeclined(id) &&
            // Einmal gezeigt genügt; in derselben Sitzung bleibt es bis „Hinzufügen“/„Nicht jetzt“ (A-15)
            (id in shortcutShownNow || !shortcutPrefs.getBoolean("$id$SHORTCUT_SEEN", false))
    }

    // Verknüpfungsangebote, die in dieser Sitzung schon zu sehen waren
    private val shortcutShownNow = mutableSetOf<String>()

    /** Das Angebot war zu sehen: beim nächsten Start nicht erneut zeigen (UX-Audit 08.11. A-15). */
    fun shortcutOfferSeen() {
        val main = screen.value as? Screen.Main ?: return
        val access = main.access ?: return
        val id = ClubShortcut.id(main.account, access.id)
        shortcutShownNow += id
        shortcutPrefs.edit().putBoolean("$id$SHORTCUT_SEEN", true).apply()
    }

    private val SHORTCUT_SEEN = "#gesehen"

    private val shortcutPrefs get() = context.getSharedPreferences("verknuepfungen", android.content.Context.MODE_PRIVATE)

    private fun shortcutDeclined(id: String) = shortcutPrefs.getBoolean(id, false)

    /** Verknüpfung mit Wappen und Namen der gewählten Einheit auf den Startbildschirm legen. */
    fun pinShortcut(): Boolean {
        val main = screen.value as? Screen.Main ?: return false
        val access = main.access ?: return false
        val ok = ClubShortcut.request(context, main.account, access)
        // Einmal angeboten genügt; Android fragt selbst nach, ob sie wirklich angelegt wird
        dismissShortcutOffer()
        return ok
    }

    /** Angebot für diesen Zugang nicht mehr zeigen (unter „Konto“ bleibt der Knopf). */
    fun dismissShortcutOffer() {
        val main = screen.value as? Screen.Main ?: return
        val access = main.access ?: return
        shortcutPrefs.edit().putBoolean(ClubShortcut.id(main.account, access.id), true).apply()
        _shortcutOffer.value = false
    }

    /** Aus einer Verknüpfung: das Konto mit dieser Prüfsumme und den Zugang öffnen. */
    fun openShortcut(accountId: String, accessId: Int) {
        viewModelScope.launch {
            val slot = accounts.list().firstOrNull { (_, a) -> ClubShortcut.accountId(a) == accountId }?.first ?: return@launch
            if (slot != accounts.active.value) {
                accounts.store(slot).selectAccess(accessId, null)
                switchTo(slot)
                return@launch
            }
            val main = screen.value as? Screen.Main
            val target = main?.me?.portal?.firstOrNull { it.id == accessId }
            if (target != null) {
                if (main.access?.id != target.id) selectAccess(target)
            } else {
                // Noch beim Laden: Auswahl merken und neu laden (die laufende Aktualisierung verfällt)
                store.selectAccess(accessId, null)
                store.currentAccount()?.let { refresh(it) }
            }
        }
    }

    fun selectAccess(access: PortalAccess) {
        val main = screen.value as? Screen.Main ?: return
        if (_selectedTodo.value?.scope == "p" && _selectedTodo.value?.unitId != access.id) _selectedTodo.value = null
        _screen.value = main.copy(access = access)
        viewModelScope.launch { applyAccess(access) }
    }

    fun clearError() {
        _connect.value = _connect.value.copy(error = null)
    }

    fun scanned(text: String) {
        val link = PairingLink.parse(text)
        if (link == null) {
            _connect.value = _connect.value.copy(
                error = tr("Das ist kein QR-Code von HUBIplan. Bitte den Code unter „Mein Konto › App & andere Instanzen“ scannen."),
            )
            return
        }
        // Erst nachfragen: ein untergeschobener QR-Code einer fremden Adresse fällt so auf
        _connect.value = _connect.value.copy(pendingPairing = link, error = null)
    }

    /**
     * Link „In der HUBIplan-App öffnen“ (X-04). Wie beim QR-Code erst nachfragen; ist schon ein
     * Konto verbunden, wird daraus „Weiteres Konto verbinden“ (bei derselben Adresse: neu verbinden).
     */
    fun openPairingLink(text: String) {
        if (!started) {
            startLink = text
            return
        }
        showPairingLink(text, adding = screen.value is Screen.Main || _connect.value.adding)
    }

    private fun showPairingLink(text: String, adding: Boolean) {
        BrowserLogin.parseStart(text)?.let { server ->
            ++refreshGeneration
            _connect.value = ConnectState(adding = adding, server = server, pendingBrowserStart = server)
            _screen.value = Screen.Connect
            return
        }
        val link = PairingLink.parse(text)
        // Laufende Aktualisierung darf den Verbinden-Bildschirm nicht mehr überschreiben
        ++refreshGeneration
        _connect.value = ConnectState(
            adding = adding,
            pendingPairing = link,
            error = if (link == null) tr("Dieser Link zum Verbinden ist ungültig oder unvollständig. Bitte in HUBIplan unter „Mein Konto › App & andere Instanzen“ neu erzeugen.") else null,
        )
        _screen.value = Screen.Connect
    }

    fun confirmPairing() {
        val link = _connect.value.pendingPairing ?: return
        _connect.value = _connect.value.copy(pendingPairing = null)
        // Hat die App den Code selbst im Browser angefordert, gehört das Geheimnis dazu (APP-01)
        val loginStore = BrowserLoginStore(getApplication())
        val verifier = BrowserLogin.verifierFor(loginStore.load(), link.server, System.currentTimeMillis()).orEmpty()
        loginStore.clear()
        run(link.server, viaLink = true) { api, key ->
            api.pair(code = link.code, deviceName = deviceName, appVersion = appVersion, deviceKey = key(), verifier = verifier)
        }
    }

    /**
     * Im Browser anmelden (auch mit Passkey): Geheimnis erzeugen, merken und
     * /app/anmelden?challenge=… öffnen. Nach „Verbinden“ kommt hubiplan://verbinden zurück.
     * Liefert die zu öffnende Adresse, null bei ungültiger Adresse (Fehler steht im Zustand).
     */
    fun browserLoginUrl(serverInput: String): String? {
        val server = normalizeServer(serverInput)
        if (server == null) {
            _connect.value = _connect.value.copy(error = tr("Bitte die Adresse von HUBIplan angeben, z. B. verein.example.de."))
            return null
        }
        val verifier = BrowserLogin.newVerifier()
        BrowserLoginStore(getApplication()).save(PendingBrowserLogin(server, verifier, System.currentTimeMillis()))
        _connect.value = _connect.value.copy(server = server, error = null, pendingBrowserStart = null)
        return BrowserLogin.url(server, BrowserLogin.challenge(verifier))
    }

    /** Adresse aus hubiplan://anmelden: schon mit einem Konto verbunden? Dann ohne Rückfrage. */
    fun isKnownServer(server: String): Boolean = _accountList.value.any { it.second.server == server }

    fun cancelBrowserStart() {
        _connect.value = _connect.value.copy(pendingBrowserStart = null)
    }

    fun cancelPairing() {
        _connect.value = _connect.value.copy(pendingPairing = null)
        // Den Prüfwert einer angefangenen Anmeldung im Browser nicht liegen lassen (SEC-08)
        runCatching { de.hubiplan.app.data.BrowserLoginStore(context).clear() }
    }

    fun login(serverInput: String, email: String, password: String) {
        val server = normalizeServer(serverInput)
        if (server == null) {
            _connect.value = _connect.value.copy(error = tr("Bitte die Adresse von HUBIplan angeben, z. B. verein.example.de."))
            return
        }
        _connect.value = _connect.value.copy(server = server)
        run(server) { api, key ->
            when (val step = api.login(email.trim(), password)) {
                is LoginStep.Done -> api.createDevice(step.sessionToken, deviceName, appVersion, key())
                is LoginStep.NeedsCode -> {
                    _connect.value = _connect.value.copy(pendingSession = step.sessionToken)
                    null
                }
            }
        }
    }

    /** Mit einem Passkey dieser Adresse verbinden ([activity] für die Auswahl des Passkeys). */
    fun loginWithPasskey(serverInput: String, activity: Context) {
        val server = normalizeServer(serverInput)
        if (server == null) {
            _connect.value = _connect.value.copy(error = tr("Bitte die Adresse von HUBIplan angeben, z. B. verein.example.de."))
            return
        }
        _connect.value = _connect.value.copy(server = server)
        run(server) passkey@{ api, key ->
            if ("android" !in api.instance().passkey) {
                throw ApiException(0, tr("Diese HUBIplan-Adresse hat die App noch nicht für Passkeys freigegeben. Bitte mit QR-Code oder Passwort verbinden."))
            }
            val start = api.passkeyBegin()
            val answer = try {
                Passkeys.get(activity, api.server, start.options)
            } catch (e: Passkeys.Cancelled) {
                return@passkey null
            }
            api.passkeyLogin(start, answer, deviceName, appVersion, key())
        }
    }

    fun secondFactor(code: String) {
        val state = _connect.value
        val session = state.pendingSession ?: return
        run(state.server) { api, key ->
            when (val step = api.secondFactor(session, code.trim())) {
                is LoginStep.Done -> api.createDevice(step.sessionToken, deviceName, appVersion, key())
                is LoginStep.NeedsCode -> throw ApiException(400, tr("Der Code stimmt nicht. Bitte erneut versuchen."))
            }
        }
    }

    fun cancelSecondFactor() {
        _connect.value = _connect.value.copy(pendingSession = null, error = null)
    }

    /** [action] bekommt die Api und eine Funktion, die das Geräteschlüsselpaar erzeugt (H7). */
    private fun run(server: String, viaLink: Boolean = false, action: suspend (Api, suspend () -> DeviceKeys.PublicKeys) -> Paired?) {
        _connect.value = _connect.value.copy(busy = true, error = null, server = server)
        viewModelScope.launch {
            val alias = DeviceKeys.newAlias()
            var created = false
            val key: suspend () -> DeviceKeys.PublicKeys = {
                // Ohne Keystore-Schlüssel (sehr alte Geräte) verbindet die App wie bisher
                withContext(Dispatchers.Default) {
                    runCatching {
                        DeviceKeys.create(alias, admin = false, strongBox = DeviceKeys.hasStrongBox(context.packageManager))
                    }.getOrNull()
                }?.also { created = true } ?: DeviceKeys.PublicKeys()
            }
            try {
                val api = Api(server)
                val instance = api.instance()
                if (instance.product != "HUBIplan") throw ApiException(0, tr("Unter dieser Adresse läuft kein HUBIplan."))
                if (instance.minAndroidVersion > BuildConfig.VERSION_CODE) {
                    throw ApiException(0, tr("Bitte die App aktualisieren, diese Version wird von HUBIplan nicht mehr unterstützt."))
                }
                val paired = action(api, key)
                if (paired == null && created) DeviceKeys.delete(alias)
                if (paired != null) {
                    val slot = accounts.slotFor(server)
                    val target = accounts.store(slot)
                    val previous = target.currentAccount()
                    previous?.let { old ->
                        // Dieselbe Instanz neu verbunden: altes Gerät abmelden
                        runCatching { PushSetup.disable(context, target) }
                        runCatching { Api(old.server, old.token).logout(old.deviceId) }
                        // und wie beim Abmelden durch den Server aufräumen: Ausweise, Stand,
                        // Noten und Zwischenspeicher weg, ungesendete Belege in die Quarantäne
                        // (gleiches Mitglied holt sie gleich zurück); Verwaltung sofort zu, das
                        // Konto wird gleich ohnehin das gewählte (Sicherheitsprüfung 29.11.2026, AND-H03)
                        withContext(Dispatchers.IO) {
                            de.hubiplan.app.sync.Kontobereinigung.local(context, old, byServer = true)
                        }
                        resetAdmin()
                    }
                    target.save(server, paired, alias.takeIf { created })
                    if (previous != null) {
                        val others = accounts.list().filter { it.first != slot }.map { it.second }
                        de.hubiplan.app.sync.Kontobereinigung.webData(context, previous.server, others)
                    }
                    // Belege aus einer früheren Anmeldung desselben Mitglieds zurückholen (Fachfrage 16)
                    target.currentAccount()?.let { now ->
                        val back = withContext(Dispatchers.IO) {
                            runCatching {
                                LocalAccountData.adopt(context, LocalAccountData.key(now.server, now.deviceId), now.server, now.email)
                            }.getOrDefault(0)
                        }
                        belege.restored(back)
                    }
                    accounts.setActive(slot)
                    closeFullscreen()
                    if (viaLink) _pairedAs.value = PairedNotice(paired.user.display, paired.user.email, server)
                    _connect.value = ConnectState()
                    _theme.value = null
                    loadAccounts()
                    refresh(target.currentAccount() ?: return@launch)
                } else {
                    _connect.value = _connect.value.copy(busy = false)
                }
            } catch (e: ApiException) {
                if (created) DeviceKeys.delete(alias)
                _connect.value = _connect.value.copy(busy = false, error = e.userText())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Unerwartete Fehler (z. B. falsch geformte Antwort) dürfen die App nicht beenden (Audit F03)
                if (created) runCatching { DeviceKeys.delete(alias) }
                _connect.value = _connect.value.copy(
                    busy = false,
                    error = tr("Die Antwort des Servers war unverständlich. Bitte später erneut versuchen."),
                )
            }
        }
    }

    /** Dieses Konto vom Gerät abmelden; andere Konten bleiben. */
    /** Noch nicht gesendete Buchungen und Quittungen dieses Kontos (UX-Audit 31.10. A14, F07). */
    suspend fun pendingLocalItems(): Int {
        val current = store.currentAccount() ?: return 0
        val key = LocalAccountData.key(current.server, current.deviceId)
        return withContext(Dispatchers.IO) {
            runCatching { DraftStore(context, key).count() + ReceiptStore(context, key).count() }.getOrDefault(0)
        }
    }

    /**
     * Vor dem Abmelden die unversandten Buchungen und Quittungen senden (Fachfrage 8, 31.10.b).
     * Rückgabe: Hinweis, wenn etwas übrig bleibt; null, wenn alles gesendet ist.
     */
    suspend fun sendPendingBeforeLogout(): String? {
        val current = store.currentAccount() ?: return null
        val api = verwaltung.api()
            ?: return tr("Die Verwaltung ist gesperrt. Bitte unter „Verwaltung“ entsperren und dann noch einmal abmelden.")
        val key = LocalAccountData.key(current.server, current.deviceId)
        val units = verwaltung.state.value.overview?.allUnits.orEmpty()
        return withContext(Dispatchers.IO) {
            val drafts = DraftStore(context, key)
            val receipts = ReceiptStore(context, key)
            val ids = (drafts.list().map { it.unitId } + receipts.list().map { it.unitId }).distinct()
            for (id in ids) {
                val unit = units.firstOrNull { it.id == id } ?: continue
                val client = AdminClient(api, id, verwaltung::use, unit.scope, key)
                try {
                    sendDrafts(client, drafts)
                    sendReceipts(client, receipts)
                } catch (e: ApiException) {
                    return@withContext e.userText()
                }
            }
            val left = runCatching { drafts.count() + receipts.count() }.getOrDefault(0)
            if (left > 0) {
                trn("1 Vorgang konnte nicht gesendet werden (z. B. ohne Verbindung oder mit Fehler). Bitte unter Verwaltung › Kasse prüfen.", "{n} Vorgänge konnten nicht gesendet werden (z. B. ohne Verbindung oder mit Fehler). Bitte unter Verwaltung › Kasse prüfen.", left)
            } else {
                null
            }
        }
    }

    /** Plätze, deren Abmeldung gerade läuft (zweimal tippen meldet nicht zweimal ab). */
    private val loggingOut = mutableSetOf<Int>()

    fun logout() {
        val main = screen.value as? Screen.Main ?: return
        // Konto und Platz jetzt festhalten: Bis Push und Server antworten, kann ein anderes
        // Konto gewählt sein (GA-F03)
        val slot = accounts.active.value
        val slotStore = accounts.store(slot)
        val account = main.account
        if (!loggingOut.add(slot)) return
        Entwurfsstand.verwerfen()
        viewModelScope.launch {
            try {
                // Auch ohne Netz lokal abmelden; der Server lässt den Schlüssel sonst nach 180 Tagen verfallen
                runCatching { PushSetup.disable(context, slotStore) }
                runCatching { Api(account.server, account.token).logout(account.deviceId) }
                dropSlot(slot, account, null)
            } finally {
                loggingOut.remove(slot)
            }
        }
    }

    /**
     * Geräteschlüssel ungültig geworden (z. B. im Browser abgemeldet). Entfernt wird nur das Konto,
     * dessen Anfrage abgelehnt wurde; kommt die Antwort erst nach einem Kontowechsel an, bleibt
     * das neue Konto unberührt (Audit 02.11., WA-V01).
     */
    fun deviceRevoked(e: ApiException) {
        val slot = accounts.active.value
        viewModelScope.launch {
            val active = accounts.store(slot).currentAccount() ?: return@launch
            if (e.origin != null && e.origin != apiOrigin(active.server, active.token)) return@launch
            dropSlot(slot, active, e.message)
        }
    }

    private val appVersion: String get() = BuildConfig.VERSION_CODE.toString()
}

/** Länger im Hintergrund als das: Verwaltung beim Zurückkommen gesperrt (Fachfrage 18). */
const val BACKGROUND_LOCK_MS = 60_000L

/** Ab diesem Alter gilt der Stand der Ansichten bei der Rückkehr in die App als alt. */
const val STAND_ALT_MS = 60_000L

/**
 * Zurück im Vordergrund ([imHintergrundSeit] > 0) und zuletzt vor mehr als einer Minute geladen:
 * Die sichtbaren Ansichten laden still neu. Kein Zeittakt, nur bei der Rückkehr.
 */
internal fun standAlt(now: Long, standVon: Long, imHintergrundSeit: Long): Boolean =
    imHintergrundSeit > 0 && now - standVon > STAND_ALT_MS

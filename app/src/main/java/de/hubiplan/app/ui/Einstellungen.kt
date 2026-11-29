package de.hubiplan.app.ui

import android.content.Context
import de.hubiplan.app.calendar.DeviceCalendar
import de.hubiplan.app.data.Accounts
import de.hubiplan.app.data.Api
import de.hubiplan.app.data.AppSettings
import de.hubiplan.app.push.PushSetup
import de.hubiplan.app.sync.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Einstellungen des aktiven Kontos auf diesem Gerät (Kalender, Erinnerung, Push, Leiste,
 * Darstellung) und die Sprache des Kontos. Teil des [AppViewModel].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Einstellungen(
    private val context: Context,
    private val scope: CoroutineScope,
    private val accounts: Accounts,
) {
    private val store get() = accounts.activeStore()

    val settings: StateFlow<AppSettings> = accounts.active
        .flatMapLatest { accounts.store(it).settings }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    // Wählbare Sprachen (vom zuerst verbundenen Konto, Fachfrage F6); leer: keine Auswahl
    private val _languages = MutableStateFlow<List<de.hubiplan.app.data.LanguageOption>>(emptyList())
    val languages: StateFlow<List<de.hubiplan.app.data.LanguageOption>> = _languages

    /** Sprache des zuerst verbundenen Kontos lesen und übernehmen. */
    suspend fun syncLanguage() {
        val first = accounts.allStores().firstNotNullOfOrNull { it.account.first() } ?: return
        val state = runCatching { Api(first.server, first.token).language() }.getOrNull() ?: return
        _languages.value = state.languages
        de.hubiplan.app.Texte.kontoSprache(context, state.language)
        // Namen der Benachrichtigungskanäle in der neuen Sprache
        de.hubiplan.app.sync.Notifications.createChannels(context)
    }

    /** Sprache im Konto ändern (gilt auch im Browser) und sofort anzeigen. */
    fun setLanguage(code: String) {
        scope.launch {
            val first = accounts.allStores().firstNotNullOfOrNull { it.account.first() } ?: return@launch
            val state = runCatching { Api(first.server, first.token).setLanguage(code) }.getOrNull()
            de.hubiplan.app.Texte.kontoSprache(context, state?.language ?: code)
            // Namen der Benachrichtigungskanäle in der neuen Sprache
            de.hubiplan.app.sync.Notifications.createChannels(context)
            state?.let { _languages.value = it.languages }
        }
    }

    /** Push über eine UnifiedPush-App oder Google einschalten oder (null) abschalten. */
    fun setPushDistributor(pkg: String?) {
        scope.launch {
            if (pkg == null) PushSetup.turnOff(context, store) else PushSetup.enable(context, store, pkg)
            // Ohne Push öfter abgleichen (UnifiedPush meldet seinen Endpunkt später; der Abgleich prüft erneut)
            SyncWorker.schedule(context)
        }
    }

    fun setCalendarOn(on: Boolean) {
        scope.launch {
            store.setCalendarOn(on)
            if (!on) store.currentAccount()?.let { DeviceCalendar(context).removeCalendarsExcept(emptySet(), it.server) }
            SyncWorker.now(context)
        }
    }

    fun setReminderMinutes(minutes: Int?) {
        scope.launch {
            store.setReminderMinutes(minutes)
            SyncWorker.now(context)
        }
    }

    fun setRsvpHints(on: Boolean) {
        scope.launch { store.setRsvpHints(on) }
    }

    /** Fünfter Reiter der Leiste: Name des Reiters, leer für die Vorgabe je Rolle. */
    fun setFifthTab(name: String) {
        scope.launch { store.setFifthTab(name) }
    }

    fun setAppearance(wahl: String) {
        scope.launch { store.setAppearance(wahl) }
    }

    fun setIntroSeen(stand: Int) {
        scope.launch { store.setIntroSeen(stand) }
    }
}

package de.hubiplan.app.ui

import androidx.compose.ui.autofill.ContentType
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.hubiplan.app.trn
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.AdminTask
import de.hubiplan.app.data.AdminUnit
import de.hubiplan.app.data.LastUnitStore
import de.hubiplan.app.data.MenuGroup
import de.hubiplan.app.data.Api
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.CardCheck
import de.hubiplan.app.data.DraftStore
import de.hubiplan.app.data.ReceiptStore
import de.hubiplan.app.data.serverLink
import kotlinx.coroutines.launch
import de.hubiplan.app.tr

/** Derselbe Zustandshalter für die produktive Sicherheitssperre und deren Gerätetest. */
@Composable
internal fun rememberAdminDraftState(key: String): androidx.compose.runtime.saveable.SaveableStateHolder {
    val retained = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    rememberFormDraft(Unit, onDiscard = { retained.removeState(key) })
    return retained
}

/**
 * Reiter „Verwaltung“ (Schritt A8): nur für Konten mit Verwaltungsrechten. Erst nach dem
 * Freischalten (Passwort + 2FA) und jedes Mal nach Fingerabdruck/PIN; keine Bildschirmfotos.
 */
@Composable
internal fun AdminPane(
    main: Screen.Main,
    vm: AppViewModel,
    /** Reiter der Leiste für Konten ohne Mitgliederbereich; null: die ganze Verwaltung */
    reiter: VerwaltungReiter? = null,
    /** Meldet die gewählte Einheit, damit die Leiste deren Reiter zeigt */
    onUnit: ((AdminUnit) -> Unit)? = null,
) {
    val context = LocalContext.current
    val actionMessages = LocalActionMessages.current
    val state by vm.admin.collectAsStateWithLifecycle()
    val retainedKey = "${main.account.server}-${main.account.deviceId}"
    val retained = rememberAdminDraftState(retainedKey)
    // Im Verwaltungsbereich keine Bildschirmfotos und keine Vorschau im App-Wechsler
    SichtschutzErzwingen()
    // Beim Öffnen und nach Rückkehr in die App: nach 5 Minuten Pause neu entsperren
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var resumed by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                vm.verwaltung.checkIdle()
                resumed++
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // Geschlossene Verwaltung: beim Öffnen des Reiters und nach der Rückkehr in die App neu lesen
    LaunchedEffect(resumed, reiter?.key) { vm.verwaltung.recheck() }
    // Auch bei offener Ansicht im Vordergrund nach 5 Minuten Pause sperren (AND-S01)
    LaunchedEffect(Unit) {
        while (true) {
            vm.verwaltung.checkIdle()
            kotlinx.coroutines.delay(15_000)
        }
    }
    val overview = state.overview
    if (overview == null || overview.allUnits.isEmpty()) {
        Notice(tr("Die Aufgabe oder der Verwaltungsbereich ist nicht verfügbar. Bitte Verbindung und Berechtigung prüfen."), tr("Erneut laden"), vm::reload)
        return
    }
    // Nach der Rückkehr aus den Einstellungen erneut prüfen (UX-Audit 08.11. A-17)
    val screenLock = remember(resumed) { DeviceUnlock.available(context) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        when {
            !overview.twoFactor && !overview.passkey -> Notice(
                tr("Für die Verwaltung in der App ist die Zwei-Faktor-Anmeldung nötig. Bitte im Browser unter „Mein Konto › Anmeldung & Sicherheit“ einrichten, danach hier freischalten."),
                tr("Mein Konto öffnen"),
            ) { openInBrowser(context, "${main.account.server}/mein-konto/anmeldung", actionMessages) }
            !screenLock -> Notice(
                tr("Für die Verwaltung braucht das Gerät eine Bildschirmsperre (PIN, Muster oder Fingerabdruck)."),
                tr("Bildschirmsperre einrichten"),
            ) { DeviceUnlock.openSetup(context) }
            !state.sealed -> UnlockForm(state, vm, withCode = overview.twoFactor, withPasskey = overview.passkey)
            state.token == null -> Column(
                Modifier.widthIn(max = 520.dp).padding(Abstand.gross),
                verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
            ) {
                Text(tr("Verwaltung"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
                Text(tr("Zum Öffnen mit Fingerabdruck, Gesicht oder Geräte-PIN entsperren."))
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                Button(onClick = {
                    DeviceUnlock.ask(context, tr("Verwaltung öffnen"), onSuccess = vm.verwaltung::open, onError = {})
                }) { Text(tr("Entsperren")) }
                LaunchedEffect(Unit) {
                    DeviceUnlock.ask(context, tr("Verwaltung öffnen"), onSuccess = vm.verwaltung::open, onError = {})
                }
            }
            else -> retained.SaveableStateProvider(retainedKey) { AdminHome(overview.allUnits, overview.until, main, vm, reiter, onUnit) }
        }
    }
}

@Composable
private fun Notice(text: String, action: String?, onAction: () -> Unit) {
    Column(Modifier.widthIn(max = 520.dp).padding(Abstand.gross), verticalArrangement = Arrangement.spacedBy(Abstand.mittel)) {
        Text(tr("Verwaltung"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        Text(text)
        action?.let { OutlinedButton(onClick = onAction) { Text(it) } }
    }
}

@Composable
private fun UnlockForm(state: AdminState, vm: AppViewModel, withCode: Boolean, withPasskey: Boolean) {
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Abstand.gross),
        verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
    ) {
        Text(tr("Verwaltung freischalten"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        Text(
            tr("Für Mitglieder, Termine und Kasse in der App bitte mit Passwort und Zwei-Faktor-Code oder mit einem Passkey bestätigen. Die Freischaltung gilt 30 Tage auf diesem Gerät; geöffnet wird jedes Mal mit Fingerabdruck oder PIN."),
            style = MaterialTheme.typography.bodySmall,
        )
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        (error ?: state.error)?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
        if (withCode) {
            PasswordField(
                value = password,
                onValueChange = { password = it },
                label = tr("Passwort"),
                modifier = Modifier.fillMaxWidth().autofill(ContentType.Password),
            )
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.filter(Char::isDigit).take(8) },
                label = { Text(tr("Code aus der Authenticator-App")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    error = null
                    // Erst das Telefon entsperren: Der Tresor für den Schlüssel braucht es
                    DeviceUnlock.ask(
                        context,
                        tr("Verwaltung freischalten"),
                        onSuccess = { vm.verwaltung.unlock(password, code) },
                        onError = { error = it },
                    )
                },
                enabled = !state.busy && password.isNotEmpty() && code.length >= 6,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Freischalten")) }
        }
        if (withPasskey) {
            // Wahlweise mit Passkey statt Passwort und Code (zählt als Zwei-Faktor-Anmeldung)
            OutlinedButton(
                onClick = {
                    error = null
                    DeviceUnlock.ask(
                        context,
                        tr("Verwaltung freischalten"),
                        onSuccess = { vm.verwaltung.unlockWithPasskey(context) },
                        onError = { error = it },
                    )
                },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Mit Passkey freischalten")) }
        }
    }
}

/**
 * Untertitel von „Zu erledigen“: Datenänderungen, Fotos und Termine nennt er nur, wenn die
 * Einheit Mitglieder oder Termine verwaltet (nicht im reinen Kassenbuch).
 */
internal fun tasksHint(sections: List<Section>): String =
    if (Section.MEMBERS in sections || Section.EVENTS in sections) Section.TASKS.hint else tr("Was in der Verwaltung auf dich wartet")

/**
 * Bereiche der Verwaltung. Sie stehen untereinander in einer Startliste statt als waagerecht
 * scrollende Filterchips (UX-Audit 05.11. A-03); „Zu erledigen“ hebt sich von „Aufgaben“ ab (Begriff wie auf der Web-Startseite).
 */
// Übersetzt beim Anzeigen (AND-11)
internal enum class Section(private val labelText: () -> String, private val hintText: () -> String) {
    TASKS({ tr("Zu erledigen") }, { tr("Datenänderungen, Fotos und Termine, die auf dich warten") }),
    // „Aufgaben verteilen“: der Reiter „Aufgaben“ zeigt die eigenen (UX-Audit 08.11. A-04)
    TODOS({ tr("Aufgaben verteilen") }, { tr("Aufgaben anlegen, verteilen und erledigen") }),
    MEMBERS({ tr("Mitglieder") }, { tr("Suchen, anrufen, Mitgliedsakte öffnen") }),
    APPLICATIONS({ tr("Beitrittsanträge") }, { tr("Anträge prüfen, zustimmen, aufnehmen oder ablehnen") }),
    BOOKINGS({ tr("Belegung freigeben") }, { tr("Anfragen für Räume, Stand und Material bestätigen") }),
    MEETINGS({ tr("Versammlung leiten") }, { tr("Anwesenheit, Anmeldung per QR-Code und Abstimmungen") }),
    EVENTS({ tr("Termine") }, { tr("Termine anlegen, Zu- und Absagen eintragen") }),
    FINANCE({ tr("Kassenbuch") }, { tr("Buchungen und Quittungen") }),
    BILLING({ tr("Rechnungen") }, { tr("Offene und bezahlte Rechnungen der Mitglieder") }),
    OCCASIONS({ tr("Jubiläen und Geburtstage") }, { tr("Geburtstage und Jubiläen der nächsten Wochen") }),
    COMPETITIONS({ tr("Wettbewerbe") }, { tr("Ergebnisse am Stand erfassen, auch ohne Empfang") }),
    PARTNERS({ tr("Geschäftspartner") }, { tr("Lieferanten, Sponsoren und Ansprechpartner nachschlagen") }),
    QUALIFICATIONS({ tr("Qualifikationen") }, { tr("Nachweise, die bald ablaufen") }),
    OBLIGATIONS({ tr("Fristen") }, { tr("Vereinspflichten mit Frist und Zuständigkeit") });

    val label: String get() = labelText()
    val hint: String get() = hintText()
}

/**
 * Bereiche je nach Rechten; Untereinheiten (Zugführung) haben Aufgaben, Mitglieder und Termine,
 * aber keine gemeinsame Liste offener Punkte. Die Reihenfolge folgt den Gruppen des Hauptmenüs im
 * Browser (Planen, Verein, Vereinsleben, Verwaltung), damit sich beide gleich lesen.
 */
internal fun sectionsFor(unit: AdminUnit): List<Section> {
    val p = unit.permissions
    if (unit.isDepartment) {
        return listOfNotNull(
            Section.EVENTS.takeIf { showsEvents(unit) },
            Section.TODOS.takeIf { showsTodos(unit) },
            Section.MEMBERS.takeIf { showsMembers(unit) },
            Section.MEETINGS.takeIf { showsMeetings(unit) },
            Section.BOOKINGS.takeIf { showsBookings(unit) },
        )
    }
    val members = showsMembers(unit)
    return listOfNotNull(
        Section.TASKS,
        // Planen
        Section.EVENTS.takeIf { showsEvents(unit) },
        Section.TODOS.takeIf { showsTodos(unit) },
        Section.OBLIGATIONS.takeIf { showsObligations(unit) },
        // Verein
        Section.MEMBERS.takeIf { members },
        Section.APPLICATIONS.takeIf { showsApplications(unit) },
        Section.OCCASIONS.takeIf { members },
        Section.QUALIFICATIONS.takeIf { showsQualifications(unit) },
        // Vereinsleben
        Section.MEETINGS.takeIf { showsMeetings(unit) },
        Section.BOOKINGS.takeIf { showsBookings(unit) },
        Section.COMPETITIONS.takeIf { showsCompetitions(unit) },
        // Verwaltung: Geschäftspartner gleich nach Kasse und Rechnungen
        Section.FINANCE.takeIf { FINANCE_VIEW in p || FINANCE_EDIT in p },
        Section.BILLING.takeIf { BILLING_VIEW in p || BILLING_EDIT in p },
        Section.PARTNERS.takeIf { showsPartners(unit) },
    )
}

/** Gruppen der Startliste, wie die Gruppen des Hauptmenüs im Browser (Gestaltung „Frisch mobil“). */
internal enum class VerwaltungGruppe(private val labelText: () -> String) {
    PLANEN({ tr("Planen") }),
    VEREIN({ tr("Verein") }),
    VEREINSLEBEN({ tr("Vereinsleben") }),
    VERWALTUNG({ tr("Verwaltung") });

    val label: String get() = labelText()
}

/** Gruppe eines Bereichs; null: „Zu erledigen“ steht für sich über den Gruppen. */
internal fun sectionGroup(s: Section): VerwaltungGruppe? = when (s) {
    Section.TASKS -> null
    Section.EVENTS, Section.TODOS, Section.OBLIGATIONS -> VerwaltungGruppe.PLANEN
    Section.MEMBERS, Section.APPLICATIONS, Section.OCCASIONS, Section.QUALIFICATIONS -> VerwaltungGruppe.VEREIN
    Section.MEETINGS, Section.BOOKINGS, Section.COMPETITIONS -> VerwaltungGruppe.VEREINSLEBEN
    Section.FINANCE, Section.BILLING, Section.PARTNERS -> VerwaltungGruppe.VERWALTUNG
}

/** Bereiche in ihren Gruppen, Reihenfolge wie in [sectionsFor]; leere Gruppen fallen weg. */
internal fun sectionGroups(sections: List<Section>): List<Pair<VerwaltungGruppe, List<Section>>> =
    VerwaltungGruppe.entries.map { g -> g to sections.filter { sectionGroup(it) == g } }.filter { it.second.isNotEmpty() }

/** Menüpunkt der Web-Oberfläche, zu dem ein Bereich der App gehört (Menü frei anordnen). */
internal fun sectionModule(s: Section): String? = when (s) {
    Section.TASKS -> null
    Section.TODOS -> "aufgaben"
    Section.MEMBERS, Section.APPLICATIONS, Section.OCCASIONS, Section.QUALIFICATIONS -> "mitglieder"
    Section.BOOKINGS -> "belegung"
    Section.MEETINGS -> "versammlungen"
    Section.EVENTS -> "termine"
    Section.FINANCE, Section.BILLING -> "finanzen"
    Section.COMPETITIONS -> "wettbewerbe"
    Section.PARTNERS -> "geschaeftspartner"
    Section.OBLIGATIONS -> "fristenkalender"
}

/** Gruppe der Startliste: Name und Bereiche. */
internal data class BereichsGruppe(val key: String, val label: String, val sections: List<Section>)

/**
 * Gruppen der Startliste: nach den Hauptmenüpunkten der Einheit, wie sie der Server liefert
 * ([menuGroups]); ohne sie (älterer Server) die festen Gruppen. Bereiche ohne Platz in den
 * Hauptmenüpunkten stehen in „Weitere“. Reihenfolge der Bereiche wie in [sectionsFor].
 */
internal fun sectionGroupsFor(sections: List<Section>, menuGroups: List<MenuGroup>): List<BereichsGruppe> {
    if (menuGroups.isEmpty()) {
        return sectionGroups(sections).map { (g, liste) -> BereichsGruppe(g.name, g.label, liste) }
    }
    val rest = sections.filter { it != Section.TASKS }.toMutableList()
    val result = menuGroups.mapNotNull { g ->
        val liste = rest.filter { sectionModule(it) in g.items }
        rest.removeAll(liste)
        if (liste.isEmpty()) null else BereichsGruppe("m:${g.id}", g.label.ifBlank { g.id }, liste)
    }
    return if (rest.isEmpty()) result else result + BereichsGruppe("weitere", tr("Weitere"), rest)
}

/** Suche auf der Startliste: Bereiche, deren Name oder Beschreibung alle Wörter enthält. */
internal fun sectionSearch(sections: List<Section>, text: String): List<Section> {
    val words = text.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return sections
    return sections.filter { s ->
        val hay = "${s.label} ${s.hint}".lowercase()
        words.all { it in hay }
    }
}

/** Strichsymbol eines Bereichs (gemeinsamer Symbolsatz beider Apps). */
internal fun sectionSymbol(s: Section): Strich = when (s) {
    Section.TASKS -> Strich.ZU_ERLEDIGEN
    Section.TODOS -> Strich.AUFGABEN
    Section.MEMBERS -> Strich.MITGLIEDER
    Section.APPLICATIONS -> Strich.ANTRAG
    Section.BOOKINGS -> Strich.BELEGUNG
    Section.MEETINGS -> Strich.VERSAMMLUNG
    Section.EVENTS -> Strich.TERMINE
    Section.FINANCE -> Strich.KASSENBUCH
    Section.BILLING -> Strich.RECHNUNG
    Section.OCCASIONS -> Strich.JUBILAEUM
    Section.COMPETITIONS -> Strich.WETTBEWERB
    Section.PARTNERS -> Strich.PARTNER
    Section.QUALIFICATIONS -> Strich.QUALIFIKATION
    Section.OBLIGATIONS -> Strich.FRIST
}

/** Was der Knopf „Neu“ auf der Startliste anlegen kann. */
internal enum class NeuAktion(private val labelText: () -> String, val symbol: Strich) {
    QUITTUNG({ tr("Neue Quittung") }, Strich.RECHNUNG),
    BUCHUNG({ tr("Neue Buchung") }, Strich.KASSENBUCH),
    TERMIN({ tr("Neuer Termin") }, Strich.TERMINE),
    AUFGABE({ tr("Neue Aufgabe") }, Strich.AUFGABEN);

    val label: String get() = labelText()
}

/**
 * Aktionen unter „Neu“ je nach Rechten. Ob Termine angelegt werden dürfen, weiß erst der Server;
 * die App fragt beim Antippen nach.
 */
internal fun neuAktionen(unit: AdminUnit): List<NeuAktion> = listOfNotNull(
    NeuAktion.QUITTUNG.takeIf { !unit.isDepartment && FINANCE_EDIT in unit.permissions },
    NeuAktion.BUCHUNG.takeIf { !unit.isDepartment && FINANCE_EDIT in unit.permissions },
    NeuAktion.TERMIN.takeIf { showsEvents(unit) },
    NeuAktion.AUFGABE.takeIf { showsTodos(unit) },
)

@Composable
private fun AdminHome(
    units: List<AdminUnit>,
    until: String?,
    main: Screen.Main,
    vm: AppViewModel,
    reiter: VerwaltungReiter? = null,
    onUnit: ((AdminUnit) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val accountKey = "${main.account.server}-${main.account.deviceId}"
    // Start in der zuletzt gewählten Einheit dieses Kontos, sonst in der ersten
    var unitKey by rememberSaveable(accountKey) {
        mutableStateOf(LastUnitStore.startUnit(units, LastUnitStore.get(context, accountKey)).key)
    }
    val unit = units.firstOrNull { it.key == unitKey } ?: units.first()
    val client = remember(unit.key, main.account.server, main.account.deviceId) { vm.verwaltung.api()?.let { AdminClient(it, unit.id, vm.verwaltung::use, unit.scope, "${main.account.server}-${main.account.deviceId}") } } ?: return
    val errors = remember { AdminErrors(onLocked = vm.verwaltung::rejected) }
    val sections = sectionsFor(unit)
    val hasMembers = !unit.isDepartment && showsMembers(unit)
    LaunchedEffect(unit.key) { onUnit?.invoke(unit) }
    // Reiter mit genau einem Bereich: dieser Bereich ist die oberste Ebene, sonst die Startliste
    val home: Section? = reiter?.takeIf { it.einzeln }?.sections?.firstOrNull()?.takeIf { it in sections }
    val istStart = reiter == null || reiter.key == REITER_START
    // Entwürfe der Kasse: je Konto (Server und Gerät)
    val drafts = remember(main.account.server, main.account.deviceId) {
        DraftStore(context, "${main.account.server}-${main.account.deviceId}")
    }
    val receiptStore = remember(main.account.server, main.account.deviceId) {
        ReceiptStore(context, "${main.account.server}-${main.account.deviceId}")
    }
    // null = Startliste der Verwaltung
    var section by rememberSaveable(unit.key) { mutableStateOf<Section?>(null) }
    var todoId by remember(unit.key) { mutableStateOf<Int?>(null) }
    var creatingTodo by remember(unit.key) { mutableStateOf(false) }
    var member by rememberSaveable(unit.key) { mutableStateOf<Int?>(null) }
    var requests by rememberSaveable(unit.key) { mutableStateOf(false) }
    var applicationId by rememberSaveable(unit.key) { mutableStateOf<Int?>(null) }
    var meetingId by rememberSaveable(unit.key) { mutableStateOf<Int?>(null) }
    var admitting by rememberSaveable(unit.key) { mutableStateOf(false) }
    var eventId by rememberSaveable(unit.key) { mutableStateOf<Int?>(null) }
    var eventStart by rememberSaveable(unit.key) { mutableStateOf<String?>(null) }
    var checkInOpen by rememberSaveable(unit.key, eventId) { mutableStateOf(false) }
    var creatingEvent by rememberSaveable(unit.key) { mutableStateOf<Boolean?>(null) }
    // Vorlage aus einer geteilten Kalenderdatei für „Neuer Termin“
    var sharedDraft by remember { mutableStateOf<de.hubiplan.app.data.IcsTermin?>(null) }
    var bookingId by rememberSaveable(unit.key) { mutableStateOf<Int?>(null) }
    var newBooking by rememberSaveable(unit.key) { mutableStateOf(false) }
    var newReceipt by rememberSaveable(unit.key) { mutableStateOf(false) }
    var invoiceId by rememberSaveable(unit.key) { mutableStateOf<Int?>(null) }
    var memberSearch by rememberSaveable(unit.key) { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    // Zurück in der App mit altem Stand: Listen der Verwaltung still neu laden
    BeiRueckkehr { reload++ }
    var refreshing by remember { mutableStateOf(false) }
    var card by remember { mutableStateOf<CardCheck?>(null) }
    var cardError by remember { mutableStateOf<String?>(null) }
    // Reiterwechsel: von vorn auf der obersten Ebene des Reiters (Formulare fragt die Leiste vorher ab)
    // Gemerkt über Drehen hinweg: nur ein wirklicher Wechsel setzt zurück
    var reiterGesehen by rememberSaveable(unit.key) { mutableStateOf<String?>(null) }
    LaunchedEffect(reiter?.key, unit.key, home) {
        if (reiter == null || reiterGesehen == reiter.key + "/" + home?.name) return@LaunchedEffect
        reiterGesehen = reiter.key + "/" + home?.name
        member = null; requests = false; applicationId = null; meetingId = null; admitting = false
        eventId = null; eventStart = null; creatingEvent = null; bookingId = null; newBooking = false
        newReceipt = false; invoiceId = null; creatingTodo = false; todoId = null
        section = home
    }

    // Nach jeder Änderung: Hinweis mit „Rückgängig“ (wie im Browser)
    val onChanged: OnChanged = { text, changeSet ->
        scope.launch {
            val result = snackbar.showSnackbar(
                text,
                actionLabel = if (changeSet != null) tr("Rückgängig") else null,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed && changeSet != null) {
                try {
                    client.undo(changeSet)
                    reload++
                    snackbar.showSnackbar(tr("Rückgängig gemacht"))
                } catch (e: ApiException) {
                    snackbar.showSnackbar(errors.message(e))
                }
            }
        }
    }
    fun openStandLink(code: String): Boolean {
        val link = de.hubiplan.app.data.StandLink.parse(code) ?: return false
        if (link.server != main.account.server) {
            cardError = tr("Der QR-Code gehört zu einer anderen HUBIplan-Adresse.")
        } else {
            vm.openStand(StandSession(link.url, link.server, tr("Standmodus")))
        }
        return true
    }
    var scanProblem by remember { mutableStateOf<String?>(null) }
    ScanProblemDialog(scanProblem) { scanProblem = null }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val code = result.contents ?: run {
            scanProblem = scanWithoutResult(context)
            return@rememberLauncherForActivityResult
        }
        // Stand-QR (auch beim Ausweis prüfen erkannt): Standmodus öffnen
        if (openStandLink(code)) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                card = client.checkCard(code)
            } catch (e: ApiException) {
                cardError = errors.message(e)
            }
        }
    }

    // Android-Zurück geht eine Ebene zurück wie der Pfeil in der Kopfleiste (UX-Audit 31.10. A01); aus einem
    // Formular erst nach Rückfrage, damit Eingaben nicht unbemerkt verloren gehen.
    val leave = LocalFormLeaveGuard.current
    fun requestLeave(action: () -> Unit) { if (leave == null) action() else leave.request(action) }
    val inForm = newBooking || newReceipt || admitting || creatingEvent != null || creatingTodo
    val nested = inForm || invoiceId != null || bookingId != null || eventId != null || member != null || requests || todoId != null ||
        applicationId != null || meetingId != null
    // Aus einem Bereich führt Zurück zur Startliste, erst von dort zum Startreiter (A-03/A-04).
    androidx.activity.compose.BackHandler(enabled = nested || section != home) {
        requestLeave {
            when {
                creatingTodo -> creatingTodo = false
                todoId != null -> { todoId = null; reload++ }
                invoiceId != null -> { invoiceId = null; reload++ }
                newReceipt -> { newReceipt = false; reload++ }
                newBooking -> newBooking = false
                bookingId != null -> bookingId = null
                creatingEvent != null -> creatingEvent = null
                checkInOpen && eventId != null -> checkInOpen = false
                eventId != null -> { eventId = null; eventStart = null }
                admitting -> admitting = false
                member != null -> member = null
                requests -> requests = false
                applicationId != null -> { applicationId = null; reload++ }
                meetingId != null -> meetingId = null
                else -> section = home
            }
        }
    }
    val pendingTodo by vm.openTodo.collectAsStateWithLifecycle()
    LaunchedEffect(pendingTodo, leave?.busy) {
        val pending = pendingTodo ?: return@LaunchedEffect
        if (!pending.ready) return@LaunchedEffect // Entscheidung vor einem Kontowechsel gehört dem MainScreen.
        if (pending.target.scope == "p") return@LaunchedEffect

        if (pending.accountId != de.hubiplan.app.sync.RsvpActionReceiver.accountId(main.account)) {
            vm.todoHandled()
            return@LaunchedEffect
        }
        val targetUnit = units.firstOrNull { pending.target.permittedBy(it) }
        if (targetUnit == null) {
            vm.todoHandled()
            snackbar.showSnackbar(tr("Die Aufgabe ist nicht mehr verfügbar oder nicht freigegeben."))
        } else {
            val navigate = { creatingTodo = false; unitKey = targetUnit.key; vm.todoHandled(); vm.selectTodo(pending.target) }
            if (leave == null) navigate() else leave.request(action = navigate, onStay = vm::todoHandled)
        }
    }
    // Geteilte Kalenderdatei (W4): erste Einheit mit Terminrecht, aktuelle zuerst
    val sharedEvent by vm.sharedEvent.collectAsStateWithLifecycle()
    var pendingCreate by remember { mutableStateOf<Triple<String, de.hubiplan.app.data.IcsTermin, Boolean>?>(null) }
    LaunchedEffect(sharedEvent) {
        val termin = sharedEvent ?: return@LaunchedEffect
        vm.sharedEventHandled()
        val today = java.time.LocalDate.now()
        val candidates = (listOf(unit) + units.filter { it.key != unit.key }).filter { showsEvents(it) }
        for (candidate in candidates) {
            val api = vm.verwaltung.api() ?: break
            val probe = AdminClient(api, candidate.id, vm.verwaltung::use, candidate.scope, accountKey)
            val list = runCatching { probe.events(today.toString(), today.toString()) }.getOrNull() ?: continue
            if (!list.canManage) continue
            val open = {
                member = null; requests = false; applicationId = null; meetingId = null; admitting = false; eventId = null; eventStart = null
                bookingId = null; newBooking = false; newReceipt = false; invoiceId = null; creatingTodo = false
                pendingCreate = Triple(candidate.key, termin, list.rsvpAllowed)
                unitKey = candidate.key
            }
            if (leave == null) open() else leave.request(action = open)
            return@LaunchedEffect
        }
        snackbar.showSnackbar(tr("Termine anlegen können nur Konten mit Verwaltungsrechten."))
    }
    // Erst wenn die Einheit gewechselt ist: deren Bereich „Termine“ und das Formular öffnen
    LaunchedEffect(pendingCreate, unit.key) {
        val (key, termin, rsvp) = pendingCreate ?: return@LaunchedEffect
        if (key != unit.key) return@LaunchedEffect
        pendingCreate = null
        section = Section.EVENTS
        sharedDraft = termin
        creatingEvent = rsvp
    }
    val selectedTodo by vm.selectedTodo.collectAsStateWithLifecycle()
    LaunchedEffect(selectedTodo, unit.key, leave?.busy) {
        val target = selectedTodo ?: return@LaunchedEffect
        if (target.unitKey == unit.key) {
            val navigate = {
                member = null; requests = false; applicationId = null; meetingId = null; admitting = false; eventId = null; eventStart = null; creatingEvent = null
                bookingId = null; newBooking = false; newReceipt = false; invoiceId = null; creatingTodo = false
                section = Section.TODOS; todoId = target.todoId; vm.selectTodo(null)
            }
            if (leave == null) navigate() else leave.request(action = navigate, onStay = { vm.selectTodo(null) })
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            UnitPicker(units, unit) { picked ->
                if (picked.key != unit.key) {
                    requestLeave {
                        unitKey = picked.key
                        LastUnitStore.put(context, accountKey, picked.key)
                    }
                }
            }
            val current = section
            // Bereich: Pfeil zurück zur Übersicht und Name des Bereichs in der Kopfleiste (A-01)
            if (!nested && current != null && current != home) BackHead(current.label) { requestLeave { section = home } }
            HorizontalDivider()
            cardError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true).padding(Abstand.rand)) }
            val open = member
            val openEvent = eventId
            val rsvpAllowed = creatingEvent
            val openBooking = bookingId
            val openInvoice = invoiceId
            val openTodo = todoId
            // Listen der Verwaltung lassen sich herunterziehen (UX-Audit 08.11. A-02); Formulare
            // und Akten nicht, damit eine Geste keine Eingaben verwirft
            val views: @Composable () -> Unit = {
                when {
                    creatingTodo && showsTodos(unit) -> TodoCreateScreen(client, errors, onBack = { requestLeave { creatingTodo = false } }) { id, changeSet ->
                        creatingTodo = false
                        todoId = id
                        onChanged(tr("Aufgabe angelegt"), changeSet)
                    }
                    openTodo != null && showsTodos(unit) -> TodoScreen(client, openTodo, errors, reload, onBack = { todoId = null; reload++ }, onChanged = onChanged)
                    current == null && !nested -> AdminStart(
                        client = client,
                        server = main.account.server,
                        sections = reiter?.sections?.filter { it in sections } ?: sections,
                        menuGroups = unit.menuGroups,
                        until = until,
                        vm = vm,
                        reloadKey = reload,
                        kacheln = istStart,
                        onScan = if (hasMembers && istStart) {
                            {
                                AdminAway.allow()
                                scanner.launch(
                                    ScanOptions()
                                        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                        .setPrompt(tr("Mitgliedsausweis scannen"))
                                        .setBeepEnabled(false)
                                        .setOrientationLocked(false),
                                )
                            }
                        } else {
                            null
                        },
                        neu = if (istStart) neuAktionen(unit) else emptyList(),
                        onNeu = { aktion ->
                            when (aktion) {
                                NeuAktion.QUITTUNG -> newReceipt = true
                                NeuAktion.BUCHUNG -> newBooking = true
                                NeuAktion.AUFGABE -> creatingTodo = true
                                // Ob Rückmeldungen möglich sind, sagt die Terminliste
                                NeuAktion.TERMIN -> scope.launch {
                                    val today = java.time.LocalDate.now().toString()
                                    try {
                                        val list = client.events(today, today)
                                        if (list.canManage) {
                                            section = Section.EVENTS
                                            creatingEvent = list.rsvpAllowed
                                        } else {
                                            snackbar.showSnackbar(tr("Termine anlegen können nur Konten mit Verwaltungsrechten."))
                                        }
                                    } catch (e: ApiException) {
                                        snackbar.showSnackbar(errors.message(e))
                                    }
                                }
                            }
                        },
                        onOpen = { section = it },
                    )
                    section == Section.TODOS && showsTodos(unit) -> TodoListScreen(client, errors, reload, onNew = { creatingTodo = true }, onLock = vm.verwaltung::lock, onOpen = { todoId = it })
                    openInvoice != null -> InvoiceScreen(client, openInvoice, BILLING_EDIT in unit.permissions, errors, onBack = {
                        invoiceId = null
                        reload++
                    }, onChanged = onChanged)
                    newReceipt -> ReceiptScreen(client, unit.name, receiptStore, errors, onBack = { requestLeave { newReceipt = false; reload++ } }, onChanged = onChanged)
                    newBooking -> BookingForm(client, unit.name, drafts, errors, onBack = { requestLeave { newBooking = false } }) { text ->
                        newBooking = false
                        reload++
                        onChanged(text, null)
                    }
                    openBooking != null -> BookingScreen(client, openBooking, FINANCE_EDIT in unit.permissions, errors, onBack = { bookingId = null }, onChanged = onChanged)
                    rsvpAllowed != null -> EventCreateScreen(client, errors, rsvpAllowed, initial = sharedDraft, onBack = { requestLeave { creatingEvent = null; sharedDraft = null } }) { id, text, changeSet ->
                        creatingEvent = null
                        sharedDraft = null
                        eventId = id
                        eventStart = null
                        onChanged(text, changeSet)
                    }
                    openEvent != null && checkInOpen -> CheckInScreen(client, openEvent, errors, onBack = { checkInOpen = false }) {
                        invoiceId = it
                    }
                    openEvent != null -> EventScreen(client, openEvent, eventStart, errors, onBack = {
                        eventId = null
                        eventStart = null
                    }, onChanged = onChanged, reload = reload, onCheckIn = { checkInOpen = true })
                    admitting -> AdmitScreen(client, errors, onBack = { requestLeave { admitting = false } }) { id, text ->
                        admitting = false
                        member = id
                        onChanged(text, null)
                    }
                    open != null && unit.isDepartment -> DeptMemberScreen(client, unit.permissions, open, errors, onBack = { member = null }, onChanged = onChanged, reload = reload)
                    open != null -> MemberScreen(
                        client, unit.permissions, open, errors, onBack = { member = null }, onChanged = onChanged, reload = reload,
                        qualifications = showsQualifications(unit),
                        onOpenMember = { member = it },
                    )
                    applicationId != null -> ApplicationScreen(client, applicationId!!, errors, onBack = { applicationId = null; reload++ }, onChanged = onChanged)
                    meetingId != null -> MeetingLeadScreen(
                        client,
                        meetingId!!,
                        server = main.account.server,
                        canScanCards = !unit.isDepartment && showsMembers(unit),
                        canAttendance = canMeetingAttendance(unit),
                        errors = errors,
                        onBack = { meetingId = null },
                    )
                    section == Section.APPLICATIONS && section in sections -> ApplicationsSection(client, errors, reload) { applicationId = it }
                    section == Section.BOOKINGS && section in sections -> BookingRequestsSection(client, errors, reload, onChanged)
                    section == Section.MEETINGS && section in sections -> MeetingsSection(client, errors, reload) { meetingId = it }
                    requests -> ChangeRequestsScreen(client, errors, onBack = { requests = false }, onOpen = {
                        requests = false
                        member = it
                    }, onChanged = onChanged)
                    section == Section.MEMBERS && section in sections -> MemberList(
                        client,
                        errors,
                        onAdmit = if (!unit.isDepartment && MEMBERS_EDIT in unit.permissions) {
                            { admitting = true }
                        } else {
                            null
                        },
                        initialSearch = memberSearch,
                        onSearch = { memberSearch = it },
                    ) { member = it }
                    section == Section.OCCASIONS && hasMembers -> OccasionsSection(client, errors, reload) { member = it }
                    section == Section.FINANCE && section in sections -> FinanceSection(
                        client,
                        canEdit = FINANCE_EDIT in unit.permissions,
                        store = drafts,
                        receiptStore = receiptStore,
                        errors = errors,
                        reload = reload,
                        onNew = { newBooking = true },
                        onReceipt = { newReceipt = true },
                        onOpen = { bookingId = it },
                        onChanged = onChanged,
                        merker = vm.verwaltung.kassenMerker,
                    )
                    section == Section.BILLING && section in sections -> BillingSection(client, errors, reload) { invoiceId = it }
                    section == Section.COMPETITIONS && section in sections -> CompetitionsSection(
                        client,
                        server = main.account.server,
                        deviceName = android.os.Build.MODEL.take(60),
                        errors = errors,
                        reload = reload,
                        onScan = {
                            AdminAway.allow()
                            scanner.launch(
                                ScanOptions()
                                    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    .setPrompt(tr("Stand-QR scannen"))
                                    .setBeepEnabled(false)
                                    .setOrientationLocked(false),
                            )
                        },
                        onOpenStand = vm::openStand,
                    )
                    section == Section.PARTNERS && section in sections -> PartnersSection(client, errors, reload)
                    section == Section.QUALIFICATIONS && section in sections -> QualificationsSection(client, errors, reload) { member = it }
                    section == Section.OBLIGATIONS && section in sections -> ObligationsSection(client, errors, reload)
                    section == Section.EVENTS -> EventsSection(client, errors, reload, onCreate = { creatingEvent = it }) { o ->
                        eventId = o.eventId
                        eventStart = if (o.isSeries) o.originalStart ?: o.startsAt else null
                    }
                    else -> TaskList(client, errors, until, vm, reload) { task ->
                        when {
                            task.kind == "change_request" -> requests = true
                            task.kind == "application" && task.ref != null && showsApplications(unit) -> applicationId = task.ref
                            task.kind == "booking" && showsBookings(unit) -> section = Section.BOOKINGS
                            task.kind == "todo" -> { if (showsTodos(unit)) todoId = task.ref }
                            task.kind == "photo" && task.membership != null -> member = task.membership
                            task.kind == "event" && task.ref != null -> {
                                eventId = task.ref
                                eventStart = null
                            }
                            // Wechselanfragen: im Browser
                            // Nur Pfade auf der eigenen Instanz (Gesamtaudit 11.11.2026, H-08)
                            else -> when (val url = serverLink(main.account.server, task.link)) {
                                null -> scope.launch { snackbar.showSnackbar(tr("Dieser Verweis lässt sich nicht öffnen.")) }
                                else -> if (!openInBrowser(context, url)) {
                                    scope.launch { snackbar.showSnackbar(tr("Der Browser konnte nicht geöffnet werden. Öffne diese Adresse in einem Browser: {url}", "url" to url)) }
                                }
                            }
                        }
                    }
                }
            }
            if (nested) {
                views()
            } else {
                Refreshable(refreshing, onRefresh = {
                    refreshing = true
                    reload++
                    // Die Bereiche zeigen ihr eigenes Laden; die Geste bestätigt nur kurz
                    scope.launch { kotlinx.coroutines.delay(600); refreshing = false }
                }) { views() }
            }
        }
    }
    card?.let { check ->
        val server = main.account.server
        CardResultDialog(
            check,
            loadPublic = { path -> Api(server).image(path) },
            onOpen = {
                card = null
                member = it
            },
            onDismiss = { card = null },
        )
    }
}

@Composable
private fun TaskList(
    client: AdminClient,
    errors: AdminErrors,
    until: String?,
    vm: AppViewModel,
    reloadKey: Int,
    onOpen: (AdminTask) -> Unit,
) {
    var tasks by remember(client) { mutableStateOf<List<AdminTask>?>(null) }
    var error by remember(client) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(client, reload, reloadKey) {
        tasks = null
        error = null
        val api = vm.verwaltung.api() ?: return@LaunchedEffect
        // Untereinheiten nutzen den eigenen Bereich „Aufgaben verteilen“, keine gemischte Übersicht.
        if (client.scope == "d") {
            tasks = emptyList()
            return@LaunchedEffect
        }
        try {
            tasks = api.adminTasks(client.unitId).items
            error = null
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    Column(Modifier.fillMaxSize()) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true).padding(Abstand.rand)) }
        val list = tasks
        when {
            list == null && error == null -> Loading()
            // Fehler ohne Liste ist nicht „keine Aufgaben“ (UX-Audit 31.10. A07)
            list == null -> Column(Modifier.padding(horizontal = Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                TextButton(onClick = { reload++ }) { Text(tr("Erneut laden")) }
                Footer(until, vm) { reload++ }
            }
            list.isEmpty() -> Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(tr("Nichts zu erledigen."))
                Footer(until, vm) { reload++ }
            }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(list) { task ->
                    ListItem(
                        overlineContent = { Text(task.kindLabel) },
                        headlineContent = { Text(task.title) },
                        supportingContent = { Text(task.detail) },
                        modifier = Modifier.openRow { onOpen(task) },
                    )
                    HorizontalDivider()
                }
                item { Box(Modifier.padding(Abstand.rand)) { Footer(until, vm) { reload++ } } }
            }
        }
    }
}

/**
 * Startliste der Verwaltung als Arbeitsplatz (Gestaltung „Frisch mobil“): oben „Ausweis prüfen“,
 * weil es am Einlass schnell gehen muss (A-03), daneben „Neu“ für das, was man am häufigsten
 * anlegt. Darunter „Zu erledigen“ mit Zähler, die Kacheln der Startseite und alle Bereiche in den
 * Gruppen des Hauptmenüs; die Suche schränkt die Bereiche ein.
 */
@Composable
private fun AdminStart(
    client: AdminClient,
    server: String,
    sections: List<Section>,
    /** Hauptmenüpunkte der Einheit (Menü frei anordnen); leer: feste Gruppen */
    menuGroups: List<MenuGroup>,
    until: String?,
    vm: AppViewModel,
    reloadKey: Int,
    /** Kacheln der Startseite zeigen (in den Reitern nur auf „Start“) */
    kacheln: Boolean = true,
    onScan: (() -> Unit)?,
    neu: List<NeuAktion>,
    onNeu: (NeuAktion) -> Unit,
    onOpen: (Section) -> Unit,
) {
    var reload by remember { mutableIntStateOf(0) }
    var openCount by remember(client) { mutableStateOf<Int?>(null) }
    var suche by rememberSaveable(client.unitId) { mutableStateOf("") }
    var neuOffen by remember { mutableStateOf(false) }
    LaunchedEffect(client, reload, reloadKey) {
        if (Section.TASKS !in sections) return@LaunchedEffect
        val api = vm.verwaltung.api() ?: return@LaunchedEffect
        // Die Anzahl ist nur ein Hinweis; ein Fehler zeigt sich beim Öffnen der Liste.
        openCount = try { api.adminTasks(client.unitId).items.size } catch (_: ApiException) { null }
    }
    val bereiche = sections.filter { it != Section.TASKS }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(Abstand.rand),
        verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
    ) {
        if (onScan != null || neu.isNotEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein), verticalAlignment = Alignment.CenterVertically) {
                    if (onScan != null) {
                        Button(onClick = onScan, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                            Icon(strichsymbol(Strich.SCANNEN), contentDescription = null, modifier = Modifier.padding(end = Abstand.klein))
                            Text(tr("Ausweis prüfen"))
                        }
                    }
                    if (neu.isNotEmpty()) {
                        Box(if (onScan == null) Modifier.weight(1f) else Modifier) {
                            OutlinedButton(
                                onClick = { neuOffen = true },
                                modifier = (if (onScan == null) Modifier.fillMaxWidth() else Modifier).heightIn(min = 56.dp),
                            ) {
                                Icon(strichsymbol(Strich.PLUS), contentDescription = null, modifier = Modifier.padding(end = Abstand.klein))
                                Text(tr("Neu"))
                            }
                            DropdownMenu(expanded = neuOffen, onDismissRequest = { neuOffen = false }) {
                                neu.forEach { aktion ->
                                    DropdownMenuItem(
                                        text = { Text(aktion.label) },
                                        leadingIcon = { Icon(strichsymbol(aktion.symbol), contentDescription = null) },
                                        onClick = {
                                            neuOffen = false
                                            onNeu(aktion)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (Section.TASKS in sections) {
            item {
                val count = openCount ?: 0
                val spoken = trn("1 offen", "{n} offen", count)
                Karte {
                    Zeile(
                        Section.TASKS.label,
                        detail = tasksHint(sections),
                        symbol = strichsymbol(Strich.ZU_ERLEDIGEN),
                        onClick = { onOpen(Section.TASKS) },
                        ende = { Zaehler(count, Modifier.semantics { contentDescription = spoken }) },
                    )
                }
            }
        }
        // Kacheln wie auf der Startseite im Browser (nur für die Einheit selbst, nicht Untereinheiten)
        if (client.scope != "d" && kacheln) {
            item {
                TilesOverview(
                    server = server,
                    reloadKey = Pair(client, reload + reloadKey),
                    load = { vm.verwaltung.api()?.let { api -> try { api.adminTiles(client.unitId) } catch (_: ApiException) { null } } },
                    save = { key, state ->
                        vm.verwaltung.api()?.let { api -> try { api.setAdminTile(client.unitId, key, state) } catch (_: ApiException) { null } }
                    },
                )
            }
        }
        // Im Reiter „Start“ einer Untereinheit steht nur „Neu“; das ist kein Fehler
        if (bereiche.isEmpty() && Section.TASKS !in sections && neu.isEmpty() && onScan == null) {
            item { Text(tr("Für diese Einheit sind in der App keine Bereiche freigegeben.")) }
        }
        // Ab einer Handvoll Bereichen lohnt die Suche
        if (bereiche.size > 5) {
            item {
                OutlinedTextField(
                    value = suche,
                    onValueChange = { suche = it },
                    label = { Text(tr("Bereich suchen")) },
                    leadingIcon = { Icon(strichsymbol(Strich.SUCHE), contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (suche.isBlank()) {
            sectionGroupsFor(bereiche, menuGroups).forEach { gruppe ->
                item(key = gruppe.key) {
                    Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        Abschnittstitel(gruppe.label)
                        BereichKarte(gruppe.sections, onOpen)
                    }
                }
            }
        } else {
            val treffer = sectionSearch(bereiche, suche)
            item {
                if (treffer.isEmpty()) {
                    Text(tr("Kein Bereich passt zu „{text}“.", "text" to suche.trim()), modifier = Modifier.announce())
                } else {
                    BereichKarte(treffer, onOpen)
                }
            }
        }
        item { Footer(until, vm) { reload++ } }
    }
}

/** Bereiche als Zeilen einer Karte: Symbol, Name, Beschreibung. */
@Composable
private fun BereichKarte(bereiche: List<Section>, onOpen: (Section) -> Unit) {
    Karte {
        bereiche.forEachIndexed { i, s ->
            if (i > 0) ZeilenTrenner()
            Zeile(s.label, detail = s.hint, symbol = strichsymbol(sectionSymbol(s)), onClick = { onOpen(s) })
        }
    }
}

/** Symbole nach `docs/begriffe.md` (UX-Audit 08.11. A-04): keine Glocke, kein Einkaufswagen. */
internal fun sectionIcon(s: Section) = when (s) {
    Section.TASKS -> Symbole.ZuErledigen
    Section.TODOS -> Icons.Filled.CheckCircle
    Section.MEMBERS -> Icons.Filled.Person
    Section.APPLICATIONS -> Icons.Filled.AccountBox
    Section.BOOKINGS -> Icons.Filled.LocationOn
    Section.MEETINGS -> Icons.Filled.Star
    Section.EVENTS -> Icons.Filled.DateRange
    Section.FINANCE -> Symbole.Kassenbuch
    Section.BILLING -> Symbole.Rechnungen
    Section.OCCASIONS -> Icons.Filled.Star
    Section.COMPETITIONS -> Icons.Filled.LocationOn
    Section.PARTNERS -> Icons.Filled.AccountBox
    Section.QUALIFICATIONS -> Icons.Filled.CheckCircle
    Section.OBLIGATIONS -> Icons.Filled.DateRange
}

@Composable
private fun Footer(until: String?, vm: AppViewModel, onReload: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Abstand.eng)) {
        TextButton(onClick = onReload) { Text(tr("Aktualisieren")) }
        until?.let { Text(tr("Freigeschaltet bis {x1}", "x1" to formatDate(it)), style = MaterialTheme.typography.bodySmall) }
        TextButton(onClick = vm.verwaltung::lock) { Text(tr("Verwaltung auf diesem Gerät sperren")) }
    }
}

@Composable
private fun UnitPicker(units: List<AdminUnit>, current: AdminUnit, onPick: (AdminUnit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = Abstand.klein)) {
        // Welche Einheit verwaltet wird, steht ausdrücklich da (UX-Audit 31.10. A04)
        if (units.size == 1) {
            Text(tr("Verwaltung · {name}", "name" to current.name), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(Abstand.klein))
        } else {
            TextButton(onClick = { open = true }, modifier = Modifier.dropdown(tr("Verwaltete Einheit"), current.name, open)) {
                DropdownText(tr("Verwaltung · {name}", "name" to current.name), style = MaterialTheme.typography.titleMedium)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                units.forEach { u ->
                    DropdownMenuItem(text = { Text(u.name) }, onClick = {
                        open = false
                        onPick(u)
                    })
                }
            }
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

package de.hubiplan.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.hubiplan.app.tr
import de.hubiplan.app.trn
import de.hubiplan.app.logik.Kassenmodus
import de.hubiplan.app.logik.formatSince
import de.hubiplan.app.logik.problem

/**
 * Hauptziele der App. [short] steht in der Navigationsleiste: einzeilig, ohne Umbruch im Wort
 * (UX-Audit 08.11. A-14). „Mein Konto“ steht nicht in der Navigationsleiste, sondern als Symbol im
 * Kopf; so bleiben höchstens fünf Ziele (UX-Audit 05.11. A-01). „Ich“ statt „Ausweis“: oben der
 * Ausweis, darunter alles Persönliche wie „Mein Bereich“ im Browser (Konzept app-ich, S-06/X-03).
 */
// Texte erst beim Anzeigen übersetzen, damit ein Sprachwechsel sofort wirkt (UX-Audit 16.11. AND-11)
internal enum class Tab(private val labelText: () -> String, private val shortText: () -> String = labelText) {
    START({ tr("Start") }), TERMINE({ tr("Termine") }), MITTEILUNGEN({ tr("Mitteilungen") }, { tr("Neues") }), VEREIN({ tr("Verein") }),
    ICH({ tr("Ich") }),
    VERWALTUNG({ tr("Verwaltung") }, { tr("Verwalten") }), NOTEN({ tr("Noten") }), AUFGABEN({ tr("Aufgaben") }), KONTO({ tr("Mein Konto") });

    val label: String get() = labelText()
    val short: String get() = shortText()

    /** Symbol aus dem gemeinsamen Symbolsatz beider Apps. */
    val symbol: Strich
        get() = when (this) {
            START -> Strich.START
            TERMINE -> Strich.TERMINE
            MITTEILUNGEN -> Strich.NEUES
            VEREIN -> Strich.MITGLIEDER
            ICH -> Strich.ICH
            VERWALTUNG -> Strich.VERWALTUNG
            NOTEN -> Strich.NOTEN
            AUFGABEN -> Strich.AUFGABEN
            KONTO -> Strich.KONTO
        }
}

/**
 * Für dieses Konto gibt es in der App nichts: kein Zugang zum Mitgliederbereich und nichts zu
 * verwalten. Erst sicher, wenn die Übersicht der Verwaltung für dieses Konto abgefragt ist
 * und das Gerät Netz hat.
 */
internal fun ohneInhalt(meGeladen: Boolean, zugaenge: Int, adminGeladen: Boolean, adminVisible: Boolean): Boolean =
    meGeladen && zugaenge == 0 && adminGeladen && !adminVisible

/** Zugang für den Bereich „Noten“: online aus den Modulen, ohne Netz aus dem Speicher. */
@Composable
private fun notesAccessId(main: Screen.Main, context: android.content.Context): Int? {
    val access = main.access
    if (access != null) return access.id.takeIf { access.hasScores }
    val selected = main.account.selectedAccess ?: return null
    if (!main.offline) return null
    val stored = remember(main.account.server, main.account.deviceId, selected) {
        de.hubiplan.app.data.NotenStore(context, de.hubiplan.app.data.LocalAccountData.key(main.account.server, main.account.deviceId))
            .hasFolders(selected)
    }
    return selected.takeIf { stored }
}

/**
 * Kopf in Vereinsfarbe: seit dem modernen Look nirgends mehr. Die Vereinsfarbe trägt auf „Start“
 * die Karte „Als Nächstes“, der Kopf bleibt überall ruhig auf dem getönten Grund.
 */
@Suppress("UNUSED_PARAMETER")
internal fun kopfInVereinsfarbe(tab: Tab, detail: Boolean): Boolean = false

/** Seitliche Leiste statt unterer: breiter Bildschirm, der nicht flach ist (Tablet). */
internal fun wideNavigation(widthDp: Int, heightDp: Int): Boolean = widthDp >= 600 && heightDp >= 480

/**
 * Ab dieser Breite stehen Liste und Detail nebeneinander (7- und 10-Zoll-Tablet quer). Ein
 * 10-Zoll-Tablet hochkant (rund 720 dp neben der Seitenleiste) zeigt sie nacheinander: dort
 * bliebe für die Liste zu wenig Platz, Titel brächen mitten im Wort um.
 */
val TWO_PANE_MIN_WIDTH = 840.dp

/** Breite der Liste neben dem Detail: 40 %, mindestens 340 dp, höchstens 420 dp. */
internal fun listenBreite(gesamt: Dp): Dp = (gesamt * 0.4f).coerceIn(340.dp, 420.dp)

/**
 * Lesebreite: Auf breiten Bildschirmen laufen Inhalte, Karten und Knöpfe nicht über die ganze
 * Breite, sondern stehen mittig in höchstens dieser Breite (wie `lesebreite()` der iOS-App).
 */
val LESEBREITE = 720.dp

/** Inhalt mittig in höchstens [LESEBREITE]; auf Handys und 7-Zoll-Tablets hochkant ohne Wirkung. */
@Composable
fun Lesebreite(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = LESEBREITE).fillMaxSize()) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(main: Screen.Main, vm: AppViewModel) {
    FormLeaveGuardHost { leave -> MainScreenContent(main, vm, leave) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreenContent(main: Screen.Main, vm: AppViewModel, leave: FormLeaveGuard) {
    // Einmal nach dem Verbinden: Erlaubnis für Benachrichtigungen mit Begründung (AND-01)
    NotificationPermissionAsk()
    var tab by rememberSaveable { mutableStateOf(Tab.START) }
    // Reiter vor „Mein Konto“, damit Zurück dorthin führt
    var previousTab by rememberSaveable { mutableStateOf(Tab.START) }
    // „Termin ansehen“ auf „Start“ öffnet genau diesen Termin im Reiter „Termine“
    var terminRequest by rememberSaveable { mutableStateOf<String?>(null) }
    // „Für dich zu tun“ auf „Start“ öffnet den Bereich unter „Ich“ oder „Verein“
    var ichRequest by rememberSaveable { mutableStateOf<String?>(null) }
    var vereinRequest by rememberSaveable { mutableStateOf<String?>(null) }
    // Teil des Reiters „Neues“ (Pinnwand, Umfragen), den „Start“ öffnen will
    var neuesRequest by rememberSaveable { mutableStateOf<String?>(null) }
    // Tipp auf das Widget „Nächster Termin“: diesen Termin öffnen, nur im Konto des Widgets
    val widgetTermin by vm.widgetTermin.collectAsStateWithLifecycle()
    LaunchedEffect(widgetTermin) {
        val (konto, key) = widgetTermin ?: return@LaunchedEffect
        vm.widgetTerminHandled()
        if (de.hubiplan.app.sync.RsvpActionReceiver.accountId(main.account) == konto) leave.request { terminRequest = key; tab = Tab.TERMINE }
    }
    val openRequest by vm.openRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openRequest, leave.busy) { if (openRequest != null && tab != Tab.MITTEILUNGEN) leave.request(action = { tab = Tab.MITTEILUNGEN }, onStay = vm::openHandled) }
    // App-Verknüpfung „Ausweis zeigen“: Reiter „Ich“; den großen Ausweis öffnet der Reiter selbst
    val openCard by vm.openCard.collectAsStateWithLifecycle()
    LaunchedEffect(openCard, leave.busy) { if (openCard && tab != Tab.ICH) leave.request(action = { tab = Tab.ICH }, onStay = vm::cardHandled) }
    // „Helferdienste“ unter „Verein“ öffnet die Helferdienste im Reiter „Aufgaben“
    var helpersRequest by rememberSaveable { mutableStateOf(false) }
    // „Verwaltung“ nur für Konten mit Verwaltungsrechten (Schritt A8)
    val admin by vm.admin.collectAsStateWithLifecycle()
    val pendingTodo by vm.openTodo.collectAsStateWithLifecycle()
    val hasDraft = leave.hasDraft || leave.busy
    androidx.compose.runtime.SideEffect { vm.todoFormActive.value = hasDraft }
    androidx.compose.runtime.DisposableEffect(vm) { onDispose { vm.todoFormActive.value = false } }
    val selectedTodo by vm.selectedTodo.collectAsStateWithLifecycle()
    LaunchedEffect(pendingTodo, leave.busy) {
        val pending = pendingTodo ?: return@LaunchedEffect
        val gleichesKonto = pending.accountId == de.hubiplan.app.sync.RsvpActionReceiver.accountId(main.account)
        when (todoSprung(pending.ready, pending.target.scope, gleichesKonto, tab)) {
            TodoSprung.WECHSELN -> leave.request(action = {
                vm.todoFormActive.value = false
                vm.todoHandled()
                vm.openTodoNotification(pending.accountId, pending.target)
            }, onStay = vm::todoHandled)
            TodoSprung.VERWERFEN -> vm.todoHandled()
            TodoSprung.AUFGABEN -> leave.request(action = {
                main.me?.portal?.firstOrNull { it.id == pending.target.unitId }?.let { vm.selectAccess(it) }
                vm.selectTodo(pending.target)
                vm.todoHandled()
                tab = Tab.AUFGABEN
            }, onStay = vm::todoHandled)
            TodoSprung.VERWALTUNG -> leave.request(action = { tab = Tab.VERWALTUNG }, onStay = vm::todoHandled)
            TodoSprung.NICHTS -> Unit
        }
    }
    val deferredCircular by vm.deferredCircular.collectAsStateWithLifecycle()
    LaunchedEffect(deferredCircular, leave.busy) {
        val request = deferredCircular ?: return@LaunchedEffect
        leave.request(action = {
            vm.todoFormActive.value = false
            vm.resumeCircular(request)
        }, onStay = vm::clearDeferredCircular)
    }
    val adminVisible = admin.visible || pendingTodo?.target?.scope?.let { it != "p" } == true
    val tasksVisible = main.me?.portal?.any { it.hasTodos || it.hasHelpers } == true || selectedTodo?.scope == "p"
    // Ohne Netz zählt der zuletzt gespeicherte Stand: das Notenpult muss offline gehen
    val context = androidx.compose.ui.platform.LocalContext.current
    val notesAccess = notesAccessId(main, context)
    val notesVisible = notesAccess != null
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = wideNavigation(configuration.screenWidthDp, configuration.screenHeightDp)
    // Konto ohne Mitgliederbereich und ohne Verwaltung (z. B. Rolle entzogen): keine Reiter, die
    // ins Leere führen
    // Nach einem Rollenentzug liefert die Übersicht der Verwaltung nichts mehr: Es zählt, dass sie
    // für dieses Konto abgefragt wurde und das Gerät Netz hat
    val leer = ohneInhalt(main.me != null, main.me?.portal?.size ?: 0, admin.owner == accountKey(main.account) && !main.offline, adminVisible)
    // Dieselben fünf Reiter für alle (Richtung „Heute und Verein“)
    val tabs = if (leer) LEERE_REITER else FESTE_REITER
    // Konto ohne Mitgliederbereich: Reiter der Verwaltung statt Start, Termine, Neues
    // Ohne Netz gilt der zuletzt gemerkte Stand: Das Kassenbuch bleibt erreichbar
    val verwaltungAllein = nurVerwaltung(main.me != null || main.ohneZugang, main.me?.portal?.size ?: 0, admin.visible)
    val adminUnits = admin.overview?.allUnits.orEmpty()
    var adminUnitKey by rememberSaveable(accountKey(main.account)) { mutableStateOf<String?>(null) }
    val adminUnit = remember(adminUnits, adminUnitKey) {
        if (adminUnits.isEmpty()) {
            null
        } else {
            de.hubiplan.app.data.LastUnitStore.startUnit(
                adminUnits,
                adminUnitKey ?: de.hubiplan.app.data.LastUnitStore.get(context, "${main.account.server}-${main.account.deviceId}"),
            )
        }
    }
    // Arbeitsbereich Verwaltung: eigene Leiste mit „Zu tun“ und den Bereichen der Rechte, für
    // Konten nur mit Verwaltung immer, sonst nach „Verwaltung“ oben (Richtung „Heute und Verein“)
    val verwaltungModus = verwaltungsModus(verwaltungAllein, tab, adminVisible)
    val vReiter = if (verwaltungModus && adminUnit != null) verwaltungReiter(sectionsFor(adminUnit), adminUnit.menuGroups) else emptyList()
    // Bereich merken: die Verwaltung öffnet im zuletzt genutzten Reiter dieser Einheit
    val reiterKonto = "${main.account.server}-${main.account.deviceId}"
    var vTab by rememberSaveable(accountKey(main.account), adminUnit?.key) {
        mutableStateOf(startReiter(adminUnit?.let { de.hubiplan.app.data.LastUnitStore.reiter(context, reiterKonto, it.key) }))
    }
    // Gemerkt wird nur ein Tipp in der Leiste; „Zurück“ zu „Zu tun“ ändert den gemerkten Reiter nicht
    val reiterMerken: (String) -> Unit = { key ->
        adminUnit?.let { u -> if (merkbarerReiter(key)) de.hubiplan.app.data.LastUnitStore.putReiter(context, reiterKonto, u.key, key) }
    }
    val vAktiv = if (vTab == REITER_ICH) null else gewaehlterReiter(vReiter, vTab)
    // Reiter, die es nicht (mehr) gibt, und „Nur Verwaltung“: Kopfleiste und Zurück richten sich
    // nach [tab] (Verwaltung oder „Mein Konto“)
    LaunchedEffect(tab, leer, adminVisible, notesVisible, verwaltungAllein, vTab) {
        reiterKorrektur(tab, leer, adminVisible, notesVisible, verwaltungAllein, vTab == REITER_ICH)?.let { tab = it }
    }
    val adminIcon = adminVisible && !verwaltungModus
    // Zurück auf oberster Ebene: zum Startreiter statt die App zu schließen (A-04). Hier vor dem
    // Inhalt angelegt, damit Zurück in Listen, Details und Formularen zuerst dort wirkt.
    val back = backTarget(tab, previousTab)
    androidx.activity.compose.BackHandler(enabled = back != null && !verwaltungAllein) { back?.let { target -> leave.request { tab = target } } }
    // Nur Verwaltung: Zurück führt von jedem Reiter zu „Start“, erst von dort aus der App
    androidx.activity.compose.BackHandler(enabled = verwaltungModus && vTab != REITER_START) { leave.request { vTab = REITER_START } }
    val stand by vm.stand.collectAsStateWithLifecycle()
    // Standmodus nur zur Instanz dieses Kontos; beim Kontowechsel schließen
    LaunchedEffect(stand, main.account.server) {
        if (stand?.server?.let { it != main.account.server } == true) vm.closeStand()
    }
    // Standmodus im Vollbild statt der Reiter: so wirkt Zurück sicher dort, und die Sperre der
    // Verwaltung nach 5 Minuten Pause schließt ihn nicht (er arbeitet mit dem Standzugang)
    val openStand = stand
    if (openStand != null) {
        StandScreen(openStand, onClose = vm::closeStand)
        return
    }
    // Notenpult ebenso im Vollbild; beim Kontowechsel schließen
    val pult by vm.pult.collectAsStateWithLifecycle()
    LaunchedEffect(pult, main.account.server, main.account.deviceId) {
        if (pult?.accountKey?.let { it != accountKey(main.account) } == true) vm.closePult()
    }
    val openPult = pult
    if (openPult != null && openPult.accountKey == accountKey(main.account)) {
        NotenPult(openPult, vm, onClose = vm::closePult)
        return
    }
    // Aktiver Reiter deutlich markiert: Fläche in der (kontrastgeprüften) Primärfarbe, mind. 3 : 1
    // zur Leiste in Hell und Dunkel bei jeder Vereinsfarbe (UX-Audit 08.11. A-19)
    val scheme = MaterialTheme.colorScheme
    val barColors = NavigationSuiteDefaults.itemColors(
        navigationBarItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = scheme.onPrimary,
            selectedTextColor = scheme.onSurface,
            indicatorColor = scheme.primary,
            unselectedIconColor = scheme.onSurfaceVariant,
            unselectedTextColor = scheme.onSurfaceVariant,
        ),
        navigationRailItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = scheme.onPrimary,
            selectedTextColor = scheme.onSurface,
            indicatorColor = scheme.primary,
            unselectedIconColor = scheme.onSurfaceVariant,
            unselectedTextColor = scheme.onSurfaceVariant,
        ),
    )
    // Detailansichten melden Pfeil zurück und Titel für die Kopfleiste an (A-01)
    val backHost = remember { BackHost() }
    val detail = backHost.current
    // Navigationsleiste unten auf dem Telefon, seitlich auf dem Tablet (passt sich selbst an)
    val unreadCount = vm.unreadCirculars.collectAsStateWithLifecycle().value.size
    // Rückmeldungen nach Aktionen unten im sichtbaren Bereich (UX-Audit 16.11. AND-08)
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val messageScope = androidx.compose.runtime.rememberCoroutineScope()
    val actionMessages = remember(snackbar, messageScope) { ActionMessages(snackbar, messageScope) }
    // Geteilte Kalenderdatei (W4): in der Verwaltung „Neuer Termin“ vorausgefüllt öffnen
    val sharedEvent by vm.sharedEvent.collectAsStateWithLifecycle()
    LaunchedEffect(sharedEvent, admin.visible, leave.busy) {
        if (sharedEvent == null) return@LaunchedEffect
        when (terminTeilen(tab, admin.visible, admin.overview != null || admin.error != null)) {
            TerminTeilen.WARTEN -> Unit
            TerminTeilen.VERWALTUNG -> leave.request(action = { tab = Tab.VERWALTUNG }, onStay = vm::sharedEventHandled)
            TerminTeilen.HINWEIS -> {
                vm.sharedEventHandled()
                snackbar.showSnackbar(tr("Termine anlegen können nur Konten mit Verwaltungsrechten."))
            }
        }
    }
    val sharedEventError by vm.sharedEventError.collectAsStateWithLifecycle()
    LaunchedEffect(sharedEventError) {
        val message = sharedEventError ?: return@LaunchedEffect
        vm.sharedEventErrorShown()
        snackbar.showSnackbar(message)
    }
    // Zurück in der App mit altem Stand: Ansichten neu laden lassen, aber nie über einer offenen
    // Eingabe oder einem laufenden Speichern
    val wiederDa by vm.wiederDa.collectAsStateWithLifecycle()
    var auffrischen by remember { mutableIntStateOf(wiederDa) }
    LaunchedEffect(wiederDa) { if (!leave.hasDraft && !leave.busy) auffrischen = wiederDa }
    CompositionLocalProvider(LocalBackHost provides backHost, LocalActionMessages provides actionMessages, LocalWiederDa provides auffrischen) {
    // Ein gemeinsamer Faktor für alle Beschriftungen der Leiste: keine sichtbar kleiner als die
    // anderen (UX-Audit 16.11., AND-29)
    val barScale = remember(tabs.map { it.short }, vReiter.map { it.label }) { mutableFloatStateOf(1f) }
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val tastaturOffen = WindowInsets.isImeVisible
    // Kassenmodus am Fest (V9): ohne Leiste und Kopf, Bildschirm bleibt an
    val kasse by vm.verwaltung.kassenmodus.collectAsStateWithLifecycle()
    val ansicht = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(kasse) {
        ansicht.keepScreenOn = kasse != null
        onDispose { ansicht.keepScreenOn = false }
    }
    val leistenArt = when {
        !Kassenmodus.zeigtLeiste(kasse) -> androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.None
        wide -> androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.NavigationRail
        // Beim Tippen keine Reiterleiste über der Tastatur: Die Maske braucht den Platz
        tastaturOffen -> androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.None
        else -> androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.NavigationBar
    }
    val leiste: List<LeistenEintrag> = if (verwaltungModus) {
        vReiter.map { r ->
            LeistenEintrag(r.label, strichsymbol(r.symbol), selected = vAktiv?.key == r.key) {
                if (vAktiv?.key != r.key) leave.request { vTab = r.key; reiterMerken(r.key) }
            }
        } + if (verwaltungAllein) {
            LeistenEintrag(tr("Ich"), strichsymbol(Strich.ICH), selected = vTab == REITER_ICH) {
                if (vTab != REITER_ICH) leave.request { vTab = REITER_ICH }
            }
        } else {
            // Umschalter zurück in den Mitgliederbereich
            LeistenEintrag(tr("Mitglied"), strichsymbol(Strich.START), selected = false) {
                // Der Reiter bleibt gemerkt: beim nächsten Wechsel geht es dort weiter
                leave.request { tab = Tab.START }
            }
        }
    } else tabs.map { t ->
        // Plakette mit der Zahl ungelesener Mitteilungen (UX-Audit 16.11. AND-15)
        LeistenEintrag(t.short, strichsymbol(t.symbol), selected = leistenReiter(tab) == t, zahl = if (t == Tab.MITTEILUNGEN) unreadCount else 0) {
            if (t != tab) leave.request { tab = t }
        }
    }
    androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.background) {
    androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldLayout(
        layoutType = leistenArt,
        navigationSuite = {
            when (leistenArt) {
                // Telefon: schwebende Leiste mit Abstand zum Rand (moderner Look)
                androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.NavigationBar -> SchwebendeLeiste(leiste) { eintrag ->
                    NavigationBarItem(
                        selected = eintrag.selected,
                        onClick = eintrag.onClick,
                        icon = { LeistenSymbol(eintrag) },
                        label = { BarLabel(eintrag.label, barScale) },
                        colors = barColors.navigationBarItemColors,
                    )
                }
                androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType.None -> Unit
                else -> androidx.compose.material3.adaptive.navigationsuite.NavigationSuite(layoutType = leistenArt) {
                    leiste.forEach { eintrag ->
                        item(
                            selected = eintrag.selected,
                            onClick = eintrag.onClick,
                            icon = { LeistenSymbol(eintrag) },
                            label = { BarLabel(eintrag.label, barScale) },
                            colors = barColors,
                        )
                    }
                }
            }
        },
        content = {
        Column(Modifier.fillMaxSize()) {
            val inBrand = kopfInVereinsfarbe(tab, detail != null)
            if (Kassenmodus.zeigtLeiste(kasse)) TopAppBar(
                // In der Verwaltung nicht den persönlichen Zugang als Kopf zeigen; welche Einheit
                // verwaltet wird, steht darunter (UX-Audit 31.10. A04)
                title = {
                    when {
                        detail != null -> Text(
                            detailTitel(detail.title, tab, main.access?.label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.asHeading(),
                        )
                        tab == Tab.VERWALTUNG -> Text(tr("Verwaltung"))
                        tab == Tab.KONTO -> Text(tr("Mein Konto"))
                        else -> AccessPicker(main, vm, onBrand = inBrand)
                    }
                },
                // Wappen der gewählten Einheit vor dem Namen (Schmuck; der Name steht daneben)
                navigationIcon = {
                    val logo by vm.logo.collectAsStateWithLifecycle()
                    val image = remember(logo) { logo?.asImageBitmap() }
                    if (detail != null) {
                        IconButton(onClick = detail.onBack, enabled = detail.enabled) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück"))
                        }
                    } else if (tab == Tab.KONTO && !verwaltungAllein) {
                        IconButton(onClick = { backTarget(tab, previousTab)?.let { target -> leave.request { tab = target } } }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Zurück"))
                        }
                    } else if (image != null && tab != Tab.VERWALTUNG) {
                        Image(image, contentDescription = null, modifier = Modifier.padding(start = Abstand.mittel).size(36.dp))
                    }
                },
                // „Mein Konto“ oben rechts wie im Browser (A-01)
                actions = {
                    // „Verwaltung“ hier statt unten: die Leiste ist für alle gleich
                    if (adminIcon && tab != Tab.KONTO) {
                        IconButton(onClick = { if (tab != Tab.VERWALTUNG) leave.request { tab = Tab.VERWALTUNG } }) {
                            Icon(strichsymbol(Strich.VERWALTUNG), contentDescription = tr("Verwaltung"))
                        }
                    }
                    // Nur Verwaltung: „Mein Konto“ ist dort der Reiter „Ich“
                    if (tab != Tab.KONTO && !verwaltungAllein) {
                        IconButton(onClick = { leave.request { previousTab = tab; tab = Tab.KONTO } }) {
                            Icon(strichsymbol(Strich.KONTO), contentDescription = tr("Mein Konto"))
                        }
                    }
                },
                // Vereinsfarbe nur auf „Start“; überall sonst ein ruhiger Kopf, damit der Inhalt
                // vorn steht (Gestaltung „Frisch mobil“)
                colors = if (inBrand) {
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = LocalBrand.current.brand,
                        titleContentColor = LocalBrand.current.onBrand,
                        navigationIconContentColor = LocalBrand.current.onBrand,
                        actionIconContentColor = LocalBrand.current.onBrand,
                    )
                } else {
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            // Offline als neutrale Fläche, nicht in Fehlerrot (UX-Audit 08.11. A-03)
            // Offline als neutrale Fläche, ein Serverfehler nennt HUBIplan statt des Internets (AND-07)
            if (main.offline) {
                val problem = main.problem
                if (problem != null && !problem.offline) ProblemNotice(problem, onRetry = vm::reload) else OfflineBanner(since = null, onRetry = vm::reload)
                ReloadWhenOnline(vm::reload)
            }
            val access = main.access
            val signedOut by vm.signedOut.collectAsStateWithLifecycle()
            signedOut?.let { SignedOutDialog(it, onReconnect = { vm.signedOutSeen(); vm.addAccount() }, onDismiss = vm::signedOutSeen) }
            val offer by vm.shortcutOffer.collectAsStateWithLifecycle()
            // Nur in der Terminliste, nie über einem geöffneten Termin (A-15)
            if (offer && access != null && tab == Tab.START && detail == null) ShortcutOffer(vm)
            Box(Modifier.fillMaxSize()) {
                // Reiter mit Liste und Detail begrenzen die Breite selbst (ListDetail), alle
                // anderen hier: auf 10-Zoll-Tablets quer keine Knöpfe und Karten über die ganze Breite
                val eigeneBreite = tab == Tab.TERMINE || tab == Tab.MITTEILUNGEN || tab == Tab.AUFGABEN || tab == Tab.NOTEN
                BreiteFuer(eigeneBreite) {
                when {
                    verwaltungAllein && vTab == REITER_ICH -> AccountPane(main, vm)
                    verwaltungModus -> AdminPane(main, vm, reiter = vAktiv, onUnit = { adminUnitKey = it.key })
                    tab == Tab.KONTO -> AccountPane(main, vm)
                    tab == Tab.VERWALTUNG -> AdminPane(main, vm)
                    tab == Tab.AUFGABEN -> MemberTodosPane(main, vm, openHelpers = helpersRequest, onHelpersOpened = { helpersRequest = false })
                    tab == Tab.NOTEN && notesAccess != null -> NotenPane(notesAccess, main, vm)
                    main.me == null && !main.offline -> Loading()
                    // Ob das Konto etwas verwaltet, steht erst mit der Übersicht der Verwaltung fest
                    access == null && main.me != null && admin.owner != accountKey(main.account) && !main.offline -> Loading()
                    // Mitarbeitende ohne Mitgliedschaft und ohne Rolle: „Start“ zeigt, was sie leiten
                    access == null && !main.me?.leading.isNullOrEmpty() -> LeitungPane(main.me?.leading.orEmpty(), vm)
                    access == null && main.me != null -> Message(
                        tr("Für dieses Konto gibt es in der App nichts: Es hat weder Zugang zum Mitgliederbereich noch etwas zu verwalten. Bitte wende dich an deinen Verein."),
                    )
                    access != null && tab == Tab.START -> StartPane(
                        access, main, vm,
                        onTab = { ziel -> leave.request { tab = ziel } },
                        onTermin = { key -> leave.request { terminRequest = key; tab = Tab.TERMINE } },
                        onBereich = { bereich ->
                            leave.request {
                                val teil = neuesTeil(bereich)
                                val ziel = bereichsReiter(bereich)
                                when {
                                    teil != null -> {
                                        neuesRequest = teil.name
                                        tab = Tab.MITTEILUNGEN
                                    }
                                    ziel == Tab.VEREIN -> {
                                        vereinRequest = bereich.name
                                        tab = Tab.VEREIN
                                    }
                                    else -> {
                                        ichRequest = bereich.name
                                        tab = Tab.ICH
                                    }
                                }
                            }
                        },
                        aufgaben = tasksVisible,
                        noten = notesVisible,
                    )
                    access != null && tab == Tab.TERMINE -> EventsPane(access, vm, open = terminRequest, onOpened = { terminRequest = null })
                    access != null && tab == Tab.MITTEILUNGEN -> NeuesPane(access, vm, request = neuesRequest, onRequestHandled = { neuesRequest = null })
                    access != null && tab == Tab.ICH -> IchPane(
                        access, main, vm,
                        request = ichRequest,
                        onRequestHandled = { ichRequest = null },
                    )
                    // Noten gehen auch ohne Netz und ohne Mitgliederbereich (nur Notenpult)
                    tab == Tab.VEREIN && (access != null || notesVisible || tasksVisible) -> VereinPane(
                        access, main, vm,
                        aufgaben = tasksVisible,
                        noten = notesVisible,
                        onTab = { ziel -> leave.request { tab = ziel } },
                        onHelpers = { leave.request { helpersRequest = true; tab = Tab.AUFGABEN } },
                        request = vereinRequest,
                        onRequestHandled = { vereinRequest = null },
                    )
                    // Ohne Netz: wenigstens den gespeicherten Ausweis zeigen
                    main.offline && tab == Tab.ICH -> OfflineCardPane(main, vm)
                    // Ohne Netz beim Kaltstart: Hinweis statt leerer Fläche, dazu wartende
                    // Kassenvorgänge dieses Telefons (UX-Audit 31.10. A15, F03)
                    main.offline -> OfflinePane(main, events = tab == Tab.TERMINE || tab == Tab.START, vm)
                }
                }
                androidx.compose.material3.SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
        }
    })
    }
    }
}

/**
 * Beschriftung der Navigationsleiste: immer eine Zeile. Passt sie bei großer Schrift nicht in die
 * Breite, wird sie schrittweise kleiner, höchstens bis zur Standardgröße (A-14).
 */
@Composable
private fun BarLabel(text: String, shared: androidx.compose.runtime.MutableFloatState) {
    val base = LocalTextStyle.current
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val min = barLabelMinScale(fontScale)
    var scale by shared
    var fits by remember(text, base, fontScale) { mutableStateOf(false) }
    Text(
        text,
        maxLines = 1,
        softWrap = false,
        style = base.copy(fontSize = base.fontSize * scale, hyphens = Hyphens.None),
        modifier = Modifier.drawWithContent { if (fits) drawContent() },
        onTextLayout = { layout ->
            if (layout.didOverflowWidth && scale > min) scale = (scale - 0.05f).coerceAtLeast(min) else fits = true
        },
    )
}

/** Kleinster Faktor für [BarLabel]: nie kleiner als bei Standardschrift, höchstens auf 60 %. */
internal fun barLabelMinScale(fontScale: Float): Float = (1f / fontScale.coerceAtLeast(1f)).coerceIn(0.6f, 1f)

/**
 * Einmaliges Angebot nach dem Verbinden: Verknüpfung mit Wappen und Namen anlegen. Kompakt in
 * einer Zeile, damit auch bei großer Schrift der erste Termin sichtbar bleibt (UX-Audit 08.11. A-15);
 * wer es gesehen hat, bekommt es beim nächsten Start nicht noch einmal („Mein Konto“ hat den Knopf).
 */
@Composable
private fun ShortcutOffer(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.shortcutOfferSeen() }
    Card(Modifier.fillMaxWidth().padding(horizontal = Abstand.rand, vertical = Abstand.klein)) {
        Row(
            Modifier.padding(start = Abstand.rand, end = Abstand.eng),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Abstand.klein),
        ) {
            Text(tr("Auf den Startbildschirm legen?"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.pinShortcut() }) { Text(tr("Hinzufügen")) }
            IconButton(onClick = vm::dismissShortcutOffer) {
                Icon(Icons.Filled.Close, contentDescription = tr("Nicht jetzt"))
            }
        }
    }
}

@Composable
private fun AccessPicker(main: Screen.Main, vm: AppViewModel, onBrand: Boolean = true) {
    val leave = LocalFormLeaveGuard.current
    val accesses = main.me?.portal.orEmpty()
    val current = main.access
    var open by rememberSaveable { mutableStateOf(false) }
    if (accesses.size <= 1) {
        KopfName(current?.label ?: "HUBIplan")
        return
    }
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.dropdown(tr("Verein oder Gruppe"), current?.label ?: tr("keine gewählt"), open)) {
            DropdownText(
                current?.label ?: tr("Verein oder Gruppe wählen"),
                color = if (onBrand) LocalBrand.current.onBrand else MaterialTheme.colorScheme.onSurface,
                kopf = true,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            accesses.forEach { a ->
                // Ansprechpartner sehen die Organisation dazu (J7)
                // Häkchen am gewählten Zugang (AND-26)
                DropdownMenuItem(text = { Text(a.label) }, leadingIcon = { MenuCheck(a.id == current?.id) }, onClick = {
                    open = false
                    if (a.id != current?.id) { if (leave == null) vm.selectAccess(a) else leave.request { vm.selectAccess(a) } }
                })
            }
        }
    }
}

/**
 * Ob das Detail als Blatt über der Liste erscheint (V10): nur auf schmalen Bildschirmen und nur
 * dort, wo die Liste es wünscht; auf breiten stehen Liste und Detail ohnehin nebeneinander.
 */
internal fun detailAlsBlatt(breite: androidx.compose.ui.unit.Dp, blatt: Boolean): Boolean = blatt && breite < TWO_PANE_MIN_WIDTH

/**
 * Liste und Detail: auf schmalen Bildschirmen nacheinander, mit [blatt] als hohes Blatt über der
 * sichtbaren Liste, auf breiten nebeneinander. [detail] ist null, solange nichts gewählt ist.
 */
@Composable
fun ListDetail(
    hasDetail: Boolean,
    onBack: () -> Unit,
    list: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    emptyDetail: String,
    blatt: Boolean = false,
) {
    val leave = LocalFormLeaveGuard.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val boxWidth = maxWidth
        // Das Blatt regelt Zurück selbst (Wischen nach unten, Zurück-Geste)
        androidx.activity.compose.BackHandler(enabled = hasDetail && !detailAlsBlatt(boxWidth, blatt)) {
            if (leave == null) onBack() else leave.request(onBack)
        }
        if (detailAlsBlatt(boxWidth, blatt)) {
            Lesebreite { list() }
            if (hasDetail) DetailBlatt(leave, onBack, detail)
        } else if (boxWidth >= TWO_PANE_MIN_WIDTH) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(listenBreite(boxWidth)).fillMaxHeight()) { list() }
                VerticalDivider()
                Box(Modifier.fillMaxSize()) {
                    if (hasDetail) Lesebreite { detail() } else Message(emptyDetail)
                }
            }
        } else {
            Lesebreite {
                if (hasDetail) {
                    detail()
                } else {
                    list()
                }
            }
        }
    }
}

/**
 * Hohes Blatt mit dem Detail über der Liste (V10). Wischen nach unten, Zurück oder der Pfeil im
 * Blatt schließt es; ein angefangenes Formular fragt vorher nach.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailBlatt(leave: FormLeaveGuard?, onBack: () -> Unit, detail: @Composable () -> Unit) {
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { ziel ->
            if (ziel == SheetValue.Hidden && leave?.hasDraft == true) {
                leave.request(onBack)
                false
            } else {
                true
            }
        },
    )
    ModalBottomSheet(onDismissRequest = onBack, sheetState = state) {
        // Pfeil und Titel stehen im Blatt, nicht in der Kopfleiste dahinter
        androidx.compose.runtime.CompositionLocalProvider(LocalBackHost provides null) {
            Lesebreite { detail() }
        }
    }
}

/** [Lesebreite], außer [frei]: dann regelt der Inhalt seine Breite selbst. */
@Composable
private fun BreiteFuer(frei: Boolean, content: @Composable () -> Unit) {
    if (frei) content() else Lesebreite(content)
}

@Composable
fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(Abstand.gross), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularProgressIndicator(
            Modifier.semantics { contentDescription = tr("Lädt") }.announce(),
        )
    }
}

@Composable
private fun OfflineCardPane(main: Screen.Main, vm: AppViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember(main.account.server, main.account.deviceId) {
        de.hubiplan.app.data.CardStore(context, de.hubiplan.app.data.CardStore.key(main.account.server, main.account.deviceId))
    }
    val accessId = main.account.selectedAccess
    Column(
        Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(Abstand.rand),
        verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
    ) {
        if (accessId == null) {
            Text(tr("Ohne Netz ist noch kein Ausweis gespeichert."))
        } else {
            // Verknüpfung „Ausweis zeigen“ ohne Netz: gespeicherten Ausweis groß
            val openCard by vm.openCard.collectAsStateWithLifecycle()
            var bigRequest by remember { mutableIntStateOf(0) }
            LaunchedEffect(openCard) { if (openCard) { bigRequest++; vm.cardHandled() } }
            MemberCardSection(store, accessId, null, bigRequest = bigRequest)
        }
    }
}

/**
 * Ohne Netz beim Start: zuletzt geladene Termine bzw. Mitteilungen mit Standzeit, nur zum Lesen
 * (UX-Audit 16.11. AND-07). Ohne gespeicherten Stand der bisherige Hinweis.
 */
@Composable
private fun OfflinePane(main: Screen.Main, events: Boolean, vm: AppViewModel) {
    val accessId = main.account.selectedAccess
    var savedEvents by remember(accessId) { mutableStateOf<de.hubiplan.app.data.OfflineStore.Saved<List<de.hubiplan.app.data.Occurrence>>?>(null) }
    var savedCirculars by remember(accessId) { mutableStateOf<de.hubiplan.app.data.OfflineStore.Saved<List<de.hubiplan.app.data.CircularItem>>?>(null) }
    LaunchedEffect(accessId) {
        if (accessId == null) return@LaunchedEffect
        val store = vm.offlineStore() ?: return@LaunchedEffect
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            savedEvents = store.events(accessId)
            savedCirculars = store.circulars(accessId)
        }
    }
    val saved = if (events) savedEvents else savedCirculars
    if (saved != null) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(
                    tr("Gespeicherter Stand von {time}. Zusagen und Antworten gehen erst wieder mit Verbindung.", "time" to formatSince(saved.savedAt, System.currentTimeMillis())),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = Abstand.rand, vertical = Abstand.klein),
                )
            }
            if (events) {
                val list = savedEvents?.items.orEmpty()
                if (list.isEmpty()) item { Text(tr("Keine anstehenden Termine."), Modifier.padding(Abstand.rand)) }
                list.forEach { occ ->
                    item(key = occ.key) {
                        EventRow(occ, false, null)
                        androidx.compose.material3.HorizontalDivider()
                    }
                }
            } else {
                val list = savedCirculars?.items.orEmpty()
                if (list.isEmpty()) item { Text(tr("Noch keine Mitteilungen."), Modifier.padding(Abstand.rand)) }
                list.forEach { c ->
                    item(key = c.id) {
                        CircularRow(c, false, onClick = null)
                        androidx.compose.material3.HorizontalDivider()
                    }
                }
            }
            item { Column(Modifier.padding(Abstand.rand)) { PendingLocalCard(main) } }
        }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(Abstand.rand),
        verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
    ) {
        Text(
            if (events) {
                tr("Ohne Verbindung lassen sich die Termine nicht laden. Ist der Abgleich mit dem Gerätekalender eingeschaltet, stehen sie dort.")
            } else {
                tr("Ohne Verbindung lassen sich die Mitteilungen nicht laden. Sie erscheinen, sobald wieder Verbindung besteht.")
            },
        )
        PendingLocalCard(main)
    }
}

/** Kommt die Verbindung zurück, selbst neu laden statt auf „Erneut laden“ zu warten (AND-07). */
@Composable
private fun ReloadWhenOnline(reload: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val current by androidx.compose.runtime.rememberUpdatedState(reload)
    androidx.compose.runtime.DisposableEffect(context) {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                main.post { current() }
            }
        }
        val registered = runCatching { cm?.registerDefaultNetworkCallback(callback) }.isSuccess && cm != null
        onDispose { if (registered) runCatching { cm.unregisterNetworkCallback(callback) } }
    }
}

/**
 * Noch nicht gesendete Buchungen und Quittungen dieses Kontos, auch ohne Netz sichtbar (F03).
 * Außerhalb der entsperrten Verwaltung nur die Anzahl, ohne Entschlüsseln (GA-S10).
 */
@Composable
fun PendingLocalCard(main: Screen.Main) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val key = de.hubiplan.app.data.LocalAccountData.key(main.account.server, main.account.deviceId)
    var count by remember(key) { mutableStateOf(0) }
    LaunchedEffect(key) {
        count = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                de.hubiplan.app.data.DraftStore(context, key).count() + de.hubiplan.app.data.ReceiptStore(context, key).count()
            }.getOrDefault(0)
        }
    }
    if (count == 0) return
    androidx.compose.material3.Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            Text(
                pendingCountText(count),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.asHeading(),
            )
            Text(
                tr("Sie liegen verschlüsselt auf diesem Gerät und werden gesendet, sobald Verbindung besteht und du die Verwaltung öffnest. Einzelheiten stehen dort."),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** „1 Kassenvorgang wartet auf Versand“ / „3 Kassenvorgänge warten auf Versand“. */
fun pendingCountText(count: Int): String =
    if (count == 1) tr("1 Kassenvorgang wartet auf Versand") else tr("{count} Kassenvorgänge warten auf Versand", "count" to count)

/** Ein Konto wurde auf diesem Gerät abgemeldet; die App zeigt jetzt ein anderes (AND-16). */
@Composable
private fun SignedOutDialog(info: AppViewModel.SignedOut, onReconnect: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Konto abgemeldet")) },
        text = {
            Text(
                tr(
                    "{dropped} wurde auf diesem Gerät abgemeldet. Du siehst jetzt {now}.",
                    "dropped" to info.dropped,
                    "now" to info.now,
                ),
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(tr("OK")) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onReconnect) { Text(tr("Neu verbinden")) } },
    )
}

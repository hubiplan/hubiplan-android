package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.CircularItem
import de.hubiplan.app.data.Occurrence
import de.hubiplan.app.data.PortalAccess
import de.hubiplan.app.data.StartTodo
import de.hubiplan.app.tr
import de.hubiplan.app.trn
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import de.hubiplan.app.logik.formatWhen
import de.hubiplan.app.logik.problem

/** So weit schaut „Start“ nach vorn; die ganze Liste steht unter „Termine“. */
private const val START_TAGE = 120L

/** Der nächste Termin für „Start“: der früheste, der nicht abgesagt ist. */
internal fun naechsterTermin(termine: List<Occurrence>): Occurrence? = termine.firstOrNull { !it.isCancelled }

/** Termine, die noch auf die eigene Rückmeldung warten (ohne den schon groß gezeigten). */
internal fun offeneRueckmeldungen(termine: List<Occurrence>, ohne: Occurrence? = null): Int =
    termine.count { it.rsvpEnabled && !it.isCancelled && it.myResponse == null && it.key != ohne?.key }

/** Kann auf „Start“ gleich zu- oder abgesagt werden? */
internal fun wartetAufAntwort(termin: Occurrence): Boolean = termin.rsvpEnabled && !termin.isCancelled && termin.myResponse == null

/** Was „Start“ oben zeigt: vom Server ([StartSeite]) oder, bei älteren Ständen, aus der Terminliste. */
internal data class StartInhalt(val naechster: Occurrence?, val todo: List<StartTodo>)

/** Inhalt aus der Terminliste, wenn HUBIplan den Abruf „start“ noch nicht kennt. */
internal fun startAusTerminen(termine: List<Occurrence>): StartInhalt {
    val offen = offeneRueckmeldungen(termine)
    val todo = if (offen > 0) {
        listOf(StartTodo("rsvp", trn("{n} Termin wartet auf deine Rückmeldung", "{n} Termine warten auf deine Rückmeldung", offen), offen, "events"))
    } else {
        emptyList()
    }
    return StartInhalt(naechsterTermin(termine), todo)
}

/** Bereich unter „Ich“, in den eine Zeile „Für dich zu tun“ führt; null: Reiter „Termine“ oder unbekannt. */
internal fun startBereich(target: String): IchBereich? = when (target) {
    "surveys" -> IchBereich.UMFRAGEN
    "orders" -> IchBereich.BESTELLUNGEN
    "fee_proofs" -> IchBereich.NACHWEISE
    "expenses" -> IchBereich.AUSLAGEN
    "training" -> IchBereich.TRAINING
    "teams" -> IchBereich.MANNSCHAFTEN
    "pinboard" -> IchBereich.PINNWAND
    else -> null
}

/** Symbol einer Zeile „Für dich zu tun“. */
internal fun startSymbol(target: String): Strich = when (target) {
    "events" -> Strich.ZU_ERLEDIGEN
    "surveys" -> Strich.UMFRAGE
    "orders" -> Strich.BESTELLUNG
    "fee_proofs" -> Strich.NACHWEIS
    "expenses" -> Strich.GELD
    "training" -> Strich.TRAINING
    "teams" -> Strich.MITGLIEDER
    "pinboard" -> Strich.PINNWAND
    else -> Strich.ZU_ERLEDIGEN
}

/** Zeilen, die diese App-Fassung und dieser Zugang öffnen können. */
internal fun startZeilen(todo: List<StartTodo>, bereiche: List<IchBereich>): List<StartTodo> =
    todo.filter { it.count > 0 && (it.target == "events" || startBereich(it.target) in bereiche) }

/** Stand der Einführung; eine höhere Zahl zeigt sie allen noch einmal. */
internal const val EINFUEHRUNG_STAND = 1

/** Einführung zeigen? Erst wenn die Einstellungen geladen sind und dieser Stand noch nicht geschlossen wurde. */
internal fun zeigtEinfuehrung(gesehen: Int?, stand: Int = EINFUEHRUNG_STAND): Boolean = gesehen != null && gesehen < stand

/** Zeilen der Einführung: wo was steht. */
internal fun einfuehrungZeilen(): List<Pair<Strich, String>> = listOf(
    Strich.START to tr("„Start“ zeigt deinen nächsten Termin und was auf dich wartet."),
    Strich.NEUES to tr("„Neues“ fasst Mitteilungen, Pinnwand und Umfragen zusammen."),
    Strich.ICH to tr("„Ich“ zeigt deinen Ausweis und „Mein Bereich“ in vier Gruppen."),
)

/** Einmaliger Hinweis „So findest du dich zurecht“ nach dem Umbau der Oberfläche. */
@Composable
private fun Einfuehrung(onClose: () -> Unit) {
    Karte {
        Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            Text(tr("So findest du dich zurecht"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
            einfuehrungZeilen().forEach { (symbol, text) ->
                Row(horizontalArrangement = Arrangement.spacedBy(Abstand.mittel), verticalAlignment = Alignment.CenterVertically) {
                    SymbolKopf(strichsymbol(symbol))
                    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
            TextButton(onClick = onClose) { Text(tr("Verstanden")) }
        }
    }
}

/**
 * Reiter „Start“ (Gestaltung „Frisch mobil“): der nächste Termin mit Zusage und Absage, was
 * gerade auf dich wartet, die Kacheln der Startseite und der Ausweis.
 */
@Composable
internal fun StartPane(
    access: PortalAccess,
    main: Screen.Main,
    vm: AppViewModel,
    onTab: (Tab) -> Unit,
    onTermin: (String) -> Unit,
    onBereich: (IchBereich) -> Unit,
    aufgaben: Boolean = false,
    noten: Boolean = false,
) {
    val start = remember(access.id) { Loadable<StartInhalt>() }
    var anfrage by rememberSaveable(access.id) { mutableStateOf("") }
    BeiRueckkehr(start::reload)
    LaunchedEffect(access.id, start.tick) {
        val api = vm.api() ?: return@LaunchedEffect
        start.load(vm::deviceRevoked) {
            try {
                api.start(access.id).let { StartInhalt(it.nextEvent, it.todo) }
            } catch (e: ApiException) {
                // Älterer HUBIplan-Stand ohne „start“: aus der Terminliste bauen
                if (e.status != 404) throw e
                val heute = LocalDate.now()
                startAusTerminen(api.events(access.id, heute.toString(), heute.plusDays(START_TAGE).toString()))
            }
        }
    }
    val ungelesen = vm.unreadCirculars.collectAsStateWithLifecycle().value.size
    val settings by vm.einstellungen.settings.collectAsStateWithLifecycle()
    val inhalt = start.value
    val naechster = inhalt?.naechster
    Refreshable(refreshing = start.refreshing, onRefresh = start::refresh) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand),
            verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
        ) {
            OutlinedTextField(
                value = anfrage,
                onValueChange = { anfrage = it },
                label = { Text(tr("In der App suchen")) },
                leadingIcon = { Icon(strichsymbol(Strich.SUCHE), contentDescription = null) },
                trailingIcon = {
                    if (anfrage.isNotEmpty()) {
                        IconButton(onClick = { anfrage = "" }) {
                            Icon(strichsymbol(Strich.SCHLIESSEN), contentDescription = tr("Suche leeren"))
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
            if (sucht(anfrage)) {
                StartSuche(
                    access, vm, anfrage,
                    ziele = remember(access, aufgaben, noten) { suchZiele(ichBereiche(access), aufgaben, noten, access.hasCard) },
                    onZiel = { ziel ->
                        when (ziel) {
                            is SuchZiel.Bereich -> onBereich(ziel.bereich)
                            SuchZiel.Aufgaben -> onTab(Tab.AUFGABEN)
                            SuchZiel.Noten -> onTab(Tab.NOTEN)
                            SuchZiel.Ausweis -> vm.openCard()
                        }
                    },
                    onTermin = onTermin,
                )
                return@Column
            }
            // Einmal je Konto: was sich mit der neuen Oberfläche geändert hat
            if (zeigtEinfuehrung(settings.introSeen)) {
                Einfuehrung(onClose = { vm.einstellungen.setIntroSeen(EINFUEHRUNG_STAND) })
            }
            Abschnittstitel(tr("Nächster Termin"), aktion = tr("Alle Termine"), onAktion = { onTab(Tab.TERMINE) })
            when {
                inhalt == null && start.problem == null -> Karte { Platzhalter(tr("Wird geladen …"), zeilen = 1) }
                inhalt == null -> start.problem?.let { ProblemNotice(it, onRetry = start::refresh) }
                naechster == null -> Karte { Leerzustand(strichsymbol(Strich.TERMINE), tr("Keine anstehenden Termine.")) }
                else -> NaechsterTermin(access, naechster, vm, onOpen = { onTermin(naechster.key) }, onChanged = start::reload)
            }

            val zeilen = startZeilen(inhalt?.todo.orEmpty(), remember(access) { ichBereiche(access) })
            if (zeilen.isNotEmpty() || ungelesen > 0) {
                Abschnittstitel(tr("Für dich zu tun"))
                Karte {
                    zeilen.forEachIndexed { i, zeile ->
                        if (i > 0) ZeilenTrenner()
                        Zeile(
                            zeile.title,
                            symbol = strichsymbol(startSymbol(zeile.target)),
                            onClick = { startBereich(zeile.target)?.let(onBereich) ?: onTab(Tab.TERMINE) },
                            ende = { Zaehler(zeile.count) },
                        )
                    }
                    if (zeilen.isNotEmpty() && ungelesen > 0) ZeilenTrenner()
                    if (ungelesen > 0) {
                        Zeile(
                            trn("{n} neue Mitteilung", "{n} neue Mitteilungen", ungelesen),
                            symbol = strichsymbol(Strich.MITTEILUNG),
                            onClick = { onTab(Tab.MITTEILUNGEN) },
                            ende = { Zaehler(ungelesen) },
                        )
                    }
                }
            }

            // Kacheln wie auf der Startseite im Browser: mit Anlass von selbst
            TilesOverview(
                server = main.account.server,
                reloadKey = access.id to start.tick,
                load = { vm.api()?.let { api -> still(vm) { api.memberTiles(access.id) } } },
                save = { key, state -> vm.api()?.let { api -> still(vm) { api.setMemberTile(access.id, key, state) } } },
            )

            if (access.hasCard) {
                Abschnittstitel(tr("Schnell erreichbar"))
                Karte {
                    Zeile(tr("Ausweis zeigen"), symbol = strichsymbol(Strich.AUSWEIS), onClick = { vm.openCard() })
                }
            }
        }
    }
}

/** So weit voraus lädt die Suche Termine, wenn noch keine auf dem Gerät liegen (wie „Termine“). */
private const val SUCHE_TAGE = 400L

/**
 * Treffer der Suche (V6) in den Daten auf dem Gerät: Bereiche, die zuletzt geladenen Termine und
 * Mitteilungen. Liegen noch keine Termine vor, lädt sie die Suche einmal.
 */
@Composable
private fun StartSuche(
    access: PortalAccess,
    vm: AppViewModel,
    anfrage: String,
    ziele: List<SuchZiel>,
    onZiel: (SuchZiel) -> Unit,
    onTermin: (String) -> Unit,
) {
    var termine by remember(access.id) { mutableStateOf<List<Occurrence>?>(null) }
    var mitteilungen by remember(access.id) { mutableStateOf<List<CircularItem>>(emptyList()) }
    LaunchedEffect(access.id) {
        val store = vm.offlineStore()
        val gespeichert = withContext(Dispatchers.IO) { store?.events(access.id)?.items to store?.circulars(access.id)?.items }
        mitteilungen = gespeichert.second.orEmpty()
        termine = gespeichert.first.orEmpty()
        if (gespeichert.first.isNullOrEmpty()) {
            val api = vm.api() ?: return@LaunchedEffect
            val heute = LocalDate.now()
            still(vm) { api.events(access.id, heute.toString(), heute.plusDays(SUCHE_TAGE).toString()) }?.let {
                vm.eventsLoaded(access.id, it)
                termine = it
            }
        }
    }
    val ergebnis = remember(anfrage, ziele, termine, mitteilungen) { appSuche(anfrage, ziele, termine.orEmpty(), mitteilungen) }
    if (ergebnis.leer) {
        Karte { Leerzustand(strichsymbol(Strich.SUCHE), tr("Nichts gefunden.")) }
        return
    }
    if (ergebnis.ziele.isNotEmpty()) {
        Abschnittstitel(tr("Bereiche"))
        Karte {
            ergebnis.ziele.forEachIndexed { i, ziel ->
                if (i > 0) ZeilenTrenner()
                Zeile(zielTitel(ziel), symbol = strichsymbol(zielSymbol(ziel)), onClick = { onZiel(ziel) })
            }
        }
    }
    if (ergebnis.termine.isNotEmpty()) {
        Abschnittstitel(tr("Termine"))
        Karte {
            ergebnis.termine.forEachIndexed { i, termin ->
                if (i > 0) ZeilenTrenner()
                Zeile(
                    termin.title,
                    detail = formatWhen(termin.startsAt, termin.endsAt, termin.allDay),
                    symbol = strichsymbol(Strich.TERMINE),
                    onClick = { onTermin(termin.key) },
                )
            }
        }
    }
    if (ergebnis.mitteilungen.isNotEmpty()) {
        Abschnittstitel(tr("Mitteilungen"))
        Karte {
            ergebnis.mitteilungen.forEachIndexed { i, mitteilung ->
                if (i > 0) ZeilenTrenner()
                Zeile(
                    mitteilung.subject,
                    detail = mitteilung.sender.ifBlank { null },
                    symbol = strichsymbol(Strich.MITTEILUNG),
                    onClick = { vm.openCircular(vm.activeSlot.value, access.id, mitteilung.id) },
                )
            }
        }
    }
}

private fun zielSymbol(ziel: SuchZiel): Strich = when (ziel) {
    is SuchZiel.Bereich -> ichSymbol(ziel.bereich)
    SuchZiel.Aufgaben -> Strich.AUFGABEN
    SuchZiel.Noten -> Strich.NOTEN
    SuchZiel.Ausweis -> Strich.AUSWEIS
}

private suspend fun <T> still(vm: AppViewModel, block: suspend () -> T): T? = try {
    block()
} catch (e: ApiException) {
    if (e.status == 401) vm.deviceRevoked(e)
    null
}

/** Karte des nächsten Termins: Datum, Titel, Ort und gleich die Rückmeldung. */
@Composable
private fun NaechsterTermin(access: PortalAccess, termin: Occurrence, vm: AppViewModel, onOpen: () -> Unit, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    val meldungen = LocalActionMessages.current
    val bestaetigung = rememberBestaetigung()
    var busy by remember(termin.key) { mutableStateOf(false) }
    fun antworten(status: String) {
        if (busy) return
        val api = vm.api() ?: return
        busy = true
        scope.launch {
            try {
                api.respond(access.id, termin.eventId, status)
                bestaetigung()
                meldungen?.show(if (status == "yes") tr("Deine Zusage ist gespeichert.") else tr("Deine Absage ist gespeichert."))
                onChanged()
                vm.syncSoon()
            } catch (e: ApiException) {
                if (e.status == 401) vm.deviceRevoked(e) else meldungen?.show(e.problem().text, error = true)
            } finally {
                busy = false
            }
        }
    }
    Karte {
        Row(
            Modifier.fillMaxWidth().padding(Abstand.rand),
            horizontalArrangement = Arrangement.spacedBy(Abstand.mittel),
            verticalAlignment = Alignment.Top,
        ) {
            DatumKaestchen(termin.startsAt)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Abstand.zeile)) {
                Text(termin.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.asHeading())
                Text(formatWhen(termin.startsAt, termin.endsAt, termin.allDay), style = MaterialTheme.typography.bodyMedium)
                val ort = listOf(termin.location, termin.owner).filter { it.isNotBlank() }.joinToString(" · ")
                if (ort.isNotBlank()) {
                    Text(ort, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (termin.rsvpEnabled && !wartetAufAntwort(termin)) {
                    Row(Modifier.padding(top = Abstand.eng)) { RsvpStatus(termin.myResponse) }
                }
            }
        }
        if (wartetAufAntwort(termin)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Abstand.rand),
                horizontalArrangement = Arrangement.spacedBy(Abstand.klein),
            ) {
                Button(onClick = { antworten("yes") }, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(tr("Zusage")) }
                OutlinedButton(onClick = { antworten("no") }, enabled = !busy, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(tr("Absage")) }
            }
        }
        TextButton(onClick = onOpen, modifier = Modifier.padding(horizontal = Abstand.eng)) { Text(tr("Termin ansehen")) }
    }
}

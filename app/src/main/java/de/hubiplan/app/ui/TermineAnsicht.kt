package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.EventDetail
import de.hubiplan.app.data.Occurrence
import de.hubiplan.app.data.PortalAccess
import de.hubiplan.app.data.VideoRoom
import de.hubiplan.app.data.rideDay
import java.time.LocalDate
import kotlinx.coroutines.launch
import de.hubiplan.app.data.safeExternalUrl
import de.hubiplan.app.data.OSM_HOSTS
import de.hubiplan.app.data.GOOGLE_MAPS_HOSTS
import de.hubiplan.app.tr
import de.hubiplan.app.trk
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalContext
import de.hubiplan.app.logik.formatDate
import de.hubiplan.app.logik.formatWhen
import de.hubiplan.app.logik.monatTitel
import de.hubiplan.app.logik.Problem
import de.hubiplan.app.logik.problem

/** Termine wie im Kalender-Abo: von heute bis gut ein Jahr voraus. */
private const val DAYS_AHEAD = 400L

@Composable
fun EventsPane(access: PortalAccess, vm: AppViewModel, open: String? = null, onOpened: () -> Unit = {}) {
    // Liste bleibt beim Aktualisieren sichtbar; Ziehen lädt neu (UX-Audit 08.11. A-02)
    val events = remember(access.id) { Loadable<List<Occurrence>>() }
    BeiRueckkehr(events::reload)
    // Gewählt ist der Einzeltermin (Schlüssel der Wiederholung), nicht die ganze Serie (UX-Audit 31.10. A05)
    var selected by rememberSaveable(access.id) { mutableStateOf<String?>(null) }
    // Nur Termine zeigen, die noch auf die eigene Rückmeldung warten
    var nurOffene by rememberSaveable(access.id) { mutableStateOf(false) }
    // Von „Start“ aus geöffnet: genau diesen Termin zeigen
    LaunchedEffect(open) {
        if (open != null) {
            selected = open
            onOpened()
        }
    }

    LaunchedEffect(access.id, events.tick) {
        val api = vm.api() ?: return@LaunchedEffect
        events.load(vm::deviceRevoked) {
            val today = LocalDate.now()
            api.events(access.id, today.toString(), today.plusDays(DAYS_AHEAD).toString())
                .also { vm.eventsLoaded(access.id, it) }
        }
    }

    ListDetail(
        hasDetail = selected != null,
        onBack = { selected = null },
        emptyDetail = tr("Termin auswählen"),
        blatt = true,
        list = {
            LoadableList(events, empty = tr("Keine anstehenden Termine."), isEmpty = { it.isEmpty() }, emptySymbol = Strich.TERMINE) { list ->
                val offen = list.count(::wartetAufAntwort)
                // Der Filter fällt weg, sobald nichts mehr offen ist
                val gezeigt = if (nurOffene && offen > 0) list.filter(::wartetAufAntwort) else list
                LazyColumn(Modifier.fillMaxSize()) {
                    if (offen > 0) {
                        item(key = "filter") {
                            FilterChip(
                                selected = nurOffene,
                                onClick = { nurOffene = !nurOffene },
                                label = { Text(tr("{n} ohne Rückmeldung", "n" to offen)) },
                                modifier = Modifier.padding(horizontal = Abstand.rand),
                            )
                        }
                    }
                    // Zwischenüberschrift je Monat, damit lange Listen Halt geben
                    terminGruppen(gezeigt).forEach { (monat, termine) ->
                        if (monat.isNotEmpty()) {
                            item(key = "monat-$monat") {
                                Abschnittstitel(monat, Modifier.padding(start = Abstand.rand, end = Abstand.rand, top = Abstand.mittel, bottom = Abstand.eng))
                            }
                        }
                        items(termine, key = { it.key }) { occ ->
                            EventRow(occ, occ.key == selected) { selected = occ.key }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        detail = {
            val list = events.value.orEmpty()
            list.firstOrNull { it.key == selected }?.let { occ ->
                val series = list.count { it.eventId == occ.eventId } > 1
                EventDetailView(access, occ, series, vm, onBack = { selected = null }) { events.reload() }
            }
        },
    )
}

/** Termine in der Reihenfolge der Liste, gruppiert nach Monat („November 2026“). */
internal fun terminGruppen(termine: List<Occurrence>): List<Pair<String, List<Occurrence>>> {
    val gruppen = mutableListOf<Pair<String, MutableList<Occurrence>>>()
    for (termin in termine) {
        val monat = monatTitel(termin.startsAt, termin.allDay)
        if (gruppen.lastOrNull()?.first == monat) gruppen.last().second.add(termin) else gruppen.add(monat to mutableListOf(termin))
    }
    return gruppen
}

/** Zeile eines Termins; ohne [onClick] nur zum Lesen (gespeicherter Stand ohne Netz, AND-07). */
@Composable
internal fun EventRow(occ: Occurrence, isSelected: Boolean, onClick: (() -> Unit)?) {
    ListItem(
        // Gewählter Termin (Tablet) nicht nur farbig: TalkBack sagt „ausgewählt“ (A-06)
        modifier = (if (onClick != null) Modifier.openRow(onClick = onClick) else Modifier).semantics { if (isSelected) selected = true }
            .selectedRowMark(isSelected, MaterialTheme.colorScheme.onPrimaryContainer),
        colors = selectedRowColors(isSelected),
        leadingContent = { DatumKaestchen(occ.startsAt, gedaempft = occ.isCancelled) },
        headlineContent = {
            Text(
                occ.title,
                textDecoration = if (occ.isCancelled) TextDecoration.LineThrough else null,
            )
        },
        supportingContent = {
            Column {
                Text(formatWhen(occ.startsAt, occ.endsAt, occ.allDay))
                val place = listOf(occ.location, occ.owner).filter { it.isNotBlank() }.joinToString(" · ")
                if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodySmall)
                if (occ.isCancelled) Abzeichen(tr("Abgesagt"), Zustand.FEHLER, Modifier.padding(top = Abstand.eng))
                else if (occ.nurVorstand) Abzeichen(tr("nur Vorstand"), Zustand.HINWEIS, Modifier.padding(top = Abstand.eng))
            }
        },
        trailingContent = {
            if (occ.rsvpEnabled) {
                RsvpStatus(occ.myResponse)
            }
        },
    )
}

@Composable
private fun EventDetailView(
    access: PortalAccess,
    occ: Occurrence,
    series: Boolean,
    vm: AppViewModel,
    onBack: () -> Unit,
    onChanged: () -> Unit,
) {
    val eventId = occ.eventId
    var event by remember(eventId) { mutableStateOf<EventDetail?>(null) }
    var error by remember(eventId) { mutableStateOf<Problem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var notice by remember(access.id, eventId) { mutableStateOf<String?>(null) }
    val bestaetigung = rememberBestaetigung()

    LaunchedEffect(access.id, eventId, attempt) {
        val api = vm.api() ?: return@LaunchedEffect
        error = null
        try {
            event = api.event(access.id, eventId)
        } catch (e: ApiException) {
            if (e.status == 401) vm.deviceRevoked(e) else error = e.problem()
        }
    }

    fun change(action: suspend () -> EventDetail) {
        if (busy) return
        busy = true
        error = null
        notice = null
        scope.launch {
            try {
                event = action()
                notice = when (event?.rsvp?.mine?.status) {
                    "yes" -> tr("Deine Zusage ist gespeichert.")
                    "no" -> tr("Deine Absage ist gespeichert.")
                    "maybe" -> tr("Deine Antwort „Vielleicht“ ist gespeichert.")
                    else -> tr("Deine Rückmeldung ist zurückgenommen.")
                }
                onChanged()
                vm.syncSoon()
            } catch (e: ApiException) {
                if (e.status == 401) vm.deviceRevoked(e) else error = e.problem()
            } finally {
                busy = false
            }
        }
    }

    val e = event
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand),
        verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
    ) {
        BackHead(e?.title, onBack = onBack)
        error?.let { ProblemNotice(it, onRetry = if (e == null) ({ attempt++ }) else null, inset = false) }
        if (e == null) {
            if (error == null) Loading()
            return@Column
        }
        ActionNotice(notice) { notice = null }
        // Datum, Ort und Absage des gewählten Einzeltermins, nicht des ersten der Serie (A05)
        // Voller Titel sichtbar; TalkBack liest ihn nur einmal, aus der Kopfleiste (AND-26)
        Text(e.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.clearAndSetSemantics {})
        Text(formatWhen(occ.startsAt, occ.endsAt, occ.allDay), style = MaterialTheme.typography.titleMedium)
        if (series) Text(tr("Termin einer Serie"), style = MaterialTheme.typography.bodySmall)
        if (occ.isCancelled || (!series && e.isCancelled)) {
            val note = occ.note.ifBlank { if (series) "" else e.cancelNote }
            Text(tr("Abgesagt") + if (note.isNotBlank()) ": $note" else "", color = MaterialTheme.colorScheme.error)
        } else if (occ.note.isNotBlank()) {
            Text(occ.note)
        }
        PlaceSection(occ.location.ifBlank { e.location }, occ.address.ifBlank { e.address }, e)
        if (!occ.isCancelled && !e.isCancelled) (e.video ?: occ.video)?.let { VideoSection(it) }
        if (e.owner.isNotBlank()) Text(e.owner, style = MaterialTheme.typography.bodySmall)
        if (e.nurVorstand) Abzeichen(tr("nur Vorstand"), Zustand.HINWEIS)
        if (e.description.isNotBlank()) Text(e.description)
        if (e.programme.isNotBlank()) {
            Text(tr("Ablauf"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
            Text(e.programme)
        }
        if (e.attachments.isNotEmpty()) AttachmentSection(access, e, vm)

        if (e.rsvp.enabled) {
            HorizontalDivider()
            if (series) Text(tr("Bei Serien gilt die Rückmeldung für alle Termine der Serie."), style = MaterialTheme.typography.bodySmall)
            RsvpSection(e, busy) { status, guests, note ->
                val api = vm.api() ?: return@RsvpSection
                change {
                    val neu = if (status == null) api.withdraw(access.id, e.id) else api.respond(access.id, e.id, status, guests, note)
                    bestaetigung()
                    neu
                }
            }
        }
        RegistrationSection(access, e, vm, onChanged)
        if (!occ.isCancelled && !e.isCancelled) RidesSection(access, e.id, rideDay(occ.startsAt), vm)
    }
}

@Composable
private fun RsvpSection(e: EventDetail, busy: Boolean, onRespond: (String?, Int, String) -> Unit) {
    val rsvp = e.rsvp
    val mine = rsvp.mine
    // Begleitpersonen und Bemerkung überstehen Drehen (AND-03)
    var guests by rememberSaveable(e.id, mine?.guests) { mutableIntStateOf(mine?.guests ?: 0) }
    var note by rememberSaveable(e.id, mine?.note) { mutableStateOf(mine?.note.orEmpty()) }
    Text(tr("Rückmeldung"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    rsvp.deadline?.let { Text(tr("Anmeldeschluss: {date}", "date" to formatDate(it))) }
    rsvp.free?.let { Text(tr("Noch {it} Plätze frei", "it" to it)) }
    Text(
        when (mine?.status) {
            "yes" -> {
                val count = mine.guests
                tr("Du hast zugesagt") + if (count > 0) tr(" (mit {count} Begleitung).", "count" to count) else "."
            }
            "no" -> tr("Du hast abgesagt.")
            "maybe" -> tr("Du hast mit „Vielleicht“ geantwortet.")
            else -> tr("Du hast dich noch nicht zurückgemeldet.")
        },
    )
    if (mine != null && mine.note.isNotBlank()) Text(mine.note, style = MaterialTheme.typography.bodySmall)
    if (mine != null && rsvp.canRespond) {
        Text(tr("Du kannst deine Rückmeldung bis zum Anmeldeschluss jederzeit ändern."), style = MaterialTheme.typography.bodySmall)
    }
    if (!rsvp.canRespond) {
        rsvp.reason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        return
    }
    if (rsvp.guestsAllowed) {
        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein), verticalAlignment = Alignment.CenterVertically) {
            AssistChip(
                onClick = { if (guests > 0) guests-- },
                label = { Text("−") },
                enabled = !busy && guests > 0,
                modifier = Modifier.semantics { contentDescription = tr("Begleitperson entfernen") },
            )
            // Neue Zahl wird angesagt (AND-26)
            Text(tr("Begleitpersonen: {guests}", "guests" to guests), Modifier.weight(1f, fill = false).announce())
            AssistChip(
                onClick = { if (guests < rsvp.maxGuests) guests++ },
                label = { Text("+") },
                // Am Höchstwert gesperrt, mit Hinweis darunter (AND-22)
                enabled = !busy && guests < rsvp.maxGuests,
                modifier = Modifier.semantics { contentDescription = tr("Begleitperson hinzufügen") },
            )
        }
        if (guests >= rsvp.maxGuests) {
            Text(tr("Höchstens {n} Begleitpersonen.", "n" to rsvp.maxGuests), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (rsvp.noteAllowed) {
        OutlinedTextField(
            value = note,
            onValueChange = { if (it.length <= 200) note = it },
            label = { Text(rsvp.noteQuestion.ifBlank { tr("Bemerkung (optional)") }) },
            enabled = !busy,
            singleLine = true,
            keyboardOptions = TITELZEILE,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    val sentNote = if (rsvp.noteAllowed) note else ""
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Abstand.mittel)) {
        Button(onClick = { onRespond("yes", guests, sentNote) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(trk("action", "Zusagen")) }
        OutlinedButton(onClick = { onRespond("no", 0, sentNote) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(trk("action", "Absagen")) }
    }
    if (rsvp.maybeAllowed) {
        OutlinedButton(onClick = { onRespond("maybe", 0, sentNote) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Vielleicht")) }
    }
    if (mine != null) {
        TextButton(onClick = { onRespond(null, 0, "") }, enabled = !busy) { Text(tr("Rückmeldung zurücknehmen")) }
    }
}

/** Eigene Rückmeldung als Symbol mit Klartext statt „✓“/„✗“ (UX-Audit 08.11. A-07). */
@Composable
internal fun RsvpStatus(response: String?) {
    // Abzeichen in den Zustandsfarben der Weboberfläche (Design „Frisch“)
    when (response) {
        "yes" -> Abzeichen(tr("Zugesagt"), Zustand.GUT, icon = Icons.Filled.Check)
        "no" -> Abzeichen(tr("Nicht dabei"), Zustand.NEUTRAL, icon = Icons.Filled.Close)
        "maybe" -> Abzeichen(tr("Vielleicht"), Zustand.HINWEIS)
        else -> Abzeichen(tr("Noch offen"), Zustand.WARNUNG)
    }
}

/** Ort mit Anfahrt: „Navigation starten“ öffnet die Navigations-App, dazu Links zu OSM und Google. */
@Composable
private fun PlaceSection(location: String, address: String, e: EventDetail) {
    val context = LocalContext.current
    fun start(intent: Intent) = runCatching { context.startActivity(intent) }
    val lines = listOf(location, address).filter { it.isNotBlank() }
    if (lines.isEmpty() && e.directions.isBlank()) return
    if (lines.isNotEmpty()) Text(lines.joinToString("\n"))
    if (e.directions.isNotBlank()) Text(tr("Anfahrt: {text}", "text" to e.directions), style = MaterialTheme.typography.bodySmall)
    val lat = e.latitude
    val lon = e.longitude
    val geo = when {
        lat != null && lon != null -> "geo:%.5f,%.5f?q=%.5f,%.5f".format(java.util.Locale.ROOT, lat, lon, lat, lon)
        address.isNotBlank() -> "geo:0,0?q=" + Uri.encode(lines.joinToString(", "))
        else -> null
    }
    if (geo != null) {
        OutlinedButton(onClick = { start(Intent(Intent.ACTION_VIEW, Uri.parse(geo))) }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("Navigation starten"))
        }
        // Nur https-Links zu den erwarteten Kartendiensten öffnen (SEC-06)
        safeExternalUrl(e.mapLinks.osm, OSM_HOSTS)?.let { url -> TextButton(onClick = { start(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) { Text(tr("Route in OpenStreetMap")) } }
        safeExternalUrl(e.mapLinks.google, GOOGLE_MAPS_HOSTS)?.let { url -> TextButton(onClick = { start(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) { Text(tr("Route in Google Maps")) } }
    }
}

/** Videoraum (Nextcloud Talk): Link öffnet Browser oder Talk-App, Passwort zum Kopieren. */
@Composable
private fun VideoSection(video: VideoRoom) {
    if (!video.openable) return
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Text(tr("Videoraum"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
    OutlinedButton(
        onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(video.url))) } },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(tr("Videoraum öffnen")) }
    if (video.password.isNotBlank()) {
        SelectionContainer { Text(tr("Passwort: {password}", "password" to video.password)) }
        TextButton(onClick = {
            copySensitive(context, tr("Passwort"), video.password)
            copied = true
        }) { Text(if (copied) tr("Passwort kopiert") else tr("Passwort kopieren")) }
    }
}

/** Anhänge des Termins direkt in der App öffnen (PDF-Betrachter o. Ä.). */
@Composable
private fun AttachmentSection(access: PortalAccess, e: EventDetail, vm: AppViewModel) {
    val viewer = rememberViewer(vm)
    Text(tr("Anhänge"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    e.attachments.forEach { file ->
        TextButton(
            onClick = { viewer.open(file.fileName.ifBlank { file.name }, file.contentType.ifBlank { "application/octet-stream" }) { it.eventAttachment(access.id, e.id, file.id) } },
            enabled = !viewer.busy,
        ) { Text(file.name) }
    }
    viewer.message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
}

package de.hubiplan.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.AttendanceList
import de.hubiplan.app.data.AttendanceRow
import de.hubiplan.app.data.LeadLive
import de.hubiplan.app.data.LeadPoll
import de.hubiplan.app.data.MeetingItem
import de.hubiplan.app.data.attendance
import de.hubiplan.app.data.checkinLink
import de.hubiplan.app.data.createPoll
import de.hubiplan.app.data.deletePoll
import de.hubiplan.app.data.meeting
import de.hubiplan.app.data.meetingLive
import de.hubiplan.app.data.meetings
import de.hubiplan.app.data.pollAction
import de.hubiplan.app.data.removeAttendance
import de.hubiplan.app.data.setAttendance
import de.hubiplan.app.data.setCheckin
import de.hubiplan.app.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import de.hubiplan.app.logik.formatDayTime

fun meetingStatusLabel(status: String): String = when (status) {
    "draft" -> tr("in Vorbereitung")
    "invited" -> tr("eingeladen")
    "held" -> tr("gehalten")
    "minutes" -> tr("Protokoll in Arbeit")
    "done" -> tr("abgeschlossen")
    "cancelled" -> tr("abgesagt")
    else -> status
}

fun pollStatusLabel(status: String): String = when (status) {
    "draft" -> tr("vorbereitet")
    "open" -> tr("läuft")
    "closed" -> tr("beendet")
    else -> status
}

@Composable
fun MeetingsSection(client: AdminClient, errors: AdminErrors, reload: Int, onOpen: (Int) -> Unit) {
    var attempt by remember(client.unitId) { mutableIntStateOf(0) }
    var data by remember(client.unitId, reload, attempt) { mutableStateOf<List<MeetingItem>?>(null) }
    var error by remember(client.unitId, reload, attempt) { mutableStateOf<String?>(null) }
    LaunchedEffect(client, reload, attempt) {
        try {
            data = client.meetings()
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    // Laufende und kommende zuerst; abgeschlossene lassen sich nicht mehr leiten
    val shown = data?.filter { it.isLive }.orEmpty().sortedBy { it.startsAt }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                if (data == null && error != null) OutlinedButton(onClick = { attempt++ }) { Text(tr("Erneut laden")) }
                if (data == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (data != null && shown.isEmpty()) Text(tr("Keine Versammlung, die sich jetzt leiten lässt."), style = MaterialTheme.typography.bodySmall)
            }
        }
        items(shown, key = { "versammlung-${it.id}" }) { m ->
            ListItem(
                headlineContent = { Text(m.title) },
                supportingContent = {
                    Text(listOfNotNull(formatDayTime(m.startsAt), m.location.ifBlank { null }, meetingStatusLabel(m.status)).joinToString(" · "))
                },
                modifier = Modifier.openRow { onOpen(m.id) },
            )
            HorizontalDivider()
        }
        item {
            Text(
                tr("Vorbereiten, Einladen und das Protokoll gehen im Browser."),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(Abstand.rand),
            )
        }
    }
}

/** Wie oft Anwesenheit und Abstimmungen neu geladen werden, solange etwas läuft. */
const val LEAD_REFRESH_MS = 5_000L

/** Wartezeit bis zum nächsten Laden: schnell bei offener Anmeldung oder laufender Abstimmung, sonst ruhiger. */
internal fun leadWait(live: LeadLive?): Long = when {
    // Offene Anmeldung: der Code wechselt alle 30 Sekunden; laufende Abstimmung: Stimmen zählen mit
    live?.checkinOpen == true -> minOf(LEAD_REFRESH_MS, (live.refreshIn.coerceAtLeast(1) * 1000L))
    live?.polls?.any { it.status == "open" } == true -> LEAD_REFRESH_MS
    else -> LEAD_REFRESH_MS * 3
}

/**
 * Stand und Abläufe von „Versammlung leiten“: laden, Aktionen mit Meldung, Ausweis eintragen.
 * Die Ansicht zeigt nur an, was hier steht.
 */
internal class VersammlungLeitung(
    private val client: AdminClient,
    private val meetingId: Int,
    private val canAttendance: Boolean,
    private val errors: AdminErrors,
) {
    var meeting by mutableStateOf<MeetingItem?>(null)
    var attendance by mutableStateOf<AttendanceList?>(null)
    var live by mutableStateOf<LeadLive?>(null)
    var error by mutableStateOf<String?>(null)
    var info by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    /** Versammlung, Stand der Anmeldung und Anwesenheit lesen; ein Fehler steht danach in [error]. */
    suspend fun laden() {
        try {
            if (meeting == null) meeting = client.meeting(meetingId)
            live = client.meetingLive(meetingId)
            if (canAttendance) attendance = client.attendance(meetingId)
            error = null
        } catch (e: ApiException) {
            error = if (e.network != null && live != null) tr("Ohne Netz: Der Stand ist vielleicht nicht aktuell.") else errors.message(e)
        }
    }

    fun wartezeit(): Long = leadWait(live)

    /** Eine Aktion ausführen; danach steht [done] als Hinweis da oder der Fehler. */
    suspend fun tun(done: String? = null, action: suspend () -> Unit) {
        busy = true
        try {
            action()
            error = null
            info = done
        } catch (e: ApiException) {
            error = errors.message(e)
        }
        busy = false
    }

    /** Gescannter Mitgliedsausweis: die Person als anwesend eintragen. */
    suspend fun ausweis(code: String) {
        busy = true
        try {
            val card = client.checkCard(code)
            val membership = card.membership
            if (membership == null || card.status == "unknown") {
                info = null
                error = if (card.status == "unknown") card.statusLabel else tr("Der Ausweis gehört nicht zu diesem Verein.")
            } else {
                attendance = client.setAttendance(meetingId, membership, null, "present")
                val name = listOfNotNull(card.firstName, card.lastName).joinToString(" ")
                error = null
                info = tr("{name} ist als anwesend eingetragen.", "name" to name)
            }
        } catch (e: ApiException) {
            info = null
            error = errors.message(e)
        }
        busy = false
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeetingLeadScreen(
    client: AdminClient,
    meetingId: Int,
    server: String,
    canScanCards: Boolean,
    canAttendance: Boolean,
    errors: AdminErrors,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val leitung = remember(client, meetingId) { VersammlungLeitung(client, meetingId, canAttendance, errors) }
    var query by rememberSaveable(meetingId) { mutableStateOf("") }
    var guest by rememberSaveable(meetingId) { mutableStateOf("") }
    var bigQr by remember { mutableStateOf(false) }
    var newPoll by remember { mutableStateOf(false) }

    LaunchedEffect(leitung) {
        while (true) {
            leitung.laden()
            delay(leitung.wartezeit())
        }
    }
    // Bildschirm bleibt an, solange der QR-Code zum Anmelden zu sehen ist
    val view = LocalView.current
    DisposableEffect(leitung.live?.checkinOpen) {
        view.keepScreenOn = leitung.live?.checkinOpen == true
        onDispose { view.keepScreenOn = false }
    }

    fun act(done: String? = null, action: suspend () -> Unit) {
        scope.launch { leitung.tun(done, action) }
    }

    var scanProblem by remember { mutableStateOf<String?>(null) }
    ScanProblemDialog(scanProblem) { scanProblem = null }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val code = result.contents
        if (code == null) {
            scanProblem = scanWithoutResult(context, tr("Ohne Kamera suchst du die Person in der Liste und trägst sie dort ein."))
            return@rememberLauncherForActivityResult
        }
        scope.launch { leitung.ausweis(code) }
    }

    val m = leitung.meeting
    val l = leitung.live
    if (bigQr && l != null) {
        val link = checkinLink(server, l)
        if (link != null) {
            BigQr(link, onClose = { bigQr = false })
            return
        }
    }
    if (newPoll && m != null) {
        PollForm(m, leitung.busy, onCancel = { newPoll = false }) { item, question, secret, office, candidates ->
            act(tr("Abstimmung angelegt")) {
                leitung.live = client.createPoll(meetingId, item, question, secret, office, candidates)
                newPoll = false
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BackHead(m?.title ?: tr("Versammlung leiten"), onBack = onBack)
            Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                if (leitung.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                leitung.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                leitung.info?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.announce()) }
                if (m == null || l == null) {
                    if (leitung.error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    return@Column
                }
                Text(listOfNotNull(formatDayTime(m.startsAt), m.location.ifBlank { null }, meetingStatusLabel(m.status)).joinToString(" · "))

                // Anmeldung per App
                Text(tr("Anmeldung per App"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                SwitchRow(tr("Anmeldung offen"), l.checkinOpen, enabled = !leitung.busy && l.live) { open ->
                    act { leitung.live = client.setCheckin(meetingId, open) }
                }
                if (l.remoteAllowed) {
                    SwitchRow(tr("Teilnahme aus der Ferne erlauben"), l.remote, enabled = !leitung.busy && l.live) { remote ->
                        act { leitung.live = client.setCheckin(meetingId, l.checkinOpen, remote) }
                    }
                }
                val link = checkinLink(server, l)
                if (link != null) {
                    QrImage(link, 240)
                    Text(tr("Mitglieder scannen den Code mit der HUBIplan-App. Er wechselt alle 30 Sekunden."), style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = { bigQr = true }) { Text(tr("Groß zeigen")) }
                }
                Text(
                    tr("{app} per App angemeldet, {online} online · {entitled} Stimmen", "app" to l.presentApp, "online" to l.presentOnline, "entitled" to l.entitled),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        // Abstimmungen
        if (m != null && l != null && l.onlineVoting) {
            item {
                Column(Modifier.padding(horizontal = Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    HorizontalDivider()
                    Text(tr("Abstimmungen"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                    if (l.polls.isEmpty()) Text(tr("Noch keine Abstimmung angelegt."), style = MaterialTheme.typography.bodySmall)
                }
            }
            items(l.polls, key = { "abstimmung-${it.id}" }) { p ->
                PollCard(p, leitung.busy, onAction = { action ->
                    val done = when (action) {
                        "open" -> tr("Abstimmung gestartet")
                        "close" -> tr("Abstimmung beendet")
                        else -> tr("Ergebnis als Beschluss übernommen")
                    }
                    act(done) { leitung.live = client.pollAction(meetingId, p.id, action) }
                }, onDelete = { act(tr("Abstimmung gelöscht")) { leitung.live = client.deletePoll(meetingId, p.id) } })
            }
            item {
                OutlinedButton(
                    onClick = { newPoll = true },
                    enabled = !leitung.busy && l.live && m.agenda.any { it.votable },
                    modifier = Modifier.padding(horizontal = Abstand.rand),
                ) { Text(tr("Neue Abstimmung")) }
            }
        }

        // Anwesenheit
        val a = leitung.attendance
        if (canAttendance && a != null) {
            item {
                Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    HorizontalDivider()
                    Text(tr("Anwesenheit"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                    Text(
                        tr("{present} von {voters} Stimmberechtigten anwesend, {represented} vertreten, {guests} Gäste",
                            "present" to a.present, "voters" to a.voters, "represented" to a.represented, "guests" to a.guests),
                    )
                    if (a.editable) {
                        if (canScanCards) {
                            Button(onClick = {
                                AdminAway.allow()
                                scanner.launch(
                                    ScanOptions()
                                        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                        .setPrompt(tr("Mitgliedsausweis scannen"))
                                        .setBeepEnabled(true)
                                        .setOrientationLocked(false),
                                )
                            }, enabled = !leitung.busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Ausweis scannen")) }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Abstand.klein), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                            OutlinedTextField(
                                value = guest,
                                onValueChange = { guest = it.take(200) },
                                label = { Text(tr("Gast eintragen")) },
                                singleLine = true,
                                keyboardOptions = TITELZEILE,
                                modifier = Modifier.widthIn(min = 200.dp),
                            )
                            OutlinedButton(onClick = {
                                val name = guest.trim()
                                act(tr("{name} ist eingetragen.", "name" to name)) {
                                    leitung.attendance = client.setAttendance(meetingId, null, name, "present")
                                    guest = ""
                                }
                            }, enabled = !leitung.busy && guest.isNotBlank(), modifier = Modifier.align(Alignment.CenterVertically)) { Text(tr("Eintragen")) }
                        }
                    } else {
                        Text(tr("Die Anwesenheit lässt sich jetzt nicht mehr ändern."), style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text(tr("Name suchen")) },
                        singleLine = true,
                        keyboardOptions = SUCHE,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val q = query.trim().lowercase()
            val rows = a.rows.filter { q.isBlank() || it.name.lowercase().contains(q) }
            items(rows, key = { r -> "anwesend-${r.membership ?: 0}-${r.id ?: 0}-${r.name}" }) { r ->
                AttendanceLine(r, enabled = a.editable && !leitung.busy) { present ->
                    act {
                        leitung.attendance = when {
                            present -> client.setAttendance(meetingId, r.membership, r.name.takeIf { r.membership == null }, "present")
                            r.id != null -> client.removeAttendance(meetingId, r.id)
                            else -> a
                        }
                    }
                }
                HorizontalDivider()
            }
            item {
                Text(
                    tr("Vollmachten und Vertreter von Organisationen trägst du im Browser ein."),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(Abstand.rand),
                )
            }
        }
    }
}

/** Zeile der Anwesenheitsliste: Haken setzt „anwesend“, Entfernen löscht den Eintrag. */
fun attendanceLabel(r: AttendanceRow): String = listOfNotNull(
    if (r.voter) null else tr("Gast"),
    when (r.status) {
        "present" -> when (r.mode) {
            "app" -> tr("per App angemeldet")
            "online" -> tr("online dabei")
            else -> tr("anwesend")
        }
        "delegate" -> tr("durch Vertreter")
        "represented" -> tr("vertreten")
        "excused" -> tr("entschuldigt")
        "left" -> tr("gegangen")
        else -> null
    },
).joinToString(" · ")

@Composable
private fun AttendanceLine(r: AttendanceRow, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(r.name) },
        supportingContent = { attendanceLabel(r).ifBlank { null }?.let { Text(it) } },
        leadingContent = { Checkbox(checked = r.present, onCheckedChange = null) },
        modifier = Modifier.toggleable(r.present, enabled = enabled && r.status != "represented", role = Role.Checkbox) { onToggle(it) },
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch) { onChange(it) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun QrImage(content: String, size: Int) {
    val bitmap = remember(content, size) { runCatching { qrBitmap(content, size * 3) }.getOrNull() } ?: return
    Image(
        bitmap.asImageBitmap(),
        contentDescription = tr("QR-Code zum Anmelden"),
        modifier = Modifier.size(size.dp).background(Color.White),
    )
}

@Composable
private fun BigQr(content: String, onClose: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onClose)
    // Solange der Code im Vordergrund steht, sperrt die Verwaltung nicht nach fünf Minuten
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> SaalQr.offen = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> SaalQr.offen = false
                else -> Unit
            }
        }
        SaalQr.offen = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            SaalQr.offen = false
        }
    }
    Column(
        Modifier.fillMaxSize().background(Color.White).padding(Abstand.rand),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Abstand.klein, Alignment.CenterVertically),
    ) {
        QrImage(content, 340)
        Text(tr("Mit der HUBIplan-App scannen, um dich anzumelden."), color = Color.Black)
        Button(onClick = onClose) { Text(tr("Schließen")) }
    }
}

@Composable
private fun PollCard(p: LeadPoll, busy: Boolean, onAction: (String) -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = Abstand.rand, vertical = Abstand.eng)) {
        Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.eng)) {
            Text(
                listOfNotNull(p.agendaNumber.ifBlank { null }, p.agendaTitle).joinToString(" "),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.asHeading(),
            )
            val headline = listOfNotNull(p.question.ifBlank { null }, p.office.ifBlank { null }?.let { tr("Wahl: {office}", "office" to it) }, p.candidate.ifBlank { null })
            if (headline.isNotEmpty()) Text(headline.joinToString(" · "))
            Text(
                listOfNotNull(
                    pollStatusLabel(p.status),
                    tr("geheim").takeIf { p.secret },
                    tr("{cast} von {entitled} abgestimmt", "cast" to p.cast, "entitled" to p.entitled).takeIf { p.status != "draft" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
            p.result?.let { result ->
                for (r in result) Text("${r.label}: ${r.votes}")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                when (p.status) {
                    "draft" -> {
                        Button(onClick = { onAction("open") }, enabled = !busy) { Text(tr("Starten")) }
                        OutlinedButton(onClick = onDelete, enabled = !busy) { Text(tr("Löschen")) }
                    }
                    "open" -> Button(onClick = { onAction("close") }, enabled = !busy) { Text(tr("Beenden")) }
                    "closed" -> if (p.resolution == null) {
                        OutlinedButton(onClick = { onAction("apply") }, enabled = !busy) { Text(tr("Als Beschluss übernehmen")) }
                    } else {
                        Text(tr("als Beschluss übernommen"), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun PollForm(
    m: MeetingItem,
    busy: Boolean,
    onCancel: () -> Unit,
    onCreate: (item: Int, question: String, secret: Boolean, office: String, candidates: List<String>) -> Unit,
) {
    val items = m.agenda.filter { it.votable }
    var item by rememberSaveable { mutableStateOf(items.firstOrNull()?.id) }
    var question by rememberSaveable { mutableStateOf("") }
    var secret by rememberSaveable { mutableStateOf(false) }
    var office by rememberSaveable { mutableStateOf("") }
    var candidates by rememberSaveable { mutableStateOf("") }
    androidx.activity.compose.BackHandler(onBack = onCancel)
    val chosen = items.firstOrNull { it.id == item }
    val election = chosen?.type == "election"
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BackHead(tr("Neue Abstimmung"), onBack = onCancel)
            Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(tr("Tagesordnungspunkt"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                for (a in items) {
                    Row(
                        Modifier.fillMaxWidth().selectable(a.id == item, role = Role.RadioButton) { item = a.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = a.id == item, onClick = null)
                        Text(listOfNotNull(a.number.ifBlank { null }, a.title).joinToString(" "))
                    }
                }
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it.take(2000) },
                    label = { Text(if (election) tr("Frage (freiwillig)") else tr("Frage, über die abgestimmt wird")) },
                    keyboardOptions = FREITEXT,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (election) {
                    OutlinedTextField(
                        value = office,
                        onValueChange = { office = it.take(200) },
                        label = { Text(tr("Amt")) },
                        singleLine = true,
                        keyboardOptions = TITELZEILE,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = candidates,
                        onValueChange = { candidates = it },
                        label = { Text(tr("Kandidaten (je Zeile ein Name)")) },
                        minLines = 3,
                        keyboardOptions = FREITEXT,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    Modifier.toggleable(secret, role = Role.Checkbox) { secret = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = secret, onCheckedChange = null)
                    Text(tr("Geheime Abstimmung"))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    Button(
                        onClick = {
                            val id = item ?: return@Button
                            onCreate(id, question, secret, if (election) office else "", if (election) candidates.lines() else emptyList())
                        },
                        enabled = !busy && item != null,
                    ) { Text(tr("Anlegen")) }
                    TextButton(onClick = onCancel) { Text(tr("Abbrechen")) }
                }
            }
        }
    }
}

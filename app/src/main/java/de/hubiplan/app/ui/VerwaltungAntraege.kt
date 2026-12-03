package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.ApplicationDetail
import de.hubiplan.app.data.ApplicationList
import de.hubiplan.app.data.ApplicationRow
import de.hubiplan.app.data.acceptApplication
import de.hubiplan.app.data.application
import de.hubiplan.app.data.applications
import de.hubiplan.app.data.approveApplication
import de.hubiplan.app.data.askApplication
import de.hubiplan.app.data.rejectApplication
import de.hubiplan.app.tr
import kotlinx.coroutines.launch
import de.hubiplan.app.logik.formatDate
import de.hubiplan.app.logik.formatPlainDate

/** Zeile der Antragsliste: Stand, Mitgliedsart, was noch fehlt. */
fun applicationLine(row: ApplicationRow): String = listOfNotNull(
    row.statusLabel.ifBlank { null },
    row.memberType.ifBlank { null },
    row.unit.ifBlank { null },
    tr("minderjährig").takeIf { row.minor },
    when {
        row.disputed -> tr("Ablehnung liegt vor")
        row.status == "open" && row.approvalsMet == false && row.missing.isNotEmpty() ->
            tr("es fehlt: {missing}", "missing" to row.missing.joinToString(", "))
        row.status == "open" && row.approvalsMet == true -> tr("bereit zur Aufnahme")
        else -> null
    },
).joinToString(" · ")

@Composable
fun ApplicationsSection(client: AdminClient, errors: AdminErrors, reload: Int, onOpen: (Int) -> Unit) {
    var attempt by remember(client.unitId) { mutableIntStateOf(0) }
    var data by remember(client.unitId, reload, attempt) { mutableStateOf<ApplicationList?>(null) }
    var error by remember(client.unitId, reload, attempt) { mutableStateOf<String?>(null) }
    LaunchedEffect(client, reload, attempt) {
        try {
            data = client.applications()
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                if (data == null && error != null) OutlinedButton(onClick = { attempt++ }) { Text(tr("Erneut laden")) }
                if (data == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                data?.let { d ->
                    if (d.ruleText.isNotBlank()) Text(d.ruleText, style = MaterialTheme.typography.bodySmall)
                    if (d.results.isEmpty()) Text(tr("Keine offenen Beitrittsanträge."), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        items(data?.results.orEmpty(), key = { "antrag-${it.id}" }) { row ->
            ListItem(
                headlineContent = { Text(row.name.ifBlank { row.number }) },
                supportingContent = { Text(applicationLine(row)) },
                overlineContent = { Text(listOfNotNull(row.number.ifBlank { null }, formatDate(row.createdAt).ifBlank { null }).joinToString(" · ")) },
                modifier = Modifier.openRow { onOpen(row.id) },
            )
            HorizontalDivider()
        }
        item {
            Text(
                tr("Angaben korrigieren und mehrere Anträge auf einmal aufnehmen geht im Browser."),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(Abstand.rand),
            )
        }
    }
}

private enum class ApplicationDialog { ACCEPT, REJECT, ASK }

@Composable
fun ApplicationScreen(client: AdminClient, id: Int, errors: AdminErrors, onBack: () -> Unit, onChanged: OnChanged) {
    val scope = rememberCoroutineScope()
    var data by remember(id) { mutableStateOf<ApplicationDetail?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var note by rememberSaveable(id) { mutableStateOf("") }
    var dialog by remember { mutableStateOf<ApplicationDialog?>(null) }
    LaunchedEffect(client, id) {
        try {
            data = client.application(id)
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    fun run(done: String, action: suspend () -> ApplicationDetail) {
        scope.launch {
            busy = true
            try {
                data = action()
                error = null
                dialog = null
                onChanged(done, null)
            } catch (e: ApiException) {
                error = errors.message(e)
            }
            busy = false
        }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BackHead(data?.name ?: tr("Beitrittsantrag"), onBack = onBack)
            Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                val d = data
                if (d == null) {
                    if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    return@Column
                }
                Text(listOfNotNull(d.number.ifBlank { null }, d.statusLabel).joinToString(" · "), style = MaterialTheme.typography.titleSmall)
                for (line in d.summary) Text(line, style = MaterialTheme.typography.bodyMedium)
                // Treffer: schon Mitglied, früher Mitglied oder anderswo aktiv
                if (d.matches.persons.isNotEmpty()) {
                    Text(tr("Mögliche Treffer"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                    for (m in d.matches.persons) {
                        Text(
                            listOfNotNull(
                                m.name,
                                m.birthDate?.let { formatPlainDate(it) },
                                when {
                                    m.here && m.former -> tr("früher Mitglied")
                                    m.here -> tr("schon Mitglied")
                                    else -> null
                                },
                                m.activeElsewhere.ifBlank { null }?.let { tr("aktiv in {org}", "org" to it) },
                            ).joinToString(" · "),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (d.ruleText.isNotBlank()) Text(d.ruleText, style = MaterialTheme.typography.bodySmall)
                if (d.approvals.isNotEmpty()) {
                    Text(tr("Zustimmungen"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                    for (a in d.approvals) {
                        Text(
                            listOfNotNull(
                                a.userName,
                                a.roles.ifBlank { null },
                                if (a.decision == "approve") tr("stimmt zu") else tr("lehnt ab"),
                                a.note.ifBlank { null },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (d.isOpen && d.missing.isNotEmpty()) {
                    Text(tr("Es fehlen noch Zustimmungen: {missing}", "missing" to d.missing.joinToString(", ")), style = MaterialTheme.typography.bodySmall)
                }
                if (d.disputed) Text(tr("Es gibt eine Ablehnung. Bitte klärt das, bevor ihr aufnehmt."), color = MaterialTheme.colorScheme.error)
                if (!d.isOpen && d.decisionNote.isNotBlank()) Text(tr("Vermerk: {note}", "note" to d.decisionNote), style = MaterialTheme.typography.bodySmall)
                if (d.canApprove) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        label = { Text(tr("Vermerk (freiwillig)")) },
                        keyboardOptions = FREITEXT,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        Button(onClick = { run(tr("Zustimmung eingetragen")) { client.approveApplication(id, true, note) } }, enabled = !busy) {
                            Text(tr("Zustimmen"))
                        }
                        OutlinedButton(onClick = { run(tr("Ablehnung eingetragen")) { client.approveApplication(id, false, note) } }, enabled = !busy) {
                            Text(tr("Nicht zustimmen"))
                        }
                    }
                } else if (d.ownDecision != null && d.isOpen) {
                    Text(
                        if (d.ownDecision == "approve") tr("Du hast zugestimmt.") else tr("Du hast nicht zugestimmt."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (d.mayDecide && d.isOpen) {
                    HorizontalDivider()
                    if (d.status == "open") {
                        Button(onClick = { dialog = ApplicationDialog.ACCEPT }, enabled = !busy && d.canAccept, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("Aufnehmen"))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        OutlinedButton(onClick = { dialog = ApplicationDialog.ASK }, enabled = !busy) { Text(tr("Rückfrage")) }
                        OutlinedButton(onClick = { dialog = ApplicationDialog.REJECT }, enabled = !busy) { Text(tr("Ablehnen")) }
                    }
                }
            }
        }
    }
    val d = data ?: return
    when (dialog) {
        ApplicationDialog.ACCEPT -> AcceptDialog(d, busy, onDismiss = { dialog = null }) { date, text, welcome ->
            run(tr("{name} ist aufgenommen", "name" to d.name)) { client.acceptApplication(id, date, text, welcome) }
        }
        ApplicationDialog.REJECT -> RejectDialog(busy, onDismiss = { dialog = null }) { text, mail ->
            run(tr("Antrag abgelehnt")) { client.rejectApplication(id, text, mail) }
        }
        ApplicationDialog.ASK -> AskDialog(busy, onDismiss = { dialog = null }) { text ->
            run(tr("Rückfrage verschickt")) { client.askApplication(id, text) }
        }
        null -> Unit
    }
}

@Composable
private fun AcceptDialog(d: ApplicationDetail, busy: Boolean, onDismiss: () -> Unit, onAccept: (String?, String, Boolean) -> Unit) {
    var date by rememberSaveable { mutableStateOf(d.entryDate.orEmpty()) }
    var note by rememberSaveable { mutableStateOf("") }
    var welcome by rememberSaveable { mutableStateOf(true) }
    val valid = date.isBlank() || runCatching { java.time.LocalDate.parse(date) }.isSuccess
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("{name} aufnehmen", "name" to d.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                if (d.memberType.isNotBlank()) Text(tr("Mitgliedsart: {type}", "type" to d.memberType))
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it.take(10) },
                    label = { Text(tr("Eintritt (JJJJ-MM-TT)")) },
                    isError = !valid,
                    singleLine = true,
                    keyboardOptions = WEITER,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    label = { Text(tr("Vermerk (z. B. Beschluss)")) },
                    keyboardOptions = FREITEXT,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.toggleable(welcome, role = Role.Checkbox) { welcome = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = welcome, onCheckedChange = null)
                    Text(tr("Begrüßung per E-Mail schicken"))
                }
            }
        },
        confirmButton = { Button(onClick = { onAccept(date.ifBlank { null }, note, welcome) }, enabled = valid && !busy) { Text(tr("Aufnehmen")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

@Composable
private fun RejectDialog(busy: Boolean, onDismiss: () -> Unit, onReject: (String, Boolean) -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    var mail by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Antrag ablehnen")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(500) },
                    label = { Text(tr("Vermerk (nur intern)")) },
                    keyboardOptions = FREITEXT,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.toggleable(mail, role = Role.Checkbox) { mail = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = mail, onCheckedChange = null)
                    Text(tr("Absage per E-Mail schicken"))
                }
            }
        },
        confirmButton = { Button(onClick = { onReject(note, mail) }, enabled = !busy) { Text(tr("Ablehnen")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

@Composable
private fun AskDialog(busy: Boolean, onDismiss: () -> Unit, onAsk: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Rückfrage stellen")) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(2000) },
                label = { Text(tr("Frage an die antragstellende Person")) },
                keyboardOptions = FREITEXT,
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
            )
        },
        confirmButton = { Button(onClick = { onAsk(text) }, enabled = !busy && text.isNotBlank()) { Text(tr("Verschicken")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}


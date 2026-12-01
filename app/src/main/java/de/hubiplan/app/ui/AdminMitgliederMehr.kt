package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import de.hubiplan.app.data.AdminChangeRequest
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.BirthdayRow
import de.hubiplan.app.data.CardCheck
import de.hubiplan.app.data.JubileeRow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import de.hubiplan.app.tr
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import de.hubiplan.app.logik.formatDate
import de.hubiplan.app.logik.formatPlainDate
import de.hubiplan.app.logik.FIELD_LABELS
import de.hubiplan.app.logik.displayValue
import de.hubiplan.app.logik.upcomingRange

@Composable
fun ChangeRequestsScreen(client: AdminClient, errors: AdminErrors, onBack: () -> Unit, onOpen: (Int) -> Unit, onChanged: OnChanged) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<AdminChangeRequest>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var conflict by remember { mutableStateOf<Pair<AdminChangeRequest, String>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        try {
            items = client.changeRequests()
            error = null
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }

    fun decide(cr: AdminChangeRequest, accept: Boolean, overwrite: Boolean = false) {
        scope.launch {
            try {
                val r = client.decide(cr.id, accept, "", overwrite)
                onChanged(if (accept) tr("Änderung von {memberName} übernommen", "memberName" to cr.memberName) else tr("Änderung von {memberName} abgelehnt", "memberName" to cr.memberName), r.changeSet)
                reload++
            } catch (e: ApiException) {
                if (e.status == 409) conflict = cr to (e.message ?: "") else error = errors.message(e)
            }
        }
    }

    BackHead(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        item { Text(tr("Datenänderungen"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading()) }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        val list = items
        if (list == null) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        } else if (list.isEmpty()) {
            item { Text(tr("Keine offenen Meldungen.")) }
        }
        items(list ?: emptyList(), key = { it.id }) { cr ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    Text(cr.memberName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                    cr.createdAt?.let { Text(formatDate(it), style = MaterialTheme.typography.bodySmall) }
                    cr.data.forEach { (key, value) ->
                        val new = (value as? JsonPrimitive)?.contentOrNull
                        val old = (cr.previous?.get(key) as? JsonPrimitive)?.contentOrNull
                        Text("${FIELD_LABELS[key] ?: key}: ${displayValue(key, old)} → ${displayValue(key, new)}")
                    }
                    if (cr.message.isNotBlank()) Text("„${cr.message}“", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        Button(onClick = { decide(cr, true) }) { Text(tr("Übernehmen")) }
                        OutlinedButton(onClick = { decide(cr, false) }) { Text(tr("Ablehnen")) }
                    }
                    // Eigener Knopf statt des kleinen antippbaren Namens (UX-Audit 05.11. A-05)
                    TextButton(onClick = { onOpen(cr.memberId) }) { Text(tr("Mitglied öffnen")) }
                }
            }
        }
    }
    conflict?.let { (cr, text) ->
        AlertDialog(
            onDismissRequest = { conflict = null },
            title = { Text(tr("Inzwischen geändert")) },
            text = { Text(text) },
            confirmButton = {
                Button(onClick = {
                    conflict = null
                    decide(cr, true, overwrite = true)
                }) { Text(tr("Trotzdem übernehmen")) }
            },
            dismissButton = { TextButton(onClick = { conflict = null }) { Text(tr("Abbrechen")) } },
        )
    }
}

// --- Geburtstage und Jubiläen ---

@Composable
fun OccasionsSection(client: AdminClient, errors: AdminErrors, reload: Int = 0, onOpen: (Int) -> Unit) {
    var birthdays by remember { mutableStateOf<List<BirthdayRow>?>(null) }
    var jubilees by remember { mutableStateOf<List<JubileeRow>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(client.unitId, reload) {
        val (from, to) = upcomingRange(today(), 30)
        val (_, jubileeTo) = upcomingRange(today(), 90)
        try {
            birthdays = client.birthdays(from, to)
            jubilees = client.jubilees(from, jubileeTo)
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(Abstand.rand)) } }
        item { Header(tr("Geburtstage (30 Tage)")) }
        val b = birthdays
        if (b == null && error == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(Abstand.rand)) }
        if (b != null && b.isEmpty()) item { Text(tr("Keine."), modifier = Modifier.padding(horizontal = Abstand.rand)) }
        items(b ?: emptyList()) { row ->
            ListItem(
                headlineContent = { Text("${row.firstName} ${row.lastName}") },
                supportingContent = { Text(tr("{x1} · wird {age}", "x1" to formatPlainDate(row.date), "age" to row.age)) },
                modifier = Modifier.openRow(tr("Mitglied öffnen")) { onOpen(row.memberId) },
            )
        }
        item { Header(tr("Jubiläen (90 Tage)")) }
        val j = jubilees
        if (j != null && j.isEmpty()) item { Text(tr("Keine."), modifier = Modifier.padding(horizontal = Abstand.rand)) }
        items(j ?: emptyList()) { row ->
            ListItem(
                headlineContent = { Text("${row.firstName} ${row.lastName}") },
                supportingContent = { Text(tr("{date} · {years} Jahre {organization}", "date" to formatPlainDate(row.date), "years" to row.years, "organization" to row.organization).trim()) },
                modifier = Modifier.openRow(tr("Mitglied öffnen")) { onOpen(row.memberId) },
            )
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading().padding(start = Abstand.rand, top = Abstand.rand, end = Abstand.rand, bottom = Abstand.eng))
}

// --- Ausweis prüfen ---

@Composable
fun CardResultDialog(check: CardCheck, loadPublic: suspend (String) -> ByteArray?, onOpen: (Int) -> Unit, onDismiss: () -> Unit) {
    val valid = check.status == "active"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Icon(if (valid) Icons.Filled.CheckCircle else Icons.Filled.Warning, contentDescription = null, tint = color)
                Text(check.statusLabel, color = color)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein), horizontalAlignment = Alignment.CenterHorizontally) {
                val organization = check.kind == de.hubiplan.app.data.ORGANIZATION
                if (organization) {
                    RemoteImage(check.photoUrl, loadPublic, tr("Logo"), Modifier.width(180.dp).height(120.dp), ContentScale.Fit)
                    Text(tr("Organisationsmitglied"), style = MaterialTheme.typography.labelLarge)
                } else {
                    RemoteImage(check.photoUrl, loadPublic, tr("Foto"), Modifier.width(140.dp).height(180.dp))
                }
                listOfNotNull(check.firstName, check.lastName).joinToString(" ").trim().takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.titleLarge)
                }
                listOfNotNull(check.memberType, check.club).joinToString(" · ").takeIf { it.isNotBlank() }?.let { Text(it) }
                if (check.departments.isNotEmpty()) Text(check.departments.joinToString(", "), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Schließen")) } },
        dismissButton = {
            val id = check.membership
            if (id != null) TextButton(onClick = { onOpen(id) }) { Text(tr("Akte öffnen")) }
        },
    )
}

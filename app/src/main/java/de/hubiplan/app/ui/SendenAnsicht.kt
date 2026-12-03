package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.Sender
import kotlinx.coroutines.launch
import de.hubiplan.app.tr
import de.hubiplan.app.logik.recipientSummary
import de.hubiplan.app.logik.recipientTotal

private fun verwaltungGesperrt(): String =
    tr("Die Verwaltung ist gesperrt. Bitte unter „Verwaltung“ entsperren und dann erneut senden.")

/** Vorstand oder Zugführung: Kurzmitteilung an alle Mitglieder der Einheit. */
@Composable
fun SendPane(vm: AppViewModel, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    var senders by remember { mutableStateOf<List<Sender>?>(null) }
    var maxBody by remember { mutableStateOf(500) }
    var senderKey by rememberSaveable { mutableStateOf<String?>(null) }
    var subject by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var pick by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val fields = rememberServerFields()
    val admin by vm.admin.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf<Map<String, Int>?>(null) }
    // Absender neu laden, wenn der erste Abruf scheiterte (AND-26)
    var loadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(loadKey) {
        val api = vm.api() ?: return@LaunchedEffect
        error = null
        try {
            val data = api.senders()
            senders = data.senders
            maxBody = data.maxBody
            if (senderKey == null) senderKey = data.senders.firstOrNull()?.key
        } catch (e: ApiException) {
            if (e.status == 401) vm.deviceRevoked(e) else error = fields.receive(e)
        }
    }
    val sender = senders?.firstOrNull { it.key == senderKey } ?: if (senderKey == null) senders?.firstOrNull() else null
    val saved = rememberFormDraft(subject, body, senderKey, busy = busy)
    val leave = LocalFormLeaveGuard.current

    fun call(confirm: Boolean) {
        val s = sender ?: return
        // Senden nur mit entsperrter Verwaltung (Vorstandsschlüssel), nie mit dem Geräteschlüssel allein
        val api = vm.verwaltung.api()
        if (api == null) {
            preview = null
            error = verwaltungGesperrt()
            return
        }
        busy = true
        error = null
        scope.launch {
            try {
                val result = try {
                    api.sendShort(s, subject.trim(), body.trim(), confirm)
                } catch (e: ApiException) {
                    // Instanz ohne den neuen Pfad (ältere Fassung): früherer Weg. Eine aktuelle
                    // Instanz lehnt ihn ab; 404 heißt dort nur „Einheit nicht gefunden“.
                    val before = vm.api()
                    if (e.status != 404 || before == null) throw e
                    try {
                        before.sendShortBefore(s, subject.trim(), body.trim(), confirm)
                    } catch (old: ApiException) {
                        throw if (old.status == 401 || old.status == 403) e else old
                    }
                }
                if (confirm) {
                    preview = null
                    saved()
                    onDone(tr("Kurzmitteilung an {name} ist unterwegs.", "name" to s.name))
                } else {
                    preview = result.counts
                }
            } catch (e: ApiException) {
                // 401 kommt hier von der Verwaltung: gesperrt oder abgelaufen, das Gerät bleibt angemeldet
                if (e.status == 401) {
                    preview = null
                    vm.verwaltung.rejected()
                    error = verwaltungGesperrt()
                } else {
                    error = fields.receive(e)
                }
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand),
        verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
    ) {
        BackHead(enabled = !busy) { if (leave == null) onCancel() else leave.request(onCancel) }
        Text(tr("Kurzmitteilung senden"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        val list = senders
        when {
            list == null && error == null -> Loading()
            list != null && list.isEmpty() -> Text(tr("Für dieses Konto gibt es keine Einheit, an die du senden darfst."))
            list == null && error != null -> TextButton(onClick = { loadKey++ }) { Text(tr("Erneut laden")) }
        }
        if (!list.isNullOrEmpty()) {
            val senderName = sender?.let { s -> s.name + if (s.club.isNotBlank()) " (${s.club})" else "" } ?: "–"
            // Nur ein Empfängerkreis: Text statt Knopf ohne Wirkung (AND-26)
            if (list.size == 1) Text(tr("An") + ": " + senderName, style = MaterialTheme.typography.titleSmall)
            else Box {
                OutlinedButton(
                    onClick = { pick = list.size > 1 },
                    enabled = !busy,
                    modifier = if (list.size > 1) Modifier.dropdown(tr("An"), senderName, pick) else Modifier,
                ) {
                    DropdownText(tr("An") + ": " + senderName, showArrow = list.size > 1)
                }
                DropdownMenu(expanded = pick, onDismissRequest = { pick = false }) {
                    list.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(s.name + if (s.club.isNotBlank()) " (${s.club})" else "") },
                            onClick = {
                                pick = false
                                senderKey = s.key
                            },
                        )
                    }
                }
            }
            Text(tr("Geht an alle Mitglieder dieser Einheit: per App, sonst per E-Mail."), style = MaterialTheme.typography.bodySmall)
            if (admin.token == null) {
                Text(tr("Zum Senden muss die Verwaltung entsperrt sein. Bitte unter „Verwaltung“ entsperren; der Text bleibt erhalten."), style = MaterialTheme.typography.bodySmall)
            }
            ServerTextField(field = "subject", errors = fields, enabled = !busy, value = subject,
                onValueChange = { subject = it.take(200) },
                label = { Text(tr("Betreff")) },
                keyboardOptions = TITELZEILE,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            ServerTextField(field = "body", errors = fields, enabled = !busy, value = body,
                onValueChange = { body = it.take(maxBody) },
                label = { Text(tr("Text")) },
                keyboardOptions = FREITEXT,
                supportingText = { Text(tr("{length} von {maxBody} Zeichen", "length" to body.length, "maxBody" to maxBody)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                // Nicht stumm gesperrt: bei leeren Feldern sagen, was fehlt (AND-26, wie die Anmeldung)
                Button(
                    onClick = {
                        if (subject.isBlank() || body.isBlank()) error = tr("Bitte Betreff und Text eingeben.")
                        else call(confirm = false)
                    },
                    enabled = !busy && sender != null,
                ) { Text(tr("Weiter")) }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
    }

    preview?.let { counts ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(tr("Kurzmitteilung senden?")) },
            text = { Text(tr("„{x1}“ {x2}. Gesendete Mitteilungen lassen sich nicht zurückholen.", "x1" to subject.trim(), "x2" to recipientSummary(counts))) },
            confirmButton = {
                TextButton(onClick = { call(confirm = true) }, enabled = !busy && recipientTotal(counts) > 0) { Text(tr("Jetzt senden")) }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(tr("Abbrechen")) } },
        )
    }
}

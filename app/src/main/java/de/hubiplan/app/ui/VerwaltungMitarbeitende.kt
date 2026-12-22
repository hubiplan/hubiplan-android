package de.hubiplan.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.StaffItem
import de.hubiplan.app.logik.formatPlainDate
import de.hubiplan.app.logik.mailVerweis
import de.hubiplan.app.tr
import de.hubiplan.app.trn

/** „seit 01.03.2026“, „bis 31.12.2026“ (befristet) oder „beendet am 31.12.2025“. */
internal fun staffPeriod(e: StaffItem): String = when {
    e.ended -> tr("beendet am {date}", "date" to formatPlainDate(e.validUntil))
    e.validUntil != null -> tr("bis {date}", "date" to formatPlainDate(e.validUntil))
    e.validFrom != null -> tr("seit {date}", "date" to formatPlainDate(e.validFrom))
    else -> ""
}

/** Zweite Zeile der Liste: Tätigkeit, bei Ehemaligen mit Ende. */
internal fun staffLine(e: StaffItem): String =
    listOf(e.activity, if (e.ended) staffPeriod(e) else "").filter { it.isNotBlank() }.joinToString(" · ")

/** Mitarbeitende nachschlagen und anrufen; aufnehmen, ändern und beenden geht im Browser. */
@Composable
internal fun StaffSection(client: AdminClient, errors: AdminErrors, reload: Int) {
    var search by remember(client.unitId) { mutableStateOf("") }
    var attempt by remember(client.unitId) { mutableIntStateOf(0) }
    var rows by remember(client.unitId, reload, attempt) { mutableStateOf<List<StaffItem>?>(null) }
    var error by remember(client.unitId, reload, attempt) { mutableStateOf<String?>(null) }
    var open by remember(client.unitId) { mutableStateOf<StaffItem?>(null) }
    LaunchedEffect(client, reload, attempt) {
        try {
            rows = client.staff()
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    open?.let {
        StaffScreen(it) { open = null }
        return
    }
    val found = rows?.filter { it.matches(search) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(tr("Name oder Tätigkeit")) },
                    singleLine = true,
                    keyboardOptions = SUCHE, keyboardActions = sucheFertig(),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true))
                    OutlinedButton(onClick = { attempt++ }) { Text(tr("Erneut laden")) }
                }
                if (found == null) {
                    if (error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Text(
                        if (found.isEmpty()) tr("Keine Mitarbeitenden gefunden.") else trn("1 Person", "{n} Personen", found.size),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        items(found.orEmpty(), key = { "staff-${it.id}" }) { e ->
            ListItem(
                headlineContent = { Text(e.name) },
                supportingContent = { Text(staffLine(e)) },
                modifier = Modifier.openRow { open = e },
            )
            HorizontalDivider()
        }
        item {
            Text(
                tr("Mitarbeitende aufnehmen, ändern und beenden geht im Browser unter Einstellungen › Mitarbeitende."),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(Abstand.rand),
            )
        }
    }
}

@Composable
private fun StaffScreen(e: StaffItem, onBack: () -> Unit) {
    val context = LocalContext.current
    fun start(intent: Intent) = runCatching {
        AdminAway.allow()
        context.startActivity(intent)
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            BackHead(e.name, onBack = onBack)
            Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(listOf(e.activity, e.kindLabel).filter { it.isNotBlank() }.joinToString(" · "))
                val period = staffPeriod(e)
                if (period.isNotBlank()) Text(period, style = MaterialTheme.typography.bodySmall)
                if (e.roles.isNotEmpty()) {
                    Text(tr("Rollen: {roles}", "roles" to e.roles.joinToString(", ") { it.name }), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (e.phone.isNotBlank()) {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Call, contentDescription = null) },
                    headlineContent = { Text(e.phone) },
                    overlineContent = { Text(tr("Telefon")) },
                    modifier = Modifier.openRow(tr("Anrufen")) { start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${e.phone}"))) },
                )
            }
            if (e.email.isNotBlank()) {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Email, contentDescription = null) },
                    headlineContent = { Text(e.email) },
                    overlineContent = { Text(tr("E-Mail")) },
                    modifier = Modifier.openRow(tr("E-Mail schreiben")) { start(Intent(Intent.ACTION_SENDTO, Uri.parse(mailVerweis(e.email)))) },
                )
            }
        }
    }
}

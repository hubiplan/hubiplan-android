package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.BookingRequest
import de.hubiplan.app.data.bookingRequests
import de.hubiplan.app.data.decideBooking
import de.hubiplan.app.tr
import kotlinx.coroutines.launch
import de.hubiplan.app.logik.formatDate
import de.hubiplan.app.logik.formatDayTime

/** Zeitraum einer Anfrage: ganztägig nur mit Datum (Ende ist 0 Uhr des Folgetags). */
fun bookingRequestWhen(b: BookingRequest): String {
    if (b.allDay) {
        val start = formatDate(b.startsAt)
        val endDay = runCatching { java.time.OffsetDateTime.parse(b.endsAt).minusSeconds(1).toString() }.getOrNull()
        val end = formatDate(endDay)
        return if (end.isBlank() || end == start) start else "$start – $end"
    }
    return "${formatDayTime(b.startsAt)} – ${formatTimeOf(b.endsAt, b.startsAt)}"
}

/** Ende am selben Tag nur als Uhrzeit, sonst mit Datum. */
private fun formatTimeOf(end: String, start: String): String {
    val e = runCatching { java.time.OffsetDateTime.parse(end).atZoneSameInstant(java.time.ZoneId.systemDefault()) }.getOrNull() ?: return ""
    val s = runCatching { java.time.OffsetDateTime.parse(start).atZoneSameInstant(java.time.ZoneId.systemDefault()) }.getOrNull()
    return if (s != null && s.toLocalDate() == e.toLocalDate()) {
        e.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) + if (de.hubiplan.app.Texte.sprache == "en") "" else " Uhr"
    } else {
        formatDayTime(end)
    }
}

@Composable
fun BookingRequestsSection(client: AdminClient, errors: AdminErrors, reload: Int, onChanged: OnChanged) {
    val scope = rememberCoroutineScope()
    var attempt by remember(client.unitId) { mutableIntStateOf(0) }
    var data by remember(client.unitId, reload, attempt) { mutableStateOf<List<BookingRequest>?>(null) }
    var error by remember(client.unitId, reload, attempt) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(client, reload, attempt) {
        try {
            data = client.bookingRequests(java.time.LocalDate.now().toString())
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    fun decide(b: BookingRequest, action: String) {
        scope.launch {
            busy = b.id
            try {
                client.decideBooking(b.id, b.version, action)
                data = data?.filterNot { it.id == b.id }
                error = null
                onChanged(if (action == "confirm") tr("Anfrage freigegeben") else tr("Anfrage abgelehnt"), null)
            } catch (e: ApiException) {
                error = if (e.status == 409) tr("Die Anfrage wurde inzwischen geändert. Die Liste ist neu geladen.") else errors.message(e)
                if (e.status == 409) attempt++
            }
            busy = null
        }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                if (data == null && error != null) OutlinedButton(onClick = { attempt++ }) { Text(tr("Erneut laden")) }
                if (data == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (data?.isEmpty() == true) Text(tr("Keine offenen Anfragen."), style = MaterialTheme.typography.bodySmall)
            }
        }
        items(data.orEmpty(), key = { "anfrage-${it.id}" }) { b ->
            Card(Modifier.fillMaxWidth().padding(horizontal = Abstand.rand, vertical = Abstand.eng)) {
                Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.eng)) {
                    Text(b.itemTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                    Text(bookingRequestWhen(b))
                    Text(listOfNotNull(b.title.ifBlank { null }, b.requester.ifBlank { null }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    if (b.repeat.isNotBlank()) Text(tr("wiederholt sich"), style = MaterialTheme.typography.bodySmall)
                    if (b.note.isNotBlank()) Text(b.note, style = MaterialTheme.typography.bodySmall)
                    if (busy == b.id) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        Button(onClick = { decide(b, "confirm") }, enabled = busy == null) { Text(tr("Freigeben")) }
                        OutlinedButton(onClick = { decide(b, "reject") }, enabled = busy == null) { Text(tr("Ablehnen")) }
                    }
                }
            }
        }
        item {
            Text(
                tr("Den Kalender ansehen und selbst buchen geht im Browser."),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(Abstand.rand),
            )
        }
    }
}


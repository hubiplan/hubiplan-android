package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.PortalAccess
import de.hubiplan.app.data.RideDay
import de.hubiplan.app.data.RideOffer
import de.hubiplan.app.logik.Problem
import de.hubiplan.app.logik.problem
import de.hubiplan.app.tr
import kotlinx.coroutines.launch

private val UHRZEIT = Regex("^([01]?\\d|2[0-3]):[0-5]\\d$")

/**
 * Fahrgemeinschaften am geöffneten Termin (Modul „rides“): anbieten, mitfahren, Mitfahrt
 * suchen. Antwortet der Server mit 404 (Modul aus), erscheint nichts.
 */
@Composable
internal fun RidesSection(access: PortalAccess, eventId: Int, date: String, vm: AppViewModel) {
    var day by remember(eventId, date) { mutableStateOf<RideDay?>(null) }
    var error by remember(eventId, date) { mutableStateOf<Problem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var form by remember(eventId, date) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(access.id, eventId, date) {
        val api = vm.api() ?: return@LaunchedEffect
        try {
            day = api.rideDay(access.id, eventId, date)
        } catch (x: ApiException) {
            if (x.status == 401) vm.deviceRevoked(x)
            // 404: Modul aus, sonst still: die Fahrgemeinschaften sind eine Ergänzung
        }
    }

    fun run(action: suspend (de.hubiplan.app.data.Api) -> RideDay) {
        if (busy) return
        val api = vm.api() ?: return
        busy = true
        error = null
        scope.launch {
            try {
                day = action(api)
                form = null
            } catch (x: ApiException) {
                if (x.status == 401) vm.deviceRevoked(x) else error = x.problem()
            } finally {
                busy = false
            }
        }
    }

    val d = day ?: return
    if (!d.open && d.empty) return
    HorizontalDivider()
    Text(tr("Fahrgemeinschaften"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    if (d.empty) Text(tr("Noch bietet niemand eine Fahrt an."), style = MaterialTheme.typography.bodySmall)
    for (o in d.offers) {
        Text(o.driverName, style = MaterialTheme.typography.titleSmall)
        Text(o.summary())
        if (o.note.isNotBlank()) Text(o.note, style = MaterialTheme.typography.bodySmall)
        if (o.passengers.isNotEmpty()) {
            Text(tr("Es fahren mit: {names}", "names" to o.passengers.joinToString(", ")), style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            if (d.free && o.free > 0) {
                Button(onClick = { run { it.joinRide(access.id, eventId, o.id) } }, enabled = !busy) { Text(tr("Mitfahren")) }
            }
            if (o.joined) {
                OutlinedButton(onClick = { run { it.leaveRide(access.id, eventId, date) } }, enabled = !busy) { Text(tr("Nicht mehr mitfahren")) }
            }
            if (o.mine && d.open) {
                OutlinedButton(onClick = { form = "offer" }, enabled = !busy) { Text(tr("Angebot ändern")) }
            }
            if (o.mine) {
                TextButton(onClick = { run { it.withdrawRide(access.id, eventId, date) } }, enabled = !busy) { Text(tr("Angebot zurückziehen")) }
            }
        }
    }
    if (d.requests.isNotEmpty()) {
        Text(tr("Suchen eine Mitfahrt"), style = MaterialTheme.typography.titleSmall)
        for (q in d.requests) {
            val wo = if (q.place.isNotBlank()) " · " + tr("ab {place}", "place" to q.place) else ""
            Text(q.name + wo)
            if (q.note.isNotBlank()) Text(q.note, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (!d.open && d.closedReason.isNotBlank()) Text(d.closedReason, style = MaterialTheme.typography.bodySmall)
    error?.let { ProblemNotice(it, onRetry = null, inset = false) }
    when (form) {
        "offer" -> OfferForm(d.offers.firstOrNull { it.mine }, busy, onCancel = { form = null }) { seats, place, time, note ->
            run { it.offerRide(access.id, eventId, date, seats, place, time, note) }
        }
        "search" -> SearchForm(busy, onCancel = { form = null }) { place, note ->
            run { it.searchRide(access.id, eventId, date, place, note) }
        }
        else -> Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            if (d.free) Button(onClick = { form = "offer" }, enabled = !busy) { Text(tr("Fahrt anbieten")) }
            if (d.free && !d.searching) OutlinedButton(onClick = { form = "search" }, enabled = !busy) { Text(tr("Mitfahrt suchen")) }
            if (d.open && d.searching) {
                TextButton(onClick = { run { it.stopRideSearch(access.id, eventId, date) } }, enabled = !busy) { Text(tr("Gesuch zurücknehmen")) }
            }
        }
    }
    Text(
        tr("Wer eine Fahrt anbietet, mitfährt oder sucht, ist für die anderen Mitglieder, die den Termin sehen, mit Namen sichtbar."),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun OfferForm(initial: RideOffer?, busy: Boolean, onCancel: () -> Unit, onSubmit: (Int, String, String?, String) -> Unit) {
    var seats by rememberSaveable { mutableIntStateOf(initial?.seats ?: 3) }
    var place by rememberSaveable { mutableStateOf(initial?.meetingPoint.orEmpty()) }
    var time by rememberSaveable { mutableStateOf(initial?.departsAt.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(initial?.note.orEmpty()) }
    val timeOk = time.isBlank() || UHRZEIT.matches(time.trim())
    Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein), verticalAlignment = Alignment.CenterVertically) {
        AssistChip(
            onClick = { if (seats > 1) seats-- },
            label = { Text("−") },
            enabled = !busy && seats > 1,
            modifier = Modifier.semantics { contentDescription = tr("Einen Platz weniger") },
        )
        Text(tr("Freie Plätze: {n}", "n" to seats), Modifier.announce())
        AssistChip(
            onClick = { if (seats < 8) seats++ },
            label = { Text("+") },
            enabled = !busy && seats < 8,
            modifier = Modifier.semantics { contentDescription = tr("Einen Platz mehr") },
        )
    }
    OutlinedTextField(
        value = time,
        onValueChange = { if (it.length <= 5) time = it },
        label = { Text(tr("Abfahrt (z. B. 17:30)")) },
        isError = !timeOk,
        enabled = !busy,
        singleLine = true,
        keyboardOptions = WEITER,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = place,
        onValueChange = { if (it.length <= 200) place = it },
        label = { Text(tr("Treffpunkt")) },
        enabled = !busy,
        singleLine = true,
        keyboardOptions = TITELZEILE,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = note,
        onValueChange = { if (it.length <= 300) note = it },
        label = { Text(tr("Hinweis")) },
        enabled = !busy,
        keyboardOptions = FREITEXT,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        Button(
            onClick = { onSubmit(seats, place.trim(), time.trim().ifBlank { null }, note.trim()) },
            enabled = !busy && timeOk,
        ) { Text(if (initial != null) tr("Angebot ändern") else tr("Fahrt anbieten")) }
        TextButton(onClick = onCancel, enabled = !busy) { Text(tr("Abbrechen")) }
    }
}

@Composable
private fun SearchForm(busy: Boolean, onCancel: () -> Unit, onSubmit: (String, String) -> Unit) {
    var place by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = place,
        onValueChange = { if (it.length <= 200) place = it },
        label = { Text(tr("Abfahrtsort")) },
        enabled = !busy,
        singleLine = true,
        keyboardOptions = TITELZEILE,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = note,
        onValueChange = { if (it.length <= 300) note = it },
        label = { Text(tr("Hinweis")) },
        enabled = !busy,
        keyboardOptions = FREITEXT,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        Button(onClick = { onSubmit(place.trim(), note.trim()) }, enabled = !busy) { Text(tr("Gesuch eintragen")) }
        TextButton(onClick = onCancel, enabled = !busy) { Text(tr("Abbrechen")) }
    }
}

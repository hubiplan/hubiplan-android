package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.Changed
import de.hubiplan.app.data.MemberDetail
import de.hubiplan.app.data.Preview
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import de.hubiplan.app.tr
import de.hubiplan.app.logik.MEMBERS_EDIT
import de.hubiplan.app.logik.canEditPhotos
import de.hubiplan.app.logik.formatPlainDate

private sealed interface Dialog {
    data object Edit : Dialog
    data object ChangeType : Dialog
    data object Move : Dialog
    data object Exit : Dialog
    data object Reentry : Dialog
    data class Confirm(val preview: Preview, val action: suspend () -> Changed<MemberDetail>) : Dialog
}

@Composable
fun MemberScreen(
    client: AdminClient,
    permissions: List<String>,
    id: Int,
    errors: AdminErrors,
    onBack: () -> Unit,
    onChanged: OnChanged,
    reload: Int,
    /** Modul Qualifikationen an: Nachweise in der Akte zeigen */
    qualifications: Boolean = false,
    /** Anderes Mitglied öffnen (z. B. aus dem Haushalt) */
    onOpenMember: ((Int) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var detail by remember(id) { mutableStateOf<MemberDetail?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var attempt by remember(id) { mutableIntStateOf(0) }
    var stale by remember(id) { mutableStateOf(false) }
    val canEdit = MEMBERS_EDIT in permissions
    LaunchedEffect(id, reload, attempt) {
        try {
            detail = client.member(id)
            error = null
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }

    fun applyChange(change: Changed<MemberDetail>, text: String) {
        detail = change.value
        onChanged(text, change.changeSet)
    }

    fun launchChange(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try {
                block()
                error = null
            } catch (e: ApiException) {
                error = errors.message(e)
            }
            busy = false
        }
    }

    /** Folgen zeigen, nach Bestätigung ausführen. */
    fun confirm(values: Map<String, Any?>, action: suspend () -> Changed<MemberDetail>) {
        launchChange {
            val preview = client.preview(id, de.hubiplan.app.data.obj(*values.toList().toTypedArray()))
            dialog = Dialog.Confirm(preview, action)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        BackHead(onBack = onBack)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
        // Erstes Laden sichtbar machen, Fehler mit erneutem Versuch (UX-Audit 31.10. A07)
        val d = detail ?: run {
            if (error == null) {
                if (!busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                TextButton(onClick = { attempt++ }) { Text(tr("Erneut laden")) }
            }
            return@Column
        }
        val todayIso = today().toString()
        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.rand)) {
            if (d.isOrganization) {
                // Logo statt Foto, nicht beschnitten
                RemoteImage(d.photo?.approved?.thumbnailUrl, client::image, tr("Logo"), Modifier.width(108.dp).height(84.dp), ContentScale.Fit)
            } else {
                RemoteImage(d.photo?.approved?.thumbnailUrl, client::image, tr("Foto"), Modifier.width(84.dp).height(108.dp))
            }
            Column {
                if (d.isOrganization) Text(tr("Organisation"), style = MaterialTheme.typography.labelMedium)
                Text(d.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
                Text(
                    listOfNotNull(
                        d.currentType?.memberTypeName,
                        if (d.status == "former") "ehemalig" else null,
                        d.clubNumber.ifBlank { null }?.let { "Nr. $it" },
                    ).joinToString(" · "),
                )
                d.currentDepartments(todayIso).takeIf { it.isNotEmpty() }?.let { list ->
                    Text(list.joinToString(", ") { it.departmentName }, style = MaterialTheme.typography.bodySmall)
                }
                d.birthDate?.let { Text(tr("geboren {date}", "date" to formatPlainDate(it)), style = MaterialTheme.typography.bodySmall) }
            }
        }
        d.organization?.let { OrganizationFacts(it) }
        // Kontakt: Anrufen, Mail, Karte
        d.contact?.let { ContactRows(it) }
        if (d.isOrganization) ContactPersonsSection(d)
        d.billingAddress?.let { BillingAddressSection(it) }
        if (d.contactFor.isNotEmpty()) {
            Text(
                tr("Ansprechpartner für: {names}", "names" to d.contactFor.joinToString(", ") { it.name }),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (d.households.isNotEmpty()) HouseholdsSection(d.households, onOpenMember)
        // Vom Mitglied hochgeladenes Foto freigeben
        d.photo?.pending?.let { pending ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    Text(tr("Neues Foto vom Mitglied"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                    RemoteImage(pending.url, client::image, tr("Neues Foto"), Modifier.width(140.dp).height(180.dp))
                    if (canEditPhotos(permissions)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                            Button(onClick = {
                                launchChange {
                                    val r = client.decidePhoto(id, true)
                                    detail = client.member(id)
                                    onChanged(tr("Foto freigegeben"), r.changeSet)
                                }
                            }) { Text(tr("Freigeben")) }
                            OutlinedButton(onClick = {
                                launchChange {
                                    val r = client.decidePhoto(id, false)
                                    detail = client.member(id)
                                    onChanged(tr("Foto abgelehnt"), r.changeSet)
                                }
                            }) { Text(tr("Ablehnen")) }
                        }
                    } else {
                        Text(tr("Freigeben darf, wer Fotos verwalten darf."), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (canEdit && d.status != "former") {
            HorizontalDivider()
            Text(tr("Bearbeiten"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
            OutlinedButton(onClick = { dialog = Dialog.Edit }, modifier = Modifier.fillMaxWidth()) { Text(tr("Stammdaten und Kontakt")) }
            OutlinedButton(onClick = { dialog = Dialog.ChangeType }, modifier = Modifier.fillMaxWidth()) { Text(tr("Mitgliedsart wechseln")) }
            OutlinedButton(onClick = { dialog = Dialog.Move }, modifier = Modifier.fillMaxWidth()) { Text(tr("Untereinheit wechseln")) }
            LabeledSwitch(tr("Zahlt Beitrag selbst"), d.paysFeeSelf, { value ->
                confirm(mapOf("action" to "fee_self", "pays_fee_self" to value)) {
                    client.update(id, mapOf("pays_fee_self" to JsonPrimitive(value)))
                }
            })
            OutlinedButton(onClick = { dialog = Dialog.Exit }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Austritt eintragen"), color = MaterialTheme.colorScheme.error)
            }
        }
        if (canEdit && d.status == "former") {
            HorizontalDivider()
            OutlinedButton(onClick = { dialog = Dialog.Reentry }, modifier = Modifier.fillMaxWidth()) { Text(tr("Wiedereintritt eintragen")) }
        }
        AwardsSection(client, id, canEdit, errors, onChanged, reload)
        if (qualifications) MemberQualificationsSection(client, id, errors, reload)
        FieldsButton(client, id, canEdit, errors, onChanged, reload)
        BankSection(client, d, permissions, errors, onChanged, reload)
    }

    val d = detail
    when (val current = dialog) {
        null -> {}
        // Dialog bleibt offen, bis der Server bestätigt; bei Fehler bleiben die Eingaben (UX-Audit 31.10. A03)
        Dialog.Edit -> if (d != null) EditDialog(d, busy, dialogError, onDismiss = {
            dialog = null
            dialogError = null
            // Nach „inzwischen geändert“ beim Schließen neu laden; solange der Dialog offen ist,
            // bleibt der Stand stehen, sonst gälte die neue Fassung für die alten Eingaben.
            if (stale) { stale = false; attempt++ }
        }) { values ->
            scope.launch {
                busy = true
                dialogError = null
                try {
                    applyChange(client.update(id, values.mapValues { JsonPrimitive(it.value) }, d.version), tr("Stammdaten gespeichert"))
                    dialog = null
                } catch (e: ApiException) {
                    if (e.status == 409) stale = true
                    dialogError = errors.message(e)
                }
                busy = false
            }
        }
        Dialog.ChangeType -> if (d != null) ChangeTypeDialog(client, d, errors, onDismiss = { dialog = null }) { type, from ->
            dialog = null
            confirm(mapOf("action" to "change_type", "member_type" to type.id, "valid_from" to from)) {
                client.changeType(id, type.id, from)
            }
        }
        Dialog.Move -> if (d != null) MoveDialog(client, d, errors, onDismiss = { dialog = null }) { dept, from ->
            dialog = null
            confirm(mapOf("action" to "move", "department" to dept.id, "valid_from" to from)) {
                client.move(id, dept.id, from)
            }
        }
        Dialog.Exit -> if (d != null) ExitDialog(d, onDismiss = { dialog = null }) { date, reason, note ->
            dialog = null
            confirm(mapOf("action" to "exit", "exit_date" to date, "exit_reason" to reason)) {
                client.exit(id, date, reason, note)
            }
        }
        Dialog.Reentry -> if (d != null) ReentryDialog(client, d, errors, onDismiss = { dialog = null }) { type, from ->
            dialog = null
            val preview = Preview(
                tr("Wiedereintritt"),
                listOf(tr("Ab {x1} wieder Mitglied als {name}.", "x1" to formatPlainDate(from), "name" to type.name), tr("Frühere Zeiten und Nummern bleiben erhalten.")),
            )
            dialog = Dialog.Confirm(preview) { client.reentry(id, from, type.id) }
        }
        is Dialog.Confirm -> ConfirmDialog(current.preview, onDismiss = { dialog = null }) {
            dialog = null
            launchChange { applyChange(current.action(), current.preview.title.ifBlank { tr("Gespeichert") }) }
        }
    }
}

// --- Organisationen (J7): Angaben, Ansprechpartner, Rechnungsanschrift; ändern im Browser ---

@Composable
private fun OrganizationFacts(org: de.hubiplan.app.data.OrganizationData) {
    val lines = listOfNotNull(
        org.legalFormLabel.ifBlank { null }?.let { tr("Rechtsform: {x}", "x" to it) },
        org.register.ifBlank { null }?.let { tr("Register: {x}", "x" to it) },
        org.vatId.ifBlank { null }?.let { tr("USt-IdNr.: {x}", "x" to it) },
        org.website.ifBlank { null },
    )
    lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun ContactPersonsSection(d: MemberDetail) {
    HorizontalDivider()
    Text(tr("Ansprechpartner"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    if (d.contactPersons.isEmpty()) {
        Text(tr("Noch kein Ansprechpartner. Ansprechpartner im Browser eintragen."), style = MaterialTheme.typography.bodySmall)
        return
    }
    d.contactPersons.forEach { p ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Abstand.klein)) {
                Text(p.displayName, style = MaterialTheme.typography.titleSmall)
                contactRoles(p).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (p.accessEmail.isNotBlank()) {
                    Text(tr("Mitgliederbereich: {email}", "email" to p.accessEmail), style = MaterialTheme.typography.bodySmall)
                }
                ContactRows(de.hubiplan.app.data.Contact(email = p.contactEmail, phone = p.contactPhone))
            }
        }
    }
}

/** Funktion und Rollen eines Ansprechpartners in einer Zeile. */
fun contactRoles(p: de.hubiplan.app.data.ContactPersonItem): String =
    listOfNotNull(
        p.function.ifBlank { null },
        if (p.isPrimary) tr("Hauptansprechpartner") else null,
        if (p.represents) tr("vertritt in Versammlungen") else null,
        if (p.receivesMail) tr("erhält Rundschreiben") else null,
        if (p.receivesInvoices) tr("erhält Rechnungen") else null,
    ).joinToString(" · ")

@Composable
private fun BillingAddressSection(b: de.hubiplan.app.data.BillingAddress) {
    HorizontalDivider()
    Text(tr("Rechnungsanschrift"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    listOf(b.name, b.attention, b.street, "${b.postalCode} ${b.city}".trim(), b.country, b.email)
        .filter { it.isNotBlank() }
        .forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}

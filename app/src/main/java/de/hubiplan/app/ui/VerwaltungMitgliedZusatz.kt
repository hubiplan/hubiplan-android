package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.AwardItem
import de.hubiplan.app.data.DepartmentItem
import de.hubiplan.app.data.DuplicateItem
import de.hubiplan.app.data.FieldEntry
import de.hubiplan.app.data.MandateItem
import de.hubiplan.app.data.MemberDetail
import de.hubiplan.app.data.MemberTypeItem
import de.hubiplan.app.data.ORGANIZATION
import de.hubiplan.app.data.Preview
import de.hubiplan.app.data.TitleItem
import de.hubiplan.app.data.obj
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import de.hubiplan.app.tr
import de.hubiplan.app.logik.BILLING_EDIT
import de.hubiplan.app.logik.BILLING_VIEW
import de.hubiplan.app.logik.formatPlainDate
import de.hubiplan.app.logik.DAY_INPUT_FORMAT
import de.hubiplan.app.logik.FIELD_LABELS
import de.hubiplan.app.logik.GENDERS
import de.hubiplan.app.logik.genderLabel
import de.hubiplan.app.logik.parseGermanDate
import de.hubiplan.app.logik.problem


private fun todayInput(): String = LocalDate.now().format(DAY_INPUT_FORMAT)

@Composable
private fun DateInput(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("$label (TT.MM.JJJJ)") },
        singleLine = true,
        isError = value.isNotBlank() && parseGermanDate(value) == null,
        trailingIcon = { DatePickButton(value, onChange) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SectionTitle(text: String) {
    HorizontalDivider()
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
}

// --- Ehrungen und Würden ---

@Composable
fun AwardsSection(client: AdminClient, id: Int, canEdit: Boolean, errors: AdminErrors, onChanged: OnChanged, reload: Int) {
    val scope = rememberCoroutineScope()
    var awards by remember(id) { mutableStateOf<List<AwardItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var ending by remember { mutableStateOf<AwardItem?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, reload, refresh) {
        try {
            awards = client.awards(id)
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }

    var saving by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    /** Speichern; der Dialog schließt erst nach Erfolg, Fehler stehen im Dialog (UX-Audit 31.10. A03). */
    fun change(text: String, onDone: () -> Unit = {}, block: suspend () -> de.hubiplan.app.data.Changed<Unit>) {
        scope.launch {
            saving = true
            dialogError = null
            try {
                val r = block()
                refresh++
                onDone()
                onChanged(text, r.changeSet)
            } catch (e: ApiException) {
                dialogError = errors.message(e)
            }
            saving = false
        }
    }

    SectionTitle(tr("Ehrungen und Würden"))
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
    val list = awards
    if (list != null && list.isEmpty()) Text(tr("Keine."), style = MaterialTheme.typography.bodySmall)
    list?.forEach { award ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(award.label)
                Text(
                    "seit ${formatPlainDate(award.validFrom)}" + (award.validUntil?.let { " bis ${formatPlainDate(it)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (canEdit && award.validUntil == null) TextButton(onClick = { ending = award }) { Text(tr("Beenden")) }
        }
    }
    if (canEdit) OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("Ehrung hinzufügen")) }

    if (adding) {
        AddAwardDialog(client, errors, saving, dialogError, onDismiss = { adding = false; dialogError = null }) { title, from, note ->
            change("${title.name} eingetragen", onDone = { adding = false }) { client.addAward(id, title.id, from, note) }
        }
    }
    ending?.let { award ->
        var until by remember(award.id) { mutableStateOf(todayInput()) }
        var problem by remember(award.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { ending = null },
            title = { Text("„${award.titleName}“ beenden") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    (problem ?: dialogError)?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    DateInput(tr("Endet am"), until) { until = it }
                }
            },
            confirmButton = {
                Button(enabled = !saving, onClick = {
                    val iso = parseGermanDate(until)
                    if (iso == null) {
                        problem = tr("Bitte das Datum als TT.MM.JJJJ eingeben.")
                    } else {
                        problem = null
                        change("„${award.titleName}“ beendet", onDone = { ending = null }) { client.endAward(id, award.id, iso) }
                    }
                }) { Text(tr("Beenden")) }
            },
            dismissButton = { TextButton(onClick = { ending = null; dialogError = null }) { Text(tr("Abbrechen")) } },
        )
    }
}

@Composable
private fun AddAwardDialog(
    client: AdminClient,
    errors: AdminErrors,
    saving: Boolean,
    saveError: String?,
    onDismiss: () -> Unit,
    onSave: (TitleItem, String, String) -> Unit,
) {
    var titles by remember { mutableStateOf<List<TitleItem>>(emptyList()) }
    var chosen by remember { mutableStateOf<TitleItem?>(null) }
    var from by remember { mutableStateOf(todayInput()) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            titles = client.titles()
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Ehrung hinzufügen")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                (error ?: saveError)?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                ChoicePicker(tr("Ehrung"), titles.map { it to it.name }, chosen, { it.name }) { chosen = it }
                DateInput(tr("Seit"), from) { from = it }
                OutlinedTextField(value = note, onValueChange = { note = it.take(200) }, label = { Text(tr("Notiz (optional)")) }, keyboardOptions = FREITEXT, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = !saving, onClick = {
                val iso = parseGermanDate(from)
                val t = chosen
                when {
                    t == null -> error = tr("Bitte eine Ehrung wählen.")
                    iso == null -> error = tr("Bitte das Datum als TT.MM.JJJJ eingeben.")
                    else -> onSave(t, iso, note.trim())
                }
            }) { Text(tr("Speichern")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

// --- Zusatzfelder ---

/** Wert eines einfachen Zusatzfelds als Eingabetext. */
fun fieldText(def: de.hubiplan.app.data.FieldDef, value: JsonElement?): String {
    val p = value as? JsonPrimitive ?: return ""
    if (p is JsonNull) return ""
    return when (def.fieldType) {
        "date" -> formatPlainDate(p.contentOrNull)
        // Drei Zustände wie im Browser: ja, nein, nicht angegeben (Audit 31.10. CL-04)
        "bool" -> when (p.booleanOrNull) {
            true -> "ja"
            false -> "nein"
            null -> ""
        }
        "number" -> p.contentOrNull?.let { if (de.hubiplan.app.Texte.sprache == "en") it else it.replace(".", ",") } ?: ""
        else -> p.contentOrNull ?: ""
    }
}

/**
 * Eingaben in Werte für den Server: Datum als ISO, „ja“/„nein“ als Wahrheitswert, leer = löschen.
 * Gibt die geänderten Felder zurück oder einen Fehlertext.
 */
fun fieldChanges(entries: List<FieldEntry>, input: Map<Int, String>): Pair<Map<String, JsonElement>, String?> {
    val out = mutableMapOf<String, JsonElement>()
    for (entry in entries) {
        val def = entry.definition
        if (def.repeatable) continue
        val text = (input[def.id] ?: continue).trim()
        if (text == fieldText(def, entry.value).trim()) continue
        out[def.id.toString()] = when {
            text.isEmpty() -> JsonNull
            def.fieldType == "date" -> JsonPrimitive(parseGermanDate(text) ?: return out to tr("{label}: bitte als TT.MM.JJJJ eingeben.", "label" to def.label))
            def.fieldType == "bool" -> when (text) {
                "ja" -> JsonPrimitive(true)
                "nein" -> JsonPrimitive(false)
                else -> return out to tr("{label}: bitte ja, nein oder – wählen.", "label" to def.label)
            }
            def.fieldType == "number" -> JsonPrimitive(text.replace(",", "."))
            else -> JsonPrimitive(text)
        }
    }
    return out to null
}

@Composable
fun FieldsButton(client: AdminClient, id: Int, canEdit: Boolean, errors: AdminErrors, onChanged: OnChanged, reload: Int) {
    val scope = rememberCoroutineScope()
    var entries by remember(id) { mutableStateOf<List<FieldEntry>?>(null) }
    var loadError by remember(id) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, reload, refresh) {
        try {
            entries = client.fields(id)
            loadError = null
        } catch (e: ApiException) {
            // Zusatzfelder gibt es nicht überall (z. B. ohne Mitgliederverwaltung): dann still
            // weglassen; andere Fehler sichtbar mit erneutem Versuch (UX-Audit 31.10. A07)
            val message = errors.message(e)
            loadError = if (e.status == 403 || e.status == 404) null else message
            entries = emptyList()
        }
    }
    loadError?.let {
        SectionTitle(tr("Zusatzfelder"))
        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true))
        TextButton(onClick = { refresh++ }) { Text(tr("Erneut versuchen")) }
        return
    }
    val list = entries ?: return
    if (list.isEmpty()) return
    SectionTitle(tr("Zusatzfelder"))
    list.forEach { entry ->
        val shown = if (entry.definition.repeatable) tr("(mehrere Einträge, im Browser)") else fieldText(entry.definition, entry.value).ifBlank { "–" }
        Text("${entry.definition.label}: $shown", style = MaterialTheme.typography.bodyMedium)
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
    if (canEdit) OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(tr("Zusatzfelder bearbeiten")) }
    if (open) {
        var input by remember { mutableStateOf(list.associate { it.definition.id to fieldText(it.definition, it.value) }) }
        var problem by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(tr("Zusatzfelder")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    list.filterNot { it.definition.repeatable }.forEach { entry ->
                        val def = entry.definition
                        val value = input[def.id] ?: ""
                        when (def.fieldType) {
                            "bool" -> ChoicePicker(
                                def.label,
                                listOf("" to "–", "ja" to "ja", "nein" to "nein"),
                                value,
                                { it.ifBlank { "–" } },
                            ) { input = input + (def.id to it) }
                            "choice" -> ChoicePicker(
                                def.label,
                                listOf("" to "–") + def.choices.map { it to it },
                                value,
                                { it.ifBlank { "–" } },
                            ) { input = input + (def.id to it) }
                            else -> OutlinedTextField(
                                value = value,
                                onValueChange = { input = input + (def.id to it) },
                                label = { Text(if (def.fieldType == "date") "${def.label} (TT.MM.JJJJ)" else def.label) },
                                supportingText = if (def.helpText.isNotBlank()) {
                                    { Text(def.helpText) }
                                } else {
                                    null
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = if (def.fieldType == "number" || def.fieldType == "date") KeyboardType.Number else KeyboardType.Text,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = !saving, onClick = {
                    val (changes, fault) = fieldChanges(list, input)
                    when {
                        fault != null -> problem = fault
                        changes.isEmpty() -> open = false
                        else -> {
                            // Offen lassen, bis gespeichert; bei Fehler bleiben die Eingaben (A03)
                            problem = null
                            saving = true
                            scope.launch {
                                try {
                                    val r = client.saveFields(id, changes)
                                    open = false
                                    refresh++
                                    onChanged(tr("Zusatzfelder gespeichert"), r.changeSet)
                                } catch (e: ApiException) {
                                    problem = errors.message(e)
                                }
                                saving = false
                            }
                        }
                    }
                }) { Text(tr("Speichern")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(tr("Abbrechen")) } },
        )
    }
}

// --- Bankverbindung (SEPA-Mandat) ---

@Composable
fun BankSection(client: AdminClient, d: MemberDetail, permissions: List<String>, errors: AdminErrors, onChanged: OnChanged, reload: Int) {
    if (BILLING_VIEW !in permissions) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mandates by remember(d.id) { mutableStateOf<List<MandateItem>?>(null) }
    var full by remember(d.id) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var bankDraft by remember { mutableStateOf<Array<String>?>(null) }
    var bankError by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Pair<Preview, Array<String>>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(d.id, reload, refresh, full) {
        try {
            mandates = client.mandates(d.id, full)
            error = null
        } catch (e: ApiException) {
            // 404: SEPA in dieser Einheit ausgeschaltet
            if (e.status == 404) mandates = emptyList() else error = errors.message(e)
        }
    }
    val list = mandates ?: return
    SectionTitle(tr("Bankverbindung"))
    error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
    val active = list.filter { it.status == "active" }
    if (active.isEmpty()) Text(tr("Kein gültiges SEPA-Mandat."), style = MaterialTheme.typography.bodySmall)
    active.forEach { m ->
        Text("${m.holder}: ${if (full && m.iban != null) formatIban(m.iban) else m.ibanMasked}")
        Text(tr("Mandat {reference}, unterschrieben {x1}", "reference" to m.reference, "x1" to formatPlainDate(m.signedOn)), style = MaterialTheme.typography.bodySmall)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        if (active.isNotEmpty() && !full) {
            TextButton(onClick = {
                // Ganze IBAN nur nach erneuter Gerätesperre
                DeviceUnlock.ask(context, "IBAN anzeigen", onSuccess = { full = true }, onError = { error = it })
            }) { Text(tr("IBAN ganz anzeigen")) }
        }
        if (BILLING_EDIT in permissions) OutlinedButton(onClick = { editing = true }) { Text(tr("Bankverbindung ändern")) }
    }
    if (editing) {
        BankDialog(d, bankDraft, bankError, onDismiss = { editing = false; bankDraft = null; bankError = null }) { holder, iban, bic, signed ->
            // Eingaben merken: bei einem Fehler öffnet der Dialog wieder mit ihnen (UX-Audit 31.10. A03)
            bankDraft = arrayOf(holder, iban, bic, signed)
            bankError = null
            scope.launch {
                try {
                    confirm = client.preview(d.id, obj("action" to "bank")) to arrayOf(holder, iban, bic, signed)
                    editing = false
                } catch (e: ApiException) {
                    bankError = errors.message(e)
                }
            }
        }
    }
    confirm?.let { (preview, v) ->
        ConfirmChangeDialog(preview, onDismiss = { confirm = null }) {
            confirm = null
            scope.launch {
                try {
                    val r = client.addMandate(d.id, v[0], v[1], v[2], v[3])
                    bankDraft = null
                    refresh++
                    onChanged(tr("Bankverbindung geändert"), r.changeSet)
                } catch (e: ApiException) {
                    // Eingaben nicht verlieren: Dialog mit ihnen und dem Fehler wieder öffnen
                    bankError = errors.message(e)
                    editing = true
                }
            }
        }
    }
}

/** IBAN in Vierergruppen. */
fun formatIban(iban: String): String = iban.replace(" ", "").chunked(4).joinToString(" ")

@Composable
private fun BankDialog(
    d: MemberDetail,
    initial: Array<String>?,
    saveError: String?,
    onDismiss: () -> Unit,
    onNext: (String, String, String, String) -> Unit,
) {
    var holder by remember { mutableStateOf(initial?.get(0) ?: d.name) }
    var iban by remember { mutableStateOf(initial?.get(1) ?: "") }
    var bic by remember { mutableStateOf(initial?.get(2) ?: "") }
    var signed by remember { mutableStateOf(initial?.get(3)?.let { formatPlainDate(it) } ?: todayInput()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Neue Bankverbindung")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(tr("Neues SEPA-Mandat auf Papier (vom Mitglied unterschrieben)."), style = MaterialTheme.typography.bodySmall)
                (error ?: saveError)?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                OutlinedTextField(value = holder, onValueChange = { holder = it.take(70) }, label = { Text(tr("Kontoinhaber")) }, singleLine = true, keyboardOptions = keyboardFor("holder"), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = iban, onValueChange = { iban = it.uppercase().take(42) }, label = { Text("IBAN") }, singleLine = true, keyboardOptions = IBAN_TASTATUR, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bic, onValueChange = { bic = it.uppercase().take(14) }, label = { Text("BIC (optional)") }, singleLine = true, keyboardOptions = IBAN_TASTATUR, modifier = Modifier.fillMaxWidth())
                DateInput(tr("Unterschrieben am"), signed) { signed = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                val iso = parseGermanDate(signed)
                when {
                    holder.isBlank() -> error = tr("Bitte den Kontoinhaber angeben.")
                    iban.replace(" ", "").length < 15 -> error = tr("Bitte eine vollständige IBAN angeben.")
                    iso == null -> error = tr("Bitte das Datum als TT.MM.JJJJ eingeben.")
                    else -> onNext(holder.trim(), iban.replace(" ", ""), bic.trim(), iso)
                }
            }) { Text(tr("Weiter")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

@Composable
fun ConfirmChangeDialog(preview: Preview, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(preview.title.ifBlank { tr("Änderung bestätigen") }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(tr("Das passiert:"), style = MaterialTheme.typography.labelLarge)
                preview.consequences.forEach { Text("• $it") }
                Text(tr("Danach lässt sich die Änderung rückgängig machen."), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { Button(onClick = onConfirm) { Text(tr("Bestätigen")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

/** Auswahl aus einer kurzen Liste (Wert, Beschriftung). */
@Composable
fun <T> ChoicePicker(label: String, options: List<Pair<T, String>>, selected: T?, show: (T) -> String, field: String? = null, errors: ServerFields? = null, enabled: Boolean = true, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val error = field?.let { errors?.messages?.get(it) }
    val base = if (field != null && errors != null) errors.modifier(field) else Modifier
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        androidx.compose.foundation.layout.Box {
            OutlinedButton(
                enabled = enabled,
                onClick = { open = true },
                modifier = base.fillMaxWidth().dropdown(label, selected?.let(show) ?: tr("nichts gewählt"), open),
            ) {
                DropdownText(selected?.let(show) ?: tr("Bitte wählen"))
            }
            androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, text) ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(text) }, onClick = {
                        open = false
                        field?.let { errors?.clear(it) }
                        onPick(value)
                    })
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

// --- Wiedereintritt ---

@Composable
fun ReentryDialog(client: AdminClient, d: MemberDetail, errors: AdminErrors, onDismiss: () -> Unit, onNext: (MemberTypeItem, String) -> Unit) {
    var types by remember { mutableStateOf<List<MemberTypeItem>>(emptyList()) }
    var chosen by remember { mutableStateOf<MemberTypeItem?>(null) }
    var from by remember { mutableStateOf(todayInput()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            types = client.memberTypes()
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Wiedereintritt von {name}", "name" to d.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(tr("Neuer Zeitraum; frühere Zeiten und Nummern bleiben erhalten."), style = MaterialTheme.typography.bodySmall)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                ChoicePicker(tr("Mitgliedsart"), types.map { it to it.name }, chosen, { it.name }) { chosen = it }
                DateInput(tr("Eintritt am"), from) { from = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                val iso = parseGermanDate(from)
                val t = chosen
                when {
                    t == null -> error = tr("Bitte eine Mitgliedsart wählen.")
                    iso == null -> error = tr("Bitte das Datum als TT.MM.JJJJ eingeben.")
                    else -> onNext(t, iso)
                }
            }) { Text(tr("Weiter")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

// --- Neues Mitglied ---

@Composable
fun AdmitScreen(client: AdminClient, errors: AdminErrors, onBack: () -> Unit, onDone: (Int, String) -> Unit) {
    val scope = rememberCoroutineScope()
    // Ein Schlüssel je Formular: erneutes Senden nimmt nicht doppelt auf
    // Eingaben überstehen Drehen und kurze Unterbrechungen (UX-Audit 31.10. A02)
    val key = rememberSaveable { UUID.randomUUID().toString() }
    var values by rememberSaveable {
        mutableStateOf(
            mapOf(
                "first_name" to "", "last_name" to "", "birth_date" to "", "gender" to "", "title" to "",
                "email" to "", "phone" to "", "street" to "", "postal_code" to "", "city" to "",
                "entry_date" to todayInput(), "name_suffix" to "",
            ),
        )
    }
    // Person oder Organisation (Firma, Verein, Behörde …, J8d)
    var organization by rememberSaveable { mutableStateOf(false) }
    var types by remember { mutableStateOf<List<MemberTypeItem>>(emptyList()) }
    var units by remember { mutableStateOf<List<DepartmentItem>>(emptyList()) }
    var typeId by rememberSaveable { mutableStateOf<Int?>(null) }
    val type = types.firstOrNull { it.id == typeId }
    var unitId by rememberSaveable { mutableStateOf<Int?>(null) }
    val unit = units.firstOrNull { it.id == unitId }
    var duplicates by remember { mutableStateOf<List<DuplicateItem>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val fields = rememberServerFields()
    LaunchedEffect(Unit) {
        try {
            types = client.memberTypes()
            units = runCatching { client.departments() }.getOrDefault(emptyList())
        } catch (e: ApiException) {
            error = fields.receive(e, errors)
        }
    }

    val saved = rememberFormDraft(values, typeId, unitId, busy = busy)

    fun admit(person: Int?) {
        val birth = parseGermanDate(values["birth_date"] ?: "")
        val entry = parseGermanDate(values["entry_date"] ?: "")!!
        val body = buildMap<String, Any?> {
            put("member_type", type!!.id)
            put("entry_date", entry)
            put("last_name", values["last_name"]!!.trim())
            if (organization) {
                put("kind", "organization")
                put("name_suffix", values["name_suffix"].orEmpty().trim())
                if (person != null) put("person", person)
            } else {
                // Name und Geburtsdatum gehen immer mit: bei einer gefundenen Person prüft der
                // Server damit den Treffer (die ID allein reicht nicht)
                put("first_name", values["first_name"]!!.trim())
                put("birth_date", birth)
                if (person != null) put("person", person) else put("gender", values["gender"])
                // Titel ergänzt der Server auch bei einer gefundenen Person, wenn sie noch keinen hat
                put("title", values["title"].orEmpty().trim())
            }
            for (k in listOf("email", "phone", "street", "postal_code", "city")) put(k, values[k]!!.trim())
            unit?.let { put("department_ids", kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive(it.id)))) }
        }
        scope.launch {
            busy = true
            try {
                val created = client.admit(obj(*body.toList().toTypedArray()), key)
                saved()
                onDone(created.id, "${created.name} aufgenommen")
            } catch (e: ApiException) {
                error = fields.receive(e, errors)
            }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        BackHead(enabled = !busy, onBack = onBack)
        Text(tr("Neues Mitglied"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            FilterChip(selected = !organization, enabled = !busy, onClick = { organization = false }, label = { Text(tr("Person")) })
            FilterChip(selected = organization, enabled = !busy, onClick = { organization = true }, label = { Text(tr("Organisation")) })
        }
        if (organization) {
            Text(tr("Firma, Verein, Behörde oder Stiftung. Rechtsform, Register und Ansprechpartner trägst du danach in der Akte ein."), style = MaterialTheme.typography.bodySmall)
        }
        val inputs = if (organization) {
            listOf("last_name", "name_suffix", "street", "postal_code", "city", "email", "phone")
        } else {
            listOf("first_name", "last_name", "birth_date", "street", "postal_code", "city", "email", "phone")
        }
        for (k in inputs) {
            ServerTextField(field = k, errors = fields, enabled = !busy, value = values[k] ?: "",
                onValueChange = { values = values + (k to it) },
                label = {
                    Text(
                        when {
                            k == "birth_date" -> tr("Geburtsdatum (freiwillig, TT.MM.JJJJ)")
                            organization && k == "last_name" -> tr("Name der Organisation")
                            k == "name_suffix" -> tr("Namenszusatz (optional)")
                            else -> FIELD_LABELS[k] ?: k
                        },
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = when (k) {
                        "email" -> KeyboardType.Email
                        "phone" -> KeyboardType.Phone
                        "postal_code", "birth_date" -> KeyboardType.Number
                        else -> KeyboardType.Text
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!organization) ChoicePicker(tr("Geschlecht"), GENDERS, values["gender"] ?: "", { genderLabel(it) }) { values = values + ("gender" to it) }
        if (!organization) TitleInput(values["title"] ?: "", enabled = !busy) { values = values + ("title" to it) }
        ChoicePicker(tr("Mitgliedsart"), types.map { it to it.name }, type, { it.name }, field = "member_type", errors = fields, enabled = !busy) { typeId = it?.id }
        if (units.isNotEmpty()) ChoicePicker(tr("Untereinheit (optional)"), listOf<DepartmentItem?>(null).map { it to "keine" } + units.map { it to it.label }, unit, { it?.label ?: "keine" }, field = "department_ids", errors = fields, enabled = !busy) { unitId = it?.id }
        ServerTextField(field = "entry_date", errors = fields, value = values["entry_date"] ?: "", onValueChange = { values = values + ("entry_date" to it) }, label = { Text(tr("Eintritt am")) }, enabled = !busy, singleLine = true, trailingIcon = { DatePickButton(values["entry_date"].orEmpty()) { values = values + ("entry_date" to it) } })
        Button(
            enabled = !busy,
            onClick = {
                val birth = parseGermanDate(values["birth_date"] ?: "")
                error = when {
                    organization && values["last_name"].isNullOrBlank() -> tr("Bitte den Namen der Organisation angeben.")
                    !organization && (values["first_name"].isNullOrBlank() || values["last_name"].isNullOrBlank()) -> tr("Bitte Vor- und Nachname angeben.")
                    !organization && !values["birth_date"].isNullOrBlank() && birth == null -> tr("Bitte das Geburtsdatum als TT.MM.JJJJ eingeben.")
                    listOf("street", "postal_code", "city").any { values[it].isNullOrBlank() } -> tr("Bitte die vollständige Anschrift angeben.")
                    type == null -> tr("Bitte eine Mitgliedsart wählen.")
                    parseGermanDate(values["entry_date"] ?: "") == null -> tr("Bitte das Eintrittsdatum als TT.MM.JJJJ eingeben.")
                    else -> null
                }
                if (error == null) {
                    // Erst nach möglichen Dubletten suchen (gleicher Name und Geburtstag bzw.
                    // bei Organisationen gleicher Name; ohne Geburtsdatum nur eigene Mitglieder)
                    scope.launch {
                        busy = true
                        try {
                            val found = if (organization) {
                                client.organizationDuplicates(values["last_name"]!!)
                            } else {
                                client.duplicates(values["last_name"]!!, values["first_name"]!!, birth ?: "")
                            }
                            if (found.isEmpty()) admit(null) else duplicates = found
                        } catch (e: ApiException) {
                            error = fields.receive(e, errors)
                        }
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tr("Aufnehmen")) }
    }

    duplicates?.let { found ->
        AlertDialog(
            onDismissRequest = { duplicates = null },
            title = { Text(if (organization) tr("Gibt es die Organisation schon?") else tr("Gibt es die Person schon?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    found.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(if (p.kind == ORGANIZATION) p.lastName else "${p.firstName} ${p.lastName}")
                                Text(
                                    when {
                                        p.kind == ORGANIZATION -> tr("Organisation")
                                        p.birthDate != null -> formatPlainDate(p.birthDate)
                                        else -> tr("ohne Geburtsdatum")
                                    } +
                                        if (p.alreadyMemberHere) tr(" · schon Mitglied hier") else "",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (!p.alreadyMemberHere) {
                                TextButton(onClick = {
                                    duplicates = null
                                    admit(p.id)
                                }) { Text(tr("Diese")) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    duplicates = null
                    admit(null)
                }) { Text(if (organization) tr("Neue Organisation anlegen") else tr("Neue Person anlegen")) }
            },
            dismissButton = { TextButton(onClick = { duplicates = null }) { Text(tr("Abbrechen")) } },
        )
    }
}

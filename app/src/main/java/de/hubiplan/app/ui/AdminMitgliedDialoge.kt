package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.DepartmentItem
import de.hubiplan.app.data.MemberDetail
import de.hubiplan.app.data.MemberTypeItem
import de.hubiplan.app.data.Preview
import de.hubiplan.app.tr
import de.hubiplan.app.logik.formatPlainDate
import de.hubiplan.app.logik.GENDERS
import de.hubiplan.app.logik.genderLabel
import de.hubiplan.app.logik.masterDataChanges
import de.hubiplan.app.logik.masterDataKeys
import de.hubiplan.app.logik.masterDataLabel
import de.hubiplan.app.logik.parseGermanDate

@Composable
internal fun ConfirmDialog(preview: Preview, onDismiss: () -> Unit, onConfirm: () -> Unit) {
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

@Composable
internal fun EditDialog(d: MemberDetail, saving: Boolean, saveError: String?, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    val before = remember(d) {
        mapOf(
            "first_name" to d.firstName,
            "last_name" to d.lastName,
            "birth_date" to (d.birthDate ?: ""),
            "gender" to d.gender,
            "title" to d.title,
            "club_number" to d.clubNumber,
            "email" to (d.contact?.email ?: ""),
            "phone" to (d.contact?.phone ?: ""),
            "street" to (d.contact?.street ?: ""),
            "postal_code" to (d.contact?.postalCode ?: ""),
            "city" to (d.contact?.city ?: ""),
            "country" to (d.contact?.country ?: ""),
        )
    }
    var values by remember(d) {
        mutableStateOf(before + ("birth_date" to formatPlainDate(d.birthDate)))
    }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Stammdaten und Kontakt")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                (error ?: saveError)?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                for (key in masterDataKeys(d.isOrganization)) {
                    OutlinedTextField(
                        value = values[key] ?: "",
                        onValueChange = { values = values + (key to it) },
                        label = { Text(masterDataLabel(key, d.isOrganization)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Next,
                            keyboardType = when (key) {
                                "email" -> KeyboardType.Email
                                "phone" -> KeyboardType.Phone
                                "postal_code" -> KeyboardType.Number
                                else -> KeyboardType.Text
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!d.isOrganization) {
                    Picker(tr("Geschlecht"), GENDERS, values["gender"] ?: "", { genderLabel(it) }) { values = values + ("gender" to it) }
                    TitleInput(values["title"] ?: "", enabled = !saving) { values = values + ("title" to it) }
                } else {
                    Text(tr("Rechtsform, Zusatz und Ansprechpartner im Browser ändern."), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(enabled = !saving, onClick = {
                error = null
                val changes = masterDataChanges(before, values)
                when {
                    changes == null -> error = tr("Bitte das Geburtsdatum als TT.MM.JJJJ eingeben.")
                    changes.isEmpty() -> onDismiss()
                    else -> onSave(changes)
                }
            }) { Text(tr("Speichern")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

/** Auswahl aus einer kurzen Liste (Wert, Beschriftung). */
@Composable
private fun <T> Picker(label: String, options: List<Pair<T, String>>, selected: T?, show: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth().dropdown(label, selected?.let(show) ?: tr("nichts gewählt"), open),
            ) {
                DropdownText(selected?.let(show) ?: tr("Bitte wählen"))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(text = { Text(text) }, onClick = {
                        open = false
                        onPick(value)
                    })
                }
            }
        }
    }
}

@Composable
private fun DateField(label: String, value: String, onChange: (String) -> Unit) {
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
internal fun ChangeTypeDialog(
    client: AdminClient,
    d: MemberDetail,
    errors: AdminErrors,
    onDismiss: () -> Unit,
    onNext: (MemberTypeItem, String) -> Unit,
) {
    var types by remember { mutableStateOf<List<MemberTypeItem>>(emptyList()) }
    var chosen by remember { mutableStateOf<MemberTypeItem?>(null) }
    var from by remember { mutableStateOf(todayText()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            types = client.memberTypes().filter { it.id != d.currentType?.memberType }
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Mitgliedsart wechseln")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(tr("Bisher: {x1}", "x1" to (d.currentType?.memberTypeName ?: tr("keine"))))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                Picker(tr("Neue Mitgliedsart"), types.map { it to it.name }, chosen, { it.name }) { chosen = it }
                DateField(tr("Ab"), from) { from = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                val iso = parseGermanDate(from)
                val type = chosen
                when {
                    type == null -> error = tr("Bitte eine Mitgliedsart wählen.")
                    iso == null -> error = tr("Bitte das Datum als TT.MM.JJJJ eingeben.")
                    else -> onNext(type, iso)
                }
            }) { Text(tr("Weiter")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

@Composable
internal fun MoveDialog(
    client: AdminClient,
    d: MemberDetail,
    errors: AdminErrors,
    onDismiss: () -> Unit,
    onNext: (DepartmentItem, String) -> Unit,
) {
    val currentIds = d.currentDepartments(today().toString()).map { it.department }.toSet()
    var units by remember { mutableStateOf<List<DepartmentItem>>(emptyList()) }
    var chosen by remember { mutableStateOf<DepartmentItem?>(null) }
    var from by remember { mutableStateOf(todayText()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            units = client.departments().filter { it.id !in currentIds }
        } catch (e: ApiException) {
            error = errors.message(e)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Untereinheit wechseln")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(tr("Bisher: ") + d.currentDepartments(today().toString()).joinToString(", ") { it.departmentName }.ifBlank { "keine" })
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                Picker(tr("Neu"), units.map { it to it.label }, chosen, { it.label }) { chosen = it }
                DateField(tr("Ab"), from) { from = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                val iso = parseGermanDate(from)
                val unit = chosen
                when {
                    unit == null -> error = tr("Bitte eine Untereinheit wählen.")
                    iso == null -> error = tr("Bitte das Datum als TT.MM.JJJJ eingeben.")
                    else -> onNext(unit, iso)
                }
            }) { Text(tr("Weiter")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

@Composable
internal fun ExitDialog(d: MemberDetail, onDismiss: () -> Unit, onNext: (String, String, String) -> Unit) {
    var date by remember { mutableStateOf(todayText()) }
    var reason by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Austritt von {name}", "name" to d.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                DateField(tr("Austritt zum"), date) { date = it }
                Picker(tr("Grund"), d.exitReasons.map { it.value to it.label }, reason, { v -> d.exitReasons.first { it.value == v }.label }) { reason = it }
                OutlinedTextField(value = note, onValueChange = { note = it.take(200) }, label = { Text(tr("Notiz (optional)")) }, keyboardOptions = FREITEXT, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                val iso = parseGermanDate(date)
                val r = reason
                when {
                    iso == null -> error = tr("Bitte das Datum als TT.MM.JJJJ eingeben.")
                    r == null -> error = tr("Bitte einen Grund wählen.")
                    else -> onNext(iso, r, note.trim())
                }
            }) { Text(tr("Weiter")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Abbrechen")) } },
    )
}

// --- Datenänderungen ---

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package de.hubiplan.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.PhotoState
import de.hubiplan.app.data.PortalAccess
import de.hubiplan.app.data.Profile
import de.hubiplan.app.photo.PhotoPrep
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import de.hubiplan.app.tr
import de.hubiplan.app.logik.changedFields
import de.hubiplan.app.logik.formatPlainDate
import de.hubiplan.app.logik.userText

/**
 * „Meine Daten“ unter „Ich“: ansehen, Änderung melden, Foto aufnehmen (wartet auf Freigabe).
 * Ausweis und Ergebnisse stehen eigens unter „Ich“ (Konzept app-ich).
 */
@Composable
fun ProfilePane(access: PortalAccess, main: Screen.Main, vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var profile by remember(access.id) { mutableStateOf<Profile?>(null) }
    var photo by remember(access.id) { mutableStateOf<PhotoState?>(null) }
    var image by remember(access.id) { mutableStateOf<Bitmap?>(null) }
    var error by remember(access.id) { mutableStateOf<String?>(null) }
    var notice by remember(access.id) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf(false) }
    // Ausgewähltes Foto vor dem Hochladen (Vorschau, drehen, Einwilligung)
    var draft by remember { mutableStateOf<Bitmap?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    // Eine laufende Aktion; Fehler beim Foto bleiben im Dialog (UX-Audit 31.10. A11)
    var sending by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    fun fail(e: ApiException) {
        if (e.status == 401) vm.deviceRevoked(e) else error = e.userText()
    }

    LaunchedEffect(access.id, reload, attempt) {
        val api = vm.api() ?: return@LaunchedEffect
        try {
            profile = api.profile(access.id)
            error = null
            val state = api.photo(access.id)
            photo = state
            val path = (state.pending ?: state.approved)?.url
            image = path?.let { p -> api.image(p)?.let { withContext(Dispatchers.Default) { de.hubiplan.app.data.SafeBitmap.decode(it, 1600) } } }
        } catch (e: ApiException) {
            fail(e)
        }
    }

    // Kamera: Foto in eine Datei im Cache, danach gleich wieder löschen
    // Pfad übersteht auch ein Beenden der App im Hintergrund, zufälliger Name (SEC-05)
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    fun load(uri: Uri) {
        scope.launch {
            draft = withContext(Dispatchers.IO) { runCatching { PhotoPrep.load(context, uri) }.getOrNull() }
            if (draft == null) error = tr("Das Bild ließ sich nicht öffnen.")
            cameraPath?.let { File(it).delete() }
            cameraPath = null
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = cameraPath?.let(::File)
        if (ok && file != null) {
            load(Uri.fromFile(file))
        } else {
            file?.delete()
            cameraPath = null
        }
    }
    fun startCamera() {
        val file = de.hubiplan.app.data.Kamerafotos.neu(context, "profil")
        cameraPath = file.absolutePath
        takePicture.launch(FileProvider.getUriForFile(context, "${context.packageName}.dateien", file))
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startCamera() else error = tr("Ohne Zugriff auf die Kamera bitte ein Bild aus der Galerie wählen.")
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) load(uri)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand),
        verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
    ) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
        ActionNotice(notice) { notice = null }
        val p = profile
        if (p == null) {
            if (error == null) Loading() else TextButton(onClick = { attempt++ }) { Text(tr("Erneut laden")) }
            return@Column
        }
        val organization = p.isOrganization
        Text(p.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        if (organization && access.isContact) {
            // Ansprechpartner: die Mitgliedschaft gehört der Organisation (J5)
            Text(
                tr("Angemeldet als Ansprechpartner: {name}", "name" to "${access.firstName} ${access.lastName}".trim()),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        val facts = buildList {
            p.memberType?.let { add(it) }
            if (p.departments.isNotEmpty()) add(p.departments.joinToString(", "))
            p.entryDate?.let { add(tr("Mitglied seit {x1}", "x1" to formatPlainDate(it))) }
            if (p.clubNumber.isNotBlank()) add(tr("Nr. {number}", "number" to p.clubNumber))
        }
        if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)

        // --- Foto ---
        Text(if (organization) tr("Logo") else tr("Foto"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
        val state = photo
        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.rand), verticalAlignment = Alignment.CenterVertically) {
            image?.let {
                Image(
                    it.asImageBitmap(),
                    contentDescription = if (organization) tr("Logo") else tr("Dein Foto"),
                    contentScale = if (organization) ContentScale.Fit else ContentScale.Crop,
                    modifier = if (organization) Modifier.width(135.dp).height(100.dp) else Modifier.width(105.dp).height(135.dp),
                )
            }
            Text(
                when {
                    organization && state?.pending != null -> tr("Neues Logo wartet auf Freigabe durch den Vorstand.")
                    organization && state?.approved != null -> tr("Dieses Logo steht im Mitgliedsausweis der Organisation.")
                    organization -> tr("Noch kein Logo. Es erscheint nach der Freigabe im Mitgliedsausweis.")
                    state?.pending != null -> tr("Neues Foto wartet auf Freigabe durch den Vorstand.")
                    state?.approved != null -> tr("Dieses Foto steht in deinem Mitgliedsausweis.")
                    else -> tr("Noch kein Foto. Es erscheint nach der Freigabe im Mitgliedsausweis.")
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
        }
        // Bei großer Schrift untereinander statt als dreizeiliger Knopf (AND-29)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Abstand.klein), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            OutlinedButton(onClick = {
                error = null
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    startCamera()
                } else {
                    cameraPermission.launch(Manifest.permission.CAMERA)
                }
            }) { Text(tr("Foto aufnehmen")) }
            OutlinedButton(onClick = {
                error = null
                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text(tr("Aus der Galerie")) }
        }
        if (state?.consentAt != null || state?.approved != null || state?.pending != null) {
            TextButton(onClick = { confirmDelete = true }) {
                Text(if (organization) tr("Logo löschen") else tr("Einwilligung widerrufen und Foto löschen"))
            }
        }

        HorizontalDivider()
        // --- Kontaktdaten ---
        Text(tr("Kontakt"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
        val c = p.contact
        if (c != null) {
            // Telefon und E-Mail antippbar wie in der Mitgliedsakte (UX-Audit 08.11. A-18)
            ContactRows(c)
            if (c.country.isNotBlank()) Text(c.country)
        }
        p.changeRequests.firstOrNull { it.status == "pending" }?.let {
            Text(tr("Deine Änderung wartet auf Bestätigung durch den Vorstand."), style = MaterialTheme.typography.bodySmall)
        }
        if (!editing) {
            OutlinedButton(onClick = { editing = true }) { Text(tr("Änderung melden")) }
        } else {
            ChangeForm(
                p,
                organization = organization,
                sending = sending,
                onCancel = { editing = false },
                onSend = { values, message ->
                    if (sending) return@ChangeForm
                    val api = vm.api() ?: return@ChangeForm
                    sending = true
                    notice = null
                    error = null
                    scope.launch {
                        try {
                            val waits = api.reportChange(access.id, values, message)
                            notice = if (waits) {
                                tr("Danke! Der Vorstand prüft die Änderung, du bekommst Bescheid.")
                            } else {
                                tr("Gespeichert.")
                            }
                            editing = false
                            reload++
                        } catch (e: ApiException) {
                            fail(e)
                        } finally {
                            sending = false
                        }
                    }
                },
            )
        }
        // Kündigung im Mitgliederbereich (wenn der Verein sie erlaubt)
        p.cancellation?.let { CancellationBlock(access, vm, it, onChanged = { reload++ }) }
    }

    draft?.let { bitmap ->
        PhotoUploadDialog(
            bitmap,
            organization = access.title,
            logo = profile?.isOrganization == true,
            sending = sending,
            error = photoError,
            onRotate = { draft = PhotoPrep.rotate(bitmap, 90) },
            onCancel = { draft = null; photoError = null },
            onUpload = {
                if (sending) return@PhotoUploadDialog
                val api = vm.api() ?: return@PhotoUploadDialog
                sending = true
                notice = null
                photoError = null
                scope.launch {
                    try {
                        val bytes = withContext(Dispatchers.Default) { PhotoPrep.jpeg(bitmap) }
                        photo = api.uploadPhoto(access.id, bytes)
                        notice = if (profile?.isOrganization == true) {
                            tr("Logo gesendet. Es erscheint, sobald der Vorstand es freigibt.")
                        } else {
                            tr("Foto gesendet. Es erscheint, sobald der Vorstand es freigibt.")
                        }
                        draft = null
                        reload++
                    } catch (e: ApiException) {
                        // Foto und Einwilligung bleiben; erneut senden geht direkt im Dialog
                        if (e.status == 401) {
                            draft = null
                            fail(e)
                        } else {
                            photoError = e.userText()
                        }
                    } finally {
                        sending = false
                    }
                }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (profile?.isOrganization == true) tr("Logo löschen?") else tr("Foto löschen?")) },
            text = {
                Text(
                    if (profile?.isOrganization == true) {
                        tr("Das Logo wird gelöscht, auch im Mitgliedsausweis.")
                    } else {
                        tr("Deine Einwilligung wird widerrufen und alle deine Fotos werden gelöscht, auch im Mitgliedsausweis.")
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    notice = null
                    val api = vm.api() ?: return@TextButton
                    scope.launch {
                        try {
                            photo = api.deletePhoto(access.id)
                            image = null
                            notice = if (profile?.isOrganization == true) tr("Logo gelöscht.") else tr("Foto gelöscht und Einwilligung widerrufen.")
                        } catch (e: ApiException) {
                            fail(e)
                        }
                    }
                }) { Text(tr("Löschen")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen")) } },
        )
    }
}

@Composable
private fun PhotoUploadDialog(
    bitmap: Bitmap,
    organization: String,
    logo: Boolean,
    sending: Boolean,
    error: String?,
    onRotate: () -> Unit,
    onCancel: () -> Unit,
    onUpload: () -> Unit,
) {
    // Logo einer Organisation: keine Einwilligung einer Person nötig (wie im Browser, J5)
    var consent by remember { mutableStateOf(logo) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (logo) tr("Logo senden") else tr("Foto senden")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                error?.let { Text(tr("Nicht gesendet: {it}", "it" to it), color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                if (sending) LinearProgressIndicator(Modifier.fillMaxWidth())
                Image(
                    bitmap.asImageBitmap(),
                    contentDescription = tr("Vorschau"),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                )
                TextButton(onClick = onRotate, enabled = !sending) { Text(tr("Drehen")) }
                if (!logo) LabeledCheckbox(
                    tr("Ich willige ein, dass {organization} dieses Foto für meinen Mitgliedsausweis und die Mitgliederverwaltung verwendet. Ich kann die Einwilligung jederzeit widerrufen.", "organization" to organization),
                    consent,
                    { consent = it },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = onUpload, enabled = consent && !sending) {
                Text(if (sending) tr("Wird gesendet …") else if (error != null) tr("Erneut senden") else tr("Senden"))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(tr("Abbrechen")) } },
    )
}

@Composable
private fun ChangeForm(
    profile: Profile,
    organization: Boolean,
    sending: Boolean,
    onCancel: () -> Unit,
    onSend: (Map<String, String>, String) -> Unit,
) {
    val c = profile.contact
    val start = mapOf(
        "email" to (c?.email ?: ""),
        "phone" to (c?.phone ?: ""),
        "street" to (c?.street ?: ""),
        "postal_code" to (c?.postalCode ?: ""),
        "city" to (c?.city ?: ""),
        "last_name" to profile.lastName,
    )
    val labels = listOf(
        "email" to tr("E-Mail"),
        "phone" to tr("Telefon"),
        "street" to tr("Straße und Hausnummer"),
        "postal_code" to tr("PLZ"),
        "city" to tr("Ort"),
        "last_name" to if (organization) tr("Name der Organisation") else tr("Nachname"),
    )
    // Eingaben überstehen Drehen und Reiterwechsel nicht mit remember allein (UX-Audit 31.10. A02)
    var values by rememberSaveable { mutableStateOf(start) }
    var message by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        labels.forEach { (key, label) ->
            OutlinedTextField(
                value = values[key] ?: "",
                onValueChange = { values = values + (key to it) },
                label = { Text(label) },
                singleLine = true,
                // passende Tastatur je Feld wie in der Verwaltung (AND-09)
                keyboardOptions = keyboardFor(key),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        OutlinedTextField(
            value = message,
            onValueChange = { message = it.take(500) },
            label = { Text(tr("Nachricht an den Verein (freiwillig)")) },
            keyboardOptions = FREITEXT,
            modifier = Modifier.fillMaxWidth(),
        )
        val changed = changedFields(start, values)
        // Zurück, Reiterwechsel und „Abbrechen“ fragen bei geänderten Angaben nach (AND-05)
        val leave = LocalFormLeaveGuard.current
        rememberFormDraft(values.toString(), message, busy = sending, retainOnDispose = false)
        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            Button(onClick = { onSend(changed, message) }, enabled = changed.isNotEmpty() && !sending) {
                Text(if (sending) tr("Wird gesendet …") else tr("Senden"))
            }
            TextButton(onClick = { if (leave == null) onCancel() else leave.request { onCancel() } }) { Text(tr("Abbrechen")) }
        }
    }
}

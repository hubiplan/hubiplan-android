package de.hubiplan.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.BookingDraft
import de.hubiplan.app.data.BookingItem
import de.hubiplan.app.data.DraftStore
import de.hubiplan.app.data.FinanceAccount
import de.hubiplan.app.data.FinanceCategory
import de.hubiplan.app.data.ReceiptDraft
import de.hubiplan.app.data.ReceiptStore
import de.hubiplan.app.photo.PhotoPrep
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import de.hubiplan.app.tr
import de.hubiplan.app.trn

// Verwaltung in der App, Schritt B4: Kasse mit Belegfoto

const val FINANCE_VIEW = "finance.view"
const val FINANCE_EDIT = "finance.edit"

/** Entwürfe senden: gesendete löschen, bei fehlendem Netz aufhören, sonst Fehler merken. */
suspend fun sendDrafts(client: AdminClient, store: DraftStore): Int {
    var sent = 0
    for (draft in store.list().filter { it.unitId == client.unitId }) {
        try {
            val jpeg = Base64.decode(draft.photo, Base64.NO_WRAP)
            client.book(draft, jpeg)
            store.delete(draft.key)
            sent++
        } catch (e: ApiException) {
            if (e.status == 0) break
            if (e.status == 401) throw e
            store.save(draft.copy(error = e.userText()))
        }
    }
    return sent
}

/** Kontostände, nicht gesendete Entwürfe und letzte Buchungen. */
@Composable
fun FinanceSection(
    client: AdminClient,
    canEdit: Boolean,
    store: DraftStore,
    receiptStore: ReceiptStore,
    errors: AdminErrors,
    reload: Int,
    onNew: () -> Unit,
    onReceipt: () -> Unit,
    onOpen: (Int) -> Unit,
    onChanged: OnChanged,
    merker: KassenMerker = remember { KassenMerker() },
) {
    val scope = rememberCoroutineScope()
    // Letzter Stand: Drehen lädt nicht neu, ohne Netz bleibt die Liste stehen
    val gemerkt = remember(client.unitId) { merker.fuer(client.accountKey, client.unitId) }
    var accounts by remember(client.unitId) { mutableStateOf(gemerkt?.accounts) }
    var bookings by remember(client.unitId) { mutableStateOf(gemerkt?.bookings ?: emptyList()) }
    var count by remember(client.unitId) { mutableIntStateOf(gemerkt?.count ?: 0) }
    var page by remember(client.unitId) { mutableIntStateOf(gemerkt?.page ?: 1) }
    var hasMore by remember(client.unitId) { mutableStateOf(gemerkt?.hasMore ?: false) }
    var withoutReceipt by remember(client.unitId) { mutableStateOf(gemerkt?.withoutReceipt ?: false) }
    var geladen by remember(client.unitId) { mutableStateOf(gemerkt?.geladen) }
    var offline by remember(client.unitId) { mutableStateOf(false) }
    var ohneStand by remember(client.unitId) { mutableStateOf(false) }
    val schonDa = remember(client.unitId) { booleanArrayOf(gemerkt?.frisch == true) }
    // Entwürfe lesen und entschlüsseln nicht im UI-Thread (Gesamtaudit 30.10., AND-P01)
    var drafts by remember(client.unitId) { mutableStateOf<List<BookingDraft>>(emptyList()) }
    var error by remember(client.unitId) { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    var receipts by remember(client.unitId) { mutableStateOf<List<ReceiptDraft>>(emptyList()) }
    var categories by remember(client.unitId) { mutableStateOf(gemerkt?.categories ?: emptyList()) }
    fun merken() {
        val konten = accounts ?: return
        val zeit = geladen ?: return
        merker.merken(KassenStand(client.accountKey, client.unitId, konten, categories, bookings, count, page, hasMore, withoutReceipt, zeit))
    }
    // Verlassen (anderer Reiter, Sperre, Unteransicht) lädt beim nächsten Öffnen neu; Drehen nicht
    val activity = LocalContext.current as? android.app.Activity
    DisposableEffect(client.unitId) {
        onDispose { if (activity?.isChangingConfigurations != true) merker.verlassen() }
    }
    // Korrigieren und Verwerfen mit Rückfrage (UX-Audit 31.10. A10)
    var fixDraft by remember { mutableStateOf<BookingDraft?>(null) }
    var discardDraft by remember { mutableStateOf<BookingDraft?>(null) }
    var fixReceipt by remember { mutableStateOf<ReceiptDraft?>(null) }
    var discardReceipt by remember { mutableStateOf<ReceiptDraft?>(null) }
    // Unlesbare Entwürfe und Quittungen (Schlüssel weg): zählen und melden (GA-F04)
    var unreadable by remember { mutableIntStateOf(0) }
    var discardUnreadable by remember { mutableStateOf(false) }
    suspend fun reloadDrafts() {
        drafts = withContext(Dispatchers.IO) { store.list().filter { it.unitId == client.unitId } }
        unreadable = withContext(Dispatchers.IO) {
            runCatching { store.unreadable().size + receiptStore.unreadable().size }.getOrDefault(0)
        }
    }
    suspend fun reloadReceipts() {
        receipts = withContext(Dispatchers.IO) { receiptStore.list().filter { it.unitId == client.unitId } }
    }
    var sendingReceipts by remember { mutableStateOf(false) }

    fun sendPendingReceipts() {
        scope.launch {
            sendingReceipts = true
            try {
                val sent = withContext(Dispatchers.IO) { sendReceipts(client, receiptStore) }
                if (sent > 0) {
                    onChanged(trn("1 Quittung abgeschlossen", "{n} Quittungen abgeschlossen", sent), null)
                    refresh++
                }
            } catch (e: ApiException) {
                error = errors.message(e)
            }
            reloadReceipts()
            sendingReceipts = false
        }
    }

    fun send() {
        scope.launch {
            sending = true
            try {
                val sent = withContext(Dispatchers.IO) { sendDrafts(client, store) }
                if (sent > 0) {
                    onChanged(trn("1 Entwurf gebucht", "{n} Entwürfe gebucht", sent), null)
                    refresh++
                }
            } catch (e: ApiException) {
                error = errors.message(e)
            }
            reloadDrafts()
            sending = false
        }
    }
    // Liegen Entwürfe da, beim Öffnen gleich versuchen
    LaunchedEffect(client.unitId) {
        reloadDrafts()
        reloadReceipts()
        if (drafts.isNotEmpty() && canEdit) send()
        if (receipts.isNotEmpty() && canEdit) sendPendingReceipts()
    }
    LaunchedEffect(client.unitId, reload, refresh, withoutReceipt) {
        if (schonDa[0]) {
            // Nach dem Drehen steht der eben geladene Stand schon da
            schonDa[0] = false
            return@LaunchedEffect
        }
        try {
            // Erst alles holen, dann zeigen: Schlägt es fehl, bleibt die bisherige Liste ganz stehen
            val konten = client.accounts()
            val kategorien = runCatching { client.categories() }.getOrDefault(categories)
            val first = client.bookings(1, withoutReceipt)
            accounts = konten
            categories = kategorien
            bookings = first.results
            count = first.count
            hasMore = first.next != null
            page = 1
            error = null
            offline = false
            ohneStand = false
            geladen = System.currentTimeMillis()
            merken()
            // Für die Buchung ohne Netz: Auswahl verschlüsselt beim Konto merken
            withContext(Dispatchers.IO) { store.saveChoices(client.unitId, de.hubiplan.app.data.BookingChoices(konten, kategorien)) }
        } catch (e: ApiException) {
            // Ohne Netz mit gemerkter Liste: neutraler Hinweis mit dem Stand statt Fehlertext
            if (e.network != null && accounts != null) {
                offline = true
                error = null
            } else if (e.network != null) {
                // Ohne Netz und ohne gemerkte Liste (z. B. nach einem Neustart der App)
                ohneStand = true
                error = null
            } else {
                error = errors.message(e)
            }
        }
    }

    if (discardUnreadable) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { discardUnreadable = false },
            title = { Text(tr("Unlesbare Vorgänge verwerfen?")) },
            text = {
                Text(
                    tr("Diese Vorgänge lassen sich auf diesem Gerät nicht mehr öffnen und wurden nie gesendet. Nach dem Verwerfen müssen sie neu erfasst werden."),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    discardUnreadable = false
                    scope.launch {
                        withContext(Dispatchers.IO) { store.discardUnreadable() + receiptStore.discardUnreadable() }
                        reloadDrafts()
                        reloadReceipts()
                    }
                }) { Text(tr("Verwerfen")) }
            },
            dismissButton = { TextButton(onClick = { discardUnreadable = false }) { Text(tr("Behalten")) } },
        )
    }

    fixDraft?.let { d ->
        BookingDraftFixDialog(d, accounts.orEmpty(), categories, onDismiss = { fixDraft = null }) { fixed ->
            fixDraft = null
            scope.launch {
                withContext(Dispatchers.IO) { store.save(fixed) }
                reloadDrafts()
                send()
            }
        }
    }
    discardDraft?.let { d ->
        DiscardDraftDialog(tr("Entwurf"), signed = false, onDismiss = { discardDraft = null }) {
            discardDraft = null
            store.delete(d.key)
            scope.launch { reloadDrafts() }
        }
    }
    fixReceipt?.let { d ->
        ReceiptDraftFixDialog(
            d,
            accounts.orEmpty().filter { it.kind == "cash" },
            categories,
            onDismiss = { fixReceipt = null },
        ) { fixed ->
            fixReceipt = null
            scope.launch {
                withContext(Dispatchers.IO) { receiptStore.save(fixed) }
                reloadReceipts()
                sendPendingReceipts()
            }
        }
    }
    discardReceipt?.let { d ->
        DiscardDraftDialog(tr("Quittung"), signed = true, onDismiss = { discardReceipt = null }) {
            discardReceipt = null
            receiptStore.delete(d.key)
            scope.launch { reloadReceipts() }
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = Abstand.rand, end = Abstand.klein, top = Abstand.klein), horizontalArrangement = Arrangement.spacedBy(Abstand.klein), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Kassenbuch"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading().weight(1f))
                TextButton(onClick = { refresh++ }) { Text(tr("Aktualisieren")) }
                if (canEdit) Button(onClick = onNew) { Text(tr("Neue Buchung")) }
            }
            if (canEdit) {
                Row(Modifier.fillMaxWidth().padding(horizontal = Abstand.klein), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = onReceipt) { Text(tr("Quittung mit Unterschrift")) }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true).padding(horizontal = Abstand.rand)) }
            if (offline) OfflineBanner(geladen, onRetry = { refresh++ })
            if (ohneStand) {
                Text(
                    tr("Ohne Netz ist das Kassenbuch nicht zu sehen. Neue Buchungen kannst du trotzdem erfassen; sie werden gesendet, sobald wieder Netz da ist."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.announce().padding(horizontal = Abstand.rand, vertical = Abstand.klein),
                )
            }
        }
        if (unreadable > 0) {
            item {
                Card(Modifier.fillMaxWidth().padding(Abstand.rand)) {
                    Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        Text(
                            if (unreadable == 1) tr("1 Vorgang ist nicht mehr lesbar") else tr("{unreadable} Vorgänge sind nicht mehr lesbar", "unreadable" to unreadable),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.asHeading().announce(urgent = true),
                        )
                        Text(
                            tr("Noch nicht gesendete Buchungen oder Quittungen lassen sich auf diesem Gerät nicht mehr öffnen, meist weil die Bildschirmsperre entfernt wurde. Sie bleiben gespeichert. Bitte prüfe in HUBIplan, was fehlt, und erfasse es dort neu."),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (canEdit) TextButton(onClick = { discardUnreadable = true }) { Text(tr("Unlesbare verwerfen …")) }
                    }
                }
            }
        }
        if (receipts.isNotEmpty()) {
            item {
                PendingReceipts(
                    receipts,
                    sendingReceipts,
                    onSend = { sendPendingReceipts() },
                    onFix = { fixReceipt = it },
                    onDiscard = { discardReceipt = it },
                )
            }
        }
        if (drafts.isNotEmpty()) {
            item {
                Card(Modifier.fillMaxWidth().padding(Abstand.rand)) {
                    Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        Text(tr("Noch nicht gesendet ({size})", "size" to drafts.size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.asHeading())
                        Text(tr("Liegen verschlüsselt auf diesem Gerät, bis sie gebucht sind."), style = MaterialTheme.typography.bodySmall)
                        drafts.forEach { d ->
                            Text("${formatPlainDate(d.date)} · ${formatMoney(d.amount)} · ${d.text}")
                            d.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.announce(urgent = true)) }
                            if (d.error != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                                    OutlinedButton(onClick = { fixDraft = d }) { Text(tr("Korrigieren")) }
                                    TextButton(onClick = { discardDraft = d }) { Text(tr("Verwerfen …")) }
                                }
                            }
                        }
                        if (sending) LinearProgressIndicator(Modifier.fillMaxWidth())
                        OutlinedButton(onClick = { send() }, enabled = !sending) { Text(tr("Jetzt senden")) }
                    }
                }
            }
        }
        val list = accounts
        if (list == null && error == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(Abstand.rand)) }
        list?.let { accs ->
            items(accs, key = { "konto-${it.id}" }) { a ->
                ListItem(
                    headlineContent = { Text(a.name) },
                    supportingContent = { Text(a.kindLabel) },
                    trailingContent = { Text(formatMoney(a.balance), style = MaterialTheme.typography.titleSmall) },
                )
            }
        }
        item {
            HorizontalDivider()
            Row(Modifier.padding(horizontal = Abstand.mittel, vertical = Abstand.eng), horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                FilterChip(selected = !withoutReceipt, onClick = { withoutReceipt = false }, label = { Text(tr("Letzte Buchungen")) })
                FilterChip(selected = withoutReceipt, onClick = { withoutReceipt = true }, label = { Text(tr("Ohne Beleg")) })
            }
            if (bookings.isEmpty() && list != null) Text(if (withoutReceipt) tr("Alle Buchungen haben einen Beleg.") else tr("Noch keine Buchungen."), Modifier.padding(Abstand.rand))
        }
        items(bookings, key = { "buchung-${it.id}" }) { b ->
            BookingRow(b) { onOpen(b.id) }
            HorizontalDivider()
        }
        if (hasMore) {
            item {
                TextButton(modifier = Modifier.padding(Abstand.klein), onClick = {
                    scope.launch {
                        try {
                            val next = client.bookings(page + 1, withoutReceipt)
                            bookings = bookings + next.results
                            hasMore = next.next != null
                            page++
                            merken()
                        } catch (e: ApiException) {
                            error = errors.message(e)
                        }
                    }
                }) { Text(tr("Weitere laden ({size} von {count})", "size" to bookings.size, "count" to count)) }
            }
        }
    }
}

@Composable
private fun BookingRow(b: BookingItem, onClick: () -> Unit) {
    val sign = when (b.kind) {
        "income" -> "+"
        "expense" -> "−"
        else -> ""
    }
    ListItem(
        overlineContent = { Text(tr("{date} · Nr. {number}", "date" to formatPlainDate(b.date), "number" to b.displayNumber)) },
        headlineContent = { Text(b.text.ifBlank { b.kindLabel }) },
        supportingContent = {
            Text(
                listOfNotNull(
                    b.categoryName,
                    b.counterparty.ifBlank { null },
                    if (b.kind == "transfer") "${b.accountName} → ${b.toAccountName ?: ""}" else b.accountName,
                    if (b.receipts.isEmpty()) tr("ohne Beleg") else null,
                ).joinToString(" · "),
            )
        },
        trailingContent = { Text(sign + formatMoney(b.amount)) },
        modifier = Modifier.openRow(onClick = onClick),
    )
}

/** Foto aufnehmen oder aus der Galerie: verkleinert und ohne EXIF (wie beim Mitgliederfoto). */
class PhotoPicker(val camera: () -> Unit, val gallery: () -> Unit)

@Composable
fun rememberPhotoPicker(onPhoto: (Bitmap) -> Unit, onError: (String) -> Unit): PhotoPicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    val cameraFile = cameraPath?.let(::File)
    fun load(uri: Uri) {
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { runCatching { PhotoPrep.load(context, uri) }.getOrNull() }
            cameraFile?.delete()
            cameraPath = null
            if (bitmap == null) onError(tr("Das Bild ließ sich nicht öffnen.")) else onPhoto(bitmap)
        }
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = cameraFile
        if (ok && file != null) load(Uri.fromFile(file)) else file?.delete()
    }
    fun startCamera() {
        val file = de.hubiplan.app.data.Kamerafotos.neu(context, "beleg")
        cameraPath = file.absolutePath
        AdminAway.allow()
        takePicture.launch(FileProvider.getUriForFile(context, "${context.packageName}.dateien", file))
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startCamera() else onError(tr("Ohne Zugriff auf die Kamera bitte ein Bild aus der Galerie wählen."))
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) load(uri) }
    return remember {
        PhotoPicker(
            camera = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    startCamera()
                } else {
                    permission.launch(Manifest.permission.CAMERA)
                }
            },
            gallery = {
                AdminAway.allow()
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
    }
}

/** Eine Buchung mit Belegen; Beleg nachreichen. */
@Composable
fun BookingScreen(client: AdminClient, id: Int, canEdit: Boolean, errors: AdminErrors, onBack: () -> Unit, onChanged: OnChanged) {
    val scope = rememberCoroutineScope()
    var booking by remember(id) { mutableStateOf<BookingItem?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember(id) { mutableStateOf(true) }
    var loadError by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(id, refresh) {
        loading = true
        loadError = null
        try {
            booking = client.booking(id)
            error = null
        } catch (e: ApiException) {
            loadError = errors.message(e)
        } finally { loading = false }
    }
    val picker = rememberPhotoPicker(onPhoto = { bitmap ->
        scope.launch {
            busy = true
            try {
                val jpeg = withContext(Dispatchers.Default) { PhotoPrep.jpeg(bitmap) }
                client.addReceipt(id, jpeg)
                onChanged(tr("Beleg hinzugefügt"), null)
                refresh++
            } catch (e: ApiException) {
                error = errors.message(e)
            }
            busy = false
        }
    }, onError = { error = it })

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        BackHead(onBack = onBack)
        if (booking == null) Text(tr("Buchung"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        if (busy || loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
        loadError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true))
            TextButton(onClick = { refresh++ }) { Text(tr("Erneut laden")) }
        }
        val b = booking ?: return@Column
        Text(b.text.ifBlank { b.kindLabel }, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        Text("${b.kindLabel} · ${formatMoney(b.amount)}", style = MaterialTheme.typography.titleMedium)
        Text(
            listOfNotNull(
                tr("Nr. {number}", "number" to b.displayNumber),
                formatPlainDate(b.date),
                b.categoryName,
                if (b.kind == "transfer") "${b.accountName} → ${b.toAccountName ?: ""}" else b.accountName,
                b.counterparty.ifBlank { null },
            ).joinToString(" · "),
        )
        Text(tr("Ändern oder stornieren bitte im Browser."), style = MaterialTheme.typography.bodySmall)
        if (b.receipts.isEmpty()) Text(tr("Noch kein Beleg."))
        b.receipts.forEach { r ->
            if (r.contentType.startsWith("image/")) {
                RemoteImage(r.id.toString(), { client.receipt(it.toInt()) }, r.name, Modifier.fillMaxWidth().heightIn(max = 480.dp))
            } else {
                Text(tr("{name} (im Browser ansehen)", "name" to r.name))
            }
        }
        if (canEdit) {
            Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                OutlinedButton(onClick = picker.camera, enabled = !busy) { Text(tr("Beleg fotografieren")) }
                OutlinedButton(onClick = picker.gallery, enabled = !busy) { Text(tr("Aus der Galerie")) }
            }
        }
    }
}

private val DAY_INPUT: DateTimeFormatter get() = DAY_INPUT_FORMAT

/** Neue Buchung mit Belegfoto. Ohne Netz bleibt sie als Entwurf auf dem Telefon. */
@Composable
fun BookingForm(
    client: AdminClient,
    unitName: String,
    store: DraftStore,
    errors: AdminErrors,
    onBack: () -> Unit,
    onDone: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Eingaben überstehen Drehen und kurze Unterbrechungen (UX-Audit 31.10. A02)
    val key = rememberSaveable { UUID.randomUUID().toString() }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    val context = LocalContext.current
    val attachments = remember(client.accountKey) { de.hubiplan.app.data.FormAttachments(context, client.accountKey) }
    var photoKey by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf("expense") }
    var amount by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(LocalDate.now().format(DAY_INPUT)) }
    var text by rememberSaveable { mutableStateOf("") }
    var counterparty by rememberSaveable { mutableStateOf("") }
    var accounts by remember { mutableStateOf<List<FinanceAccount>>(emptyList()) }
    var categories by remember { mutableStateOf<List<FinanceCategory>>(emptyList()) }
    var accountId by rememberSaveable { mutableStateOf<Int?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<Int?>(null) }
    val account = accounts.firstOrNull { it.id == accountId } ?: if (accountId == null) accounts.firstOrNull { it.kind == "cash" } ?: accounts.firstOrNull() else null
    val category = categoriesFor(categories, kind).firstOrNull { it.id == categoryId }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val fields = rememberServerFields()
    // Ohne Netz: mit der zuletzt geladenen Auswahl erfassen, die Buchung bleibt als Entwurf liegen
    var offline by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            val konten = client.accounts()
            val kategorien = client.categories()
            accounts = konten
            categories = kategorien
            offline = false
            // Meist die Barkasse
            // Automatische Vorgabe nur auflösen, gespeicherte IDs niemals überschreiben.
            withContext(Dispatchers.IO) { store.saveChoices(client.unitId, de.hubiplan.app.data.BookingChoices(konten, kategorien)) }
        } catch (e: ApiException) {
            val gemerkt = if (e.status == 0) withContext(Dispatchers.IO) { store.choices(client.unitId) } else null
            if (gemerkt != null && gemerkt.accounts.isNotEmpty()) {
                accounts = gemerkt.accounts
                categories = gemerkt.categories
                offline = true
            } else {
                error = fields.receive(e, errors)
            }
        }
    }
    LaunchedEffect(photoKey) {
        val ref = photoKey ?: return@LaunchedEffect
        if (photo != null) return@LaunchedEffect
        try {
            photo = withContext(Dispatchers.IO) {
                val bytes = attachments.read(ref)
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw java.io.IOException("Bilddaten")
            }
        } catch (_: java.io.IOException) { error = tr("Das Belegfoto konnte nicht wiederhergestellt werden. Bitte erneut auswählen.") }
        catch (_: java.security.GeneralSecurityException) { error = tr("Das Belegfoto konnte nicht wiederhergestellt werden. Bitte erneut auswählen.") }
    }
    val saved = rememberFormDraft(kind, amount, date, text, counterparty, accountId, categoryId, photoKey, busy = busy,
        onDiscard = { photoKey?.let(attachments::delete) })
    val picker = rememberPhotoPicker(onPhoto = { bitmap ->
        scope.launch {
            busy = true
            try {
                val ref = UUID.randomUUID().toString()
                withContext(Dispatchers.IO) { attachments.write(ref, PhotoPrep.jpeg(bitmap)); photoKey?.let(attachments::delete) }
                photo = bitmap
                photoKey = ref
            } catch (_: java.io.IOException) { error = tr("Das Belegfoto konnte nicht gesichert werden. Bitte erneut versuchen.") }
            catch (_: java.security.GeneralSecurityException) { error = tr("Das Belegfoto konnte nicht gesichert werden. Bitte erneut versuchen.") }
            finally { busy = false }
        }
    }, onError = { error = it })
    val amountValue = parseAmount(amount)
    val dateValue = parseGermanDate(date)
    val kindCategories = categoriesFor(categories, kind)
    val ready = photo != null && amountValue != null && dateValue != null && account != null && text.isNotBlank() &&
        (kindCategories.isEmpty() || category != null)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        BackHead(enabled = !busy, onBack = onBack)
        Text(tr("Neue Buchung"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        Text(
            if (offline) tr("Ohne Netz: Die Buchung wird als Entwurf gespeichert und später gesendet.")
            else tr("Wird sofort gebucht, nur mit Belegfoto. Ändern und Storno im Browser."),
            style = MaterialTheme.typography.bodySmall,
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
        photo?.let { Image(it.asImageBitmap(), contentDescription = tr("Beleg"), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) }
        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            Button(onClick = picker.camera, enabled = !busy) { Text(if (photo == null) tr("Beleg fotografieren") else tr("Neu fotografieren")) }
            OutlinedButton(onClick = picker.gallery, enabled = !busy) { Text(tr("Aus der Galerie")) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            FilterChip(enabled = !busy, selected = kind == "expense", onClick = { kind = "expense"; categoryId = null }, label = { Text(tr("Ausgabe")) })
            FilterChip(enabled = !busy, selected = kind == "income", onClick = { kind = "income"; categoryId = null }, label = { Text(tr("Einnahme")) })
        }
        ServerTextField(field = "amount", errors = fields, enabled = !busy, value = amount,
            onValueChange = { amount = it },
            label = { Text(tr("Betrag in €")) },
            singleLine = true,
            isError = amount.isNotBlank() && amountValue == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        ServerTextField(field = "date", errors = fields, enabled = !busy, value = date,
            onValueChange = { date = it },
            label = { Text(tr("Datum (TT.MM.JJJJ)")) },
            singleLine = true,
            isError = dateValue == null,
            trailingIcon = { if (!busy) DatePickButton(date) { date = it } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        ServerTextField(field = "text", errors = fields, enabled = !busy, value = text, onValueChange = { text = it.take(200) }, label = { Text(tr("Buchungstext")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        ServerTextField(field = "counterparty", errors = fields, enabled = !busy, value = counterparty,
            onValueChange = { counterparty = it.take(200) },
            label = { Text(if (kind == "expense") tr("Empfänger (optional)") else tr("Zahler (optional)")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ChoicePicker(tr("Konto"), accounts.map { it to it.name }, account, { it.name }, field = "account", errors = fields, enabled = !busy) { accountId = it?.id }
        if (kindCategories.isNotEmpty()) ChoicePicker(tr("Kategorie"), kindCategories.map { it to it.name }, category, { it.name }, field = "category", errors = fields, enabled = !busy) { categoryId = it?.id }
        Button(
            enabled = ready && !busy,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val bitmap = photo ?: return@Button
                val acc = account ?: return@Button
                scope.launch {
                    busy = true
                    val jpeg = withContext(Dispatchers.Default) { PhotoPrep.jpeg(bitmap) }
                    val draft = BookingDraft(
                        key = key,
                        unitId = client.unitId,
                        unitName = unitName,
                        date = dateValue!!,
                        kind = kind,
                        amount = amountValue!!,
                        account = acc.id,
                        accountName = acc.name,
                        category = category?.id,
                        categoryName = category?.name.orEmpty(),
                        text = text.trim(),
                        counterparty = counterparty.trim(),
                        photo = Base64.encodeToString(jpeg, Base64.NO_WRAP),
                    )
                    // Erst dauerhaft als Entwurf sichern, dann senden (Audit 31.10., R-CL-01):
                    // bricht die App mitten im Aufruf ab, geht die Buchung nicht verloren; der
                    // Idempotency-Key verhindert doppeltes Buchen beim späteren Senden.
                    val persisted = runCatching { withContext(Dispatchers.IO) { store.save(draft) } }.isSuccess
                    try {
                        val booked = client.book(draft, jpeg)
                        withContext(Dispatchers.IO) { store.delete(key) }
                        saved()
                        photoKey?.let(attachments::delete)
                        onDone(tr("Gebucht als Nr. {displayNumber}", "displayNumber" to booked.displayNumber))
                    } catch (e: ApiException) {
                        if (e.status == 0) {
                            // Ohne Netz: verschlüsselt aufheben, später senden
                            if (!persisted) withContext(Dispatchers.IO) { store.save(draft) }
                            saved()
                            photoKey?.let(attachments::delete)
                            onDone(tr("Ohne Verbindung: als Entwurf gespeichert, wird später gesendet"))
                        } else {
                            // Abgelehnt: Entwurf wieder entfernen, die Eingaben stehen noch im Formular
                            withContext(Dispatchers.IO) { store.delete(key) }
                            error = fields.receive(e, errors)
                        }
                    }
                    busy = false
                }
            },
        ) { Text(tr("Buchen")) }
    }
}

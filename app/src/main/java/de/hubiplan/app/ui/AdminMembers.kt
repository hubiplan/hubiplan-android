package de.hubiplan.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.MemberRow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import de.hubiplan.app.tr
import de.hubiplan.app.logik.DAY_INPUT_FORMAT
import de.hubiplan.app.logik.userText


/** Nach einer Änderung: Hinweis mit „Rückgängig“ zeigen. */
typealias OnChanged = (text: String, changeSet: String?) -> Unit

/** Fehler der Verwaltung: 401 heißt gesperrt (neu entsperren/freischalten). */
class AdminErrors(val onLocked: () -> Unit) {
    fun message(e: ApiException): String {
        if (e.status == 401) onLocked()
        // Nutzersprache statt Rohtext, auch bei Zeitüberschreitung (UX-Audit 08.11. A-03)
        return e.userText()
    }
}

internal fun today(): LocalDate = LocalDate.now()
private val INPUT_DATE: DateTimeFormatter get() = DAY_INPUT_FORMAT
internal fun todayText(): String = today().format(INPUT_DATE)

@Composable
fun RemoteImage(
    path: String?,
    load: suspend (String) -> ByteArray?,
    description: String,
    modifier: Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    var bitmap by remember(path) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(path) {
        bitmap = path?.let { p ->
            load(p)?.let { bytes -> withContext(Dispatchers.Default) { de.hubiplan.app.data.SafeBitmap.decode(bytes, 1600) } }
        }
    }
    bitmap?.let { Image(it.asImageBitmap(), contentDescription = description, contentScale = contentScale, modifier = modifier) }
}

// --- Mitgliederliste ---

/** Filter der Liste: Wert für `typ` und Beschriftung. */
private val MEMBER_KINDS: List<Pair<String, String>>
    get() = listOf("" to tr("Alle"), "person" to tr("Personen"), "organisation" to tr("Organisationen"))

@Composable
fun MemberList(
    client: AdminClient,
    errors: AdminErrors,
    onAdmit: (() -> Unit)?,
    initialSearch: String = "",
    onSearch: (String) -> Unit = {},
    reload: Int = 0,
    onOpen: (Int) -> Unit,
) {
    // Suchbegriff bleibt nach dem Öffnen einer Akte erhalten (UX-Audit 31.10. A02)
    var search by remember { mutableStateOf(initialSearch) }
    var former by remember { mutableStateOf(false) }
    // Personen, Organisationen oder alle (J7)
    var kind by rememberSaveable { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<MemberRow>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var count by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    // Aktualisieren (Zug-Geste) beginnt wieder bei Seite 1 (UX-Audit 08.11. A-02)
    var refresh by remember { mutableIntStateOf(0) }
    val firstReload = remember { reload }
    LaunchedEffect(reload) {
        if (reload == firstReload) return@LaunchedEffect
        page = 1
        refresh++
    }
    LaunchedEffect(search, former, kind, page, refresh) {
        if (page == 1) delay(300) // erst nach einer kurzen Tipp-Pause suchen
        loading = true
        try {
            val result = client.members(search, page, if (former) "ehemalig" else "aktiv", kind)
            rows = if (page == 1) result.results else rows + result.results
            hasMore = result.next != null
            count = result.count
            error = null
        } catch (e: ApiException) {
            error = errors.message(e)
        }
        loading = false
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = {
                search = it
                onSearch(it)
                page = 1
            },
            label = { Text(tr("Suchen (Name, Nummer, E-Mail)")) },
            singleLine = true,
            keyboardOptions = SUCHE, keyboardActions = sucheFertig(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Abstand.rand, vertical = Abstand.klein),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Abstand.rand),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(if (loading && page == 1) tr("Lädt …") else "$count gefunden", style = MaterialTheme.typography.bodySmall)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.toggleable(value = former, role = Role.Switch, onValueChange = {
                    former = it
                    page = 1
                }),
            ) {
                Text(tr("Ehemalige"), style = MaterialTheme.typography.bodySmall)
                Switch(checked = former, onCheckedChange = null, modifier = Modifier.padding(start = Abstand.klein))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Abstand.rand),
            horizontalArrangement = Arrangement.spacedBy(Abstand.klein),
        ) {
            for ((value, label) in MEMBER_KINDS) {
                FilterChip(selected = kind == value, onClick = {
                    kind = value
                    page = 1
                }, label = { Text(label) })
            }
        }
        onAdmit?.let { admit ->
            TextButton(onClick = admit, modifier = Modifier.padding(horizontal = Abstand.klein)) { Text(tr("+ Neues Mitglied")) }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true).padding(Abstand.rand)) }
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows, key = { it.id }) { row ->
                ListItem(
                    overlineContent = if (row.isOrganization) ({ Text(tr("Organisation")) }) else null,
                    headlineContent = { Text(row.listName) },
                    supportingContent = {
                        Text(listOfNotNull(row.memberType, row.departments.joinToString(", ").ifBlank { null }, row.city.ifBlank { null }).joinToString(" · "))
                    },
                    modifier = Modifier.openRow { onOpen(row.id) },
                )
                HorizontalDivider()
            }
            if (hasMore) {
                item {
                    TextButton(onClick = { page += 1 }, enabled = !loading, modifier = Modifier.padding(Abstand.rand)) { Text(tr("Weitere laden")) }
                }
            }
        }
    }
}

// --- Mitgliedsakte ---

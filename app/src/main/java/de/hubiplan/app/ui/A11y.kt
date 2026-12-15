package de.hubiplan.app.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import de.hubiplan.app.tr
import de.hubiplan.app.logik.mailVerweis
import de.hubiplan.app.logik.DAY_INPUT_FORMAT
import de.hubiplan.app.logik.parseGermanDate
import de.hubiplan.app.logik.parseTime

// Bausteine für TalkBack und Schalterbedienung (Barrierefreiheit 30.10.2026, A-01 bis A-04).

/** Markiert einen Text als Überschrift: TalkBack kann von Abschnitt zu Abschnitt springen. */
fun Modifier.asHeading(): Modifier = semantics { heading() }

/**
 * Aufklapp-Auswahl („Wert ▾“): TalkBack liest „Beschriftung: Wert, Auswahlliste,
 * zugeklappt“ statt des Pfeilzeichens (A-07).
 */
fun Modifier.dropdown(label: String, value: String, open: Boolean): Modifier = semantics {
    contentDescription = if (label.isBlank()) value else "$label: $value"
    stateDescription = if (open) tr("aufgeklappt") else tr("zugeklappt")
    role = Role.DropdownList
}

/** Erfolg als einzelne höfliche Live-Region, ohne den Bedienfokus zu versetzen. */
@Composable
fun StatusNotice(text: String, modifier: Modifier = Modifier) {
    Text(text, color = MaterialTheme.colorScheme.primary, modifier = modifier.announce())
}

/** Statusmeldung, die TalkBack von selbst vorliest (Fehler dringlicher als Hinweise). */
fun Modifier.announce(urgent: Boolean = false): Modifier =
    semantics { liveRegion = if (urgent) LiveRegionMode.Assertive else LiveRegionMode.Polite }

/**
 * Schalter mit Beschriftung: Die ganze Zeile ist ein Bedienelement. TalkBack liest
 * „Beschriftung, Schalter, ein/aus“ statt eines namenlosen Schalters.
 */
@Composable
fun LabeledSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, Modifier.weight(1f).padding(end = Abstand.mittel))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Häkchen mit Beschriftung; der ganze Text ist antippbar und Name des Häkchens. */
@Composable
fun LabeledCheckbox(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: TextStyle? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(end = Abstand.mittel))
        Text(label, style = style ?: MaterialTheme.typography.bodyLarge)
    }
}

/**
 * Auswahlknopf mit Beschriftung: die ganze Zeile ist antippbar und mindestens 48 dp hoch
 * (UX-Audit 16.11. AND-14). Für Abstimmung, Sprache und Umfragen.
 */
@Composable
fun LabeledRadio(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.padding(end = Abstand.mittel))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * Antippbare Listenzeile: TalkBack sagt „Schaltfläche“ und „Zum Öffnen doppeltippen“ bzw. die
 * genannte Aktion statt nur „Zum Aktivieren doppeltippen“ (UX-Audit 05.11. A-05).
 */
fun Modifier.openRow(label: String = tr("Öffnen"), onClick: () -> Unit): Modifier =
    clickable(onClickLabel = label, role = Role.Button, onClick = onClick)

/**
 * Telefon, E-Mail und Anschrift eines Mitglieds als eigene Zeilen mit Symbol und benannter
 * Aktion („Anrufen“, „E-Mail schreiben“, „In Karten öffnen“), mindestens 56 dp hoch (A-05).
 */
@Composable
fun ContactRows(contact: de.hubiplan.app.data.Contact) {
    val context = LocalContext.current
    fun start(intent: Intent) = runCatching { context.startActivity(intent) }
    if (contact.phone.isNotBlank()) {
        ListItem(
            leadingContent = { Icon(Icons.Filled.Call, contentDescription = null) },
            headlineContent = { Text(contact.phone) },
            overlineContent = { Text(tr("Telefon")) },
            modifier = Modifier.openRow(tr("Anrufen")) { start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone}"))) },
        )
    }
    if (contact.email.isNotBlank()) {
        ListItem(
            leadingContent = { Icon(Icons.Filled.Email, contentDescription = null) },
            headlineContent = { Text(contact.email) },
            overlineContent = { Text(tr("E-Mail")) },
            modifier = Modifier.openRow(tr("E-Mail schreiben")) { start(Intent(Intent.ACTION_SENDTO, Uri.parse(mailVerweis(contact.email)))) },
        )
    }
    val address = listOf(contact.street, "${contact.postalCode} ${contact.city}".trim()).filter { it.isNotBlank() }.joinToString(", ")
    if (address.isNotBlank()) {
        ListItem(
            leadingContent = { Icon(Icons.Filled.Place, contentDescription = null) },
            headlineContent = { Text(address) },
            overlineContent = { Text(tr("Anschrift")) },
            modifier = Modifier.openRow(tr("In Karten öffnen")) {
                start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address))))
            },
        )
    }
}

/** „TT.MM.JJJJ“ (auf Englisch „TT/MM/JJJJ“) aus Tag, Monat (1–12) und Jahr. */
fun germanDate(year: Int, month: Int, day: Int): String =
    java.time.LocalDate.of(year, month, day).format(DAY_INPUT_FORMAT)

/**
 * Knopf am Datumsfeld: öffnet den Kalender des Systems (A-05). Die Eingabe per Tastatur
 * bleibt; der Kalender erspart das genaue Tippen (Zittern, Sprachsteuerung).
 */
@Composable
fun DatePickButton(value: String, onPick: (String) -> Unit) {
    val context = LocalContext.current
    IconButton(onClick = {
        val current = parseGermanDate(value)?.let(java.time.LocalDate::parse) ?: java.time.LocalDate.now()
        DatePickerDialog(
            context,
            { _, y, m, d -> onPick(germanDate(y, m + 1, d)) },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
        ).show()
    }) {
        Icon(strichsymbol(Strich.TERMINE), contentDescription = tr("Datum im Kalender wählen"))
    }
}

/** Knopf am Zeitfeld: öffnet die Uhrzeitauswahl des Systems (24 Stunden). */
@Composable
fun TimePickButton(value: String, onPick: (String) -> Unit) {
    val context = LocalContext.current
    IconButton(onClick = {
        val current = parseTime(value) ?: java.time.LocalTime.of(19, 0)
        TimePickerDialog(
            context,
            { _, h, min -> onPick("%02d:%02d".format(h, min)) },
            current.hour,
            current.minute,
            true,
        ).show()
    }) {
        Icon(strichsymbol(Strich.UHR), contentDescription = tr("Uhrzeit auswählen"))
    }
}

/**
 * Beschriftung einer Aufklapp-Auswahl: Wert und Material-Pfeil statt des Zeichens „▾“
 * (UX-Audit 08.11. A-07). Der Pfeil hat keine eigene Ansage; die Rolle kommt von [dropdown].
 */
@Composable
fun DropdownText(
    text: String,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    showArrow: Boolean = true,
    /** Im Kopf: lange Namen kleiner auf zwei Zeilen statt abgeschnitten ([KopfName]) */
    kopf: Boolean = false,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (kopf) {
            KopfName(text, color = color, modifier = Modifier.weight(1f, fill = false))
        } else {
            Text(text, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        }
        if (showArrow) {
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = color.takeOrElse { LocalContentColor.current })
        }
    }
}

/** Häkchen vor gewählten Menüeinträgen; nicht gewählte behalten den Platz (A-07). */
@Composable
fun MenuCheck(on: Boolean) {
    if (on) Icon(Icons.Filled.Check, contentDescription = null) else Spacer(Modifier.size(24.dp))
}

/**
 * Autofill-Hinweis für Passwortmanager (Google, Bitwarden, …): Anmeldefelder werden zum
 * Ausfüllen angeboten und gespeichert (UX-Audit 08.11. A-05).
 */
fun Modifier.autofill(type: ContentType): Modifier = semantics { contentType = type }

/**
 * Vereinsname im Kopf. Passt er nicht in eine Zeile, steht er erst etwas kleiner und, wenn das
 * nicht reicht, kleiner auf höchstens zwei Zeilen, statt mit „…“ abgeschnitten zu werden. Kurze
 * Namen bleiben unverändert (wie im Browser und in der iOS-App). Kürzer geht es mit dem
 * Kurznamen der Einheit (`club_display_name`), den der Verein in HUBIplan pflegt.
 */
@Composable
fun KopfName(text: String, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    // 0 = wie immer, 1 = kleiner in einer Zeile, 2 = kleiner auf zwei Zeilen
    var stufe by remember(text) { mutableIntStateOf(0) }
    when (stufe) {
        2 -> Text(
            text,
            color = color,
            style = MaterialTheme.typography.titleMedium.copy(lineHeight = 20.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        else -> Text(
            text,
            color = color,
            style = if (stufe == 1) MaterialTheme.typography.titleMedium else LocalTextStyle.current,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
            onTextLayout = { if (it.hasVisualOverflow) stufe += 1 },
        )
    }
}

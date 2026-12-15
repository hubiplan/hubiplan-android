package de.hubiplan.app.logik

import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import de.hubiplan.app.Texte
import de.hubiplan.app.tr

// Formate je Sprache der App (britisches Englisch); als Getter, damit ein
// Sprachwechsel sofort gilt
private val english: Boolean get() = Texte.sprache == "en"
private val DAY: DateTimeFormatter
    get() = if (english) {
        DateTimeFormatter.ofPattern("EEE d MMMM yyyy", Locale.UK)
    } else {
        DateTimeFormatter.ofPattern("EE, d. MMMM yyyy", Locale.GERMAN)
    }
private val SHORT_DAY: DateTimeFormatter
    get() = if (english) DateTimeFormatter.ofPattern("EEE d/M", Locale.UK) else DateTimeFormatter.ofPattern("EE, d.M.", Locale.GERMAN)
private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN)
private val UHR: String get() = if (english) "" else " Uhr"

private fun local(iso: String, zone: ZoneId): java.time.ZonedDateTime =
    OffsetDateTime.parse(iso).atZoneSameInstant(zone)

/**
 * Zeitzone, in der HUBIplan Kalendertage führt. Ganztägige Termine sind Kalendertage ohne
 * Zeitzone: Sie stehen überall am selben Datum wie in der Verwaltung (UX-Audit 16.11. AND-27).
 */
internal val CALENDAR_ZONE: ZoneId = ZoneId.of("Europe/Berlin")

/** Zusatz hinter Uhrzeiten, wenn das Gerät in einer anderen Zeitzone steht als der Kalender. */
internal fun deviceTimeNote(iso: String, zone: ZoneId): String {
    val at = OffsetDateTime.parse(iso).toInstant()
    return if (zone.rules.getOffset(at) == CALENDAR_ZONE.rules.getOffset(at)) "" else " " + tr("(Zeit an deinem Gerät)")
}

/**
 * Monat eines Termins als Zwischenüberschrift der Terminliste: „November 2026“. Ganztägige
 * Termine zählen nach dem Kalendertag der Verwaltung. Leer, wenn das Datum nicht lesbar ist.
 */
fun monatTitel(start: String, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault(), english: Boolean = Texte.sprache == "en"): String {
    val tag = runCatching { local(start, if (allDay) CALENDAR_ZONE else zone) }.getOrNull() ?: return ""
    return tag.format(DateTimeFormatter.ofPattern("LLLL yyyy", if (english) Locale.UK else Locale.GERMAN))
}

/** „Fr, 14. November 2026, 19:00 – 22:00 Uhr“ bzw. ganztägig nur Datum. */
fun formatWhen(start: String, end: String, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
    if (allDay) {
        // Ganztägig: Ende ist der letzte Tag 0:00; der Tag gilt unabhängig vom Gerät
        val s = local(start, CALENDAR_ZONE)
        val e = local(end, CALENDAR_ZONE)
        return if (s.toLocalDate() == e.toLocalDate()) s.format(DAY) else "${s.format(SHORT_DAY)} – ${e.format(DAY)}"
    }
    val s = local(start, zone)
    val e = local(end, zone)
    val note = deviceTimeNote(start, zone)
    return if (s.toLocalDate() == e.toLocalDate()) {
        "${s.format(DAY)}, ${s.format(TIME)} – ${e.format(TIME)}$UHR$note"
    } else {
        "${s.format(SHORT_DAY)} ${s.format(TIME)} – ${e.format(SHORT_DAY)} ${e.format(TIME)}$UHR$note"
    }
}

/**
 * Zeitpunkt (Millisekunden) in der Sprache der App, nicht des Systems (UX-Audit 08.11. A-16):
 * „8. Nov. 2026, 21:08 Uhr“ bzw. „8 Nov 2026, 21:08“.
 */
fun formatStamp(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val fmt = if (english) {
        DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.UK)
    } else {
        DateTimeFormatter.ofPattern("d. MMM yyyy, HH:mm", Locale.GERMAN)
    }
    return java.time.Instant.ofEpochMilli(millis).atZone(zone).format(fmt) + UHR
}

/** Uhrzeit eines Stands: heute nur „14:32 Uhr“, sonst mit Datum wie [formatStamp] (A-02, A-03). */
fun formatSince(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
    val at = java.time.Instant.ofEpochMilli(millis).atZone(zone)
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return if (at.toLocalDate() == today) at.format(TIME) + UHR else formatStamp(millis, zone)
}

/** „Sa, 6. Dezember 2026, 18:00 Uhr“ bzw. „Sat 6 December 2026, 18:00“. */
fun formatDayTime(iso: String?, zone: ZoneId = ZoneId.systemDefault()): String =
    iso?.let { runCatching { local(it, zone).let { t -> "${t.format(DAY)}, ${t.format(TIME)}$UHR" } }.getOrNull() } ?: ""

fun formatDate(iso: String?, zone: ZoneId = ZoneId.systemDefault()): String =
    iso?.let { runCatching { local(it, zone).format(DAY) }.getOrNull() } ?: ""

fun recipientTotal(counts: Map<String, Int>): Int =
    listOf("app", "mail", "portal", "letter").sumOf { counts[it] ?: 0 }

/** Empfängerzahl in Worten: „43 Mitglieder, davon 31 per App, 12 per E-Mail“. */
fun recipientSummary(counts: Map<String, Int>): String {
    val app = counts["app"] ?: 0
    val mail = counts["mail"] ?: 0
    val portal = counts["portal"] ?: 0
    val total = recipientTotal(counts)
    val parts = buildList {
        if (app > 0) add(tr("{app} per App", "app" to app))
        if (mail > 0) add(tr("{mail} per E-Mail", "mail" to mail))
        if (portal > 0) add(tr("{portal} nur im Mitgliederbereich", "portal" to portal))
    }
    val who = if (total == 1) tr("1 Mitglied") else "$total Mitglieder"
    return if (parts.isEmpty()) tr("geht an niemanden") else tr("geht an {who}, davon {parts}", "who" to who, "parts" to parts.joinToString(", "))
}

/** Nur geänderte Felder melden (Leerzeichen am Rand zählen nicht). */
fun changedFields(before: Map<String, String>, after: Map<String, String>): Map<String, String> =
    after.mapValues { it.value.trim() }.filter { (k, v) -> v != (before[k] ?: "").trim() }

/** Datum ohne Uhrzeit („2020-05-01“) als „01.05.2020“. */
fun formatPlainDate(date: String?): String =
    date?.let { runCatching { java.time.LocalDate.parse(it.take(10)).format(java.time.format.DateTimeFormatter.ofPattern(if (english) "dd/MM/yyyy" else "dd.MM.yyyy")) }.getOrNull() } ?: ""

/**
 * `mailto:` mit kodierter Adresse aus Vereinsdaten: Ein „?subject=…&body=…“ in der Angabe
 * bleibt Teil der Adresse und füllt keinen Entwurf vor.
 */
fun mailVerweis(email: String): String = buildString {
    append("mailto:")
    for (byte in email.trim().toByteArray(Charsets.UTF_8)) {
        val zeichen = byte.toInt().toChar()
        if (byte >= 0 && (zeichen.isLetterOrDigit() || zeichen in "@._+-")) append(zeichen)
        else append("%%%02X".format(byte.toInt() and 0xFF))
    }
}

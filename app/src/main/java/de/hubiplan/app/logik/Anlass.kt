package de.hubiplan.app.logik

import de.hubiplan.app.data.AnlassItem
import de.hubiplan.app.tr
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Anlasskarten oben in „Zu tun“ (Teile aus Konzept C, 19.12.2026): Statt fester Arbeitsplätze
 * je Amt zeigt die Verwaltung, was heute ansteht, und den Schritt dazu. Ein Tipp auf die Karte
 * öffnet den Termin bzw. die Versammlung; Einlass und Kasse stehen als Knöpfe darunter.
 * Dieselben Regeln prüft die iOS-App (Kern `Anlass`, `AnlassTests`).
 */

/** Schritte einer Anlasskarte. */
enum class AnlassSchritt { TERMIN, VERSAMMLUNG, EINLASS, KASSE }

object Anlass {
    /** Was ein Tipp auf die Karte öffnet: die Versammlung zum Leiten, sonst den Termin. */
    fun ziel(item: AnlassItem): AnlassSchritt =
        if (item.meetingId != null) AnlassSchritt.VERSAMMLUNG else AnlassSchritt.TERMIN

    /** Knöpfe unter der Karte, in dieser Reihenfolge: Einlass vor Kasse. */
    fun knoepfe(item: AnlassItem): List<AnlassSchritt> = listOfNotNull(
        AnlassSchritt.EINLASS.takeIf { item.checkin },
        AnlassSchritt.KASSE.takeIf { item.till },
    )

    /** Beschriftung eines Knopfs. */
    fun label(schritt: AnlassSchritt): String = when (schritt) {
        AnlassSchritt.TERMIN -> tr("Termin öffnen")
        AnlassSchritt.VERSAMMLUNG -> tr("Versammlung leiten")
        AnlassSchritt.EINLASS -> tr("Einlass")
        AnlassSchritt.KASSE -> tr("Kasse öffnen")
    }

    /**
     * Zeile über dem Titel: „Läuft gerade“, „Heute ganztägig“ oder „Heute 18:00 Uhr“ (englisch
     * „Today 18:00“). Uhrzeit in der Zone des Geräts wie in der Terminliste.
     */
    fun wann(item: AnlassItem, zone: ZoneId = ZoneId.systemDefault()): String = when {
        item.running -> tr("Läuft gerade")
        item.allDay -> tr("Heute ganztägig")
        else -> {
            val zeit = runCatching {
                OffsetDateTime.parse(item.startsAt).atZoneSameInstant(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.GERMAN))
            }.getOrNull()
            if (zeit == null) tr("Heute") else tr("Heute {zeit} Uhr", "zeit" to zeit)
        }
    }
}

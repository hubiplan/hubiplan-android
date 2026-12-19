package de.hubiplan.app.widget

import android.content.Context
import de.hubiplan.app.data.Occurrence
import java.time.OffsetDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Widgets auf dem Startbildschirm (V7): „Nächster Termin“ mit Zusagen und Absagen und „Ausweis“.
 * Hier stehen die Regeln ohne Oberfläche (WidgetTest; dieselben Fälle prüft die iOS-App in
 * WidgetTests) und der kleine Stand, den die Widgets zeigen. Er liegt nur auf dem Gerät und
 * enthält keine Namen anderer Mitglieder.
 */

/** Was das Widget „Nächster Termin“ zeigt; [antworten]: Zusagen und Absagen anbieten. */
@Serializable
data class WidgetTermin(
    val slot: Int,
    val konto: String,
    val zugang: Int,
    val key: String,
    val termin: Int,
    val titel: String,
    val beginn: String,
    val ende: String,
    val ganztags: Boolean = false,
    val ort: String = "",
    val antworten: Boolean = false,
    val antwort: String? = null,
)

/** Stand beider Widgets: der nächste Termin (null: keiner) und der Name des Vereins. */
@Serializable
data class WidgetStand(val termin: WidgetTermin? = null, val verein: String = "")

object WidgetRegeln {
    private fun zeit(iso: String?): OffsetDateTime? = iso?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }

    /** Nächster Termin fürs Widget: nicht abgesagt und noch nicht zu Ende; die Liste ist nach Beginn sortiert. */
    fun naechster(termine: List<Occurrence>, jetzt: OffsetDateTime): Occurrence? =
        termine.firstOrNull { !it.isCancelled && zeit(it.endsAt)?.isAfter(jetzt) != false }

    /** Zusagen und Absagen direkt im Widget: Rückmeldung erbeten, noch keine Antwort, Frist offen. */
    fun antworten(termin: Occurrence, jetzt: OffsetDateTime): Boolean =
        termin.rsvpEnabled && !termin.isCancelled && termin.myResponse == null &&
            zeit(termin.rsvpDeadline)?.isAfter(jetzt) != false

    /** Stand für einen Zugang: der nächste Termin aus [termine] und der Name des Vereins. */
    fun stand(slot: Int, konto: String, zugang: Int, verein: String, termine: List<Occurrence>, jetzt: OffsetDateTime): WidgetStand {
        val t = naechster(termine, jetzt) ?: return WidgetStand(verein = verein)
        return WidgetStand(
            WidgetTermin(
                slot, konto, zugang, t.key, t.eventId, t.title, t.startsAt, t.endsAt, t.allDay, t.location,
                antworten = antworten(t, jetzt),
                antwort = t.myResponse,
            ),
            verein,
        )
    }

    /** Nach einem Tipp auf „Zusagen“ oder „Absagen“: Knöpfe weg, die Antwort steht da. */
    fun beantwortet(stand: WidgetStand, key: String, antwort: String): WidgetStand {
        val t = stand.termin?.takeIf { it.key == key } ?: return stand
        return stand.copy(termin = t.copy(antworten = false, antwort = antwort))
    }
}

/** Ablage des Stands auf dem Gerät (nur für die Widgets). */
object WidgetSpeicher {
    private const val DATEI = "widgets"
    private const val SCHLUESSEL = "stand"
    private val json = Json { ignoreUnknownKeys = true }

    fun lesen(context: Context): WidgetStand =
        context.getSharedPreferences(DATEI, Context.MODE_PRIVATE).getString(SCHLUESSEL, null)
            ?.let { runCatching { json.decodeFromString(WidgetStand.serializer(), it) }.getOrNull() }
            ?: WidgetStand()

    /** Stand speichern und beide Widgets neu zeichnen. */
    fun schreiben(context: Context, stand: WidgetStand) {
        context.getSharedPreferences(DATEI, Context.MODE_PRIVATE).edit()
            .putString(SCHLUESSEL, json.encodeToString(WidgetStand.serializer(), stand)).apply()
        TerminWidget.aktualisieren(context)
        AusweisWidget.aktualisieren(context)
    }

    /** Beim Abmelden: nichts mehr von diesem Konto zeigen. */
    fun leeren(context: Context, konto: String) {
        if (lesen(context).termin?.konto == konto) schreiben(context, WidgetStand())
    }
}

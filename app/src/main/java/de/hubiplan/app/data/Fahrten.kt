package de.hubiplan.app.data

import de.hubiplan.app.tr
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Fahrgemeinschaften zu einem Termin (Modul „rides“, hubiplan/docs/fahrgemeinschaften.md):
 * `GET/POST/DELETE /api/portal/<Zugang>/events/<Termin>/rides/?date=`. Jede Antwort ist die
 * Übersicht eines Termintags. Ohne Modul antwortet der Server mit 404; dann zeigt die App nichts.
 */
@Serializable
data class RideOffer(
    val id: Int,
    @SerialName("driver_name") val driverName: String = "",
    val seats: Int = 0,
    val free: Int = 0,
    @SerialName("meeting_point") val meetingPoint: String = "",
    @SerialName("departs_at") val departsAt: String? = null,
    val note: String = "",
    val passengers: List<String> = emptyList(),
    val mine: Boolean = false,
    val joined: Boolean = false,
) {
    /** „2 von 3 Plätzen frei · Abfahrt 17:30 · Treffpunkt: Vereinsheim“ */
    fun summary(): String = listOfNotNull(
        if (free > 0) tr("{n} von {seats} Plätzen frei", "n" to free.toString(), "seats" to seats.toString()) else tr("voll"),
        departsAt?.let { tr("Abfahrt {time}", "time" to it) },
        meetingPoint.takeIf { it.isNotBlank() }?.let { tr("Treffpunkt: {place}", "place" to it) },
    ).joinToString(" · ")
}

@Serializable
data class RideSearch(
    val id: Int,
    val name: String = "",
    val place: String = "",
    val note: String = "",
    val mine: Boolean = false,
)

@Serializable
data class RideDay(
    val date: String = "",
    val offers: List<RideOffer> = emptyList(),
    val requests: List<RideSearch> = emptyList(),
    val driving: Boolean = false,
    val seat: Int? = null,
    val searching: Boolean = false,
    val open: Boolean = false,
    @SerialName("closed_reason") val closedReason: String = "",
) {
    /** Anbieten, Mitfahren und Suchen: nur wer weder fährt noch mitfährt */
    val free: Boolean get() = open && !driving && seat == null
    val empty: Boolean get() = offers.isEmpty() && requests.isEmpty()
}

/** Tag eines Termins in deutscher Ortszeit (JJJJ-MM-TT), wie ihn der Server erwartet. */
fun rideDay(startsAt: String): String =
    runCatching {
        OffsetDateTime.parse(startsAt).atZoneSameInstant(ZoneId.of("Europe/Berlin")).toLocalDate().toString()
    }.getOrElse { startsAt.take(10) }

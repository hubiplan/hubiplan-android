package de.hubiplan.app.push

import de.hubiplan.app.data.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Inhalt einer Push-Nachricht von HUBIplan (nach dem Entschlüsseln). */
@Serializable
data class PushMessage(
    val v: Int = 1,
    @SerialName("t") val type: String,
    val access: Int? = null,
    val id: Int? = null,
    val kind: String = "",
    val title: String = "",
    val text: String = "",
    val from: String = "",
    val todo: Int? = null,
    val org: Int? = null,
    // Hinweis der Verwaltung (t = admin): Einheit, in der etwas unter „Zu erledigen“ wartet
    val unit: Int? = null,
    val department: Int? = null,
    // Termin: Rundschreiben dazu (bei "circular") bzw. Einladung/Erinnerung (bei "event")
    val event: Int? = null,
    val rsvp: Boolean = false,
    val maybe: Boolean = false,
) {
    companion object {
        fun parse(text: String): PushMessage? =
            runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
    }
}

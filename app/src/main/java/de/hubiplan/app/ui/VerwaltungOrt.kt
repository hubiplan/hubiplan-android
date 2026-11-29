package de.hubiplan.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/**
 * Wo die Person in der Verwaltung einer Einheit gerade ist: der Bereich und was darüber offen
 * ist (Akte, Termin, Formular …). Die Ansicht zeigt nur, was hier steht; „Zurück“ und „alles
 * schließen“ sind hier geregelt und ohne Oberfläche prüfbar.
 */
internal class VerwaltungOrt {
    /** Gewählter Bereich; null = Startliste der Verwaltung. */
    var section by mutableStateOf<Section?>(null)
    var todoId by mutableStateOf<Int?>(null)
    var creatingTodo by mutableStateOf(false)
    var member by mutableStateOf<Int?>(null)
    var requests by mutableStateOf(false)
    var applicationId by mutableStateOf<Int?>(null)
    var meetingId by mutableStateOf<Int?>(null)
    var admitting by mutableStateOf(false)
    private var event by mutableStateOf<Int?>(null)

    /** Offener Termin. Der Einlass gehört zu genau diesem Termin und schließt mit ihm. */
    var eventId: Int?
        get() = event
        set(value) {
            if (value != event) checkInOpen = false
            event = value
        }
    var eventStart by mutableStateOf<String?>(null)
    var checkInOpen by mutableStateOf(false)

    /** „Neuer Termin“ ist offen; der Wert sagt, ob Rückmeldungen möglich sind. */
    var creatingEvent by mutableStateOf<Boolean?>(null)
    var bookingId by mutableStateOf<Int?>(null)
    var newBooking by mutableStateOf(false)
    var newReceipt by mutableStateOf(false)
    var invoiceId by mutableStateOf<Int?>(null)

    /** Ein Formular mit Eingaben ist offen (Verlassen erst nach Rückfrage). */
    val inForm: Boolean get() = newBooking || newReceipt || admitting || creatingEvent != null || creatingTodo

    /** Über dem Bereich ist etwas offen. */
    val nested: Boolean
        get() = inForm || invoiceId != null || bookingId != null || eventId != null || member != null || requests ||
            todoId != null || applicationId != null || meetingId != null

    /** Alles schließen, was über dem Bereich offen ist. */
    fun schliessen() {
        member = null; requests = false; applicationId = null; meetingId = null; admitting = false
        eventId = null; eventStart = null; creatingEvent = null; bookingId = null; newBooking = false
        newReceipt = false; invoiceId = null; creatingTodo = false; todoId = null
    }

    /**
     * Eine Ebene zurück, wie der Pfeil in der Kopfleiste; ist nichts mehr offen, zurück zu [home].
     * Rückgabe: Die Listen darunter sollen neu laden.
     */
    fun zurueck(home: Section?): Boolean {
        when {
            creatingTodo -> creatingTodo = false
            todoId != null -> { todoId = null; return true }
            invoiceId != null -> { invoiceId = null; return true }
            newReceipt -> { newReceipt = false; return true }
            newBooking -> newBooking = false
            bookingId != null -> bookingId = null
            creatingEvent != null -> creatingEvent = null
            checkInOpen && eventId != null -> checkInOpen = false
            eventId != null -> { eventId = null; eventStart = null }
            admitting -> admitting = false
            member != null -> member = null
            requests -> requests = false
            applicationId != null -> { applicationId = null; return true }
            meetingId != null -> meetingId = null
            else -> section = home
        }
        return false
    }

    companion object {
        /** Übersteht Drehen und Prozessende; offene Aufgaben nicht (wie bisher). */
        val Saver: Saver<VerwaltungOrt, Any> = listSaver<VerwaltungOrt, Any?>(
            save = {
                listOf(
                    it.section?.name, it.member, it.requests, it.applicationId, it.meetingId, it.admitting,
                    it.eventId, it.eventStart, it.checkInOpen, it.creatingEvent, it.bookingId, it.newBooking,
                    it.newReceipt, it.invoiceId,
                )
            },
            restore = { werte ->
                VerwaltungOrt().apply {
                    section = (werte[0] as String?)?.let { name -> Section.entries.firstOrNull { it.name == name } }
                    member = werte[1] as Int?
                    requests = werte[2] as Boolean
                    applicationId = werte[3] as Int?
                    meetingId = werte[4] as Int?
                    admitting = werte[5] as Boolean
                    eventId = werte[6] as Int?
                    eventStart = werte[7] as String?
                    checkInOpen = werte[8] as Boolean
                    creatingEvent = werte[9] as Boolean?
                    bookingId = werte[10] as Int?
                    newBooking = werte[11] as Boolean
                    newReceipt = werte[12] as Boolean
                    invoiceId = werte[13] as Int?
                }
            },
        )
    }
}

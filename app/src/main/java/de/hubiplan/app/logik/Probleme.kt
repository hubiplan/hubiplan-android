package de.hubiplan.app.logik

import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.Network
import de.hubiplan.app.tr

// Fehler in Nutzersprache (UX-Audit 08.11. A-02, A-03); ohne Oberfläche, damit auch Abläufe
// im Hintergrund denselben Text speichern.

/** Was beim Laden schiefging, in Worten für Mitglieder; Technisches nur unter „Details“. */
data class Problem(val text: String, val offline: Boolean = false, val detail: String? = null)

/**
 * Fehler für die Oberfläche statt `e.message`: offline, Zeitüberschreitung und Serverfehler
 * unterscheiden sich; der Statuscode steht nur in [Problem.detail].
 */
fun ApiException.problem(): Problem = when (network) {
    Network.OFFLINE -> Problem(tr("Keine Verbindung zu HUBIplan. Bitte die Internetverbindung prüfen."), offline = true)
    Network.TIMEOUT -> Problem(tr("HUBIplan antwortet gerade nicht. Bitte später erneut versuchen."), detail = tr("Zeitüberschreitung"))
    null -> Problem(
        message?.takeIf { it.isNotBlank() } ?: tr("Etwas ist schiefgegangen. Bitte erneut versuchen."),
        detail = if (status > 0) tr("Antwort des Servers: {status}", "status" to status) else null,
    )
}

/** Nur der Text von [problem], z. B. für Felder oder Hinweiszeilen. */
fun ApiException.userText(): String = problem().text

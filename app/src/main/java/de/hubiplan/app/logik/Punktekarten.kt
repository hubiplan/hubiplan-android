package de.hubiplan.app.logik

import de.hubiplan.app.data.PunchCard
import de.hubiplan.app.tr

/** „noch 9 von 10 · gültig bis 28.02.2031“ bzw. Stand bei aufgebrauchten/abgelaufenen Karten */
fun PunchCard.summary(): String {
    val left = tr("noch {n} von {units}", "n" to remaining.toString(), "units" to units.toString())
    val until = when {
        state != "active" -> stateLabel
        validUntil != null -> tr("gültig bis {date}", "date" to formatPlainDate(validUntil))
        else -> tr("ohne Ablauf")
    }
    return listOf(left, until).filter { it.isNotBlank() }.joinToString(" · ")
}

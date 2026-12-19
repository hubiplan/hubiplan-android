package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.hubiplan.app.tr

/** Kassenmodus einschalten: Vollbild für Kasse oder Einlass am Fest (V9). */
@Composable
internal fun KassenmodusKnopf(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) { Text(tr("Kassenmodus")) }
}

/**
 * Streifen oben im Kassenmodus: ersetzt Einheitenwahl und Zurück-Kopf. Beenden mit einem Tipp;
 * die Sperre nach 5 Minuten Pause gilt weiter.
 */
@Composable
internal fun KassenStreifen(onEnde: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Abstand.rand, vertical = Abstand.klein),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Abstand.klein),
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr("Kassenmodus"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
            Text(tr("Bildschirm bleibt an"), style = MaterialTheme.typography.bodySmall)
        }
        Button(onClick = onEnde) { Text(tr("Kassenmodus beenden")) }
    }
}

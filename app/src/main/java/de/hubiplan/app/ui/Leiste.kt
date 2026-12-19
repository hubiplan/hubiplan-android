package de.hubiplan.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.hubiplan.app.trn

/** Ein Reiter der Leiste unten (Telefon) oder seitlich (Tablet). [zahl]: ungelesene Einträge. */
class LeistenEintrag(
    val label: String,
    val symbol: ImageVector,
    val selected: Boolean,
    val zahl: Int = 0,
    val onClick: () -> Unit,
)

/** Abstand der schwebenden Leiste zum Rand in dp (werte.json: leiste.rand). */
const val LEISTE_RAND = 12

/**
 * Schwebende Reiterleiste (moderner Look): abgesetzt vom Bildschirmrand, voll gerundet, als Fläche
 * mit feiner Linie statt Schatten. Unter ihr liegt der Grund der App, nicht der Inhalt.
 */
@Composable
fun SchwebendeLeiste(eintraege: List<LeistenEintrag>, item: @Composable RowScope.(LeistenEintrag) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = LEISTE_RAND.dp, end = LEISTE_RAND.dp, bottom = LEISTE_RAND.dp),
        shape = RoundedCornerShape(RADIUS_DIALOG.dp),
        color = kartenFlaeche(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp, windowInsets = WindowInsets(0)) {
            eintraege.forEach { item(it) }
        }
    }
}

/** Symbol eines Reiters, mit Plakette für ungelesene Einträge (UX-Audit 16.11. AND-15). */
@Composable
fun LeistenSymbol(eintrag: LeistenEintrag) {
    BadgedBox(
        badge = {
            if (eintrag.zahl > 0) {
                val text = trn("{n} neue Mitteilung", "{n} neue Mitteilungen", eintrag.zahl)
                Badge(Modifier.semantics { contentDescription = text }) {
                    Text(if (eintrag.zahl > 99) "99+" else eintrag.zahl.toString())
                }
            }
        },
    ) {
        Icon(eintrag.symbol, contentDescription = null)
    }
}

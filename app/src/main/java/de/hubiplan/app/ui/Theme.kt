package de.hubiplan.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.hubiplan.app.data.Theme
import de.hubiplan.app.logik.BLACK
import de.hubiplan.app.logik.DEFAULT_ACCENT
import de.hubiplan.app.logik.DEFAULT_PRIMARY
import de.hubiplan.app.logik.NEUTRAL_DUNKEL
import de.hubiplan.app.logik.NEUTRAL_HELL
import de.hubiplan.app.logik.Neutral
import de.hubiplan.app.logik.WHITE
import de.hubiplan.app.logik.contrast
import de.hubiplan.app.logik.mix
import de.hubiplan.app.logik.parseHexColor
import de.hubiplan.app.logik.readableOn
import de.hubiplan.app.logik.vereinsFlaechen
import de.hubiplan.app.logik.withContrast

/**
 * Farbschema aus den Vereinsfarben in HUBIplan (Primär- und Akzentfarbe, mit Vererbung
 * Zug ← Verein ← Dachverband). Die dynamischen Systemfarben von Android werden bewusst
 * nicht genutzt, damit die Vereinsfarben bleiben.
 */
fun colorSchemeFor(theme: Theme?, dark: Boolean): ColorScheme {
    val primary = parseHexColor(theme?.primary) ?: DEFAULT_PRIMARY
    val onPrimary = parseHexColor(theme?.onPrimary) ?: WHITE
    val accent = parseHexColor(theme?.accent) ?: DEFAULT_ACCENT
    val onAccent = parseHexColor(theme?.onAccent) ?: BLACK
    // Neutrale Flächen wie in der Weboberfläche, nicht aus dem Grundschema von Material (AND-19)
    // Moderner Look: Grund und Flächen in Tönen der Vereinsfarbe (werte.json: marke.flaeche)
    val n = vereinsFlaechen(if (dark) NEUTRAL_DUNKEL else NEUTRAL_HELL, primary, dark)
    val base = neutralScheme(n, dark)
    val surfaces = n.flaechen
    fun on(color: Long, preferred: Long) = if (contrast(color, preferred) >= 4.5) preferred else readableOn(color)
    return if (!dark) {
        // Primärfarbe dient in Material als Text- und Rahmenfarbe (Textknöpfe, aktive Felder,
        // Schalter): bei hellen Vereinsfarben abdunkeln (Barrierefreiheit A-03). Die
        // unveränderte Vereinsfarbe bleibt im hellen Modus für die Kopfleiste (LocalBrand).
        val uiPrimary = withContrast(primary, surfaces, BLACK)
        val uiAccent = withContrast(accent, surfaces, BLACK)
        base.copy(
            primary = Color(uiPrimary),
            onPrimary = Color(on(uiPrimary, onPrimary)),
            primaryContainer = Color(mix(primary, WHITE, 0.85f)),
            onPrimaryContainer = Color(readableOn(mix(primary, WHITE, 0.85f))),
            secondary = Color(uiAccent),
            onSecondary = Color(on(uiAccent, onAccent)),
            secondaryContainer = Color(mix(accent, WHITE, 0.8f)),
            onSecondaryContainer = Color(readableOn(mix(accent, WHITE, 0.8f))),
            tertiary = Color(uiAccent),
            onTertiary = Color(on(uiAccent, onAccent)),
            tertiaryContainer = Color(mix(accent, WHITE, 0.8f)),
            onTertiaryContainer = Color(readableOn(mix(accent, WHITE, 0.8f))),
            surfaceTint = Color(uiPrimary),
            // Aktion in der Snackbar: Vereinsfarbe, lesbar auf der dunklen Snackbar
            inversePrimary = Color(withContrast(mix(primary, WHITE, 0.45f), listOf(n.inverseSurface), WHITE)),
        )
    } else {
        // Im Dunkeln hellere Töne derselben Farben, damit Text lesbar bleibt
        val lightPrimary = withContrast(mix(primary, WHITE, 0.45f), surfaces, WHITE)
        val lightAccent = withContrast(mix(accent, WHITE, 0.3f), surfaces, WHITE)
        base.copy(
            primary = Color(lightPrimary),
            onPrimary = Color(readableOn(lightPrimary)),
            primaryContainer = Color(mix(primary, BLACK, 0.35f)),
            onPrimaryContainer = Color(readableOn(mix(primary, BLACK, 0.35f))),
            secondary = Color(lightAccent),
            onSecondary = Color(readableOn(lightAccent)),
            secondaryContainer = Color(mix(accent, BLACK, 0.5f)),
            onSecondaryContainer = Color(readableOn(mix(accent, BLACK, 0.5f))),
            tertiary = Color(lightAccent),
            onTertiary = Color(readableOn(lightAccent)),
            tertiaryContainer = Color(mix(accent, BLACK, 0.5f)),
            onTertiaryContainer = Color(readableOn(mix(accent, BLACK, 0.5f))),
            surfaceTint = Color(lightPrimary),
            inversePrimary = Color(withContrast(primary, listOf(n.inverseSurface), BLACK)),
        )
    }
}

/** Grundschema mit den neutralen Werten aus [n]; Vereinsfarben setzt [colorSchemeFor] darüber. */
private fun neutralScheme(n: Neutral, dark: Boolean): ColorScheme {
    val start = if (dark) darkColorScheme() else lightColorScheme()
    return start.copy(
        background = Color(n.surface),
        onBackground = Color(n.onSurface),
        surface = Color(n.surface),
        onSurface = Color(n.onSurface),
        surfaceVariant = Color(n.containerHighest),
        onSurfaceVariant = Color(n.onSurfaceVariant),
        surfaceContainerLowest = Color(n.containerLowest),
        surfaceContainerLow = Color(n.containerLow),
        surfaceContainer = Color(n.container),
        surfaceContainerHigh = Color(n.containerHigh),
        surfaceContainerHighest = Color(n.containerHighest),
        surfaceDim = Color(n.dim),
        surfaceBright = Color(n.bright),
        outline = Color(n.outline),
        outlineVariant = Color(n.outlineVariant),
        inverseSurface = Color(n.inverseSurface),
        inverseOnSurface = Color(n.inverseOnSurface),
        scrim = Color(BLACK),
    )
}

/** Vereinsfarbe für farbige Flächen (Kopfleiste) samt lesbarer Schrift; im Dunkelmodus gedämpft. */
data class BrandColors(val brand: Color, val onBrand: Color)

val LocalBrand = staticCompositionLocalOf { BrandColors(Color(DEFAULT_PRIMARY), Color(WHITE)) }

fun brandFor(theme: Theme?, dark: Boolean = false): BrandColors = brandFor(theme?.primary, theme?.onPrimary, dark)

/** Wie [brandFor], aus den beiden Farbwerten (Mitgliedsausweis: nur Primärfarbe und Schrift, AND-23). */
fun brandFor(primaryHex: String?, onPrimaryHex: String?, dark: Boolean = false): BrandColors {
    val raw = parseHexColor(primaryHex) ?: DEFAULT_PRIMARY
    // Im Dunkelmodus kein heller Balken über dunklem Inhalt (UX-Audit 08.11. A-06): helle
    // Vereinsfarben so weit abdunkeln, bis weiße Schrift lesbar ist. Dunkle bleiben, wie sie sind.
    val primary = if (dark) withContrast(raw, listOf(WHITE), BLACK) else raw
    // Abgedunkelt trägt der Balken immer weiße Schrift (und helle Statussymbole)
    val onPrimary = if (dark && primary != raw) WHITE
    else parseHexColor(onPrimaryHex)?.takeIf { contrast(it, primary) >= 4.5 } ?: readableOn(primary)
    return BrandColors(Color(primary), Color(onPrimary))
}

/** Werte der Einstellung „Darstellung“; leer heißt: wie das Gerät. */
const val DARSTELLUNG_HELL = "hell"
const val DARSTELLUNG_DUNKEL = "dunkel"
val DARSTELLUNGEN = listOf("", DARSTELLUNG_HELL, DARSTELLUNG_DUNKEL)

/** Dunkel zeigen? Die eigene Wahl gilt vor dem Gerät; Unbekanntes folgt dem Gerät. */
fun darstellungDunkel(wahl: String, geraetDunkel: Boolean): Boolean = when (wahl) {
    DARSTELLUNG_HELL -> false
    DARSTELLUNG_DUNKEL -> true
    else -> geraetDunkel
}

/**
 * [darstellung]: Einstellung unter „Mein Konto“ (leer, „hell“ oder „dunkel“). Weicht sie vom Gerät
 * ab, bekommt der Inhalt eine Konfiguration mit dem gewählten Nachtmodus, damit jede Stelle, die
 * nach Hell oder Dunkel fragt, dieselbe Antwort erhält.
 */
@Composable
fun HubiplanTheme(theme: Theme?, darstellung: String = "", grosseAnsicht: Boolean = false, content: @Composable () -> Unit) {
    val geraet = isSystemInDarkTheme()
    val dark = darstellungDunkel(darstellung, geraet)
    val themed: @Composable () -> Unit = {
        CompositionLocalProvider(LocalBrand provides brandFor(theme, dark)) {
            MaterialTheme(colorScheme = colorSchemeFor(theme, dark), shapes = HubiShapes, typography = HubiTypography) {
                GrosseAnsicht(grosseAnsicht, content)
            }
        }
    }
    if (dark == geraet) {
        themed()
    } else {
        val basis = androidx.compose.ui.platform.LocalConfiguration.current
        val config = android.content.res.Configuration(basis).apply {
            val nacht = if (dark) android.content.res.Configuration.UI_MODE_NIGHT_YES else android.content.res.Configuration.UI_MODE_NIGHT_NO
            uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or nacht
        }
        CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides config, content = themed)
    }
}

/**
 * „Große Ansicht“ (V8, Einstellung unter „Mein Konto“): größere Schrift zusätzlich zur Schriftgröße
 * des Geräts ([schriftFaktor]) und Tippziele von mindestens 56 dp statt 48 dp.
 */
@Composable
private fun GrosseAnsicht(an: Boolean, content: @Composable () -> Unit) {
    if (!an) {
        content()
        return
    }
    val dichte = androidx.compose.ui.platform.LocalDensity.current
    val gross = androidx.compose.ui.unit.Density(dichte.density, schriftFaktor(dichte.fontScale, true))
    CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides gross,
        androidx.compose.material3.LocalMinimumInteractiveComponentSize provides GROSSE_ANSICHT_ZIEL.dp,
        content = content,
    )
}

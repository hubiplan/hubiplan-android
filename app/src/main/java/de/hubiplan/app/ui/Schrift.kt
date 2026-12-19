package de.hubiplan.app.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.hubiplan.app.R

/*
 * Schrift „Inter“ wie in der Weboberfläche (Gestaltung „Frisch mobil“, assets/design/werte.json).
 * Eine variable Schriftdatei (res/font/inter.ttf, SIL OFL 1.1, auf lateinische Zeichen gekürzt);
 * die Strichstärke kommt über die Achse „wght“. Die Größen bleiben die von Material 3 und
 * wachsen mit der Schriftgröße des Systems.
 */

/** Strichstärken, die die App benutzt. */
val InterSchrift = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
    Font(R.font.inter, FontWeight.ExtraBold),
)

/** Alle Textstufen von Material 3 in der Schrift Inter. */
val HubiTypography: Typography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = InterSchrift),
        displayMedium = t.displayMedium.copy(fontFamily = InterSchrift),
        displaySmall = t.displaySmall.copy(fontFamily = InterSchrift),
        headlineLarge = t.headlineLarge.copy(fontFamily = InterSchrift),
        headlineMedium = t.headlineMedium.copy(fontFamily = InterSchrift),
        headlineSmall = t.headlineSmall.copy(fontFamily = InterSchrift),
        titleLarge = t.titleLarge.copy(fontFamily = InterSchrift),
        titleMedium = t.titleMedium.copy(fontFamily = InterSchrift),
        titleSmall = t.titleSmall.copy(fontFamily = InterSchrift),
        bodyLarge = t.bodyLarge.copy(fontFamily = InterSchrift),
        bodyMedium = t.bodyMedium.copy(fontFamily = InterSchrift),
        bodySmall = t.bodySmall.copy(fontFamily = InterSchrift),
        labelLarge = t.labelLarge.copy(fontFamily = InterSchrift),
        labelMedium = t.labelMedium.copy(fontFamily = InterSchrift),
        labelSmall = t.labelSmall.copy(fontFamily = InterSchrift),
    )
}

/** Stufe „marke“ der Werte-Datei (Abzeichen, Zähler): 13 sp, Zeile 18 sp, halbfett. */
const val MARKE_GROESSE = 13
const val MARKE_ZEILE = 18

/** Stufe „text“ und „Große Ansicht“ der Werte-Datei (V8): Fließtext 15 sp, in der großen Ansicht 17 sp. */
const val TEXT_GROESSE = 15
const val GROSSE_ANSICHT_TEXT = 17

/** Mindestgröße von Zeilen und Tippzielen in der großen Ansicht (Werte-Datei „grosseAnsicht.ziel“). */
const val GROSSE_ANSICHT_ZIEL = 56

/** Höchster Schriftfaktor, den die große Ansicht selbst setzt; steht das Gerät höher, gilt das Gerät. */
const val GROSSE_ANSICHT_HOECHSTENS = 2f

/**
 * Schriftfaktor der App: die Schriftgröße des Geräts, mit „Große Ansicht“ um 17/15 größer
 * (Text 17 statt 15 sp). Höchstens 2,0, außer das Gerät steht schon darüber; kleiner als das Gerät
 * wird die Schrift nie.
 */
fun schriftFaktor(geraet: Float, grosseAnsicht: Boolean): Float {
    if (!grosseAnsicht) return geraet
    val gross = geraet * GROSSE_ANSICHT_TEXT / TEXT_GROESSE
    return maxOf(geraet, minOf(gross, GROSSE_ANSICHT_HOECHSTENS))
}

/** Schrift für Abzeichen und Zähler; wächst wie alle sp-Größen mit der Systemschrift. */
val Typography.marke: TextStyle
    get() = labelMedium.copy(fontSize = MARKE_GROESSE.sp, lineHeight = MARKE_ZEILE.sp, fontWeight = FontWeight.SemiBold)

/** Stufe „anzeige“ der Werte-Datei (große Überschrift oben, moderner Look): 32 sp, Zeile 38 sp, extrafett. */
const val ANZEIGE_GROESSE = 32
const val ANZEIGE_ZEILE = 38

/** Große Überschrift oben auf „Start“ und „Zu tun“; wächst mit der Systemschrift. */
val Typography.anzeige: TextStyle
    get() = headlineLarge.copy(fontSize = ANZEIGE_GROESSE.sp, lineHeight = ANZEIGE_ZEILE.sp, fontWeight = FontWeight.ExtraBold)

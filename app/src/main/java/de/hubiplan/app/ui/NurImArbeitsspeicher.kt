package de.hubiplan.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Zählt, wie oft die Entwürfe verworfen wurden: beim Abmelden und beim Kontowechsel. Ein
 * Entwurf, der unter einem älteren Stand gemerkt wurde, wird nicht mehr herausgegeben.
 */
internal object Entwurfsstand {
    @Volatile
    var nummer = 0
        private set

    fun verwerfen() {
        nummer++
    }
}

/** Gemerkte Entwürfe der Verwaltung: übersteht das Drehen, aber nicht das Ende des Prozesses. */
internal class ArbeitsspeicherEntwuerfe : ViewModel() {
    private var gespeichert: Map<String, List<Any?>>? = null
    private var stand = Entwurfsstand.nummer

    /** Die gemerkten Entwürfe, solange seitdem niemand abgemeldet oder das Konto gewechselt hat. */
    fun lesen(): Map<String, List<Any?>>? {
        if (stand != Entwurfsstand.nummer) {
            gespeichert = null
            stand = Entwurfsstand.nummer
        }
        return gespeichert
    }

    /** Merkt die Entwürfe; was vor dem letzten Verwerfen entstanden ist, bleibt draußen. */
    fun merken(entstanden: Int, werte: Map<String, List<Any?>>) {
        gespeichert = if (entstanden == Entwurfsstand.nummer) werte else null
        stand = Entwurfsstand.nummer
    }
}

/**
 * Alles, was darin mit rememberSaveable gemerkt wird (Quittungen mit Name, Anschrift und
 * Unterschrift, Mitgliedsentwürfe …), bleibt nur im Arbeitsspeicher der App. Ohne diesen
 * Rahmen landete es im Systemzustand der Activity (onSaveInstanceState), den Android
 * unverschlüsselt ablegt (Prüfung 13.12., Nr. 16). Drehen und automatische Sperre
 * überstehen die Entwürfe weiter; ein beendeter Prozess nimmt sie mit, Abmelden und
 * Kontowechsel verwerfen sie ([Entwurfsstand]).
 */
@Composable
internal fun NurImArbeitsspeicher(content: @Composable () -> Unit) {
    val speicher: ArbeitsspeicherEntwuerfe = viewModel()
    val stand = Entwurfsstand.nummer
    val registry = remember(stand) { SaveableStateRegistry(speicher.lesen()) { true } }
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry, content = content)
    // Nach dem Inhalt: wird beim Verlassen zuerst aufgeräumt, solange die Einträge noch da sind.
    DisposableEffect(registry) { onDispose { speicher.merken(stand, registry.performSave()) } }
}

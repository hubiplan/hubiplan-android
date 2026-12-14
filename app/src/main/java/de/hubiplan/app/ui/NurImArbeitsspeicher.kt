package de.hubiplan.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

/** Gemerkte Entwürfe der Verwaltung: übersteht das Drehen, aber nicht das Ende des Prozesses. */
internal class ArbeitsspeicherEntwuerfe : ViewModel() {
    var gespeichert: Map<String, List<Any?>>? = null
}

/**
 * Alles, was darin mit rememberSaveable gemerkt wird (Quittungen mit Name, Anschrift und
 * Unterschrift, Mitgliedsentwürfe …), bleibt nur im Arbeitsspeicher der App. Ohne diesen
 * Rahmen landete es im Systemzustand der Activity (onSaveInstanceState), den Android
 * unverschlüsselt ablegt (Prüfung 13.12., Nr. 16). Drehen und automatische Sperre
 * überstehen die Entwürfe weiter; ein beendeter Prozess nimmt sie mit.
 */
@Composable
internal fun NurImArbeitsspeicher(content: @Composable () -> Unit) {
    val speicher: ArbeitsspeicherEntwuerfe = viewModel()
    val registry = remember { SaveableStateRegistry(speicher.gespeichert) { true } }
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry, content = content)
    // Nach dem Inhalt: wird beim Verlassen zuerst aufgeräumt, solange die Einträge noch da sind.
    DisposableEffect(registry) { onDispose { speicher.gespeichert = registry.performSave() } }
}

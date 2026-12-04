package de.hubiplan.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hubiplan.app.data.LocalAccountData
import de.hubiplan.app.tr
import de.hubiplan.app.trn
import java.io.File
import java.time.Instant
import kotlinx.coroutines.launch
import de.hubiplan.app.logik.formatDate

/**
 * Hinweise zur Quarantäne nicht gesendeter Belege (Fachfrage 16, Audit 31.10.; FQ24, Audit
 * 02.11.): nach erneuter Anmeldung zurückgeholt; nach 90 Tagen Rückfrage mit Export; nach
 * 120 Tagen oder wenn unlesbar endgültig gelöscht, mit Hinweis.
 */
@Composable
fun QuarantineDialogs(vm: AppViewModel) {
    val restored by vm.belege.restored.collectAsStateWithLifecycle()
    val stale by vm.belege.stale.collectAsStateWithLifecycle()
    val deadline by vm.belege.deadline.collectAsStateWithLifecycle()
    val exportable by vm.belege.exportable.collectAsStateWithLifecycle()
    val swept by vm.belege.swept.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportError by remember { mutableStateOf<String?>(null) }
    val sweep = swept
    val pairedAs by vm.pairedAs.collectAsStateWithLifecycle()
    val paired = pairedAs
    if (paired != null) {
        // Gesamtaudit 13.11.2026, H-07: Wer einen fremden Link geöffnet hat, sieht das fremde Konto
        AlertDialog(
            onDismissRequest = {},
            title = { Text(tr("Verbunden als")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    Text(paired.name.ifBlank { paired.email }, style = MaterialTheme.typography.headlineSmall)
                    if (paired.name.isNotBlank()) Text(paired.email, style = MaterialTheme.typography.titleMedium)
                    Text(paired.server.removePrefix("https://"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("Ist das dein Konto bei deinem Verein? Wenn nicht, trenne die Verbindung: Sonst landet, was du in der App einträgst, im Konto einer anderen Person."))
                }
            },
            confirmButton = { Button(onClick = vm::dismissPairedAs) { Text(tr("Ja, das bin ich")) } },
            dismissButton = { TextButton(onClick = vm::rejectPairedAs) { Text(tr("Nein, trennen")) } },
        )
    } else if (restored > 0) {
        AlertDialog(
            onDismissRequest = vm.belege::dismissRestored,
            title = { Text(tr("Belege zurückgeholt")) },
            text = {
                Text(
                    if (restored == 1) {
                        tr("1 nicht gesendeter Vorgang aus einer früheren Anmeldung ist wieder da. Er steht unter „Verwaltung“ und wird wie gewohnt gesendet.")
                    } else {
                        tr("{restored} nicht gesendete Vorgänge aus einer früheren Anmeldung sind wieder da. Sie stehen unter „Verwaltung“ und werden wie gewohnt gesendet.", "restored" to restored)
                    },
                )
            },
            confirmButton = { TextButton(onClick = vm.belege::dismissRestored) { Text("OK") } },
        )
    } else if (sweep != null) {
        AlertDialog(
            onDismissRequest = vm.belege::dismissSwept,
            title = { Text(tr("Alte Belege gelöscht")) },
            text = {
                Text(
                    listOfNotNull(
                        if (sweep.expired > 0) {
                            trn(
                                "1 nicht gesendeter Vorgang einer früheren Anmeldung lag länger als {days} Tage auf diesem Gerät und wurde gelöscht.",
                                "{n} nicht gesendete Vorgänge einer früheren Anmeldung lagen länger als {days} Tage auf diesem Gerät und wurden gelöscht.",
                                sweep.expired,
                                "days" to LocalAccountData.FINAL_DAYS,
                            )
                        } else {
                            null
                        },
                        if (sweep.unreadable > 0) {
                            trn(
                                "1 nicht gesendeter Vorgang ließ sich nicht mehr öffnen (Schlüssel fehlt, z. B. nach dem Entfernen der Bildschirmsperre) und wurde gelöscht.",
                                "{n} nicht gesendete Vorgänge ließen sich nicht mehr öffnen (Schlüssel fehlt, z. B. nach dem Entfernen der Bildschirmsperre) und wurden gelöscht.",
                                sweep.unreadable,
                            )
                        } else {
                            null
                        },
                    ).joinToString("\n\n") + tr(" Falls sie beim Verein fehlen, bitte neu erfassen."),
                )
            },
            confirmButton = { TextButton(onClick = vm.belege::dismissSwept) { Text("OK") } },
        )
    } else if (stale > 0) {
        AlertDialog(
            onDismissRequest = vm.belege::keep,
            title = { Text(tr("Alte, nicht gesendete Belege")) },
            text = {
                Text(
                    trn(
                        "1 Vorgang einer früheren Anmeldung liegt seit über {STALE_DAYS} Tagen verschlüsselt auf diesem Gerät.",
                        "{n} Vorgänge einer früheren Anmeldung liegen seit über {STALE_DAYS} Tagen verschlüsselt auf diesem Gerät.",
                        stale,
                        "STALE_DAYS" to LocalAccountData.STALE_DAYS,
                    ) +
                        tr(" Nach erneuter Anmeldung mit demselben Konto bei derselben HUBIplan-Instanz werden sie wieder angeboten.") +
                        (deadline?.let {
                            val date = formatDate(Instant.ofEpochMilli(it).toString())
                            // Export nur für Belege eines angemeldeten Kontos (SEC-02)
                            if (exportable > 0) tr(" Sonst löscht die App sie am {date} endgültig. Was noch beim Verein ankommen muss, vorher exportieren und weitergeben.", "date" to date)
                            else tr(" Sonst löscht die App sie am {date} endgültig.", "date" to date)
                        } ?: "") +
                        (exportError?.let { "\n\n$it" } ?: ""),
                )
            },
            confirmButton = {
                Row {
                    if (exportable > 0) {
                        TextButton(onClick = {
                            // Klartext nur nach Fingerabdruck, Gesicht oder Geräte-PIN (SEC-02)
                            if (!DeviceUnlock.available(context)) {
                                exportError = tr("Zum Exportieren braucht das Gerät eine Bildschirmsperre (PIN, Muster oder Fingerabdruck).")
                            } else {
                                DeviceUnlock.ask(
                                    context,
                                    tr("Belege exportieren"),
                                    onSuccess = {
                                        scope.launch {
                                            val result = vm.belege.export()
                                            exportError = if (result == null) tr("Nichts ließ sich öffnen. Bitte das Gerät entsperren und erneut versuchen.") else shareExport(context, result.first)
                                        }
                                    },
                                    onError = { exportError = it },
                                )
                            }
                        }) { Text(tr("Exportieren")) }
                    }
                    TextButton(onClick = vm.belege::discard) { Text(tr("Löschen")) }
                }
            },
            dismissButton = { TextButton(onClick = vm.belege::keep) { Text(tr("Behalten")) } },
        )
    }
}

/** Exportdatei teilen (Mail, Ablage, …); Fehlertext, wenn keine App dafür da ist. */
private fun shareExport(context: Context, file: File): String? {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.dateien", file)
    val intent = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
    intent.clipData = ClipData.newRawUri(file.name, uri)
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        context.startActivity(Intent.createChooser(intent, tr("Belege exportieren")))
        null
    } catch (e: ActivityNotFoundException) {
        tr("Keine App zum Teilen gefunden.")
    }
}

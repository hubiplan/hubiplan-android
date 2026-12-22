package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hubiplan.app.BuildConfig
import kotlinx.coroutines.launch
import de.hubiplan.app.tr

@Composable
fun AccountPane(main: Screen.Main, vm: AppViewModel) {
    val context = LocalContext.current
    val messages = LocalActionMessages.current
    fun open(url: String) { openInBrowser(context, url, messages) }
    var deleteInfo by remember { mutableStateOf(false) }
    var licenses by remember { mutableStateOf(false) }
    // „Mein Konto“ in drei Unterseiten statt einer langen Spalte (UX-Audit 16.11., AND-25):
    // jede Einstellung in höchstens zwei Tipps ab Kopfleiste
    var page by rememberSaveable { mutableStateOf<AccountPage?>(null) }
    // Lizenzen als Seite an Stelle des Kontos, Pfeil zurück in der Kopfleiste (A-11)
    if (licenses) {
        LicensesPage(onClose = { licenses = false })
        return
    }
    // „Meine Leitung“ ebenso als Seite: Mitarbeitende mit Rolle haben sonst keinen Weg dorthin
    var leitung by rememberSaveable { mutableStateOf(false) }
    val leading = main.me?.leading.orEmpty()
    if (leitung && leading.isNotEmpty()) {
        LeitungPane(leading, vm, onClose = { leitung = false })
        return
    }
    // Vor dem Abmelden warnen, wenn Buchungen oder Quittungen noch nicht gesendet sind (A14, F07)
    var pendingWarning by remember { mutableIntStateOf(0) }
    var sendingPending by remember { mutableStateOf(false) }
    var pendingError by remember { mutableStateOf<String?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun askLogout() {
        scope.launch {
            val pending = vm.pendingLocalItems()
            pendingError = null
            // Abmelden löscht alle Daten des Kontos in der App: nie ohne Rückfrage (AND-06)
            if (pending > 0) pendingWarning = pending else confirmLogout = true
        }
    }
    val current = page
    if (current != null) BackHead(current.title) { page = null }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand),
        verticalArrangement = Arrangement.spacedBy(Abstand.mittel),
    ) {
        when (current) {
            null -> {
                Text(main.account.display.ifBlank { main.account.email }, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
                Text(main.account.email)
                Text(tr("Verbunden mit {x1}", "x1" to main.account.server.removePrefix("https://")), style = MaterialTheme.typography.bodySmall)
                main.access?.let { a ->
                    Text(
                        if (a.isContact) {
                            tr("Angemeldet als Ansprechpartner von {member} in {title}", "member" to a.memberName, "title" to a.title)
                        } else {
                            tr("Angemeldet als Mitglied von {title}", "title" to a.title)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Column {
                    HorizontalDivider()
                    if (leading.isNotEmpty()) {
                        ListItem(
                            leadingContent = { Icon(strichsymbol(Strich.MITGLIEDER), contentDescription = null) },
                            headlineContent = { Text(tr("Meine Leitung")) },
                            supportingContent = { Text(tr("Trainings, Kurse, Mannschaften und Dienste, die du leitest")) },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                            modifier = Modifier.openRow { leitung = true },
                        )
                        HorizontalDivider()
                    }
                    AccountPage.entries.forEach { p ->
                        ListItem(
                            leadingContent = { Icon(p.icon, contentDescription = null) },
                            headlineContent = { Text(p.title) },
                            supportingContent = { Text(p.hint) },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                            modifier = Modifier.openRow { page = p },
                        )
                        HorizontalDivider()
                    }
                }
            }
            AccountPage.KONTO -> {
                TextButton(onClick = { open("${main.account.server}/mein-konto") }) { Text(tr("Mein Konto im Browser öffnen")) }
                AccountsSection(main, vm)
                ShortcutSection(main, vm)
                HorizontalDivider()
                OutlinedButton(onClick = { askLogout() }) { Text(tr("Auf diesem Gerät abmelden")) }
                // Google Play verlangt einen Weg zum Löschen von Konto und Daten in der App
                TextButton(onClick = { deleteInfo = true }) { Text(tr("Konto und Daten löschen")) }
            }
            AccountPage.EINSTELLUNGEN -> SettingsSection(vm)
            AccountPage.UEBER -> {
                TextButton(onClick = { open("${main.account.server}/hilfe") }) { Text(tr("Hilfe und Anleitungen im Browser")) }
                main.access?.let { a ->
                    val key = de.hubiplan.app.data.imprintSuffix(a.imprintKey)
                    TextButton(onClick = { open("${main.account.server}/datenschutz$key") }) { Text(tr("Datenschutzhinweise")) }
                    TextButton(onClick = { open("${main.account.server}/impressum$key") }) { Text(tr("Impressum")) }
                }
                TextButton(onClick = { open(APP_PRIVACY_URL) }) { Text(tr("Datenschutzerklärung der App")) }
                HorizontalDivider()
                Text(
                    tr("HUBIplan-App {VERSION_NAME} · freie Software unter der GNU AGPL 3.0 oder neuer", "VERSION_NAME" to BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { licenses = true }) { Text(tr("Lizenzen")) }
                TextButton(onClick = { open(SOURCE_URL) }) { Text(tr("Quellcode")) }
            }
        }
    }


    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(tr("Auf diesem Gerät abmelden?")) },
            text = {
                Text(tr("Die App vergisst das Konto und löscht seine Daten auf diesem Gerät, auch die eingetragenen Kalendertermine. Für eine neue Anmeldung brauchst du wieder dein Passwort oder den QR-Code aus HUBIplan."))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    vm.logout()
                }) { Text(tr("Abmelden")) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(tr("Abbrechen")) } },
        )
    }

    if (deleteInfo) {
        val key = de.hubiplan.app.data.imprintSuffix(main.access?.imprintKey)
        AlertDialog(
            onDismissRequest = { deleteInfo = false },
            title = { Text(tr("Konto und Daten löschen")) },
            text = {
                Text(
                    tr("Deine Mitgliedsdaten verwaltet dein Verein in seiner HUBIplan-Instanz ({x1}), nicht die App.\n\n• Abmelden löscht den Geräteschlüssel dieses Geräts beim Verein und alle Daten dieses Kontos in der App, auch die eingetragenen Kalendertermine und noch nicht gesendete Buchungen und Quittungen der Verwaltung.\n• Dein Foto kannst du unter „Ich › Meine Daten“ selbst löschen.\n• Die Löschung deines Zugangs und deiner Mitgliedsdaten beantragst du beim Verein. Wen du ansprichst, steht in seinen Datenschutzhinweisen.", "x1" to main.account.server.removePrefix("https://")),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteInfo = false
                    open("${main.account.server}/datenschutz$key")
                }) { Text(tr("Datenschutzhinweise öffnen")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    deleteInfo = false
                    askLogout()
                }) { Text(tr("Jetzt abmelden")) }
            },
        )
    }

    if (pendingWarning > 0) {
        // Fachfrage 8 (31.10.b): erst senden oder bewusst verwerfen; behalten ohne Konto gibt es nicht
        val n = pendingWarning
        AlertDialog(
            onDismissRequest = { if (!sendingPending) pendingWarning = 0 },
            title = {
                Text(
                    if (n == 1) tr("1 Buchung oder Quittung noch nicht gesendet")
                    else tr("{n} Buchungen oder Quittungen noch nicht gesendet", "n" to n),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    Text(
                        tr("Auf diesem Gerät liegen noch nicht gesendete Vorgänge der Kasse. Erst senden oder verwerfen? Beim Abmelden ohne Senden werden sie gelöscht und lassen sich nicht wiederherstellen."),
                    )
                    pendingError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !sendingPending,
                    onClick = {
                        scope.launch {
                            sendingPending = true
                            pendingError = vm.sendPendingBeforeLogout()
                            sendingPending = false
                            if (pendingError == null) {
                                pendingWarning = 0
                                vm.logout()
                            }
                        }
                    },
                ) { Text(if (sendingPending) tr("Wird gesendet …") else tr("Erst senden, dann abmelden")) }
            },
            dismissButton = {
                Row {
                    TextButton(enabled = !sendingPending, onClick = {
                        pendingWarning = 0
                        pendingError = null
                    }) { Text(tr("Abbrechen")) }
                    TextButton(enabled = !sendingPending, onClick = {
                        pendingWarning = 0
                        vm.logout()
                    }) { Text(tr("Verwerfen und abmelden"), color = MaterialTheme.colorScheme.error) }
                }
            },
        )
    }
}

/** Unterseiten von „Mein Konto“ (AND-25, Strukturvorschlag S3). */
enum class AccountPage(private val titleText: () -> String, private val hintText: () -> String, val icon: ImageVector) {
    KONTO({ tr("Konto") }, { tr("Weitere Konten, Startbildschirm, Abmelden") }, Icons.Filled.AccountCircle),
    EINSTELLUNGEN({ tr("Einstellungen") }, { tr("Sprache, Gerätekalender, Mitteilungen, Hinweise") }, Icons.Filled.Settings),
    UEBER({ tr("Über und Rechtliches") }, { tr("Hilfe, Datenschutz, Impressum, Lizenzen, Version") }, Icons.Filled.Info),
    ;

    val title: String get() = titleText()
    val hint: String get() = hintText()
}

/** Verknüpfung mit Wappen und Namen der gewählten Einheit auf dem Startbildschirm. */
@Composable
private fun ShortcutSection(main: Screen.Main, vm: AppViewModel) {
    val context = LocalContext.current
    val access = main.access ?: return
    if (!remember { de.hubiplan.app.shortcut.ClubShortcut.supported(context) }) return
    var unsupported by remember { mutableStateOf(false) }
    HorizontalDivider()
    Text(tr("Startbildschirm"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    Text(
        tr("Lege „{title}“ mit Logo als Verknüpfung auf den Startbildschirm. Ein Tipp darauf öffnet die App direkt bei diesem Konto. Name und Logo passen sich an, wenn der Verein sie ändert.", "title" to access.title),
        style = MaterialTheme.typography.bodySmall,
    )
    OutlinedButton(onClick = { unsupported = !vm.pinShortcut() }) { Text(tr("Auf den Startbildschirm legen")) }
    if (unsupported) {
        Text(tr("Dein Startbildschirm unterstützt keine Verknüpfungen."), color = MaterialTheme.colorScheme.error)
    }
}

/** Weitere Konten (andere HUBIplan-Adressen): wechseln oder hinzufügen. */
@Composable
private fun AccountsSection(main: Screen.Main, vm: AppViewModel) {
    val list by vm.accountList.collectAsStateWithLifecycle()
    val active by vm.activeSlot.collectAsStateWithLifecycle()
    Text(tr("Konten"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    val others = list.filter { it.first != active }
    if (others.isEmpty()) {
        Text(
            tr("Bist du auch in einem Verein mit eigener HUBIplan-Adresse, kannst du ihn hier als weiteres Konto verbinden."),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    others.forEach { (slot, account) ->
        TextButton(onClick = { vm.switchAccount(slot) }) {
            Text(tr("Wechseln zu {x1} · {x2}", "x1" to account.display.ifBlank { account.email }, "x2" to account.server.removePrefix("https://")))
        }
    }
    OutlinedButton(onClick = vm::addAccount) { Text(tr("Weiteres Konto verbinden")) }
}

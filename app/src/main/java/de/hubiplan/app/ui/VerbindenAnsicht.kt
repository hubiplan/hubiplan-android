package de.hubiplan.app.ui

import android.content.ActivityNotFoundException
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import de.hubiplan.app.data.passwordResetUrl
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import de.hubiplan.app.tr
import androidx.compose.ui.text.input.ImeAction

@Composable
fun ConnectScreen(state: ConnectState, vm: AppViewModel) {
    // Lizenzen auch ohne Anmeldung (Lizenzaudit 31.10.2026, L01)
    var licenses by rememberSaveable { mutableStateOf(false) }
    // Nach einem Fehler mit bekannter Adresse gleich das Anmeldeformular zeigen
    var withPassword by rememberSaveable { mutableStateOf(state.server.isNotBlank()) }
    var withPasskey by rememberSaveable { mutableStateOf(false) }
    var withBrowser by rememberSaveable { mutableStateOf(false) }
    var browserError by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    // Anmeldung im Browser mit Prüfwert (Gesamtaudit 15.11., APP-01)
    val openBrowserLogin: (String) -> Unit = { server ->
        vm.browserLoginUrl(server)?.let { url ->
            browserError = try {
                uriHandler.openUri(url)
                false
            } catch (_: IllegalArgumentException) {
                true
            } catch (_: ActivityNotFoundException) {
                true
            } catch (_: SecurityException) {
                true
            }
        }
    }
    if (licenses) {
        LicensesPage(onClose = { licenses = false })
        return
    }
    val scanContext = LocalContext.current
    var scanProblem by remember { mutableStateOf<String?>(null) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val code = result.contents
        if (code != null) vm.scanned(code)
        else scanProblem = scanWithoutResult(scanContext, tr("Oder melde dich mit E-Mail und Passwort an."))
    }
    ScanProblemDialog(scanProblem) { scanProblem = null }
    state.pendingPairing?.let { link ->
        AlertDialog(
            onDismissRequest = vm::cancelPairing,
            title = { Text(tr("Mit dieser Adresse verbinden?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    Text(link.server.removePrefix("https://"), style = MaterialTheme.typography.titleMedium)
                    Text(
                        tr("Verbinde die App nur, wenn das die Adresse deines Vereins ist und du den QR-Code oder Link selbst gerade im Browser erzeugt hast."),
                    )
                }
            },
            confirmButton = { Button(onClick = vm::confirmPairing) { Text(tr("Ja, verbinden")) } },
            dismissButton = { TextButton(onClick = vm::cancelPairing) { Text(tr("Abbrechen")) } },
        )
    }
    state.pendingBrowserStart?.let { server ->
        if (vm.isKnownServer(server)) {
            // Schon mit dieser Adresse verbunden: keine Rückfrage nötig
            LaunchedEffect(server) { openBrowserLogin(server) }
        } else {
            AlertDialog(
                onDismissRequest = vm::cancelBrowserStart,
                title = { Text(tr("Bei dieser Adresse anmelden?")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        Text(server.removePrefix("https://"), style = MaterialTheme.typography.titleMedium)
                        Text(tr("Melde dich nur an, wenn das die Adresse deines Vereins ist und du den Link selbst gerade im Browser geöffnet hast."))
                    }
                },
                confirmButton = { Button(onClick = { openBrowserLogin(server) }) { Text(tr("Ja, im Browser anmelden")) } },
                dismissButton = { TextButton(onClick = vm::cancelBrowserStart) { Text(tr("Abbrechen")) } },
            )
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(Abstand.gross),
                verticalArrangement = Arrangement.spacedBy(Abstand.rand),
            ) {
                Text("HUBIplan", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                if (state.adding) {
                    Text(
                        tr("Weiteres Konto verbinden, zum Beispiel für einen zweiten Verein mit eigener HUBIplan-Adresse. Für weitere Einheiten derselben Adresse ist kein zweites Konto nötig."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true))
                }
                if (state.pendingSession != null) {
                    SecondFactor(state, vm)
                    return@Column
                }
                // Beide Wege gleichrangig; auf nur einem Telefon führt der Knopf im Browser
                // „In der HUBIplan-App öffnen“ direkt hierher (UX-Audit 08.11. X-04)
                Text(tr("Wie möchtest du dich verbinden?"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                ConnectChoice(
                    title = tr("QR-Code von einem anderen Bildschirm scannen"),
                    hint = tr("Im Browser, z. B. am Computer, unter „Mein Konto › App & andere Instanzen“ auf „App verbinden“ tippen."),
                    selected = false,
                    enabled = !state.busy,
                ) {
                    vm.clearError()
                    scanner.launch(
                        ScanOptions()
                            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            .setPrompt(tr("QR-Code aus „Mein Konto“ scannen"))
                            .setBeepEnabled(false)
                            .setOrientationLocked(false),
                    )
                }
                ConnectChoice(
                    title = tr("Mit E-Mail und Passwort anmelden"),
                    hint = tr("Mit der Adresse deines Vereins und deinen Zugangsdaten aus HUBIplan."),
                    selected = withPassword,
                    enabled = !state.busy,
                ) { withPassword = !withPassword; withPasskey = false }
                if (withPassword) PasswordLogin(state, vm::login)
                ConnectChoice(
                    title = tr("Mit Passkey anmelden"),
                    hint = tr("Mit Fingerabdruck, Gesicht oder PIN, wenn du im Browser schon einen Passkey eingerichtet hast."),
                    selected = withPasskey,
                    enabled = !state.busy,
                ) { withPasskey = !withPasskey; withPassword = false }
                if (withPasskey) PasskeyLogin(state) { server -> vm.loginWithPasskey(server, context) }
                ConnectChoice(
                    title = tr("Im Browser anmelden"),
                    hint = tr("Anmeldung auf der Seite deines Vereins, auch mit Passkey; danach kommst du automatisch in die App zurück."),
                    selected = withBrowser,
                    enabled = !state.busy,
                ) { withBrowser = !withBrowser; withPassword = false; withPasskey = false }
                if (withBrowser) {
                    PasskeyLogin(state, buttonLabel = tr("Anmeldeseite öffnen"), onLogin = openBrowserLogin)
                    if (browserError) {
                        Text(
                            tr("Der Browser ließ sich nicht öffnen."),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.announce(urgent = true),
                        )
                    }
                }
                Text(
                    tr("Nur ein Gerät? Öffne HUBIplan im Browser des Geräts, dann „Mein Konto › App & andere Instanzen“ und tippe auf „In der HUBIplan-App öffnen“."),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.adding) {
                    TextButton(onClick = vm::cancelAdd, enabled = !state.busy) { Text(tr("Abbrechen, zurück zum bisherigen Konto")) }
                }
                TextButton(onClick = { licenses = true }) { Text(tr("Lizenzen")) }
            }
        }
    }
}

/** Ein Weg zum Verbinden: großer Knopf mit Erklärung darunter, beide Wege gleich gewichtet. */
@Composable
private fun ConnectChoice(title: String, hint: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else CardDefaults.outlinedCardBorder(enabled),
    ) {
        Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.eng)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(hint, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Anmelden mit Passkey: nur die Adresse, den Rest erledigt das Telefon. */
@Composable
internal fun PasskeyLogin(state: ConnectState, buttonLabel: String = tr("Passkey wählen"), onLogin: (String) -> Unit) {
    var server by rememberSaveable { mutableStateOf(state.server.removePrefix("https://")) }
    var missing by rememberSaveable { mutableStateOf(false) }
    val serverFocus = remember { FocusRequester() }
    OutlinedTextField(
        value = server,
        onValueChange = { server = it; missing = false },
        label = { Text(tr("Adresse von HUBIplan")) },
        placeholder = { Text("verein.example.de") },
        singleLine = true,
        isError = missing,
        supportingText = if (missing) {
            { Text(tr("Bitte die Adresse deines Vereins eingeben."), modifier = Modifier.announce(urgent = true)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { if (server.isBlank()) missing = true else onLogin(server) }),
        modifier = Modifier.fillMaxWidth().focusRequester(serverFocus),
    )
    OutlinedButton(
        onClick = {
            if (server.isBlank()) {
                missing = true
                serverFocus.requestFocus()
            } else {
                onLogin(server)
            }
        },
        enabled = !state.busy,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(buttonLabel) }
}

/** Welche Anmeldefelder fehlen (Reihenfolge wie auf dem Bildschirm). */
internal enum class LoginField { SERVER, EMAIL, PASSWORD }

internal fun missingLoginFields(server: String, email: String, password: String): List<LoginField> = buildList {
    if (server.isBlank()) add(LoginField.SERVER)
    if (email.isBlank()) add(LoginField.EMAIL)
    if (password.isEmpty()) add(LoginField.PASSWORD)
}

/**
 * Anmelden und „Passwort vergessen?“ bleiben immer antippbar (außer während einer Anfrage).
 * Fehlt etwas, steht der Hinweis am Feld, das Feld bekommt den Fokus und der Hinweis wird
 * vorgelesen, statt dass der Knopf stumm gesperrt ist (UX-Audit 08.11. A-12).
 */
@Composable
internal fun PasswordLogin(state: ConnectState, onLogin: (String, String, String) -> Unit) {
    var server by rememberSaveable { mutableStateOf(state.server.removePrefix("https://")) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    // Felder, zu denen nach einem Tippen ein Hinweis steht
    var missing by rememberSaveable { mutableStateOf(emptyList<LoginField>()) }
    var serverHint by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val autofillManager = LocalAutofillManager.current
    val recoveryUrl = passwordResetUrl(server)
    var browserError by rememberSaveable { mutableStateOf(false) }
    val serverFocus = remember { FocusRequester() }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    fun focus(field: LoginField) = when (field) {
        LoginField.SERVER -> serverFocus
        LoginField.EMAIL -> emailFocus
        LoginField.PASSWORD -> passwordFocus
    }.requestFocus()
    val serverError = when {
        LoginField.SERVER in missing -> tr("Bitte die Adresse deines Vereins eingeben.")
        serverHint && recoveryUrl == null -> tr("Gib zuerst die gültige HTTPS-Adresse deines Vereins ein, z. B. verein.example.de.")
        else -> null
    }
    val submit: () -> Unit = {
        missing = missingLoginFields(server, email, password)
        if (missing.isEmpty()) {
            // Passwortmanager bietet an, die Anmeldung zu speichern (A-05)
            autofillManager?.commit()
            onLogin(server, email, password)
        } else {
            focus(missing.first())
        }
    }
    OutlinedTextField(
        value = server,
        onValueChange = { server = it; browserError = false; missing = missing - LoginField.SERVER },
        label = { Text(tr("Adresse von HUBIplan")) },
        placeholder = { Text("verein.example.de") },
        singleLine = true,
        isError = serverError != null,
        supportingText = serverError?.let { { Text(it, modifier = Modifier.announce(urgent = true)) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth().focusRequester(serverFocus),
    )
    val emailError = LoginField.EMAIL in missing
    OutlinedTextField(
        value = email,
        onValueChange = { email = it; missing = missing - LoginField.EMAIL },
        label = { Text(tr("E-Mail")) },
        singleLine = true,
        isError = emailError,
        supportingText = if (emailError) {
            { Text(tr("Bitte deine E-Mail-Adresse eingeben."), modifier = Modifier.announce(urgent = true)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth().focusRequester(emailFocus).autofill(ContentType.Username),
    )
    val passwordError = LoginField.PASSWORD in missing
    // Eingabetaste am letzten Feld meldet an; Passwort lässt sich anzeigen (AND-09)
    PasswordField(
        value = password,
        onValueChange = { password = it; missing = missing - LoginField.PASSWORD },
        label = tr("Passwort"),
        isError = passwordError,
        supportingText = if (passwordError) {
            { Text(tr("Bitte dein Passwort eingeben."), modifier = Modifier.announce(urgent = true)) }
        } else {
            null
        },
        imeAction = ImeAction.Go,
        onImeAction = submit,
        modifier = Modifier.fillMaxWidth().focusRequester(passwordFocus).autofill(ContentType.Password),
    )
    OutlinedButton(
        onClick = submit,
        enabled = !state.busy,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(tr("Anmelden")) }
    TextButton(
        onClick = {
            browserError = false
            val url = recoveryUrl
            if (url == null) {
                serverHint = true
                serverFocus.requestFocus()
                return@TextButton
            }
            serverHint = false
            try {
                uriHandler.openUri(url)
            } catch (_: IllegalArgumentException) {
                browserError = true
            } catch (_: ActivityNotFoundException) {
                browserError = true
            } catch (_: SecurityException) {
                browserError = true
            }
        },
        enabled = !state.busy,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(tr("Passwort vergessen? Im Browser zurücksetzen")) }
    if (serverError == null) {
        Text(
            if (recoveryUrl == null) tr("Gib zuerst die gültige HTTPS-Adresse deines Vereins ein, z. B. verein.example.de.")
            else tr("Setze dein Passwort auf der Vereinsseite im Browser zurück. Kehre danach zur App zurück und melde dich mit dem neuen Passwort an."),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (browserError && recoveryUrl != null) {
        Text(
            tr("Der Browser konnte nicht geöffnet werden. Öffne diese Adresse in einem Browser und kehre danach zur App zurück:"),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.announce(urgent = true),
        )
        SelectionContainer { Text(recoveryUrl) }
    }
}

@Composable
private fun SecondFactor(state: ConnectState, vm: AppViewModel) {
    var code by rememberSaveable { mutableStateOf("") }
    Text(tr("Zwei-Faktor-Anmeldung"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    Text(tr("Bitte den Code aus deiner Authenticator-App oder einen Wiederherstellungscode eingeben."))
    // Konten, deren einziger zweiter Faktor ein Passkey ist, haben keinen Code aus einer App
    Text(
        tr("Hast du nur einen Passkey eingerichtet? Dann tippe auf „Abbrechen“ und wähle „Mit Passkey anmelden“."),
        style = MaterialTheme.typography.bodySmall,
    )
    OutlinedTextField(
        value = code,
        onValueChange = { code = it },
        label = { Text(tr("Code")) },
        singleLine = true,
        // Wiederherstellungscodes enthalten Buchstaben: keine reine Zahlentastatur (UX-Evaluation 04.12.)
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Ascii,
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { if (code.isNotBlank()) vm.secondFactor(code) }),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = { vm.secondFactor(code) },
        enabled = !state.busy && code.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(tr("Bestätigen")) }
    TextButton(onClick = vm::cancelSecondFactor) { Text(tr("Abbrechen")) }
}

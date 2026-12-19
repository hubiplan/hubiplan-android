package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hubiplan.app.data.Api
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.MemberTodo
import de.hubiplan.app.data.TodoTarget
import de.hubiplan.app.data.memberAccess
import de.hubiplan.app.tr
import kotlinx.coroutines.launch
import de.hubiplan.app.logik.Problem
import de.hubiplan.app.logik.problem

/** Mitgliedersicht ohne Vorstandsschlüssel; Inhalte werden nie auf Datenträger gespeichert. */
@Composable
fun MemberTodosPane(main: Screen.Main, vm: AppViewModel, openHelpers: Boolean = false, onHelpersOpened: () -> Unit = {}) {
    val target by vm.selectedTodo.collectAsStateWithLifecycle()
    val portalTarget = target?.takeIf { it.scope == "p" }
    val access = if (portalTarget != null) portalTarget.memberAccess(main.me?.portal.orEmpty()) else main.access
    if (access == null) {
        Column(Modifier.padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.mittel)) {
            Text(tr("Die Aufgabe ist nicht mehr verfügbar oder nicht freigegeben."))
            BackHead { vm.selectTodo(null) }
        }
        return
    }
    if (!access.hasTodos && !access.hasHelpers) {
        Text(tr("{club} nutzt keine Aufgaben.", "club" to access.title), Modifier.padding(Abstand.rand))
        return
    }
    // Ein anderes Konto oder ein anderer Mitgliedszugang besitzt einen neuen Ansichtsbaum.
    key(main.account.server, main.account.deviceId, main.account.generation, access.id) {
        val api = remember(main.account) { Api(main.account.server, main.account.token) }
        // Helferdienste als zweite Ansicht im selben Reiter (höchstens fünf Ziele in der Leiste)
        var helpers by rememberSaveable(access.id) { mutableStateOf(false) }
        // „Helferdienste“ unter „Ich“ führt hierher (Konzept app-ich, Entscheidung 4)
        LaunchedEffect(openHelpers) {
            if (openHelpers) {
                helpers = true
                onHelpersOpened()
            }
        }
        val withHelpers = access.hasHelpers && portalTarget == null
        // Ohne Modul Aufgaben bleiben nur die Helferdienste
        val onlyHelpers = withHelpers && !access.hasTodos
        val switch: (@Composable () -> Unit)? = if (withHelpers && !onlyHelpers) {
            { TaskSwitch(helpers) { helpers = it } }
        } else null
        // Helferdienste ohne Liste und Detail: Lesebreite wie die übrigen Reiter
        if (withHelpers && (helpers || onlyHelpers)) Lesebreite { MemberHelpers(api, access.id, main.account.server, vm) { switch?.invoke() } }
        else MemberTaskList(api, access.id, portalTarget?.todoId, main.account.server, vm, switch)
    }
}

@Composable
private fun MemberTaskList(api: Api, access: Int, selected: Int?, server: String, vm: AppViewModel,
    switch: (@Composable () -> Unit)? = null) {
    // Liste bleibt beim Aktualisieren sichtbar; Ziehen lädt neu (UX-Audit 08.11. A-02)
    val todos = remember { Loadable<List<MemberTodo>>() }
    var done by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) todos.reload() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(api, access, todos.tick) {
        todos.load(vm::deviceRevoked) { api.memberTodos(access).items }
    }
    ListDetail(
        hasDetail = selected != null,
        onBack = { vm.selectTodo(null) },
        emptyDetail = tr("Aufgabe auswählen"),
        list = {
            LoadableList(
                todos,
                empty = tr("Keine Aufgaben in dieser Ansicht."),
                isEmpty = { rows -> rows.none { (it.status == "done") == done } },
                emptySymbol = Strich.AUFGABEN,
                header = {
                    Text(tr("Aufgaben"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading().padding(Abstand.rand))
                    switch?.invoke()
                    Text(tr("Für dich freigegebene Aufgaben und offene Angebote deines Vereins oder deiner Gruppe."), modifier = Modifier.padding(horizontal = Abstand.rand))
                    Row(Modifier.padding(horizontal = Abstand.rand), horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        FilterChip(selected = !done, onClick = { done = false }, label = { Text(tr("Offen")) })
                        FilterChip(selected = done, onClick = { done = true }, label = { Text(tr("Erledigt")) })
                    }
                },
            ) { current ->
                val visible = current.filter { (it.status == "done") == done }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(visible, key = { it.id }) { todo ->
                        ListItem(headlineContent = { Text(todo.title) },
                            supportingContent = { Text(todo.dueLabel.ifBlank { tr("ohne Frist") }) },
                            modifier = Modifier.openRow { vm.selectTodo(TodoTarget("p", access, todo.id)) })
                        HorizontalDivider()
                    }
                }
            }
        },
        detail = {
            selected?.let { id -> MemberTaskDetail(api, access, id, server, todos.tick, vm,
                onBack = { vm.selectTodo(null) }, onChanged = { todos.reload() },
                onInvalidated = { problem -> todos.value = null; todos.problem = problem }) }
        },
    )
}

@Composable
private fun MemberTaskDetail(api: Api, access: Int, id: Int, server: String, reloadKey: Int,
    vm: AppViewModel, onBack: () -> Unit, onChanged: () -> Unit, onInvalidated: (Problem) -> Unit) {
    var task by remember(api, access, id) { mutableStateOf<MemberTodo?>(null) }
    var error by remember(api, access, id) { mutableStateOf<Problem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val actionMessages = LocalActionMessages.current
    LaunchedEffect(api, access, id, reloadKey, reload) {
        task = null
        error = null
        try { task = api.memberTodo(access, id) }
        catch (e: ApiException) {
            if (e.status == 401) vm.deviceRevoked(e) else {
                val problem = e.problem()
                error = problem; onInvalidated(problem)
            }
        }
    }
    var notice by remember(api, access, id) { mutableStateOf<String?>(null) }
    val viewer = rememberViewer(vm)
    fun change(action: String) {
        val current = task ?: return
        if (busy) return
        busy = true
        error = null
        notice = null
        scope.launch {
            try {
                task = if (action == "claim" || action == "release")
                    api.claimMemberTodo(access, id, current.version, action == "claim")
                else api.completeMemberTodo(access, id, current.version, current.status != "done")
                notice = when (action) {
                    "claim" -> tr("Aufgabe übernommen.")
                    "release" -> tr("Übernahme freigegeben.")
                    else -> if (task?.status == "done") tr("Aufgabe erledigt.") else tr("Aufgabe wieder geöffnet.")
                }
                onChanged()
            } catch (e: ApiException) {
                when (e.status) {
                    401 -> { task = null; vm.deviceRevoked(e) }
                    // Aufgabe weg oder inzwischen geändert: neu laden
                    404, 409, 410 -> { task = null; val problem = e.problem(); error = problem; onInvalidated(problem) }
                    // Sonst (Funkloch, Serverfehler): Aufgabe bleibt stehen, Hinweis unten (AND-24)
                    else -> {
                        val text = e.problem().text
                        if (actionMessages != null) actionMessages.show(text, error = true) else notice = text
                    }
                }
            } finally { busy = false }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Abstand.rand), verticalArrangement = Arrangement.spacedBy(Abstand.mittel)) {
        BackHead(enabled = !busy, onBack = onBack)
        error?.let { ProblemNotice(it, onRetry = if (busy) null else ({ reload++ }), inset = false) }
        if (task == null && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        ActionNotice(notice) { notice = null }
        task?.let { current ->
            Text(current.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
            Text(if (current.status == "done") tr("Erledigt") else tr("Offen"))
            Text(current.dueLabel.ifBlank { tr("ohne Frist") })
            if (current.description.isNotBlank()) Text(current.description)
            if (current.claimed) Text(if (current.claimedByMe) tr("Von dir übernommen") else tr("Bereits übernommen"))
            if (current.canClaim) Button(onClick = { change("claim") }, enabled = !busy) { Text(tr("Aufgabe übernehmen")) }
            if (current.claimedByMe && current.status == "open") TextButton(onClick = { change("release") }, enabled = !busy) { Text(tr("Übernahme freigeben")) }
            if (current.canComplete) Button(onClick = { change("status") }, enabled = !busy) { Text(if (current.status == "done") tr("Wieder öffnen") else tr("Erledigen")) }
            if (current.attachments.isNotEmpty()) {
                Text(tr("Anhänge"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
                // In der App öffnen, wo der Server die Datei bereithält (AND-15)
                current.attachments.forEach { file ->
                    if (file.available) {
                        TextButton(
                            onClick = { viewer.open(file.name, mimeOf(file.name)) { it.todoAttachment(access, id, file.id) } },
                            enabled = !viewer.busy,
                        ) { Text(file.name) }
                    } else {
                        Text(file.name)
                    }
                }
                if (viewer.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                viewer.message?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.announce(urgent = true)) }
                TextButton(onClick = { openInBrowser(context, "$server/mein-bereich/aufgaben?zugang=$access&aufgabe=$id", actionMessages) }) {
                    Text(tr("Mit Anhängen im Browser öffnen"))
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

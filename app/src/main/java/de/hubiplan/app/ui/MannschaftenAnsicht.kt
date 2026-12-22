package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.Choice
import de.hubiplan.app.data.MatchResult
import de.hubiplan.app.data.MatchSquadRow
import de.hubiplan.app.data.MatchSummary
import de.hubiplan.app.data.MatchVote
import de.hubiplan.app.data.MyTeams
import de.hubiplan.app.data.PortalTeam
import de.hubiplan.app.data.TeamPoll
import de.hubiplan.app.data.TeamPollOption
import de.hubiplan.app.data.TeamMatch
import de.hubiplan.app.logik.Problem
import de.hubiplan.app.logik.formatDayTime
import de.hubiplan.app.logik.formatWhen
import de.hubiplan.app.logik.problem
import de.hubiplan.app.tr
import de.hubiplan.app.trn
import kotlinx.coroutines.launch

/** Kurzstand rechts neben „Mannschaften“: offene Zusagen und Verfügbarkeitsabfragen. */
internal fun teamsSummary(open: Int): String =
    if (open > 0) trn("{n} Abfrage wartet auf deine Antwort", "{n} Abfragen warten auf deine Antwort", open)
    else tr("Spiele, Zu- und Absagen")

/** „3 können, 1 vielleicht, 2 können nicht“ */
internal fun pollOptionCounts(o: TeamPollOption): String = tr(
    "{ja} können, {vielleicht} vielleicht, {nein} können nicht",
    "ja" to o.yes.toString(), "vielleicht" to o.maybe.toString(), "nein" to o.no.toString(),
)

/** Antippen der gewählten Antwort nimmt sie zurück, sonst gilt die neue. */
internal fun nextPollAnswer(current: String?, tapped: String): String = if (current == tapped) "" else tapped

/** Ampel wie im Browser: reicht, knapp, zu wenige. */
internal fun lightLabel(light: String): String = when (light) {
    "green" -> tr("reicht")
    "yellow" -> tr("knapp")
    "red" -> tr("zu wenige")
    else -> ""
}

/** „Ergebnis 3:1 · Sieg“, leer ohne Ergebnis */
internal fun resultLine(r: MatchResult?): String {
    if (r == null || r.text.isBlank()) return ""
    val how = when (r.outcome) {
        "win" -> tr("Sieg")
        "draw" -> tr("Unentschieden")
        "loss" -> tr("Niederlage")
        else -> ""
    }
    val line = tr("Ergebnis {ergebnis}", "ergebnis" to r.text)
    return if (how.isBlank()) line else "$line · $how"
}

/** „8 zugesagt, 1 vielleicht, 2 abgesagt, 3 offen · knapp“ */
internal fun summaryText(s: MatchSummary): String {
    val counts = tr(
        "{yes} zugesagt, {maybe} vielleicht, {no} abgesagt, {open} offen",
        "yes" to s.yes.toString(), "maybe" to s.maybe.toString(), "no" to s.no.toString(), "open" to s.open.toString(),
    )
    val light = lightLabel(s.light)
    return if (light.isBlank()) counts else "$counts · $light"
}

/** Beschriftung aus einer Auswahlliste des Servers; ohne Treffer der Wert selbst. */
internal fun choiceLabel(choices: List<Choice>, value: String): String =
    choices.firstOrNull { it.value == value }?.label ?: value

/** Nächster Zustand einer Nominierung beim Antippen: nicht dabei → nominiert → Ersatz → nicht dabei. */
internal fun nextSquadStatus(current: String?): String? = when (current) {
    null -> "nominated"
    "nominated" -> "reserve"
    else -> null
}

/**
 * Mannschaften unter „Ich“ (HUBIplan Mannschaften): die nächsten Spiele der eigenen Mannschaften,
 * Zu- oder Absage (Eltern für ihr Kind), die Ampel der Zusagen und die bekanntgegebene Aufstellung.
 * Trainer sehen alle Antworten und stellen die Aufstellung auf. Wie unter „Mein Bereich ›
 * Mannschaften“ im Browser; Spiele anlegen und den Kader pflegen geht dort.
 *
 * [staff]: Mitarbeitende leiten die Mannschaft, stehen aber nicht im Kader und antworten nicht.
 */
@Composable
internal fun MannschaftenSection(base: String, vm: AppViewModel, staff: Boolean = false) {
    var data by remember(base) { mutableStateOf<MyTeams?>(null) }
    var error by remember(base) { mutableStateOf<Problem?>(null) }
    var attempt by remember(base) { mutableIntStateOf(0) }
    var notice by remember(base) { mutableStateOf<String?>(null) }
    var open by remember(base) { mutableStateOf<TeamMatch?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(base, attempt) {
        val api = vm.api() ?: return@LaunchedEffect
        try {
            data = api.myTeams(base)
            error = null
        } catch (e: ApiException) {
            if (e.status == 401) vm.deviceRevoked(e) else error = e.problem()
        }
    }
    fun act(done: String?, action: suspend (de.hubiplan.app.data.Api) -> Unit) {
        val api = vm.api() ?: return
        if (busy) return
        busy = true
        notice = null
        error = null
        scope.launch {
            try {
                action(api)
                notice = done
            } catch (e: ApiException) {
                if (e.status == 401) vm.deviceRevoked(e) else error = e.problem()
            } finally {
                busy = false
            }
        }
    }
    fun vote(m: TeamMatch, player: Int?) {
        act(if (player == null) tr("Stimme zurückgenommen.") else tr("Danke für deine Stimme.")) {
            it.voteMatch(base, m.id, player)
            attempt++
        }
    }
    SectionColumn {
        error?.let { ProblemNotice(it, onRetry = { attempt++ }, inset = false) }
        ActionNotice(notice) { notice = null }
        val d = data
        if (d == null) {
            if (error == null) Loading()
            return@SectionColumn
        }
        val current = open
        if (current != null) {
            SquadCard(
                current, d, busy,
                onSave = { rows -> act(tr("Aufstellung gespeichert.")) { open = it.saveSquad(base, current.id, rows) } },
                onPublish = {
                    act(tr("Aufstellung bekanntgegeben.")) {
                        open = it.publishSquad(base, current.id)
                        attempt++
                    }
                },
                onClose = {
                    open = null
                    attempt++
                },
            )
            return@SectionColumn
        }
        if (d.guardian) {
            Text(tr("Du antwortest für dein Kind."), style = MaterialTheme.typography.bodySmall)
        }
        if (d.teams.isEmpty()) {
            Text(if (staff) tr("Du leitest gerade keine Mannschaft.") else tr("Du stehst gerade in keinem Kader."))
        }
        d.teams.forEach { team ->
            TeamHeader(team)
            // Mitarbeitende werten Abfragen im Browser aus
            if (!staff) team.polls.forEach { p ->
                PollCard(p, busy) { option, answer ->
                    act(if (answer.isBlank()) tr("Antwort zurückgenommen.") else tr("Danke für deine Antwort.")) {
                        it.answerPoll(base, p.id, option, answer)
                        attempt++
                    }
                }
            }
            if (team.nextMatches.isEmpty()) {
                Text(tr("Keine kommenden Spiele."))
            }
            team.nextMatches.forEach { m ->
                MatchCard(
                    m, d, team, busy,
                    antwortet = !staff,
                    onReply = { answer, note ->
                        act(if (answer.isBlank()) tr("Antwort zurückgenommen.") else tr("Danke für deine Antwort.")) {
                            it.replyMatch(base, m.id, answer, note)
                            attempt++
                        }
                    },
                    onManage = { act(null) { open = it.teamMatch(base, m.id) } },
                    onVote = { player -> vote(m, player) },
                )
            }
            team.voteMatches.forEach { m ->
                MatchCard(
                    m, d, team, busy,
                    antwortet = !staff,
                    onReply = { _, _ -> },
                    onManage = { act(null) { open = it.teamMatch(base, m.id) } },
                    onVote = { player -> vote(m, player) },
                )
            }
        }
    }
}

@Composable
private fun TeamHeader(team: PortalTeam) {
    Text(team.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
    val line = listOf(team.league, team.ageGroup).filter { it.isNotBlank() }.joinToString(" · ")
    if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall)
}

/** Verfügbarkeitsabfrage: je Termin „kann“, „vielleicht“ oder „kann nicht“ (Eltern für ihr Kind). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PollCard(p: TeamPoll, busy: Boolean, onAnswer: (Int, String) -> Unit) {
    Flaechenkarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Abstand.mittel), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            Text(tr("Verfügbarkeit: {titel}", "titel" to p.title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
            if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall)
            p.deadline?.let { Text(tr("Antworten bis {datum}", "datum" to formatDayTime(it)), style = MaterialTheme.typography.bodySmall) }
            p.options.forEach { o ->
                val mine = p.myAnswers[o.id.toString()]
                val head = if (o.label.isNotBlank()) "${formatDayTime(o.startsAt)} · ${o.label}" else formatDayTime(o.startsAt)
                Text(head, style = MaterialTheme.typography.titleSmall)
                Text(pollOptionCounts(o), style = MaterialTheme.typography.bodySmall)
                if (p.open) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                        listOf("yes" to tr("kann"), "maybe" to tr("vielleicht"), "no" to tr("kann nicht")).forEach { (value, label) ->
                            val description = "$head: $label"
                            if (mine == value) {
                                Button(
                                    onClick = { onAnswer(o.id, nextPollAnswer(mine, value)) },
                                    enabled = !busy,
                                    modifier = Modifier.semantics { contentDescription = description },
                                ) { Text(label) }
                            } else {
                                OutlinedButton(
                                    onClick = { onAnswer(o.id, nextPollAnswer(mine, value)) },
                                    enabled = !busy,
                                    modifier = Modifier.semantics { contentDescription = description },
                                ) { Text(label) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchCard(
    m: TeamMatch,
    d: MyTeams,
    team: PortalTeam,
    busy: Boolean,
    antwortet: Boolean = true,
    onReply: (String, String) -> Unit,
    onManage: () -> Unit,
    onVote: (Int?) -> Unit = {},
) {
    var note by remember(m.id, m.myReply) { mutableStateOf(m.myReply?.note ?: "") }
    Flaechenkarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Abstand.mittel), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            Text(m.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
            if (m.startsAt.isNotBlank()) Text(formatWhen(m.startsAt, m.endsAt.ifBlank { m.startsAt }, false))
            if (m.status != "scheduled" && m.status != "played") {
                Text(choiceLabel(d.statuses, m.status), color = MaterialTheme.colorScheme.error)
            }
            val result = resultLine(m.result)
            if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.titleSmall)
            val place = listOf(m.location, m.address).filter { it.isNotBlank() }.joinToString(", ")
            if (place.isNotBlank()) Text(place, style = MaterialTheme.typography.bodySmall)
            if (m.meetingAt.isNotBlank()) {
                val meet = tr("Treffpunkt {zeit} Uhr", "zeit" to m.meetingAt)
                Text(if (m.meetingPoint.isNotBlank()) "$meet, ${m.meetingPoint}" else meet, style = MaterialTheme.typography.bodySmall)
            }
            if (m.note.isNotBlank()) Text(m.note, style = MaterialTheme.typography.bodySmall)
            Text(summaryText(m.summary), style = MaterialTheme.typography.bodySmall)
            if (m.open && antwortet) {
                Text(tr("Zu- oder Absage"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    listOf("yes" to tr("Zusage"), "maybe" to tr("Vielleicht"), "no" to tr("Absage")).forEach { (value, label) ->
                        if (m.myReply?.answer == value) {
                            Button(onClick = { onReply(value, note) }, enabled = !busy) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { onReply(value, note) }, enabled = !busy) { Text(label) }
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text(tr("Bemerkung (freiwillig)")) },
                    placeholder = { Text(tr("z. B. komme später")) },
                    keyboardOptions = FREITEXT,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (m.myReply != null) {
                    TextButton(onClick = { onReply("", "") }, enabled = !busy) { Text(tr("Antwort zurücknehmen")) }
                }
            } else if (m.myReply != null) {
                Text(tr("Deine Antwort: {antwort}", "antwort" to choiceLabel(d.answers, m.myReply.answer)))
            }
            if (m.squad.isNotEmpty()) {
                Text(tr("Aufstellung"), style = MaterialTheme.typography.titleSmall)
                m.squad.forEach { Text(squadLine(it, d)) }
            }
            m.vote?.takeIf { it.sichtbar }?.let { VoteBlock(it, busy, onVote) }
            if (team.canManage) {
                OutlinedButton(onClick = onManage, enabled = !busy) { Text(tr("Zu- und Absagen")) }
            }
        }
    }
}

/** „2 Stimmen“ bzw. „Mia Mitte (3 Stimmen)“. */
internal fun voteCount(n: Int): String = trn("1 Stimme", "{n} Stimmen", n)

internal fun winnersLine(v: MatchVote): String =
    if (v.winners.isEmpty()) tr("Keine Stimmen abgegeben.")
    else v.winners.joinToString(", ") { "${it.name} (${voteCount(it.votes)})" }

/** Spieler des Spiels: Wahl bis zum Ende, danach das Ergebnis. Erneut tippen nimmt die Stimme zurück. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoteBlock(v: MatchVote, busy: Boolean, onVote: (Int?) -> Unit) {
    Text(tr("Spieler des Spiels"), style = MaterialTheme.typography.titleSmall)
    if (v.closed) {
        Text(winnersLine(v))
        return
    }
    Text(
        tr("Wahl bis {datum} · {stimmen}", "datum" to formatDayTime(v.until), "stimmen" to voteCount(v.votes)),
        style = MaterialTheme.typography.bodySmall,
    )
    if (!v.canVote) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Abstand.klein)) {
        v.candidates.forEach { c ->
            val description = tr("{name} wählen", "name" to c.name)
            if (v.myChoice == c.membership) {
                Button(
                    onClick = { onVote(null) },
                    enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = tr("Stimme für {name} zurücknehmen", "name" to c.name) },
                ) { Text(c.name) }
            } else {
                OutlinedButton(
                    onClick = { onVote(c.membership) },
                    enabled = !busy,
                    modifier = Modifier.semantics { contentDescription = description },
                ) { Text(c.name) }
            }
        }
    }
}

/** „7 Max Muster, Sturm (Startaufstellung)“ bzw. „… (Ersatz)“. */
internal fun squadLine(s: MatchSquadRow, d: MyTeams): String {
    val head = listOf(s.number, s.name).filter { it.isNotBlank() }.joinToString(" ")
    val pos = if (s.position.isNotBlank()) ", ${s.position}" else ""
    val mark = when {
        s.status == "reserve" -> " (${choiceLabel(d.squadStatuses, "reserve")})"
        s.starting -> " (${tr("Startaufstellung")})"
        else -> ""
    }
    return head + pos + mark
}

/** Trainer: alle Antworten, Nominierung antippen (nominiert, Ersatz, nicht dabei), bekanntgeben. */
@Composable
private fun SquadCard(
    m: TeamMatch,
    d: MyTeams,
    busy: Boolean,
    onSave: (List<MatchSquadRow>) -> Unit,
    onPublish: () -> Unit,
    onClose: () -> Unit,
) {
    val state = remember(m.id, m.version, m.squad) {
        mutableStateMapOf<Int, String>().apply { m.squad.forEach { put(it.membership, it.status) } }
    }
    val passMissing = m.passMissing.toSet()
    Flaechenkarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Abstand.mittel), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
            OutlinedButton(onClick = onClose) { Text(tr("Zurück")) }
            Text(m.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
            if (m.startsAt.isNotBlank()) Text(formatWhen(m.startsAt, m.endsAt.ifBlank { m.startsAt }, false))
            Text(summaryText(m.summary), style = MaterialTheme.typography.bodySmall)
            Text(tr("Nominierung und Aufstellung"), style = MaterialTheme.typography.titleSmall)
            Text(tr("Antippen wechselt: nominiert, Ersatz, nicht dabei."), style = MaterialTheme.typography.bodySmall)
            m.replies.forEach { r ->
                val status = state[r.membership]
                val answer = if (r.answer.isBlank()) tr("offen") else choiceLabel(d.answers, r.answer)
                val extra = listOfNotNull(
                    r.note.ifBlank { null },
                    if (r.by == "guardian") tr("von Erziehungsberechtigten") else null,
                    if (r.membership in passMissing) tr("ohne Spielberechtigung") else null,
                ).joinToString(", ")
                val mark = status?.let { choiceLabel(d.squadStatuses, it) } ?: tr("nicht dabei")
                val description = tr("Nominierung von {name}", "name" to r.name) + ": $mark"
                TextButton(
                    onClick = {
                        val next = nextSquadStatus(status)
                        if (next == null) state.remove(r.membership) else state[r.membership] = next
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Text("${r.name}: $answer · $mark")
                        if (extra.isNotBlank()) Text(extra, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Button(
                onClick = {
                    val old = m.squad.associateBy { it.membership }
                    onSave(
                        state.map { (membership, status) ->
                            val before = old[membership]
                            MatchSquadRow(
                                membership = membership,
                                status = status,
                                starting = status == "nominated" && before?.starting == true,
                                number = before?.number ?: "",
                                position = before?.position ?: "",
                            )
                        },
                    )
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(tr("Aufstellung übernehmen")) }
            Text(
                m.squadSentAt?.let { tr("Bekanntgegeben am {datum}", "datum" to formatDayTime(it)) }
                    ?: tr("Noch nicht bekanntgegeben."),
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = onPublish, enabled = !busy && m.squad.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(tr("Aufstellung bekanntgeben"))
            }
        }
    }
}

package de.hubiplan.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Mannschaften im Mitgliederbereich (GET /api/portal/<Zugang>/teams/, Beschreibung in
 * hubiplan/docs/app.md): eigene Mannschaften mit Kader und den nächsten Spielen. Spieler und
 * Eltern sagen zu oder ab; Trainer sehen alle Antworten und stellen die Aufstellung auf.
 */
@Serializable
data class MyTeams(
    val teams: List<PortalTeam> = emptyList(),
    /** Zugang eines Ansprechpartners (Eltern): antwortet für das Kind */
    val guardian: Boolean = false,
    val answers: List<Choice> = emptyList(),
    val statuses: List<Choice> = emptyList(),
    val venues: List<Choice> = emptyList(),
    val kinds: List<Choice> = emptyList(),
    @SerialName("squad_statuses") val squadStatuses: List<Choice> = emptyList(),
)

@Serializable
data class PortalTeam(
    val id: Int,
    val name: String = "",
    @SerialName("short_name") val shortName: String = "",
    val sport: String = "",
    val league: String = "",
    @SerialName("age_group") val ageGroup: String = "",
    @SerialName("can_manage") val canManage: Boolean = false,
    val coaches: List<String> = emptyList(),
    val members: List<TeamMemberRow> = emptyList(),
    @SerialName("next_matches") val nextMatches: List<TeamMatch> = emptyList(),
    /** Beendete Spiele mit laufender oder eben beendeter Wahl „Spieler des Spiels“ */
    @SerialName("vote_matches") val voteMatches: List<TeamMatch> = emptyList(),
    /** Laufende Verfügbarkeitsabfragen (höchstens fünf) */
    val polls: List<TeamPoll> = emptyList(),
)

/**
 * Verfügbarkeitsabfrage: Der Trainer fragt mögliche Termine ab, jede Kaderperson antwortet je
 * Termin mit yes („kann“), maybe oder no. Anlegen und Auswerten geht im Browser.
 */
@Serializable
data class TeamPoll(
    val id: Int,
    val title: String = "",
    val note: String = "",
    val deadline: String? = null,
    val closed: Boolean = false,
    /** Antworten noch möglich (nicht abgeschlossen, Frist nicht vorbei) */
    val open: Boolean = false,
    val players: Int = 0,
    val unanswered: Int = 0,
    val options: List<TeamPollOption> = emptyList(),
    /** Termin-ID (als Text) → eigene Antwort */
    @SerialName("my_answers") val myAnswers: Map<String, String> = emptyMap(),
)

@Serializable
data class TeamPollOption(
    val id: Int,
    @SerialName("starts_at") val startsAt: String = "",
    val label: String = "",
    val yes: Int = 0,
    val maybe: Int = 0,
    val no: Int = 0,
)

@Serializable
data class TeamMemberRow(
    val id: Int,
    val membership: Int,
    val name: String = "",
    val role: String = "",
    @SerialName("role_label") val roleLabel: String = "",
    val number: String = "",
    val position: String = "",
    val me: Boolean = false,
)

@Serializable
data class TeamMatch(
    val id: Int,
    val team: TeamRef,
    val title: String = "",
    val opponent: String = "",
    /** home, away, neutral */
    val venue: String = "",
    val kind: String = "",
    val number: String = "",
    /** scheduled, postponed, cancelled, played */
    val status: String = "",
    @SerialName("starts_at") val startsAt: String = "",
    @SerialName("ends_at") val endsAt: String = "",
    val location: String = "",
    val address: String = "",
    /** Treffpunkt-Uhrzeit „HH:MM“, leer ohne */
    @SerialName("meeting_at") val meetingAt: String = "",
    @SerialName("meeting_point") val meetingPoint: String = "",
    val note: String = "",
    val event: Int = 0,
    val version: Int = 0,
    val summary: MatchSummary = MatchSummary(),
    /** Noch Zu- oder Absage möglich (vor Anpfiff, nicht abgesagt) */
    val open: Boolean = false,
    @SerialName("my_reply") val myReply: MyMatchReply? = null,
    val replies: List<MatchReplyRow> = emptyList(),
    val squad: List<MatchSquadRow> = emptyList(),
    @SerialName("squad_sent_at") val squadSentAt: String? = null,
    /** Kader-Mitglieder ohne gültigen Spielerpass (nur Trainer) */
    @SerialName("pass_missing") val passMissing: List<Int> = emptyList(),
    @SerialName("can_manage") val canManage: Boolean = false,
    /** Ergebnis, sobald eingetragen (Heim zuerst, etwa „3:1 (25:20, …)“) */
    val result: MatchResult? = null,
    /** Spieler des Spiels; null, wenn die Mannschaft nicht abstimmt */
    val vote: MatchVote? = null,
)

/** Abstimmung „Spieler des Spiels“: ab Anpfiff drei Tage, danach das Ergebnis. */
@Serializable
data class MatchVote(
    val open: Boolean = false,
    val until: String = "",
    val closed: Boolean = false,
    /** abgegebene Stimmen */
    val votes: Int = 0,
    @SerialName("can_vote") val canVote: Boolean = false,
    @SerialName("my_choice") val myChoice: Int? = null,
    /** wählbar, ohne die Person selbst */
    val candidates: List<VoteCandidate> = emptyList(),
    /** nach dem Ende: meiste Stimmen (bei Gleichstand mehrere) */
    val winners: List<VoteWinner> = emptyList(),
) {
    /** Was die App zeigt: Wahl, Stand oder Ergebnis; nichts vor dem Anpfiff */
    val sichtbar: Boolean get() = open || closed
}

@Serializable
data class VoteCandidate(val membership: Int, val name: String = "")

@Serializable
data class VoteWinner(val membership: Int, val name: String = "", val votes: Int = 0)

@Serializable
data class MatchResult(
    val text: String = "",
    /** win, draw, loss */
    val outcome: String? = null,
)

@Serializable
data class TeamRef(val id: Int, val name: String = "")

@Serializable
data class MatchSummary(
    val yes: Int = 0,
    val maybe: Int = 0,
    val no: Int = 0,
    val open: Int = 0,
    val players: Int = 0,
    @SerialName("min_players") val minPlayers: Int = 0,
    /** green, yellow, red */
    val light: String = "",
)

@Serializable
data class MyMatchReply(val answer: String = "", val note: String = "", val by: String = "")

@Serializable
data class MatchReplyRow(
    val membership: Int,
    val name: String = "",
    val role: String = "",
    /** yes, no, maybe; leer: noch keine Antwort */
    val answer: String = "",
    val note: String = "",
    val by: String = "",
)

@Serializable
data class MatchSquadRow(
    val membership: Int,
    val name: String = "",
    /** nominated, reserve */
    val status: String = "nominated",
    val starting: Boolean = false,
    val number: String = "",
    val position: String = "",
)

/** Spiele einer Mannschaft (GET …/teams/<id>/matches/, mit `?vergangen=1` die gespielten). */
@Serializable
data class TeamMatchList(
    val matches: List<TeamMatch> = emptyList(),
    @SerialName("can_manage") val canManage: Boolean = false,
)

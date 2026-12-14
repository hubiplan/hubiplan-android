package de.hubiplan.app

import de.hubiplan.app.data.MatchResult
import de.hubiplan.app.data.MatchSquadRow
import de.hubiplan.app.data.MatchSummary
import de.hubiplan.app.data.MyTeams
import de.hubiplan.app.data.PortalAccess
import de.hubiplan.app.data.TeamMatch
import de.hubiplan.app.data.json
import de.hubiplan.app.ui.IchBereich
import de.hubiplan.app.ui.choiceLabel
import de.hubiplan.app.ui.ichBereiche
import de.hubiplan.app.ui.lightLabel
import de.hubiplan.app.ui.nextPollAnswer
import de.hubiplan.app.ui.nextSquadStatus
import de.hubiplan.app.ui.pollOptionCounts
import de.hubiplan.app.ui.resultLine
import de.hubiplan.app.ui.squadLine
import de.hubiplan.app.ui.startBereich
import de.hubiplan.app.ui.summaryText
import de.hubiplan.app.ui.teamsSummary
import de.hubiplan.app.ui.voteCount
import de.hubiplan.app.ui.winnersLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mannschaften unter „Ich“ (HUBIplan Mannschaften); alle Daten erfunden. */
class MannschaftenTest {
    private val teams = """
        {"teams":[{"id":3,"name":"D-Jugend","short_name":"D1","sport":"Fußball","league":"Kreisliga",
          "age_group":"U13","can_manage":true,"coaches":["Erika Muster"],"version":2,
          "members":[{"id":1,"membership":11,"name":"Tom Muster","role":"player","role_label":"Spieler",
                      "number":"7","position":"Sturm","me":false}],
          "next_matches":[{"id":9,"team":{"id":3,"name":"D-Jugend"},"title":"D-Jugend – SV Beispiel",
            "opponent":"SV Beispiel","venue":"home","kind":"league","number":"","status":"scheduled",
            "starts_at":"2099-05-02T10:00:00+02:00","ends_at":"2099-05-02T12:00:00+02:00",
            "location":"Sportplatz","address":"Musterweg 1","meeting_at":"09:15","meeting_point":"Kabine",
            "note":"","event":40,"version":1,"open":true,
            "summary":{"yes":8,"maybe":1,"no":2,"open":3,"players":14,"min_players":9,"light":"yellow"},
            "my_reply":{"answer":"yes","note":"","by":"self"},
            "replies":[{"membership":11,"name":"Tom Muster","role":"player","answer":"no","note":"krank","by":"guardian"}],
            "squad":[{"membership":11,"name":"Tom Muster","status":"nominated","starting":true,"number":"7","position":"Sturm"}],
            "squad_sent_at":"2099-05-01T18:00:00+02:00","asked_at":"2099-04-22T08:00:00+02:00"}]}],
         "guardian":false,
         "answers":[{"value":"yes","label":"Zusage"},{"value":"no","label":"Absage"},{"value":"maybe","label":"Vielleicht"}],
         "statuses":[{"value":"scheduled","label":"geplant"},{"value":"cancelled","label":"abgesagt"}],
         "venues":[{"value":"home","label":"Heimspiel"}],"kinds":[{"value":"league","label":"Punktspiel"}],
         "squad_statuses":[{"value":"nominated","label":"nominiert"},{"value":"reserve","label":"Ersatz"}]}
    """.trimIndent()

    @Test
    fun mannschaftenLesen() {
        val d = json.decodeFromString<MyTeams>(teams)
        val m = d.teams[0].nextMatches[0]
        assertTrue(d.teams[0].canManage)
        assertEquals("yes", m.myReply?.answer)
        assertEquals("09:15", m.meetingAt)
        assertEquals("guardian", m.replies[0].by)
        assertEquals("8 zugesagt, 1 vielleicht, 2 abgesagt, 3 offen · knapp", summaryText(m.summary))
        assertEquals("7 Tom Muster, Sturm (Startaufstellung)", squadLine(m.squad[0], d))
        assertEquals("Tom Muster (Ersatz)", squadLine(MatchSquadRow(11, "Tom Muster", status = "reserve"), d))
        assertEquals("Absage", choiceLabel(d.answers, "no"))
        assertEquals("unbekannt", choiceLabel(d.answers, "unbekannt"))
    }

    @Test
    fun aeltererServerOhneNeueFelder() {
        // Spiel ohne Ampel, Antworten und Aufstellung (etwa ein Spieler ohne Trainerrechte)
        val m = json.decodeFromString<TeamMatch>("""{"id":1,"team":{"id":2}}""")
        assertNull(m.myReply)
        assertFalse(m.open)
        assertEquals("0 zugesagt, 0 vielleicht, 0 abgesagt, 0 offen", summaryText(MatchSummary()))
    }

    @Test
    fun ergebnisZeile() {
        val m = json.decodeFromString<TeamMatch>(
            """{"id":1,"team":{"id":2},"result":{"own":3,"opponent":1,"sets":[],"note":"","text":"3:1","outcome":"win"}}""",
        )
        assertEquals("Ergebnis 3:1 · Sieg", resultLine(m.result))
        assertEquals("Ergebnis 2:2", resultLine(MatchResult(text = "2:2")))
        assertEquals("", resultLine(null))
    }

    @Test
    fun ampelUndNominierung() {
        assertEquals("reicht", lightLabel("green"))
        assertEquals("zu wenige", lightLabel("red"))
        assertEquals("", lightLabel(""))
        assertEquals("nominated", nextSquadStatus(null))
        assertEquals("reserve", nextSquadStatus("nominated"))
        assertNull(nextSquadStatus("reserve"))
    }

    @Test
    fun ichZeigtMannschaftenNurImKader() {
        val on = PortalAccess(5, "Sportverein Musterstadt", teamsEnabled = true, teamsOpen = 2)
        assertTrue(IchBereich.MANNSCHAFTEN in ichBereiche(on))
        assertFalse(IchBereich.MANNSCHAFTEN in ichBereiche(on.copy(teamsEnabled = false)))
        assertEquals("2 Abfragen warten auf deine Antwort", teamsSummary(2))
        assertEquals("Spiele, Zu- und Absagen", teamsSummary(0))
        assertEquals(IchBereich.MANNSCHAFTEN, startBereich("teams"))
    }

    @Test
    fun verfuegbarkeitsabfrage() {
        val data = json.decodeFromString<MyTeams>(
            """
            {"teams":[{"id":3,"name":"D-Jugend","polls":[{"id":5,"title":"Hallenturnier","note":"",
              "deadline":"2099-01-10T20:00:00+01:00","closed":false,"open":true,"players":12,"unanswered":4,
              "options":[{"id":7,"starts_at":"2099-01-20T10:00:00+01:00","label":"","yes":6,"maybe":1,"no":1},
                         {"id":8,"starts_at":"2099-01-27T10:00:00+01:00","label":"Ausweichtermin","yes":2,"maybe":0,"no":5}],
              "my_answers":{"7":"yes"}}]}]}
            """.trimIndent(),
        )
        val poll = data.teams.single().polls.single()
        assertEquals("yes", poll.myAnswers["7"])
        assertNull(poll.myAnswers["8"])
        assertEquals("6 können, 1 vielleicht, 1 können nicht", pollOptionCounts(poll.options.first()))
        assertEquals("", nextPollAnswer("yes", "yes"))
        assertEquals("no", nextPollAnswer("yes", "no"))
        assertEquals("maybe", nextPollAnswer(null, "maybe"))
    }

    @Test
    fun spielerDesSpiels() {
        val data = json.decodeFromString<MyTeams>(
            """
            {"teams":[{"id":3,"name":"D-Jugend","next_matches":[],
              "vote_matches":[
                {"id":9,"team":{"id":3,"name":"D-Jugend"},"title":"D-Jugend – SV Beispiel","starts_at":"2099-05-02T10:00:00+02:00",
                 "vote":{"open":true,"until":"2099-05-05T10:00:00+02:00","closed":false,"votes":3,
                   "can_vote":true,"my_choice":12,"candidates":[{"membership":12,"name":"Mia Mitte"},
                   {"membership":13,"name":"Ben Beispiel"}],"winners":[]}},
                {"id":8,"team":{"id":3,"name":"D-Jugend"},"title":"D-Jugend – TV Muster","starts_at":"2099-04-25T10:00:00+02:00",
                 "vote":{"open":false,"until":"2099-04-28T10:00:00+02:00","closed":true,"votes":5,
                   "can_vote":false,"my_choice":null,"candidates":[],
                   "winners":[{"membership":12,"name":"Mia Mitte","votes":2},{"membership":13,"name":"Ben Beispiel","votes":2}]}},
                {"id":7,"team":{"id":3,"name":"D-Jugend"},"title":"D-Jugend – SC Probe","starts_at":"2099-04-18T10:00:00+02:00","vote":null}]}]}
            """.trimIndent(),
        )
        val (offen, zu, ohne) = data.teams.single().voteMatches
        val v = offen.vote!!
        assertTrue(v.sichtbar && v.canVote)
        assertEquals(12, v.myChoice)
        assertEquals(listOf("Mia Mitte", "Ben Beispiel"), v.candidates.map { it.name })
        assertEquals("3 Stimmen", voteCount(v.votes))
        assertEquals("1 Stimme", voteCount(1))
        assertEquals("Mia Mitte (2 Stimmen), Ben Beispiel (2 Stimmen)", winnersLine(zu.vote!!))
        assertEquals("Keine Stimmen abgegeben.", winnersLine(v.copy(winners = emptyList())))
        assertNull(ohne.vote)
    }
}

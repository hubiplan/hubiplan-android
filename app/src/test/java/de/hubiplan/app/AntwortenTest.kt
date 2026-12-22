package de.hubiplan.app

import de.hubiplan.app.data.AdminChangeRequest
import de.hubiplan.app.data.AdminCompetition
import de.hubiplan.app.data.AdminEvent
import de.hubiplan.app.data.AdminEventList
import de.hubiplan.app.data.AdminOverview
import de.hubiplan.app.data.AdminResponses
import de.hubiplan.app.data.AdminTasks
import de.hubiplan.app.data.ApplicationDetail
import de.hubiplan.app.data.ApplicationList
import de.hubiplan.app.data.AttendanceList
import de.hubiplan.app.data.AwardItem
import de.hubiplan.app.data.BillingInfo
import de.hubiplan.app.data.BirthdayRow
import de.hubiplan.app.data.BookingItem
import de.hubiplan.app.data.BookingPage
import de.hubiplan.app.data.BookingRequests
import de.hubiplan.app.data.BookingWeek
import de.hubiplan.app.data.CardState
import de.hubiplan.app.data.CashReceiptPage
import de.hubiplan.app.data.CircularItem
import de.hubiplan.app.data.DepartmentItem
import de.hubiplan.app.data.DeptMemberDetail
import de.hubiplan.app.data.DuplicateItem
import de.hubiplan.app.data.EventDetail
import de.hubiplan.app.data.EventList
import de.hubiplan.app.data.ExpenseClaim
import de.hubiplan.app.data.ExpenseOverview
import de.hubiplan.app.data.FeeProofOverview
import de.hubiplan.app.data.FieldEntry
import de.hubiplan.app.data.FinanceAccount
import de.hubiplan.app.data.FinanceCategory
import de.hubiplan.app.data.HelperOverview
import de.hubiplan.app.data.HomeTiles
import de.hubiplan.app.data.Instance
import de.hubiplan.app.data.InvoiceItem
import de.hubiplan.app.data.InvoicePage
import de.hubiplan.app.data.JubileeRow
import de.hubiplan.app.data.LanguageState
import de.hubiplan.app.data.LeadLive
import de.hubiplan.app.data.LedCourse
import de.hubiplan.app.data.LedCourses
import de.hubiplan.app.data.LedDuties
import de.hubiplan.app.data.LiveState
import de.hubiplan.app.data.ManageTrainings
import de.hubiplan.app.data.MandateItem
import de.hubiplan.app.data.MandateState
import de.hubiplan.app.data.Me
import de.hubiplan.app.data.MeetingItem
import de.hubiplan.app.data.MeetingLive
import de.hubiplan.app.data.MemberDetail
import de.hubiplan.app.data.MemberPage
import de.hubiplan.app.data.MemberQualification
import de.hubiplan.app.data.MemberRegistration
import de.hubiplan.app.data.MemberTodo
import de.hubiplan.app.data.MemberTodoList
import de.hubiplan.app.data.MemberTraining
import de.hubiplan.app.data.MemberTypeItem
import de.hubiplan.app.data.MyDocuments
import de.hubiplan.app.data.MyEntry
import de.hubiplan.app.data.MyInvoices
import de.hubiplan.app.data.MyMeetings
import de.hubiplan.app.data.MyResults
import de.hubiplan.app.data.ObligationList
import de.hubiplan.app.data.OrderCampaign
import de.hubiplan.app.data.OrderCampaignList
import de.hubiplan.app.data.MyTab
import de.hubiplan.app.data.MyTeams
import de.hubiplan.app.data.OwnAbsences
import de.hubiplan.app.data.PartnerItem
import de.hubiplan.app.data.PhotoState
import de.hubiplan.app.data.PinboardList
import de.hubiplan.app.data.Profile
import de.hubiplan.app.data.QualificationRow
import de.hubiplan.app.data.RankingDetail
import de.hubiplan.app.data.Rankings
import de.hubiplan.app.data.RideDay
import de.hubiplan.app.data.Rows
import de.hubiplan.app.data.ScoreFolders
import de.hubiplan.app.data.Senders
import de.hubiplan.app.data.StandAccess
import de.hubiplan.app.data.StaffList
import de.hubiplan.app.data.StartSeite
import de.hubiplan.app.data.SurveyList
import de.hubiplan.app.data.TeamMatch
import de.hubiplan.app.data.TeamMatchList
import de.hubiplan.app.data.TeamPoll
import de.hubiplan.app.data.TitleItem
import de.hubiplan.app.data.TodoItem
import de.hubiplan.app.data.TodoList
import de.hubiplan.app.data.TrainingDetail
import de.hubiplan.app.data.json
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Die Typen der App passen zu echten Antworten des Servers.
 *
 * HUBIplan zeichnet die Antworten auf, die die App im Mitgliederbereich und in der Verwaltung
 * liest, abgerufen mit dem Geräteschlüssel und dem Vorstandsschlüssel für den Demoverein, auch für eine
 * Untereinheit (dort `backend/config/app_antworten.json`, dazu die
 * Form jeder Antwort in `app_schnittstelle.json`). Die Kopien liegen unter
 * `app/src/test/resources/schnittstelle/`; `scripts/schnittstelle.sh` zieht sie nach.
 * Nur erfundene Daten.
 */
@OptIn(ExperimentalSerializationApi::class)
class AntwortenTest {
    /** Adresse (wie in der Aufzeichnung) und der Typ, mit dem `Api.kt` ihre Antwort liest. */
    private val typen: Map<String, KSerializer<*>> = mapOf(
        "/api/app/v1/instance/" to serializer<Instance>(),
        "/api/app/v1/me/" to serializer<Me>(),
        "/api/app/v1/me/language/" to serializer<LanguageState>(),
        "/api/app/v1/send/" to serializer<Senders>(),
        "$P" to serializer<Profile>(),
        "${P}bookings/" to serializer<BookingWeek>(),
        "${P}card/" to serializer<CardState>(),
        "${P}circulars/" to serializer<List<CircularItem>>(),
        "${P}circulars/<id>/" to serializer<CircularItem>(),
        "${P}documents/" to serializer<MyDocuments>(),
        "${P}entries/" to serializer<List<MyEntry>>(),
        "${P}events/" to serializer<EventList>(),
        "${P}events/<id>/" to serializer<EventDetail>(),
        "${P}events/<id>/registration/" to serializer<MemberRegistration>(),
        "${P}events/<id>/rides/" to serializer<RideDay>(),
        "${P}expenses/" to serializer<ExpenseOverview>(),
        "${P}expenses/<id>/" to serializer<ExpenseClaim>(),
        "${P}fee-proofs/" to serializer<FeeProofOverview>(),
        "${P}helpers/" to serializer<HelperOverview>(),
        "${P}home-tiles/" to serializer<HomeTiles>(),
        "${P}invoices/" to serializer<MyInvoices>(),
        "${P}mandate/" to serializer<MandateState>(),
        "${P}meetings/" to serializer<MyMeetings>(),
        "${P}meetings/<id>/live/" to serializer<MeetingLive>(),
        "${P}music/absences/" to serializer<OwnAbsences>(),
        "${P}music/folders/" to serializer<ScoreFolders>(),
        "${P}music/live/<ziel>/" to serializer<LiveState>(),
        "${P}orders/" to serializer<OrderCampaignList>(),
        "${P}orders/<id>/" to serializer<OrderCampaign>(),
        "${P}tabs/" to serializer<MyTab>(),
        "${P}teams/" to serializer<MyTeams>(),
        "${P}teams/<id>/matches/" to serializer<TeamMatchList>(),
        "${P}teams/matches/<id>/" to serializer<TeamMatch>(),
        "${P}teams/polls/<id>/" to serializer<TeamPoll>(),
        // Abfragen einer Mannschaft samt abgeschlossener: liest die App nicht (laufende stehen in teams/)
        "${P}teams/<id>/polls/" to serializer<NurImBrowserAbfragen>(),
        "${P}photo/" to serializer<PhotoState>(),
        "${P}pinboard/" to serializer<PinboardList>(),
        "${P}rankings/" to serializer<Rankings>(),
        "${P}rankings/<id>/" to serializer<RankingDetail>(),
        "${P}results/" to serializer<MyResults>(),
        "${P}start/" to serializer<StartSeite>(),
        "${P}surveys/" to serializer<SurveyList>(),
        "${P}todos/" to serializer<MemberTodoList>(),
        "${P}todos/<id>/" to serializer<MemberTodo>(),
        "${P}training/" to serializer<MemberTraining>(),
        "${P}training/manage/" to serializer<ManageTrainings>(),
        "${P}training/manage/<id>/" to serializer<TrainingDetail>(),
        // „Meine Leitung“ von Mitarbeitenden: dieselben Typen wie im Mitgliederbereich
        "${L}training/manage/" to serializer<ManageTrainings>(),
        "${L}training/manage/<id>/" to serializer<TrainingDetail>(),
        "${L}courses/" to serializer<LedCourses>(),
        "${L}courses/<id>/" to serializer<LedCourse>(),
        "${L}teams/" to serializer<MyTeams>(),
        "${L}teams/<id>/matches/" to serializer<TeamMatchList>(),
        "${L}teams/matches/<id>/" to serializer<TeamMatch>(),
        "${L}teams/<id>/polls/" to serializer<NurImBrowserAbfragen>(),
        "${L}helpers/" to serializer<LedDuties>(),
        // Verwaltung (Vorstandsschlüssel): Typen, mit denen `AdminClient.kt` und `Api.kt` lesen.
        // Listen, die `decodeList` aus `results` nimmt, stehen hier als `Rows`.
        "$V" to serializer<AdminOverview>(),
        "${U}admission/" to serializer<ApplicationList>(),
        "${U}admission/<id>/" to serializer<ApplicationDetail>(),
        "${U}bookings/" to serializer<BookingRequests>(),
        "${V}send/" to serializer<Senders>(),
        "${U}billing/invoices/" to serializer<InvoicePage>(),
        "${U}billing/invoices/<id>/" to serializer<InvoiceItem>(),
        "${U}billing/mandates/" to serializer<Rows<MandateItem>>(),
        "${U}billing/partners/" to serializer<List<PartnerItem>>(),
        "${U}billing/settings/" to serializer<BillingInfo>(),
        "${U}birthdays/" to serializer<Rows<BirthdayRow>>(),
        "${U}change-requests/" to serializer<List<AdminChangeRequest>>(),
        "${U}competitions/" to serializer<List<AdminCompetition>>(),
        "${U}competitions/<id>/" to serializer<AdminCompetition>(),
        "${U}competitions/<id>/stand-access/" to serializer<List<StandAccess>>(),
        "${U}departments/" to serializer<List<DepartmentItem>>(),
        "${U}events/" to serializer<AdminEventList>(),
        "${U}events/<id>/" to serializer<AdminEvent>(),
        "${U}events/<id>/responses/" to serializer<AdminResponses>(),
        "${U}finance/accounts/" to serializer<List<FinanceAccount>>(),
        "${U}finance/bookings/" to serializer<BookingPage>(),
        "${U}finance/bookings/<id>/" to serializer<BookingItem>(),
        "${U}finance/cash-receipts/" to serializer<CashReceiptPage>(),
        "${U}finance/categories/" to serializer<List<FinanceCategory>>(),
        "${U}home-tiles/" to serializer<HomeTiles>(),
        "${U}honorary-titles/" to serializer<List<TitleItem>>(),
        "${U}jubilees/" to serializer<Rows<JubileeRow>>(),
        "${U}meetings/" to serializer<List<MeetingItem>>(),
        "${U}meetings/<id>/" to serializer<MeetingItem>(),
        "${U}meetings/<id>/attendance/" to serializer<AttendanceList>(),
        "${U}meetings/<id>/live/" to serializer<LeadLive>(),
        "${U}member-types/" to serializer<List<MemberTypeItem>>(),
        "${U}members/" to serializer<MemberPage>(),
        "${U}members/<id>/" to serializer<MemberDetail>(),
        "${U}members/duplicates/" to serializer<List<DuplicateItem>>(),
        "${U}members/<id>/fields/" to serializer<List<FieldEntry>>(),
        "${U}members/<id>/honorary-titles/" to serializer<List<AwardItem>>(),
        "${U}members/<id>/qualifications/" to serializer<List<MemberQualification>>(),
        "${U}obligations/" to serializer<ObligationList>(),
        "${U}qualifications/" to serializer<List<QualificationRow>>(),
        "${U}staff/" to serializer<StaffList>(),
        "${U}tasks/" to serializer<AdminTasks>(),
        "${U}todos/" to serializer<TodoList>(),
        "${U}todos/<id>/" to serializer<TodoItem>(),
        // Verwaltung einer Untereinheit (Rolle nur dort, z. B. Zugführung): dieselben Typen,
        // nur die Akte liest `deptMember` mit eigenem Typ
        "${D}bookings/" to serializer<BookingRequests>(),
        "${D}events/" to serializer<AdminEventList>(),
        "${D}events/<id>/" to serializer<AdminEvent>(),
        "${D}events/<id>/responses/" to serializer<AdminResponses>(),
        "${D}meetings/" to serializer<List<MeetingItem>>(),
        "${D}meetings/<id>/" to serializer<MeetingItem>(),
        "${D}meetings/<id>/attendance/" to serializer<AttendanceList>(),
        "${D}meetings/<id>/live/" to serializer<LeadLive>(),
        "${D}members/" to serializer<MemberPage>(),
        "${D}members/<id>/" to serializer<DeptMemberDetail>(),
        "${D}todos/" to serializer<TodoList>(),
        "${D}todos/<id>/" to serializer<TodoItem>(),
    )

    private fun datei(name: String): JsonElement =
        json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/schnittstelle/$name")) { "$name fehlt" }.readText(),
        )

    private val antworten: JsonArray get() = datei("app_antworten.json").jsonObject.getValue("antworten").jsonArray
    private val formen: JsonObject get() = datei("app_schnittstelle.json").jsonObject

    @Test
    fun jedeAufgezeichneteAdresseHatEinenTyp() {
        assertEquals(emptyList<String>(), formen.keys.filter { it !in typen }.sorted())
    }

    /** Fehlt ein Pflichtfeld oder hat ein Feld eine andere Art, scheitert schon das Lesen. */
    @Test
    fun jedeAntwortLaesstSichLesen() {
        val fehler = antworten.mapNotNull { eintrag ->
            val fall = eintrag.jsonObject
            val adresse = fall.getValue("adresse").jsonPrimitive.content
            val typ = typen[adresse] ?: return@mapNotNull null
            try {
                json.decodeFromJsonElement(typ, fall.getValue("antwort"))
                null
            } catch (e: IllegalArgumentException) {
                "${fall.getValue("beispiel").jsonPrimitive.content} $adresse: ${e.message?.lineSequence()?.firstOrNull()}"
            }
        }
        assertEquals(emptyList<String>(), fehler)
    }

    /**
     * Felder, die die App erwartet, der Server aber in keiner Antwort liefert: Weil fehlende
     * Felder ihren Vorgabewert bekommen, fiele ein umbenanntes Feld sonst nicht auf. Ausnahmen
     * stehen mit Grund in `schnittstelle/nur_in_der_app.txt`.
     */
    @Test
    fun jedesFeldDerAppKommtVomServer() {
        val gefunden = sortedSetOf<String>()
        for ((adresse, typ) in typen) {
            val form = formen[adresse] ?: continue
            vergleiche(typ.descriptor, form, adresse, gefunden, mutableSetOf())
        }
        val erlaubt = checkNotNull(javaClass.getResource("/schnittstelle/nur_in_der_app.txt")).readText()
            .lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.toSortedSet()
        assertEquals(erlaubt.joinToString("\n"), gefunden.joinToString("\n"))
    }

    private fun vergleiche(typ: SerialDescriptor, form: JsonElement, weg: String, out: MutableSet<String>, offen: MutableSet<String>) {
        when (typ.kind) {
            StructureKind.CLASS, StructureKind.OBJECT -> {
                // Objekt oder null: Die Felder stehen neben „?“; nur null oder leer: kein Beispiel
                val felder = form as? JsonObject ?: return
                // Typen, die sich selbst enthalten, nur einmal je Weg
                if (!offen.add("$weg:${typ.serialName}")) return
                for (i in 0 until typ.elementsCount) {
                    val name = typ.getElementName(i)
                    val teil = felder[name]
                    if (teil == null) out += "$weg.$name" else vergleiche(typ.getElementDescriptor(i), teil, "$weg.$name", out, offen)
                }
            }
            StructureKind.LIST -> {
                val liste = (form as? JsonArray) ?: (form as? JsonObject)?.get("?liste") as? JsonArray ?: return
                liste.firstOrNull()?.let { vergleiche(typ.getElementDescriptor(0), it, "$weg[]", out, offen) }
            }
            else -> Unit // einfache Werte, Karten mit freien Schlüsseln, rohes JSON
        }
    }

    private companion object {
        const val P = "/api/portal/<zugang>/"
        const val L = "/api/leading/<beschaeftigung>/"
        const val V = "/api/app/v1/admin/"
        const val U = "/api/app/v1/admin/u/<einheit>/"
        const val D = "/api/app/v1/admin/d/<untereinheit>/"
    }
}

/** Nur im Browser gelesen; hier nur, damit die Felder der Abfragen zur App passen. */
@Serializable
private data class NurImBrowserAbfragen(val polls: List<TeamPoll> = emptyList())

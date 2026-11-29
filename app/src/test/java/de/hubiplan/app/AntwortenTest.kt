package de.hubiplan.app

import de.hubiplan.app.data.BookingWeek
import de.hubiplan.app.data.CardState
import de.hubiplan.app.data.CircularItem
import de.hubiplan.app.data.EventDetail
import de.hubiplan.app.data.EventList
import de.hubiplan.app.data.ExpenseClaim
import de.hubiplan.app.data.ExpenseOverview
import de.hubiplan.app.data.FeeProofOverview
import de.hubiplan.app.data.HelperOverview
import de.hubiplan.app.data.HomeTiles
import de.hubiplan.app.data.Instance
import de.hubiplan.app.data.LanguageState
import de.hubiplan.app.data.MandateState
import de.hubiplan.app.data.Me
import de.hubiplan.app.data.MemberRegistration
import de.hubiplan.app.data.MemberTodo
import de.hubiplan.app.data.MemberTodoList
import de.hubiplan.app.data.MemberTraining
import de.hubiplan.app.data.MeetingLive
import de.hubiplan.app.data.MyDocuments
import de.hubiplan.app.data.MyEntry
import de.hubiplan.app.data.MyInvoices
import de.hubiplan.app.data.MyMeetings
import de.hubiplan.app.data.MyResults
import de.hubiplan.app.data.OrderCampaign
import de.hubiplan.app.data.OrderCampaignList
import de.hubiplan.app.data.OwnAbsences
import de.hubiplan.app.data.PhotoState
import de.hubiplan.app.data.PinboardList
import de.hubiplan.app.data.Profile
import de.hubiplan.app.data.RankingDetail
import de.hubiplan.app.data.Rankings
import de.hubiplan.app.data.ScoreFolders
import de.hubiplan.app.data.Senders
import de.hubiplan.app.data.StartSeite
import de.hubiplan.app.data.SurveyList
import de.hubiplan.app.data.TrainingDetail
import de.hubiplan.app.data.json
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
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
 * HUBIplan zeichnet die Antworten auf, die die App im Mitgliederbereich liest, abgerufen mit
 * dem Geräteschlüssel für den Demoverein (dort `backend/config/app_antworten.json`, dazu die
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
        "${P}orders/" to serializer<OrderCampaignList>(),
        "${P}orders/<id>/" to serializer<OrderCampaign>(),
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
        "${P}training/manage/<id>/" to serializer<TrainingDetail>(),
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
    }
}

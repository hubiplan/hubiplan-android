package de.hubiplan.app.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder
import de.hubiplan.app.tr

/** Ergebnis einer Änderung: neuer Stand und Paket für „Rückgängig“. */
data class Changed<T>(val value: T, val changeSet: String?, val label: String?)

/**
 * Verwaltung einer Einheit (Schritt B2) mit dem Vorstandsschlüssel. Pfade wie im Browser,
 * nur unter `/api/app/v1/admin/u/<Einheit>/`.
 */
class AdminClient(
    private val api: Api,
    val unitId: Int,
    private val onUse: () -> Unit = {},
    /** "u": Einheit · "d": Untereinheit mit Rollen nur dort (Zugführung, B4) */
    val scope: String = "u",
    /** Kontokennung (Server und Gerät): Quittungs-PDFs liegen je Konto getrennt (GA-S06). */
    val accountKey: String = "",
) {
    private val base = "/api/app/v1/admin/$scope/$unitId/"
    private val todoUndos = mutableMapOf<String, Int>()

    suspend fun todos(): TodoList = decodeApi(get("todos/"))

    suspend fun todo(id: Int): TodoItem {
        require(id > 0)
        return decodeApi(get("todos/$id/"))
    }

    suspend fun createTodo(body: JsonObject): Changed<TodoItem> {
        val response = use().admin("POST", "${base}todos/", body.toString())
        return Changed(decodeApi(response.text), response.changeSet.takeIf { response.undoable }, response.label)
    }

    suspend fun completeTodo(id: Int, version: Int, done: Boolean): Changed<TodoItem> {
        require(id > 0 && version > 0)
        val response = use().admin("PATCH", "${base}todos/$id/", obj("version" to version, "status" to if (done) "done" else "open").toString())
        val changeSet = response.changeSet.takeIf { response.undoable }
        if (changeSet != null && response.task == id) todoUndos[changeSet] = id
        return Changed(decodeApi(response.text), changeSet, response.label)
    }

    /** Jede Anfrage zählt als Nutzung (Gerätesperre erst nach 5 Minuten Pause). */
    private fun use(): Api {
        onUse()
        return api
    }

    /** Bildpfad aus einer Antwort (`/api/orgs/<Einheit>/…`) auf den Verwaltungspfad umstellen. */
    fun imagePath(path: String): String = adminPath(path, unitId)

    suspend fun image(path: String): ByteArray? = use().image(imagePath(path))

    /** [kind]: "" alle, "person" oder "organisation" (Filter `typ` wie im Browser). */
    suspend fun members(search: String, page: Int, status: String = "aktiv", kind: String = ""): MemberPage {
        val q = URLEncoder.encode(search.trim(), "UTF-8")
        val typ = if (kind.isBlank()) "" else "&typ=$kind"
        return decodeApi(get("members/?suche=$q&status=$status$typ&page=$page&page_size=50"))
    }

    suspend fun member(id: Int): MemberDetail = decodeApi(get("members/$id/"))

    suspend fun memberTypes(): List<MemberTypeItem> =
        decodeList<MemberTypeItem>(get("member-types/")).filterNot { it.isArchived }

    suspend fun departments(): List<DepartmentItem> =
        decodeList<DepartmentItem>(get("departments/")).filter { it.isActive }

    /**
     * Stammdaten ändern (nur geänderte Felder). [version]: Fassung der geladenen Akte; der Server
     * lehnt mit 409 ab, wenn inzwischen jemand anderes gespeichert hat. 0 = ohne Prüfung (ein
     * einzelner Schalter, ältere Server).
     */
    suspend fun update(id: Int, values: Map<String, JsonElement>, version: Int = 0): Changed<MemberDetail> =
        change("PATCH", "members/$id/", JsonObject(withVersion(values, version)))

    suspend fun preview(id: Int, values: Map<String, JsonElement>): Preview =
        decodeApi(use().admin("POST", "${base}members/$id/preview/", JsonObject(values).toString()).text)

    suspend fun changeType(id: Int, memberType: Int, validFrom: String): Changed<MemberDetail> =
        change("POST", "members/$id/change-type/", obj("member_type" to memberType, "valid_from" to validFrom))

    suspend fun move(id: Int, department: Int, validFrom: String): Changed<MemberDetail> =
        change("POST", "members/$id/move/", obj("department" to department, "valid_from" to validFrom))

    suspend fun exit(id: Int, date: String, reason: String, note: String): Changed<MemberDetail> =
        change("POST", "members/$id/exit/", obj("exit_date" to date, "exit_reason" to reason, "note" to note))

    suspend fun undo(changeSet: String) {
        val task = todoUndos[changeSet]
        val prefix = if (task != null) "todos/$task/" else ""
        use().admin("POST", "${base}${prefix}changes/$changeSet/undo/", "{}")
    }

    suspend fun decidePhoto(id: Int, approve: Boolean): Changed<Unit> {
        val r = use().admin("POST", "${base}members/$id/photo/approve/", obj("decision" to if (approve) "approve" else "reject").toString())
        return Changed(Unit, r.changeSet.takeIf { r.undoable }, r.label)
    }

    suspend fun changeRequests(): List<AdminChangeRequest> = decodeList(get("change-requests/"))

    /** Änderungsmeldung entscheiden. 409: seit der Meldung im Verein geändert ([overwrite]). */
    suspend fun decide(id: Int, accept: Boolean, response: String, overwrite: Boolean = false): Changed<Unit> {
        val r = use().admin(
            "POST",
            "${base}change-requests/$id/decide/",
            obj("accept" to accept, "response" to response, "overwrite" to overwrite).toString(),
        )
        return Changed(Unit, r.changeSet.takeIf { r.undoable }, r.label)
    }

    suspend fun checkCard(code: String): CardCheck =
        decodeApi(use().admin("POST", "${base}cards/check/", obj("code" to code).toString()).text)

    suspend fun birthdays(from: String, to: String): List<BirthdayRow> =
        decodeApi<Rows<BirthdayRow>>(get("birthdays/?von=$from&bis=$to")).results

    suspend fun jubilees(from: String, to: String): List<JubileeRow> =
        decodeApi<Rows<JubileeRow>>(get("jubilees/?von=$from&bis=$to")).results

    // --- B2b ---

    suspend fun awards(id: Int): List<AwardItem> = decodeList(get("members/$id/honorary-titles/"))

    suspend fun titles(): List<TitleItem> = decodeList<TitleItem>(get("honorary-titles/")).filterNot { it.isArchived }

    suspend fun addAward(id: Int, title: Int, validFrom: String, note: String): Changed<Unit> =
        changeUnit("POST", "members/$id/honorary-titles/", obj("title" to title, "valid_from" to validFrom, "note" to note))

    suspend fun endAward(id: Int, award: Int, validUntil: String): Changed<Unit> =
        changeUnit("PATCH", "members/$id/honorary-titles/$award/", obj("valid_until" to validUntil))

    /** Nachweise eines Mitglieds (Modul Qualifikationen, nur lesen). */
    suspend fun memberQualifications(id: Int): List<MemberQualification> = decodeList(get("members/$id/qualifications/"))

    /** Maßgebliche Nachweise; [soonOnly]: nur bald ablaufende oder abgelaufene. */
    suspend fun qualifications(soonOnly: Boolean): List<QualificationRow> =
        decodeList(get(if (soonOnly) "qualifications/?stand=bald" else "qualifications/"))

    /** Fristenkalender der Einheit (nur lesen). */
    suspend fun obligations(): ObligationList = decodeApi(get("obligations/"))

    suspend fun fields(id: Int): List<FieldEntry> = decodeList(get("members/$id/fields/"))

    suspend fun saveFields(id: Int, values: Map<String, JsonElement>): Changed<Unit> =
        changeUnit("PUT", "members/$id/fields/", obj("values" to JsonObject(values)))

    /** SEPA-Mandate; [full] nur nach erneuter Gerätesperre (ganze IBAN). */
    suspend fun mandates(id: Int, full: Boolean = false): List<MandateItem> =
        decodeList(get("billing/mandates/?mitglied=$id" + if (full) "&voll=1" else ""))

    suspend fun addMandate(id: Int, holder: String, iban: String, bic: String, signedOn: String): Changed<Unit> =
        changeUnit(
            "POST",
            "billing/mandates/",
            obj("membership" to id, "holder" to holder, "iban" to iban.replace(" ", ""), "bic" to bic, "signed_on" to signedOn),
        )

    suspend fun reentry(id: Int, date: String, memberType: Int): Changed<MemberDetail> =
        change("POST", "members/$id/reentry/", obj("entry_date" to date, "member_type" to memberType))

    suspend fun duplicates(lastName: String, firstName: String, birthDate: String): List<DuplicateItem> {
        fun enc(v: String) = URLEncoder.encode(v.trim(), "UTF-8")
        return decodeList(get("members/duplicates/?name=${enc(lastName)}&vorname=${enc(firstName)}&geburtsdatum=$birthDate"))
    }

    /** Organisationen mit gleichem Namen (J8d). */
    suspend fun organizationDuplicates(name: String): List<DuplicateItem> =
        decodeList(get("members/duplicates/?typ=organisation&name=${URLEncoder.encode(name.trim(), "UTF-8")}"))

    /** Neues Mitglied; [key] schützt vor doppelter Aufnahme bei erneutem Senden. */
    suspend fun admit(values: JsonObject, key: String): MemberDetail =
        decodeApi(use().admin("POST", "${base}members/admit/", values.toString(), mapOf("Idempotency-Key" to key)).text)

    // --- B3: Termine ---

    suspend fun events(from: String, to: String): AdminEventList =
        decodeApi(get("events/?from=$from&to=$to"))

    suspend fun event(id: Int): AdminEvent = decodeApi(get("events/$id/"))

    suspend fun createEvent(values: JsonObject): Changed<AdminEvent> = changeAs("POST", "events/", values)

    /** Ganzen Termin absagen oder die Absage zurücknehmen; [notify]: Eingeladene per Mail. */
    suspend fun cancelEvent(id: Int, cancelled: Boolean, note: String, notify: Boolean): Changed<AdminEvent> =
        changeAs("PATCH", "events/$id/", obj("is_cancelled" to cancelled, "cancel_note" to note, "notify" to notify))

    /** Einen Termin einer Serie absagen ([cancelled]) oder wieder wie in der Serie. */
    suspend fun cancelOccurrence(id: Int, originalStart: String, cancelled: Boolean, note: String): Changed<AdminEvent> =
        if (cancelled) {
            changeAs("PUT", "events/$id/occurrence/", obj("original_start" to originalStart, "is_cancelled" to true, "note" to note))
        } else {
            changeAs("DELETE", "events/$id/occurrence/", obj("original_start" to originalStart))
        }

    suspend fun responses(id: Int): AdminResponses = decodeApi(get("events/$id/responses/"))

    suspend fun setResponse(id: Int, membership: Int, status: String, guests: Int, note: String): Changed<Unit> =
        changeUnit(
            "PUT",
            "events/$id/responses/",
            obj("membership_id" to membership, "status" to status, "guests" to guests, "note" to note),
        )

    suspend fun deleteResponse(id: Int, membership: Int): Changed<Unit> {
        val r = use().admin("DELETE", "${base}events/$id/responses/$membership/")
        return Changed(Unit, r.changeSet.takeIf { r.undoable }, r.label)
    }

    // --- Einlass bei Terminen mit Anmeldung (A6/A7) ---

    suspend fun checkIns(eventId: Int): CheckInList = decodeApi(get("events/$eventId/registration/checkin/"))

    /** Karte ([code]) oder Person ([participant]) einlassen, mit [undo] zurücknehmen. */
    suspend fun checkIn(eventId: Int, code: String? = null, participant: Int? = null, undo: Boolean = false): CheckInResult {
        val body = buildMap<String, Any?> {
            if (code != null) put("code", code.trim().take(500))
            if (participant != null) put("participant", participant)
            if (undo) put("undo", true)
        }
        val r = use().admin("POST", "${base}events/$eventId/registration/checkin/", obj(*body.toList().toTypedArray()).toString())
        return decodeApi(r.text)
    }

    // --- B4: Kasse ---

    suspend fun accounts(): List<FinanceAccount> =
        decodeList<FinanceAccount>(get("finance/accounts/")).filter { it.isActive }

    suspend fun categories(): List<FinanceCategory> =
        decodeList<FinanceCategory>(get("finance/categories/")).filter { it.isActive }

    suspend fun bookings(page: Int, withoutReceipt: Boolean = false): BookingPage =
        decodeApi(get("finance/bookings/?page=$page&page_size=30" + if (withoutReceipt) "&ohne_beleg=1" else ""))

    suspend fun booking(id: Int): BookingItem = decodeApi(get("finance/bookings/$id/"))

    suspend fun receipt(id: Int): ByteArray? = use().image("${base}finance/receipts/$id/")

    /** Buchung mit Beleg in einem Schritt; [draft].key schützt vor doppeltem Buchen. */
    suspend fun book(draft: BookingDraft, jpeg: ByteArray): BookingItem {
        val fields = buildMap {
            put("date", draft.date)
            put("kind", draft.kind)
            put("amount", draft.amount)
            put("account", draft.account.toString())
            draft.category?.let { put("category", it.toString()) }
            put("text", draft.text)
            if (draft.counterparty.isNotBlank()) put("counterparty", draft.counterparty)
        }
        val r = use().adminForm("${base}finance/app-booking/", fields, "beleg.jpg", jpeg, mapOf("Idempotency-Key" to draft.key))
        return decodeApi(r.text)
    }

    /** Beleg zu einer vorhandenen Buchung nachreichen. */
    suspend fun addReceipt(bookingId: Int, jpeg: ByteArray) {
        use().adminForm("${base}finance/bookings/$bookingId/receipts/", emptyMap(), "beleg.jpg", jpeg)
    }

    // --- B5: Beiträge ---

    /** Rechnungen suchen (Name, Betreff oder Nummer); [openOnly]: nur offene. */
    suspend fun invoices(search: String, page: Int, openOnly: Boolean = true): InvoicePage {
        val q = URLEncoder.encode(search.trim(), "UTF-8")
        return decodeApi(get("billing/invoices/?suche=$q&page=$page" + if (openOnly) "&offen=1" else ""))
    }

    suspend fun invoice(id: Int): InvoiceItem = decodeApi(get("billing/invoices/$id/"))

    suspend fun billingInfo(): BillingInfo = decodeApi(get("billing/settings/"))

    /** Bar kassiert (in eine Barkasse); [key] schützt vor doppeltem Buchen, ohne [amount] der offene Rest. */
    suspend fun payCash(invoiceId: Int, account: Int, amount: String?, date: String, key: String): Changed<CashResult> {
        val body = obj("account" to account, "amount" to amount, "date" to date)
        val clean = JsonObject(body.filterValues { it !is kotlinx.serialization.json.JsonNull })
        val r = use().admin("POST", "${base}billing/invoices/$invoiceId/cash/", clean.toString(), mapOf("Idempotency-Key" to key))
        return Changed(decodeApi(r.text), r.changeSet.takeIf { r.undoable }, r.label)
    }

    /** Quittung über eine Zahlung (PDF). */
    suspend fun cashReceipt(paymentId: Int): ByteArray? = use().image("${base}billing/payments/$paymentId/receipt/")

    // --- Quittung mit Unterschrift ---

    suspend fun cashReceipts(page: Int): CashReceiptPage =
        decodeApi(get("finance/cash-receipts/?page=$page&page_size=30"))

    suspend fun cashReceiptItem(id: Int): CashReceiptItem = decodeApi(get("finance/cash-receipts/$id/"))

    /** PDF der Quittung (Entwurf: Vorschau, abgeschlossen: das gespeicherte, storniert: mit Vermerk). */
    suspend fun cashReceiptPdf(id: Int): ByteArray? = use().image("${base}finance/cash-receipts/$id/pdf/")

    /** Eigene hinterlegte Unterschrift (gilt für alle Einheiten). */
    suspend fun storedSignature(): StoredSignature =
        decodeApi(use().admin("GET", SIGNATURE_PATH).text)

    suspend fun saveStoredSignature(strokes: SignatureStrokes): StoredSignature =
        decodeApi(use().admin("PUT", SIGNATURE_PATH, json.encodeToString(SignatureStrokes.serializer(), strokes)).text)

    /**
     * Auf dem Telefon vorbereitete Quittung senden und abschließen: anlegen, beide
     * Unterschriften, Abschluss. Jeder Schritt lässt sich wiederholen (Idempotency-Key,
     * [onCreated] merkt die Kennung auf dem Server).
     */
    suspend fun submitReceipt(draft: ReceiptDraft, onCreated: (Int) -> Unit): CashReceiptItem {
        var id = draft.serverId
        if (id != null) {
            val current = cashReceiptItem(id)
            if (current.status != "draft") return current
            // Korrektur von Barkasse/Kategorie (Dialog „Quittung korrigieren“) auch auf dem
            // Server ankommen lassen; beide sind nicht unterschrieben, die Unterschriften
            // bleiben gültig (Audit 31.10. CL-01). Vorher galt beim Abschluss der alte Stand.
            val fix = obj("account" to draft.account, "category" to draft.category)
            use().admin("PATCH", "${base}finance/cash-receipts/$id/", fix.toString())
        } else {
            val body = obj(
                "direction" to draft.direction,
                "counterparty_name" to draft.counterpartyName,
                "email" to draft.email,
                "amount" to draft.amount,
                "purpose" to draft.purpose,
                "account" to draft.account,
                "category" to draft.category,
            )
            val r = use().admin("POST", "${base}finance/cash-receipts/", body.toString(), mapOf("Idempotency-Key" to draft.key))
            id = decodeApi<CashReceiptItem>(r.text).id
            onCreated(id)
        }
        val treasurer = if (draft.useStored || draft.treasurer == null) {
            obj("use_stored" to true, "signed_at" to draft.treasurerAt.ifBlank { null })
        } else {
            signatureBody(draft.treasurer, draft.treasurerAt)
        }
        use().admin("PUT", "${base}finance/cash-receipts/$id/signatures/treasurer/", treasurer.toString())
        val other = when {
            draft.declined.isNotBlank() -> obj("declined" to draft.declined)
            draft.counterparty != null -> signatureBody(draft.counterparty, draft.counterpartyAt)
            else -> throw ApiException(400, tr("Die Unterschrift der Gegenseite fehlt."))
        }
        use().admin("PUT", "${base}finance/cash-receipts/$id/signatures/counterparty/", other.toString())
        val done = use().admin(
            "POST",
            "${base}finance/cash-receipts/$id/finalize/",
            obj("confirmed" to true, "send" to draft.sendMail).toString(),
            mapOf("Idempotency-Key" to draft.finalizeKey),
        )
        return decodeApi(done.text)
    }

    private fun signatureBody(strokes: SignatureStrokes, signedAt: String): JsonObject {
        val body = json.encodeToJsonElement(SignatureStrokes.serializer(), strokes).jsonObject
        return if (signedAt.isBlank()) body else JsonObject(body + ("signed_at" to JsonPrimitive(signedAt)))
    }

    // --- B4: Untereinheit (Zugführung) ---

    suspend fun deptMembers(search: String, page: Int): MemberPage {
        val q = URLEncoder.encode(search.trim(), "UTF-8")
        return decodeApi(get("members/?suche=$q&page=$page&page_size=50"))
    }

    suspend fun deptMember(id: Int): DeptMemberDetail = decodeApi(get("members/$id/"))

    /** [version] wie bei [update]. */
    suspend fun deptUpdate(id: Int, values: Map<String, JsonElement>, version: Int = 0): Changed<DeptMemberDetail> =
        changeAs("PATCH", "members/$id/", JsonObject(withVersion(values, version)))

    private fun withVersion(values: Map<String, JsonElement>, version: Int): Map<String, JsonElement> =
        if (version > 0) values + ("version" to JsonPrimitive(version)) else values

    private suspend inline fun <reified T> changeAs(method: String, path: String, body: JsonObject): Changed<T> {
        val r = use().admin(method, base + path, body.toString())
        return Changed(decodeApi(r.text), r.changeSet.takeIf { r.undoable }, r.label)
    }

    private suspend fun changeUnit(method: String, path: String, body: JsonObject): Changed<Unit> {
        val r = use().admin(method, base + path, body.toString())
        return Changed(Unit, r.changeSet.takeIf { r.undoable }, r.label)
    }

    /** Geschäftspartner mit Ansprechpartnern (nur lesen); [search] wie im Browser. */
    suspend fun partners(search: String): List<PartnerItem> {
        val q = URLEncoder.encode(search.trim(), "UTF-8")
        return decodeList(get("billing/partners/?suche=$q"))
    }

    private suspend fun get(path: String): String = use().admin("GET", base + path).text

    /** Anfrage unter dem Verwaltungspfad für Bereiche in eigenen Dateien (z. B. AdminVorstand.kt). */
    internal suspend fun send(method: String, path: String, body: JsonObject? = null): String =
        use().admin(method, base + path, body?.toString()).text

    // --- Wettbewerbe und Standzugang (konzepte/schiessen-android.md) ---

    suspend fun competitions(): List<AdminCompetition> = decodeApi(get("competitions/"))

    suspend fun competition(id: Int): AdminCompetition {
        require(id > 0)
        return decodeApi(get("competitions/$id/"))
    }

    suspend fun standAccesses(competition: Int): List<StandAccess> {
        require(competition > 0)
        return decodeApi(get("competitions/$competition/stand-access/"))
    }

    /** Neuer Standzugang bis Ende des Wettbewerbstags; der Schlüssel kommt nur jetzt. */
    suspend fun createStandAccess(competition: Int, label: String): StandAccess {
        require(competition > 0)
        val r = use().admin("POST", "${base}competitions/$competition/stand-access/", obj("label" to label.take(100)).toString())
        return decodeApi(r.text)
    }

    suspend fun endStandAccess(competition: Int, access: Int) {
        require(competition > 0 && access > 0)
        use().admin("DELETE", "${base}competitions/$competition/stand-access/$access/")
    }

    private suspend fun change(method: String, path: String, body: JsonObject): Changed<MemberDetail> {
        val r = use().admin(method, base + path, body.toString())
        return Changed(decodeApi(r.text), r.changeSet.takeIf { r.undoable }, r.label)
    }
}

/** Hinterlegte eigene Unterschrift (nur mit Vorstandsschlüssel). */
const val SIGNATURE_PATH = "/api/app/v1/admin/signature/"

/**
 * `/api/orgs/<Einheit>/…` → `/api/app/v1/admin/u/<Einheit>/…` (nur für diese Einheit). Andere
 * Pfade bleiben, wie sie sind; dass sie auf der Instanz bleiben, prüft [apiUrl] bei jeder Anfrage.
 */
fun adminPath(path: String, unitId: Int): String {
    val prefix = "/api/orgs/$unitId/"
    return if (path.startsWith(prefix)) "/api/app/v1/admin/u/$unitId/" + path.removePrefix(prefix) else path
}

fun obj(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(
    pairs.associate { (k, v) ->
        k to when (v) {
            null -> kotlinx.serialization.json.JsonNull
            is Boolean -> JsonPrimitive(v)
            is Number -> JsonPrimitive(v)
            is JsonElement -> v
            else -> JsonPrimitive(v.toString())
        }
    },
)

/** Liste aus einer Antwort, ob als Array oder seitenweise (`results`). */
private inline fun <reified T> decodeList(text: String, format: kotlinx.serialization.json.Json = json): List<T> = try {
    val root = format.parseToJsonElement(text)
    val items = if (root is kotlinx.serialization.json.JsonArray) root else root.jsonObject["results"]?.jsonArray
    items?.map { format.decodeFromJsonElement(kotlinx.serialization.serializer<T>(), it) } ?: emptyList()
} catch (e: IllegalArgumentException) {
    // auch „kein Objekt“ (jsonObject wirft IllegalArgumentException), Audit 02.11., WA-F01
    throw protocolError()
}

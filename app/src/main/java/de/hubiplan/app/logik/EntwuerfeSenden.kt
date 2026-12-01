package de.hubiplan.app.logik

import android.util.Base64
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.DraftStore
import de.hubiplan.app.data.ReceiptStore

// Was auf dem Telefon wartet, an HUBIplan senden: Buchungen mit Belegfoto und Quittungen.

/** Entwürfe senden: gesendete löschen, bei fehlendem Netz aufhören, sonst Fehler merken. */
suspend fun sendDrafts(client: AdminClient, store: DraftStore): Int {
    var sent = 0
    for (draft in store.list().filter { it.unitId == client.unitId }) {
        try {
            val jpeg = Base64.decode(draft.photo, Base64.NO_WRAP)
            client.book(draft, jpeg)
            store.delete(draft.key)
            sent++
        } catch (e: ApiException) {
            if (e.status == 0) break
            if (e.status == 401) throw e
            store.save(draft.copy(error = e.userText()))
        }
    }
    return sent
}

/** Quittungen, die auf dem Telefon warten, senden und abschließen. Rückgabe: wie viele. */
suspend fun sendReceipts(client: AdminClient, store: ReceiptStore): Int {
    var sent = 0
    for (draft in store.list().filter { it.unitId == client.unitId }) {
        var current = draft
        try {
            client.submitReceipt(current) { id ->
                current = current.copy(serverId = id)
                store.save(current)
            }
            store.delete(draft.key)
            sent++
        } catch (e: ApiException) {
            if (e.status == 0) break
            if (e.status == 401) throw e
            store.save(current.copy(error = e.userText()))
        }
    }
    return sent
}

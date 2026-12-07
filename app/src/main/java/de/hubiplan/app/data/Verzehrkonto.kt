package de.hubiplan.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Eigenes Verzehrkonto im Mitgliederbereich (GET /api/portal/<Zugang>/tabs/, Beschreibung in
 * hubiplan/docs/app.md): offener Betrag, Obergrenze, offene Striche aus Vereinsheim und Festen
 * und die Rechnungen, mit denen abgerechnet wurde. Nur lesen; eintragen macht der Thekendienst.
 */
@Serializable
data class MyTab(
    /** Offener Betrag als Text („4.40“) */
    val balance: String = "0.00",
    /** Obergrenze je Konto, null ohne Grenze */
    val limit: String? = null,
    val open: List<TabEntry> = emptyList(),
    val invoices: List<TabInvoice> = emptyList(),
)

@Serializable
data class TabEntry(
    val id: Int,
    val day: String = "",
    val name: String = "",
    val price: String = "",
    val quantity: Int = 1,
    val total: String = "",
    @SerialName("event_title") val eventTitle: String = "",
)

@Serializable
data class TabInvoice(
    val id: Int,
    val number: String = "",
    val date: String = "",
    val subject: String = "",
    val total: String = "",
)

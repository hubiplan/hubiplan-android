package de.hubiplan.app.logik

/**
 * „Kontakt speichern“ (Konzept CardDAV/CalDAV, V1): Die Karte (vCard 3.0) kommt vom Server;
 * die App legt sie kurz ab und gibt sie an die Kontakte-App, die vor dem Speichern nachfragt.
 */
const val VCARD_MIME = "text/x-vcard"

/** Dateiname wie auf dem Server (hubiplan core/vcard.py): nur Buchstaben, Ziffern und „-“. */
fun vcardFileName(name: String): String {
    val base = name.replace(Regex("[^A-Za-z0-9_-]+"), "-").trim('-').lowercase()
    return "${base.ifEmpty { "kontakt" }}.vcf"
}

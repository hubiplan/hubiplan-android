package de.hubiplan.app

import de.hubiplan.app.logik.vcardFileName
import org.junit.Assert.assertEquals
import org.junit.Test

/** Gleiche Fälle wie hubiplan tests/test_kontakt_speichern.py und die iOS-App. */
class VisitenkarteTest {
    @Test
    fun dateinameWieAufDemServer() {
        assertEquals("getr-nke-beispiel-gmbh.vcf", vcardFileName("Getränke Beispiel GmbH"))
        assertEquals("kontakt.vcf", vcardFileName(""))
        assertEquals("kontakt.vcf", vcardFileName("   "))
        assertEquals("max_muster-2.vcf", vcardFileName("Max_Muster 2"))
    }
}

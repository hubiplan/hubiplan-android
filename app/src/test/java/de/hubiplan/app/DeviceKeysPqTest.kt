package de.hubiplan.app

import de.hubiplan.app.data.DeviceKeys
import de.hubiplan.app.data.SignedFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Post-Quanten-Anteil: roher ML-DSA-65-Schlüssel aus der Form des Keystores. */
class DeviceKeysPqTest {
    private val raw = ByteArray(1952) { (it % 251).toByte() }

    // SubjectPublicKeyInfo für ML-DSA-65 (OID 2.16.840.1.101.3.4.3.18), 1974 Byte
    private val spki = byteArrayOf(
        0x30, 0x82.toByte(), 0x07, 0xb2.toByte(), 0x30, 0x0b, 0x06, 0x09, 0x60, 0x86.toByte(), 0x48, 0x01, 0x65, 0x03, 0x04, 0x03, 0x12,
        0x03, 0x82.toByte(), 0x07, 0xa1.toByte(), 0x00,
    ) + raw

    @Test
    fun rohUndX509ergebenDenselbenSchluessel() {
        assertEquals(SignedFormat.b64(raw), DeviceKeys.rawPq(raw))
        assertEquals(1974, spki.size)
        assertEquals(SignedFormat.b64(raw), DeviceKeys.rawPq(spki))
    }

    @Test
    fun unbekannteFormWirdNichtGemeldet() {
        assertNull(DeviceKeys.rawPq(null))
        assertNull(DeviceKeys.rawPq(ByteArray(100)))
        assertNull(DeviceKeys.rawPq(ByteArray(1974)))
    }

    @Test
    fun ohneMlDsaBleibtDerTeilLeer() {
        assertEquals("", DeviceKeys.PublicKeys("abc").pq)
    }
}

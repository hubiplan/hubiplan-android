package de.hubiplan.app

import de.hubiplan.app.data.PayCheck
import de.hubiplan.app.data.PayInfo
import de.hubiplan.app.data.decodeApi
import de.hubiplan.app.data.paymentPageUrl
import de.hubiplan.app.ui.payNoticeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Online-Bezahlung einer Rechnung: Antworten lesen, nur Bezahlseiten bekannter Anbieter öffnen. */
class OnlineBezahlenTest {
    @Test
    fun antwortenLesen() {
        val info = decodeApi<PayInfo>(
            """{"available": true, "provider": "mollie", "provider_label": "Mollie", "test_mode": true,
               "amount": "60.00", "open": false, "url": "https://www.mollie.com/checkout/test1"}""",
        )
        assertTrue(info.available)
        assertEquals("Mollie", info.providerLabel)
        assertTrue(info.testMode)
        val check = decodeApi<PayCheck>(
            """{"status": "paid", "status_label": "bezahlt", "invoice_status": "paid", "outstanding": "0.00",
               "available": false, "provider": "", "provider_label": "", "test_mode": false, "amount": "0.00", "open": false}""",
        )
        assertEquals("paid", check.status)
    }

    @Test
    fun nurBezahlseitenBekannterAnbieter() {
        assertEquals("https://www.mollie.com/checkout/test1", paymentPageUrl("https://www.mollie.com/checkout/test1"))
        assertEquals("https://checkout.stripe.com/c/pay/1", paymentPageUrl("https://checkout.stripe.com/c/pay/1"))
        assertEquals("https://www.sandbox.paypal.com/checkoutnow?token=1", paymentPageUrl("https://www.sandbox.paypal.com/checkoutnow?token=1"))
        assertNull(paymentPageUrl("http://www.mollie.com/checkout/test1"))
        assertNull(paymentPageUrl("https://mollie.com.example.org/checkout"))
        assertNull(paymentPageUrl("https://evilpaypal.com/x"))
        assertNull(paymentPageUrl(""))
        assertNull(paymentPageUrl(null))
    }

    @Test
    fun meldungNachDerRueckkehr() {
        assertEquals("Danke, die Zahlung ist angekommen.", payNoticeText("paid"))
        assertEquals("Die Zahlung wurde abgebrochen.", payNoticeText("cancelled"))
        assertEquals("Die Zahlung hat nicht geklappt.", payNoticeText("expired"))
        assertNull(payNoticeText(""))
    }
}

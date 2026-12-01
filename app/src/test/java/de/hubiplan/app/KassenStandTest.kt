package de.hubiplan.app

import de.hubiplan.app.logik.KassenMerker
import de.hubiplan.app.logik.KassenStand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KassenStandTest {
    private fun stand(konto: String = "k", unitId: Int = 1) = KassenStand(
        konto, unitId, emptyList(), emptyList(), emptyList(), count = 0, page = 1, hasMore = false,
        withoutReceipt = false, geladen = 1_000L,
    )

    @Test
    fun standGiltNurFuerKontoUndEinheit() {
        val merker = KassenMerker()
        merker.merken(stand())
        assertEquals(true, merker.fuer("k", 1)?.frisch)
        assertNull(merker.fuer("k", 2))
        assertNull(merker.fuer("anderes", 1))
    }

    @Test
    fun nachDemVerlassenBleibtDieListeAberNichtFrisch() {
        val merker = KassenMerker()
        merker.merken(stand())
        merker.verlassen()
        assertEquals(false, merker.fuer("k", 1)?.frisch)
        assertEquals(1_000L, merker.fuer("k", 1)?.geladen)
    }

    @Test
    fun vergessenLeertDenStand() {
        val merker = KassenMerker()
        merker.merken(stand())
        merker.vergessen()
        assertNull(merker.fuer("k", 1))
    }
}

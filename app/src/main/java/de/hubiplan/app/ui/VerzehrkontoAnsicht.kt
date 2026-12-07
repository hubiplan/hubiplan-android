package de.hubiplan.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.MyTab
import de.hubiplan.app.data.PortalAccess
import de.hubiplan.app.data.TabEntry
import de.hubiplan.app.logik.Problem
import de.hubiplan.app.logik.formatMoney
import de.hubiplan.app.logik.formatPlainDate
import de.hubiplan.app.logik.problem
import de.hubiplan.app.tr

/** Kurzstand rechts neben „Verzehrkonto“: der offene Betrag. */
internal fun tabSummary(balance: String?): String {
    val open = balance?.toBigDecimalOrNull()
    return if (open != null && open.signum() > 0) tr("{x} offen", "x" to formatMoney(balance))
    else tr("Nichts offen")
}

/** Ein Strich als Zeile: „01.03.2030: 2 × Pils 0,3 l (4,40 €)“, dazu das Fest. */
internal fun tabEntryText(e: TabEntry): String =
    "${formatPlainDate(e.day)}: ${e.quantity} × ${e.name} (${formatMoney(e.total)})" +
        if (e.eventTitle.isNotBlank()) " · ${e.eventTitle}" else ""

/**
 * Verzehrkonto unter „Ich“ (HUBIplan Verzehrkonto): offener Betrag, Obergrenze, offene Striche
 * und Rechnungen. Wie unter „Mein Bereich › Verzehrkonto“ im Browser; nur lesen.
 */
@Composable
internal fun VerzehrkontoSection(access: PortalAccess, vm: AppViewModel) {
    var tab by remember(access.id) { mutableStateOf<MyTab?>(null) }
    var error by remember(access.id) { mutableStateOf<Problem?>(null) }
    var attempt by remember(access.id) { mutableIntStateOf(0) }
    LaunchedEffect(access.id, attempt) {
        val api = vm.api() ?: return@LaunchedEffect
        try {
            tab = api.myTab(access.id)
            error = null
        } catch (e: ApiException) {
            if (e.status == 401) vm.deviceRevoked(e) else error = e.problem()
        }
    }
    SectionColumn {
        error?.let { ProblemNotice(it, onRetry = { attempt++ }, inset = false) }
        val t = tab
        if (t == null) {
            if (error == null) Loading()
            return@SectionColumn
        }
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Abstand.mittel), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                Text(
                    tr("Offen: {sum}", "sum" to formatMoney(t.balance)),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.asHeading(),
                )
                t.limit?.let {
                    Text(tr("Obergrenze: {sum}", "sum" to formatMoney(it)), style = MaterialTheme.typography.bodySmall)
                }
                if (t.open.isEmpty()) {
                    Text(tr("Auf deinem Verzehrkonto steht gerade nichts."))
                } else {
                    t.open.forEach { Text(tabEntryText(it)) }
                }
                Text(
                    tr("Der Verein rechnet das Offene gesammelt per Rechnung ab. Fehlt ein Strich oder ist einer zu viel, sag dem Thekendienst Bescheid."),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (t.invoices.isNotEmpty()) {
            Text(tr("Abgerechnet"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Abstand.mittel), verticalArrangement = Arrangement.spacedBy(Abstand.klein)) {
                    t.invoices.forEach { i ->
                        Text("${formatPlainDate(i.date)}: ${i.number}, ${i.subject} (${formatMoney(i.total)})")
                    }
                    Text(tr("Die Rechnungen findest du unter Rechnungen."), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

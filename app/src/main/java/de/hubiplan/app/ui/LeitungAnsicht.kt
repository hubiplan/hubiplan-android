package de.hubiplan.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import de.hubiplan.app.data.Api
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.LeadingEntry
import de.hubiplan.app.data.LedCourse
import de.hubiplan.app.data.LedCourseRow
import de.hubiplan.app.data.MyShift
import de.hubiplan.app.logik.Problem
import de.hubiplan.app.logik.formatPlainDate
import de.hubiplan.app.logik.formatWhen
import de.hubiplan.app.logik.problem
import de.hubiplan.app.logik.userText
import de.hubiplan.app.tr
import kotlinx.coroutines.launch

/** Bereiche von „Meine Leitung“ in fester Reihenfolge; [area] ist der Name in der Schnittstelle. */
internal enum class LeitungBereich(val area: String, private val labelText: () -> String, private val hintText: () -> String, val symbol: Strich) {
    TRAINING("training", { tr("Training") }, { tr("Anwesenheit abhaken und Einchecken per QR-Code") }, Strich.TRAINING),
    KURSE("courses", { tr("Kurse") }, { tr("Anwesenheit je Kurstag") }, Strich.TERMINE),
    MANNSCHAFTEN("teams", { tr("Mannschaften") }, { tr("Zu- und Absagen, Aufstellung") }, Strich.MITGLIEDER),
    DIENSTE("helpers", { tr("Meine Dienste") }, { tr("Deine Schichten bei Veranstaltungen") }, Strich.HELFER);

    val label: String get() = labelText()
    val hint: String get() = hintText()
}

/** Bereiche einer Leitung; was die App nicht kennt (neuerer Server), fällt weg. */
internal fun leitungBereiche(entry: LeadingEntry): List<LeitungBereich> =
    LeitungBereich.entries.filter { it.area in entry.areas }

/** „nächster Kurstag 05.01.2027 · Vereinsheim“ */
internal fun kursZeile(c: LedCourseRow): String = listOf(
    c.nextDay?.let { tr("nächster Kurstag {date}", "date" to formatPlainDate(it)) } ?: tr("alle Kurstage vorbei"),
    c.location,
).filter { it.isNotBlank() }.joinToString(" · ")

/**
 * „Meine Leitung“ (HUBIplan docs/mitarbeitende.md): Trainings, Kurse, Mannschaften und Dienste, die
 * das Konto leitet. Die Zuordnung ist das Recht, eine Rolle in der Verwaltung braucht es nicht.
 * Mitarbeitende ohne Mitgliedschaft sehen das unter „Start“, alle anderen unter „Mein Konto“
 * ([onClose] führt dorthin zurück).
 */
@Composable
internal fun LeitungPane(leading: List<LeadingEntry>, vm: AppViewModel, onClose: (() -> Unit)? = null) {
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var openArea by rememberSaveable { mutableStateOf<LeitungBereich?>(null) }
    val entry = leading.firstOrNull { it.key == openKey }
    val area = openArea?.takeIf { entry != null && it in leitungBereiche(entry) }
    if (onClose != null && area == null) BackHead(tr("Meine Leitung"), onBack = onClose)
    if (entry != null && area != null) {
        BackHead(area.label) { openArea = null }
        when (area) {
            LeitungBereich.TRAINING -> TrainingLeadPane(entry.base, vm)
            LeitungBereich.KURSE -> LedCoursesPane(entry.base, vm)
            LeitungBereich.MANNSCHAFTEN -> MannschaftenSection(entry.base, vm, staff = entry.kind == LeadingEntry.STAFF)
            LeitungBereich.DIENSTE -> LedDutiesPane(entry.base, vm)
        }
        return
    }
    SectionColumn {
        if (onClose == null) {
            Text(tr("Meine Leitung"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.asHeading())
        }
        leading.forEach { e ->
            Text(e.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
            val bereiche = leitungBereiche(e)
            if (bereiche.isEmpty()) {
                Text(tr("Du leitest gerade kein Training, keinen Kurs und keine Mannschaft. Das trägt der Verein ein."))
            }
            Column {
                bereiche.forEach { b ->
                    ListItem(
                        leadingContent = { Icon(strichsymbol(b.symbol), contentDescription = null) },
                        headlineContent = { Text(b.label) },
                        supportingContent = { Text(b.hint) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        modifier = Modifier.openRow {
                            openKey = e.key
                            openArea = b
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

/** Lädt einmal je [base]; Fehler und Laden zeigt der Rahmen, den Inhalt [content]. */
@Composable
private fun <T : Any> LedContent(base: String, vm: AppViewModel, load: suspend (Api) -> T, content: @Composable (T) -> Unit) {
    var data by remember(base) { mutableStateOf<T?>(null) }
    var error by remember(base) { mutableStateOf<Problem?>(null) }
    var attempt by remember(base) { mutableIntStateOf(0) }
    LaunchedEffect(base, attempt) {
        val api = vm.api() ?: return@LaunchedEffect
        try {
            data = load(api)
            error = null
        } catch (e: ApiException) {
            if (e.status == 401) vm.deviceRevoked(e) else error = e.problem()
        }
    }
    error?.let { ProblemNotice(it, onRetry = { attempt++ }, inset = false) }
    val d = data
    if (d != null) content(d) else if (error == null) Loading()
}

@Composable
private fun LedCoursesPane(base: String, vm: AppViewModel) {
    var open by rememberSaveable(base) { mutableStateOf<Int?>(null) }
    open?.let { event ->
        BackHandler { open = null }
        LedCoursePane(base, event, vm)
        return
    }
    SectionColumn {
        LedContent(base, vm, { it.ledCourses(base) }) { d ->
            if (d.courses.isEmpty()) Text(tr("Du leitest gerade keinen Kurs."))
            d.courses.forEach { c ->
                Flaechenkarte(onClick = { open = c.event }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Abstand.mittel), verticalArrangement = Arrangement.spacedBy(Abstand.eng)) {
                        Text(c.title, style = MaterialTheme.typography.titleSmall)
                        Text(kursZeile(c), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Anwesenheit eines Kurses: Kurstag wählen, Teilnehmende abhaken. */
@Composable
private fun LedCoursePane(base: String, event: Int, vm: AppViewModel) {
    SectionColumn {
        LedContent("$base$event", vm, { it.ledCourse(base, event) }) { loaded ->
            CourseAttendance(loaded, vm) { api, day, present -> api.setCourseDay(base, event, day, present) }
        }
    }
}

@Composable
private fun CourseAttendance(loaded: LedCourse, vm: AppViewModel, save: suspend (Api, String, List<Int>) -> LedCourse) {
    var course by remember(loaded) { mutableStateOf(loaded) }
    var day by rememberSaveable(loaded.event) { mutableStateOf(loaded.startDay) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun toggle(id: Int, present: Boolean) {
        val api = vm.api() ?: return
        if (busy) return
        busy = true
        problem = null
        scope.launch {
            try {
                course = save(api, day, course.presentOn(day, id, present))
            } catch (e: ApiException) {
                if (e.status == 401) vm.deviceRevoked(e) else problem = e.generalError ?: e.userText()
            } finally {
                busy = false
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Abstand.mittel)) {
        Text(course.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.asHeading())
        ActionNotice(problem, error = true) { problem = null }
        if (course.days.isEmpty()) {
            Text(tr("Der Kurs hat keine Kurstage."))
            return@Column
        }
        val index = course.days.indexOf(day).coerceAtLeast(0)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { day = course.days[index - 1] }, enabled = !busy && index > 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = tr("Voriger Kurstag"))
            }
            Text(
                tr("Kurstag {n} von {total}: {date}", "n" to index + 1, "total" to course.days.size, "date" to formatPlainDate(day)),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { day = course.days[index + 1] }, enabled = !busy && index < course.days.lastIndex) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = tr("Nächster Kurstag"))
            }
        }
        val future = course.isFuture(day)
        if (future) Text(tr("Anwesenheit gibt es erst am Kurstag."), style = MaterialTheme.typography.bodySmall)
        if (course.participants.isEmpty()) Text(tr("Noch keine Teilnehmenden."))
        course.participants.forEach { p ->
            LabeledCheckbox(
                label = p.name + " · " + tr("{n} von {total} Kurstagen", "n" to p.count, "total" to course.days.size),
                checked = day in p.attended,
                enabled = !busy && course.canEdit && !future,
                onCheckedChange = { on -> toggle(p.id, on) },
            )
        }
    }
}

@Composable
private fun LedDutiesPane(base: String, vm: AppViewModel) {
    SectionColumn {
        LedContent(base, vm, { it.ledDuties(base) }) { d ->
            if (d.mine.isEmpty()) Text(tr("Du bist gerade für keinen Dienst eingeteilt."))
            d.mine.forEach { DutyCard(it) }
        }
    }
}

@Composable
private fun DutyCard(m: MyShift) {
    Flaechenkarte(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Abstand.mittel), verticalArrangement = Arrangement.spacedBy(Abstand.eng)) {
            Text(m.duty, style = MaterialTheme.typography.titleSmall)
            Text(formatWhen(m.startsAt, m.endsAt, false))
            val line = listOf(m.location, m.plan).filter { it.isNotBlank() }.joinToString(" · ")
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall)
        }
    }
}

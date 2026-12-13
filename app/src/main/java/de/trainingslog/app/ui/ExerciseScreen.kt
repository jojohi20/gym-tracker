package de.trainingslog.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.trainingslog.app.MainViewModel
import de.trainingslog.app.UiState
import de.trainingslog.app.data.Exercise
import de.trainingslog.app.domain.Calc
import de.trainingslog.app.domain.Fmt
import de.trainingslog.app.domain.Metric
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.domain.WorkSet
import de.trainingslog.app.ui.theme.Barlow
import de.trainingslog.app.ui.theme.TNUM
import de.trainingslog.app.ui.theme.Tl
import de.trainingslog.app.ui.theme.condensed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

private var rowKeys = 0L

/**
 * One set row. [done] rows are real sets and get saved; rows that are not done are only
 * suggestions from last time (shown grey) until the reps are changed or the circle is tapped.
 */
class SetRowState(weight: String, reps: String, done: Boolean) {
    val key = rowKeys++
    val weight = TextFieldState(weight)
    val reps = TextFieldState(reps)
    var done by mutableStateOf(done)
}

/** Where the form saves to: the session id once there is one. [removable]: delete it again when emptied. */
class SaveTarget(id: Long?, val removable: Boolean) {
    var id by mutableStateOf(id)
}

/** State of the "Einheit eintragen" form. Every change is saved immediately (see [AutoSave]). */
class EntryForm {
    var ready by mutableStateOf(false)
    var date by mutableStateOf(LocalDate.now())
    val rows = mutableStateListOf<SetRowState>()
    /** Replaced on every [prefill]/[load], so a late save never lands in the wrong session. */
    var target by mutableStateOf(SaveTarget(null, removable = true))
        private set
    /** Editing an older session from the history (not today's entry). */
    val editingHistory get() = !target.removable
    private var saved: Pair<LocalDate, List<WorkSet>>? = null

    /**
     * Today's entry: today's session if there already is one (its sets done), plus the remaining
     * sets of the previous session as suggestions; without history, empty rows for the work-set count.
     */
    fun prefill(logs: List<SessionLog>, target: String, today: LocalDate = LocalDate.now()) {
        val current = logs.lastOrNull { it.date == today }
        val previous = logs.lastOrNull { it.id != current?.id }
        date = today
        rows.clear()
        current?.sets?.forEach { rows.add(SetRowState(Fmt.input(it.weightKg), it.reps.toString(), done = true)) }
        val have = rows.size
        if (previous != null) previous.sets.drop(have).forEach { rows.add(SetRowState(Fmt.input(it.weightKg), it.reps.toString(), done = false)) }
        else repeat((Calc.workSetCount(target) - have).coerceAtLeast(0)) { rows.add(SetRowState("", "", done = false)) }
        this.target = SaveTarget(current?.id, removable = true)
        saved = snapshot()
        ready = true
    }

    /** Edit a session from the history. */
    fun load(log: SessionLog) {
        date = log.date
        rows.clear()
        rows.addAll(log.sets.map { SetRowState(Fmt.input(it.weightKg), it.reps.toString(), done = true) })
        target = SaveTarget(log.id, removable = false)
        saved = snapshot()
    }

    /** A new row below the last one, with its values; it counts once its reps are changed or ticked. */
    fun addRow() {
        val l = rows.lastOrNull()
        rows.add(if (l != null) SetRowState(l.weight.text.toString(), l.reps.text.toString(), done = false) else SetRowState("", "", done = false))
    }

    /** Done rows with reps; empty weight = 0 (bodyweight). */
    fun collect(): List<WorkSet> = rows.mapNotNull { r ->
        val reps = Calc.parseNumber(r.reps.text.toString())?.roundToInt() ?: 0
        if (!r.done || reps <= 0) null else WorkSet(Calc.round2((Calc.parseNumber(r.weight.text.toString()) ?: 0.0).coerceAtLeast(0.0)), reps)
    }

    fun snapshot(): Pair<LocalDate, List<WorkSet>> = date to collect()

    /** Saves the current sets if they differ from what was last saved or loaded. */
    fun save(vm: MainViewModel, exerciseId: Long) {
        if (!ready) return
        val now = snapshot()
        if (now == saved) return
        saved = now
        vm.autosave(target, exerciseId, now.first, now.second)
    }
}

/** Saves [form] on every change, and once more when it leaves the screen. */
@Composable
internal fun AutoSave(form: EntryForm, exerciseId: Long, vm: MainViewModel) {
    LaunchedEffect(form, exerciseId) {
        snapshotFlow { form.snapshot() }.collect { form.save(vm, exerciseId) }
    }
    DisposableEffect(form, exerciseId) { onDispose { form.save(vm, exerciseId) } }
}

@Composable
fun ExerciseScreen(
    state: UiState,
    exerciseId: Long,
    startEditing: Boolean,
    vm: MainViewModel,
    onBack: () -> Unit,
    notify: Notifier,
) {
    val c = Tl.c
    val ex = state.exercise(exerciseId)
    Column(Modifier.fillMaxSize().background(c.bg)) {
        Band {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.padding(end = 4.dp)) { Icon(Icons.Back, "Zurück zu allen Übungen", tint = Color.White) }
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(ex?.name.orEmpty(), style = condensed(30), color = Color.White)
                    if (ex != null) Text("Sätze: ${ex.target}", fontSize = 14.sp, color = Color(0xFFC4C4BF))
                }
            }
        }
        if (ex != null) ExerciseBody(state, ex, startEditing, vm, onBack, notify)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.ExerciseBody(state: UiState, ex: Exercise, startEditing: Boolean, vm: MainViewModel, onBack: () -> Unit, notify: Notifier) {
    val c = Tl.c
    val logs = state.logs(ex.id)
    val scope = rememberCoroutineScope()
    // One page per metric: swipe left/right on the stats or the chart to switch, the chips follow.
    val metricPager = rememberPagerState { Metric.entries.size }
    val metric = Metric.entries[metricPager.currentPage]
    fun goMetric(i: Int) { scope.launch { metricPager.animateScrollToPage(i.coerceIn(0, Metric.entries.lastIndex)) } }
    val form = remember(ex.id) { EntryForm() }
    val scroll = rememberScrollState()
    val formBringer = remember { BringIntoViewRequester() }
    val editBringer = remember { BringIntoViewRequester() }
    val focus = LocalFocusManager.current

    LaunchedEffect(ex.id, state.loaded) { if (state.loaded && !form.ready) form.prefill(logs, ex.target) }
    // The history session being edited was deleted (or the data was imported): back to today's entry.
    LaunchedEffect(logs) {
        val id = form.target.id
        if (form.editingHistory && id != null && logs.none { it.id == id }) form.prefill(logs, ex.target)
    }
    AutoSave(form, ex.id, vm)

    Column(
        Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(scroll).padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        val swipeMetric = Modifier.pointerInput(Unit) {
            var dx = 0f
            detectHorizontalDragGestures(
                onDragStart = { dx = 0f },
                onDragEnd = {
                    val min = 48.dp.toPx()
                    if (dx < -min) goMetric(metricPager.currentPage + 1) else if (dx > min) goMetric(metricPager.currentPage - 1)
                },
            ) { ch, d -> ch.consume(); dx += d }
        }
        Column(swipeMetric) {
            Stats(logs)
            Spacer(Modifier.height(16.dp))
            Segmented(
                options = Metric.entries, selected = metric, label = { it.label }, onSelect = { goMetric(it.ordinal) },
                background = c.panel, inactiveText = c.ink, fontSize = 15.sp, modifier = Modifier.fillMaxWidth(),
            )
        }
        HorizontalPager(state = metricPager, modifier = Modifier.fillMaxWidth(), pageSpacing = 16.dp) { page ->
            val m = Metric.entries[page]
            Column {
                Text("${m.caption} (${m.unit})", fontSize = 13.sp, color = c.mute, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
                ProgressChart(logs, m, Modifier.fillMaxWidth().height(300.dp).padding(top = 6.dp))
            }
        }

        // Entry form
        Spacer(Modifier.height(22.dp))
        Panel(Modifier.bringIntoViewRequester(formBringer)) {
            PanelTitle(if (form.editingHistory) "Einheit vom ${Fmt.dateShort(form.date)} ändern" else "Einheit eintragen")
            EntryFormContent(form)
            SaveStatus(form)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                GhostButton("+ Satz", onClick = { form.addRow() })
                if (form.editingHistory) PrimaryButton("Fertig", modifier = Modifier.weight(1f), onClick = { focus.clearFocus(); form.prefill(logs, ex.target) })
            }
            Text(
                "Vorausgefüllt mit deiner letzten Einheit. Nur Arbeitssätze eintragen. 0 kg bedeutet Körpergewicht.",
                fontSize = 13.sp, color = c.mute, modifier = Modifier.padding(top = 10.dp, start = 4.dp),
            )
        }

        // History
        Spacer(Modifier.height(22.dp))
        Panel {
            PanelTitle("Verlauf")
            if (logs.isEmpty()) Text("Noch nichts eingetragen.", fontSize = 15.sp, color = c.mute, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            logs.asReversed().forEachIndexed { i, l ->
                if (i > 0) HorizontalDivider(color = c.line)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Fmt.dateLong(l.date), fontWeight = FontWeight.SemiBold, color = c.ink)
                        Text(Fmt.sets(l.sets), fontSize = 15.sp, color = c.mute)
                    }
                    GhostButton("Ändern", fontSize = 14.sp, onClick = {
                        form.load(l)
                        scope.launch { formBringer.bringIntoView() }
                    })
                    IconButton(onClick = {
                        if (form.target.id == l.id) form.prefill(logs.filter { it.id != l.id }, ex.target)
                        vm.deleteSession(l)
                        notify.show("Einheit vom ${Fmt.dateShort(l.date)} gelöscht", "Rückgängig") { vm.restoreSession(l) }
                    }) { Icon(Icons.Close, "Einheit vom ${Fmt.dateShort(l.date)} löschen", tint = c.mute, modifier = Modifier.size(20.dp)) }
                }
            }
        }

        // Edit exercise
        Spacer(Modifier.height(22.dp))
        EditExercise(ex, startEditing, Modifier.bringIntoViewRequester(editBringer), onOpened = { scope.launch { delay(250); editBringer.bringIntoView() } },
            onSave = { n, t -> vm.updateExercise(ex.id, n, t); focus.clearFocus(); notify.show("Übung aktualisiert") },
            onArchive = {
                vm.setArchived(ex.id, true)
                onBack()
                notify.show("${ex.name} entfernt", "Rückgängig") { vm.setArchived(ex.id, false) }
            })
        Spacer(Modifier.height(32.dp))
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun Stats(logs: List<SessionLog>) {
    val c = Tl.c
    val first = logs.firstOrNull(); val last = logs.lastOrNull()
    val cells: List<Triple<String, String, String>> = if (first == null || last == null) listOf(
        Triple("Letzter Top-Satz", "–", "Noch keine Einheit"), Triple("Bester Satz", "–", "Leg los"),
        Triple("e1RM aktuell", "–", ""), Triple("Einheiten", "0", ""),
    ) else {
        val best = Calc.bestSet(logs)!!
        val ea = Calc.bestE1rm(last.sets); val e0 = Calc.bestE1rm(first.sets); val de = ea - e0
        listOf(
            Triple("Letzter Top-Satz", Fmt.set(Calc.topSet(last.sets)!!), Fmt.dateLong(last.date)),
            Triple("Bester Satz", Fmt.set(best.first), Fmt.dateShort(best.second)),
            Triple(
                "e1RM aktuell", if (ea > 0) Fmt.num1(ea) + " kg" else "–",
                if (ea > 0) (if (de >= 0) "+" else "−") + Fmt.num1(kotlin.math.abs(de)) + " kg seit " + Fmt.dateShort(first.date) else "nur mit Zusatzgewicht",
            ),
            Triple("Einheiten", logs.size.toString(), "seit " + Fmt.dateShort(first.date)),
        )
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.line).padding(1.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        cells.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                row.forEach { (label, value, sub) ->
                    Column(Modifier.weight(1f).fillMaxHeight().background(c.bg).padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(label, fontSize = 13.sp, color = c.mute, maxLines = 1)
                        BasicText(
                            value, maxLines = 1, style = condensed(26).copy(color = c.ink),
                            autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = 26.sp, stepSize = 1.sp),
                        )
                        Text(sub, fontSize = 13.sp, color = c.mute, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
/** "Automatisch gespeichert" once the entry is in the database, otherwise how saving works. */
@Composable
internal fun SaveStatus(form: EntryForm, modifier: Modifier = Modifier) {
    val c = Tl.c
    val saved = form.target.id != null
    Text(
        if (saved) "✓ Automatisch gespeichert" else "Jeder Satz wird sofort gespeichert, sobald du Wiederholungen einträgst oder den Kreis antippst.",
        fontSize = 13.sp, color = if (saved) c.red else c.mute, fontWeight = if (saved) FontWeight.SemiBold else FontWeight.Normal,
        modifier = modifier.padding(start = 4.dp, top = 2.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
internal fun EntryFormContent(form: EntryForm, showDate: Boolean = true) {
    val c = Tl.c
    var picker by remember { mutableStateOf(false) }
    if (showDate) Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Datum", fontSize = 14.sp, color = c.mute, modifier = Modifier.weight(1f))
        Row(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).border(1.5.dp, c.line, RoundedCornerShape(10.dp))
                .background(c.bg).clickable(role = Role.Button, onClickLabel = "Datum wählen") { picker = true }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Fmt.dateLong(form.date) + if (form.date == LocalDate.now()) " (heute)" else "", fontSize = 16.sp, color = c.ink)
            Icon(Icons.Calendar, null, tint = c.mute, modifier = Modifier.padding(start = 8.dp).size(20.dp))
        }
    }
    if (picker) {
        val st = rememberDatePickerState(initialSelectedDateMillis = form.date.toEpochDay() * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { picker = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { form.date = LocalDate.ofEpochDay(Math.floorDiv(it, 86_400_000L)) }
                    picker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picker = false }) { Text("Abbrechen") } },
        ) { DatePicker(st) }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val btn = when {
            maxWidth >= 380.dp -> 44.dp
            maxWidth >= 330.dp -> 40.dp
            else -> 30.dp
        }
        // tick circle and remove button
        val side = if (maxWidth >= 330.dp) 36.dp else 32.dp
        val gap = if (maxWidth >= 330.dp) 6.dp else 4.dp
        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Spacer(Modifier.width(side))
                Text("kg", fontSize = 13.sp, color = c.mute, textAlign = TextAlign.Center, modifier = Modifier.weight(1.1f))
                Spacer(Modifier.width(12.dp))
                Text("Wdh.", fontSize = 13.sp, color = c.mute, textAlign = TextAlign.Center, modifier = Modifier.weight(.9f))
                Spacer(Modifier.width(side))
            }
            form.rows.forEachIndexed { i, row ->
                androidx.compose.runtime.key(row.key) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                        SetCheck(i, row.done, side) { row.done = !row.done }
                        val ink = if (row.done) c.ink else c.mute
                        Stepper(
                            state = row.weight, decimal = true, btn = btn, textColor = ink,
                            label = "Gewicht Satz ${i + 1} in kg", stepLabel = "Gewicht",
                            onStep = { d -> row.weight.setTextAndPlaceCursorAtEnd(Fmt.input(Calc.stepWeight(Calc.parseNumber(row.weight.text.toString()) ?: 0.0, d))) },
                            modifier = Modifier.weight(1.1f),
                        )
                        Text("×", color = c.mute, textAlign = TextAlign.Center, modifier = Modifier.width(12.dp))
                        // Entering the reps is what makes a set count.
                        Stepper(
                            state = row.reps, decimal = false, btn = btn, textColor = ink,
                            label = "Wiederholungen Satz ${i + 1}", stepLabel = "Wiederholungen",
                            onStep = { d ->
                                row.reps.setTextAndPlaceCursorAtEnd(Calc.stepReps(Calc.parseNumber(row.reps.text.toString())?.roundToInt() ?: 0, d).toString())
                                row.done = true
                            },
                            onType = { row.done = true },
                            modifier = Modifier.weight(.9f),
                        )
                        Box(
                            Modifier.size(side, 48.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { form.rows.remove(row) }
                                .semantics { contentDescription = "Satz ${i + 1} entfernen" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Close, null, tint = c.mute, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        }
    }
}

/** Set number in a circle; filled with a tick once the set is done (and saved). Tap toggles. */
@Composable
private fun SetCheck(index: Int, done: Boolean, width: Dp, onToggle: () -> Unit) {
    val c = Tl.c
    Box(
        Modifier.size(width, 48.dp).clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Checkbox, onClickLabel = if (done) "Satz zurücknehmen" else "Satz als erledigt markieren", onClick = onToggle)
            .semantics { contentDescription = "Satz ${index + 1}"; stateDescription = if (done) "erledigt" else "Vorschlag" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape)
                .then(if (done) Modifier.background(c.red) else Modifier.border(2.dp, c.line, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Text("✓", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
            else Text("${index + 1}", style = condensed(17), color = c.mute)
        }
    }
}

private val decimalRe = Regex("^\\d{0,4}([.,]\\d{0,2})?$")
private val intRe = Regex("^\\d{0,3}$")

/** Number field with − / + buttons. Accepts "," and "." as decimal separator. */
@Composable
private fun Stepper(
    state: TextFieldState,
    onStep: (Int) -> Unit,
    decimal: Boolean,
    btn: Dp,
    label: String,
    stepLabel: String,
    modifier: Modifier,
    textColor: Color = Tl.c.ink,
    onType: () -> Unit = {},
) {
    val c = Tl.c
    var focused by remember { mutableStateOf(false) }
    val typed by rememberUpdatedState(onType)
    val transformation = remember(decimal) {
        val re = if (decimal) decimalRe else intRe
        InputTransformation { if (!re.matches(asCharSequence())) revertAllChanges() else if (changes.changeCount > 0) typed() }
    }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.height(48.dp).clip(shape).border(1.5.dp, if (focused) c.blue else c.line, shape).background(c.bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton("−", "$stepLabel verringern", btn) { onStep(-1) }
        BasicTextField(
            state = state,
            inputTransformation = transformation,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, textAlign = TextAlign.Center, color = textColor, fontFeatureSettings = TNUM),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Next),
            cursorBrush = SolidColor(c.blue),
            modifier = Modifier.weight(1f).fillMaxHeight().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
            decorator = { inner ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (state.text.isEmpty()) Text("0", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = c.mute.copy(alpha = .6f))
                    inner()
                }
            },
        )
        StepButton("+", "$stepLabel erhöhen", btn) { onStep(1) }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, width: Dp, onClick: () -> Unit) {
    Box(
        Modifier.width(width).fillMaxHeight().clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, fontSize = 22.sp, color = Tl.c.mute) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditExercise(
    ex: Exercise,
    startOpen: Boolean,
    modifier: Modifier,
    onOpened: () -> Unit,
    onSave: (String, String) -> Unit,
    onArchive: () -> Unit,
) {
    val c = Tl.c
    var open by rememberSaveable(ex.id) { mutableStateOf(startOpen) }
    var name by remember(ex.id, ex.name) { mutableStateOf(TextFieldValue(ex.name, TextRange(0, ex.name.length))) }
    var target by remember(ex.id, ex.target) { mutableStateOf(ex.target) }
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(ex.id) {
        if (startOpen) {
            onOpened(); delay(300)
            try { nameFocus.requestFocus() } catch (_: IllegalStateException) {}
        }
    }
    Panel(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable { open = !open; if (open) onOpened() }.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Übung bearbeiten", fontWeight = FontWeight.SemiBold, color = c.ink, modifier = Modifier.weight(1f))
            Icon(Icons.Expand, if (open) "Zuklappen" else "Aufklappen", tint = c.mute, modifier = Modifier.rotate(if (open) 180f else 0f))
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 8.dp)) {
                val colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.blue, unfocusedBorderColor = c.line, focusedLabelColor = c.blue,
                    unfocusedContainerColor = c.bg, focusedContainerColor = c.bg, cursorColor = c.blue,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        name, { name = it }, label = { Text("Name") }, singleLine = true, colors = colors,
                        modifier = Modifier.weight(2f).focusRequester(nameFocus),
                    )
                    OutlinedTextField(
                        target, { target = it }, label = { Text("Sätze") }, placeholder = { Text("A+2") }, singleLine = true, colors = colors,
                        modifier = Modifier.weight(1f),
                    )
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GhostButton("Aus Plan entfernen", onClick = onArchive)
                    PrimaryButton(
                        "Übernehmen", modifier = Modifier.weight(1f), enabled = name.text.isNotBlank(),
                        onClick = { onSave(name.text.trim(), target.trim().ifEmpty { "2" }); open = false },
                    )
                }
                Text(
                    "Entfernte Übungen behalten ihren Verlauf und lassen sich in den Einstellungen wiederherstellen.",
                    fontSize = 13.sp, color = c.mute, modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                )
            }
        }
    }
}

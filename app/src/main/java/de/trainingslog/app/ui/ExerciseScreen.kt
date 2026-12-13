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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.Role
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

class SetRowState(weight: String, reps: String) {
    val key = rowKeys++
    val weight = TextFieldState(weight)
    val reps = TextFieldState(reps)
}

/** State of the "Einheit eintragen" form. */
class EntryForm {
    var ready by mutableStateOf(false)
    var date by mutableStateOf(LocalDate.now())
    val rows = mutableStateListOf<SetRowState>()
    var editingId by mutableStateOf<Long?>(null)
    var resetAfterSave = false

    /** Sets of the last session, or empty rows equal to the work-set count. */
    fun prefill(logs: List<SessionLog>, target: String) {
        editingId = null
        date = LocalDate.now()
        rows.clear()
        val last = logs.lastOrNull()
        if (last != null) rows.addAll(last.sets.map { SetRowState(Fmt.input(it.weightKg), it.reps.toString()) })
        else repeat(Calc.workSetCount(target)) { rows.add(SetRowState("", "")) }
        ready = true
    }

    fun load(log: SessionLog) {
        editingId = log.id
        date = log.date
        rows.clear()
        rows.addAll(log.sets.map { SetRowState(Fmt.input(it.weightKg), it.reps.toString()) })
    }

    /** Rows without reps are ignored; empty weight = 0 (bodyweight). */
    fun collect(): List<WorkSet> = rows.mapNotNull { r ->
        val reps = Calc.parseNumber(r.reps.text.toString())?.roundToInt() ?: 0
        if (reps <= 0) null else WorkSet(Calc.round2((Calc.parseNumber(r.weight.text.toString()) ?: 0.0).coerceAtLeast(0.0)), reps)
    }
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
    LaunchedEffect(logs) {
        val eid = form.editingId
        if (form.resetAfterSave || (eid != null && logs.none { it.id == eid })) {
            form.resetAfterSave = false
            form.prefill(logs, ex.target)
        }
    }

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
            PanelTitle(if (form.editingId != null) "Einheit vom ${Fmt.dateShort(form.date)} ändern" else "Einheit eintragen")
            EntryFormContent(form)
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                GhostButton("+ Satz", onClick = {
                    val l = form.rows.lastOrNull()
                    form.rows.add(if (l != null) SetRowState(l.weight.text.toString(), l.reps.text.toString()) else SetRowState("", ""))
                })
                if (form.editingId != null) GhostButton("Abbrechen", onClick = { focus.clearFocus(); form.prefill(logs, ex.target) })
                PrimaryButton(
                    if (form.editingId != null) "Änderung speichern" else "Speichern",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val sets = form.collect()
                        if (sets.isEmpty()) {
                            notify.show("Trag mindestens einen Satz mit Wiederholungen ein.")
                        } else {
                            val editing = form.editingId
                            vm.saveSession(ex.id, editing, form.date, sets)
                            focus.clearFocus()
                            if (editing != null) {
                                form.resetAfterSave = true
                                notify.show("Änderung gespeichert")
                            } else {
                                notify.show("Gespeichert: " + Fmt.set(Calc.topSet(sets)!!))
                            }
                        }
                    },
                )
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
            else -> 36.dp
        }
        val gap = if (maxWidth >= 330.dp) 6.dp else 4.dp
        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Spacer(Modifier.width(20.dp))
                Text("kg", fontSize = 13.sp, color = c.mute, textAlign = TextAlign.Center, modifier = Modifier.weight(1.15f))
                Spacer(Modifier.width(12.dp))
                Text("Wdh.", fontSize = 13.sp, color = c.mute, textAlign = TextAlign.Center, modifier = Modifier.weight(.85f))
                Spacer(Modifier.width(44.dp))
            }
            form.rows.forEachIndexed { i, row ->
                androidx.compose.runtime.key(row.key) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = condensed(18), color = c.mute, textAlign = TextAlign.Center, modifier = Modifier.width(20.dp))
                        Stepper(
                            state = row.weight, decimal = true, btn = btn,
                            label = "Gewicht Satz ${i + 1} in kg", stepLabel = "Gewicht",
                            onStep = { d -> row.weight.setTextAndPlaceCursorAtEnd(Fmt.input(Calc.stepWeight(Calc.parseNumber(row.weight.text.toString()) ?: 0.0, d))) },
                            modifier = Modifier.weight(1.15f),
                        )
                        Text("×", color = c.mute, textAlign = TextAlign.Center, modifier = Modifier.width(12.dp))
                        Stepper(
                            state = row.reps, decimal = false, btn = btn,
                            label = "Wiederholungen Satz ${i + 1}", stepLabel = "Wiederholungen",
                            onStep = { d -> row.reps.setTextAndPlaceCursorAtEnd(Calc.stepReps(Calc.parseNumber(row.reps.text.toString())?.roundToInt() ?: 0, d).toString()) },
                            modifier = Modifier.weight(.85f),
                        )
                        Box(
                            Modifier.size(44.dp, 48.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { form.rows.remove(row) }
                                .semantics { contentDescription = "Satz ${i + 1} entfernen" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Close, null, tint = c.mute, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        }
    }
}

private val decimalRe = Regex("^\\d{0,4}([.,]\\d{0,2})?$")
private val intRe = Regex("^\\d{0,3}$")
private val DecimalInput = InputTransformation { if (!decimalRe.matches(asCharSequence())) revertAllChanges() }
private val IntInput = InputTransformation { if (!intRe.matches(asCharSequence())) revertAllChanges() }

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
) {
    val c = Tl.c
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.height(48.dp).clip(shape).border(1.5.dp, if (focused) c.blue else c.line, shape).background(c.bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton("−", "$stepLabel verringern", btn) { onStep(-1) }
        BasicTextField(
            state = state,
            inputTransformation = if (decimal) DecimalInput else IntInput,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, textAlign = TextAlign.Center, color = c.ink, fontFeatureSettings = TNUM),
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

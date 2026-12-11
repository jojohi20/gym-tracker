package de.trainingslog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.trainingslog.app.MainViewModel
import de.trainingslog.app.R
import de.trainingslog.app.UiState
import de.trainingslog.app.data.Exercise
import de.trainingslog.app.domain.Calc
import de.trainingslog.app.domain.Fmt
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.domain.Streaks
import de.trainingslog.app.ui.theme.Tl
import de.trainingslog.app.ui.theme.condensed
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * Workout mode for one plan day: the whole exercise list, one exercise open at a time
 * with its sets pre-filled from last time. "Speichern & weiter" logs it for today and opens the next.
 * Progress comes from today's sessions, so leaving and coming back resumes the workout.
 */
@Composable
fun WorkoutScreen(state: UiState, dayId: Long, vm: MainViewModel, onClose: () -> Unit, notify: Notifier) {
    val c = Tl.c
    val today = remember { LocalDate.now() }
    val day = state.days.firstOrNull { it.id == dayId }
    val exercises = state.activeExercises(dayId)
    fun todayLog(e: Exercise): SessionLog? = state.logs(e.id).lastOrNull { it.date == today }
    val doneCount = exercises.count { todayLog(it) != null }
    // The exercise just saved counts as done before the database confirms it.
    var justSaved by remember { mutableStateOf(setOf<Long>()) }
    fun isDone(e: Exercise) = todayLog(e) != null || e.id in justSaved
    var current by rememberSaveable { mutableStateOf<Long?>(null) }
    var started by rememberSaveable { mutableStateOf(false) }
    if (!started && state.loaded) {
        started = true
        current = exercises.firstOrNull { todayLog(it) == null }?.id
    }
    val focus = LocalFocusManager.current
    val allDone = exercises.isNotEmpty() && exercises.all { isDone(it) }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Band {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, modifier = Modifier.padding(end = 4.dp)) { Icon(Icons.Back, "Training verlassen", tint = Color.White) }
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Training · " + (day?.name ?: ""), style = condensed(28), color = Color.White)
                    Text(
                        "Heute, " + Fmt.dateLong(today) + " · $doneCount von ${exercises.size} erledigt",
                        fontSize = 14.sp, color = Color(0xFFC4C4BF),
                    )
                }
            }
            // Progress bar
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, end = 12.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .15f))) {
                val f = if (exercises.isEmpty()) 0f else doneCount / exercises.size.toFloat()
                if (f > 0f) Box(Modifier.weight(f).fillMaxHeight().background(c.red))
                if (f < 1f) Spacer(Modifier.weight(1f - f))
            }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            if (allDone) FinishedCard(state, today, onClose)
            if (exercises.isEmpty()) {
                Text("Dieser Tag hat noch keine Übungen.", color = c.mute, modifier = Modifier.padding(8.dp))
            }
            exercises.forEachIndexed { i, e ->
                val open = e.id == current
                WorkoutItem(
                    index = i, exercise = e, logs = state.logs(e.id), today = todayLog(e), done = isDone(e), open = open,
                    onOpen = { focus.clearFocus(); current = if (open) null else e.id },
                    onSkip = {
                        focus.clearFocus()
                        current = nextOpen(exercises, e.id) { isDone(it) }
                    },
                    onSave = { form ->
                        val sets = form.collect()
                        if (sets.isEmpty()) {
                            notify.show("Trag mindestens einen Satz mit Wiederholungen ein.")
                        } else {
                            vm.saveSession(e.id, form.editingId, today, sets)
                            focus.clearFocus()
                            justSaved = justSaved + e.id
                            notify.show(e.name + ": " + Fmt.set(Calc.topSet(sets)!!))
                            current = nextOpen(exercises, e.id) { it.id == e.id || isDone(it) }
                        }
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            GhostButton(if (allDone) "Fertig" else "Training beenden", onClick = onClose, modifier = Modifier.fillMaxWidth())
            Text(
                "Fortschritt wird sofort gespeichert. Du kannst das Training jederzeit verlassen und später fortsetzen.",
                fontSize = 13.sp, color = c.mute, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** First exercise after [fromId] (wrapping around) that is not done, or null. */
private fun nextOpen(list: List<Exercise>, fromId: Long, done: (Exercise) -> Boolean): Long? {
    val i = list.indexOfFirst { it.id == fromId }
    return (1..list.size).map { list[(i + it) % list.size] }.firstOrNull { !done(it) }?.id
}

@Composable
private fun WorkoutItem(
    index: Int,
    exercise: Exercise,
    logs: List<SessionLog>,
    today: SessionLog?,
    done: Boolean,
    open: Boolean,
    onOpen: () -> Unit,
    onSkip: () -> Unit,
    onSave: (EntryForm) -> Unit,
) {
    val c = Tl.c
    val shape = RoundedCornerShape(14.dp)
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(open) { if (open) { delay(150); bring.bringIntoView() } }
    val previous = logs.lastOrNull { it.id != today?.id }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).bringIntoViewRequester(bring).clip(shape)
            .background(if (open) c.panel else c.bg)
            .border(if (open) 2.dp else 1.dp, if (open) c.red else c.line, shape),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClickLabel = if (open) "Zuklappen" else "Eintragen", onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(30.dp).clip(CircleShape)
                    .then(if (done) Modifier.background(c.red) else Modifier.border(2.dp, if (open) c.red else c.line, CircleShape))
                    .semantics { contentDescription = if (done) "erledigt" else "offen" },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (done) "✓" else "${index + 1}", fontWeight = FontWeight.Bold, color = if (done) Color.White else c.mute, textAlign = TextAlign.Center)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(exercise.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = c.ink, modifier = Modifier.weight(1f))
                    Text(exercise.target, fontSize = 13.sp, color = c.mute, modifier = Modifier.padding(start = 8.dp))
                }
                Text(
                    when {
                        today != null -> "Heute: " + Fmt.sets(today.sets)
                        previous != null -> "Letztes Mal: " + Fmt.sets(previous.sets)
                        else -> "Noch kein Eintrag"
                    },
                    fontSize = 14.sp, color = if (today != null) c.red else c.mute,
                )
            }
        }
        if (open) {
            val form = remember(exercise.id, today?.id) {
                EntryForm().apply { if (today != null) load(today) else prefill(logs, exercise.target) }
            }
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
                EntryFormContent(form, showDate = false)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("+ Satz", onClick = {
                        val l = form.rows.lastOrNull()
                        form.rows.add(if (l != null) SetRowState(l.weight.text.toString(), l.reps.text.toString()) else SetRowState("", ""))
                    })
                    if (today == null) GhostButton("Später", onClick = onSkip)
                    PrimaryButton(
                        if (today != null) "Ändern" else "Speichern & weiter",
                        modifier = Modifier.weight(1f), onClick = { onSave(form) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FinishedCard(state: UiState, today: LocalDate, onClose: () -> Unit) {
    val c = Tl.c
    val streak = remember(state) { state.streak(today) }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14.dp)).background(c.band).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_notification), null, tint = c.red, modifier = Modifier.size(36.dp))
            Text("Training abgeschlossen", style = condensed(28), color = Color.White, modifier = Modifier.padding(start = 8.dp))
        }
        val names = state.days.associate { it.id to it.name }
        Text(
            when {
                streak.thisWeekComplete -> "Beide Trainings diese Woche erledigt. Deine Serie: " + Streaks.weeks(streak.weeks) + "."
                else -> "Diese Woche fehlt noch: " + Streaks.join(streak.missing.mapNotNull { names[it] }) + "."
            },
            fontSize = 15.sp, color = Color(0xFFDADAD5), modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
        )
        PrimaryButton("Fertig", onClick = onClose, modifier = Modifier.fillMaxWidth())
    }
}

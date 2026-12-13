package de.trainingslog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import de.trainingslog.app.data.Day
import de.trainingslog.app.domain.StreakInfo
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.trainingslog.app.UiState
import de.trainingslog.app.data.Exercise
import de.trainingslog.app.domain.Calc
import de.trainingslog.app.domain.Fmt
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.ui.theme.Tl
import de.trainingslog.app.ui.theme.condensed

@Composable
fun OverviewScreen(
    state: UiState,
    dayId: Long,
    onSelectDay: (Long) -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    remindersOn: Boolean = true,
    onStartWorkout: () -> Unit = {},
) {
    val c = Tl.c
    val days = state.days
    val scope = rememberCoroutineScope()
    // One page per training day: swipe left/right to switch, the tabs follow.
    val pager = rememberPagerState(initialPage = days.indexOfFirst { it.id == dayId }.coerceAtLeast(0)) { days.size }
    LaunchedEffect(pager.settledPage, days) {
        days.getOrNull(pager.settledPage)?.let { if (it.id != dayId) onSelectDay(it.id) }
    }
    LaunchedEffect(dayId, days) {
        val i = days.indexOfFirst { it.id == dayId }
        if (i >= 0 && i != pager.currentPage && !pager.isScrollInProgress) pager.scrollToPage(i)
    }
    val day = days.getOrNull(pager.currentPage)
    val exercises = day?.let { state.activeExercises(it.id) }.orEmpty()
    Column(Modifier.fillMaxSize().background(c.bg)) {
        Band {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Trainingslog", style = condensed(32), color = Color.White, modifier = Modifier.weight(1f))
                Box {
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.More, "Menü", tint = Color.White) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Einstellungen") }, onClick = { menu = false; onSettings() })
                    }
                }
            }
            Segmented(
                options = days, selected = day, label = { it.name },
                onSelect = { d -> scope.launch { pager.animateScrollToPage(days.indexOf(d)) } },
                background = Color.White.copy(alpha = 0.1f), inactiveText = Color(0xFFDADAD5),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, end = 12.dp),
            )
        }
        val nav = WindowInsets.navigationBars.asPaddingValues()
        val today = java.time.LocalDate.now()
        val streak = remember(state, today) { state.streak(today) }
        HorizontalPager(
            state = pager, key = { days[it].id }, beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { page ->
            val d = days[page]
            DayList(state, d, streak, remindersOn, onOpen, onAdd, onSettings)
        }
        // Start / resume today's workout for the visible day
        val done = exercises.count { e -> state.logs(e.id).any { it.date == today } }
        HorizontalDivider(color = c.line)
        Box(
            Modifier.fillMaxWidth().background(c.bg)
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp + nav.calculateBottomPadding()),
        ) {
            PrimaryButton(
                when {
                    exercises.isNotEmpty() && done == exercises.size -> "✓ Training ansehen · ${day?.name.orEmpty()}"
                    done > 0 -> "▶ Training fortsetzen · $done/${exercises.size}"
                    else -> "▶ Training starten · ${day?.name.orEmpty()}"
                },
                onClick = { day?.let { if (it.id != dayId) onSelectDay(it.id) }; onStartWorkout() },
                enabled = exercises.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            )
        }
    }
}

@Composable
private fun DayList(
    state: UiState,
    day: Day,
    streak: StreakInfo,
    remindersOn: Boolean,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = Tl.c
    val exercises = state.activeExercises(day.id)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
    ) {
        item { StreakCard(streak, state.days, remindersOn, onReminders = onSettings) }
        item {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
                Text(day.name, style = condensed(26), color = c.ink, modifier = Modifier.weight(1f))
                Text("A = Aufwärmsatz", fontSize = 14.sp, color = c.mute)
            }
        }
        items(exercises, key = { it.id }) { e -> ExerciseRow(e, state.logs(e.id)) { onOpen(e.id) } }
        item {
            Box(
                Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                    .border(1.5.dp, c.line, RoundedCornerShape(10.dp)).clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { Text("+ Übung hinzufügen", fontWeight = FontWeight.SemiBold, color = c.mute) }
        }
    }
}

@Composable
private fun ExerciseRow(e: Exercise, logs: List<SessionLog>, onClick: () -> Unit) {
    val c = Tl.c
    val ta = logs.lastOrNull()?.let { Calc.topSet(it.sets) }
    val tb = logs.getOrNull(logs.size - 2)?.let { Calc.topSet(it.sets) }
    val delta = if (ta != null && tb != null) Calc.delta(tb, ta) else null
    Column(
        Modifier.fillMaxWidth().heightIn(min = 66.dp).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(e.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 21.sp, color = c.ink, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(e.target, fontSize = 13.sp, color = c.mute, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                ta?.let(Fmt::set) ?: "Noch kein Eintrag", fontSize = 15.sp, color = c.mute,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(
                delta?.first.orEmpty(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                color = if (delta?.second == true) c.red else c.mute, textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 8.dp),
            )
            Spacer(Modifier.width(12.dp))
            Sparkline(logs, Modifier.size(84.dp, 30.dp))
        }
    }
    HorizontalDivider(color = c.line)
}

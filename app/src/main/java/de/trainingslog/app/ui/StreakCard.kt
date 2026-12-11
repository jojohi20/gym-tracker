package de.trainingslog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.trainingslog.app.R
import de.trainingslog.app.data.Day
import de.trainingslog.app.domain.Fmt
import de.trainingslog.app.domain.StreakInfo
import de.trainingslog.app.domain.Streaks
import de.trainingslog.app.ui.theme.Tl
import de.trainingslog.app.ui.theme.condensed

/** Duolingo-style weekly streak: days with the streak (or without), this week's two workouts, last 8 weeks. */
@Composable
fun StreakCard(info: StreakInfo, days: List<Day>, remindersOn: Boolean, onReminders: () -> Unit) {
    val c = Tl.c
    val (big, line) = when {
        info.alive -> Streaks.days(info.daysActive) + " Serie" to
            Streaks.weeks(info.weeks) + " in Folge · Rekord " + Streaks.weeks(info.best)
        info.lost -> Streaks.days(info.lostDays) + " ohne Serie" to
            "Letzte Serie: " + Streaks.weeks(info.lastStreakWeeks) + " · Rekord " + Streaks.weeks(info.best)
        else -> "Noch keine Serie" to "Trainiere beide Tage in einer Woche (Mo–So)."
    }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(14.dp)).background(c.panel).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_notification), null,
                tint = if (info.alive) c.red else c.mute.copy(alpha = .5f), modifier = Modifier.size(40.dp),
            )
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(big, style = condensed(28), color = c.ink)
                Text(line, fontSize = 14.sp, color = c.mute)
            }
        }
        if (info.required.isNotEmpty()) {
            Text(
                when {
                    info.thisWeekComplete -> "Diese Woche geschafft"
                    info.alive -> "Diese Woche, bis Sonntag:"
                    else -> "Diese Woche:"
                },
                fontSize = 13.sp, color = c.mute, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                info.required.forEach { id ->
                    val done = id in info.doneThisWeek
                    val name = days.firstOrNull { it.id == id }?.name.orEmpty()
                    Box(
                        Modifier.weight(1f).heightIn(min = 36.dp).clip(RoundedCornerShape(8.dp))
                            .then(if (done) Modifier.background(c.red) else Modifier.border(1.5.dp, c.line, RoundedCornerShape(8.dp)))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (if (done) "✓ " else "") + name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = if (done) androidx.compose.ui.graphics.Color.White else c.mute,
                        )
                    }
                }
            }
        }
        // Last 8 weeks, oldest first
        val doneCount = info.recent.count { it.complete }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp)
                .semantics { contentDescription = "Letzte ${info.recent.size} Wochen: $doneCount geschafft" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("8 Wochen", fontSize = 13.sp, color = c.mute, modifier = Modifier.padding(end = 10.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                info.recent.forEach { w ->
                    Box(
                        Modifier.size(16.dp).clip(CircleShape).then(
                            when {
                                w.complete -> Modifier.background(c.red)
                                w.current -> Modifier.border(2.dp, c.red, CircleShape)
                                else -> Modifier.background(c.line)
                            },
                        ),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.End) {
            Text("diese Woche ab " + Fmt.dateShort(info.recent.last().monday), fontSize = 12.sp, color = c.mute)
        }
        if (!remindersOn) {
            Box(
                Modifier.padding(top = 8.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onReminders),
                contentAlignment = Alignment.CenterStart,
            ) { Text("Erinnerungen einschalten ›", fontWeight = FontWeight.SemiBold, color = c.red) }
        }
    }
}

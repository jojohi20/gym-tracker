package de.trainingslog.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** One week (Monday–Sunday) in the streak row. */
data class WeekMark(val monday: LocalDate, val complete: Boolean, val current: Boolean)

/**
 * Weekly streak: a week counts when every training day of the plan
 * (Brust/Rücken and Arme) was trained at least once between Monday and Sunday.
 * The current week only breaks the streak once it is over.
 */
data class StreakInfo(
    /** Consecutive complete weeks, including the current week if it is already complete. */
    val weeks: Int,
    /** Days since the Monday the current streak started (inclusive), 0 if there is none. */
    val daysActive: Int,
    /** Days since the last day covered by a streak, when the streak was lost; 0 otherwise. */
    val lostDays: Int,
    /** Length in weeks of the streak that was lost. */
    val lastStreakWeeks: Int,
    /** Longest streak ever, in weeks. */
    val best: Int,
    /** Plan days that must be trained each week. */
    val required: List<Long>,
    /** Plan days already trained this week. */
    val doneThisWeek: Set<Long>,
    /** The last weeks, oldest first; the last entry is the current week. */
    val recent: List<WeekMark>,
) {
    val alive: Boolean get() = weeks > 0
    val lost: Boolean get() = weeks == 0 && lastStreakWeeks > 0
    val thisWeekComplete: Boolean get() = required.isNotEmpty() && doneThisWeek.containsAll(required)
    val missing: List<Long> get() = required.filter { it !in doneThisWeek }
}

object Streaks {
    fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * @param trainings date and plan-day id of every logged session
     * @param required plan-day ids that must all be trained in a week
     */
    fun compute(trainings: List<Pair<LocalDate, Long>>, required: List<Long>, today: LocalDate, recentWeeks: Int = 8): StreakInfo {
        val cur = monday(today)
        val done: Map<LocalDate, Set<Long>> = trainings
            .filter { !it.first.isAfter(today) }
            .groupBy({ monday(it.first) }, { it.second })
            .mapValues { it.value.toSet() }
        fun complete(m: LocalDate) = required.isNotEmpty() && done[m]?.containsAll(required) == true
        fun runEndingAt(end: LocalDate): Pair<Int, LocalDate> {
            var m = end; var n = 0; var start = end
            while (complete(m)) { n++; start = m; m = m.minusWeeks(1) }
            return n to start
        }

        // The open current week doesn't break the streak: count from last week unless this week is done.
        val (weeks, start) = runEndingAt(if (complete(cur)) cur else cur.minusWeeks(1))
        val daysActive = if (weeks > 0) ChronoUnit.DAYS.between(start, today).toInt() + 1 else 0

        val earliest = done.keys.minOrNull()
        var lostDays = 0
        var lastStreakWeeks = 0
        if (weeks == 0 && earliest != null) {
            var k = cur.minusWeeks(1)
            while (!k.isBefore(earliest)) {
                if (complete(k)) {
                    lastStreakWeeks = runEndingAt(k).first
                    lostDays = ChronoUnit.DAYS.between(k.plusDays(6), today).toInt()
                    break
                }
                k = k.minusWeeks(1)
            }
        }

        var best = 0
        if (earliest != null) {
            var run = 0; var m: LocalDate = earliest
            while (!m.isAfter(cur)) {
                run = if (complete(m)) run + 1 else 0
                best = maxOf(best, run)
                m = m.plusWeeks(1)
            }
        }

        val recent = (recentWeeks - 1 downTo 0).map { i ->
            val w = cur.minusWeeks(i.toLong())
            WeekMark(w, complete(w), w == cur)
        }
        return StreakInfo(weeks, daysActive, lostDays, lastStreakWeeks, best, required, done[cur].orEmpty(), recent)
    }

    fun days(n: Int) = if (n == 1) "1 Tag" else "$n Tage"
    fun weeks(n: Int) = if (n == 1) "1 Woche" else "$n Wochen"

    /** "Arme" or "Brust/Rücken und Arme". */
    fun join(names: List<String>): String = when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> names.dropLast(1).joinToString(", ") + " und " + names.last()
    }

    /** Days on which a reminder may be sent. */
    val REMINDER_DAYS = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    /** Extra Sunday reminder, besides the chosen time. */
    val SUNDAY_MORNING: java.time.LocalTime = java.time.LocalTime.of(10, 0)

    /**
     * Wednesday: only if nothing has been trained yet this week.
     * Friday, Saturday and Sunday: if at least one workout is still missing.
     */
    fun shouldRemind(info: StreakInfo, day: DayOfWeek): Boolean = info.required.isNotEmpty() && when (day) {
        DayOfWeek.WEDNESDAY -> info.doneThisWeek.none { it in info.required }
        DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> !info.thisWeekComplete
        else -> false
    }

    /** Title and text of the reminder notification, or null if no reminder is due today ([force]: always, for the test button). */
    fun reminderText(
        info: StreakInfo,
        dayNames: Map<Long, String>,
        today: LocalDate,
        force: Boolean = false,
        sundayMorning: Boolean = false,
    ): Pair<String, String>? {
        val missing = join(info.missing.mapNotNull { dayNames[it] })
        if (!force && !shouldRemind(info, today.dayOfWeek)) return null
        if (info.thisWeekComplete || info.required.isEmpty()) {
            return "Diese Woche geschafft" to "Beide Trainings sind erledigt. Deine Serie: ${weeks(info.weeks)}."
        }
        val sunday = today.dayOfWeek == DayOfWeek.SUNDAY
        return when {
            info.alive && sunday && sundayMorning -> "Heute ist der letzte Tag der Woche" to "Noch offen: $missing. Trainiere heute, damit deine Serie von ${weeks(info.weeks)} hält."
            info.alive && sunday -> "Letzte Chance für deine Serie" to "Heute fehlt noch: $missing. Sonst reißt deine Serie von ${weeks(info.weeks)}."
            info.alive -> "Deine Serie: ${weeks(info.weeks)}" to "Diese Woche fehlt noch: $missing. Du hast bis Sonntag Zeit."
            info.lost -> "Hol dir deine Serie zurück" to "Seit ${days(info.lostDays)} ohne Serie. Diese Woche fehlt noch: $missing."
            else -> "Starte deine Serie" to "Trainiere diese Woche noch: $missing."
        }
    }
}

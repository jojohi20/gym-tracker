package de.trainingslog.app

import de.trainingslog.app.domain.Streaks
import de.trainingslog.app.reminders.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class StreakTest {
    private val B = 1L // Brust/Rücken
    private val A = 2L // Arme
    private val req = listOf(B, A)
    // Thursday 10.12.2026; its week starts Monday 07.12.
    private val today = LocalDate.of(2026, 12, 10)
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun mondayIsStartOfWeek() {
        assertEquals(d("2026-12-07"), Streaks.monday(d("2026-12-07")))
        assertEquals(d("2026-12-07"), Streaks.monday(d("2026-12-13")))
        assertEquals(d("2026-12-14"), Streaks.monday(d("2026-12-14")))
    }

    @Test fun noTrainings_noStreak() {
        val s = Streaks.compute(emptyList(), req, today)
        assertEquals(0, s.weeks); assertFalse(s.alive); assertFalse(s.lost); assertEquals(0, s.best)
    }

    @Test fun openWeekDoesNotBreakStreak() {
        // last two weeks complete, this week only Brust so far
        val t = listOf(
            d("2026-11-24") to B, d("2026-11-27") to A,
            d("2026-12-01") to A, d("2026-12-06") to B, // Sunday still counts for that week
            d("2026-12-08") to B,
        )
        val s = Streaks.compute(t, req, today)
        assertEquals(2, s.weeks)
        assertTrue(s.alive)
        assertEquals(listOf(A), s.missing)
        assertEquals(18, s.daysActive) // Mon 23.11. .. Thu 10.12. inclusive
    }

    @Test fun completeCurrentWeekCounts() {
        val t = listOf(d("2026-12-01") to A, d("2026-12-02") to B, d("2026-12-07") to B, d("2026-12-09") to A)
        val s = Streaks.compute(t, req, today)
        assertEquals(2, s.weeks); assertTrue(s.thisWeekComplete); assertEquals(2, s.best)
    }

    @Test fun twoSessionsOfSameDayDoNotCount() {
        val t = listOf(d("2026-11-30") to B, d("2026-12-03") to B)
        assertEquals(0, Streaks.compute(t, req, today).weeks)
    }

    @Test fun missedWeekLosesStreak() {
        // 3 complete weeks ending with week of 16.11., then week of 23.11. missed
        val t = listOf(
            d("2026-11-02") to B, d("2026-11-04") to A,
            d("2026-11-09") to B, d("2026-11-10") to A,
            d("2026-11-16") to B, d("2026-11-22") to A,
            d("2026-11-24") to B,
        )
        val s = Streaks.compute(t, req, today)
        assertEquals(0, s.weeks)
        assertTrue(s.lost)
        assertEquals(3, s.lastStreakWeeks)
        assertEquals(3, s.best)
        assertEquals(18, s.lostDays) // last covered day Sun 22.11. → Thu 10.12.
    }

    @Test fun recentWeeksRow() {
        val t = listOf(d("2026-12-01") to A, d("2026-12-02") to B)
        val r = Streaks.compute(t, req, today, recentWeeks = 3).recent
        assertEquals(listOf(false, true, false), r.map { it.complete })
        assertEquals(listOf(false, false, true), r.map { it.current })
    }

    private val names = mapOf(B to "Brust/Rücken", A to "Arme")
    private val wed = d("2026-12-09")
    private val fri = d("2026-12-11")
    private val sun = d("2026-12-13")
    private fun week(vararg t: Pair<LocalDate, Long>, at: LocalDate) =
        Streaks.compute(listOf(d("2026-12-01") to A, d("2026-12-02") to B) + t, req, at) // last week complete

    @Test fun wednesday_onlyIfNothingTrained() {
        val nothing = week(at = wed)
        assertEquals(
            "Deine Serie: 1 Woche" to "Diese Woche fehlt noch: Brust/Rücken und Arme. Du hast bis Sonntag Zeit.",
            Streaks.reminderText(nothing, names, wed),
        )
        val one = week(d("2026-12-08") to B, at = wed)
        assertNull(Streaks.reminderText(one, names, wed))
    }

    @Test fun fridayAndSunday_ifOneIsMissing() {
        val oneFri = week(d("2026-12-08") to B, at = fri)
        assertEquals("Deine Serie: 1 Woche" to "Diese Woche fehlt noch: Arme. Du hast bis Sonntag Zeit.", Streaks.reminderText(oneFri, names, fri))
        val noneFri = week(at = fri)
        assertEquals("Diese Woche fehlt noch: Brust/Rücken und Arme. Du hast bis Sonntag Zeit.", Streaks.reminderText(noneFri, names, fri)!!.second)
        val oneSun = week(d("2026-12-08") to B, at = sun)
        assertEquals("Letzte Chance für deine Serie" to "Heute fehlt noch: Arme. Sonst reißt deine Serie von 1 Woche.", Streaks.reminderText(oneSun, names, sun))
        val doneSun = week(d("2026-12-08") to B, d("2026-12-10") to A, at = sun)
        assertNull(Streaks.reminderText(doneSun, names, sun))
    }

    @Test fun otherDays_noReminder() {
        val nothing = week(at = today) // Thursday
        assertNull(Streaks.reminderText(nothing, names, today))
        assertEquals("Diese Woche fehlt noch: Brust/Rücken und Arme. Du hast bis Sonntag Zeit.", Streaks.reminderText(nothing, names, today, force = true)!!.second)
    }

    @Test fun noStreakYet_texts() {
        val none = Streaks.compute(emptyList(), req, wed)
        assertEquals("Starte deine Serie" to "Trainiere diese Woche noch: Brust/Rücken und Arme.", Streaks.reminderText(none, names, wed))
    }

    @Test fun nextReminderTime_wedFriSun() {
        val s = ReminderSettings(true, 18, 0)
        // Monday → Wednesday; Wednesday 17:59 → same day; Wednesday 18:00 → Friday; Thursday → Friday; Friday evening → Sunday; Sunday evening → next Wednesday
        assertEquals(LocalDateTime.of(2026, 12, 9, 18, 0), s.next(LocalDateTime.of(2026, 12, 7, 9, 0)))
        assertEquals(LocalDateTime.of(2026, 12, 9, 18, 0), s.next(LocalDateTime.of(2026, 12, 9, 17, 59)))
        assertEquals(LocalDateTime.of(2026, 12, 11, 18, 0), s.next(LocalDateTime.of(2026, 12, 9, 18, 0)))
        assertEquals(LocalDateTime.of(2026, 12, 11, 18, 0), s.next(LocalDateTime.of(2026, 12, 10, 10, 0)))
        assertEquals(LocalDateTime.of(2026, 12, 13, 18, 0), s.next(LocalDateTime.of(2026, 12, 11, 20, 0)))
        assertEquals(LocalDateTime.of(2026, 12, 16, 18, 0), s.next(LocalDateTime.of(2026, 12, 13, 18, 30)))
    }
}

package de.trainingslog.app

import de.trainingslog.app.domain.Streaks
import de.trainingslog.app.reminders.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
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

    @Test fun reminderText() {
        val names = mapOf(B to "Brust/Rücken", A to "Arme")
        val open = Streaks.compute(listOf(d("2026-12-01") to A, d("2026-12-02") to B, d("2026-12-08") to B), req, today)
        assertEquals("Deine Serie: 1 Woche" to "Diese Woche fehlt noch: Arme. Du hast bis Sonntag Zeit.", Streaks.reminderText(open, names, today))
        val sunday = d("2026-12-13")
        assertEquals("Letzte Chance für deine Serie", Streaks.reminderText(open, names, sunday)!!.first)
        val none = Streaks.compute(emptyList(), req, today)
        assertEquals("Trainiere diese Woche noch: Brust/Rücken und Arme.", Streaks.reminderText(none, names, today)!!.second)
        val done = Streaks.compute(listOf(d("2026-12-07") to A, d("2026-12-08") to B), req, today)
        assertNull(Streaks.reminderText(done, names, today))
    }

    @Test fun nextReminderTime() {
        val s = ReminderSettings(true, 18, 0, setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY))
        // Thursday 10:00 → Sunday 18:00
        assertEquals(LocalDateTime.of(2026, 12, 13, 18, 0), s.next(LocalDateTime.of(2026, 12, 10, 10, 0)))
        // Wednesday 17:59 → same day 18:00; Wednesday 18:00 → Sunday
        assertEquals(LocalDateTime.of(2026, 12, 9, 18, 0), s.next(LocalDateTime.of(2026, 12, 9, 17, 59)))
        assertEquals(LocalDateTime.of(2026, 12, 13, 18, 0), s.next(LocalDateTime.of(2026, 12, 9, 18, 0)))
        assertNull(s.copy(days = emptySet()).next(LocalDateTime.of(2026, 12, 9, 18, 0)))
    }
}

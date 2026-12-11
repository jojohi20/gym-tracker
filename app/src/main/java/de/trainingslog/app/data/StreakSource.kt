package de.trainingslog.app.data

import android.content.Context
import de.trainingslog.app.domain.StreakInfo
import de.trainingslog.app.domain.Streaks
import java.time.LocalDate

/** Loads the weekly streak straight from the database (for the widget and reminders). */
object StreakSource {
    suspend fun load(context: Context, today: LocalDate = LocalDate.now()): Pair<StreakInfo, Map<Long, String>> {
        val dao = AppDatabase.get(context).dao()
        val days = dao.allDays()
        val active = dao.requiredDayIds().toSet()
        val required = days.filter { it.id in active }.map { it.id }
        val info = Streaks.compute(dao.trainingDays().map { it.date to it.dayId }, required, today)
        return info to days.associate { it.id to it.name }
    }
}

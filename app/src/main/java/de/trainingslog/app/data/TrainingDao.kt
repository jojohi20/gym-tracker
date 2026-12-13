package de.trainingslog.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.domain.WorkSet
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface TrainingDao {
    @Query("SELECT * FROM days ORDER BY position, id")
    fun days(): Flow<List<Day>>

    @Query("SELECT * FROM exercises ORDER BY dayId, position, id")
    fun exercises(): Flow<List<Exercise>>

    @Transaction
    @Query("SELECT * FROM sessions ORDER BY date, createdAt, id")
    fun sessions(): Flow<List<SessionWithSets>>

    @Transaction
    @Query("SELECT * FROM sessions ORDER BY date, createdAt, id")
    suspend fun allSessions(): List<SessionWithSets>

    @Query("SELECT * FROM days ORDER BY position, id")
    suspend fun allDays(): List<Day>

    @Query("SELECT * FROM exercises ORDER BY dayId, position, id")
    suspend fun allExercises(): List<Exercise>

    /** Date and plan day of every session, for the weekly streak. */
    @Query("SELECT s.date AS date, e.dayId AS dayId FROM sessions s JOIN exercises e ON e.id = s.exerciseId")
    suspend fun trainingDays(): List<TrainingDay>

    /** Plan days that have at least one active exercise. */
    @Query("SELECT DISTINCT dayId FROM exercises WHERE archived = 0")
    suspend fun requiredDayIds(): List<Long>

    @Insert suspend fun insertDays(d: List<Day>)
    @Insert suspend fun insertExercise(e: Exercise): Long
    @Insert suspend fun insertExercises(e: List<Exercise>)
    @Insert suspend fun insertSession(s: Session): Long
    @Insert suspend fun insertSets(s: List<SetEntry>)

    @Query("UPDATE days SET name = :name WHERE id = :id")
    suspend fun renameDay(id: Long, name: String)

    @Query("UPDATE exercises SET name = :name, target = :target WHERE id = :id")
    suspend fun updateExercise(id: Long, name: String, target: String)

    @Query("UPDATE exercises SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM exercises WHERE dayId = :dayId")
    suspend fun nextPosition(dayId: Long): Int

    @Query("UPDATE sessions SET date = :date WHERE id = :id")
    suspend fun updateSessionDate(id: Long, date: LocalDate)

    @Query("DELETE FROM sets WHERE sessionId = :sessionId")
    suspend fun deleteSets(sessionId: Long)

    @Query("DELETE FROM sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT COUNT(*) FROM sessions WHERE id = :id")
    suspend fun sessionExists(id: Long): Int

    @Query("DELETE FROM days")
    suspend fun deleteAllDays()

    @Transaction
    suspend fun saveSession(sessionId: Long?, exerciseId: Long, date: LocalDate, sets: List<WorkSet>): Long {
        // A session deleted meanwhile (e.g. from the history) is created again instead of failing.
        val id = if (sessionId == null || sessionExists(sessionId) == 0) {
            insertSession(Session(exerciseId = exerciseId, date = date, createdAt = System.currentTimeMillis()))
        } else {
            updateSessionDate(sessionId, date)
            deleteSets(sessionId)
            sessionId
        }
        insertSets(sets.mapIndexed { i, s -> SetEntry(sessionId = id, index = i, weightKg = s.weightKg, reps = s.reps) })
        return id
    }

    /** Re-insert a deleted session with its original id (undo). */
    @Transaction
    suspend fun restoreSession(log: SessionLog) {
        insertSession(Session(id = log.id, exerciseId = log.exerciseId, date = log.date, createdAt = log.createdAt))
        insertSets(log.sets.mapIndexed { i, s -> SetEntry(sessionId = log.id, index = i, weightKg = s.weightKg, reps = s.reps) })
    }

    @Transaction
    suspend fun addExercise(dayId: Long, name: String, target: String): Long =
        insertExercise(Exercise(dayId = dayId, name = name, target = target, position = nextPosition(dayId)))

    /** Replace everything (import). Cascades remove exercises, sessions and sets. */
    @Transaction
    suspend fun replaceAll(backup: Backup) {
        deleteAllDays()
        insertDays(backup.days)
        insertExercises(backup.exercises)
        for (s in backup.sessions) restoreSession(s)
    }
}

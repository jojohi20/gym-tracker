package de.trainingslog.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.domain.WorkSet
import java.time.LocalDate

@Entity(tableName = "days")
data class Day(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
)

@Entity(
    tableName = "exercises",
    foreignKeys = [ForeignKey(entity = Day::class, parentColumns = ["id"], childColumns = ["dayId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("dayId")],
)
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayId: Long,
    val name: String,
    val target: String,
    val position: Int,
    val archived: Boolean = false,
)

@Entity(
    tableName = "sessions",
    foreignKeys = [ForeignKey(entity = Exercise::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("exerciseId")],
)
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: Long,
    val date: LocalDate,
    val createdAt: Long,
)

@Entity(
    tableName = "sets",
    foreignKeys = [ForeignKey(entity = Session::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sessionId")],
)
data class SetEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val index: Int,
    val weightKg: Double,
    val reps: Int,
)

data class SessionWithSets(
    @Embedded val session: Session,
    @Relation(parentColumn = "id", entityColumn = "sessionId") val sets: List<SetEntry>,
) {
    fun toLog() = SessionLog(
        id = session.id,
        exerciseId = session.exerciseId,
        date = session.date,
        createdAt = session.createdAt,
        sets = sets.sortedBy { it.index }.map { WorkSet(it.weightKg, it.reps) },
    )
}

data class TrainingDay(val date: LocalDate, val dayId: Long)

class Converters {
    @TypeConverter fun fromDate(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun toDate(v: Long?): LocalDate? = v?.let(LocalDate::ofEpochDay)
}

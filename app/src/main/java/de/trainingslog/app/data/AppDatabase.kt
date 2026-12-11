package de.trainingslog.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Day::class, Exercise::class, Session::class, SetEntry::class], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): TrainingDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "trainingslog.db")
                .addCallback(SeedCallback)
                .build()
                .also { instance = it }
        }

        /** Tests only: close and forget the instance so the next test starts fresh. */
        internal fun resetForTests() = synchronized(this) {
            instance?.close()
            instance = null
        }
    }
}

/** The fixed two-day plan, inserted when the database is first created. */
object SeedPlan {
    val days: List<Pair<String, List<Pair<String, String>>>> = listOf(
        "Brust/Rücken" to listOf(
            "Klimmzüge breit" to "A+2",
            "KH-Brustdrücken 30°" to "A+3",
            "Enges Rudern" to "A+2",
            "Breites Rudern" to "2",
            "Butterfly" to "2",
            "Reverse Butterfly" to "2",
            "Seitheben" to "2",
        ),
        "Arme" to listOf(
            "KH-Drücken 60–70°" to "A+2",
            "Seitheben" to "A+3",
            "Preacher Curls" to "A+2",
            "Trizeps Pushdown" to "A+2",
            "Hammer Curls am Kabel" to "2",
            "Cross-Body Triceps Pushdown" to "2",
        ),
    )
}

private object SeedCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        SeedPlan.days.forEachIndexed { di, (dayName, exercises) ->
            val dayId = db.insert("days", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                put("name", dayName); put("position", di)
            })
            exercises.forEachIndexed { ei, (name, target) ->
                db.insert("exercises", SQLiteDatabase.CONFLICT_ABORT, ContentValues().apply {
                    put("dayId", dayId); put("name", name); put("target", target)
                    put("position", ei); put("archived", 0)
                })
            }
        }
    }
}

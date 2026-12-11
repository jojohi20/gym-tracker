package de.trainingslog.app.data

import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.domain.WorkSet
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Everything the app stores, as written to and read from the export file. */
data class Backup(
    val days: List<Day>,
    val exercises: List<Exercise>,
    val sessions: List<SessionLog>,
) {
    fun toJson(): String = JSONObject().apply {
        put("app", "Trainingslog")
        put("format", 1)
        put("exportedAt", java.time.OffsetDateTime.now().toString())
        put("days", JSONArray(days.map { JSONObject().put("id", it.id).put("name", it.name).put("position", it.position) }))
        put("exercises", JSONArray(exercises.map {
            JSONObject().put("id", it.id).put("dayId", it.dayId).put("name", it.name).put("target", it.target)
                .put("position", it.position).put("archived", it.archived)
        }))
        put("sessions", JSONArray(sessions.map { s ->
            JSONObject().put("id", s.id).put("exerciseId", s.exerciseId).put("date", s.date.toString())
                .put("createdAt", s.createdAt)
                .put("sets", JSONArray(s.sets.map { JSONObject().put("weightKg", it.weightKg).put("reps", it.reps) }))
        }))
    }.toString(2)

    companion object {
        /** Parses an export file. Throws IllegalArgumentException with a German message if it is not one. */
        fun fromJson(text: String): Backup {
            val o = try { JSONObject(text) } catch (e: Exception) { throw IllegalArgumentException("Die Datei ist kein gültiges JSON.") }
            if (!o.has("days") || !o.has("exercises") || !o.has("sessions")) throw IllegalArgumentException("Die Datei ist kein Trainingslog-Export.")
            try {
                val days = o.getJSONArray("days").objects().map { Day(it.getLong("id"), it.getString("name"), it.optInt("position")) }
                val dayIds = days.map { it.id }.toSet()
                val exercises = o.getJSONArray("exercises").objects().map {
                    Exercise(it.getLong("id"), it.getLong("dayId"), it.getString("name"), it.optString("target", "2"), it.optInt("position"), it.optBoolean("archived"))
                }.filter { it.dayId in dayIds }
                val exIds = exercises.map { it.id }.toSet()
                val sessions = o.getJSONArray("sessions").objects().map { s ->
                    SessionLog(
                        id = s.getLong("id"),
                        exerciseId = s.getLong("exerciseId"),
                        date = LocalDate.parse(s.getString("date")),
                        createdAt = s.optLong("createdAt"),
                        sets = s.getJSONArray("sets").objects().map { WorkSet(it.getDouble("weightKg").coerceAtLeast(0.0), it.getInt("reps")) },
                    )
                }.filter { it.exerciseId in exIds }
                if (days.isEmpty()) throw IllegalArgumentException("Die Datei enthält keine Trainingstage.")
                return Backup(days, exercises, sessions)
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (e: Exception) {
                throw IllegalArgumentException("Die Datei ist beschädigt oder unvollständig.")
            }
        }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    }
}

package de.trainingslog.app

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.trainingslog.app.data.AppDatabase
import de.trainingslog.app.data.Backup
import de.trainingslog.app.data.Day
import de.trainingslog.app.data.Exercise
import de.trainingslog.app.domain.SessionLog
import de.trainingslog.app.domain.StreakInfo
import de.trainingslog.app.domain.Streaks
import de.trainingslog.app.reminders.ReminderSettings
import de.trainingslog.app.reminders.Reminders
import de.trainingslog.app.widget.StreakWidget
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import de.trainingslog.app.domain.WorkSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import de.trainingslog.app.ui.SaveTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class UiState(
    val loaded: Boolean = false,
    val days: List<Day> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    /** Sessions per exercise id, sorted by date, then createdAt. */
    val sessions: Map<Long, List<SessionLog>> = emptyMap(),
) {
    fun exercise(id: Long): Exercise? = exercises.firstOrNull { it.id == id }
    fun activeExercises(dayId: Long): List<Exercise> = exercises.filter { it.dayId == dayId && !it.archived }
    fun logs(exerciseId: Long): List<SessionLog> = sessions[exerciseId].orEmpty()

    /** Weekly streak: every plan day with active exercises trained once between Monday and Sunday. */
    fun streak(today: LocalDate): StreakInfo {
        val dayOf = exercises.associate { it.id to it.dayId }
        val active = exercises.filter { !it.archived }.map { it.dayId }.toSet()
        val trainings = sessions.values.flatten().mapNotNull { l -> dayOf[l.exerciseId]?.let { l.date to it } }
        return Streaks.compute(trainings, days.filter { it.id in active }.map { it.id }, today)
    }
}

@OptIn(FlowPreview::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).dao()
    private val prefs = app.getSharedPreferences("trainingslog", Context.MODE_PRIVATE)

    val state: StateFlow<UiState> = combine(dao.days(), dao.exercises(), dao.sessions()) { d, e, s ->
        UiState(true, d, e, s.map { it.toLog() }.groupBy { it.exerciseId })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private val _reminders = MutableStateFlow(Reminders.load(app))
    val reminders: StateFlow<ReminderSettings> = _reminders.asStateFlow()

    init {
        Reminders.schedule(app)
        // Keep the home-screen widget in step with every change to the data.
        viewModelScope.launch {
            state.filter { it.loaded }.debounce(400).collect {
                withContext(Dispatchers.IO) {
                    try { StreakWidget.updateAll(app) } catch (_: Exception) { /* widget is best effort */ }
                }
            }
        }
    }

    fun setReminders(s: ReminderSettings) {
        _reminders.value = s
        Reminders.save(getApplication(), s)
    }

    /** Posts the reminder right now. Returns false if notifications are blocked. */
    suspend fun testReminder(): Boolean = withContext(Dispatchers.IO) { Reminders.notifyIfNeeded(getApplication(), force = true) }

    private val _dayId = MutableStateFlow(prefs.getLong(KEY_DAY, -1L))
    val selectedDayId: StateFlow<Long> = _dayId.asStateFlow()

    fun selectDay(id: Long) {
        _dayId.value = id
        prefs.edit().putLong(KEY_DAY, id).apply()
    }

    private val saveLock = Mutex()

    /**
     * Writes the form's sets right away (autosave). Saves run one after another, so a quick
     * second change updates the session the first one created instead of making another.
     * Not cancellable: a change made just before leaving the screen still reaches the database.
     * With no sets left, a session this form created is removed again; others are kept.
     */
    fun autosave(target: SaveTarget, exerciseId: Long, date: LocalDate, sets: List<WorkSet>) {
        viewModelScope.launch(NonCancellable) {
            saveLock.withLock {
                val id = target.id
                if (sets.isNotEmpty()) {
                    target.id = dao.saveSession(id, exerciseId, date, sets)
                } else if (id != null && target.removable) {
                    dao.deleteSession(id)
                    target.id = null
                }
            }
        }
    }

    fun deleteSession(log: SessionLog) {
        viewModelScope.launch { dao.deleteSession(log.id) }
    }

    fun restoreSession(log: SessionLog) {
        viewModelScope.launch { dao.restoreSession(log) }
    }

    fun updateExercise(id: Long, name: String, target: String) {
        viewModelScope.launch { dao.updateExercise(id, name, target) }
    }

    fun setArchived(id: Long, archived: Boolean) {
        viewModelScope.launch { dao.setArchived(id, archived) }
    }

    suspend fun addExercise(dayId: Long): Long = dao.addExercise(dayId, "Neue Übung", "2")

    fun renameDay(id: Long, name: String) {
        viewModelScope.launch { dao.renameDay(id, name) }
    }

    /** Writes all data as JSON to [uri]. Returns an error message, or null on success. */
    suspend fun exportTo(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val backup = Backup(dao.allDays(), dao.allExercises(), dao.allSessions().map { it.toLog() })
            val out = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                ?: return@withContext "Datei konnte nicht geöffnet werden."
            out.use { it.write(backup.toJson().toByteArray(Charsets.UTF_8)) }
            null
        } catch (e: Exception) {
            "Export fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    /** Reads and validates an export file. */
    suspend fun readBackup(uri: Uri): Result<Backup> = withContext(Dispatchers.IO) {
        runCatching {
            val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: throw IllegalArgumentException("Datei konnte nicht geöffnet werden.")
            Backup.fromJson(text)
        }
    }

    suspend fun importBackup(backup: Backup) {
        dao.replaceAll(backup)
        selectDay(backup.days.minByOrNull { it.position }?.id ?: -1L)
    }

    private companion object { const val KEY_DAY = "dayId" }
}

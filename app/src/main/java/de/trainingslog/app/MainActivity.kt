package de.trainingslog.app

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.trainingslog.app.ui.ExerciseScreen
import de.trainingslog.app.ui.Notifier
import de.trainingslog.app.ui.OverviewScreen
import de.trainingslog.app.ui.SettingsScreen
import de.trainingslog.app.ui.WorkoutScreen
import de.trainingslog.app.ui.theme.Tl
import de.trainingslog.app.ui.theme.TrainingslogTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The top band is always black, so status bar icons are always light.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent { TrainingslogTheme { App(viewModel()) } }
    }
}

private const val OVERVIEW = -1L
private const val SETTINGS = -2L
private const val WORKOUT = -3L

@Composable
private fun App(vm: MainViewModel) {
    val c = Tl.c
    val state by vm.state.collectAsStateWithLifecycle()
    val storedDay by vm.selectedDayId.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    // OVERVIEW, SETTINGS or an exercise id
    var route by rememberSaveable { mutableStateOf(OVERVIEW) }
    var editNew by remember { mutableStateOf<Long?>(null) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify = remember { Notifier(snack, scope) }
    val dayId = state.days.firstOrNull { it.id == storedDay }?.id ?: state.days.firstOrNull()?.id ?: -1L

    BackHandler(enabled = route != OVERVIEW) { route = OVERVIEW }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        if (state.loaded) when (route) {
            OVERVIEW -> OverviewScreen(
                state = state, dayId = dayId,
                onSelectDay = vm::selectDay,
                onOpen = { editNew = null; route = it },
                onAdd = { scope.launch { val id = vm.addExercise(dayId); editNew = id; route = id } },
                onSettings = { route = SETTINGS },
                remindersOn = reminders.enabled,
                onStartWorkout = { route = WORKOUT },
            )
            WORKOUT -> WorkoutScreen(state, dayId, vm, onClose = { route = OVERVIEW }, notify = notify)
            SETTINGS -> SettingsScreen(state, vm, onBack = { route = OVERVIEW }, notify = notify)
            else -> ExerciseScreen(
                state = state, exerciseId = route, startEditing = editNew == route, vm = vm,
                onBack = { route = OVERVIEW }, notify = notify,
            )
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding()) {
            Snackbar(it, containerColor = c.band, contentColor = Color.White, actionColor = Color(0xFFFF8A80))
        }
    }
}

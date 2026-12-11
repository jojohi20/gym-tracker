package de.trainingslog.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.trainingslog.app.reminders.Reminders
import java.time.DayOfWeek
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.trainingslog.app.MainViewModel
import de.trainingslog.app.UiState
import de.trainingslog.app.data.Backup
import de.trainingslog.app.data.Day
import de.trainingslog.app.ui.theme.Tl
import de.trainingslog.app.ui.theme.condensed
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun SettingsScreen(state: UiState, vm: MainViewModel, onBack: () -> Unit, notify: Notifier) {
    val c = Tl.c
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Backup?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { notify.show(vm.exportTo(uri) ?: "Daten exportiert") }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            vm.readBackup(uri).fold({ pending = it }, { notify.show(it.message ?: "Import fehlgeschlagen") })
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Band {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.padding(end = 4.dp)) { Icon(Icons.Back, "Zurück", tint = Color.White) }
                Text("Einstellungen", style = condensed(30), color = Color.White)
            }
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            RemindersPanel(vm, notify)
            Panel {
                PanelTitle("Trainingstage")
                state.days.forEachIndexed { i, d -> DayNameRow(i, d) { name -> vm.renameDay(d.id, name); notify.show("Tag umbenannt") } }
            }
            Panel {
                PanelTitle("Daten")
                Text(
                    "Sichere alle Tage, Übungen und Einheiten als JSON-Datei, z. B. auf dem Gerät oder in Google Drive. " +
                        "Beim Import werden alle vorhandenen Daten ersetzt.",
                    fontSize = 15.sp, color = c.mute, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Daten exportieren", modifier = Modifier.fillMaxWidth(), onClick = { exporter.launch("trainingslog-${LocalDate.now()}.json") })
                    GhostButton("Daten importieren", modifier = Modifier.fillMaxWidth(), onClick = {
                        importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    })
                }
            }
            val archived = state.exercises.filter { it.archived }
            if (archived.isNotEmpty()) Panel {
                PanelTitle("Entfernte Übungen")
                archived.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(color = c.line)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, fontWeight = FontWeight.SemiBold, color = c.ink)
                            Text(
                                (state.days.firstOrNull { it.id == e.dayId }?.name ?: "") + " · " + state.logs(e.id).size + " Einheiten",
                                fontSize = 14.sp, color = c.mute,
                            )
                        }
                        GhostButton("Wiederherstellen", fontSize = 14.sp, onClick = { vm.setArchived(e.id, false); notify.show("${e.name} wiederhergestellt") })
                    }
                }
            }
            Text(
                "Trainingslog $version · Alle Daten bleiben auf diesem Gerät.",
                fontSize = 13.sp, color = c.mute, modifier = Modifier.padding(start = 4.dp),
            )
            Spacer(Modifier.height(8.dp).navigationBarsPadding())
        }
    }

    pending?.let { b ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Daten importieren?") },
            text = {
                Text(
                    "Alle Daten auf diesem Gerät werden ersetzt durch ${b.days.size} Tage, ${b.exercises.size} Übungen " +
                        "und ${b.sessions.size} Einheiten aus der Datei. Das lässt sich nicht rückgängig machen.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        runCatching { vm.importBackup(b) }
                            .onSuccess { notify.show("Import abgeschlossen") }
                            .onFailure { notify.show("Import fehlgeschlagen: ${it.message}") }
                    }
                }) { Text("Ersetzen", color = c.red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Abbrechen", color = c.ink) } },
        )
    }
}

private val WEEKDAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RemindersPanel(vm: MainViewModel, notify: Notifier) {
    val c = Tl.c
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by vm.reminders.collectAsStateWithLifecycle()
    var timePicker by remember { mutableStateOf(false) }
    val blocked = "Benachrichtigungen sind für Trainingslog ausgeschaltet. Erlaube sie in den Android-Einstellungen."

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && Reminders.canNotify(context)) vm.setReminders(s.copy(enabled = true)) else notify.show(blocked)
    }
    fun enable(on: Boolean) {
        when {
            !on -> vm.setReminders(s.copy(enabled = false))
            Reminders.canNotify(context) -> vm.setReminders(s.copy(enabled = true))
            Build.VERSION.SDK_INT >= 33 -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> notify.show(blocked)
        }
    }

    Panel {
        PanelTitle("Erinnerungen")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).toggleable(value = s.enabled, role = Role.Switch, onValueChange = ::enable)
                .padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Serie-Erinnerungen", fontWeight = FontWeight.SemiBold, color = c.ink)
                Text(
                    "Nur an den gewählten Tagen und nur, wenn diese Woche noch ein Training fehlt.",
                    fontSize = 14.sp, color = c.mute,
                )
            }
            Switch(
                checked = s.enabled, onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = c.red, checkedThumbColor = Color.White, uncheckedTrackColor = c.bg, uncheckedBorderColor = c.line),
            )
        }
        if (s.enabled) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Uhrzeit", fontSize = 15.sp, color = c.mute, modifier = Modifier.weight(1f))
                GhostButton(s.time + " Uhr", onClick = { timePicker = true })
            }
            Text("Tage", fontSize = 15.sp, color = c.mute, modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DayOfWeek.entries.forEachIndexed { i, d ->
                    val on = d in s.days
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(8.dp))
                            .then(if (on) Modifier.background(c.red) else Modifier.border(1.5.dp, c.line, RoundedCornerShape(8.dp)).background(c.bg))
                            .toggleable(value = on, role = Role.Checkbox) { vm.setReminders(s.copy(days = if (it) s.days + d else s.days - d)) },
                        contentAlignment = Alignment.Center,
                    ) { Text(WEEKDAYS[i], fontWeight = FontWeight.SemiBold, color = if (on) Color.White else c.ink) }
                }
            }
            if (s.days.isEmpty()) Text("Wähle mindestens einen Tag.", fontSize = 13.sp, color = c.red, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            GhostButton("Test-Benachrichtigung senden", modifier = Modifier.padding(top = 14.dp).fillMaxWidth(), onClick = {
                scope.launch { if (!vm.testReminder()) notify.show(blocked) }
            })
        }
    }

    if (timePicker) {
        val st = rememberTimePickerState(initialHour = s.hour, initialMinute = s.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { timePicker = false },
            title = { Text("Uhrzeit für Erinnerungen") },
            text = { TimePicker(st) },
            confirmButton = {
                TextButton(onClick = { vm.setReminders(s.copy(hour = st.hour, minute = st.minute)); timePicker = false }) {
                    Text("OK", color = c.red, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { timePicker = false }) { Text("Abbrechen", color = c.ink) } },
        )
    }
}

@Composable
private fun DayNameRow(index: Int, day: Day, onSave: (String) -> Unit) {
    val c = Tl.c
    val focus = LocalFocusManager.current
    var name by remember(day.id, day.name) { mutableStateOf(day.name) }
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            name, { name = it }, label = { Text("Tag ${index + 1}") }, singleLine = true, modifier = Modifier.weight(1f),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.blue, unfocusedBorderColor = c.line, focusedLabelColor = c.blue,
                unfocusedContainerColor = c.bg, focusedContainerColor = c.bg, cursorColor = c.blue,
            ),
        )
        PrimaryButton("Speichern", enabled = name.isNotBlank() && name.trim() != day.name, onClick = { focus.clearFocus(); onSave(name.trim()) })
    }
}

package de.trainingslog.app

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithContentDescription
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import de.trainingslog.app.data.AppDatabase
import de.trainingslog.app.domain.WorkSet
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Renders the main screens on the JVM so layout can be checked without a device.
 * Images go to app/build/screenshots/.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
abstract class ScreenshotBase {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @After fun tearDown() {
        AppDatabase.resetForTests()
        rule.activity.deleteDatabase("trainingslog.db")
        rule.activity.getSharedPreferences("trainingslog", 0).edit().clear().commit()
    }

    protected fun seed() = runBlocking {
        val dao = AppDatabase.get(rule.activity).dao()
        val ex = dao.allExercises()
        val today = LocalDate.now()
        // Klimmzüge: bodyweight; KH-Brustdrücken: progressing weight
        val pull = ex.first { it.name == "Klimmzüge breit" }
        val press = ex.first { it.name == "KH-Brustdrücken 30°" }
        val curls = ex.first { it.name == "Preacher Curls" }
        var w = 22.0; var r = 8
        for (i in 0 until 9) {
            val d = today.minusDays(((8 - i) * 7 + 3).toLong())
            dao.saveSession(null, press.id, d, listOf(WorkSet(w, r), WorkSet(w, r - 1), WorkSet(w, maxOf(5, r - 2))))
            dao.saveSession(null, pull.id, d, listOf(WorkSet(0.0, 6 + i / 2), WorkSet(0.0, 5 + i / 3)))
            // Arme two days later, but not in a week that hasn't reached that day yet
            if (!d.plusDays(2).isAfter(today)) dao.saveSession(null, curls.id, d.plusDays(2), listOf(WorkSet(25.0 + i, 10), WorkSet(25.0 + i, 9)))
            r += 1; if (r > 12) { r = 8; w += 2.0 }
        }
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    protected fun waitFor(text: String, substring: Boolean = false) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    }

    protected fun dao() = AppDatabase.get(rule.activity).dao()
    protected fun sessionCount() = runBlocking { dao().sessions().first().size }
    protected fun todaysSessions() = runBlocking { dao().sessions().first().count { it.session.date == LocalDate.now() } }

    protected fun shoot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onRoot() =
        onNode(androidx.compose.ui.test.isRoot())

    protected fun flow(prefix: String) {
        seed()
        waitFor("24 kg × 11")
        shoot("${prefix}_1_overview")
        rule.onNodeWithText("KH-Brustdrücken 30°").performClick()
        shoot("${prefix}_2_exercise")
        rule.onNodeWithText("Einheit eintragen").performScrollTo()
        shoot("${prefix}_3_form")
        rule.onNodeWithText("Verlauf").performScrollTo()
        shoot("${prefix}_4_history")
        rule.activity.onBackPressedDispatcher.onBackPressed()
        waitFor("Arme")
        // the neighbouring pager page is composed too, so pick the tab itself
        rule.onNode(
            androidx.compose.ui.test.hasText("Arme") and
                androidx.compose.ui.test.SemanticsMatcher.expectValue(
                    androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab,
                ),
        ).performClick()
        shoot("${prefix}_5_arme")
    }
}

// One test per class: each class runs in its own JVM (forkEvery = 1), because
// Room flows stop emitting when several Robolectric tests share one JVM.
class Screenshot360Test : ScreenshotBase() {
    @Test @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun narrow360() = flow("w360")
}

class ScreenshotA54Test : ScreenshotBase() {
    @Test @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun a54() = flow("w411")
}

class ScreenshotDarkTest : ScreenshotBase() {
    @Test @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun a54Dark() {
        seed()
        waitFor("24 kg × 11")
        rule.onNodeWithText("KH-Brustdrücken 30°").performClick()
        shoot("w411_dark_exercise")
    }
}

class ScreenshotTallTest : ScreenshotBase() {
    @Test @Config(qualifiers = "w360dp-h2600dp-xxhdpi")
    fun wholeExerciseScreen() {
        seed()
        waitFor("24 kg × 11")
        rule.onNodeWithText("KH-Brustdrücken 30°").performClick()
        shoot("w360_tall_exercise")
        rule.onNodeWithText("e1RM").performClick()
        rule.onNodeWithText("Übung bearbeiten").performClick()
        rule.onAllNodesWithText("Ändern")[1].performClick()
        shoot("w360_tall_e1rm_editing")
    }
}

class ScreenshotSettingsTest : ScreenshotBase() {
    @Test @Config(qualifiers = "w411dp-h1400dp-xxhdpi")
    fun reminders() {
        org.robolectric.Shadows.shadowOf(rule.activity.application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seed()
        waitFor("Erinnerungen einschalten ›")
        rule.onAllNodesWithText("Erinnerungen einschalten ›")[0].performClick()
        rule.onNodeWithText("Serie-Erinnerungen").performClick()
        waitFor("Test-Benachrichtigung senden")
        shoot("w411_settings_reminders")
    }
}

/** The home-screen widget in its three states. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetScreenshotTest {
    private val names = mapOf(1L to "Brust/Rücken", 2L to "Arme")
    private val today = LocalDate.of(2026, 12, 10)
    private fun d(s: String) = LocalDate.parse(s)

    private fun shot(name: String, trainings: List<Pair<LocalDate, Long>>) {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = de.trainingslog.app.domain.Streaks.compute(trainings, listOf(1L, 2L), today)
        val parent = android.widget.FrameLayout(ctx)
        val v = de.trainingslog.app.widget.StreakWidget.views(ctx, info, names).apply(ctx, parent)
        val px = (170 * ctx.resources.displayMetrics.density).toInt()
        val spec = android.view.View.MeasureSpec.makeMeasureSpec(px, android.view.View.MeasureSpec.EXACTLY)
        v.measure(spec, spec); v.layout(0, 0, px, px)
        val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF6B8CAE.toInt()) // wallpaper-ish backdrop
        v.draw(android.graphics.Canvas(bmp))
        java.io.File("build/screenshots").mkdirs()
        java.io.FileOutputStream("build/screenshots/widget_$name.png").use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun active() = shot("active", listOf(
        d("2026-11-16") to 1L, d("2026-11-18") to 2L, d("2026-11-23") to 1L, d("2026-11-25") to 2L,
        d("2026-11-30") to 2L, d("2026-12-03") to 1L, d("2026-12-08") to 1L,
    ))

    @Test fun lost() = shot("lost", listOf(d("2026-11-09") to 1L, d("2026-11-11") to 2L, d("2026-11-16") to 1L, d("2026-11-17") to 2L))

    @Test fun none() = shot("none", emptyList())
}

class ScreenshotWorkoutTest : ScreenshotBase() {
    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    fun workout() {
        seed()
        waitFor("24 kg × 11")
        shoot("w411_workout_0_overview")
        rule.onNodeWithText("▶ Training starten · Brust/Rücken").performClick()
        waitFor("Überspringen ›")
        shoot("w411_workout_1_start")
        // Suggestions from last time are not saved by themselves.
        rule.waitForIdle()
        assertEquals(0, todaysSessions())
        // Raising the reps of set 1 makes it count: saved without any button.
        rule.onAllNodesWithContentDescription("Wiederholungen erhöhen")[0].performClick()
        waitFor("Heute: KG × 11")
        waitFor("✓ Automatisch gespeichert")
        // Ticking set 2 adds it to the same session.
        rule.onNodeWithContentDescription("Satz 2").performClick()
        waitFor("Heute: KG × 11 · KG × 7")
        shoot("w411_workout_2_autosaved")
        assertEquals(1, todaysSessions())
        rule.onNodeWithText("Nächste Übung ›").performClick()
        waitFor("1 von ", substring = true)
        shoot("w411_workout_3_next")
    }
}

/** Typing reps on the exercise screen saves at once, even when leaving right away. */
class AutosaveExerciseTest : ScreenshotBase() {
    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    fun typedRepsAreSavedWhenLeavingImmediately() {
        seed()
        waitFor("24 kg × 11")
        rule.onNodeWithText("KH-Brustdrücken 30°").performClick()
        rule.onNodeWithText("Einheit eintragen").performScrollTo()
        rule.waitForIdle()
        assertEquals(0, todaysSessions())
        rule.onNodeWithContentDescription("Wiederholungen Satz 1").performTextReplacement("12")
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.waitUntil(5_000) { todaysSessions() == 1 }
        val sets = runBlocking { dao().sessions().first().first { it.session.date == LocalDate.now() }.sets }
        assertEquals(listOf(12), sets.map { it.reps })
    }
}

/** Editing a history session updates it in place instead of adding a new one. */
class AutosaveHistoryTest : ScreenshotBase() {
    @Test @Config(qualifiers = "w411dp-h1700dp-xxhdpi")
    fun historyEditUpdatesSession() {
        seed()
        waitFor("24 kg × 11")
        rule.onNodeWithText("KH-Brustdrücken 30°").performClick()
        rule.onNodeWithText("Verlauf").performScrollTo()
        val before = sessionCount()
        rule.onAllNodesWithText("Ändern")[0].performScrollTo().performClick()
        waitFor("ändern", substring = true)
        rule.onNodeWithContentDescription("Wiederholungen Satz 1").performTextReplacement("15")
        rule.waitUntil(5_000) { rule.onAllNodesWithText("24 kg × 15", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(before, sessionCount())
        rule.onNodeWithText("Fertig").performClick()
        waitFor("Einheit eintragen")
    }
}

class SwipeDaysTest : ScreenshotBase() {
    @Test @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun swipeSwitchesDays() {
        seed()
        waitFor("24 kg × 11")
        rule.onNodeWithText("Klimmzüge breit").performTouchInput { swipeLeft() }
        waitFor("▶ Training starten · Arme")
        waitFor("Preacher Curls")
        shoot("w411_swipe_arme")
        rule.onNodeWithText("Preacher Curls").performTouchInput { swipeRight() }
        waitFor("▶ Training starten · Brust/Rücken")
        // the choice is remembered like a tab tap
        val stored = rule.activity.getSharedPreferences("trainingslog", 0).getLong("dayId", -1)
        org.junit.Assert.assertEquals(
            AppDatabase.get(rule.activity).dao().let { runBlocking { it.allDays() } }.first { it.name == "Brust/Rücken" }.id,
            stored,
        )
    }
}

class SwipeMetricsTest : ScreenshotBase() {
    @Test @Config(qualifiers = "w411dp-h1400dp-xxhdpi")
    fun swipeSwitchesMetric() {
        seed()
        waitFor("24 kg × 11")
        rule.onNodeWithText("KH-Brustdrücken 30°").performClick()
        rule.onNodeWithText("Top-Satz").assertIsSelected()
        // swipe on the chart → e1RM
        rule.onNodeWithContentDescription("Fortschritt Top-Satz", substring = true).performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("e1RM").assertIsSelected()
        // swipe on the stats boxes → Volumen
        rule.onNodeWithText("Letzter Top-Satz").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("Volumen").assertIsSelected()
        shoot("w411_swipe_volumen")
        // and back
        rule.onNodeWithText("Bester Satz").performTouchInput { swipeRight() }
        rule.waitForIdle()
        rule.onNodeWithText("e1RM").assertIsSelected()
        // tapping the chart still shows the tooltip
        rule.onNodeWithContentDescription("Fortschritt e1RM", substring = true).performTouchInput { click(center) }
        shoot("w411_swipe_tooltip")
    }
}

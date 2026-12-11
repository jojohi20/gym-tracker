package de.trainingslog.app

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        var w = 22.0; var r = 8
        for (i in 0 until 9) {
            val d = today.minusDays(((8 - i) * 7 + 3).toLong())
            dao.saveSession(null, press.id, d, listOf(WorkSet(w, r), WorkSet(w, r - 1), WorkSet(w, maxOf(5, r - 2))))
            dao.saveSession(null, pull.id, d, listOf(WorkSet(0.0, 6 + i / 2), WorkSet(0.0, 5 + i / 3)))
            r += 1; if (r > 12) { r = 8; w += 2.0 }
        }
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    protected fun waitFor(text: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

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
        rule.onNodeWithText("Arme").performClick()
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

package com.posturecoach

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.posturecoach.core.*
import org.junit.Assert.assertEquals
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.PI
import kotlin.math.cos

/** Opens the real screens and walks through one set with simulated movement. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ScreensTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun tick(ms: Long = 200) { ui.mainClock.advanceTimeBy(ms) }
    private fun shot(name: String) {
        val view = ui.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        ui.runOnUiThread { view.draw(Canvas(bitmap)) }
        File("build/screens").apply { mkdirs() }.let { d -> File(d, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    private fun body(p: Pose): Body {
        val pts = MutableList(33) { p.head }
        listOf(p.shoulder, p.elbow, p.hand, p.hip, p.knee, p.foot).zip(listOf(11, 13, 15, 23, 25, 27))
            .forEach { (pair, i) -> pts[i] = pair[1]; pts[i + 1] = pair[0] }
        return Body(pts.map { V(it.z, -it.y, 0.0) }, pts.map { V(it.x, -it.y, -it.z) }, List(33) { 1.0 })
    }

    @Test fun oneSetFromStartToRest() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.CAMERA)
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        // Two earlier sessions: only the latest one counts as last time.
        ui.runOnUiThread {
            fun past(days: Long, set: Int, reps: Int) = SavedSet(LocalDateTime.now().minusDays(days), "Dumbbell Bicep Curl", set, reps, reps, "")
            model.saved.addAll(listOf(past(14, 1, 7), past(7, 1, 11), past(7, 2, 9)))
        }
        shot("1-plan")
        ui.onNodeWithText("Dumbbell Bicep Curl").performClick(); tick(1500)
        ui.onNodeWithText("Last time: 11, 9 reps").assertIsDisplayed()
        ui.onNodeWithText("Start set").assertIsDisplayed(); shot("2-ready")
        ui.onNodeWithText("Start set").performClick(); tick()
        assertEquals(Screen.WORKING, model.screen)

        val motion = Motion.of("curl"); var t = 1000L
        fun feed(p: Double, lean: Double = 0.0) = ui.runOnUiThread { model.error = null; model.onBody(t, body(motion.pose(p, lean))); t += 90 }
        repeat(10) { feed(0.0) }
        for (i in 0..33) feed((1 - cos(2 * PI * i / 33)) / 2)
        for (i in 0..18) { val w = (1 - cos(2 * PI * i / 33)) / 2; feed(w, -40 * w) }
        tick(1400); ui.onNodeWithText("Don't swing your body").assertIsDisplayed(); shot("3-wrong")
        for (i in 19..33) { val w = (1 - cos(2 * PI * i / 33)) / 2; feed(w, -40 * w) }
        repeat(30) { feed(0.0) }
        assertEquals(11, model.lastReps)
        ui.onNodeWithText("Last time").assertIsDisplayed(); ui.onNodeWithText("11").assertIsDisplayed()
        val picture = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF4060A0.toInt()) }
        ui.runOnUiThread { model.onPicture(picture) }
        assertEquals("hidden unless asked for", null, model.picture)
        ui.onNodeWithText("Show camera").performClick(); ui.runOnUiThread { model.onPicture(picture) }; tick(); shot("3b-camera")
        ui.onNodeWithText("Hide camera").performClick(); tick(); assertEquals(null, model.picture)
        ui.onNodeWithText("Set details").performClick(); tick()
        ui.onNodeWithText("2 reps, 1 good").assertIsDisplayed(); shot("4-good")
        repeat(100) { feed(0.0) }
        tick(); assertEquals(Screen.REST, model.screen); assertEquals("next set", 9, model.lastReps)
        ui.onNodeWithText("Dumbbell Bicep Curl: 1 of 2 good").assertIsDisplayed(); shot("5-rest")

        ui.onNodeWithText("End workout").performClick(); tick()
        ui.onNodeWithText("History").performClick(); tick()
        ui.onNodeWithText("Set 1: 2 reps, 1 good").assertExists(); shot("6-history")
        assertEquals("kept after a restart", 2, CoachModel(RuntimeEnvironment.getApplication()).saved.single().reps)

        // Leaving in the middle of a set keeps the reps done so far.
        ui.runOnUiThread { model.open(3); model.startSet() }
        t += 5000
        repeat(10) { feed(0.0) }
        for (i in 0..33) feed((1 - cos(2 * PI * i / 33)) / 2)
        ui.runOnUiThread { model.home() }
        assertEquals(listOf(2, 1), CoachModel(RuntimeEnvironment.getApplication()).saved.map { it.reps })
        ui.runOnUiThread { model.clearHistory() }
        assertEquals(0, CoachModel(RuntimeEnvironment.getApplication()).saved.size)
    }
}

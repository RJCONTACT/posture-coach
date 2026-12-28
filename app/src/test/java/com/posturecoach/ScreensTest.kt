package com.posturecoach

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    private fun tick(ms: Long = 200) { ui.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle(); ui.mainClock.advanceTimeByFrame() }
    /** There is no camera here, so the app reports that once. Wait for it, then carry on with simulated movement. */
    private fun skipCamera(model: CoachModel) {
        for (i in 0..100) { tick(20); if (model.error != null) break; Thread.sleep(50) }
        ui.runOnUiThread { model.error = null }
    }
    private fun shot(name: String) {
        val view = ui.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        ui.runOnUiThread { view.draw(Canvas(bitmap)) }
        File("build/screens").apply { mkdirs() }.let { d -> File(d, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    private fun body(p: Pose, flip: Boolean = false): Body {
        val pts = MutableList(33) { p.head }
        listOf(p.shoulder, p.elbow, p.hand, p.hip, p.knee, p.foot).zip(listOf(11, 13, 15, 23, 25, 27))
            .forEach { (pair, i) -> pts[i] = pair[if (flip) 0 else 1]; pts[i + 1] = pair[if (flip) 1 else 0] }
        for (i in listOf(17, 19)) { pts[i] = pts[15]; pts[i + 1] = pts[16] }
        return Body(pts.map { V(it.z, -it.y, 0.0) }, pts.map { V(it.x, -it.y, -it.z) }, List(33) { 1.0 })
    }

    /** Holds a hand sign for 1.7 seconds. */
    private fun sign(model: CoachModel, from: Long, sign: Sign, b: Body): Long { for (i in 0..19) model.onBody(from + i * 90, b, sign); return from + 1800 }
    /** Thumbs up, then the three seconds to get ready. */
    private fun thumbsUp(model: CoachModel, from: Long, b: Body): Long {
        val t = sign(model, from, Sign.THUMB_UP, b)
        assertEquals(Phase.GET_READY, model.phase)
        for (i in 0..34) model.onBody(t + i * 90, b)
        assertEquals(Phase.COUNTING, model.phase); assertEquals(0, model.live.reps.size)
        return t + 3150
    }

    @Test fun iconDraws() {
        val icon = ui.activity.getDrawable(R.mipmap.ic_launcher)!!
        assertEquals("fills the launcher's own shape", true, icon is android.graphics.drawable.AdaptiveIconDrawable)
        val bitmap = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 432, 432)
        Canvas(bitmap).apply { clipPath(android.graphics.Path().apply { addCircle(216f, 216f, 216f, android.graphics.Path.Direction.CW) }) }.let { icon.draw(it) }
        File("build/screens").apply { mkdirs() }.let { d -> File(d, "0-icon.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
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
        tick(100); ui.onNodeWithText("OneMore").assertIsDisplayed(); shot("0-splash")
        tick(1500); ui.onNodeWithText("This is a trial version").assertIsDisplayed(); shot("0-welcome")
        ui.onNodeWithText("Get started").performClick(); tick()
        assertEquals("shown only once", Screen.HOME, CoachModel(model.getApplication()).screen)
        ui.onNodeWithText("Upper Body Pull").assertIsDisplayed(); shot("1-plan")
        ui.onNodeWithText("Dumbbell Bicep Curl").performClick(); tick(1500)
        ui.onNodeWithText("Last time: 11, 9 reps").assertIsDisplayed()
        ui.onNodeWithText("Start set").assertIsDisplayed(); shot("2-ready")
        ui.onNodeWithText("1:15").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("+15").performScrollTo().performClick(); tick(); ui.onNodeWithText("1:30").assertIsDisplayed(); shot("2a-rest-length")
        assertEquals("kept after a restart", 90, CoachModel(model.getApplication()).restSeconds)
        ui.onNodeWithText("Start set").performClick(); tick()
        assertEquals(Screen.WORKING, model.screen); skipCamera(model)

        val motion = Motion.of("curl"); var t = 1000L
        fun feed(p: Double, lean: Double = 0.0) = ui.runOnUiThread { model.error = null; model.onBody(t, body(motion.pose(p, lean))); t += 90 }
        // Nothing counts before the thumbs up, and a quick flash of it is not enough.
        for (i in 0..33) feed((1 - cos(2 * PI * i / 33)) / 2)
        ui.runOnUiThread { model.onBody(t, body(motion.pose(0.0)), Sign.THUMB_UP); t += 1000; model.onBody(t, body(motion.pose(0.0))) }
        assertEquals(Phase.WAITING, model.phase); assertEquals(0, model.live.reps.size)
        tick(); ui.onNodeWithText("Thumbs up to start").assertIsDisplayed(); ui.onNodeWithText("Start now").assertIsDisplayed(); shot("2b-waiting")
        ui.runOnUiThread { val b = body(motion.pose(0.0)); for (i in 0..4) { model.onBody(t, b, Sign.THUMB_UP); t += 90 } }
        tick(); ui.onNodeWithText("Keep holding").assertIsDisplayed()
        ui.runOnUiThread { t = sign(model, t, Sign.THUMB_UP, body(motion.pose(0.0))) }
        tick(); ui.onNodeWithText("Get ready: 3").assertIsDisplayed(); ui.onNodeWithText("Get into position").assertIsDisplayed(); shot("2c-get-ready")
        repeat(40) { feed(0.0) }
        assertEquals(Phase.COUNTING, model.phase)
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
        assertEquals(false, ui.activity.camera.showPicture)
        ui.onNodeWithText("Show camera").performClick(); tick(); assertEquals("the camera is told to show its picture", true, ui.activity.camera.showPicture)
        ui.runOnUiThread { model.onPicture(picture) }; tick(); shot("3b-camera")
        ui.onNodeWithText("Hide camera").performClick(); tick(); assertEquals(null, model.picture); assertEquals("and to stop", false, ui.activity.camera.showPicture)
        ui.onNodeWithText("Set details").performClick(); tick()
        ui.onNodeWithText("2 reps, 1 good").assertIsDisplayed(); shot("4-good")
        repeat(100) { feed(0.0) }
        tick(); assertEquals(Screen.REST, model.screen); assertEquals("next set", 9, model.lastReps)
        ui.onNodeWithText("Dumbbell Bicep Curl: 1 of 2 good").assertIsDisplayed(); shot("5-rest")
        assertEquals("rests for the chosen time", 90, model.restTotal)
        val left = model.restLeft
        model.addRest(15); assertEquals(left + 15, model.restLeft); model.addRest(-15); assertEquals(left, model.restLeft)
        ui.onNodeWithText("+15 s").assertIsDisplayed()

        ui.onNodeWithText("End workout").performClick(); tick()
        ui.onNodeWithText("History").performClick(); tick()
        ui.onNodeWithText("Saved only on this phone").assertDoesNotExist(); shot("6a-history-closed")
        ui.onNodeWithText("About your data and this trial").performClick(); tick(); ui.onNodeWithText("Saved only on this phone").assertIsDisplayed()
        ui.onNodeWithText("Set 1: 2 reps, 1 good").assertExists(); shot("6-history")
        assertEquals("kept after a restart", 2, CoachModel(model.getApplication()).saved.single().reps)

        // Leaving in the middle of a set keeps the reps done so far.
        ui.runOnUiThread { model.open(3); model.startSet(); t = thumbsUp(model, t + 5000, body(motion.pose(0.0))) }
        repeat(10) { feed(0.0) }
        for (i in 0..33) feed((1 - cos(2 * PI * i / 33)) / 2)
        ui.runOnUiThread { model.home() }
        assertEquals(listOf(2, 1), CoachModel(model.getApplication()).saved.map { it.reps })
        ui.runOnUiThread { model.clearHistory() }
        assertEquals(0, CoachModel(model.getApplication()).saved.size)
    }

    @Test fun oneSidedExerciseDoesLeftThenRight() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        val row = model.plan.items.indexOfFirst { "one-arm-dumbbell-row" in it.options }
        ui.runOnUiThread {
            while (model.chosen[row] != "one-arm-dumbbell-row") model.swap(row)
            model.saved.add(SavedSet(LocalDateTime.now().minusDays(7), "One-Arm Dumbbell Row", 1, 10, 9, "", "left"))
            model.saved.add(SavedSet(LocalDateTime.now().minusDays(7), "One-Arm Dumbbell Row", 1, 8, 8, "", "right"))
            model.open(row)
        }
        tick(1500); shot("7a-ready"); ui.onNodeWithText("Left side first").assertIsDisplayed(); ui.onNodeWithText("Last time: left 10; right 8 reps").assertIsDisplayed()
        val motion = Motion.of("one-arm row"); var t = 1000L
        fun oneSide(reps: Int, flip: Boolean) = ui.runOnUiThread {
            model.startSet(); model.error = null; t = thumbsUp(model, t, body(motion.pose(0.0), flip))
            for (i in 0..(10 + 33 * reps)) { model.onBody(t, body(motion.pose(if (i < 10) 0.0 else (1 - cos(2 * PI * (i - 10) / 33)) / 2), flip)); t += 90 }
        }
        oneSide(2, flip = true)
        ui.runOnUiThread { model.error = null }; tick(); assertEquals(10, model.lastReps); assertEquals(2, model.live.reps.size); shot("7-left")
        ui.runOnUiThread {
            // Letting go looks like a quick extra rep, then the palm goes up. Only the two real reps are kept.
            for (i in 0..11) { model.onBody(t, body(motion.pose((1 - cos(2 * PI * i / 11)) / 2), true)); t += 90 }
            assertEquals(3, model.live.reps.size)
            sign(model, t, Sign.OPEN_PALM, body(motion.pose(0.0), true)); t += 1800
        }
        tick()
        ui.onNodeWithText("Switch to your right side").assertIsDisplayed(); assertEquals(1, model.set); assertEquals(8, model.lastReps); shot("8-switch")
        oneSide(3, flip = false)
        ui.runOnUiThread { model.finishSet() }
        assertEquals(2, model.set); assertEquals(Side.LEFT, model.side)
        val kept = CoachModel(model.getApplication()).saved
        assertEquals(listOf("left" to 2, "right" to 3), kept.map { it.side to it.reps })
        ui.runOnUiThread { model.home() }
    }
}

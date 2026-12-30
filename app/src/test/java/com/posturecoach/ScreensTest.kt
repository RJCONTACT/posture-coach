package com.posturecoach

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.WindowManager
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.posturecoach.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import java.time.LocalDateTime
import org.junit.Before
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

    /** The camera was chosen long ago, except in [asksWhichCamera]. */
    @Before fun chosenBefore() = ui.runOnUiThread { ViewModelProvider(ui.activity)[CoachModel::class.java].useLens(Lens.FRONT) }

    private fun tick(ms: Long = 200) { ui.mainClock.advanceTimeBy(ms); shadowOf(Looper.getMainLooper()).idle(); ui.mainClock.advanceTimeByFrame() }
    /** There is no camera here, so the app reports that once. Wait for it, then carry on with simulated movement. */
    private fun skipCamera(model: CoachModel) {
        for (i in 0..100) { tick(20); if (model.error != null) break; Thread.sleep(50) }
        ui.runOnUiThread { model.error = null }
    }
    private fun shot(name: String, view: android.view.View = ui.activity.window.decorView) {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        ui.runOnUiThread { view.draw(Canvas(bitmap)) }
        File("build/screens").apply { mkdirs() }.let { d -> File(d, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    /** The same, drawn as on a phone, which is the only way to see the blur behind the floating bar. */
    private fun glass(name: String) {
        System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
        val w = ui.activity.window; val bitmap = Bitmap.createBitmap(w.decorView.width, w.decorView.height, Bitmap.Config.ARGB_8888); var done = -1
        android.view.PixelCopy.request(w, bitmap, { done = it }, android.os.Handler(Looper.getMainLooper())); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("a picture was taken", android.view.PixelCopy.SUCCESS, done)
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
        model.changeReady(3 - model.readySeconds)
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
        tick(1500); ui.onNodeWithText("Your routines").assertIsDisplayed(); shot("1-home")
        ui.onNodeWithText("Upper Body Pull").performClick(); tick()
        ui.onNodeWithText("5 exercises").assertIsDisplayed(); ui.onNodeWithText("Arms and back").assertIsDisplayed(); shot("1-plan")
        ui.onNodeWithText("Dumbbell Bicep Curl").performClick(); tick(1500)
        ui.onNodeWithText("Last time: 11, 9 reps").assertIsDisplayed()
        ui.onNodeWithText("Start set").assertIsDisplayed(); shot("2-ready")
        ui.onNodeWithText("Planned: 10-12 kg each hand").assertIsDisplayed(); ui.onNodeWithText("In each hand, not both together").assertIsDisplayed()
        val weight = ui.onNodeWithContentDescription("Weight in kilograms")
        weight.performTextInput("1"); tick(); weight.performTextReplacement("10"); tick(); weight.performTextReplacement("10kg"); tick(); assertEquals("only numbers", 10.0, model.weight!!, 0.0)
        press("1 kg more"); assertEquals(11.0, model.weight!!, 0.0); assertEquals("kept after a restart", 11.0, CoachModel(model.getApplication()).weightOf(model.exercise)!!, 0.0); shot("2-ready-weight")
        ui.onRoot().performTouchInput { swipeUp(centerY, centerY - 500f) }; tick(1500)
        ui.onNodeWithText("8 seconds to pick up your weight").assertIsDisplayed(); ui.onNodeWithText("1:15").assertIsDisplayed()
        ui.onNodeWithText("+15").performClick(); tick(); ui.onNodeWithText("1:30").assertIsDisplayed(); shot("2a-rest-length")
        assertEquals("kept after a restart", 90, CoachModel(model.getApplication()).restSeconds)
        ui.onNodeWithText("Start set").performClick(); tick()
        assertEquals(Screen.WORKING, model.screen); skipCamera(model)

        val motion = Motion.of("curl"); var t = 1000L
        fun feed(p: Double, lean: Double = 0.0) = ui.runOnUiThread { model.error = null; model.onBody(t, body(motion.pose(p, lean))); t += 90 }
        // Nothing counts before the thumbs up, and a quick flash of it is not enough.
        for (i in 0..33) feed((1 - cos(2 * PI * i / 33)) / 2)
        ui.runOnUiThread { model.onBody(t, body(motion.pose(0.0)), Sign.THUMB_UP); t += 1000; model.onBody(t, body(motion.pose(0.0))) }
        assertEquals(Phase.WAITING, model.phase); assertEquals(0, model.live.reps.size)
        tick(); ui.onNodeWithText("Thumbs up to start").assertIsDisplayed(); ui.onNodeWithText("Start countdown").assertIsDisplayed(); shot("2b-waiting")
        ui.runOnUiThread { val b = body(motion.pose(0.0)); for (i in 0..4) { model.onBody(t, b, Sign.THUMB_UP); t += 90 } }
        tick(); ui.onNodeWithText("Thumbs up seen").assertIsDisplayed()
        ui.runOnUiThread { t = sign(model, t, Sign.THUMB_UP, body(motion.pose(0.0))) }
        tick(); ui.onNodeWithText("Get ready: 8").assertIsDisplayed(); ui.onNodeWithText("Get into position").assertIsDisplayed(); shot("2c-get-ready")
        repeat(40) { feed(0.0) }; assertEquals("time to pick up a weight", Phase.GET_READY, model.phase); repeat(52) { feed(0.0) }
        ui.runOnUiThread { model.changeReady(-5) }; assertEquals("kept after a restart", 3, CoachModel(model.getApplication()).readySeconds)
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
        ui.onNodeWithText("2 reps, 1 with good form").assertIsDisplayed(); shot("4-good")
        repeat(100) { feed(0.0) }; assertEquals("still catching their breath", Screen.WORKING, model.screen); repeat(110) { feed(0.0) }
        tick(); assertEquals(Screen.REST, model.screen); assertEquals("next set", 9, model.lastReps)
        shot("5-rest"); ui.onNodeWithText("Not finished? Continue that set").assertIsDisplayed(); ui.onRoot().performTouchInput { swipeUp(centerY, centerY - 700f) }; tick(1500)
        ui.onNodeWithText("Dumbbell Bicep Curl: 2 reps at 11 kg").assertIsDisplayed(); shot("5a-rest-result")
        assertEquals("ended by itself", End.IDLE to BuildConfig.VERSION_NAME, model.saved.last().let { it.end to it.version })
        // A heavier next set leaves the one just done as it was.
        ui.onNodeWithText("Weight for the next set").assertIsDisplayed(); press("1 kg more"); assertEquals(12.0, model.weight!!, 0.0); assertEquals(11.0, model.saved.last().weight!!, 0.0)
        assertEquals("rests for the chosen time", 90, model.restTotal)
        val left = model.restLeft
        model.addRest(15); assertEquals(left + 15, model.restLeft); model.addRest(-15); assertEquals(left, model.restLeft)
        ui.onNodeWithText("+15 s").assertIsDisplayed()
        // Android holds the app still while another one is open. The rest goes on by the clock all the same.
        val away = model.restLeft; ShadowSystemClock.advanceBy(Duration.ofSeconds(40)); tick(); assertEquals("time away counts", away - 40.0, model.restLeft.toDouble(), 1.0)
        // A held rest stays where it is, also while away, and time can still be added to it.
        ui.runOnUiThread { model.toggleRest() }; val still = model.restLeft; ShadowSystemClock.advanceBy(Duration.ofSeconds(60)); tick(); assertEquals(still, model.restLeft)
        ui.runOnUiThread { model.addRest(15) }; assertEquals(still + 15, model.restLeft); ui.runOnUiThread { model.toggleRest() }; tick(); assertEquals(still + 15.0, model.restLeft.toDouble(), 1.0)
        assertTrue("on while resting", staysOn())

        // A set that ended by mistake goes on with its reps, and is saved once.
        ui.onNodeWithText("Not finished? Continue that set").performClick(); tick(); skipCamera(model)
        assertEquals(Screen.WORKING, model.screen); assertEquals(1, model.set); assertEquals(2, model.live.reps.size); assertEquals("its own weight", 11.0, model.weight!!, 0.0); assertEquals(0, CoachModel(model.getApplication()).saved.size)
        ui.runOnUiThread { model.finishSet() }; tick(); assertEquals(Screen.REST, model.screen); assertEquals(1, CoachModel(model.getApplication()).saved.size)
        // The rest can be held, and leaving it keeps the place.
        ui.onNodeWithText("Pause").performClick(); val held = model.restLeft; tick(5000); assertEquals(held, model.restLeft); shot("5b-rest-paused"); ui.onNodeWithText("Continue").performClick(); tick()
        ui.onNodeWithText("Back to routine").performClick(); tick(); ui.onNodeWithText("Up next · 1 of 3 sets done").assertIsDisplayed(); ui.onNodeWithText("Continue workout").assertIsDisplayed(); shot("5c-plan")
        ui.onNodeWithText("All routines").performClick(); tick(); ui.onNodeWithText("Workout in progress").assertIsDisplayed(); shot("5d-home")
        assertEquals("kept after a restart", 2, CoachModel(model.getApplication()).set)
        ui.onAllNodesWithText("Continue")[0].performClick(); tick(); assertEquals(Screen.READY, model.screen); ui.onNodeWithText("Set 2 of 3", substring = true).assertIsDisplayed()
        ui.runOnUiThread { model.end() }; tick(); ui.onNodeWithText("Workout ended").assertIsDisplayed(); shot("5e-ended")
        ui.onNodeWithText("Keep going").performClick(); tick(); assertEquals(Screen.READY, model.screen)
        // A skipped exercise is left out of today, and the summary lists it.
        ui.onNodeWithText("Skip exercise").performClick(); tick(); assertEquals("Hammer Curl", model.exercise.name); ui.onNodeWithText("Back to routine").performClick(); tick(500); shot("5f-skipped-plan"); ui.onNodeWithText("Skipped · 1 of 3 sets done").assertIsDisplayed()
        ui.onNodeWithText("Continue workout").performClick(); tick(); repeat(4) { ui.onNodeWithText("Skip exercise").performClick(); tick() }
        assertEquals("nothing comes back by itself", Screen.DONE, model.screen); ui.onNodeWithText("Still to do").assertIsDisplayed(); shot("5g-ended-skipped")
        scroll(ui.onNodeWithText("Skipped · 1 of 3 sets done")).performClick(); tick(); assertEquals(Screen.READY, model.screen); assertEquals("Dumbbell Bicep Curl" to 2, model.exercise.name to model.set)
        ui.runOnUiThread { model.end() }; tick()
        ui.onNodeWithText("Back to home").performClick(); tick(); ui.onNodeWithText("Workout in progress").assertDoesNotExist()
        ui.onNodeWithText("History").performClick(); tick()
        ui.onNodeWithText("Saved only on this phone").assertDoesNotExist(); shot("6a-history-closed")
        ui.onNodeWithText("About your data and this trial").performClick(); tick(); ui.onNodeWithText("Saved only on this phone").assertIsDisplayed()
        ui.onNodeWithText("Set 1: 2 reps at 11 kg, 1 good").assertExists(); shot("6-history")
        // The whole day can be copied as text.
        scroll(ui.onAllNodesWithContentDescription("Copy ", substring = true)[0]).performClick(); tick(); ui.onNodeWithText("Copied. You can paste it anywhere.").assertExists(); shot("6e-history-copied")
        val copied = (ui.activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip!!.getItemAt(0).text.toString()
        assertTrue(copied, copied.startsWith("OneMore workout, ") && copied.contains("\n\nDumbbell Bicep Curl\nSet 1: 2 reps at 11 kg, 1 with good form"))
        // A leg day is one card, with each exercise inside it.
        ui.runOnUiThread { fun leg(name: String, set: Int, kg: Double?, fix: String = "", side: String = "") = SavedSet(LocalDateTime.now().minusDays(2), name, set, 10, 8, fix, side, kg)
            model.saved.addAll(listOf(leg("Front Squat", 1, 40.0), leg("Front Squat", 2, 42.5, "Go a little deeper"), leg("Dumbbell Bulgarian Split Squat", 1, 12.0, side = "left"), leg("Dumbbell Bulgarian Split Squat", 1, 12.0, side = "right"), leg("Seated Calf Raise", 1, null))) }
        tick(500); ui.onAllNodesWithContentDescription("Copy ", substring = true).assertCountEquals(4); ui.onRoot().performTouchInput { swipeUp(centerY, centerY - 700f) }; tick(1500); shot("6f-leg-day")
        ui.runOnUiThread { model.saved.removeAll { it.time.toLocalDate() == java.time.LocalDate.now().minusDays(2) } }; tick(500); ui.onRoot().performTouchInput { swipeDown(centerY, centerY + 700f) }; tick(1500)
        // A wrong weight can be put right, and older sets can get one.
        ui.onNodeWithText("Change weight").performClick(); tick(500); ui.onNodeWithContentDescription("Set 1, weight in kilograms").performTextReplacement("9,5"); tick(); shot("6d-change-weight", org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView)
        tap("Save"); tick(500); ui.onNodeWithText("Set 1: 2 reps at 9.5 kg, 1 good").assertExists(); assertEquals(9.5, CoachModel(model.getApplication()).saved.single().weight!!, 0.0); assertEquals(9.5, model.weightOf(model.exercises.getValue("dumbbell-bicep-curl"))!!, 0.0)
        assertEquals("kept after a restart", 2, CoachModel(model.getApplication()).saved.single().reps)

        // Going back in the middle of a set pauses it. The reps wait, and go on after another thumbs up.
        ui.runOnUiThread { model.open(3); model.startSet(); t = thumbsUp(model, t + 5000, body(motion.pose(0.0))) }
        repeat(10) { feed(0.0) }
        for (i in 0..33) feed((1 - cos(2 * PI * i / 33)) / 2)
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; tick()
        ui.onNodeWithText("Paused").assertIsDisplayed(); ui.onNodeWithText("1 rep so far").assertIsDisplayed(); shot("6b-paused")
        assertEquals("kept after a restart", 1, CoachModel(model.getApplication()).workout!!.part.size)
        ui.onNodeWithText("Continue set").performClick(); tick(); skipCamera(model); ui.runOnUiThread { model.error = null; model.onBody(t, body(motion.pose(0.0))); t += 90 }; tick()
        ui.onNodeWithText("Thumbs up to continue").assertIsDisplayed()
        ui.runOnUiThread { t = sign(model, t, Sign.THUMB_UP, body(motion.pose(0.0))) }; repeat(45) { feed(0.0) }
        for (i in 0..33) feed((1 - cos(2 * PI * i / 33)) / 2)
        assertEquals(2, model.live.reps.size); assertEquals("nothing more in History until the set is finished", 4, model.saved.size)
        ui.runOnUiThread { model.hidden() }; assertEquals("out of sight", Screen.PAUSED, model.screen)
        // Another workout asks before it takes over.
        ui.runOnUiThread { model.home(); model.single("push-up") }; tick(500); ui.onNodeWithText("End your current workout?").assertIsDisplayed(); shot("6c-replace")
        ui.onNodeWithText("Keep it").performClick(); tick(500); assertEquals(2, model.workout!!.part.size)
        ui.runOnUiThread { model.single("push-up"); model.replace(true) }; assertEquals("Push-Up", model.exercise.name)
        assertEquals(listOf(2, 2), CoachModel(model.getApplication()).saved.map { it.reps })
        ui.runOnUiThread { model.home() }
        ui.runOnUiThread { model.clearHistory() }
        assertEquals(0, CoachModel(model.getApplication()).saved.size)
    }

    private fun tap(text: String) { ui.onNodeWithText(text).performClick(); tick() }
    /** Scrolling needs the clock to run. It only runs when it has to, as a figure that moves never comes to rest. */
    private fun scroll(node: androidx.compose.ui.test.SemanticsNodeInteraction) = node.also {
        val at = it.fetchSemanticsNode().boundsInRoot; val view = ui.activity.window.decorView.height
        if (at.height > 0 && at.top > 0 && at.bottom < view * .8f) return@also
        ui.mainClock.autoAdvance = true; it.performScrollTo(); ui.waitForIdle(); ui.mainClock.autoAdvance = false
    }
    private fun staysOn() = ui.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
    /** The phone locked itself while the weight was being set up, in the gym on 30 December. */
    @Test fun screenStaysOnBeforeASet() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]; tick(1500); assertFalse("home", staysOn())
        ui.runOnUiThread { model.open(0) }; tick(); assertEquals(Screen.READY, model.screen); assertTrue("before a set", staysOn())
        ui.mainClock.advanceTimeBy(BETWEEN_MS - 60_000); tick(); assertTrue("nine minutes later", staysOn())
        ui.runOnUiThread { ui.activity.onUserInteraction() }; tick(); ui.mainClock.advanceTimeBy(BETWEEN_MS - 60_000); tick(); assertTrue("a touch starts the time again", staysOn())
        ui.mainClock.advanceTimeBy(70_000); tick(); assertFalse("left behind", staysOn())
        ui.runOnUiThread { model.startSet() }; tick(); assertTrue("during a set", staysOn())
        ui.runOnUiThread { model.pause() }; tick(); assertTrue("paused", staysOn())
        ui.runOnUiThread { model.home() }; tick(); assertFalse("home again", staysOn())
    }
    /** In the gym on 30 December, the last weights had to be looked up in another app. */
    @Test fun lastWeightBeforeEachSet() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]; tick(1500)
        val name = "Dumbbell Bicep Curl"; val at = model.plan.items.indexOfFirst { model.exercises.getValue(it.options.first()).name == name }; val now = LocalDateTime.now()
        fun row(at: LocalDateTime, set: Int, reps: Int, kg: Double?) = SavedSet(at, name, set, reps, reps, "", weight = kg)
        fun rest() = ui.runOnUiThread { model.startSet(); model.live = Live(reps = listOf(RepResult(emptyList()))); model.finishSet() }
        ui.runOnUiThread { model.end(); model.home(); model.clearHistory(); model.saved.addAll(listOf(row(now.minusDays(3), 1, 9, null), row(now.minusDays(3), 2, 8, null))); model.open(at) }; tick(500)
        ui.onNodeWithText("No weight saved yet", substring = true).assertExists(); shot("8a-no-weight-yet")
        ui.runOnUiThread { model.weight = 12.0 }; tick(); assertEquals("a weight that was planned, by hand or with AI, is there without a workout", 12.0, model.weight!!, 0.0)
        assertEquals(0, ui.onAllNodesWithText("No weight saved yet", substring = true).fetchSemanticsNodes().size)

        // A day without weights doesn't hide the one before it.
        val old = now.minusDays(10); ui.runOnUiThread { model.saved.addAll(0, listOf(row(old, 1, 10, 10.0), row(old, 2, 8, 12.5))) }
        assertEquals("Set 1 on ${old.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.ENGLISH))}: 10 kg, 10 reps", model.lastWeight)
        ui.runOnUiThread { model.home(); model.open(at) }; tick(500); ui.onNodeWithText(model.lastWeight!!).assertExists(); shot("8b-older-weight")

        // Between sets it is the weight of the set that comes next, and today's own weight stays in the field.
        ui.runOnUiThread { model.saved.removeAll { it.weight == null } }; rest(); tick(500); assertEquals(Screen.REST, model.screen)
        ui.onNodeWithText("Set 2 last time: 12.5 kg, 8 reps").assertExists(); assertEquals(12.0, model.weight!!, 0.0); shot("8c-rest-weight")
        rest(); tick(); assertEquals("that day had two sets", "Last time: 12.5 kg, 8 reps", model.lastWeight)
        ui.runOnUiThread { model.end(); model.home(); model.clearHistory() }
    }
    /** Before the camera opens for the first time, people choose which one. It asks once. */
    @Test fun asksWhichCamera() {
        val app = shadowOf(RuntimeEnvironment.getApplication()); app.denyPermissions(Manifest.permission.CAMERA)
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]; ui.runOnUiThread { model.lens = null }   // as on a new phone
        tick(1500); ui.runOnUiThread { model.open(0) }; tick(); ui.onNodeWithText("Hand signs").assertExists(); ui.onNodeWithText("It is only on during a set, and the picture is never saved.").assertDoesNotExist()
        tap("Start set"); assertEquals(Screen.LENS, model.screen); ui.onNodeWithText("Which camera should OneMore use?").assertIsDisplayed(); shot("50-which-camera")
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; tick(); assertEquals("nothing chosen, back before the set", Screen.READY to null, model.screen to model.lens)
        app.grantPermissions(Manifest.permission.CAMERA); tap("Start set"); ui.onNodeWithText("Android asks for permission next.", substring = true).assertDoesNotExist()
        tap("Back camera"); assertEquals(Screen.WORKING, model.screen); assertEquals(Lens.BACK, model.lens); assertEquals("kept after a restart", Lens.BACK, CoachModel(model.getApplication()).lens); skipCamera(model)

        // The button is on the picture, and only while it shows. Reps are kept, and the set waits for a thumbs up again.
        fun flips() = ui.onAllNodes(hasContentDescription("Switch to the", substring = true)).fetchSemanticsNodes().size
        val b = body(Motion.of("curl").pose(0.0)); assertEquals(0, flips()); tap("Show camera"); assertEquals(1, flips())
        val picture = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888).apply { Canvas(this).run { drawColor(0xFF4060A0.toInt()); drawRect(0f, 0f, 120f, 640f, android.graphics.Paint().apply { color = 0xFFFFC040.toInt() }) } }
        ui.runOnUiThread { model.onPicture(picture, false) }; tick(); assertFalse("not a mirror", model.mirrored); shot("51-back-camera")
        ui.runOnUiThread { thumbsUp(model, 1000, b); model.live = Live(seen = true, reps = List(3) { RepResult(emptyList()) }) }; tick(); assertEquals(Phase.COUNTING, model.phase)
        ui.onNodeWithContentDescription("Switch to the front camera").performClick(); tick(); assertEquals(Lens.FRONT, model.lens); assertEquals(Phase.WAITING, model.phase); assertEquals(3, model.live.reps.size); assertEquals(3, model.workout!!.part.size)
        skipCamera(model); ui.runOnUiThread { model.onPicture(picture, true) }; tick(); assertTrue(model.mirrored); shot("52-front-camera")
        // Before the thumbs up, it only changes the camera.
        ui.onNodeWithContentDescription("Switch to the back camera").performClick(); tick(); assertEquals(Lens.BACK to 3, model.lens to model.live.reps.size); skipCamera(model)
        tap("Hide camera"); assertEquals(0, flips())
        // It asks only once, and can be changed on the exercise's page.
        tap("Pause"); tap("Continue set"); assertEquals(Screen.WORKING, model.screen)
        ui.runOnUiThread { model.finishSet(); model.back(); model.open(0) }; tick(500); scroll(ui.onNodeWithText("Stand it upright 2 to 3 metres away, back facing you.", substring = true)).assertIsDisplayed(); shot("53-camera-switch")
        scroll(ui.onNodeWithText("Front")).performClick(); tick(); assertEquals(Lens.FRONT, model.lens); ui.onNodeWithText("Stand it upright 2 to 3 metres away, screen facing you.", substring = true).assertExists()
        ui.runOnUiThread { model.toggleCamera(); model.toggleCamera(); model.end(); model.home(); model.clearHistory() }
    }
    /** A rest that ran out while another app was open is over on return. */
    @Test fun restEndsWhileAway() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]; tick(1500)
        ui.runOnUiThread { model.open(0); model.startSet(); model.live = Live(reps = listOf(RepResult(emptyList()))); model.finishSet() }; tick(); assertEquals(Screen.REST, model.screen)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(5)); tick(); assertEquals(Screen.WORKING, model.screen); assertEquals("waits for a thumbs up", Phase.WAITING, model.phase); assertEquals(2, model.set)
        ui.runOnUiThread { model.end(); model.home(); model.clearHistory() }
    }
    private fun press(label: String) { scroll(ui.onNodeWithContentDescription(label)).performClick(); tick() }

    @Test fun fiveRoutinesComeWithTheApp() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        assertEquals(listOf("Upper Body Pull", "Arms and Upper Chest", "Lower Body and Abs", "Posterior Chain and Abs", "Upper Body Push"), model.builtIns.values.map { it.name })
        model.builtIns.values.forEach { p -> assertEquals(p.name, true, p.items.size >= 4 && p.items.all { i -> i.options.all { it in model.exercises } }) }
        tick(1500); ui.runOnUiThread { model.end(); model.home() }; tick(); shot("1b-home-five")   // Another test may have left a workout.
        scroll(ui.onNodeWithText("Lower Body and Abs")).performClick(); tick()
        ui.onNodeWithText("Leg Extension").assertIsDisplayed(); ui.onNodeWithText("Edit this routine").assertDoesNotExist(); shot("1c-lower-body")
        // The workout belongs to the routine it was started from, and is still there after closing the app.
        ui.onNodeWithText("Start workout").performClick(); tick()
        assertEquals("Leg Extension", model.exercise.name)
        ui.runOnUiThread { model.startSet(); model.live = Live(reps = listOf(RepResult(emptyList()))); model.back(); model.back() }; tick()
        assertEquals(Screen.PLAN, model.screen); assertEquals("Lower Body and Abs", model.plan.name); ui.onNodeWithText("Continue workout").assertIsDisplayed()
        val again = CoachModel(model.getApplication()); assertEquals("lower-body-and-abs", again.going!!.routine)
        again.resume(); assertEquals("Lower Body and Abs", again.plan.name); assertEquals(1, again.workout!!.part.size)
        assertEquals("the other routines are not in progress", null, again.apply { show("", builtIn) }.here)
        ui.runOnUiThread { model.end(); model.home() }; assertEquals(null, model.workout)
    }

    @Test fun makeEditStartAndDeleteARoutine() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        fun kept() = CoachModel(model.getApplication()).routines.toList()
        tick(1500); tap("New routine"); shot("10-new-routine")
        tap("Save routine"); ui.onNodeWithText("Give the routine a name.").assertIsDisplayed()
        tap("Leg day"); tap("Save routine"); ui.onNodeWithText("Add at least one exercise.").assertIsDisplayed()
        tap("Choose exercises"); ui.onNodeWithText("${model.exercises.size} exercises").assertIsDisplayed(); shot("11-choose")
        ui.onNodeWithText("Search, such as squat or dumbbell").performTextInput("goblet"); tick()
        ui.onNodeWithText("1 exercise").assertIsDisplayed(); tap("Goblet Squat"); shot("12-search")
        ui.onNodeWithText("goblet").performTextReplacement("glute-bridge"); tick(); tap("Glute Bridge"); tap("Done, 2 exercises")
        press("More sets of Goblet Squat"); press("Fewer reps of Goblet Squat"); press("Move Glute Bridge up"); shot("13-edit")
        assertEquals("nothing is kept before saving", 0, kept().size)
        tap("Save routine"); assertEquals(Screen.PLAN, model.screen); shot("14-own-routine")
        assertEquals(listOf(Pick("glute-bridge", 3, 10), Pick("goblet-squat", 4, 9)), kept().single().items)

        // Changes are not lost by accident, and a name can't be used twice.
        tap("Edit this routine"); press("Remove Goblet Squat"); ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; tick(500)
        ui.onNodeWithText("Leave without saving?").assertIsDisplayed(); tap("Keep editing"); assertEquals(Screen.EDIT, model.screen)
        ui.runOnUiThread { model.back(); model.leave() }; tick(500); assertEquals(Screen.PLAN, model.screen); assertEquals(2, kept().single().items.size)
        tap("All routines"); shot("15-home"); tap("New routine"); ui.onNodeWithText("Name").performTextInput("leg DAY"); tick()
        tap("Save routine"); ui.onNodeWithText("There is already a routine with that name.").assertIsDisplayed(); ui.runOnUiThread { model.leave() }; tick()

        // Doing it goes through its exercises in order and then ends.
        press("Start Leg day"); ui.onNodeWithText("Glute Bridge").assertIsDisplayed(); ui.onNodeWithText("Exercise 1 of 2 · Set 1 of 3 · target 10 reps").assertIsDisplayed()
        tap("Back to routine"); assertEquals(Screen.PLAN, model.screen); tap("All routines")
        fun oneSet() = ui.runOnUiThread { model.startSet(); model.live = Live(reps = listOf(RepResult(emptyList()))); model.finishSet() }
        ui.runOnUiThread { model.show(kept().single()); model.startWorkout() }
        repeat(3) { oneSet() }; assertEquals("goblet-squat", model.exercise.id); assertEquals(Screen.READY, model.screen)
        repeat(4) { oneSet() }; assertEquals(Screen.DONE, model.screen); assertEquals(7, model.results.size)

        ui.runOnUiThread { model.home(); model.show(model.routines.single()) }; tick(); tap("Edit this routine")
        repeat(2) { ui.onRoot().performTouchInput { swipeUp(centerY, top + 200f) }; tick(1500) }
        ui.onNodeWithText("Delete routine").assertIsDisplayed(); shot("19-edit-bottom"); tap("Delete routine"); tick(500); shot("20-delete"); tap("Delete"); assertEquals(Screen.HOME, model.screen); assertEquals(0, kept().size)
        ui.runOnUiThread { model.clearHistory() }
    }

    @Test fun oneExerciseFromTheList() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        tick(1500); scroll(ui.onNodeWithText("Browse all 76 exercises")).performClick(); tick(); tap("Chest"); shot("16-library")
        ui.onNodeWithText("8 exercises").assertIsDisplayed(); tap("Bench Press"); shot("17-bench-press")
        ui.onNodeWithText("Set 1 of 3 · target 10 reps").assertIsDisplayed()
        tap("Back to exercises"); assertEquals("the search is still there", "chest", model.group); assertEquals(Screen.LIBRARY, model.screen)
        ui.runOnUiThread { model.show("", model.builtIns.getValue("")) }; tick(); ui.onNodeWithText("Upper Body Pull").assertIsDisplayed(); ui.onNodeWithText("Edit this routine").assertDoesNotExist()
        assertEquals(model.builtIn, model.plan)
    }

    @Test fun swapFromAMenu() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        ui.runOnUiThread { model.show("", model.builtIn) }; tick(1500)
        // The list of a routine has no swap buttons. It is on the exercise itself, such as when the machine is taken.
        tap("Start workout"); tap("Swap exercise"); ui.onNodeWithText("Similar exercises").assertIsDisplayed(); ui.onNodeWithText("✓ Chosen now").assertIsDisplayed(); shot("21-swap")
        assertEquals(listOf("lat-pulldown", "pull-up", "straight-arm-pulldown"), model.swaps.first.take(3).map { it.id }); assertEquals("already in the routine", false, "seated-cable-row" in (model.swaps.first + model.swaps.second).map { it.id })
        tap("Back to exercise"); assertEquals("nothing changed", "lat-pulldown", model.chosen[0])
        tap("Swap exercise"); tap("Chin-Up"); assertEquals(Screen.READY, model.screen); assertEquals("Chin-Up", model.exercise.name); shot("23-ready-swap"); tap("Swap exercise"); ui.onNodeWithText("In your routine").assertIsDisplayed(); tap("Pull-Up")
        assertEquals(Screen.READY, model.screen); assertEquals("Pull-Up", model.exercise.name)
        ui.runOnUiThread { model.startSet(); model.live = Live(reps = listOf(RepResult(emptyList()))); model.finishSet() }
        assertEquals("not after the first set", false, model.canSwap(0)); assertEquals("kept after a restart", "Pull-Up", CoachModel(model.getApplication()).exercise.name)
        ui.runOnUiThread { model.home(); model.end(); model.home(); model.clearHistory() }
        for (id in model.exercises.keys) assertEquals(id, true, Routines.swaps(listOf(id), model.exercises, emptyList()).first.size > 1)
    }

    @Test fun changeRoutinesWithAnAssistant() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        val clipboard = ui.activity.getSystemService(android.content.ClipboardManager::class.java)
        fun push(label: String) { scroll(ui.onNodeWithContentDescription(label)).performClick(); tick() }
        ui.runOnUiThread { model.edit(Routine(name = "Leg day", items = listOf(Pick("barbell-back-squat", 3, 10), Pick("leg-extension", 3, 12)))); model.keepRoutine(); model.home() }; tick(1500)
        fun clip(text: String) = ui.runOnUiThread { clipboard.setPrimaryClip(android.content.ClipData.newPlainText("", text)) }
        fun shown(text: String) = scroll(ui.onNodeWithText(text)).assertIsDisplayed()
        fun paste(text: String) { clip(text); scroll(ui.onNodeWithText("Paste")).performClick(); tick(); scroll(ui.onNodeWithText("See changes")).performClick(); tick() }
        fun legs() = CoachModel(model.getApplication()).routines.single { it.name == "Leg day" }
        ui.onNodeWithText("Mostly legs").assertDoesNotExist(); tap("Change with AI"); ui.onNodeWithText("All your routines").assertIsDisplayed(); tap("Copy")
        val copied = clipboard.primaryClip!!.getItemAt(0).text.toString()
        assertEquals(true, "# Leg day\n1. Barbell Back Squat: 3 x 10\n" in copied && "# Upper Body Pull" in copied && "My exercise list" in copied); shown("Copied. Now paste it into Gemini or Claude and say what to change.")
        tap("Paste"); shown("This is still what you copied. Paste it into Gemini or Claude first, then copy the answer."); tap("All routines")

        // From a routine's own page it is only about that one.
        tap("Leg day"); shot("24-own-plan"); tap("Change with AI"); assertEquals("# Leg day\n1. Barbell Back Squat: 3 x 10\n2. Leg Extension: 3 x 12", model.answer); ui.onNodeWithText("See changes").assertDoesNotExist(); shot("24-ai-page")
        paste("Sure! Would you like a routine for strength or for muscle?"); shown("No routine in that text. Answer the question there, then paste the reply that lists the exercises."); shot("25-ai-nothing")
        paste("# Leg day\n1. Barbell Back Squat: 3 x 10\n2. Leg Extension: 3 x 12\n\nEnjoy!"); shown("This is the same as what you have, so there is nothing to change.")
        // What was pasted is still there after leaving the page.
        clip("Here you go:\n\n# Leg day\n1. Barbell Back Squat: 4 x 10, 40 kg\n2. Walking Lunge: 3 x 12\n3. Moon Walk: 3 x 60 seconds\n4. Hammer Curl\n\nEnjoy!"); tap("Paste"); shot("25-ai-pasted"); tap("Back to routine"); tap("Change with AI"); tap("See changes")
        ui.onNodeWithText("Preview, not saved yet").assertIsDisplayed(); ui.onNodeWithText("Fix 3 problems to save").assertIsDisplayed(); shot("26-ai-problems")
        push("Use Forward Lunge for Walking Lunge"); push("Choose another exercise for Moon Walk, 3 x 60 seconds"); ui.onNodeWithText("Choose an exercise").assertIsDisplayed(); tap("Back to changes")
        push("Leave out Moon Walk, 3 x 60 seconds"); push("More sets of Hammer Curl"); scroll(ui.onNodeWithText("Use 4 sets of 12")).performClick(); tick(); shot("27-ai-changes")
        ui.onNodeWithText("Save 3 changes").assertIsDisplayed(); ui.onNodeWithText("3 sets of 10, no weight").assertExists(); ui.onNodeWithText("4 sets of 10, 40 kg").assertExists()
        push("Undo the change to Hammer Curl"); tap("Save 2 changes".also { ui.onNodeWithText("Save 3 changes").assertDoesNotExist() })
        ui.onNodeWithText("2 changes saved").assertIsDisplayed(); assertEquals(Screen.PLAN, model.screen); shot("28-ai-saved")
        val again = CoachModel(model.getApplication())
        assertEquals("kept after a restart", listOf(Pick("barbell-back-squat", 4, 10), Pick("forward-lunge", 3, 12)), legs().items); assertEquals(40.0, again.weightOf(again.exercises.getValue("barbell-back-squat"))!!, 0.0)
        push("Undo these changes"); assertEquals(listOf(Pick("barbell-back-squat", 3, 10), Pick("leg-extension", 3, 12)), legs().items); assertEquals(null, model.weightOf(model.exercises.getValue("barbell-back-squat"))); ui.onNodeWithText("2 changes saved").assertDoesNotExist()

        // One at a time, which is remembered.
        tap("Change with AI"); paste("# Leg day\n1. Barbell Back Squat: 4 x 10\n2. Dumbbell Romanian Deadlift: 3 x 12\n3. Forward Lunge: 3 x 12"); shot("29-ai-swapped")
        push("Before and after one at a time"); shot("29-ai-after"); tap("Before"); shot("29-ai-before"); assertEquals(true, CoachModel(model.getApplication()).oneAtATime); push("Before and after together"); tap("Discard changes"); assertEquals(Screen.PLAN, model.screen)
        // Something completely different is kept next to the old one, unless they say so.
        tap("Change with AI"); paste("# Leg day\n1. Hip Thrust: 4 x 8\n2. Glute Bridge: 3 x 15\n3. Sit-Up: 3 x 15"); shown("Every exercise here is new"); shot("30-ai-replace"); ui.onNodeWithText("Replace Leg day").assertIsDisplayed(); tap("Save as a new routine")
        assertEquals(listOf("Leg day", "Leg day 2"), model.routines.map { it.name }); ui.onNodeWithText("Leg day 2 saved").assertIsDisplayed(); push("Undo these changes"); assertEquals(Screen.HOME, model.screen); assertEquals(1, model.routines.size)
        // Few of the exercises are known: one tap takes the closest ones.
        tap("Leg day"); tap("Change with AI"); paste("# Leg day\n1. Pause Back Squat: 4 x 8\n2. Walking Lunge: 3 x 12\n3. Side Lunge: 3 x 10\n4. Banded Glute Bridge: 3 x 15\n5. Leg Extension: 3 x 12"); shown("OneMore doesn't have 4 of these 5 exercises"); shot("31-ai-matches")
        push("Change the match for Walking Lunge"); ui.onNodeWithText("Search, such as squat or dumbbell").performTextInput("reverse"); tick(); tap("Reverse Lunge"); tap("Use these 3 matches"); ui.onNodeWithText("Preview, not saved yet").assertExists(); assertEquals(5, model.preview!!.after.size); tap("Discard changes")
        // Too many.
        tap("Change with AI"); paste("# Leg day\n" + model.exercises.values.take(22).joinToString("\n") { "${it.name}: 3 x 10" }); shown("22 exercises is too many"); shot("32-ai-too-many"); ui.onNodeWithText("Leave out 2 to save").assertIsDisplayed()
        ui.runOnUiThread { model.leaveOut(model.preview!!.rows[0]); model.leaveOut(model.preview!!.rows[0]) }; tick(); assertEquals(20, model.preview!!.after.size); tap("Discard changes"); tap("All routines")

        // Several routines at once. One that comes with the app becomes a copy.
        tap("Change with AI"); paste("# Upper Body Pull\n1. Lat Pulldown: 5 x 10-12\n2. Moon Walk: 3 x 10\n# Leg day\n1. Barbell Back Squat: 4 x 10\n2. Leg Extension: 3 x 12\n# Core day\n1. Sit-Up: 3 x 15"); ui.onNodeWithText("Check your routines").assertIsDisplayed(); shot("33-ai-several")
        tap("My Upper Body Pull"); push("Leave out Moon Walk"); tap("Done"); tap("Leg day"); tap("Leave this routine out"); tap("Save all 2 routines"); assertEquals(Screen.HOME, model.screen); ui.onNodeWithText("2 routines saved").assertIsDisplayed(); shot("34-ai-home")
        assertEquals(listOf("Leg day", "My Upper Body Pull", "Core day"), model.routines.map { it.name }); assertEquals(4, model.builtIn.items[0].sets); assertEquals(3, legs().items[0].sets)
        // The open routine and a workout in progress follow the change, and going back takes one step at a time.
        ui.runOnUiThread { model.show(model.routines[0]); model.startWorkout(); model.back(); model.assist(); model.answerWith("# Leg day\n1. Leg Extension: 5 x 8"); model.checkAnswer(); model.back(); assertEquals(null, model.check); assertEquals(Screen.ASSIST, model.screen); model.checkAnswer(); model.keepAnswer(listOf(model.preview!!)) }
        assertEquals(5, model.plan.items.single().sets)
        ui.runOnUiThread { model.back(); assertEquals(Screen.HOME, model.screen); model.routines.toList().forEach { model.show(it); model.edit(it); model.deleteRoutine() }; model.clearHistory() }
    }

    @Test fun theFloatingBar() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        ui.runOnUiThread { model.saved.addAll(listOf(1, 2).map { SavedSet(LocalDateTime.now().minusDays(it * 6L), "Lat Pulldown", 1, 10, 9 + it % 2, "", weight = 37.5) }) }
        tick(1500); ui.onNodeWithContentDescription("Insights, coming soon").performClick(); tick(); ui.onNodeWithText("Coming soon").assertIsDisplayed(); shot("35-insights")
        tap("See your History"); assertEquals(Screen.HISTORY, model.screen); shot("36-history"); ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; tick(); assertEquals(Screen.HOME, model.screen)
        // Scrolling down leaves only the house. Scrolling up brings the names back.
        ui.onRoot().performTouchInput { swipeUp(centerY, centerY - 600f) }; tick(1500); ui.onNodeWithContentDescription("Home").assertIsDisplayed(); ui.onNodeWithText("Insights").assertDoesNotExist(); shot("37-scrolled"); glass("37-glass")
        ui.onRoot().performTouchInput { swipeDown(centerY, centerY + 200f) }; tick(1500); ui.onNodeWithText("Insights").assertIsDisplayed(); shot("38-scrolled-up"); glass("38-glass")
        // The logo, the bar and the titles stay in the same place on all three pages, also half way through a change.
        fun place() = listOf("OneMore", "Home").map { ui.onAllNodesWithText(it, useUnmergedTree = true)[0].getUnclippedBoundsInRoot() }
        ui.onNodeWithText("Home").performClick(); tick(1000); val still = place(); val top = ui.onNodeWithText("Your routines").getUnclippedBoundsInRoot().top
        ui.onRoot().performTouchInput { swipeUp(centerY, centerY - 400f) }; tick(1000); ui.onRoot().performTouchInput { swipeDown(centerY, centerY + 60f) }; tick(1000); ui.runOnUiThread { model.go(Tab.HISTORY) }; tick(100); assertEquals(still, place()); shot("39-changing"); glass("39-changing-glass"); tick(1000)
        assertEquals(still, place()); assertEquals(top, ui.onAllNodesWithText("History")[0].getUnclippedBoundsInRoot().top)
        ui.runOnUiThread { model.go(Tab.INSIGHTS) }; tick(1000); assertEquals(still, place()); assertEquals(top, ui.onAllNodesWithText("Insights")[0].getUnclippedBoundsInRoot().top); repeat(30) { tick(50) }; shot("39-insights")
        // From a page long enough to scroll, the small button goes home.
        ui.runOnUiThread { model.saved.addAll((3..8).map { SavedSet(LocalDateTime.now().minusDays(it * 6L), "Lat Pulldown", 1, 10, 9, "") }); model.go(Tab.HISTORY) }; repeat(30) { tick(50) }
        ui.onRoot().performTouchInput { swipeUp(centerY, centerY - 600f) }; tick(1500); ui.onNodeWithContentDescription("Home").performClick(); tick(1500); ui.onNodeWithText("Your routines").assertIsDisplayed()
        // There is no bar inside a routine.
        tap("Upper Body Pull"); ui.onNodeWithText("History").assertDoesNotExist(); ui.runOnUiThread { model.home(); model.clearHistory() }
    }

    /** A narrow phone with the text set larger. Nothing may be cut off or pushed off the screen. */
    @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun smallPhoneWithLargeText() {
        shot("40-small-splash"); RuntimeEnvironment.setFontScale(1.3f); ui.activityRule.scenario.recreate(); ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        tick(1500); shot("40-small-home"); ui.runOnUiThread { model.show("", model.builtIn) }; tick(); shot("41-small-plan")
        ui.runOnUiThread { model.assist() }; tick(); shot("42-small-ai"); ui.runOnUiThread { model.answerWith("# Upper Body Pull\n1. Lat Pulldown: 5 x 10-12, 40 kg\n2. Walking Lunge: 3 x 10\n3. Hammer Curl\n4. Dip: 3 x 8"); model.checkAnswer() }; tick(); shot("43-small-preview")
        ui.runOnUiThread { model.home(); model.open(0); model.startSet() }; tick(); shot("44-small-set"); ui.runOnUiThread { model.end(); model.home(); model.clearHistory() }
        ui.runOnUiThread { model.open(0); model.lens = null; model.withLens { } }; tick(); shot("45-small-camera"); ui.runOnUiThread { model.home() }
        RuntimeEnvironment.setFontScale(1f)
    }

    /** Draws every exercise the way the lists do, so a broken figure is easy to spot. */
    @Test fun everyFigure() {
        val all = Routines.find(ViewModelProvider(ui.activity)[CoachModel::class.java].exercises.values, "", "")
        ui.runOnUiThread { ui.activity.setContent { Column(Modifier.fillMaxSize().background(Palette.bg)) { all.chunked(7).forEach { row -> Row(Modifier.weight(1f)) { row.forEach { Still(it, Modifier.weight(1f).fillMaxHeight().padding(3.dp)) } } } } } }
        ui.waitForIdle(); shot("18-figures"); assertEquals(76, all.size)
    }

    @Test fun oneSidedExerciseDoesLeftThenRight() {
        ui.mainClock.autoAdvance = false
        val model = ViewModelProvider(ui.activity)[CoachModel::class.java]
        val row = model.plan.items.indexOfFirst { "one-arm-dumbbell-row" in it.options }
        ui.runOnUiThread {
            model.openSwap(row); model.swap("one-arm-dumbbell-row")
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
        assertEquals(listOf("left" to 2, "right" to 3), kept.map { it.side to it.reps }); assertEquals(listOf(End.PALM, End.BUTTON), kept.map { it.end })
        ui.runOnUiThread { model.end(); model.home(); model.clearHistory() }
    }
}

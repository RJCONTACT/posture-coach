package com.posturecoach

import com.posturecoach.core.Exercise
import com.posturecoach.core.Plan
import com.posturecoach.core.PlanItem
import com.posturecoach.core.RepResult
import com.posturecoach.core.Side
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The rules for a workout in progress, without any screens. */
@RunWith(RobolectricTestRunner::class)
class WorkoutTest {
    private val folder = listOf(File("../exercises"), File("exercises")).first { it.isDirectory }
    private val all = listOf("barbell-curl", "one-arm-dumbbell-row", "push-up").associateWith { Exercise.parse(it, File(folder, "$it.md").readText()) }
    private fun item(id: String, sets: Int = 2) = PlanItem(listOf(id), sets, "10", "")
    private val plan = Plan("Mine", listOf(item("barbell-curl"), item("one-arm-dumbbell-row", 1), item("push-up", 1)))
    private val done = SetResult("x", 1, 1, "")
    private fun start(index: Int = 0) = Workout.start("a", plan, plan.items.map { it.options.first() }, index, all)

    @Test fun setsAndSidesMoveOn() {
        var w = start(); assertEquals(false, w.begun); w = w.kept(done); assertEquals(Spot(2), w.spot); assertEquals(true, w.begun)
        w = w.kept(done); assertEquals(true, w.finished(0)); assertEquals(1, w.next)
        w = w.copy(index = 1); assertEquals(Side.LEFT, w.side()); w = w.kept(done); assertEquals(Spot(1, Side.RIGHT), w.spot); assertEquals(false, w.finished(1))
        w = w.kept(done); assertEquals(Spot(2, Side.LEFT), w.spot); assertEquals(2, w.doneCount); assertEquals(2, w.next); assertEquals(false, w.over)
        w = w.copy(index = 2).kept(done); assertEquals(null, w.next); assertEquals(true, w.over)
    }
    private fun Workout.side() = spot.side

    @Test fun onesJumpedOverComeBack() {
        val w = start(1).kept(done).kept(done); assertEquals(2, w.next); assertEquals(0, w.copy(index = 2).kept(done).next)
    }

    @Test fun skippedOnesStayAway() {
        var w = start().kept(done).skip(); assertEquals(true, w.skipped(0)); assertEquals(1, w.next); assertEquals("Skipped · 1 of 2 sets done", w.left(0))
        assertEquals(w, Workout.read(w.write(), all))
        w = w.copy(index = 1).kept(done).kept(done); assertEquals(2, w.next); w = w.copy(index = 2); assertEquals(true, w.canSkip)
        w = w.skip(); assertEquals(null, w.next); assertEquals(1, w.doneCount); assertEquals(listOf(0, 2), w.pending); assertEquals("Skipped", w.left(2)); assertEquals(false, w.over)
        // Picking one from the summary brings it back, at the set where it was left.
        w = w.goTo(0); assertEquals(false, w.skipped(0)); assertEquals(Spot(2), w.spot); assertEquals(null, w.next)
        assertEquals("a finished one is not skipped", w.kept(done), w.kept(done).skip())
    }

    @Test fun savedAndReadBack() {
        val rule = all.getValue("barbell-curl").rules.first()
        val w = start().kept(SetResult("Barbell Curl", 8, 7, "Say \"so\"\t", 22.5)).copy(part = listOf(RepResult(emptyList()), RepResult(listOf(rule))), at = 5)
        assertEquals(w, Workout.read(w.write(), all)); val alone = w.copy(routine = null); assertEquals(alone, Workout.read(alone.write(), all))
        assertEquals(null, Workout.read(null, all)); assertEquals(null, Workout.read("oops", all)); assertEquals(null, Workout.read("{}", all))
        assertEquals("an exercise is gone", null, Workout.read(w.write(), all - "push-up"))
    }

    @Test fun aFinishedSetCanBeCarriedOn() {
        val rep = RepResult(listOf(all.getValue("barbell-curl").rules.first())); val during = start().copy(part = listOf(rep, rep)); val after = during.kept(done)
        assertEquals(after, Workout.read(after.write(), all)); assertEquals(during, after.reopened()); assertEquals(during, after.copy(index = 2).reopened()); assertEquals(null, during.reopened())
    }

    @Test fun aSwapStaysWhenTheRoutineChanges() {
        val w = start().swapped(0, "one-arm-dumbbell-row", all).let { it.copy(plan = Plan("Mine", listOf(item("barbell-curl"), item("push-up"))), chosen = listOf("one-arm-dumbbell-row", "push-up"), spots = listOf(Spot(2, Side.LEFT), Spot(1))) }
        assertEquals(w, Workout.read(w.write(), all)); assertEquals(w.chosen to w.spots, w.follow(w.plan, all).let { it.chosen to it.spots })
        val both = w.follow(Plan("Mine", listOf(item("barbell-curl"), item("one-arm-dumbbell-row"))), all)
        assertEquals("it has its own place now", listOf("barbell-curl", "one-arm-dumbbell-row"), both.chosen); assertEquals(listOf(Spot(1), Spot(2, Side.LEFT)), both.spots); assertEquals(1, both.index)
    }

    @Test fun aChangedRoutineKeepsProgress() {
        val w = start().kept(done).follow(Plan("Mine", listOf(item("push-up"), item("barbell-curl", 3))), all)
        assertEquals(1, w.index); assertEquals(listOf(Spot(1), Spot(2)), w.spots); assertEquals(0, w.follow(Plan("Mine", listOf(item("push-up"))), all).index)
    }
}

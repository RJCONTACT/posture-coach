package com.posturecoach.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.cos

class CoachTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "exercises").isDirectory }
    private val all = File(root, "exercises").listFiles()!!.filter { it.extension == "md" }
        .map { Exercise.parse(it.nameWithoutExtension, it.readText()) }

    private fun body(p: Pose, vis: Double = 1.0): Body {
        val pts = MutableList(33) { p.head }
        listOf(p.shoulder, p.elbow, p.hand, p.hip, p.knee, p.foot).zip(listOf(11, 13, 15, 23, 25, 27))
            .forEach { (pair, i) -> pts[i] = pair[1]; pts[i + 1] = pair[0] }
        val seen = MutableList(33) { vis }.also { for (i in it.indices) if (i % 2 == 1) it[i] = vis * 0.6 }
        return Body(pts.map { V(it.z, -it.y, 0.0) }, pts.map { V(it.x, -it.y, -it.z) }, seen)
    }

    /** How far through the figure's movement the arm reaches the given share of a full rep. */
    private fun at(ex: Exercise, share: Double): Double {
        val m = Motion.of(ex.animation)
        return (0..200).map { it / 200.0 }.first { p ->
            val q = m.pose(p); fun v(a: V) = if (ex.sideView) V(a.z, a.y, 0.0) else a
            val s = v(q.shoulder[0]); val e = v(q.elbow[0])
            val x = when (ex.repMetric) {
                Metric.ELBOW -> angle(s - e, v(q.hand[0]) - e)
                Metric.RAISE -> angle(e - s, V(0.0, -1.0, 0.0))
                else -> angle(e - s, v(q.hip[0]) - s)
            }
            (x - ex.repFrom) / (ex.repTo - ex.repFrom) >= share
        }
    }

    /** Plays the figure's own movement into the coach at about 11 frames a second. */
    private fun run(ex: Exercise, reps: Int, low: Double = 0.0, high: Double = 1.0, lean: Double = 0.0, tail: Long = 0): Live {
        val coach = Coach(ex); val m = Motion.of(ex.animation); var t = 0L; var live = Live()
        fun feed(p: Double, l: Double) { live = coach.frame(t, body(m.pose(p, l))); t += 90 }
        repeat(10) { feed(0.0, 0.0) }
        repeat(reps) { r -> for (i in 0..33) {
            val w = (1 - cos(2 * PI * i / 33)) / 2
            val floor = if ((r == 0 && i < 17) || (r == reps - 1 && i >= 17)) 0.0 else low
            feed(floor + (high - floor) * w, lean * w)
        } }
        repeat(6) { feed(0.0, 0.0) }
        repeat((tail / 90).toInt()) { feed(0.0, 0.0) }
        return live
    }

    @Test fun everyFileHasItsOwnAnimation() = all.forEach { assertTrue(it.id, it.animation in Motion.names) }

    @Test fun goodRepsAreCountedAndNotFlagged() = all.forEach {
        val r = run(it, 5).reps
        assertEquals(it.id, 5, r.size)
        assertTrue("${it.id}: ${r.flatMap { x -> x.faults }}", r.all { x -> x.good })
    }

    @Test fun halfPullsAreFlagged() = all.forEach {
        val r = run(it, 4, high = at(it, 0.65)).reps
        assertEquals(it.id, 4, r.size)
        assertTrue(it.id, r.all { x -> x.faults.any { f -> f.kind == Kind.SHORT_PULL } })
    }

    @Test fun halfReturnsAreFlagged() = all.filter { e -> e.rules.any { it.kind == Kind.SHORT_RETURN } }.forEach {
        val r = run(it, 4, low = at(it, 0.38)).reps
        assertEquals(it.id, 4, r.size)
        assertEquals(it.id, 3, r.count { x -> x.faults.any { f -> f.kind == Kind.SHORT_RETURN } })
    }

    @Test fun swingingTheBackIsFlagged() = all.filter { e -> e.rules.any { it.part == Part.BACK && it.moves } }.forEach {
        val r = run(it, 3, lean = -40.0).reps
        assertTrue("${it.id} $r", r.isNotEmpty() && r.all { x -> x.faults.any { f -> f.part == Part.BACK } })
    }

    @Test fun setEndsByItselfAfterAPause() {
        assertFalse(run(all.first(), 3, tail = 5_000).setDone)
        assertTrue(run(all.first(), 3, tail = 12_000).setDone)
    }

    @Test fun hiddenBodyIsReportedNotJudged() {
        val ex = all.first { it.id == "dumbbell-bicep-curl" }
        val live = Coach(ex).frame(0, body(Motion.of("curl").pose(0.0), 0.2))
        assertFalse(live.seen); assertNotNull(live.missing); assertTrue(live.reps.isEmpty())
        assertFalse(Coach(ex).frame(0, null).seen)
    }

    @Test fun eachSideIsCountedOnItsOwn() {
        val ex = all.first { it.id == "one-arm-dumbbell-row" }
        assertTrue(ex.eachSide); assertEquals(1, all.count { it.eachSide })
        // The figure pulls with its right arm while the left one rests on the bench.
        fun reps(side: Side): Int {
            val coach = Coach(ex, side); val m = Motion.of(ex.animation); var t = 0L; var live = Live()
            for (i in 0..120) { live = coach.frame(t, body(m.pose(if (i < 10) 0.0 else (1 - cos(2 * PI * (i - 10) / 33)) / 2))); t += 90 }
            return live.reps.size
        }
        assertEquals(3, reps(Side.RIGHT)); assertEquals(0, reps(Side.LEFT))
    }

    @Test fun aSignMustBeHeld() {
        fun held(sign: Sign?, ms: Long, every: Long = 90): Boolean { val h = Hold(Sign.THUMB_UP); return (0..ms step every).any { h.see(it, sign) } }
        assertTrue(held(Sign.THUMB_UP, 1600)); assertFalse(held(Sign.THUMB_UP, 1300))
        assertFalse(held(Sign.OPEN_PALM, 5000)); assertFalse(held(null, 5000))
        assertFalse("seen too rarely", held(Sign.THUMB_UP, 9000, 1000))
        val h = Hold(Sign.THUMB_UP)
        assertTrue("every third look is missed", (0..20).any { h.see(it * 90L, if (it % 3 == 2) null else Sign.THUMB_UP) })
        val other = Hold(Sign.OPEN_PALM)
        for (i in 0..14) other.see(i * 90L, Sign.OPEN_PALM)
        other.see(1350, Sign.THUMB_UP); assertFalse(other.see(1530, Sign.OPEN_PALM))
    }

    @Test fun onlyRaisedHandsAreLookedAt() {
        fun areas(p: Double) = Motion.of("curl").pose(p).let { q ->
            val b = body(q); val pts = b.flat.toMutableList()
            for (i in listOf(17, 19)) { pts[i] = pts[15]; pts[i + 1] = pts[16] }
            q to handAreas(Body(pts, b.world, b.visibility))
        }
        assertEquals("arms hanging", 0, areas(0.0).second.size)
        val (q, up) = areas(1.0); assertEquals(2, up.size)
        // About 40 cm around the hand.
        up.forEach { assertEquals(.45, it.size, .06); assertEquals(q.hand[0].z, it.x + it.size / 2, .02); assertEquals(-q.hand[0].y, it.y + it.size / 2, .02) }
    }

    @Test fun planMatchesTheCalendar() {
        val plan = Plan.parse(File(root, "plans/upper-body-pull.md").readText())
        assertEquals(listOf("lat-pulldown", "seated-cable-row", "face-pull", "dumbbell-bicep-curl", "hammer-curl"), plan.items.map { it.options.first() })
        assertEquals(listOf(4, 4, 3, 3, 3), plan.items.map { it.sets })
        assertEquals(3, plan.items.first().options.size)
        assertTrue(plan.items.flatMap { it.options }.all { id -> all.any { it.id == id } })
    }
}

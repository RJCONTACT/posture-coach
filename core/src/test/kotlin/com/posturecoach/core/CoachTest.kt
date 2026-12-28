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

    /** Plays reps of a known movement, as [run] does, but hands the frames to [use]. */
    private fun play(ex: Exercise, reps: Int, high: Double = 1.0, lean: Double = 0.0, shake: Double = 0.0, use: (Long, Body) -> Unit) {
        val m = Motion.of(ex.animation); var t = 0L; val noise = java.util.Random(3)
        fun feed(p: Double, l: Double) {
            val b = body(m.pose(p, l)); fun jog(v: V) = V(v.x + noise.nextGaussian() * shake, v.y + noise.nextGaussian() * shake, v.z + noise.nextGaussian() * shake)
            use(t, if (shake == 0.0) b else Body(b.flat.map { jog(it) }, b.world.map { jog(it) }, b.visibility)); t += 90
        }
        repeat(14) { feed(0.0, 0.0) }
        repeat(reps) { for (i in 0..33) { val w = (1 - cos(2 * PI * i / 33)) / 2; feed(high * w, lean * w) }; repeat(3) { feed(0.0, 0.0) } }
        repeat(6) { feed(0.0, 0.0) }
    }

    @Test fun anExerciseCanBeLearntFromFiveReps() = all.forEach { ex ->
        for (shake in listOf(0.0, 0.006)) {
            val learner = Learner(ex.sideView); play(ex, 5, shake = shake) { t, b -> learner.frame(t, b) }
            assertEquals("${ex.id} $shake", 5, learner.reps())
            val lesson = learner.learn("Mine"); assertNull("${ex.id} $shake ${lesson.problem}", lesson.problem)
            val mine = Exercise.parse("mine", lesson.text!!)
            assertEquals("Mine", mine.name); assertNotNull(mine.poses)
            fun reps(n: Int, high: Double = 1.0, lean: Double = 0.0): List<RepResult> { val c = Coach(mine); var live = Live(); play(ex, n, high, lean, shake) { t, b -> live = c.frame(t, b) }; return live.reps }
            assertEquals("${ex.id} $shake ${lesson.text} ${reps(6)}", listOf(6, 6), reps(6).let { r -> listOf(r.size, r.count { it.good }) })
            assertTrue("${ex.id} $shake half reps ${lesson.text}", reps(4, high = at(ex, .6)).none { it.good })
            if (mine.rules.any { it.cue == "Don't swing your body" }) assertTrue("${ex.id} swing", reps(3, lean = -40.0).let { r -> r.isNotEmpty() && r.none { it.good } })
        }
    }

    @Test fun aLessonNeedsRealReps() {
        val curl = all.first { it.id == "dumbbell-bicep-curl" }
        fun lesson(use: (Learner) -> Unit) = Learner(true).also(use).learn("X")
        assertNotNull(lesson { }.problem); assertNull(lesson { }.text)
        assertNotNull("two reps", lesson { l -> play(curl, 2) { t, b -> l.frame(t, b) } }.problem)
        assertNotNull("standing still", lesson { l -> play(curl, 5, high = 0.0) { t, b -> l.frame(t, b) } }.problem)
        // One odd movement among good reps, such as putting a weight down, is left out.
        val l = Learner(true); var end = 0L
        play(curl, 4) { t, b -> l.frame(t, b); end = t }
        play(curl, 1, high = .6) { t, b -> l.frame(end + 90 + t, b) }
        assertEquals(4, l.learn("X").reps)
        l.forgetAfter(3000); assertNotNull(l.learn("X").problem)
    }

    @Test fun planMatchesTheCalendar() {
        val plan = Plan.parse(File(root, "plans/upper-body-pull.md").readText())
        assertEquals(listOf("lat-pulldown", "seated-cable-row", "face-pull", "dumbbell-bicep-curl", "hammer-curl"), plan.items.map { it.options.first() })
        assertEquals(listOf(4, 4, 3, 3, 3), plan.items.map { it.sets })
        assertEquals(3, plan.items.first().options.size)
        assertTrue(plan.items.flatMap { it.options }.all { id -> all.any { it.id == id } })
    }
}

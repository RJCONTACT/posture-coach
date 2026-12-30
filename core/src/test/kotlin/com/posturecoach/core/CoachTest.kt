package com.posturecoach.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

class CoachTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "exercises").isDirectory }
    private val all = File(root, "exercises").listFiles()!!.filter { it.extension == "md" }
        .map { Exercise.parse(it.nameWithoutExtension, it.readText()) }

    private fun body(p: Pose, vis: Double = 1.0): Body {
        val pts = MutableList(33) { p.head }
        listOf(p.shoulder, p.elbow, p.hand, p.hip, p.knee, p.foot).zip(listOf(11, 13, 15, 23, 25, 27))
            .forEach { (pair, i) -> pts[i] = pair[1]; pts[i + 1] = pair[0] }
        for (i in 29..32) pts[i] = pts[27 + (i + 1) % 2]
        val seen = MutableList(33) { vis }.also { for (i in it.indices) if (i % 2 == 1) it[i] = vis * 0.6 }
        return Body(pts.map { V(it.z, -it.y, 0.0) }, pts.map { V(it.x, -it.y, -it.z) }, seen)
    }

    /** How far through the figure's movement the arm reaches the given share of a full rep. */
    private fun at(ex: Exercise, share: Double): Double {
        val m = Motion.of(ex)
        return (0..200).map { it / 200.0 }.first { p ->
            val q = m.pose(p)
            val x = q.angles(setOf(ex.repMetric), ex.sideView).getValue(ex.repMetric)
            (x - ex.repFrom) / (ex.repTo - ex.repFrom) >= share
        }
    }

    /** Plays the figure's own movement into the coach at about 11 frames a second. */
    private fun run(ex: Exercise, reps: Int, low: Double = 0.0, high: Double = 1.0, lean: Double = 0.0, tail: Long = 0): Live {
        val coach = Coach(ex); val m = Motion.of(ex); var t = 0L; var live = Live()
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

    /** Checks every exercise and reports all that fail, not just the first. */
    private fun each(list: List<Exercise>, check: (Exercise) -> Unit) {
        val bad = list.mapNotNull { ex -> try { check(ex); null } catch (e: Throwable) { "${ex.id}: ${e.message?.take(220)}" } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun everyFileHasItsOwnAnimation() = all.forEach { assertTrue(it.id, it.poses != null || it.animation in Motion.names); assertTrue(it.id, it.group in GROUPS && it.equipment.isNotEmpty() && it.steps.size >= 3) }

    @Test fun everyExerciseHasASimilarOne() = all.forEach { e -> assertTrue("${e.id}: needs a Similar line that another exercise has too", e.similar.isNotEmpty() && all.any { it.id != e.id && it.similar == e.similar }) }

    @Test fun goodRepsAreCountedAndNotFlagged() = each(all) {
        val r = run(it, 5).reps
        assertEquals(it.id, 5, r.size)
        assertTrue("${it.id}: ${r.flatMap { x -> x.faults }}", r.all { x -> x.good })
    }

    /** A calf raise bends no joint that can be read, so its reps are counted but not judged on how far they went. */
    private val judged = all.filter { it.repMetric != Metric.HEIGHT }

    @Test fun halfPullsAreFlagged() = each(judged) {
        val r = run(it, 4, high = at(it, 0.65)).reps
        assertEquals(it.id, 4, r.size)
        assertTrue(it.id, r.all { x -> x.faults.any { f -> f.kind == Kind.SHORT_PULL } })
    }

    @Test fun halfReturnsAreFlagged() = each(all.filter { e -> e.rules.any { it.kind == Kind.SHORT_RETURN } }) {
        val r = run(it, 4, low = at(it, 0.38)).reps
        assertEquals(it.id, 4, r.size)
        assertEquals(it.id, 3, r.count { x -> x.faults.any { f -> f.kind == Kind.SHORT_RETURN } })
    }

    @Test fun swingingTheBackIsFlagged() = each(all.filter { e -> e.rules.any { it.part == Part.BACK && it.moves } }) {
        val r = run(it, 3, lean = -40.0).reps
        assertTrue("${it.id} $r", r.isNotEmpty() && r.all { x -> x.faults.any { f -> f.part == Part.BACK } })
    }

    @Test fun setEndsByItselfAfterAPause() {
        assertFalse(run(all.first(), 3, tail = 15_000).setDone)
        assertTrue(run(all.first(), 3, tail = 22_000).setDone)
    }

    /** A body seen by a camera that stands [turn] degrees round from the person's side; 90 is facing it. */
    private fun turnedBody(p: Pose, turn: Double): Body {
        val b = body(p); val a = turn * PI / 180
        fun round(v: V) = V(v.x * kotlin.math.cos(a) - v.z * kotlin.math.sin(a), v.y, v.x * kotlin.math.sin(a) + v.z * kotlin.math.cos(a))
        // In world points x is to the person's side and z is depth. From their side, depth is what the picture shows as x.
        val seen = b.world.map { round(V(-it.z, it.y, -it.x)) }
        return Body(seen.map { V(it.x, it.y, 0.0) }, seen, List(33) { 1.0 })
    }

    @Test fun rowsAreCountedWhenFacingThePhone() = each(all.filter { it.id in listOf("machine-row", "seated-cable-row") }) { ex ->
        for (turn in listOf(0.0, 15.0, 50.0, 70.0)) {
            val coach = Coach(ex); val m = Motion.of(ex); var t = 0L; var live = Live()
            // An arm that points at the phone is never read as quite straight.
            val bent = if (turn > 40) at(ex, .3) else 0.0
            for (i in 0..185) { val w = if (i !in 10..175) 0.0 else (1 - cos(2 * PI * (i - 10) / 33)) / 2; live = coach.frame(t, turnedBody(m.pose(bent + (1 - bent) * w), turn)); t += 90 }
            assertEquals("turned $turn", 5, live.reps.size); assertEquals("turned $turn", turn > 40, live.facing)
            assertTrue("turned $turn ${live.reps}", live.reps.all { it.good })
        }
    }

    @Test fun someoneStillMovingOrBrieflyAwayIsNotCutOff() {
        val ex = all.first { it.id == "seated-cable-row" }; val m = Motion.of(ex)
        val coach = Coach(ex); var t = 0L; var live = Live()
        fun feed(b: Body?, frames: Int) { repeat(frames) { live = coach.frame(t, b); t += 90 } }
        feed(body(m.pose(0.0)), 10); for (i in 0..33) feed(body(m.pose((1 - cos(2 * PI * i / 33)) / 2)), 1)
        assertEquals(1, live.reps.size)
        // Pulls that stop short are not counted here, but they do show that the set goes on.
        for (i in 0..330) { feed(body(m.pose((1 - cos(2 * PI * i / 33)) / 2 * at(ex, .33))), 1); assertFalse(live.setDone) }
        feed(null, 220); assertFalse("20 seconds out of view", live.setDone)
        feed(body(m.pose(0.0)), 170); assertFalse(live.setDone); feed(body(m.pose(0.0)), 70); assertTrue("still for more than 20 seconds", live.setDone)
        feed(body(m.pose(.4)), 3); feed(null, 350); assertTrue("gone for more than 30 seconds", live.setDone)
    }

    @Test fun aGrippingHandIsNotAPalm() {
        val m = Motion.of(all.first { it.id == "lat-pulldown" })
        fun hands(p: Double) = body(m.pose(p)).let { b -> val f = b.flat.toMutableList(); for (i in listOf(17, 19)) { f[i] = f[15]; f[i + 1] = f[16] }; Body(f, b.world, List(33) { 1.0 }) }
        fun stops(pose: (Int) -> Double, palm: (Int) -> Double): Boolean {
            val r = SignReader(); val h = Hold(Sign.OPEN_PALM)
            return (0..110).any { i -> val b = hands(pose(i)); h.see(i * 90L, r.read(i * 90L, b, mapOf(Side.LEFT to Guess(palm = palm(i)), Side.RIGHT to Guess()))) }
        }
        val pulling = { i: Int -> (1 - cos(2 * PI * i / 28)) / 2 }
        assertFalse("mistaken in one picture out of four", stops(pulling) { if (it % 4 == 0) .8 else 0.0 })
        assertFalse("mistaken all the time, but moving", stops(pulling) { .8 })
        assertFalse("mistaken now and then while hanging still", stops({ 0.0 }) { if (it % 4 == 0) .8 else 0.0 })
        assertTrue("a real palm, missed in every third picture", stops({ 0.0 }) { if (it % 3 == 0) 0.0 else .8 })
    }

    @Test fun hiddenBodyIsReportedNotJudged() {
        val ex = all.first { it.id == "dumbbell-bicep-curl" }
        val live = Coach(ex).frame(0, body(Motion.of("curl").pose(0.0), 0.2))
        assertFalse(live.seen); assertNotNull(live.missing); assertTrue(live.reps.isEmpty())
        assertFalse(Coach(ex).frame(0, null).seen)
    }

    @Test fun eachSideIsCountedOnItsOwn() {
        val ex = all.first { it.id == "one-arm-dumbbell-row" }
        assertTrue(ex.eachSide); assertEquals(7, all.count { it.eachSide })
        // The figure pulls with its right arm while the left one rests on the bench.
        fun reps(side: Side): Int {
            val coach = Coach(ex, side); val m = Motion.of(ex); var t = 0L; var live = Live()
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

    /** Someone doing [other] while the app expects [ex]. */
    private fun wrong(ex: Exercise, other: Exercise): Live {
        val c = Coach(ex, if (ex.eachSide) Side.RIGHT else null); val m = Motion.of(other); var live = Live()
        for (i in 0..180) live = c.frame(i * 90L, body(m.pose(if (i < 10) 0.0 else (1 - cos(2 * PI * (i - 10) / 33)) / 2)))
        return live
    }

    @Test fun anotherExerciseIsNotAGoodRep() {
        val pairs = all.flatMap { a -> all.filter { it.group != a.group }.map { a to it } }
        val seen = pairs.map { (a, b) -> Triple(a.id, b.id, wrong(a, b).reps) }
        val fooled = seen.filter { (_, _, r) -> r.any { it.good } }
        println("WRONG ${pairs.size} pairs, ${seen.count { it.third.isNotEmpty() }} counted something, ${fooled.size} fooled: ${fooled.joinToString { (a, b) -> "$a<$b" }}")
        assertTrue("${fooled.size} of ${pairs.size}", fooled.size < pairs.size * .06)
        val pushUp = wrong(all.first { it.id == "push-up" }, all.first { it.id == "dumbbell-bicep-curl" })
        assertTrue(pushUp.reps.isNotEmpty() && pushUp.reps.all { it.faults.single().cue == "That doesn't look like a Push-Up" })
    }

    @Test fun nonsenseIsNotAGoodRep() {
        // Every joint wanders on its own, as if someone were just messing about.
        val r = java.util.Random(7); var good = 0; var total = 0
        for (ex in all) for (round in 0..3) {
            val f = List(12) { .15 + r.nextDouble() * .5 to r.nextDouble() * 6.3 }; val c = Coach(ex, if (ex.eachSide) Side.RIGHT else null); var live = Live()
            for (i in 0..500) {
                fun w(k: Int, size: Double) = size * kotlin.math.sin(2 * PI * f[k].first * i * .09 + f[k].second)
                val k = Key(V(w(0, .1), .75 + w(1, .2), w(2, .15)), w(3, 45.0), V(.25 + w(4, .3), 1.2 + w(5, .5), w(6, .5)), V(.4, w(7, 1.0), w(8, 1.0)), V(.15, .06 + abs(w(9, .25)), w(10, .35)))
                live = c.frame(i * 90L, body(Motion(k, k, Prop.NONE).pose(0.0)))
            }
            good += live.reps.count { it.good }; total += live.reps.size
        }
        println("NONSENSE ${all.size * 3} minutes, $total movements counted, $good called good")
        assertTrue("$good good reps", good < total * .1)
    }

    /** Plays reps of a known movement, as [run] does, but hands the frames to [use]. */
    private fun play(ex: Exercise, reps: Int, high: Double = 1.0, lean: Double = 0.0, shake: Double = 0.0, use: (Long, Body) -> Unit) {
        val m = Motion.of(ex); var t = 0L; val noise = java.util.Random(3)
        fun feed(p: Double, l: Double) {
            val b = body(m.pose(p, l)); fun jog(v: V) = V(v.x + noise.nextGaussian() * shake, v.y + noise.nextGaussian() * shake, v.z + noise.nextGaussian() * shake)
            use(t, if (shake == 0.0) b else Body(b.flat.map { jog(it) }, b.world.map { jog(it) }, b.visibility)); t += 90
        }
        repeat(14) { feed(0.0, 0.0) }
        repeat(reps) { for (i in 0..33) { val w = (1 - cos(2 * PI * i / 33)) / 2; feed(high * w, lean * w) }; repeat(3) { feed(0.0, 0.0) } }
        repeat(6) { feed(0.0, 0.0) }
    }

    @Test fun anExerciseCanBeLearntFromFiveReps() = all.filter { it.poses == null }.forEach { ex ->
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

    /** What a gym does to a squat: a rack hides the legs, the tracker guesses, and the body flips over at the bottom. */
    private fun gym(b: Body, noise: java.util.Random, deep: Boolean): Body {
        val f = b.flat.toMutableList(); val v = b.visibility.toMutableList()
        for (i in 25..32) { f[i] = V(f[i].x + noise.nextGaussian() * .12, f[i].y + noise.nextGaussian() * .12, 0.0); v[i] = .3 + noise.nextDouble() * .5 }
        if (deep) { val lift = f[11].y - f[23].y; for (i in listOf(23, 24)) f[i] = V(f[i].x, f[i].y + lift * 1.6, 0.0) }
        return Body(f, b.world, v)
    }

    @Test fun squatsAreCountedWhenARackHidesTheLegs() = each(all.filter { it.travel?.part == "shoulders" && it.travel?.down == true }) { ex ->
        val c = Coach(ex); val m = Motion.of(ex); val noise = java.util.Random(5); var t = 0L; var live = Live()
        for (i in 0..370) { val w = if (i !in 20..349) 0.0 else (1 - cos(2 * PI * (i - 20) / 33)) / 2; live = c.frame(t, gym(body(m.pose(w)), noise, w > .9)); t += 90 }
        assertEquals(10, live.reps.size)
    }

    @Test fun movingThePhoneIsNotARep() {
        val ex = all.first { it.id == "barbell-back-squat" }; val m = Motion.of(ex)
        fun reps(tell: Boolean): Int {
            val c = Coach(ex); var live = Live()
            for (i in 0..60) {
                // The whole picture goes up and down as the phone is lifted and put back.
                val y = if (i in 20..45) kotlin.math.sin(PI * (i - 20) / 25) * .5 else 0.0
                val b = body(m.pose(0.0)); if (tell && y > 0) c.phoneMoved()
                live = c.frame(i * 90L, Body(b.flat.map { V(it.x, it.y + y, 0.0) }, b.world, b.visibility))
            }
            return live.reps.size
        }
        assertEquals(1, reps(false)); assertEquals(0, reps(true))
    }

    @Test fun aPhoneOnItsSideSeesTheSame() = each(all.filter { it.id in listOf("glute-bridge", "bodyweight-squat", "seated-cable-row", "standing-calf-raise") }) { ex ->
        for (roll in listOf(-90.0, 90.0, 20.0)) {
            val c = Coach(ex); val m = Motion.of(ex); var live = Live()
            for (i in 0..185) { val w = if (i !in 10..175) 0.0 else (1 - cos(2 * PI * (i - 10) / 33)) / 2; live = c.frame(i * 90L, body(m.pose(w)).upright(-roll).upright(roll)) }
            assertEquals(5, live.reps.size); assertTrue("$roll ${live.reps}", live.reps.all { it.good })
        }
        val b = Body(List(33) { V(-1.0, 0.0, 0.0) }, List(33) { V(-1.0, 0.0, 0.0) }, List(33) { 1.0 }).upright(90.0).flat[0]
        assertEquals("a head on the left goes to the top", 0.0, b.x, 1e-9); assertEquals(-1.0, b.y, 1e-9)
    }

    @Test fun walkingAboutIsNotACalfRaise() {
        val ex = all.first { it.id == "standing-calf-raise" }; val c = Coach(ex); var live = Live()
        for (i in 0..200) { val b = body(Motion.of(ex).pose(0.0)); val x = i * .04; val y = .02 * kotlin.math.sin(i * .9); live = c.frame(i * 90L, Body(b.flat.map { V(it.x + x, it.y + y, 0.0) }, b.world, b.visibility)) }
        assertEquals(0, live.reps.size)
    }

    @Test fun numbersAreSpokenAsWords() {
        assertEquals("twenty-four", Spoken.text("24")); assertEquals("ten. Target reached.", Spoken.text("10. Target reached."))
        assertEquals("Set done. one reps. Rest for seventy-five seconds.", Spoken.text("Set done. 1 reps. Rest for 75 seconds."))
        assertEquals("one hundred and five", Spoken.text("105")); assertEquals("forty", Spoken.text("40")); assertEquals("22.5 kg", Spoken.text("22.5 kg"))
    }

    private companion object { val GROUPS = listOf("legs", "chest", "back", "shoulders", "arms", "core") }
}

package com.posturecoach.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** [text] is an ordinary exercise file, or null with a [problem] to show. */
class Lesson(val text: String?, val reps: Int, val problem: String?)

/**
 * Learns a new exercise from a few good reps: which joint makes the rep, how far it goes, and what stays still.
 * It keeps body points for one lesson only, never pictures.
 */
class Learner(private val sideView: Boolean) {
    private class Frame(val t: Long, val body: Body)
    private class Cycle(val from: Int, val to: Int, val peak: Double)
    /** The rep as one angle over time. [at] holds frame numbers, because hidden frames are skipped. */
    private class Track(val metric: Metric, val at: List<Int>, val v: List<Double>, val rest: Double, val end: Double, val cycles: List<Cycle>)

    private val frames = mutableListOf<Frame>()

    fun frame(t: Long, body: Body?) { if (body != null && frames.size < MAX_FRAMES) frames += Frame(t, body) }
    /** Drops what came after [t], such as the hand going up to finish. */
    fun forgetAfter(t: Long) { frames.removeAll { it.t > t } }
    /** Matching reps so far. */
    fun reps() = best()?.cycles?.size ?: 0

    private fun sides(): List<Int> = if (!sideView) listOf(0, 1) else
        listOf((0..1).maxByOrNull { o -> frames.sumOf { f -> listOf(11, 13, 15, 23).sumOf { f.body.visibility[it + o] } } }!!)

    private fun series(m: Metric, sides: List<Int>): Pair<List<Int>, List<Double>>? {
        val at = frames.indices.filter { i -> points(m).all { p -> sides.all { frames[i].body.visibility[p + it] >= .5 } } }
        if (at.size < 20 || at.size < frames.size * .8) return null
        var last: Double? = null
        return at to at.map { i ->
            val pts = frames[i].body.let { if (sideView) it.flat else it.world }
            val each = sides.map { value(if (m == Metric.ARM_GAP) Metric.RAISE else m, pts, it) }
            val now = if (m == Metric.ARM_GAP) abs(each.first() - each.last()) else each.average()
            (last?.let { it + .6 * (now - it) } ?: now).also { last = it }
        }
    }

    private fun median(x: List<Double>) = x.sorted()[x.size / 2]

    private fun track(m: Metric, sides: List<Int>): Track? {
        val (at, v) = series(m, sides) ?: return null
        val sorted = v.sorted(); val lo = sorted[v.size / 20]; val hi = sorted[v.size - 1 - v.size / 20]
        if (hi - lo < 25) return null
        // A lesson begins in the starting position, so the first still moment shows which end that is.
        val still = v.windowed(6).firstOrNull { it.max() - it.min() < 5 }?.average() ?: v.first()
        val rest = if (abs(still - lo) <= abs(still - hi)) lo else hi; val end = lo + hi - rest
        val found = mutableListOf<Cycle>(); var low = 0; var top = 0.0; var moving = false
        v.forEachIndexed { i, x ->
            val p = (x - rest) / (end - rest)
            if (moving) {
                top = max(top, p)
                if (p < .2) { if (frames[at[i]].t - frames[at[low]].t >= 600) found += Cycle(low, i, top); moving = false; low = i }
            } else if (p > .35) { moving = true; top = p } else if (p < .2) low = i
        }
        if (found.size < 2) return null
        val usual = median(found.map { it.peak })
        return Track(m, at, v, rest, rest + (end - rest) * usual, found.filter { abs(it.peak - usual) <= .25 })
    }

    private fun best(): Track? {
        if (frames.size < 20) return null
        val sides = sides()
        val all = listOf(Metric.KNEE, Metric.ELBOW, Metric.UPPER_ARM, Metric.RAISE, Metric.HIP, Metric.LEAN).mapNotNull { track(it, sides) }
        // The joint that travels furthest makes the rep. Elbows and knees win close calls, as they read most clearly.
        return all.maxByOrNull { abs(it.end - it.rest) * if (it.metric == Metric.KNEE || it.metric == Metric.ELBOW) 1.15 else 1.0 }
    }

    fun learn(name: String): Lesson {
        val tr = best()
        val n = tr?.cycles?.size ?: 0
        if (frames.size < 20 || Metric.entries.none { series(it, sides()) != null }) return Lesson(null, n, "I couldn't see enough of your body. Step back and try again.")
        if (tr == null || n < 3) return Lesson(null, n, "I couldn't find 3 matching reps. Start still, then do slow, full reps.")
        val sides = sides(); val rep = tr.metric; val travel = tr.end - tr.rest
        val from = tr.rest + travel * .05; var to = tr.rest + travel * .88

        class Check(val part: Part, val what: String, var limit: Double, val cue: String)
        val checks = mutableListOf<Check>()
        /** The most an angle strayed from where each rep began. */
        fun stray(m: Metric): Double? {
            val (at, v) = series(m, sides) ?: return null
            return tr.cycles.maxOf { c ->
                val inside = at.indices.filter { at[it] in tr.at[c.from]..tr.at[c.to] }
                if (inside.isEmpty()) return null
                inside.maxOf { abs(v[it] - v[inside.first()]) }
            }
        }
        fun still(m: Metric, part: Part, cue: String, most: Double = 14.0) { if (m != rep) stray(m)?.let { if (it <= most) checks += Check(part, "${m.label} moves over", max(it * 1.5, 6.0) + 8, cue) } }
        if (rep != Metric.LEAN && rep != Metric.HIP) {
            val moved = stray(Metric.LEAN)
            if (moved != null && moved <= 14) still(Metric.LEAN, Part.BACK, "Don't swing your body")
            else if (moved != null) checks += Check(Part.BACK, "lean over", series(Metric.LEAN, sides)!!.second.max() + 12, "Don't lean so far")
        }
        if (rep == Metric.ELBOW) still(Metric.UPPER_ARM, Part.ARMS, "Keep your upper arms still")
        if (rep == Metric.RAISE || rep == Metric.UPPER_ARM) still(Metric.ELBOW, Part.ARMS, "Keep your elbows at the same angle")
        if (!sideView && rep in listOf(Metric.ELBOW, Metric.RAISE, Metric.UPPER_ARM)) series(Metric.ARM_GAP, sides)?.let { checks += Check(Part.ARMS, "arm gap over", it.second.max() + 12, "Keep both arms level") }

        val works = when (rep) { Metric.KNEE -> "legs"; Metric.HIP, Metric.LEAN -> "back, legs"; Metric.ELBOW -> "arms"; else -> "shoulders, arms" }
        val main = when (rep) { Metric.KNEE, Metric.HIP -> "legs"; Metric.LEAN -> "back"; else -> "arms" }
        val poses = listOf(tr.rest to tr.cycles.map { it.from }, tr.end to tr.cycles.map { c -> (c.from..c.to).minByOrNull { abs(tr.v[it] - tr.end) }!! })
            .map { (_, ids) -> look(ids.map { frames[tr.at[it]].body }, sides) }
        // Feet that stay on the floor keep the figure from sliding about.
        val a = poses[0]; val b = poses[1].let { k -> val d = a.foot - k.foot; Key(k.hip + d, k.lean, k.hand + d, k.hint, a.foot) }
        var back = true
        fun file() = buildString {
            appendLine("# $name"); appendLine("Works: $works"); appendLine("Camera: ${if (sideView) "side" else "front"}")
            appendLine("Animation: own"); appendLine("Start pose: $a"); appendLine("End pose: $b"); appendLine()
            appendLine("1. Start still, then move slowly through the full range you taught."); appendLine()
            appendLine("## Rep"); appendLine("${rep.label} ${from.roundToInt()} to ${to.roundToInt()}"); appendLine()
            appendLine("## Watch for")
            checks.forEach { appendLine("- ${it.part.name.lowercase()}: ${it.what} ${it.limit.roundToInt()} | ${it.cue}") }
            appendLine("- $main: short pull | Use your full range"); if (back) appendLine("- $main: short return | Go all the way back")
        }

        // The reps just shown are good by definition, so the new file must count and pass every one of them.
        val first = frames[tr.at[tr.cycles.first().from]].t - 700; val last = frames[tr.at[tr.cycles.last().to]].t + 300
        val shown = frames.filter { it.t in first..last }
        repeat(12) {
            val text = file(); val coach = Coach(Exercise.parse("new", text)); var live = Live()
            shown.forEach { live = coach.frame(it.t, it.body) }
            val faults = live.reps.flatMap { it.faults }.toSet()
            if (live.reps.size >= n && faults.isEmpty()) return Lesson(text, n, null)
            faults.forEach { f -> when (f.kind) {
                Kind.SHORT_PULL -> to -= travel * .04
                Kind.SHORT_RETURN -> back = false
                Kind.OTHER -> Unit
                Kind.CHECK -> checks.firstOrNull { it.cue == f.cue }?.let { it.limit += 6; if (it.limit > 50 && "moves" in it.what) checks -= it }
            } }
            if (faults.isEmpty()) to -= travel * .04
        }
        return Lesson(null, n, "Those reps were too different from each other. Try again, slowly.")
    }

    /** The typical pose in [bodies], turned to face forward and fitted to the figure's proportions. */
    private fun look(bodies: List<Body>, sides: List<Int>): Key {
        class One(val lean: Double, val arm: V, val bend: V, val leg: V)
        fun mid(x: List<V>) = V(median(x.map { it.x }), median(x.map { it.y }), median(x.map { it.z }))
        val seen = bodies.flatMap { b ->
            val p = b.world.map { V(it.x, -it.y, -it.z) }
            val across = (p[11] - p[12]) + (p[23] - p[24]); val left = V(across.x, 0.0, across.z).unit(); val ahead = V(-left.z, 0.0, left.x)
            fun turn(v: V) = V(v dot left, v.y, v dot ahead)
            sides.map { s ->
                val out = 1.0 - 2 * s   // left and right arms are drawn as mirror images
                fun own(v: V) = turn(v).let { V(it.x * out, it.y, it.z) }
                val torso = turn((p[11] + p[12]) * .5 - (p[23] + p[24]) * .5)
                val upper = own(p[13 + s] - p[11 + s]); val lower = own(p[15 + s] - p[13 + s]); val reach = upper + lower
                val thigh = own(p[25 + s] - p[23 + s]); val shin = own(p[27 + s] - p[25 + s])
                val line = reach.unit()
                One(degrees(atan2(torso.z, torso.y)), reach * (.57 / max(upper.len + lower.len, .1)), upper - line * (upper dot line), (thigh + shin) * (.86 / max(thigh.len + shin.len, .1)))
            }
        }
        val lean = median(seen.map { it.lean }); val arm = mid(seen.map { it.arm }); val leg = mid(seen.map { it.leg }); val bend = mid(seen.map { it.bend })
        val hip = V(0.0, .06 + max(-leg.y, .2), 0.0); val r = radians(lean)
        val chest = hip + V(0.0, cos(r), sin(r)) * .5
        return Key(hip, lean, chest + V(.19 + arm.x, arm.y, arm.z), if (bend.len > .03) bend.unit() else V(.2, -.6, -.8), V(max(.1 + leg.x, .05), .06, leg.z))
    }

    private companion object { const val MAX_FRAMES = 1500 }
}

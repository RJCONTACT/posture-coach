package com.posturecoach.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class V(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: V) = V(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V) = V(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = V(x * k, y * k, z * k)
    infix fun dot(o: V) = x * o.x + y * o.y + z * o.z
    val len get() = sqrt(this dot this)
    fun unit() = if (len < 1e-9) V(0.0, 0.0, 0.0) else this * (1 / len)
}

// Written out rather than taken from Java, so the same code also runs in a browser.
internal fun degrees(radians: Double) = radians * 180 / PI
internal fun radians(degrees: Double) = degrees * PI / 180

fun angle(a: V, b: V) = degrees(acos((a.unit() dot b.unit()).coerceIn(-1.0, 1.0)))

/** MediaPipe's 33 body points, y pointing down. [flat] is the picture plane, [world] is estimated 3D. */
class Body(val flat: List<V>, val world: List<V>, val visibility: List<Double>)

data class RepResult(val faults: List<Rule>) { val good get() = faults.isEmpty() }

data class Live(
    val seen: Boolean = false, val missing: String? = null,
    val reps: List<RepResult> = emptyList(), val fault: Rule? = null, val setDone: Boolean = false,
    /** True when the exercise is best seen from the side but the person faces the phone. Reps count, arm range isn't judged. */
    val facing: Boolean = false,
)

/**
 * Watches one set: counts reps and says which body part is off. Keeps angles only, never pictures.
 * Give a [side] to follow just that arm or leg.
 */
class Coach(private val ex: Exercise, private val side: Side? = null) {
    private enum class State { WAIT, REST, MOVING }

    private var state = State.WAIT
    private var restSince = -1L
    private var repStart = 0L
    private var peak = 0.0
    private var valley = 1.0
    private var restLow = 1.0
    private var torso: V? = null       // direction from hips to shoulders, smoothed
    private var torsoAtRest: V? = null
    private val smooth = mutableMapOf<Metric, Double>()
    private var baseline = mapOf<Metric, Double>()
    private val since = mutableMapOf<Rule, Long>()
    private val repFaults = linkedSetOf<Rule>()
    private val reps = mutableListOf<RepResult>()
    private var shown: Rule? = null
    private var shownUntil = 0L
    private var lastFrame = -1L
    private var lastSeen = -1L
    private var idle = 0L        // how long the person has been in view without moving through the exercise
    private var away = 0L        // how long they have been out of view
    private var idleAt = 0.0     // where in the movement they were when they last moved
    private var facing = false
    private var wide = -1.0      // distance between the shoulders in the picture, compared with the torso
    private var leftSide = true

    // Which angles tell this exercise from another one, and what the figure shows for them at the start and end of a rep.
    // Wide limits: this is to spot a different movement, not to judge form.
    // Arms are hard to read on someone lying down, so there only the lying down itself counts.
    private val lying = Motion.of(ex).pose(0.0).angles(setOf(Metric.LEAN), ex.sideView).getValue(Metric.LEAN) > 70
    private val telling = when (ex.group) { "" -> emptySet(); "legs", "core" -> setOf(Metric.LEAN, Metric.HIP, Metric.KNEE); else -> if (lying) setOf(Metric.LEAN) else setOf(Metric.LEAN, Metric.ELBOW, Metric.RAISE) } - ex.repMetric
    private val looks = if (telling.isEmpty()) emptyList() else Motion.of(ex).let { m -> listOf(0.0, 1.0).map { p -> m.pose(p).angles(telling, ex.sideView) } }
    private var atPeak = mapOf<Metric, Double>()
    private val odd = Rule(Part.HEAD, "That doesn't look like ${if (ex.name.first() in "AEIOU") "an" else "a"} ${ex.name}", Kind.OTHER)

    private val metrics = (ex.rules.mapNotNull { it.metric } + ex.repMetric).toSet()

    fun frame(t: Long, body: Body?): Live {
        val passed = if (lastFrame >= 0) min(t - lastFrame, 500) else 0
        lastFrame = t
        val (values, missing) = if (body == null) null to null else measure(body)
        if (values == null) {
            away += passed
            if (t - lastSeen > 1500) { state = State.WAIT; restSince = -1; smooth.clear(); torso = null; since.clear(); repFaults.clear() }
        } else {
            lastSeen = t; away = 0; idle += passed
            smooth.keys.retainAll(values.keys)
            values.forEach { (m, v) -> smooth[m] = smooth[m]?.let { it + 0.6 * (v - it) } ?: v }
            step(t)
        }
        if (t > shownUntil) shown = null
        return Live(values != null, missing, reps.toList(), shown, reps.isNotEmpty() && state != State.MOVING && (idle > IDLE_MS || away > AWAY_MS), facing)
    }

    private fun step(t: Long) {
        val p = (smooth.getValue(ex.repMetric) - ex.repFrom) / (ex.repTo - ex.repFrom)
        // Someone who is still moving hasn't finished, even when their reps can't be counted.
        if (abs(p - idleAt) > MOVED) { idleAt = p; idle = 0 }
        // Facing the phone, a straight arm points at it and never looks quite straight.
        val rest = if (facing) REST_FACING else REST; val start = if (facing) START_FACING else START
        when (state) {
            State.WAIT -> if (p < rest) {
                if (restSince < 0) restSince = t
                if (t - restSince >= if (facing) 150 else 400) { state = State.REST; restLow = 1.0 }
            } else restSince = -1
            State.REST -> {
                // Compare with the stillest point, not with a body already moving into the rep.
                if (p <= restLow + 0.03) { restLow = min(restLow, p); remember() }
                if (p > start) begin(t, p)
            }
            State.MOVING -> {
                if (p >= peak) { peak = p; valley = p; atPeak = smooth.toMap() }
                valley = min(valley, p)
                check(t, p)
                if (p < rest) { finish(t, null); state = State.REST; restLow = 1.0 }
                else if (peak >= FULL && valley < 0.55 && p > valley + 0.25) {
                    finish(t, Kind.SHORT_RETURN); begin(t, p)
                }
            }
        }
    }

    private fun begin(t: Long, p: Double) {
        state = State.MOVING; repStart = t; peak = p; valley = p; atPeak = smooth.toMap(); repFaults.clear(); since.clear(); idle = 0
        if (baseline.isEmpty()) remember()
    }

    private fun remember() { baseline = smooth.toMap(); torsoAtRest = torso }

    private fun check(t: Long, p: Double) {
        for (r in ex.rules) {
            val m = r.metric ?: continue
            val from = torsoAtRest; val now = torso
            // Direction, not tilt: swinging from leaning forward to leaning back is a big movement.
            val v = if (r.moves && m == Metric.LEAN && from != null && now != null) angle(from, now)
                else if (r.moves) abs(smooth.getValue(m) - baseline.getValue(m)) else smooth.getValue(m)
            val wrong = (if (r.over) v > r.limit else v < r.limit) && (!r.atEnd || p >= 0.8)
            if (!wrong) { since.remove(r); continue }
            if (t - since.getOrPut(r) { t } >= 250) { repFaults += r; show(r, t) }
        }
    }

    private fun finish(t: Long, short: Kind?) {
        idle = 0
        if (t - repStart < 600) return
        // A half rep is already wrong, so only its start says anything about which exercise it is.
        val strange = !facing && looks.withIndex().any { (i, look) -> (i == 0 || peak >= FULL) && (if (i == 0) baseline else atPeak).any { (m, v) -> look[m]?.let { abs(it - v) > STRANGE } == true } }
        if (strange) { repFaults.clear(); repFaults += odd; show(odd, t); reps += RepResult(listOf(odd)); return }
        val kind = if (facing) null else short ?: if (peak < FULL) Kind.SHORT_PULL else null
        if (kind != null) (ex.rules.firstOrNull { it.kind == kind }
            ?: if (kind == Kind.SHORT_PULL) Rule(Part.ARMS, "Use the full movement", kind) else null
        )?.let { repFaults += it; show(it, t) }
        reps += RepResult(repFaults.toList())
    }

    /** Seen from the side, the shoulders are nearly behind each other. A picture of an arm pointing at the phone says nothing about its angle. */
    private fun turned(b: Body) {
        val p = b.flat; val body = ((p[11] + p[12] - p[23] - p[24]) * .5).len
        if (body < 1e-6 || listOf(11, 12, 23, 24).any { b.visibility[it] < .5 }) return
        val seen = abs(p[11].x - p[12].x) / body
        // Averaged over a second or so, because one odd picture must not interrupt a rep.
        wide = if (wide < 0) seen else wide + .1 * (seen - wide)
        val now = if (facing) wide > .35 else wide > .5
        if (now != facing) { facing = now; smooth.clear(); torso = null; torsoAtRest = null; baseline = emptyMap(); since.clear(); if (state == State.MOVING) repFaults.clear(); state = State.WAIT; restSince = -1 }
    }

    private fun show(r: Rule, t: Long) { shown = r; shownUntil = max(shownUntil, t + 1800) }

    private fun measure(b: Body): Pair<Map<Metric, Double>?, String?> {
        if (ex.sideView) turned(b)
        val pts = if (ex.sideView && !facing) b.flat else b.world
        val sides = if (side != null) listOf(side.ordinal) else if (ex.sideView) {
            fun score(o: Int) = listOf(11, 13, 15, 23).sumOf { b.visibility[it + o] }
            val diff = score(0) - score(1)
            if (diff > 0.4) leftSide = true else if (diff < -0.4) leftSide = false
            listOf(if (leftSide) 0 else 1)
        } else listOf(0, 1)
        val need = metrics.flatMap { points(it) }.toSet()
        val hidden = need.filter { n -> sides.any { b.visibility[n + it] < 0.5 } }
        if (hidden.isNotEmpty()) return null to hidden.map { NAMES.getValue(it) }.distinct().joinToString(" and ")
        val lean = sides.map { (pts[11 + it] - pts[23 + it]).unit() }.reduce { a, b -> a + b }.unit()
        if (Metric.LEAN in metrics) torso = torso?.let { it + (lean - it) * 0.6 } ?: lean
        val clear = telling.filter { m -> points(m).all { n -> sides.all { b.visibility[n + it] >= 0.5 } } }
        return (metrics + clear).associateWith { m ->
            val each = sides.map { value(if (m == Metric.ARM_GAP) Metric.RAISE else m, pts, it) }
            if (m == Metric.ARM_GAP) abs(each.first() - each.last()) else each.average()
        } to null
    }

    companion object {
        private const val REST = 0.2
        private const val START = 0.35
        private const val FULL = 0.85
        private const val STRANGE = 55.0
        private const val REST_FACING = 0.35
        private const val START_FACING = 0.5
        private const val MOVED = 0.25
        const val IDLE_MS = 10_000L
        /** Long enough to fetch other weights or to let someone walk past. */
        const val AWAY_MS = 30_000L
        private val NAMES = mapOf(11 to "shoulders", 13 to "elbows", 15 to "hands", 23 to "hips", 25 to "knees", 27 to "feet")
    }
}

/** The angles a camera would read from this pose, on the figure's working side. */
internal fun Pose.angles(which: Set<Metric>, sideView: Boolean): Map<Metric, Double> {
    val pts = MutableList(33) { V(0.0, 0.0, 0.0) }
    listOf(shoulder, elbow, hand, hip, knee, foot).zip(listOf(11, 13, 15, 23, 25, 27)).forEach { (pair, i) ->
        for (s in 0..1) pts[i + s] = pair[s].let { if (sideView) V(it.z, -it.y, 0.0) else V(it.x, -it.y, -it.z) }
    }
    return which.associateWith { value(it, pts, 0) }
}

/** The body points an angle needs, for the left side; the right side is one higher. */
internal fun points(m: Metric) = when (m) {
    Metric.ELBOW -> listOf(11, 13, 15)
    Metric.UPPER_ARM -> listOf(11, 13, 23)
    Metric.RAISE, Metric.ARM_GAP -> listOf(11, 13)
    Metric.LEAN -> listOf(11, 23)
    Metric.HIP -> listOf(11, 23, 25)
    Metric.KNEE -> listOf(23, 25, 27)
}

internal fun value(m: Metric, p: List<V>, s: Int): Double {
    fun at(i: Int) = p[i + s]
    fun joint(a: Int, b: Int, c: Int) = angle(at(a) - at(b), at(c) - at(b))
    return when (m) {
        Metric.ELBOW -> joint(11, 13, 15)
        Metric.UPPER_ARM -> joint(13, 11, 23)
        Metric.RAISE, Metric.ARM_GAP -> angle(at(13) - at(11), V(0.0, 1.0, 0.0))
        Metric.LEAN -> angle(at(11) - at(23), V(0.0, -1.0, 0.0))
        Metric.HIP -> joint(11, 23, 25)
        Metric.KNEE -> joint(23, 25, 27)
    }
}

package com.posturecoach.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Finds reps in how high a part of the body is in the picture. It needs no joint angles, so it keeps working
 * when a machine, a bar or a bad angle hides the legs. Lengths are compared with the person's own torso.
 */
internal class Height(private val travel: Travel) {
    /** SMALL is less than a rep should be, so only a joint that bent as well can make it one. */
    enum class End { REP, SMALL }

    var moving = false; private set
    var began = 0L; private set
    /** Whether this picture is the stillest point so far, or the far end of a rep. */
    var atRest = false; private set
    var atTop = false; private set
    /** Whether the person moved enough to show that the set goes on. */
    var active = false; private set

    private var at: Double? = null
    private var lastAt = 0L
    private var low = 0.0; private var lowAt = 0L
    private var from = 0.0; private var top = 0.0; private var back = 0.0; private var halfway = -1L
    private var idleAt: Double? = null
    private val torsos = ArrayDeque<Double>(); private var torsoAt = -1L
    private val sizes = ArrayDeque<Double>()
    // How far the hips wandered during a rep. Someone in a machine stays put, and nobody squats sideways.
    private var hipX = Range(); private var hipY = Range(); private var hips: V? = null

    private class Range { var lo = Double.MAX_VALUE; var hi = -Double.MAX_VALUE; fun add(v: Double) { lo = min(lo, v); hi = max(hi, v) }; val size get() = hi - lo }

    fun startOver() { moving = false; at = null; idleAt = null }
    fun forget() { startOver(); torsos.clear(); sizes.clear() }

    /** The first body point that has to be seen but isn't. */
    fun hidden(b: Body): Int? = listOf(11, 23).firstOrNull { b.visibility[it] < .5 && b.visibility[it + 1] < .5 }

    /** [bentAgain] is true when a joint shows that the next rep has begun, though this one went back less than half way. */
    fun see(t: Long, b: Body, bentAgain: Boolean = false): End? {
        fun mid(i: Int) = (b.flat[i] + b.flat[i + 1]) * .5
        val hip = mid(23)
        if (torsoAt < 0 || t - torsoAt >= 80) { torsos += (mid(11) - hip).copy(z = 0.0).len; torsoAt = t; if (torsos.size > 60) torsos.removeFirst() }
        // Not the average: a body that bends or is half hidden looks shorter than it is, hardly ever longer.
        val torso = max(torsos.sorted()[(torsos.size * .7).toInt().coerceAtMost(torsos.size - 1)], 1e-6)
        val y = when (travel.part) { "shoulders" -> mid(11).y; "hips" -> hip.y; "knees" -> mid(25).y; else -> feet(b) } * (if (travel.down) 1 else -1)
        val before = at
        // The same smoothing whether the phone sees 12 pictures a second or a laptop 30.
        // Feet behind a pad jump about the most.
        val share = 1 - (if (travel.part == "feet") .8 else .6).pow((t - lastAt).coerceIn(1, 500) / 85.0)
        val now = if (before == null) y else before + share * (y - before)
        at = now; lastAt = t; atRest = false; atTop = false; active = false
        hips = hips?.takeIf { before != null }?.let { it + (hip - it) * share } ?: hip
        if (before == null) { rest(now, t); idleAt = now }
        if (kotlin.math.abs(now - idleAt!!) > travel.least * torso * .7) { idleAt = now; active = true }
        if (!moving) {
            // Someone can stand still for a while before a rep, so it begins at the last still point, not at the very lowest.
            if (now <= low) rest(now, t) else { low += .004 * (now - low); if (now - low < travel.least * torso * .25) still(t) }
            hipX.add(hips!!.x); hipY.add(hips!!.y)
            // Once a few reps are known, something much smaller than those is not one.
            val usual = if (sizes.size < 2) 0.0 else sizes.toList().takeLast(6).sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }
            if (now - low > max(travel.least * SMALL, min(usual * .5, 1.0)) * torso) { moving = true; began = lowAt; from = low; top = now; back = now; halfway = -1; atTop = true }
            return null
        }
        hipX.add(hips!!.x); hipY.add(hips!!.y)
        if (now >= top) { top = now; back = now; halfway = -1; atTop = true }
        back = min(back, now)
        val size = top - from
        val down = top - now
        if (halfway < 0 && down > size * .5) halfway = t
        val turned = halfway >= 0 && now - back > size * .15 || bentAgain
        if (!turned && halfway < 0 || !(turned || down > size * .85 || t - halfway > 600)) { if (t - began > LONGEST) { moving = false; rest(now, t) }; return null }
        val lasted = t - began; val stayed = if (travel.part in listOf("feet", "knees")) max(hipX.size, hipY.size) < .7 * torso else hipX.size < 2 * torso
        val tall = size / torso
        moving = false; rest(if (turned) back else now, t)
        if (lasted !in SHORTEST..LONGEST || !stayed || tall > (if (travel.part == "shoulders" && !travel.down) .45 else 3.0)) return null
        if (tall >= travel.least) sizes += tall; if (sizes.size > 6) sizes.removeFirst()
        return if (tall < travel.least) End.SMALL else End.REP
    }

    private fun rest(now: Double, t: Long) { low = now; atRest = true; still(t) }
    private fun still(t: Long) { lowAt = t; hipX = Range(); hipY = Range() }

    /** Ankles, heels and toes together, as one of them alone jumps about behind a pad. Points that aren't filled in are left out. */
    private fun feet(b: Body) = listOf(27, 28, 29, 30, 31, 32).map { b.flat[it].y }.average()

    private companion object { const val SMALL = .27; const val SHORTEST = 600L; const val LONGEST = 10_000L }
}

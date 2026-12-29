package com.posturecoach.core

import kotlin.math.max

/** Hand signs the app listens to. Something else has to recognise them in the picture. */
enum class Sign { THUMB_UP, OPEN_PALM }

/** A square part of the picture around one [hand], in the same units as [Body.flat]. */
data class Area(val x: Double, val y: Double, val size: Double, val hand: Side = Side.LEFT)

/**
 * Where to look for a hand sign: around each visible hand that isn't hanging down.
 * Someone leaning towards the phone holds a thumbs up at about hip height, so that still counts.
 * A whole picture is no use for this, because from 3 metres away a hand is only about 30 dots tall.
 */
fun handAreas(b: Body): List<Area> {
    val p = b.flat; val half = halfMetre(b); val hips = (p[23].y + p[24].y) / 2
    return Side.entries.filter { b.visibility[15 + it.ordinal] >= .5 && p[15 + it.ordinal].y < hips + half * .1 }.map {
        val hand = handAt(b, it); val size = half * .85
        Area(hand.x - size / 2, hand.y - size / 2, size, it)
    }
}

private fun handAt(b: Body, s: Side) = (b.flat[15 + s.ordinal] + b.flat[17 + s.ordinal] + b.flat[19 + s.ordinal]) * (1.0 / 3)

/** Roughly half a metre in the picture, from whichever body part is seen most squarely. */
private fun halfMetre(b: Body): Double {
    val p = b.flat
    return max(max(((p[11] + p[12] - p[23] - p[24]) * .5).len, (p[11] - p[12]).len * 1.35),
        (0..1).maxOf { ((p[11 + it] - p[13 + it]).len + (p[13 + it] - p[15 + it]).len) * .95 })
}

/** How sure a model is, from 0 to 1, that a hand shows each sign. */
data class Guess(val thumb: Double = 0.0, val palm: Double = 0.0)

/**
 * Decides which sign is being shown, from guesses that are often wrong for a single picture.
 * Two models look at the hands. The glove model looks at the shape of each hand in every frame, with or without a glove.
 * The finger model finds the finger joints. It is better on bare hands and blind to most gloves, and slow, so it takes the hands in turn.
 * One hand has to look like the sign for a while and be held still. A hand that is working a bar or a cable
 * can look like a palm in some pictures, but it moves.
 */
class SignReader {
    private class Hand { var thumb = 0.0; var palm = 0.0; var last = -1L; var fingers = Guess(); var fingersAt = -1L; val path = ArrayDeque<Pair<Long, V>>() }
    private val hands = Side.entries.map { Hand() }

    /** Call for every frame. [shapes] is what the glove model says, [fingers] what the finger model says about the one hand it looked at. */
    fun read(t: Long, b: Body?, shapes: Map<Side, Guess>, fingers: Pair<Side, Guess>? = null): Sign? {
        if (b == null) return null
        val chest = (b.flat[11] + b.flat[12]) * .5; val half = halfMetre(b); val hips = (b.flat[23].y + b.flat[24].y) / 2
        fingers?.let { (s, g) -> hands[s.ordinal].let { it.fingers = g; it.fingersAt = t } }
        var best: Sign? = null; var most = 0.0
        for (s in Side.entries) {
            val h = hands[s.ordinal]; val known = h.fingersAt >= 0 && t - h.fingersAt < TURN_MS; val shape = shapes[s]
            if (shape == null && !known) { if (t - h.last > FORGET_MS) { h.thumb = 0.0; h.palm = 0.0; h.path.clear() }; continue }
            if (h.last >= 0 && t - h.last > FORGET_MS) { h.thumb = 0.0; h.palm = 0.0; h.path.clear() }
            val joints = if (known) h.fingers else Guess()
            val g = Guess(max(shape?.thumb ?: 0.0, joints.thumb), max(shape?.palm ?: 0.0, joints.palm))
            h.last = t; h.thumb += (g.thumb - h.thumb) * EASE; h.palm += (g.palm - h.palm) * EASE
            val seen = (handAt(b, s) - chest) * (1 / half)
            val at = h.path.lastOrNull()?.second?.let { it + (seen - it) * .4 } ?: seen   // one odd picture is not a movement
            h.path.addLast(t to at); while (t - h.path.first().first > STILL_MS) h.path.removeFirst()
            if (h.path.any { (it.second - at).len > STILL }) continue
            if (h.thumb >= SURE && h.thumb > h.palm && h.thumb > most) { best = Sign.THUMB_UP; most = h.thumb }
            // A palm is held up, so one resting near the hips isn't a sign.
            if (h.palm >= SURE && h.palm > h.thumb && h.palm > most && handAt(b, s).y < hips - half * .1) { best = Sign.OPEN_PALM; most = h.palm }
        }
        return best
    }

    private companion object {
        const val EASE = .3; const val SURE = .4; const val FORGET_MS = 500L
        /** The finger model's answer stands until it has looked at the other hand and come back. */
        const val TURN_MS = 450L
        /** A sign's hand stays within this many half metres of where it was over the last [STILL_MS]. */
        const val STILL = .22; const val STILL_MS = 700L
    }
}

/** Notices when one [sign] is held for [holdMs]. Short misses are forgiven, a quick flash of the hand is not enough. */
class Hold(private val sign: Sign, private val holdMs: Long = 1300) {
    private var last = 0L
    private var hits = 0
    /** When the current hold began, or -1. */
    var since = -1L; private set
    val holding get() = hits >= 2

    /** Call for every frame, with null when no sign was seen. Returns true once the sign has been held long enough. */
    fun see(t: Long, seen: Sign?): Boolean {
        if (since >= 0 && (t - last > GAP_MS || (seen != null && seen != sign))) { since = -1; hits = 0 }
        if (seen != sign) return false
        if (since < 0) since = t
        last = t; hits++
        return hits >= 4 && t - since >= holdMs
    }

    private companion object { const val GAP_MS = 700L }
}

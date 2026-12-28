package com.posturecoach.core

import kotlin.math.max

/** Hand signs the app listens to. Something else has to recognise them in the picture. */
enum class Sign { THUMB_UP, OPEN_PALM }

/** A square part of the picture, in the same units as [Body.flat]. */
data class Area(val x: Double, val y: Double, val size: Double)

/**
 * Where to look for a hand sign: around each visible hand held above the hips.
 * A whole picture is no use for this, because from 3 metres away a hand is only about 30 dots tall.
 */
fun handAreas(b: Body): List<Area> {
    val p = b.flat
    val shoulders = (p[11] + p[12]) * .5; val hips = (p[23] + p[24]) * .5
    // Roughly half a metre, from whichever body part is seen most squarely.
    val half = max(max((shoulders - hips).len, (p[11] - p[12]).len * 1.35),
        (0..1).maxOf { ((p[11 + it] - p[13 + it]).len + (p[13 + it] - p[15 + it]).len) * .95 })
    return (0..1).filter { b.visibility[15 + it] >= .5 && p[15 + it].y < hips.y - half * .1 }.map {
        val hand = (p[15 + it] + p[17 + it] + p[19 + it]) * (1.0 / 3)
        val size = half * .85
        Area(hand.x - size / 2, hand.y - size / 2, size)
    }
}

/** Notices when one [sign] is held for [holdMs]. Short misses are forgiven, a quick flash of the hand is not enough. */
class Hold(private val sign: Sign, private val holdMs: Long = 1500) {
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

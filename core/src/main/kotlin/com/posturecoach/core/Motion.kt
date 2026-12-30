package com.posturecoach.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Joint positions of the 3D figure in metres: x to the side, y up, z forward. Index 0 = the figure's left, 1 = its right. */
class Pose(
    val head: V, val chest: V, val pelvis: V,
    val shoulder: List<V>, val elbow: List<V>, val hand: List<V>,
    val hip: List<V>, val knee: List<V>, val foot: List<V>,
    /** Where the feet point. Only the drawing uses this. */
    val toe: List<V>,
)

enum class Prop { NONE, DUMBBELL, HAMMER, BAR, HANDLE, ROPE }

class Key(val hip: V, val lean: Double, val hand: V, val hint: V, val foot: V) {
    override fun toString() = listOf(hip.x, hip.y, hip.z, lean, hand.x, hand.y, hand.z, hint.x, hint.y, hint.z, foot.x, foot.y, foot.z)
        .joinToString(" ") { "${(it * 100).roundToInt() / 100.0}" }
    companion object {
        fun parse(s: String): Key? {
            val n = s.split(' ').mapNotNull { it.toDoubleOrNull() }
            return if (n.size != 13) null else Key(V(n[0], n[1], n[2]), n[3], V(n[4], n[5], n[6]), V(n[7], n[8], n[9]), V(n[10], n[11], n[12]))
        }
    }
}

/** A looping movement between two key poses. New exercises can reuse any of these by name. */
class Motion(
    val a: Key, val b: Key, val prop: Prop, val yaw: Double = 50.0,
    val arc: V = V(0.0, 0.0, 0.0), val cable: V? = null, val seat: Double? = null, val support: V? = null, val fixedBar: Boolean = false,
    /** A flat pad to lie, step or lean on: height, back end and front end. */
    val bench: List<Double>? = null,
    /** Where the second foot starts and ends, for lunges and other one-leg movements. */
    val otherFoot: Pair<V, V>? = null,
    val footArc: V = V(0.0, 0.0, 0.0),
    /** The height and distance forward of toes that stay on the floor while the heels come up. */
    val toes: List<Double>? = null,
    /** Which way the knees point, for someone lying face down. */
    val knees: V? = null,
) {
    fun pose(p: Double, extraLean: Double = 0.0): Pose {
        fun mix(u: V, v: V) = u + (v - u) * p
        val pelvis = mix(a.hip, b.hip)
        val lean = radians(a.lean + (b.lean - a.lean) * p + extraLean)
        val up = V(0.0, cos(lean), sin(lean))
        val chest = pelvis + up * 0.50
        // Leaning the body carries the hands along with it.
        val lean0 = radians(a.lean + (b.lean - a.lean) * p)
        val hand = mix(a.hand, b.hand) + arc * sin(PI * p) + (up - V(0.0, cos(lean0), sin(lean0))) * 0.50
        val hint = mix(a.hint, b.hint)
        val foot = mix(a.foot, b.foot) + footArc * sin(PI * p)
        val shoulders = SIDES.map { chest + V(0.19 * it, 0.0, 0.0) }
        val hips = SIDES.map { pelvis + V(0.10 * it, 0.0, 0.0) }
        val arms = SIDES.mapIndexed { i, s ->
            val target = if (i == 1 && support != null) support else V(hand.x * s, hand.y, hand.z)
            bend(shoulders[i], target, 0.30, 0.27, V(hint.x * s, hint.y, hint.z))
        }
        val legs = SIDES.mapIndexed { i, s -> if (i == 1 && otherFoot != null) mix(otherFoot.first, otherFoot.second).let { bend(hips[i], V(it.x * s, it.y, it.z), 0.43, 0.43, V(0.1 * s, -1.0, 1.0)) } else bend(hips[i], V(foot.x * s, foot.y, foot.z), 0.43, 0.43, knees ?: V(0.1 * s, 0.3, 1.0)) }
        return Pose(
            chest + up * 0.25, chest, pelvis, shoulders, arms.map { it.first }, arms.map { it.second },
            hips, legs.map { it.first }, legs.map { it.second },
            legs.mapIndexed { i, (k, f) ->
                val x = f.x + .02 * SIDES[i]
                if (toes != null) V(x, toes[0], toes[1])
                else if (knees != null) (f - k).unit().let { V(x, f.y + it.z * .15, f.z - it.y * .15) }
                else V(x, f.y - .025, f.z + .15)
            },
        )
    }

    companion object {
        private val SIDES = listOf(1.0, -1.0)

        private fun bend(from: V, to: V, l1: Double, l2: Double, hint: V): Pair<V, V> {
            val dir = (to - from).unit()
            val d = min(max((to - from).len, 0.08), l1 + l2 - 0.002)
            val along = (l1 * l1 - l2 * l2 + d * d) / (2 * d)
            val out = (hint - dir * (hint dot dir)).unit()
            return (from + dir * along + out * sqrt(max(0.0, l1 * l1 - along * along))) to (from + dir * d)
        }

        private val STAND = V(0.12, 0.06, 0.0)
        private fun curl(prop: Prop) = V(0.0, -1.0, -0.4).let { h ->
            Motion(
                Key(V(0.0, 0.90, 0.0), 0.0, V(0.23, 0.84, 0.04), h, STAND),
                Key(V(0.0, 0.90, 0.0), 0.0, V(0.22, 1.30, 0.17), h, STAND), prop, 55.0, V(0.0, -0.02, 0.17),
            )
        }

        private val all: Map<String, Motion> = mapOf(
            "curl" to curl(Prop.DUMBBELL),
            "hammer curl" to curl(Prop.HAMMER),
            "pulldown" to V(0.13, 0.06, 0.38).let { f ->
                Motion(
                    Key(V(0.0, 0.50, 0.0), 0.0, V(0.36, 1.52, 0.10), V(0.4, -0.6, 0.2), f),
                    Key(V(0.0, 0.50, 0.0), -8.0, V(0.36, 1.14, 0.12), V(0.4, -1.0, -0.1), f),
                    Prop.BAR, 35.0, cable = V(0.0, 2.05, 0.12), seat = 0.38,
                )
            },
            "seated row" to V(0.12, 0.28, 0.80).let { f ->
                Motion(
                    Key(V(0.0, 0.38, 0.0), 6.0, V(0.10, 0.80, 0.60), V(0.2, -1.0, 0.0), f),
                    Key(V(0.0, 0.38, 0.0), -3.0, V(0.09, 0.62, 0.17), V(0.3, -0.4, -1.0), f),
                    Prop.HANDLE, 62.0, cable = V(0.0, 0.62, 1.35), seat = 0.26,
                )
            },
            "face pull" to Motion(
                Key(V(0.0, 0.90, 0.0), 0.0, V(0.07, 1.50, 0.53), V(1.0, -0.2, 0.0), STAND),
                Key(V(0.0, 0.90, 0.0), -2.0, V(0.24, 1.54, 0.12), V(1.0, 0.0, -0.1), STAND),
                Prop.ROPE, 40.0, cable = V(0.0, 1.55, 1.1),
            ),
            "pull-up" to Motion(
                Key(V(0.0, 1.06, 0.0), 0.0, V(0.32, 2.10, 0.0), V(0.4, -0.5, 0.3), V(0.10, 0.28, -0.18)),
                Key(V(0.0, 1.42, 0.0), 0.0, V(0.32, 2.10, 0.0), V(0.4, -1.0, 0.0), V(0.10, 0.64, -0.18)),
                Prop.BAR, 30.0, fixedBar = true,
            ),
            "one-arm row" to V(0.14, 0.06, 0.05).let { f ->
                Motion(
                    Key(V(0.0, 0.86, -0.15), 72.0, V(0.20, 0.45, 0.34), V(0.1, 0.5, -1.0), f),
                    Key(V(0.0, 0.86, -0.15), 72.0, V(0.20, 0.84, 0.10), V(0.1, 0.6, -1.0), f),
                    Prop.HAMMER, -62.0, support = V(-0.22, 0.47, 0.42),
                )
            },
            "bent-over row" to V(0.13, 0.06, 0.0).let { f ->
                Motion(
                    Key(V(0.0, 0.84, -0.22), 55.0, V(0.24, 0.57, 0.22), V(0.2, 0.4, -1.0), f),
                    Key(V(0.0, 0.84, -0.22), 55.0, V(0.24, 0.92, 0.06), V(0.3, 0.5, -1.0), f),
                    Prop.BAR, 62.0,
                )
            },
            "straight-arm pulldown" to Motion(
                Key(V(0.0, 0.89, -0.05), 15.0, V(0.20, 1.55, 0.60), V(0.5, -1.0, 0.0), STAND),
                Key(V(0.0, 0.89, -0.05), 15.0, V(0.20, 0.87, 0.30), V(0.5, 0.0, -1.0), STAND),
                Prop.BAR, 62.0, V(0.0, -0.04, 0.16), cable = V(0.0, 2.05, 0.85),
            ),
            "rear delt fly" to V(0.13, 0.06, 0.0).let { f ->
                Motion(
                    Key(V(0.0, 0.84, -0.22), 58.0, V(0.16, 0.56, 0.24), V(0.6, 0.0, -1.0), f),
                    Key(V(0.0, 0.84, -0.22), 58.0, V(0.71, 1.06, 0.22), V(0.0, 0.5, -1.0), f),
                    Prop.DUMBBELL, 25.0, V(0.11, -0.13, 0.0),
                )
            },
        )
        val names get() = all.keys
        fun of(ex: Exercise): Motion = ex.poses?.let { (a, b) ->
            fun v(k: String, from: Int = 0) = ex.extras[k]?.drop(from)?.takeIf { it.size >= 3 }?.let { V(it[0], it[1], it[2]) }
            Motion(
                a, b, ex.prop, ex.extras["Turn"]?.first() ?: if (ex.sideView) 55.0 else 25.0, v("Arc") ?: V(0.0, 0.0, 0.0), v("Cable"), ex.extras["Seat"]?.first(),
                bench = ex.extras["Bench"]?.takeIf { it.size == 3 }, otherFoot = v("Other foot")?.let { s -> v("Other foot", 3)?.let { e -> s to e } },
                footArc = v("Foot arc") ?: V(0.0, 0.0, 0.0), toes = ex.extras["Toes"]?.takeIf { it.size == 2 }, knees = v("Knees"),
            )
        } ?: of(ex.animation)
        fun of(name: String): Motion = all[name] ?: all.getValue("curl")
    }
}

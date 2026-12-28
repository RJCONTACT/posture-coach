package com.posturecoach

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.posturecoach.core.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private class Dot(val at: Offset, val depth: Double, val scale: Float)
private class Limb(val a: Dot, val b: Dot, val ra: Double, val rb: Double, val color: Color) { val depth = (a.depth + b.depth) / 2 }

/** The 3D exercise figure. Working muscles are blue; the part that needs fixing turns red. */
@Composable
fun Figure(ex: Exercise, wrong: Part?, playing: Boolean, modifier: Modifier = Modifier, side: Side? = null) {
    val motion = remember(ex.id) { Motion.of(ex) }
    var ms by remember { mutableLongStateOf(0L) }
    // About 24 pictures a second is smooth enough and easier on the battery than 60 or 120.
    LaunchedEffect(playing) { while (playing) { delay(42); ms += 42 } }
    // The figure works its left side, nearest the viewer; flipping it shows the right.
    Canvas(modifier.graphicsLayer { if (side == Side.RIGHT) scaleX = -1f }.semantics { contentDescription = "Animation of ${ex.name}" }) {
        val turn = (ms % 3600) / 3600.0
        val p = ((1 - cos(2 * PI * turn)) / 2)
        val yaw = Math.toRadians(motion.yaw + 8 * sin(2 * PI * ms / 14_000.0))
        drawFigure(motion, p, yaw) { part ->
            when { part == wrong -> Palette.wrong; part in ex.works -> Palette.accent; else -> Palette.body }
        }
    }
}

/** One still picture of the exercise, for lists. It is decoration, so screen readers skip it. */
@Composable
fun Still(ex: Exercise, modifier: Modifier, tint: Color? = null) {
    val motion = remember(ex.id) { Motion.of(ex) }
    Canvas(modifier) {
        drawFigure(motion, .6, Math.toRadians(motion.yaw.toDouble())) { part -> if (tint == null) (if (part in ex.works) Palette.accent else Palette.body) else if (part in ex.works) tint else mix(tint, Color(0xFF2B5BE0), .45f) }
    }
}

private fun DrawScope.drawFigure(m: Motion, p: Double, yaw: Double, colorOf: (Part) -> Color) {
    val tilt = Math.toRadians(7.0)
    fun turn(v: V): V {
        val x = v.x * cos(yaw) + v.z * sin(yaw)
        val z = -v.x * sin(yaw) + v.z * cos(yaw)
        return V(x, v.y * cos(tilt) - z * sin(tilt), z * cos(tilt) + v.y * sin(tilt))
    }
    fun all(q: Pose) = listOf(q.head + V(0.0, 0.13, 0.0), q.head + V(0.0, 0.0, .12), q.head - V(0.0, 0.0, .12), q.pelvis) + q.hand + q.foot + q.knee + q.elbow
    val frame = listOf(0.0, 0.5, 1.0).flatMap { all(m.pose(it)) }.map { turn(it) }
    val box = Rect(frame.minOf { it.x }.toFloat() - .16f, frame.minOf { it.y }.toFloat() - .12f, frame.maxOf { it.x }.toFloat() + .16f, frame.maxOf { it.y }.toFloat() + .06f)
    val k = min(size.width / box.width, size.height / box.height)
    fun dot(v: V): Dot { val t = turn(v)
        val near = (1 + t.z * 0.12).toFloat()
        return Dot(Offset(size.width / 2 + (t.x.toFloat() - box.center.x) * k * near, size.height / 2 - (t.y.toFloat() - box.center.y) * k * near), t.z, k * near)
    }
    val q = m.pose(p)
    val limbs = mutableListOf<Limb>()
    fun limb(a: V, b: V, ra: Double, rb: Double, c: Color) { limbs += Limb(dot(a), dot(b), ra, rb, c) }

    val back = colorOf(Part.BACK); val arm = colorOf(Part.ARMS); val leg = colorOf(Part.LEGS)
    val shoulder = if (Part.SHOULDERS.let(colorOf) != Palette.body) colorOf(Part.SHOULDERS) else arm
    m.seat?.let { limb(V(-.16, it - .05, -.04), V(.16, it - .05, -.04), .05, .05, Palette.gear) }
    m.bench?.let { (y, from, to) -> for (x in listOf(-.1, .0, .1)) limb(V(x, y - .05, from), V(x, y - .05, to), .045, .045, Palette.gear) }
    m.support?.let { limb(V(it.x, it.y - .07, it.z - .45), V(it.x, it.y - .07, it.z + .10), .05, .05, Palette.gear) }

    val waist = q.pelvis + (q.chest - q.pelvis) * 0.35
    limb(q.shoulder[0] * .72 + q.chest * .28, q.shoulder[1] * .72 + q.chest * .28, .085, .085, back)
    limb(q.chest + (q.pelvis - q.chest) * .22 + V(.06, .0, .0), waist + V(.03, .0, .0), .115, .095, back)
    limb(q.chest + (q.pelvis - q.chest) * .22 - V(.06, .0, .0), waist - V(.03, .0, .0), .115, .095, back)
    limb(q.hip[0], q.hip[1], .10, .10, leg)
    limb(waist, q.pelvis, .10, .105, back)
    limb(q.chest, q.head, .05, .05, colorOf(Part.HEAD))
    limb(q.head, q.head + (q.head - q.chest).unit() * .05, .095, .10, colorOf(Part.HEAD))
    for (i in 0..1) {
        limb(q.hip[i], q.knee[i], .088, .06, leg)
        limb(q.knee[i], q.foot[i], .058, .038, leg)
        limb(q.foot[i], q.foot[i] + V(.02 * (1 - 2 * i), -.025, .15), .04, .032, leg)
        limb(q.shoulder[i], q.shoulder[i] + (q.elbow[i] - q.shoulder[i]) * .35, .068, .056, shoulder)
        limb(q.shoulder[i] + (q.elbow[i] - q.shoulder[i]) * .3, q.elbow[i], .055, .044, arm)
        limb(q.elbow[i], q.hand[i], .045, .032, arm)
        limb(q.hand[i], q.hand[i] + (q.hand[i] - q.elbow[i]).unit() * .05, .038, .036, arm)
    }
    val grip = q.hand.mapIndexed { i, h -> h + (h - q.elbow[i]).unit() * .05 }
    val mid = (grip[0] + grip[1]) * .5
    m.cable?.let { limb(it, mid, .007, .007, Palette.cable) }
    when (m.prop) {
        Prop.DUMBBELL, Prop.HAMMER -> grip.forEachIndexed { i, g -> if (i == 0 || m.support == null) {
            val along = if (m.prop == Prop.DUMBBELL) V(1.0, 0.0, 0.0) else {
                val f = (q.hand[i] - q.elbow[i]).unit(); V(0.0, f.z, -f.y).unit() }
            limb(g - along * .07, g + along * .07, .016, .016, Palette.gear)
            limb(g - along * .10, g - along * .07, .052, .052, Palette.gear); limb(g + along * .07, g + along * .10, .052, .052, Palette.gear)
        } }
        Prop.BAR -> limb(grip[0] + V(.18, .0, .0), grip[1] - V(.18, .0, .0), .017, .017, Palette.gear)
        Prop.HANDLE, Prop.ROPE -> limb(grip[0], grip[1], .015, .015, Palette.gear)
        Prop.NONE -> Unit
    }
    limbs.sortedBy { it.depth }.forEach { paint(it) }
}

/** A rounded, tapered tube, lighter on its upper-left side so it looks solid. */
private fun DrawScope.paint(l: Limb) {
    val ra = (l.ra * l.a.scale).toFloat(); val rb = (l.rb * l.b.scale).toFloat()
    val a = l.a.at; val b = l.b.at
    val d = b - a; val len = max(d.getDistance(), 0.01f)
    val n = Offset(-d.y / len, d.x / len)
    val r = max(ra, rb)
    var light = n * r
    if (light.x + light.y > 0) light = -light
    if (len < r) light = Offset(-r * .7f, -r * .7f)
    val brush = Brush.linearGradient(listOf(mix(l.color, Color.White, .28f), l.color, mix(l.color, Color.Black, .5f)), a + light, a - light)
    if (len > 0.5f) drawPath(Path().apply {
        moveTo(a.x + n.x * ra, a.y + n.y * ra); lineTo(b.x + n.x * rb, b.y + n.y * rb)
        lineTo(b.x - n.x * rb, b.y - n.y * rb); lineTo(a.x - n.x * ra, a.y - n.y * ra); close()
    }, brush)
    drawCircle(brush, ra, a); drawCircle(brush, rb, b)
}

private fun mix(a: Color, b: Color, k: Float) = androidx.compose.ui.graphics.lerp(a, b, k)

@file:OptIn(kotlin.js.ExperimentalJsExport::class)
@file:JsExport

package com.posturecoach.web

import com.posturecoach.core.*

/** Plain numbers and text in and out, so the web page needs to know nothing about Kotlin. */
class WebExercise(val id: String, text: String) {
    internal val ex = Exercise.parse(id, text)
    val name = ex.name
    val steps = ex.steps.toTypedArray()
    val camera = ex.camera
    val sideView = ex.sideView
    val eachSide = ex.eachSide
    val group = ex.group
    val equipment = ex.equipment
    val similar = ex.similar
    val rep = "${ex.repMetric.label} ${ex.repFrom.toInt()}° to ${ex.repTo.toInt()}°"
    val weightTitle = ex.weightTitle
    val weightHint = ex.weightHint
    val weightStep = ex.weightStep
    val works = ex.works.map { it.name }.toTypedArray()
}

class WebPlan(text: String) {
    private val plan = Plan.parse(text)
    val name = plan.name
    val items = plan.items.map { WebItem(it.options.toTypedArray(), it.sets, it.reps, it.weight) }.toTypedArray()
}
class WebItem(val options: Array<String>, val sets: Int, val reps: String, val weight: String)

/** Weights are in kilograms, or null when not entered. */
fun parseWeight(text: String): Double? = Weight.parse(text)
fun weightNumber(kg: Double?): String = Weight.number(kg)
fun weightLabel(kg: Double?): String = Weight.label(kg)
fun stepWeight(kg: Double?, by: Double): Double? = Weight.step(kg, by)
fun setsInWords(reps: Array<Int>, sides: Array<String>, kg: Array<Double?>): String = Weight.summary(reps.toList(), sides.toList(), kg.toList())

/** One of the routines the app has, for [askAssistant] and [readAnswer]. The lists go together. */
class WebKnown(id: String, name: String, exercises: Array<String>, sets: Array<Int>, reps: Array<String>, builtIn: Boolean) {
    internal val known = Known(id, name, exercises.indices.map { Entry(exercises[it], sets[it], reps[it]) }, builtIn)
}
private fun pairs(p: Array<Array<String>>) = p.associate { it[0] to it[1] }
private fun kilos(p: Array<Array<String>>) = pairs(p).mapValues { it.value.toDouble() }
/** The text to give to an assistant. [names] and [weights] are pairs of an exercise id and its name or kilograms. */
fun askAssistant(routines: Array<WebKnown>, names: Array<Array<String>>, weights: Array<Array<String>>): String = Answer.copy(routines.map { it.known }, pairs(names), kilos(weights))
/** What an assistant's answer would change. [choices] are pairs of a problem's key and an exercise id, or empty to leave it out. */
fun readAnswer(text: String, routines: Array<WebKnown>, names: Array<Array<String>>, weights: Array<Array<String>>, choices: Array<Array<String>>): WebCheck =
    WebCheck(Answer.check(text, routines.map { it.known }, pairs(names), kilos(weights), pairs(choices)))
class WebCheck internal constructor(c: Check) {
    val found = c.found
    val ready = c.ready
    val keeps = c.keeps.map { WebKeep(it.id, it.name, it.rows.map { r -> WebKeepItem(r.exercise, r.sets, r.reps.toInt()) }.toTypedArray()) }.toTypedArray()
    val weights = c.weights.map { WebLift(it.key, it.value) }.toTypedArray()
    val changes = c.changes.map { WebChange(it.title, it.lines.toTypedArray()) }.toTypedArray()
    val problems = c.problems.map { WebProblem(it.key, it.text, it.why, it.options.toTypedArray(), it.canSkip) }.toTypedArray()
    val notes = c.notes.toTypedArray()
}
class WebKeep(val id: String, val name: String, val items: Array<WebKeepItem>)
class WebKeepItem(val id: String, val sets: Int, val reps: Int)
class WebLift(val id: String, val kg: Double)
class WebChange(val title: String, val lines: Array<String>)
class WebProblem(val key: String, val text: String, val why: String, val options: Array<String>, val canSkip: Boolean)

class WebRep(val good: Boolean, val cues: Array<String>)
class WebLive(val seen: Boolean, val missing: String?, val reps: Array<WebRep>, val part: String?, val cue: String?, val setDone: Boolean, val facing: Boolean)

/** 33 points each: [flat] is x, y in picture heights, [world] is x, y, z. */
class WebBody(flat: Array<Double>, world: Array<Double>, visibility: Array<Double>) {
    internal val body = Body(
        List(33) { V(flat[it * 2], flat[it * 2 + 1], 0.0) },
        List(33) { V(world[it * 3], world[it * 3 + 1], world[it * 3 + 2]) }, visibility.toList(),
    )
    /** Where to look for hand signs, as x, y, size for each raised hand, then 0 for the left hand or 1 for the right. */
    fun hands(): Array<Array<Double>> = handAreas(body).map { arrayOf(it.x, it.y, it.size, it.hand.ordinal.toDouble()) }.toTypedArray()
}

/** [side] is "left", "right" or null for both. */
class WebCoach(exercise: WebExercise, side: String?) {
    private val coach = Coach(exercise.ex, Side.entries.firstOrNull { it.label == side })
    fun frame(ms: Double, body: WebBody?): WebLive = coach.frame(ms.toLong(), body?.body).let { l ->
        WebLive(l.seen, l.missing, l.reps.map { r -> WebRep(r.good, r.faults.map { it.cue }.toTypedArray()) }.toTypedArray(), l.fault?.part?.name, l.fault?.cue, l.setDone, l.facing)
    }
}

/** Turns guesses for single pictures into a sign, or null. */
class WebSignReader {
    private val reader = SignReader()
    /** Each guess is the hand as in [WebBody.hands], then how sure the model is of a thumbs up and of a palm. */
    fun read(ms: Double, body: WebBody, shapes: Array<Array<Double>>, fingers: Array<Double>?): String? =
        reader.read(ms.toLong(), body.body, shapes.associate(::guess), fingers?.let(::guess))?.name
    private fun guess(g: Array<Double>) = Side.entries[g[0].toInt()] to Guess(g[1], g[2])
}

/** [sign] is "THUMB_UP" or "OPEN_PALM". */
class WebHold(sign: String) {
    private val hold = Hold(Sign.valueOf(sign))
    val since get() = hold.since.toDouble()
    val holding get() = hold.holding
    fun see(ms: Double, seen: String?): Boolean = hold.see(ms.toLong(), seen?.let { Sign.valueOf(it) })
}

/** Learns an exercise from a few good reps. Give it frames, then ask for [learn]. */
class WebLearner(sideView: Boolean) {
    private val learner = Learner(sideView)
    fun frame(ms: Double, body: WebBody?) = learner.frame(ms.toLong(), body?.body)
    fun forgetAfter(ms: Double) = learner.forgetAfter(ms.toLong())
    fun reps(): Int = learner.reps()
    fun learn(name: String): WebLesson = learner.learn(name).let { WebLesson(it.text, it.reps, it.problem) }
}
class WebLesson(val text: String?, val reps: Int, val problem: String?)

/** The figure's joints as x, y, z triples, in this order: head, chest, pelvis, then left and right of shoulder, elbow, hand, hip, knee, foot. */
class WebMotion(exercise: WebExercise) {
    private val m = Motion.of(exercise.ex)
    val yaw = m.yaw
    val prop = m.prop.name
    val seat = m.seat
    val support = m.support?.let { arrayOf(it.x, it.y, it.z) }
    /** Height, back end and front end of a flat pad. */
    val bench = m.bench?.toTypedArray()
    val cable = m.cable?.let { arrayOf(it.x, it.y, it.z) }
    fun pose(p: Double, lean: Double): Array<Array<Double>> = m.pose(p, lean).let { q ->
        (listOf(q.head, q.chest, q.pelvis) + q.shoulder + q.elbow + q.hand + q.hip + q.knee + q.foot).map { arrayOf(it.x, it.y, it.z) }.toTypedArray()
    }
}

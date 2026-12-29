package com.posturecoach.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Copying routines out for an assistant, and reading its answer. */
class AnswerTest {
    private val names = File("../exercises").listFiles()!!.filter { it.name.endsWith(".md") }.associate { f -> f.name.removeSuffix(".md").let { it to Exercise.parse(it, f.readText()).name } }
    private val legs = Known("a", "Leg day", listOf(Entry("barbell-back-squat", 3, "10"), Entry("leg-extension", 3, "12")))
    private val pull = Known("", "Upper Body Pull", listOf(Entry("lat-pulldown", 4, "10-12"), Entry("face-pull", 3, "15")), builtIn = true)
    private val kg = mapOf("barbell-back-squat" to 40.0)
    private fun check(text: String, choices: Map<String, String> = emptyMap(), asked: String = "") = Answer.check(text, listOf(pull, legs), names, kg, choices, asked)
    private fun one(text: String, choices: Map<String, String> = emptyMap()) = check(text, choices).previews.single()
    private fun kinds(p: Preview) = p.rows.map { it.kind }

    @Test fun copyingAndPastingBackChangesNothing() {
        val text = Answer.copy(listOf(pull, legs), names, kg)
        assertTrue(text, "# Leg day\n1. Barbell Back Squat: 3 x 10, 40 kg\n2. Leg Extension: 3 x 12" in text)
        assertEquals("# Leg day\n1. Barbell Back Squat: 3 x 10, 40 kg\n2. Leg Extension: 3 x 12", Answer.text(listOf(legs), names, kg))
        for (n in names.values) assertTrue(n, n in text)
        val c = check(text); assertTrue(c.found); assertEquals(emptyList<Preview>(), c.previews); assertEquals(emptyList<String>(), c.notes); assertEquals(listOf("Upper Body Pull", "Leg day"), c.same)
    }

    @Test fun everyNameIsReadBackAsItself() {
        for ((id, n) in names) assertEquals(n, listOf(Entry(id, 3, "10")), one("# New one\n1. $n: 3 x 10").keep!!.rows)
    }

    @Test fun changesInsideAChat() {
        val text = "Sure! Here is your updated routine:\n\n```\n# Leg day\n1. Barbell Back Squat: 4 x 10, 42.5 kg\n2. Hip Thrust: 3 x 8\n3. Forward Lunge: 3 x 12\n```\n\n- I added lunges for balance.\n1. Drink water\nEnjoy!"
        val p = one(text)
        assertEquals(Keep("a", "Leg day", listOf(Entry("barbell-back-squat", 4, "10"), Entry("hip-thrust", 3, "8"), Entry("forward-lunge", 3, "12"))), p.keep); assertEquals(mapOf("barbell-back-squat" to 42.5), p.weights); assertTrue(p.ready)
        assertEquals(listOf(RowKind.CHANGED, RowKind.SWAPPED, RowKind.NEW), kinds(p)); assertEquals(3, p.changes); assertEquals(listOf("Upper Body Pull"), check(text).same)
        assertEquals(Item("barbell-back-squat", 3, "10", 40.0) to Item("barbell-back-squat", 4, "10", 42.5), p.rows[0].let { it.was to it.now }); assertEquals("leg-extension", p.rows[1].was!!.exercise)
    }

    @Test fun aProblemStandsForTheOldExercise() {
        one("# Leg day\n1. Barbell Back Squat: 3 x 0\n2. Leg Extension: 3 x 12").let { assertEquals(listOf(RowKind.PROBLEM, RowKind.SAME), kinds(it)); assertEquals("barbell-back-squat", it.rows[0].was!!.exercise) }
        val p = one("# Leg day\n1. Barbell Back Squat: 3 x 10\n2. Moon Walk: 3 x 12"); assertEquals(listOf(RowKind.SAME, RowKind.PROBLEM), kinds(p)); assertEquals("leg-extension", p.rows[1].was!!.exercise)
        assertEquals(listOf(RowKind.SAME, RowKind.REMOVED), kinds(one("# Leg day\n1. Barbell Back Squat: 3 x 10\n2. Moon Walk: 3 x 12", mapOf(p.rows[1].problem!!.key to ""))))
    }

    @Test fun puttingLinesBack() {
        val text = "# Leg day\n1. Barbell Back Squat: 4 x 10, 50 kg\n2. Hip Thrust: 3 x 8\n3. Forward Lunge: 3 x 12"; val p = one(text)
        fun undo(vararg at: Int) = one(text, at.flatMap { p.rows[it].undo }.associateWith { "" })
        undo(0).let { assertEquals(listOf(RowKind.SAME, RowKind.SWAPPED, RowKind.NEW), kinds(it)); assertEquals(emptyMap<String, Double>(), it.weights); assertEquals(Entry("barbell-back-squat", 3, "10"), it.keep!!.rows[0]) }
        undo(1).let { assertEquals(listOf("barbell-back-squat", "leg-extension", "forward-lunge"), it.after.map { x -> x.exercise }); assertEquals(listOf(RowKind.CHANGED, RowKind.SAME, RowKind.NEW), kinds(it)) }
        undo(0, 1, 2).let { assertEquals(listOf(RowKind.SAME, RowKind.SAME), kinds(it)); assertEquals(false, it.ready); assertEquals(null, it.keep); assertEquals(0, it.changes) }
        val gone = one("# Leg day\n1. Leg Extension: 3 x 12"); assertEquals(listOf(RowKind.SAME, RowKind.REMOVED), kinds(gone))
        assertEquals("back in its old place", legs.rows, one("# Leg day\n1. Leg Extension: 3 x 12\n2. Dip: 3 x 5", gone.rows[1].undo.associateWith { "" }).keep!!.rows.take(2))
    }

    @Test fun orderAndWholeNewRoutines() {
        one("# Leg day\n1. Leg Extension: 3 x 12\n2. Barbell Back Squat: 3 x 10").let { assertTrue(it.reordered); assertEquals(1, it.changes); assertTrue(it.ready) }
        val p = one("# Leg day\n1. Hip Thrust: 4 x 8\n2. Glute Bridge: 3 x 15\n3. Sit-Up: 3 x 15")
        assertTrue(p.replaces); assertEquals("a", p.keep!!.id); assertEquals(Keep("", "Leg day 2", p.keep!!.rows), p.asNew)
        one("# Core day\n1. Sit-Up: 3 x 15").let { assertTrue(it.fresh); assertEquals(false, it.replaces); assertEquals("", it.id) }
    }

    @Test fun otherWaysToWriteIt() {
        val want = listOf(Entry("push-up", 3, "12"), Entry("barbell-back-squat", 1, "5"))
        for (t in listOf("## **Mix**\n* **Push-Ups**: 3 sets of 12 reps\n* BB back squat – 1 set x 5", "**Mix:**\n- push up 3x12\n- Squat, Barbell Back: 1 × 5", "Mix\nPush-Up: 3 x 12\nBarbell Back Squat: 1 x 5", "> # Mix (new)\n> ## Exercises\n> 1) Push-Up (3 x 12)\n>\n> 2) Barbell Back Squat, 1 x 5 each"))
            one(t).let { assertEquals(t, Keep("", "Mix", want), it.keep); assertEquals(t, 0, it.problems) }
        assertEquals("a name the app knows", "a", one("Your leg DAY\n\nleg DAY:\nLeg Extension: 3 x 12").id)
        assertEquals("no name, but it is known which one was copied", "a", check("1. Dip: 3 x 10", asked = "Leg day").previews.single().id)
        one("1. Dip: 3 x 10").let { assertEquals("New routine", it.name); assertEquals(1, it.notes.size) }
    }

    @Test fun unknownExercises() {
        val text = "# Leg day\n1. Barbell Back Squats: 3 x 10\n2. Leg Extention: 3 x 12\n3. Moon Walk: 3 x 12"; val p = one(text); val open = p.rows.mapNotNull { it.problem }
        assertEquals(listOf("exercise extention leg", "exercise moon walk"), open.map { it.key }); assertEquals("leg-extension", open[0].options.first()); assertEquals(false, p.ready); assertEquals(2, p.problems); assertEquals(false, p.matches)
        val chosen = one(text, mapOf("exercise extention leg" to "leg-press", "exercise moon walk" to Answer.SKIP)); assertTrue(chosen.ready)
        assertEquals(listOf("barbell-back-squat", "leg-press"), chosen.keep!!.rows.map { it.exercise }); assertEquals("Leg Extention", chosen.rows[1].written)
        assertEquals("a choice that isn't an exercise", 1, one("# X\n1. Moon Walk: 3 x 12", mapOf("exercise moon walk" to "gone")).problems)
        assertEquals("all left out", emptyList<Preview>(), check("# X\n1. Moon Walk: 3 x 12", mapOf("exercise moon walk" to Answer.SKIP)).previews)
    }

    @Test fun mostlyUnknownExercises() {
        val text = "# Leg day\n1. Pause Back Squat: 4 x 8\n2. Walking Lunge: 3 x 12\n3. Side Lunge: 3 x 12\n4. Banded Glute Bridge: 3 x 15\n5. Leg Extension: 3 x 12"; val p = one(text)
        val best = p.rows.mapNotNull { it.problem }.map { it.key to it.options.first() }
        assertTrue(p.matches); assertEquals(4, best.size); assertEquals("not the same one twice", 4, best.map { it.second }.toSet().size)
        assertTrue("one was changed by hand", one(text, mapOf(best[1].first to "reverse-lunge")).matches)
        one(text, best.toMap()).let { assertTrue(it.ready); assertEquals(false, it.matches); assertEquals(5, it.after.size) }
        assertTrue("Moon Walk; Dance" in Answer.again(listOf("Moon Walk", "Dance"), names))
    }

    @Test fun wrongNumbers() {
        fun wrong(line: String) = one("# X\n1. Push-Up: 3 x 10\n2. $line").rows[1].problem!!
        assertEquals("Sets must be between 1 and 20.", wrong("Dip: 25 x 10").why); assertEquals("Sets must be between 1 and 20.", wrong("Dip: 0 x 10").why); assertEquals("Reps must be between 1 and 100.", wrong("Dip: 3 x 101").why)
        assertEquals("The answer has no sets and reps for this one.", wrong("Dip").why); assertEquals("Reps must be a whole number.", wrong("Dip: 3 x 10.5").why)
        wrong("Dip: 4 x 30 seconds").let { assertEquals("OneMore counts reps, not time.", it.why); assertEquals(Trouble.AMOUNT, it.trouble); assertEquals(4 to 12, it.sets to it.reps) }
        wrong("Moon Walk: 3 x 60 seconds").let { assertEquals(Trouble.TIME, it.trouble); assertEquals("Moon Walk, 3 x 60 seconds", it.text) }
        val text = "# X\n1. Push-Up: 3 x 10\n2. Dip: 25 x 10"
        assertEquals(1, one(text, mapOf("line Dip: 25 x 10" to Answer.SKIP)).keep!!.rows.size); assertEquals(Entry("dip", 5, "8"), one(text, mapOf("line Dip: 25 x 10" to Answer.amount(5, 8))).keep!!.rows[1])
        assertEquals("an amount that can't be", 1, one(text, mapOf("line Dip: 25 x 10" to "50x8")).problems)
        val timed = "# X\n1. Moon Walk: 3 x 60 seconds"; assertEquals("then it needs reps", Trouble.AMOUNT, one(timed, mapOf("exercise moon walk" to "dip")).rows[0].problem!!.trouble)
    }

    @Test fun tooManyExercises() {
        val text = "# X\n" + names.values.take(22).joinToString("\n") { "$it: 3 x 10" }; val p = one(text)
        assertEquals(2, p.over); assertEquals(1, p.problems); assertEquals(false, p.ready)
        one(text, p.rows.take(2).associate { it.out to "" }).let { assertEquals(0, it.over); assertTrue(it.ready); assertEquals(20, it.after.size) }
    }

    @Test fun weights() {
        for (w in listOf("60 lb", "35-40 kg", "900 kg")) one("# X\n1. Dip: 3 x 10, $w").let { assertEquals(w, emptyMap<String, Double>(), it.weights); assertEquals(w, 1, it.notes.size); assertTrue(it.ready) }
        val two = check("# X\n1. Dip: 3 x 10, 5 kg\n# Y\n1. Dip: 3 x 8 @ 7,5kg").previews; assertEquals(listOf(7.5, 7.5), two.map { it.after[0].kg }); assertEquals(2, two.size)
        assertEquals("the same as now", emptyMap<String, Double>(), one("# X\n1. Barbell Back Squat: 3 x 10, 40 kg").weights)
        one("# Leg day\n1. Barbell Back Squat: 3 x 10, 50 kg\n2. Leg Extension: 3 x 12").let { assertEquals("only a weight", null, it.keep); assertTrue(it.ready); assertEquals(1, it.changes) }
        one("# Upper Body Pull\n1. Lat Pulldown: 4 x 10-12, 50 kg\n2. Face Pull: 3 x 15").let { assertEquals("no copy for a weight", null, it.keep); assertEquals("Upper Body Pull", it.name); assertEquals("10-12", it.after[0].reps) }
    }

    @Test fun routinesThatComeWithTheApp() {
        val text = "# Upper Body Pull\n1. Lat Pulldown: 5 x 10-12\n2. Face Pull: 3 x 15"; val p = one(text)
        assertEquals(Keep("", "My Upper Body Pull", listOf(Entry("lat-pulldown", 5, "12"), Entry("face-pull", 3, "15"))), p.keep); assertEquals("Upper Body Pull", p.copyOf); assertEquals(listOf(RowKind.CHANGED, RowKind.SAME), kinds(p)); assertEquals(2, p.notes.size)
        val mine = Known("m", "My Upper Body Pull", listOf(Entry("lat-pulldown", 4, "12"))); assertEquals("m", Answer.check(text, listOf(pull, mine), names, kg).previews.single().id)
        assertEquals("a range is its higher number", emptyList<Preview>(), Answer.check("# My Upper Body Pull\n1. Lat Pulldown: 4 x 10-12", listOf(pull, mine), names, kg).previews)
    }

    @Test fun severalRoutines() {
        val text = "# Leg day\n1. Moon Walk: 3 x 10\n# Core day\n1. Sit-Up: 3 x 15"; val c = check(text)
        assertEquals(listOf(false, true), c.previews.map { it.ready }); assertEquals(listOf("Upper Body Pull"), c.same)
        assertEquals(listOf("Core day"), check(text, mapOf("drop ${c.previews[0].key}" to "")).previews.map { it.name })
    }

    @Test fun nothingUseful() {
        for (t in listOf("", "Hello, how can I help?", "x".repeat(50_000), "# Leg day", "I ran 3 x 10 km.".repeat(3000))) assertEquals(t.take(20), false, check(t).previews.any { it.ready })
        assertEquals(false, check("Hello, how can I help?").found)
        assertEquals("twice", listOf(Entry("dip", 4, "10")), one("# X\n1. Dip: 3 x 10\n# X\n1. Dip: 4 x 10").keep!!.rows)
        one("# ${"Long ".repeat(12)}\n1. Dip: 3 x 10\n2. Dip: 4 x 10").let { assertTrue(it.name.length <= 30); assertEquals(2, it.notes.size) }
    }

    @Test fun whatARoutineTrains() {
        val all = File("../exercises").listFiles()!!.filter { it.name.endsWith(".md") }.associate { f -> f.name.removeSuffix(".md").let { it to Exercise.parse(it, f.readText()) } }
        assertTrue(all.values.all { it.muscles.isNotEmpty() })
        fun label(f: String) = Plan.parse(File("../plans/$f.md").readText()).let { p -> Muscles.of(p.items.map { all.getValue(it.options[0]).muscles to it.sets }) }
        assertEquals(listOf("Mostly arms", "Mostly legs", "Legs and back", "Arms and back", "Arms and shoulders"), listOf("arms-and-upper-chest", "lower-body-and-abs", "posterior-chain-and-abs", "upper-body-pull", "upper-body-push").map { label(it).label })
        assertEquals(mapOf(Muscle.ARMS to 2, Muscle.BACK to 2, Muscle.SHOULDERS to 1), label("upper-body-pull").levels)
        assertEquals("", Muscles.of(emptyList()).label); assertEquals("Core", Muscles.of(listOf(setOf(Muscle.CORE) to 3)).label)
        for (s in BodyMap.front + BodyMap.back) assertTrue(s.path.startsWith("M") && s.path.endsWith("Z"))
    }
}

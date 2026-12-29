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
    private fun check(text: String, choices: Map<String, String> = emptyMap()) = Answer.check(text, listOf(pull, legs), names, kg, choices)

    @Test fun copyingAndPastingBackChangesNothing() {
        val text = Answer.copy(listOf(pull, legs), names, kg)
        assertTrue(text, "# Leg day\n1. Barbell Back Squat: 3 x 10, 40 kg\n2. Leg Extension: 3 x 12" in text)
        for (n in names.values) assertTrue(n, n in text)
        val c = check(text); assertTrue(c.found); assertEquals(emptyList<Change>(), c.changes); assertEquals(emptyList<Problem>(), c.problems); assertEquals(emptyList<String>(), c.notes)
    }

    @Test fun everyNameIsReadBackAsItself() {
        for ((id, n) in names) assertEquals(n, listOf(Entry(id, 3, "10")), check("# New one\n1. $n: 3 x 10").keeps.single().rows)
    }

    @Test fun changesInsideAChat() {
        val c = check("Sure! Here is your updated routine:\n\n```\n# Leg day\n1. Barbell Back Squat: 4 x 10, 42.5 kg\n2. Forward Lunge: 3 x 12\n```\n\n- I added lunges for balance.\n1. Drink water\nEnjoy!")
        assertEquals(listOf(Keep("a", "Leg day", listOf(Entry("barbell-back-squat", 4, "10"), Entry("forward-lunge", 3, "12")))), c.keeps); assertEquals(mapOf("barbell-back-squat" to 42.5), c.weights); assertTrue(c.ready)
        assertEquals(listOf(Change("Leg day (changed)", listOf("Barbell Back Squat: 4 sets of 10, was 3 sets of 10", "Forward Lunge: added, 3 sets of 12", "Leg Extension: removed")), Change("Weights", listOf("Barbell Back Squat: 42.5 kg, was 40 kg"))), c.changes)
    }

    @Test fun otherWaysToWriteIt() {
        val want = listOf(Entry("push-up", 3, "12"), Entry("barbell-back-squat", 1, "5"))
        for (t in listOf("## **Mix**\n* **Push-Ups**: 3 sets of 12 reps\n* BB back squat – 1 set x 5", "**Mix:**\n- push up 3x12\n- Squat, Barbell Back: 1 × 5", "Mix\nPush-Up: 3 x 12\nBarbell Back Squat: 1 x 5", "> # Mix (new)\n> ## Exercises\n> 1) Push-Up (3 x 12)\n>\n> 2) Barbell Back Squat, 1 x 5 each"))
            check(t).let { assertEquals(t, listOf(Keep("", "Mix", want)), it.keeps); assertEquals(t, emptyList<Problem>(), it.problems) }
        assertEquals("a name the app knows", "a", check("Your leg DAY\n\nleg DAY:\nLeg Extension: 3 x 12").keeps.single().id)
    }

    @Test fun unknownExercises() {
        val text = "# Leg day\n1. Barbell Back Squats: 3 x 10\n2. Leg Extention: 3 x 12\n3. Moon Walk: 3 x 12"; val c = check(text)
        assertEquals(listOf("exercise extention leg", "exercise moon walk"), c.problems.map { it.key }); assertEquals("leg-extension", c.problems[0].options.first()); assertEquals(false, c.ready)
        val chosen = check(text, mapOf("exercise extention leg" to "leg-press", "exercise moon walk" to Answer.SKIP)); assertTrue(chosen.ready)
        assertEquals(listOf("barbell-back-squat", "leg-press"), chosen.keeps.single().rows.map { it.exercise })
        assertEquals("a choice that isn't an exercise", 1, check("# X\n1. Moon Walk: 3 x 12", mapOf("exercise moon walk" to "gone")).problems.size)
        assertEquals("all left out", emptyList<Keep>(), check("# X\n1. Moon Walk: 3 x 12", mapOf("exercise moon walk" to Answer.SKIP)).keeps)
    }

    @Test fun wrongNumbers() {
        fun why(line: String) = check("# X\n1. Push-Up: 3 x 10\n2. $line").problems.single().why
        assertEquals("Sets must be between 1 and 20.", why("Dip: 25 x 10")); assertEquals("Sets must be between 1 and 20.", why("Dip: 0 x 10")); assertEquals("Reps must be between 1 and 100.", why("Dip: 3 x 101"))
        assertEquals("OneMore counts reps, not time.", why("Dip: 3 x 30 seconds")); assertEquals("It has no sets and reps, such as 3 x 10.", why("Dip")); assertEquals("Reps must be a whole number.", why("Dip: 3 x 10.5"))
        assertEquals(1, check("# X\n1. Push-Up: 3 x 10\n2. Dip: 25 x 10", mapOf("line Dip: 25 x 10" to Answer.SKIP)).keeps.single().rows.size)
        assertEquals(false, check("1. Push-Up: 3 x 10").problems.single().canSkip)
        assertEquals(1, check("# X\n" + names.values.take(21).joinToString("\n") { "$it: 3 x 10" }).problems.size)
    }

    @Test fun weights() {
        for (w in listOf("60 lb", "35-40 kg", "900 kg")) check("# X\n1. Dip: 3 x 10, $w").let { assertEquals(w, emptyMap<String, Double>(), it.weights); assertEquals(w, 1, it.notes.size); assertTrue(it.ready) }
        assertEquals(mapOf("dip" to 7.5), check("# X\n1. Dip: 3 x 10, 5 kg\n# Y\n1. Dip: 3 x 8 @ 7,5kg").weights)
        assertEquals("the same as now", emptyMap<String, Double>(), check("# X\n1. Barbell Back Squat: 3 x 10, 40 kg").weights)
        assertEquals("only a weight", listOf("Weights"), check("# Leg day\n1. Barbell Back Squat: 3 x 10, 50 kg\n2. Leg Extension: 3 x 12").changes.map { it.title })
    }

    @Test fun routinesThatComeWithTheApp() {
        val text = "# Upper Body Pull\n1. Lat Pulldown: 5 x 10-12\n2. Face Pull: 3 x 15"; val c = check(text)
        assertEquals(listOf(Keep("", "My Upper Body Pull", listOf(Entry("lat-pulldown", 5, "12"), Entry("face-pull", 3, "15")))), c.keeps); assertEquals(listOf("Lat Pulldown: 5 sets of 10-12, was 4 sets of 10-12"), c.changes.single().lines); assertEquals(2, c.notes.size)
        val mine = Known("m", "My Upper Body Pull", listOf(Entry("lat-pulldown", 4, "12"))); assertEquals("m", Answer.check(text, listOf(pull, mine), names, kg).keeps.single().id)
    }

    @Test fun nothingUseful() {
        for (t in listOf("", "Hello, how can I help?", "x".repeat(50_000), "# Leg day", "I ran 3 x 10 km.".repeat(3000))) assertEquals(t.take(20), false, check(t).ready)
        assertEquals(false, check("Hello, how can I help?").found)
        assertEquals("others are kept", listOf("a"), check("# Leg day\n1. Dip: 3 x 10").keeps.map { it.id })
        assertEquals("twice", listOf(Entry("dip", 4, "10")), check("# X\n1. Dip: 3 x 10\n# X\n1. Dip: 4 x 10").keeps.single().rows)
        check("# ${"Long ".repeat(12)}\n1. Dip: 3 x 10\n2. Dip: 4 x 10").let { assertTrue(it.keeps.single().name.length <= 30); assertEquals(2, it.notes.size) }
    }
}

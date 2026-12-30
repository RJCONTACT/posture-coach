package com.posturecoach.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class WeightTest {
    @Test fun readsWhatPeopleType() {
        assertEquals(listOf(12.0, 12.5, 12.5, 12.0, 0.5, 500.0), listOf("12", "12.5", " 12,5 ", "12.", ".5", "500").map(Weight::parse))
        assertEquals(List(7) { null }, listOf("", "0", "abc", "-5", "501", "1e3", "1.2.3").map(Weight::parse))
    }

    @Test fun showsAndSteps() {
        assertEquals(listOf("12 kg", "12.5 kg", ""), listOf(12.0, 12.5, null).map(Weight::label))
        assertEquals(listOf(2.5, 15.0, null, null, 500.0), listOf(Weight.step(null, 2.5), Weight.step(12.5, 2.5), Weight.step(1.0, -1.0), Weight.step(null, -1.0), Weight.step(499.0, 2.5)))
    }

    @Test fun lastTimeInWords() {
        val none = listOf("", "")
        assertEquals("Set 2 last time: 40 kg, 8 reps", Weight.before(40.0, 8, 2, "")); assertEquals("Last time: 12.5 kg, 1 rep", Weight.before(12.5, 1, null, ""))
        assertEquals("Set 1 on 14 December: 40 kg, 8 reps", Weight.before(40.0, 8, 1, "14 December")); assertEquals("On 14 December: 40 kg, 8 reps", Weight.before(40.0, 8, null, "14 December"))
        assertEquals("11, 9 reps", Weight.summary(listOf(11, 9), none, listOf(null, null)))
        assertEquals("11, 9 reps at 10 kg", Weight.summary(listOf(11, 9), none, listOf(10.0, 10.0)))
        assertEquals("11 reps at 10 kg, 1 rep at 12.5 kg", Weight.summary(listOf(11, 1), none, listOf(10.0, 12.5)))
        assertEquals("11 reps, 9 reps at 10 kg", Weight.summary(listOf(11, 9), none, listOf(null, 10.0)))
        assertEquals("left 10; right 8 reps at 14 kg", Weight.summary(listOf(10, 8), listOf("left", "right"), listOf(14.0, 14.0)))
    }

    @Test fun everyExerciseSaysWhatTheNumberMeans() {
        val folder = listOf(File("../exercises"), File("exercises")).first { it.isDirectory }
        fun ex(id: String) = Exercise.parse(id, File(folder, "$id.md").readText())
        assertEquals("In each hand, not both together", ex("dumbbell-bicep-curl").weightHint); assertEquals("", ex("goblet-squat").weightHint); assertEquals("", ex("one-arm-dumbbell-row").weightHint)
        assertEquals("The bar and plates together", ex("bench-press").weightHint); assertEquals("Extra weight", ex("push-up").weightTitle); assertEquals("Extra weight", ex("chin-up").weightTitle)
        assertEquals("Weight", ex("lat-pulldown").weightTitle); assertEquals(2.5, ex("lat-pulldown").weightStep, 0.0); assertEquals(1.0, ex("hammer-curl").weightStep, 0.0)
    }
}

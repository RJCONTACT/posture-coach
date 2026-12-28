package com.posturecoach

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The rules for routines, without any screens. */
@RunWith(RobolectricTestRunner::class)
class RoutinesTest {
    private val legs = Routine("a", "Leg day", listOf(Pick("squat", 3, 10), Pick("lunge", 2, 8)))

    @Test fun savedAndReadBack() = assertEquals(listOf(legs, legs.copy(id = "b", name = "A \"b\"\t|")), Routines.read(Routines.write(listOf(legs, legs.copy(id = "b", name = "A \"b\"\t|")))))

    @Test fun damagedSavesAreSkipped() {
        assertEquals(emptyList<Routine>(), Routines.read(null)); assertEquals(emptyList<Routine>(), Routines.read("oops"))
        val text = Routines.write(listOf(legs)).dropLast(1) + """, null, {"id":"x"}, {"id":"c","name":"C","items":[{"id":"squat","sets":0,"reps":999}]}]"""
        assertEquals(listOf(legs, Routine("c", "C", listOf(Pick("squat", 1, 100)))), Routines.read(text))
    }

    @Test fun needsANewNameAndAnExercise() {
        assertEquals(null, Routines.problem(legs, listOf(legs)))
        assertEquals("Give the routine a name.", Routines.problem(legs.copy(name = " "), emptyList()))
        assertEquals("There is already a routine with that name.", Routines.problem(legs.copy(id = "", name = "leg DAY "), listOf(legs)))
        assertEquals("Add at least one exercise.", Routines.problem(legs.copy(items = emptyList()), emptyList()))
    }

    @Test fun orderAndMissingExercises() {
        assertEquals(legs.items.reversed(), Routines.move(legs.items, 1, -1)); assertEquals(legs.items, Routines.move(legs.items, 0, -1)); assertEquals(legs.items, Routines.move(legs.items, 1, 1))
        assertEquals(listOf("lunge"), Routines.asPlan(legs, setOf("lunge")).items.map { it.options.single() })
    }
}

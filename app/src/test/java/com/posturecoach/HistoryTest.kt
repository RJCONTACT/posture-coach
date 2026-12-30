package com.posturecoach

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDateTime

class HistoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val at = LocalDateTime.of(2026, 12, 28, 18, 0, 5)
    private fun row(set: Int, kg: Double? = null) = SavedSet(at.plusMinutes(set.toLong()), "Hammer Curl", set, 10, 9, "Slow down", "", kg)

    @Test fun aDayCopiesAsText() {
        val left = SavedSet(at, "Split Squat", 1, 1, 1, "", "left", 12.5)
        assertEquals("OneMore workout, Monday\n\nHammer Curl\nSet 1: 10 reps at 10 kg, 9 with good form. Work on: Slow down\nSet 2: 10 reps, 9 with good form. Work on: Slow down\n\nSplit Squat\nSet 1, left: 1 rep at 12.5 kg, 1 with good form",
            dayText("Monday", listOf(row(1, 10.0), left, row(2))))
    }

    @Test fun setsSavedBeforeWeightsStillRead() {
        val file = folder.newFile()
        file.writeText("2026-12-28T18:01:05\tHammer Curl\t1\t10\t9\tSlow down\n2026-12-28T18:02:05\tHammer Curl\t2\t10\t9\tSlow down\t\n2026-12-28T18:0\n")
        val h = History(file); assertEquals(listOf(row(1), row(2)), h.all())
        h.add(row(3, 12.5)); assertEquals(listOf(null, null, 12.5), h.all().map { it.weight })
        h.reweigh(listOf(row(1, 10.0))); assertEquals(listOf(row(1, 10.0), row(2), row(3, 12.5)), h.all())
        assertEquals("a damaged line is not thrown away", "2026-12-28T18:0", file.readLines()[2])
        val full = row(4, 14.0).copy(end = End.PALM, version = "1.0"); h.add(full); assertEquals(full, h.all().last())
        h.reweigh(listOf(full.copy(weight = null))); assertEquals("the rest of the set stays", full.copy(weight = null), h.all().last()); h.dropLast()
        h.reweigh(listOf(row(1))); h.dropLast(); assertEquals(listOf(row(1), row(2)), h.all())
    }
}

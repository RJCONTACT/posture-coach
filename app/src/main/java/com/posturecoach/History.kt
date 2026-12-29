package com.posturecoach

import java.io.File
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

data class SavedSet(val time: LocalDateTime, val exercise: String, val set: Int, val reps: Int, val good: Int, val fix: String, val side: String = "")

/** Finished sets, kept as one line of text each in the app's private folder. Never pictures or video. */
class History(private val file: File) {
    fun all(): List<SavedSet> = if (!file.exists()) emptyList() else file.readLines().mapNotNull { line ->
        // A line cut short, for example by a flat battery, is skipped instead of losing the rest.
        runCatching {
            val f = line.split('\t')
            SavedSet(LocalDateTime.parse(f[0]), f[1], f[2].toInt(), f[3].toInt(), f[4].toInt(), f[5], f.getOrElse(6) { "" })
        }.getOrNull()
    }

    fun add(s: SavedSet) {
        val time = s.time.truncatedTo(ChronoUnit.SECONDS)
        file.appendText(listOf(time, s.exercise, s.set, s.reps, s.good, s.fix, s.side).joinToString("\t", postfix = "\n") { "$it".replace(Regex("[\\t\\n]"), " ") })
    }

    /** Takes back the newest set. */
    fun dropLast() { if (file.exists()) file.writeText(file.readLines().dropLast(1).joinToString("") { "$it\n" }) }

    fun clear() { file.delete() }
}

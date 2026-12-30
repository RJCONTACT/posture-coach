package com.posturecoach

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

data class SavedSet(val time: LocalDateTime, val exercise: String, val set: Int, val reps: Int, val good: Int, val fix: String, val side: String = "",
    /** Kilograms, entered by the person. With a dumbbell in each hand, the weight of one. Null when not entered, as in sets saved before weights could be entered. */
    val weight: Double? = null,
    /** Why the set ended, one of the words in [End], and the app version that counted it. Empty in older sets. */
    val end: String = "", val version: String = "")

/** Why a set ended. The website saves the same words. */
object End {
    /** They held up an open palm. */ const val PALM = "palm"
    /** It ended by itself: in view, but no more reps came. */ const val IDLE = "idle"
    /** It ended by itself: they were out of view. */ const val AWAY = "away"
    /** They tapped Finish set. */ const val BUTTON = "button"
    /** They went on to something else, or never came back, and the reps so far were saved. */ const val LEFT = "left"
}

/** Such as "Set 2, left". */
internal val SavedSet.label get() = "Set $set${if (side.isEmpty()) "" else ", $side"}"

/** One day of History as plain text, to paste into a chat, notes or an assistant. The website copies the same text, from day.js. */
internal fun dayText(day: String, sets: List<SavedSet>) = (listOf("OneMore workout, $day") + sets.groupBy { it.exercise }.map { (name, rows) ->
    (listOf(name) + rows.map { r -> "${r.label}: ${reps(r.reps)}${at(r.weight)}, ${r.good} with good form${if (r.fix.isEmpty()) "" else ". Work on: ${r.fix}"}" }).joinToString("\n")
}).joinToString("\n\n")

/** Finished sets, kept as one line of text each in the app's private folder. Never pictures or video. */
class History(private val file: File) {
    // A line cut short, for example by a flat battery, is skipped instead of losing the rest.
    private fun read(line: String) = runCatching {
        val f = line.split('\t')
        SavedSet(LocalDateTime.parse(f[0]), f[1], f[2].toInt(), f[3].toInt(), f[4].toInt(), f[5], f.getOrElse(6) { "" }, f.getOrNull(7)?.toDoubleOrNull(), f.getOrElse(8) { "" }, f.getOrElse(9) { "" })
    }.getOrNull()
    fun all(): List<SavedSet> = if (!file.exists()) emptyList() else file.readLines().mapNotNull(::read)

    fun add(s: SavedSet) {
        val time = s.time.truncatedTo(ChronoUnit.SECONDS)
        file.appendText(listOf(time, s.exercise, s.set, s.reps, s.good, s.fix, s.side, s.weight ?: "", s.end, s.version).joinToString("\t", postfix = "\n") { "$it".replace(Regex("[\\t\\n]"), " ") })
    }

    /** Takes back the newest set. */
    fun dropLast() { if (file.exists()) rewrite(file.readLines().dropLast(1)) }

    /** Puts right the weight of sets already saved. Everything else in them stays as it is, and so does any line that can't be read. */
    fun reweigh(sets: List<SavedSet>) {
        fun key(s: SavedSet) = listOf(s.time.truncatedTo(ChronoUnit.SECONDS), s.exercise, s.set, s.side)
        val new = sets.associateBy(::key)
        if (file.exists()) rewrite(file.readLines().map { line ->
            val s = read(line)?.let { new[key(it)] } ?: return@map line
            val f = line.split('\t'); (f.take(7) + List(maxOf(0, 7 - f.size)) { "" } + "${s.weight ?: ""}" + f.drop(8)).joinToString("\t")
        })
    }

    /** The old file stays whole until the new one is complete. */
    private fun rewrite(lines: List<String>) {
        val next = File(file.path + ".new"); next.writeText(lines.joinToString("") { "$it\n" })
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    fun clear() { file.delete() }
}

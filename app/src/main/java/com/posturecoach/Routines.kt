package com.posturecoach

import com.posturecoach.core.Exercise
import com.posturecoach.core.Plan
import com.posturecoach.core.PlanItem
import org.json.JSONArray
import org.json.JSONObject

/** One exercise in a routine: which one, how many sets and the target reps. */
data class Pick(val exercise: String, val sets: Int = 3, val reps: Int = 10)
/** Someone's own exercise day, such as "Leg day". A new one has no id until it is saved. */
data class Routine(val id: String = "", val name: String = "", val items: List<Pick> = emptyList())

/** The rules for routines, with nothing about screens. The website has the same ones in routines.js. */
object Routines {
    val NAMES = listOf("Upper body", "Lower body", "Leg day", "Push day", "Pull day", "Full body", "Core")
    val GROUPS = listOf("legs", "chest", "back", "shoulders", "arms", "core")
    const val MOST = 20
    val SETS = 1..20
    val REPS = 1..100

    /** What stops this routine from being saved, or null when nothing does. */
    fun problem(r: Routine, others: List<Routine>): String? = when {
        r.name.isBlank() -> "Give the routine a name."
        others.any { it.id != r.id && it.name.equals(r.name.trim(), true) } -> "There is already a routine with that name."
        r.items.isEmpty() -> "Add at least one exercise."
        else -> null
    }

    /** The routine as a plan the workout can follow. An exercise the app no longer has is left out. */
    fun asPlan(r: Routine, known: Set<String>) = Plan(r.name, r.items.filter { it.exercise in known }.map { PlanItem(listOf(it.exercise), it.sets, "${it.reps}", "") })

    fun move(items: List<Pick>, i: Int, by: Int): List<Pick> =
        if (i !in items.indices || i + by !in items.indices) items else items.toMutableList().apply { add(i + by, removeAt(i)) }

    /** The exercises that match every word typed and the chosen body part, sorted by body part and then name. */
    fun find(all: Collection<Exercise>, words: String, group: String): List<Exercise> {
        fun plain(s: String) = s.lowercase().replace(Regex("[-\\s]+"), " ").trim()
        val wanted = plain(words).split(" ")
        return all.filter { e -> (group.isEmpty() || e.group == group) && plain("${e.name} ${e.group} ${e.equipment}").let { text -> wanted.all { it in text } } }
            .sortedWith(compareBy({ GROUPS.indexOf(it.group) }, { it.name }))
    }

    /**
     * What an exercise can be swapped for. First the similar ones: those the plan names, then those marked as similar, with the planned one on top.
     * Then the others for the same body part. Exercises that are [taken] by the rest of the routine are left out.
     */
    fun swaps(options: List<String>, all: Map<String, Exercise>, taken: Collection<String>): Pair<List<Exercise>, List<Exercise>> {
        val planned = all.getValue(options.first()); val free = all.values.filter { it.id !in taken || it.id == planned.id }.sortedBy { it.name }
        val similar = free.filter { it.id in options }.sortedBy { options.indexOf(it.id) } + free.filter { it.id !in options && it.similar.isNotEmpty() && it.similar == planned.similar }
        return similar to free.filter { it.group == planned.group && it !in similar }
    }

    fun write(rows: List<Routine>): String = JSONArray(rows.map { r ->
        JSONObject().put("id", r.id).put("name", r.name).put("items", JSONArray(r.items.map { JSONObject().put("id", it.exercise).put("sets", it.sets).put("reps", it.reps) }))
    }).toString()

    /** Reads what was saved. Anything damaged is skipped instead of losing the rest. */
    fun read(text: String?): List<Routine> {
        val rows = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until rows.length()).mapNotNull { i ->
            runCatching {
                val r = rows.getJSONObject(i); val items = r.getJSONArray("items")
                Routine(r.getString("id"), r.getString("name"), (0 until items.length()).map { n ->
                    items.getJSONObject(n).let { Pick(it.getString("id"), it.getInt("sets").coerceIn(SETS), it.getInt("reps").coerceIn(REPS)) }
                })
            }.getOrNull()
        }
    }
}

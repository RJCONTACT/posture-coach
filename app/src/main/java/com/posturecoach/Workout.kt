package com.posturecoach

import com.posturecoach.core.Exercise
import com.posturecoach.core.Plan
import com.posturecoach.core.PlanItem
import com.posturecoach.core.RepResult
import com.posturecoach.core.Side
import org.json.JSONArray
import org.json.JSONObject

/** One finished set. [fix] is what to work on, or empty when nothing was wrong. */
data class SetResult(val exercise: String, val reps: Int, val good: Int, val fix: String)
/** Which set and side comes next in one exercise. A set past the planned number means the exercise is done. */
data class Spot(val set: Int = 1, val side: Side? = null) {
    /** Where the exercise is after this set: the other side, or the next set. */
    fun after() = if (side == Side.LEFT) copy(side = Side.RIGHT) else Spot(set + 1, side?.let { Side.LEFT })
}

/**
 * The one workout in progress. It is saved after every rep, so leaving or closing the app loses nothing.
 * The website has the same rules in session.js. Nothing here is about screens.
 */
data class Workout(
    /** The routine's id, empty for the built-in one, or null for one exercise picked from the list. */
    val routine: String?,
    val plan: Plan,
    /** The exercise chosen for each item. */
    val chosen: List<String>,
    val spots: List<Spot>,
    val index: Int = 0,
    /** Reps of a set that was started but not finished. */
    val part: List<RepResult> = emptyList(),
    val results: List<SetResult> = emptyList(),
    /** When it last changed, in milliseconds. */
    val at: Long = 0,
) {
    /** True once there is something to come back to. */
    val begun get() = results.isNotEmpty() || part.isNotEmpty()
    val spot get() = spots[index]
    fun finished(i: Int) = spots[i].set > plan.items[i].sets
    val doneCount get() = spots.indices.count(::finished)
    /** The next exercise with sets left, looking past the end to ones that were skipped. Null when there is none. */
    val next get() = (1 until spots.size).map { (index + it) % spots.size }.firstOrNull { !finished(it) }
    val over get() = part.isEmpty() && doneCount == spots.size

    /** After the current set was saved: this exercise moves on to its next side or set. */
    fun kept(r: SetResult) = copy(part = emptyList(), results = results + r, spots = spots.toMutableList().also { it[index] = spot.after() })
    fun swapped(i: Int, id: String, all: Map<String, Exercise>) =
        copy(chosen = chosen.toMutableList().also { it[i] = id }, spots = spots.toMutableList().also { it[i] = first(id, all) })

    /** After the routine was changed: the same exercises keep their progress. */
    fun follow(new: Plan, all: Map<String, Exercise>): Workout {
        val ids = new.items.map { item -> item.options.firstOrNull { it in chosen } ?: item.options.first() }
        return copy(plan = new, chosen = ids, spots = ids.map { id -> spots.getOrNull(chosen.indexOf(id)) ?: first(id, all) }, index = ids.indexOf(chosen[index]).coerceAtLeast(0))
    }

    fun write(): String = JSONObject().put("routine", routine ?: JSONObject.NULL).put("name", plan.name).put("index", index).put("at", at)
        .put("items", JSONArray(plan.items.mapIndexed { i, it ->
            JSONObject().put("options", JSONArray(it.options)).put("sets", it.sets).put("reps", it.reps).put("weight", it.weight)
                .put("chosen", chosen[i]).put("set", spots[i].set).put("side", spots[i].side?.label.orEmpty())
        }))
        .put("part", JSONArray(part.map { r -> JSONArray(r.faults.map { it.cue }) }))
        .put("results", JSONArray(results.map { JSONObject().put("exercise", it.exercise).put("reps", it.reps).put("good", it.good).put("fix", it.fix) }))
        .toString()

    companion object {
        /** A workout nobody came back to for this long is over. */
        const val KEEP_MS = 12 * 3600 * 1000L

        fun first(id: String, all: Map<String, Exercise>) = Spot(1, if (all.getValue(id).eachSide) Side.LEFT else null)
        fun start(routine: String?, plan: Plan, chosen: List<String>, index: Int, all: Map<String, Exercise>) =
            Workout(routine, plan, chosen, chosen.map { first(it, all) }, index)

        /** Reads what was saved, or null when it is damaged or uses an exercise the app no longer has. */
        fun read(text: String?, all: Map<String, Exercise>): Workout? = runCatching {
            fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
            fun JSONArray.strings() = (0 until length()).map { getString(it) }
            val o = JSONObject(text!!); val rows = o.getJSONArray("items").objects()
            val chosen = rows.map { it.getString("chosen") }; val index = o.getInt("index")
            require(chosen.isNotEmpty() && index in chosen.indices && chosen.all { it in all })
            val rules = all.getValue(chosen[index]).rules
            Workout(
                if (o.isNull("routine")) null else o.getString("routine"),
                Plan(o.getString("name"), rows.map { PlanItem(it.getJSONArray("options").strings().filter { id -> id in all }, it.getInt("sets").coerceAtLeast(1), it.getString("reps"), it.getString("weight")) }),
                chosen,
                rows.map { r -> Spot(r.getInt("set").coerceAtLeast(1), Side.entries.firstOrNull { it.label == r.getString("side") }) },
                index,
                o.getJSONArray("part").let { p -> (0 until p.length()).map { i -> RepResult(p.getJSONArray(i).strings().mapNotNull { cue -> rules.firstOrNull { it.cue == cue } }) } },
                o.getJSONArray("results").objects().map { SetResult(it.getString("exercise"), it.getInt("reps"), it.getInt("good"), it.getString("fix")) },
                o.getLong("at"),
            )
        }.getOrNull()
    }
}

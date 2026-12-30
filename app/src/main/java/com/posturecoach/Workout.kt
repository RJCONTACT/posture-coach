package com.posturecoach

import com.posturecoach.core.Exercise
import com.posturecoach.core.Plan
import com.posturecoach.core.PlanItem
import com.posturecoach.core.RepResult
import com.posturecoach.core.Side
import org.json.JSONArray
import org.json.JSONObject

/** One finished set. [fix] is what to work on, or empty when nothing was wrong. */
data class SetResult(val exercise: String, val reps: Int, val good: Int, val fix: String, val weight: Double? = null)
/** Which set and side comes next in one exercise. A set past the planned number means the exercise is done. */
data class Spot(
    val set: Int = 1, val side: Side? = null,
    /** Left out for this workout. It never comes back by itself, only when the person picks it. */
    val skipped: Boolean = false,
) {
    /** Where the exercise is after this set: the other side, or the next set. */
    fun after() = if (side == Side.LEFT) copy(side = Side.RIGHT) else Spot(set + 1, side?.let { Side.LEFT })
}

/** A set that was just finished: where it was and its reps, so it can be carried on if it ended by mistake. */
data class Finished(val index: Int, val spot: Spot, val part: List<RepResult>)

/**
 * The one workout in progress. It is saved after every rep, so leaving or closing the app loses nothing.
 * The website has the same rules in session.js. Nothing here is about screens.
 */
data class Workout(
    /** The routine's id, empty for Upper Body Pull, or null for one exercise picked from the list. */
    val routine: String?,
    val plan: Plan,
    /** The exercise chosen for each item. */
    val chosen: List<String>,
    val spots: List<Spot>,
    val index: Int = 0,
    /** Reps of a set that was started but not finished. */
    val part: List<RepResult> = emptyList(),
    val results: List<SetResult> = emptyList(),
    /** The set just finished, until another one starts. */
    val last: Finished? = null,
    /** When it last changed, in milliseconds. */
    val at: Long = 0,
) {
    /** True once there is something to come back to. */
    val begun get() = results.isNotEmpty() || part.isNotEmpty()
    val spot get() = spots[index]
    fun finished(i: Int) = spots[i].set > plan.items[i].sets
    val doneCount get() = spots.indices.count(::finished)
    /** Such as "Skipped · 1 of 3 sets done". */
    fun left(i: Int): String {
        val done = spots[i].set - 1; val sets = "$done of ${plan.items[i].sets} sets done"
        return if (!skipped(i)) (if (done > 0) sets else "Not started") else if (done > 0) "Skipped · $sets" else "Skipped"
    }
    fun skipped(i: Int) = spots[i].skipped && !finished(i)
    /** The next exercise with sets left, looking past the end to ones that were jumped over. Not the skipped ones. Null when there is none. */
    val next get() = (1 until spots.size).map { (index + it) % spots.size }.firstOrNull { !finished(it) && !spots[it].skipped }
    /** Skipped or not finished, in the order of the routine. */
    val pending get() = spots.indices.filterNot(::finished)
    val canSkip get() = spots.size > 1 && (next != null || !finished(index))
    /** Leaves out what is left of this exercise. */
    fun skip() = if (finished(index)) this else copy(spots = spots.toMutableList().also { it[index] = spot.copy(skipped = true) })
    /** Goes to an exercise, also to one that was skipped. */
    fun goTo(i: Int) = copy(index = i, spots = spots.toMutableList().also { it[i] = it[i].copy(skipped = false) })
    val over get() = part.isEmpty() && doneCount == spots.size

    /** After the current set was saved: this exercise moves on to its next side or set. */
    fun kept(r: SetResult) = copy(last = Finished(index, spot, part), part = emptyList(), results = results + r, spots = spots.toMutableList().also { it[index] = spot.after() })
    /** Undoes the end of the last set. */
    fun reopened() = last?.let { l -> copy(last = null, part = l.part, index = l.index, results = results.dropLast(1), spots = spots.toMutableList().also { it[l.index] = l.spot }) }
    fun swapped(i: Int, id: String, all: Map<String, Exercise>) =
        copy(last = last?.takeIf { it.index != i }, chosen = chosen.toMutableList().also { it[i] = id }, spots = spots.toMutableList().also { it[i] = first(id, all) })

    /** The exercise for each item after the routine was changed. A swap stays, unless the new routine has that exercise in a place of its own. */
    fun chosenIn(new: Plan): List<String> {
        val planned = new.items.map { it.options.first() }
        return new.items.map { item ->
            val was = plan.items.indexOfFirst { it.options.firstOrNull() == item.options.first() }.takeIf { it >= 0 }?.let { chosen[it] }
            was?.takeIf { it == item.options.first() || it !in planned } ?: item.options.firstOrNull { it in chosen && (it == item.options.first() || it !in planned) } ?: item.options.first()
        }
    }
    /** After the routine was changed: the same exercises keep their progress. */
    fun follow(new: Plan, all: Map<String, Exercise>): Workout {
        val ids = chosenIn(new)
        return copy(last = null, plan = new, chosen = ids, spots = ids.map { id -> spots.getOrNull(chosen.indexOf(id)) ?: first(id, all) }, index = ids.indexOf(chosen[index]).coerceAtLeast(0))
    }

    fun write(): String = JSONObject().put("routine", routine ?: JSONObject.NULL).put("name", plan.name).put("index", index).put("at", at)
        .put("items", JSONArray(plan.items.mapIndexed { i, it ->
            JSONObject().put("options", JSONArray(it.options)).put("sets", it.sets).put("reps", it.reps).put("weight", it.weight)
                .put("chosen", chosen[i]).put("set", spots[i].set).put("side", spots[i].side?.label.orEmpty()).put("skipped", spots[i].skipped)
        }))
        .put("part", cues(part))
        .apply { last?.let { put("last", JSONObject().put("index", it.index).put("set", it.spot.set).put("side", it.spot.side?.label.orEmpty()).put("part", cues(it.part))) } }
        .put("results", JSONArray(results.map { JSONObject().put("exercise", it.exercise).put("reps", it.reps).put("good", it.good).put("fix", it.fix).put("weight", it.weight) }))
        .toString()

    companion object {
        private fun cues(part: List<RepResult>) = JSONArray(part.map { r -> JSONArray(r.faults.map { it.cue }) })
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
            fun spot(r: JSONObject) = Spot(r.getInt("set").coerceAtLeast(1), Side.entries.firstOrNull { it.label == r.getString("side") }, r.optBoolean("skipped"))
            fun part(r: JSONObject, i: Int) = r.getJSONArray("part").let { p ->
                val rules = all.getValue(chosen[i]).rules
                (0 until p.length()).map { n -> RepResult(p.getJSONArray(n).strings().mapNotNull { cue -> rules.firstOrNull { it.cue == cue } }) }
            }
            Workout(
                if (o.isNull("routine")) null else o.getString("routine"),
                Plan(o.getString("name"), rows.map { PlanItem(it.getJSONArray("options").strings().filter { id -> id in all }, it.getInt("sets").coerceAtLeast(1), it.getString("reps"), it.getString("weight")) }),
                chosen,
                rows.map(::spot),
                index,
                part(o, index),
                o.getJSONArray("results").objects().map { SetResult(it.getString("exercise"), it.getInt("reps"), it.getInt("good"), it.getString("fix"), it.optDouble("weight").takeUnless(Double::isNaN)) },
                o.optJSONObject("last")?.let { l -> l.getInt("index").let { Finished(it, spot(l), part(l, it)) } },
                o.getLong("at"),
            )
        }.getOrNull()
    }
}

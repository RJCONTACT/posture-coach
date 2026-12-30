package com.posturecoach.core

import kotlin.math.round

/**
 * The weight someone lifts, which they enter themselves. It is always in kilograms, and null when it was not entered.
 * With a pair of dumbbells it is the weight in one hand.
 */
object Weight {
    const val MOST = 500.0
    /** Reads what was typed. A comma works as a decimal point. Null when it is empty, zero or not a weight. */
    fun parse(text: String): Double? =
        text.trim().replace(',', '.').takeIf { it.matches(Regex("\\d{1,3}(\\.\\d*)?|\\.\\d+")) }?.toDoubleOrNull()?.let { round(it * 100) / 100 }?.takeIf { it > 0 && it <= MOST }
    /** The number alone, such as "12" or "12.5". */
    fun number(kg: Double?): String = kg?.toString()?.removeSuffix(".0").orEmpty()
    /** Such as "12.5 kg", or empty when it was not entered. */
    fun label(kg: Double?): String = if (kg == null) "" else "${number(kg)} kg"
    /** One tap up or down. Below the first step there is no weight. */
    fun step(kg: Double?, by: Double): Double? = (round(((kg ?: 0.0) + by) * 100) / 100).coerceAtMost(MOST).takeIf { it > 0 }
    /** One earlier set, such as "Set 2 last time: 40 kg, 8 reps". [set] is null when it was another set than the one coming up. [on] is its date, such as "14 December", or empty for the last time. */
    fun before(kg: Double, reps: Int, set: Int?, on: String): String =
        (listOfNotNull(set?.let { "Set $it" }, if (on.isEmpty()) "last time" else "on $on").joinToString(" ") + ": ${label(kg)}, $reps rep${if (reps == 1) "" else "s"}").replaceFirstChar { it.uppercase() }
    /** Earlier sets in words, such as "11, 9 reps at 10 kg". The weight is said once when it was the same throughout. */
    fun summary(reps: List<Int>, sides: List<String>, kg: List<Double?>): String {
        val same = kg.distinct().size == 1
        fun one(i: Int) = if (same) "${reps[i]}" else "${reps[i]} rep${if (reps[i] == 1) "" else "s"}" + if (kg[i] == null) "" else " at ${label(kg[i])}"
        val all = reps.indices.groupBy { sides[it] }.entries.joinToString("; ") { (side, sets) -> "$side ".trimStart() + sets.joinToString(", ", transform = ::one) }
        return all + if (!same) "" else " reps" + if (kg.first() == null) "" else " at ${label(kg.first())}"
    }
}

/** Nothing is lifted in these unless someone adds weight, such as with a belt or vest. */
private val Exercise.bodyweight get() = equipment.lowercase().let { e -> e == "none" || listOf("bench", "pull-up bar", "low bar", "dip bars", "back extension bench").any { it == e } }
val Exercise.weightTitle get() = if (bodyweight) "Extra weight" else "Weight"
/** Said when this exercise was done before, but never with a weight. Empty when it doesn't need one. */
val Exercise.noWeightYet get() = if (bodyweight) "" else "No weight saved yet. Add it to see it next time."
/** Says what the number means, so that everyone counts the same way. */
val Exercise.weightHint get() = when {
    bodyweight -> "The total you add, if any"
    equipment.startsWith("dumbbells") -> "In each hand, not both together"
    equipment.startsWith("barbell") -> "The bar and plates together"
    equipment.isEmpty() -> "With a dumbbell in each hand, the weight of one"
    else -> ""
}
/** Dumbbells and kettlebells go up in smaller steps than plates and machines. */
val Exercise.weightStep get() = if (equipment.startsWith("dumbbell") || equipment.startsWith("kettlebell")) 1.0 else 2.5

package com.posturecoach.core

enum class Part { HEAD, BACK, SHOULDERS, ARMS, LEGS;
    companion object {
        /** The chest and core are the figure's torso, which is drawn as one piece. */
        fun of(s: String) = when (val n = s.trim().lowercase()) { "chest", "core" -> BACK; else -> entries.firstOrNull { it.name.equals(n, true) } }
    }
}

enum class Metric(val label: String) {
    ELBOW("elbow"),          // 180 = straight arm
    UPPER_ARM("upper arm"),  // between upper arm and torso; 0 = by your side
    RAISE("raise"),          // upper arm away from hanging straight down
    LEAN("lean"),            // torso away from upright
    HIP("hip"),              // 180 = hip straight
    KNEE("knee"),            // 180 = leg straight
    ARM_GAP("arm gap"),      // difference in raise between left and right
    HEIGHT("height");        // no angle at all: only [Travel] shows the rep, as in a calf raise
}

/**
 * The part of the body that goes up or down in the picture during a rep, written as "shoulders down 30".
 * Machines and other people often hide a knee, but the shoulders of someone who squats can nearly always be seen.
 * [least] is the smallest movement that is a rep, in hundredths of the distance from hips to shoulders.
 */
data class Travel(val part: String, val down: Boolean, val least: Double)

/** The body's own left and right, whichever way the camera faces. */
enum class Side(val label: String) { LEFT("left"), RIGHT("right") }

/** OTHER means the rep belongs to a different exercise. */
enum class Kind { CHECK, SHORT_PULL, SHORT_RETURN, OTHER }

data class Rule(
    val part: Part, val cue: String, val kind: Kind = Kind.CHECK,
    val metric: Metric? = null, val moves: Boolean = false,
    val over: Boolean = true, val limit: Double = 0.0, val atEnd: Boolean = false,
)

data class Exercise(
    val id: String, val name: String, val works: Set<Part>, val camera: String,
    val animation: String, val steps: List<String>,
    val repMetric: Metric, val repFrom: Double, val repTo: Double, val rules: List<Rule>,
    /** True when a set is done once per arm or leg, written as "Sides: each". */
    val eachSide: Boolean = false,
    /** The figure's own start and end pose, for exercises that were taught rather than drawn. */
    val poses: Pair<Key, Key>? = null,
    /** What the figure holds and stands on, for exercises with their own poses. */
    val prop: Prop = Prop.NONE, val extras: Map<String, List<Double>> = emptyMap(),
    /** For the library: legs, chest, back, shoulders, arms or core. Empty for exercises people taught. */
    val group: String = "", val equipment: String = "",
    /** Exercises with the same word here can stand in for each other, such as "row". */
    val similar: String = "",
    /** The same as [works], with the chest and core on their own. */
    val muscles: Set<Muscle> = emptySet(),
    /** When given, this counts the reps, and [repMetric] only says how deep each one was. */
    val travel: Travel? = null,
) {
    val sideView get() = camera.startsWith("side", true)
    /** True when the arms make the rep, so that lifting a hand for a sign can look like one more. */
    val byArms get() = travel == null && repMetric in listOf(Metric.ELBOW, Metric.UPPER_ARM, Metric.RAISE)

    companion object {
        private val metricNames = (Metric.entries - Metric.HEIGHT).sortedByDescending { it.label.length }.joinToString("|") { it.label }
        private val rep = Regex("($metricNames) (\\d+) to (\\d+)")
        private val check = Regex("($metricNames)( moves)? (over|under) (\\d+)( at the end)?")
        private val moves = Regex("(shoulders|hips|knees|feet) (up|down) (\\d+)")
        private fun metric(s: String) = Metric.entries.first { it.label == s }

        fun parse(id: String, text: String): Exercise {
            val lines = text.lines().map { it.trim() }
            fun field(k: String) = lines.firstOrNull { it.startsWith("$k:") }?.substringAfter(':')?.trim().orEmpty()
            val travel = lines.firstNotNullOfOrNull { moves.matchEntire(it) }?.groupValues?.let { Travel(it[1], it[2] == "down", it[3].toDouble() / 100) }
            val r = lines.firstNotNullOfOrNull { rep.matchEntire(it) }?.groupValues
            require(r != null || travel != null) { "$id.md: no line like 'elbow 150 to 80' under Rep" }
            val rules = lines.filter { it.startsWith("- ") && '|' in it }.map { line ->
                val part = requireNotNull(Part.of(line.drop(2).substringBefore(':'))) { "$id.md: unknown body part in '$line'" }
                val what = line.substringAfter(':').substringBefore('|').trim()
                val cue = line.substringAfter('|').trim()
                when (what) {
                    "short pull" -> Rule(part, cue, Kind.SHORT_PULL)
                    "short return" -> Rule(part, cue, Kind.SHORT_RETURN)
                    else -> {
                        val m = requireNotNull(check.matchEntire(what)) { "$id.md: can't read the check '$what'" }.groupValues
                        Rule(part, cue, Kind.CHECK, metric(m[1]), m[2].isNotEmpty(), m[3] == "over", m[4].toDouble(), m[5].isNotEmpty())
                    }
                }
            }
            return Exercise(
                id, lines.first { it.startsWith("# ") }.drop(2),
                field("Works").split(',').mapNotNull { Part.of(it) }.toSet(),
                field("Camera").ifEmpty { "side" }, field("Animation"),
                lines.filter { it.matches(Regex("\\d+\\. .*")) }.map { it.substringAfter(". ") },
                r?.let { metric(it[1]) } ?: Metric.HEIGHT, r?.get(2)?.toDouble() ?: 0.0, r?.get(3)?.toDouble() ?: 1.0, rules, field("Sides").equals("each", true),
                Key.parse(field("Start pose"))?.let { a -> Key.parse(field("End pose"))?.let { b -> a to b } },
                Prop.entries.firstOrNull { it.name.equals(field("Holding"), true) } ?: Prop.NONE,
                listOf("Cable", "Seat", "Bench", "Arc", "Foot arc", "Other foot", "Toes", "Knees", "Turn").associateWith { k -> field(k).split(' ').mapNotNull { it.toDoubleOrNull() } }.filterValues { it.isNotEmpty() },
                field("Group").lowercase(), field("Equipment"), field("Similar").lowercase(),
                field("Works").split(',').mapNotNull { Muscle.of(it) }.toSet(), travel,
            )
        }
    }
}

/** One row of a plan file. [options] is the planned exercise followed by its swaps. */
data class PlanItem(val options: List<String>, val sets: Int, val reps: String, val weight: String)
data class Plan(val name: String, val items: List<PlanItem>) {
    companion object {
        private val row = Regex("\\d+\\. \\[(.+?)\\]\\(.*/(.+?)\\.md\\): (\\d+) x ([\\d-]+)(?:, (.*))?")
        private val link = Regex("\\(.*?/([^/]+?)\\.md\\)")
        fun parse(text: String): Plan {
            val lines = text.lines().map { it.trim() }
            val swaps = lines.filter { it.startsWith("- Instead of ") }.associate { l ->
                l.removePrefix("- Instead of ").substringBefore(':') to link.findAll(l).map { it.groupValues[1] }.toList()
            }
            return Plan(lines.first { it.startsWith("# ") }.drop(2), lines.mapNotNull { row.matchEntire(it) }.map {
                val (name, id, sets, reps, weight) = it.destructured
                PlanItem(listOf(id) + swaps[name].orEmpty(), sets.toInt(), reps, weight)
            })
        }
    }
}

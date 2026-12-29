package com.posturecoach.core

/** What an exercise trains, in more detail than [Part]: the body map shows the chest and core on their own. */
enum class Muscle { LEGS, BACK, ARMS, SHOULDERS, CHEST, CORE;
    val label get() = name.lowercase()
    companion object { fun of(s: String) = entries.firstOrNull { it.name.equals(s.trim(), true) } }
}

/** How much a routine trains each muscle. The levels are STRONG and SOME; a muscle that is not in the map is not trained. */
class Muscles(val levels: Map<Muscle, Int>) {
    /** Such as "Mostly legs" or "Arms and back". Empty when nothing is known. */
    val label: String get() {
        val strong = levels.filterValues { it == STRONG }.keys.map { it.label }
        return when {
            strong.isEmpty() -> ""
            strong.size == 1 -> if (levels.size == 1) strong[0].capital() else "Mostly ${strong[0]}"
            strong.size > 3 -> "Full body"
            else -> (strong.dropLast(1).joinToString(", ") + " and " + strong.last()).capital()
        }
    }
    companion object {
        const val SOME = 1
        const val STRONG = 2
        private fun String.capital() = replaceFirstChar { it.uppercaseChar() }
        /** [work] holds what each exercise trains and its number of sets. */
        fun of(work: List<Pair<Set<Muscle>, Int>>): Muscles {
            val sets = Muscle.entries.associateWith { m -> work.sumOf { (what, n) -> if (m in what) n else 0 } }.filterValues { it > 0 }
            val most = sets.values.maxOrNull() ?: 0
            return Muscles(sets.entries.sortedByDescending { it.value }.associate { (m, n) -> m to if (n * 2 >= most) STRONG else SOME })
        }
    }
}

/** One piece of the body map: the right half of the picture, to be mirrored for the left. [muscle] is null for hands, hips and feet, which never light up. */
class Shape(val muscle: Muscle?, val path: String)

/** The front and back of a person, 100 wide and 216 high. */
object BodyMap {
    const val WIDTH = 100
    const val HEIGHT = 216
    /** The head and neck, already in the middle. */
    const val HEAD = "M50 2 C55.25 2 59.5 7.37 59.5 14 C59.5 20.63 55.25 26 50 26 C44.75 26 40.5 20.63 40.5 14 C40.5 7.37 44.75 2 50 2 Z M47 27 L53 27 C55 27 56 28 56 30 L56 32 C56 34 55 35 53 35 L47 35 C45 35 44 34 44 32 L44 30 C44 28 45 27 47 27 Z"
    private val arm = listOf(
        Shape(Muscle.SHOULDERS, "M71 37 C80 36 84 43 82 53 C77 53 73 50 70 45 Z"),
        Shape(Muscle.ARMS, "M74 54 C77 56 81 56 83 55 C87 64 87 73 85 80 L78 80 C75 72 73 62 74 54 Z"),
        Shape(Muscle.ARMS, "M78 82 L85.5 82 C89 92 89 102 88 110 L83 110 C79 101 77 92 78 82 Z"),
        Shape(null, "M83 112 L88.5 112 C91 118 90 125 87 126 C83 124 82 118 83 112 Z"),
    )
    private val lower = listOf(
        Shape(Muscle.LEGS, "M57 165 L69 165 C73 175 70 190 67 203 L60 203 C56 190 54 176 57 165 Z"),
        Shape(null, "M60 205 L67 205 L72 213 L59 213 Z"),
    )
    val front = arm + listOf(
        Shape(Muscle.CHEST, "M51 40 C58 36 66 37 69 42 C73 50 69 59 62 60 C56 61 52 59 51 57 Z"),
        Shape(Muscle.CORE, "M51 60 L59 63 L59 72 L51 72 Z"),
        Shape(Muscle.CORE, "M51 74 L59 74 L59 84 L51 84 Z"),
        Shape(Muscle.CORE, "M51 86 L59 86 L58 100 L51 104 Z"),
        Shape(Muscle.CORE, "M61 63 C65 63 68 60 70 56 C70 70 67 80 69 94 L60.5 99 Z"),
        Shape(null, "M51 107 L69 97 C71 101 72 106 72 109 L54 118 L51 117 Z"),
        Shape(Muscle.LEGS, "M53 121 L73 111 C76 130 73 148 69 162 L58 162 C53 150 51 135 53 121 Z"),
    ) + lower
    val back = arm + listOf(
        Shape(Muscle.BACK, "M51 36 C58 37 64 38 69 40 C67 50 59 62 51 72 Z"),
        Shape(Muscle.BACK, "M70 46 C72 56 70 72 64 86 L51 91 L51 75 C59 66 66 56 70 46 Z"),
        Shape(Muscle.BACK, "M51 93 L64 88 L68 98 L51 101 Z"),
        Shape(Muscle.LEGS, "M51 103 L68 100 C74 108 73 120 66 123 C59 125 52 122 51 118 Z"),
        Shape(Muscle.LEGS, "M53 125 C59 128 68 127 73 121 C75 137 72 150 69 162 L57 162 C53 150 52 137 53 125 Z"),
    ) + lower
}

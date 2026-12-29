package com.posturecoach.core

/** An exercise in a routine as text shows it. [reps] can be a range, such as "10-12", in the routines that come with the app. */
data class Entry(val exercise: String, val sets: Int, val reps: String)
/** A routine the app has. One that comes with the app can't be changed, only copied. */
data class Known(val id: String, val name: String, val rows: List<Entry>, val builtIn: Boolean = false)

/** A routine to save. It has no id when it is new. */
data class Keep(val id: String, val name: String, val rows: List<Entry>)
/** What will be different, in words, for one routine or for the weights. */
data class Change(val title: String, val lines: List<String>)
/** Something to put right first. [options] are ids of similar exercises. [key] is what the answer to it is kept under. */
data class Problem(val key: String, val text: String, val why: String, val options: List<String> = emptyList(), val canSkip: Boolean = true)
/** What was found in a pasted answer. [found] is false when there was no routine in it at all. */
data class Check(
    val found: Boolean, val keeps: List<Keep>, val weights: Map<String, Double>, val changes: List<Change>, val problems: List<Problem>, val notes: List<String>,
) { val ready get() = problems.isEmpty() && changes.isNotEmpty() }

/** Routines as text, for an assistant such as Gemini or Claude to change, and its answer read back. Nothing here saves anything. */
object Answer {
    const val SKIP = ""
    const val LONGEST = 20_000
    private const val NAME = 30
    private const val MOST = 20
    private val SETS = 1..20
    private val REPS = 1..100

    /** What to paste into an assistant. [names] are all exercises by id, and [weights] what the person lifts now. */
    fun copy(routines: List<Known>, names: Map<String, String>, weights: Map<String, Double>): String {
        val rows = routines.joinToString("\n\n") { r ->
            "# ${r.name}\n" + r.rows.filter { it.exercise in names }.mapIndexed { i, x -> "${i + 1}. ${names[x.exercise]}: ${x.sets} x ${x.reps}" + (weights[x.exercise]?.let { ", ${Weight.label(it)}" } ?: "") }.joinToString("\n")
        }
        return """These are my workout routines from the OneMore app. Help me change them or make new ones.

How to answer:
- Put the routines in one code block, so I can copy them back into the app.
- Include only the routines you changed or added. Write each one in full, with the exercises that stay the same too.
- Begin each routine with a line like "# Routine name". Keep the name of a routine you change.
- Put each exercise on its own line, like "1. Exercise name: sets x reps, weight kg". Leave the weight out if I haven't given one.
- Use only names from my exercise list, spelled the same way.
- Use 1 to 20 sets, a single number of reps from 1 to 100, at most $MOST exercises in a routine, and kilograms.

My routines:

$rows

My exercise list: ${names.values.sorted().joinToString("; ")}

What I want: """
    }

    private class Line(val text: String, val name: String, val sets: Int, val reps: Int, val from: Int?, val rest: String, val why: String? = null)
    private class Draft(val name: String) { val lines = mutableListOf<Line>() }

    private val bullet = Regex("^(?:[-*•–]|(\\d{1,3})[.)])\\s+")
    private val item = Regex("^(.{2,60}?)[\\s:,(–—-]+(\\d{1,4})\\s*(?:sets?\\s*)?(?:x|×|of)\\s*(\\d{1,4})(.*)$", RegexOption.IGNORE_CASE)
    private val range = Regex("^\\s*(?:-|–|to)\\s*(\\d{1,4})(.*)$", RegexOption.IGNORE_CASE)
    private val time = Regex("^\\s*(?:s|secs?|seconds?|mins?|minutes?)(?![a-z])", RegexOption.IGNORE_CASE)
    private val kilos = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:kg|kilo)", RegexOption.IGNORE_CASE)
    private val unclear = Regex("\\d\\s*(?:-|–|to)\\s*\\d+(?:[.,]\\d+)?\\s*(?:kg|kilo)|\\d\\s*(?:lb|pound)", RegexOption.IGNORE_CASE)
    private val heading = Regex("^#{1,6}\\s+(.+)$")
    private val bold = Regex("^\\*\\*([^*]+)\\*\\*:?$")
    private val said = Regex("\\s*\\((?:updated|changed|new|edited|modified)\\)$", RegexOption.IGNORE_CASE)

    private fun plain(s: String) = s.replace("*", "").replace("`", "").replace("_", " ").trim()
    private fun title(s: String) = plain(s).removeSuffix(":").replace(Regex("^routine(?: name)?:\\s*", RegexOption.IGNORE_CASE), "").replace(said, "").replace(Regex("\\s+"), " ").trim()

    private fun line(raw: String): Line? {
        val text = plain(raw.replace(bullet, "")); val m = item.matchEntire(text) ?: return null
        val (name, sets, reps, after) = m.destructured
        val to = range.matchEntire(after); val top = to?.groupValues?.get(1)?.toInt(); val rest = to?.groupValues?.get(2) ?: after
        val why = if (time.containsMatchIn(rest)) "OneMore counts reps, not time." else if (Regex("^[.,]\\d").containsMatchIn(rest)) "Reps must be a whole number." else null
        return Line(text, name.trim(), sets.toInt(), top ?: reps.toInt(), if (top != null) reps.toInt() else null, rest, why)
    }

    /** Finds the routines, whatever else the assistant wrote around them. */
    private fun read(text: String, routines: Set<String>, exercises: Set<String>): List<Draft> {
        val all = text.take(LONGEST).lines().map { it.trim().removePrefix(">").trim() }.filter { it.length <= 200 }
        val found = mutableListOf<Draft>(); var now: Draft? = null; var together = false
        fun begin(name: String) { now = Draft(name).also { found += it }; together = true }
        all.forEachIndexed { i, raw ->
            val row = if (heading.matches(raw)) null else line(raw)
            val name = (heading.matchEntire(raw) ?: bold.matchEntire(raw))?.let { title(it.groupValues[1]) }
            when {
                raw.isEmpty() -> if (now?.lines?.isNotEmpty() == true) together = false
                raw.startsWith("```") -> together = false
                row != null -> { if (now == null) begin(""); now!!.lines += row; together = true }
                // Some answers have a heading such as "Exercises" between the name and the list.
                name != null -> if (name.lowercase() !in listOf("workout", "exercises")) begin(name)
                title(raw).lowercase() in routines -> begin(title(raw))
                // Copying from the screen can lose the # sign. A short line right above an exercise is still a name.
                !bullet.containsMatchIn(raw) && raw.last() !in ".!?:" && title(raw).let { it.length <= NAME && it.count { c -> c == ' ' } < 6 } && all.drop(i + 1).firstOrNull { it.isNotEmpty() }?.let(::line) != null -> begin(title(raw))
                now != null && (words(raw.replace(bullet, "")) in exercises || together && bullet.find(raw)?.groupValues?.get(1)?.isNotEmpty() == true) ->
                    now!!.lines += plain(raw.replace(bullet, "")).let { Line(it, it, 0, 0, null, "", "It has no sets and reps, such as 3 x 10.") }
            }
        }
        return found.filter { it.lines.isNotEmpty() }
    }

    /** The same for "Push-Ups" and "push up", and for "Squat, Barbell Back" and "Barbell Back Squat". */
    private fun words(name: String) = plain(name).lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        .map { when (it) { "db" -> "dumbbell"; "bb" -> "barbell"; else -> if (it.length > 2 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it } }.sorted().joinToString(" ")

    /** The three exercises whose names look most like this one. */
    private fun similar(name: String, names: Map<String, String>): List<String> {
        fun parts(s: String) = words(s).split(" ").flatMap { w -> " $w ".windowed(2) }.toSet()
        val a = parts(name)
        return names.map { (id, n) -> val b = parts(n); id to 2.0 * a.count { it in b } / (a.size + b.size) }.sortedByDescending { it.second }.let { all -> all.filter { it.second > .3 && it.second > all[0].second * .6 } }.take(3).map { it.first }
    }

    private fun amount(sets: Int, reps: String) = "$sets ${if (sets == 1) "set" else "sets"} of $reps"

    /** Compares an assistant's answer with what the app has. [choices] are the person's answers to problems: an exercise id, or [SKIP]. */
    fun check(text: String, routines: List<Known>, names: Map<String, String>, weights: Map<String, Double>, choices: Map<String, String> = emptyMap()): Check {
        val byWords = names.entries.associate { (id, n) -> words(n) to id }
        val drafts = read(text, routines.map { it.name.lowercase() }.toSet(), byWords.keys)
        val problems = mutableListOf<Problem>(); val notes = mutableListOf<String>(); val keeps = mutableListOf<Pair<Keep, Change>>(); val lifts = mutableMapOf<String, Double>()
        if (text.length > LONGEST) notes += "The text is very long. Only the first part was read."
        for (d in drafts) {
            val name = d.name.take(NAME).trim(); val rows = mutableListOf<Entry>(); val written = mutableListOf<Entry>(); var ranges = false
            if (d.name.isEmpty()) problems += Problem("name", d.lines[0].text, "This routine has no name. Add a line above it, such as # Leg day.", canSkip = false)
            if (d.name.length > NAME) notes += "$name: the name was shortened to $NAME characters."
            for (l in d.lines) {
                val unread = "line ${l.text}"
                if (choices[unread] == SKIP) continue
                if (l.why != null) { problems += Problem(unread, l.text, l.why); continue }
                val key = "exercise ${words(l.name)}"
                val id = byWords[words(l.name)] ?: choices[key]?.takeIf { it == SKIP || it in names }
                if (id == SKIP) continue
                if (id == null) { problems += Problem(key, l.text, "OneMore doesn't have this exercise.", similar(l.name, names)); continue }
                val why = if (l.sets !in SETS) "Sets must be between 1 and 20." else if (l.reps !in REPS) "Reps must be between 1 and 100." else null
                if (why != null) { problems += Problem(unread, l.text, why); continue }
                if (rows.any { it.exercise == id }) { notes += "$name: ${names[id]} was there twice. The first one is used."; continue }
                rows += Entry(id, l.sets, "${l.reps}"); written += Entry(id, l.sets, if (l.from == null) "${l.reps}" else "${l.from}-${l.reps}"); ranges = ranges || l.from != null
                if (unclear.containsMatchIn(l.rest)) notes += "${names[id]}: the weight was not saved. It has to be one number in kg."
                else kilos.find(l.rest)?.let { m ->
                    val kg = Weight.parse(m.groupValues[1])
                    if (kg == null) notes += "${names[id]}: the weight was not saved. It has to be between 0 and 500 kg."
                    else { if (lifts[id]?.let { it != kg } == true) notes += "${names[id]} has two weights. The last one is used, ${Weight.label(kg)}."; lifts[id] = kg }
                }
            }
            if (rows.isEmpty() || name.isEmpty()) continue
            if (rows.size > MOST) { problems += Problem("many $name", name, "A routine can have up to $MOST exercises. This one has ${rows.size}.", canSkip = false); continue }
            fun known(n: String, own: Boolean) = routines.firstOrNull { it.builtIn != own && it.name.equals(n, true) }
            val given = if (known(name, true) == null) known(name, false) else null
            if (given != null && given.rows.filter { it.exercise in names } == written) continue
            // The app's own routines stay as they are, so a changed one becomes a copy.
            val called = if (given == null) name else "My ${given.name}".take(NAME).trim()
            if (given != null) notes += "${given.name} comes with the app and stays as it is. Your version is saved as $called."
            if (ranges) notes += "$called: of a range such as 10-12 reps, the higher number is saved."
            val old = known(called, true); val before = old?.rows?.filter { it.exercise in names }
            // Compared with what the person knows it as, so a first copy shows only what is different.
            val shown = before ?: given?.rows?.filter { it.exercise in names }
            val lines = if (shown == null) rows.map { "${names[it.exercise]}: ${amount(it.sets, it.reps)}" } else buildList {
                val compare = if (before == null) written else rows
                for (r in compare) { val was = shown.firstOrNull { it.exercise == r.exercise }
                    if (was == null) add("${names[r.exercise]}: added, ${amount(r.sets, r.reps)}") else if (was != r) add("${names[r.exercise]}: ${amount(r.sets, r.reps)}, was ${amount(was.sets, was.reps)}") }
                for (r in shown) if (compare.none { it.exercise == r.exercise }) add("${names[r.exercise]}: removed")
                val both = compare.map { it.exercise }.filter { id -> shown.any { it.exercise == id } }
                if (both != shown.map { it.exercise }.filter { it in both }) add("The order is different")
            }
            if (before == rows) continue
            if (keeps.removeAll { it.first.name.equals(called, true) }) notes += "$called was there twice. The last one is used."
            keeps += Keep(old?.id.orEmpty(), old?.name ?: called, rows) to Change("${old?.name ?: called} (${if (old == null) "new" else "changed"})", lines)
        }
        val lifted = lifts.filter { (id, kg) -> weights[id] != kg }
        val changes = keeps.map { it.second } + if (lifted.isEmpty()) emptyList() else listOf(Change("Weights", lifted.map { (id, kg) -> "${names[id]}: ${Weight.label(kg)}" + (weights[id]?.let { ", was ${Weight.label(it)}" } ?: "") }))
        return Check(drafts.isNotEmpty(), keeps.map { it.first }, lifted, changes, problems.distinctBy { it.key }, notes.distinct())
    }
}

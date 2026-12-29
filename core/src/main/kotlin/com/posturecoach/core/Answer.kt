package com.posturecoach.core

/** An exercise in a routine as text shows it. [reps] can be a range, such as "10-12", in the routines that come with the app. */
data class Entry(val exercise: String, val sets: Int, val reps: String)
/** A routine the app has. One that comes with the app can't be changed, only copied. */
data class Known(val id: String, val name: String, val rows: List<Entry>, val builtIn: Boolean = false)

/** A routine to save. It has no id when it is new. */
data class Keep(val id: String, val name: String, val rows: List<Entry>)
/** An exercise on one side of a comparison, with the weight the person lifts, if any. */
data class Item(val exercise: String, val sets: Int, val reps: String, val kg: Double? = null)

enum class RowKind { SAME, CHANGED, SWAPPED, NEW, REMOVED, PROBLEM }
/** EXERCISE: the app doesn't have it. TIME: it doesn't, and the answer gives a time. AMOUNT: its sets or reps can't be used. */
enum class Trouble { EXERCISE, TIME, AMOUNT }
/**
 * Something to put right first. [key] is what the answer to it is kept under: an exercise id for EXERCISE and TIME, or an [Answer.amount] for AMOUNT.
 * [options] are ids of similar exercises, best first. [sets] and [reps] are what to start from for AMOUNT.
 */
data class Problem(val key: String, val trouble: Trouble, val text: String, val why: String, val options: List<String> = emptyList(), val sets: Int = 3, val reps: Int = 12)
/**
 * One line of a preview. [was] is how it is now, and [now] how it would be. [undo] are the keys to answer to put it back, and [out] the key that leaves it out.
 * [written] is what the answer called it, when the app has it under another name.
 */
data class Row(val kind: RowKind, val was: Item?, val now: Item?, val undo: List<String> = emptyList(), val out: String = "", val problem: Problem? = null, val written: String = "")

/** What an answer would do to one routine. */
data class Preview(
    /** Tells the routines in one answer apart. */
    val key: String,
    /** Empty when it is saved as a new routine. */
    val id: String, val name: String,
    /** The app's own routine that this is a changed copy of, or empty. */
    val copyOf: String,
    val rows: List<Row>, val before: List<Item>, val after: List<Item>,
    val reordered: Boolean,
    /** True when a routine the person has shares no exercise with the answer. Then [free] is a name to keep both. */
    val replaces: Boolean, val free: String,
    /** How many exercises there are over the most a routine can have. */
    val over: Int,
    /** True when the app has few of the exercises, but knows a close match for each. */
    val matches: Boolean,
    /** What to save. Null when only weights are different, or nothing is. */
    val keep: Keep?, val weights: Map<String, Double>, val notes: List<String>,
) {
    /** True for a routine that the person doesn't have in any form. */
    val fresh get() = before.isEmpty()
    val problems get() = rows.count { it.problem != null } + if (over > 0) 1 else 0
    val changes get() = rows.count { it.kind != RowKind.SAME && it.kind != RowKind.PROBLEM } + if (reordered) 1 else 0
    val ready get() = problems == 0 && changes > 0 && after.isNotEmpty()
    /** The answer kept next to the routine it would have replaced. */
    val asNew get() = keep?.copy(id = "", name = free)
}
/** What was found in a pasted answer. [found] is false when there was no routine in it at all. [same] are the routines that stay as they are. */
data class Check(val found: Boolean, val previews: List<Preview>, val same: List<String>, val notes: List<String>)

/** Routines as text, for an assistant such as Gemini or Claude to change, and its answer read back. Nothing here saves anything. */
object Answer {
    const val SKIP = ""
    const val LONGEST = 20_000
    private const val NAME = 30
    const val MOST = 20
    private const val TIMED = "OneMore counts reps, not time."
    private val SETS = 1..20
    private val REPS = 1..100

    /** The routines alone, as an assistant should write them. */
    fun text(routines: List<Known>, names: Map<String, String>, weights: Map<String, Double>) = routines.joinToString("\n\n") { r ->
        "# ${r.name}\n" + r.rows.filter { it.exercise in names }.mapIndexed { i, x -> "${i + 1}. ${names[x.exercise]}: ${x.sets} x ${x.reps}" + (weights[x.exercise]?.let { ", ${Weight.label(it)}" } ?: "") }.joinToString("\n")
    }

    /** Asks for the same routines again, after an answer with [unknown] exercises. */
    fun again(unknown: List<String>, names: Map<String, String>) =
        "The OneMore app doesn't have these exercises: ${unknown.joinToString("; ")}.\n\nPlease write the routine again in the same way, in one code block, with only exercises from this list, spelled the same way: ${names.values.sorted().joinToString("; ")}"

    /** What to paste into an assistant. [names] are all exercises by id, and [weights] what the person lifts now. */
    fun copy(routines: List<Known>, names: Map<String, String>, weights: Map<String, Double>): String {
        return """These are my workout routines from the OneMore app. Help me change them or make new ones.

How to answer:
- Put the routines in one code block, so I can copy them back into the app.
- Include only the routines you changed or added. Write each one in full, with the exercises that stay the same too.
- Begin each routine with a line like "# Routine name". Keep the name of a routine you change.
- Put each exercise on its own line, like "1. Exercise name: sets x reps, weight kg". Leave the weight out if I haven't given one.
- Use only names from my exercise list, spelled the same way.
- Use 1 to 20 sets, a single number of reps from 1 to 100, at most $MOST exercises in a routine, and kilograms.

My routines:

${text(routines, names, weights)}

My exercise list: ${names.values.sorted().joinToString("; ")}

What I want: """
    }

    private class Line(val text: String, val name: String, val sets: Int, val reps: Int, val from: Int?, val rest: String, val why: String? = null, val timed: Boolean = false)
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
        val timed = time.containsMatchIn(rest); val n = top ?: reps.toInt()
        val why = when { timed -> TIMED; Regex("^[.,]\\d").containsMatchIn(rest) -> "Reps must be a whole number."; sets.toInt() !in SETS -> "Sets must be between 1 and 20."; n !in REPS -> "Reps must be between 1 and 100."; else -> null }
        return Line(text, name.trim(), sets.toInt(), n, if (top != null) reps.toInt() else null, rest, why, timed)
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
                    now!!.lines += plain(raw.replace(bullet, "")).let { Line(it, it, 0, 0, null, "", "The answer has no sets and reps for this one.") }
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
        return names.map { (id, n) -> val b = parts(n); id to 2.0 * a.count { it in b } / (a.size + b.size) }.sortedByDescending { it.second }.let { all -> all.filter { it.second > .3 && it.second > all[0].second * .7 } }.take(3).map { it.first }
    }

    /** The answer to an AMOUNT problem. */
    fun amount(sets: Int, reps: Int) = "${sets}x$reps"
    private fun amountOf(choice: String?) = choice?.split("x")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 && it[0] in SETS && it[1] in REPS }
    private fun top(reps: String) = reps.substringAfterLast('-').trim()

    /** A line of the answer, once it is known which exercise it is. */
    private class Got(val item: Entry?, val problem: Problem?, val written: String, val out: String, val unknown: Boolean, /** The exercise that a problem is about, if the app has it. */ val about: String = "")

    /**
     * Compares an assistant's answer with what the app has. [choices] are the person's answers: to a [Problem], an exercise id, an [amount] or [SKIP]; to a key
     * in [Row.undo] or [Row.out], or "drop" and the key of a [Preview], anything. [asked] is the routine that was copied, for an answer that doesn't name one.
     */
    fun check(text: String, routines: List<Known>, names: Map<String, String>, weights: Map<String, Double>, choices: Map<String, String> = emptyMap(), asked: String = ""): Check {
        val byWords = names.entries.associate { (id, n) -> words(n) to id }
        val all = read(text, routines.map { it.name.lowercase() }.toSet(), byWords.keys)
        val notes = mutableListOf<String>(); if (text.length > LONGEST) notes += "The text is very long. Only the first part was read."
        fun entries(r: Known) = r.rows.filter { it.exercise in names }
        fun known(n: String, own: Boolean) = routines.firstOrNull { it.builtIn != own && it.name.equals(n, true) }
        fun free(n: String): String { val taken = routines.map { it.name.lowercase() }; if (n.lowercase() !in taken) return n
            for (i in 2..99) { val t = "${n.take(NAME - 3).trim()} $i"; if (t.lowercase() !in taken) return t }; return n }

        class Found(val name: String, val lines: List<Line>, val notes: List<String>)
        val drafts = all.map { d ->
            val more = mutableListOf<String>()
            val name = d.name.take(NAME).trim().ifEmpty { if (all.size == 1 && asked.isNotEmpty()) asked else free("New routine").also { more += "The answer has no name for this routine, so it is called $it." } }
            if (d.name.length > NAME) more += "The name was shortened to $NAME characters."
            Found(name, d.lines, more)
        }
        // The last one counts when a routine is there twice.
        val once = drafts.filterIndexed { i, d -> drafts.drop(i + 1).none { it.name.equals(d.name, true) }.also { if (!it) notes += "${d.name} was there twice. The last one is used." } }

        // Weights belong to an exercise, not to a routine, so they are read from the whole answer first.
        val lifts = mutableMapOf<String, Double>(); val said = mutableMapOf<String, String>()
        val undone = choices.keys.filter { it.startsWith("undo ") }.map { it.substringAfterLast(' ') }.toSet()
        for (l in once.filter { "drop ${it.name.lowercase()}" !in choices }.flatMap { it.lines }) {
            val id = byWords[words(l.name)] ?: choices["exercise ${words(l.name)}"]?.takeIf { it in names } ?: continue
            if (choices["line ${l.text}"] == SKIP || id in undone) continue
            if (unclear.containsMatchIn(l.rest)) said[id] = "${names[id]}: the weight was not saved. It has to be one number in kg."
            else kilos.find(l.rest)?.let { m ->
                val kg = Weight.parse(m.groupValues[1])
                if (kg == null) said[id] = "${names[id]}: the weight was not saved. It has to be between 0 and 500 kg."
                else { if (lifts[id]?.let { it != kg } == true) said[id] = "${names[id]} has two weights. The last one is used, ${Weight.label(kg)}."; lifts[id] = kg }
            }
        }

        val previews = once.mapNotNull { d ->
            val key = d.name.lowercase(); if ("drop $key" in choices) return@mapNotNull null
            val more = d.notes.toMutableList(); var touched = false
            val given = if (known(d.name, true) == null) known(d.name, false) else null
            // The app's own routines stay as they are, so a changed one becomes a copy.
            val called = if (given == null) d.name else "My ${given.name}".take(NAME).trim()
            val old = known(called, true); val before = (old ?: given)?.let(::entries).orEmpty()
            val rows = mutableListOf<Got>(); var ranges = false
            for (l in d.lines) {
                val line = "line ${l.text}"; val name = "exercise ${words(l.name)}"; val has = byWords[words(l.name)]
                val id = has ?: choices[name]?.takeIf { it == SKIP || it in names }
                if (choices[line] == SKIP || id == SKIP) { touched = true; continue }
                if (id != null && "out $key $id" in choices) { touched = true; continue }
                if (id == null) {
                    val used = rows.mapNotNull { it.item?.exercise } + d.lines.mapNotNull { byWords[words(it.name)] }
                    rows += Got(null, if (l.timed) Problem(name, Trouble.TIME, l.text.replaceFirst(":", ","), TIMED) else Problem(name, Trouble.EXERCISE, l.name, "OneMore doesn't have this exercise.", similar(l.name, names).filter { it !in used }), l.name, name, true); continue
                }
                if (rows.any { it.item?.exercise == id }) { more += "${names[id]} was there twice. The first one is used."; continue }
                val chosen = amountOf(choices[line]); val written = if (has == null) l.name else ""
                if (l.why != null && chosen == null) {
                    val was = before.firstOrNull { it.exercise == id }
                    rows += Got(null, Problem(line, Trouble.AMOUNT, names.getValue(id), l.why, sets = l.sets.takeIf { it in SETS } ?: was?.sets ?: 3, reps = l.reps.takeIf { it in REPS && !l.timed } ?: was?.let { top(it.reps).toIntOrNull() } ?: 12), written, line, has == null, id); continue
                }
                if (l.from != null) ranges = true
                // Only the app's own routines have ranges, so only a comparison with those needs one.
                rows += Got(Entry(id, chosen?.get(0) ?: l.sets, if (chosen != null) "${chosen[1]}" else if (l.from == null || old != null || given == null) "${l.reps}" else "${l.from}-${l.reps}"), null, written, "out $key $id", has == null)
            }
            // Closest matches for many exercises at once must not be the same one twice.
            val unknown = rows.count { it.unknown }; val used = mutableSetOf<String>()
            if (unknown >= 3 && unknown * 2 > rows.size) rows.forEachIndexed { i, r -> r.problem?.takeIf { it.trouble == Trouble.EXERCISE }?.let { p ->
                val best = p.options.firstOrNull { it !in used } ?: return@let
                used += best; rows[i] = Got(null, p.copy(options = listOf(best) + (p.options - best)), r.written, r.out, true)
            } }
            val open = rows.mapNotNull { it.problem }
            val matches = unknown >= 3 && unknown * 2 > rows.size && open.isNotEmpty() && open.all { it.trouble == Trouble.EXERCISE && it.options.isNotEmpty() } && open.distinctBy { it.options[0] }.size == open.size

            // What the person put back, line by line.
            fun undo(id: String) = "undo $key $id"
            val kept = rows.mapNotNull { r ->
                val e = r.item ?: return@mapNotNull r; val was = before.firstOrNull { it.exercise == e.exercise }
                if (undo(e.exercise) !in choices) r else { touched = true; if (was == null) null else Got(was, null, "", r.out, false) }
            }.toMutableList()
            before.forEachIndexed { i, b -> if (undo(b.exercise) in choices && kept.none { it.item?.exercise == b.exercise }) {
                touched = true; val at = before.take(i).reversed().firstNotNullOfOrNull { p -> kept.indexOfFirst { it.item?.exercise == p.exercise }.takeIf { it >= 0 } }
                kept.add((at ?: -1) + 1, Got(b, null, "", "out $key ${b.exercise}", false))
            } }

            fun was(e: Entry) = Item(e.exercise, e.sets, e.reps, weights[e.exercise])
            val items = kept.mapNotNull { it.item }; val differs = items != before
            fun now(e: Entry) = Item(e.exercise, e.sets, if (differs) top(e.reps) else e.reps, lifts[e.exercise] ?: weights[e.exercise])
            val stays = kept.map { it.item?.exercise ?: it.about }.toSet(); val gone = before.filter { it.exercise !in stays }.toMutableList()
            val lines = kept.mapIndexed { i, r ->
                val place = before.getOrNull(i)
                // Until it is put right, a problem stands for the exercise it is about or takes the place of, so that one isn't shown as removed.
                val e = r.item ?: return@mapIndexed Row(RowKind.PROBLEM, (before.firstOrNull { it.exercise == r.about } ?: place?.takeIf { r.about.isEmpty() && gone.remove(it) })?.let(::was), null, out = r.out, problem = r.problem, written = r.written)
                val b = before.firstOrNull { it.exercise == e.exercise }
                when {
                    b != null -> if (b == e && was(b).kg == now(e).kg) Row(RowKind.SAME, was(b), now(e), out = r.out, written = r.written) else Row(RowKind.CHANGED, was(b), now(e), listOf(undo(e.exercise)), r.out, written = r.written)
                    place != null && gone.remove(place) -> Row(RowKind.SWAPPED, was(place), now(e), listOf(undo(e.exercise), undo(place.exercise)), r.out, written = r.written)
                    else -> Row(RowKind.NEW, null, now(e), listOf(undo(e.exercise)), r.out, written = r.written)
                }
            } + gone.map { Row(RowKind.REMOVED, was(it), null, listOf(undo(it.exercise))) }

            val both = items.map { it.exercise }.filter { id -> before.any { it.exercise == id } }
            val reordered = both != before.map { it.exercise }.filter { it in both }
            if (!differs && !touched && lines.all { it.kind == RowKind.SAME }) return@mapNotNull null
            if (lines.isEmpty()) return@mapNotNull null
            if (given != null && differs) more += "${given.name} comes with the app and stays as it is. Your version is saved as $called."
            if (ranges && differs) more += "Of a range such as 10-12 reps, the higher number is saved."
            items.forEach { e -> said[e.exercise]?.let { more += it } }
            val name = if (differs) old?.name ?: called else (old ?: given)?.name ?: called
            Preview(
                key, old?.id.orEmpty(), name, if (old == null && differs) given?.name.orEmpty() else "", lines, before.map(::was), items.map(::now), reordered,
                old != null && before.size > 1 && items.isNotEmpty() && both.isEmpty() && !touched, free(name), (kept.size - MOST).coerceAtLeast(0), matches,
                if (differs && items.isNotEmpty()) Keep(old?.id.orEmpty(), old?.name ?: called, items.map { it.copy(reps = top(it.reps)) }) else null,
                items.mapNotNull { e -> lifts[e.exercise]?.takeIf { it != weights[e.exercise] }?.let { e.exercise to it } }.toMap(), more.distinct(),
            )
        }
        return Check(all.isNotEmpty(), previews, routines.map { it.name }.filter { n -> previews.none { p -> p.name.equals(n, true) } }, notes.distinct())
    }
}

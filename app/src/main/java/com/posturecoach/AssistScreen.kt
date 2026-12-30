package com.posturecoach

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.posturecoach.core.*

private fun Modifier.spoken() = semantics { liveRegion = LiveRegionMode.Polite }
@Composable private fun Wrong(text: String, modifier: Modifier = Modifier) = Text(text, modifier.spoken(), color = Palette.wrong)
private fun many(n: Int, what: String) = "$n $what" + if (n == 1) "" else "s"

/** The colours of a line in a preview, and the word that goes with them, so nothing is told by colour alone. */
private enum class Look(val word: String, val fill: Color, val edge: Color, val tag: Color) {
    CHANGED("Changed", Color(0xFF0F1F3D), Color(0xFF4A7FD6), Color(0xFF8DB9FF)), NEW("New", Color(0xFF0F2219), Color(0xFF3F8F64), Color(0xFF7EE2A8)),
    PROBLEM("Problem", Color(0xFF2A1213), Color(0xFFB04A45), Color(0xFFFF8178)), REMOVED("Removed", Color(0xFF0B0D12), Color(0xFF2B3342), Color(0xFFA6B0C3))
}
@Composable private fun Tag(look: Look, text: String = look.word) = Text(text, Modifier.clip(CircleShape).background(look.tag).padding(horizontal = 10.dp, vertical = 3.dp), color = Palette.well, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
private fun Modifier.lit(look: Look, corner: Int) = fillMaxWidth().clip(RoundedCornerShape(corner.dp)).background(look.fill).border(1.5.dp, look.edge, RoundedCornerShape(corner.dp))

internal class Reach(private val context: Context) {
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    fun copy(text: String, label: String = "OneMore routines") = runCatching { clipboard.setPrimaryClip(ClipData.newPlainText(label, text)) }.isSuccess
    fun paste() = runCatching { clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() }.getOrNull()
    /** Opens the assistant's app, or its website in the browser. OneMore itself never goes online. */
    fun open(a: Assistant): Boolean {
        val app = context.packageManager.getLaunchIntentForPackage(a.app)
        return listOfNotNull(app, Intent(Intent.ACTION_VIEW, Uri.parse(a.site))).any { runCatching { context.startActivity(it) }.isSuccess }
    }
}
@Composable internal fun reach() = LocalContext.current.let { remember(it) { Reach(it) } }

/** Changes routines with an assistant such as Gemini or Claude: the text goes out, the answer comes back, and every change is shown before it is saved. */
@Composable
internal fun Assist(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    val p = m.preview; val c = m.check
    when { p != null -> key(p.key) { Changes(m, p) }; c != null -> Several(m, c); else -> TextPage(m) }
}

/** The routine as text, to copy out, and the same box for the answer. */
@Composable
private fun ColumnScope.TextPage(m: CoachModel) {
    val reach = reach()
    var said by remember { mutableStateOf("") }
    var nothing by remember { mutableStateOf("") }
    val only = m.asking?.name
    Back(if (only == null) "All routines" else "Back to routine") { m.back() }
    BoxWithConstraints(Modifier.weight(1f)) {
        val tall = maxHeight
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = tall)) {
            Title("Change with AI")
            Quiet(if (m.answered && m.answerError == null) "Your answer is in. See what changes before you save." else "Copy your ${if (only == null) "routines" else "routine"}, ask for your change, then paste the answer here.", Modifier.padding(top = 10.dp, bottom = 12.dp))
            Column(Modifier.card().padding(16.dp)) {
                Heading(only ?: "All your routines", Modifier.padding(bottom = 12.dp))
                val bad = m.answerError != null
                BasicTextField(
                    m.answer, { nothing = ""; said = ""; m.answerWith(it) },
                    Modifier.fillMaxWidth().heightIn(min = 172.dp, max = 300.dp).clip(RoundedCornerShape(12.dp)).background(Palette.well).border(1.5.dp, if (bad) Look.PROBLEM.tag else Palette.quiet, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 14.dp)
                        .semantics { contentDescription = "Your routine, or the assistant's answer" },
                    textStyle = LocalTextStyle.current.copy(color = Palette.text, fontSize = 16.sp, lineHeight = 25.sp), cursorBrush = SolidColor(Palette.accent),
                )
                m.answerError?.let { Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(6.dp)) { Tag(Look.PROBLEM); Text(it, Modifier.spoken(), lineHeight = 23.sp) } }
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                    Pill("Copy", Modifier.weight(1f), icon = Icon.COPY) { nothing = ""; said = if (reach.copy(m.question())) "Copied. Now paste it into Gemini or Claude and say what to change." else "This could not be copied. Try again." }
                    Pill("Paste", Modifier.weight(1f), icon = Icon.PASTE) {
                        val text = reach.paste(); said = ""
                        nothing = if (text.isNullOrBlank()) "There is no text to paste yet." else if (text == m.question()) "This is still what you copied. Paste it into Gemini or Claude first, then copy the answer." else { m.answerWith(text); "" }
                    }
                }
                if (said.isNotEmpty()) Text(said, Modifier.padding(top = 12.dp).spoken(), color = Palette.accent)
                if (nothing.isNotEmpty()) Wrong(nothing, Modifier.padding(top = 12.dp))
            }
            if (m.answered) Big("See changes", Modifier.padding(top = 12.dp)) { m.checkAnswer() }
            Spacer(Modifier.height(24.dp)); Spacer(Modifier.weight(1f))
            Text("Ask for your change in", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
                Assistant.entries.forEach { a -> Button(
                    { m.opened(a); nothing = if (reach.open(a)) "" else "${a.label} could not be opened. Open it yourself, then paste there." }, Modifier.weight(1f).heightIn(min = 56.dp), shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.tint, contentColor = Palette.onTint),
                ) { Draw(a.icon, 20.dp, Color.White, Modifier.padding(end = 10.dp)); Text("Open ${a.label}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) } }
            }
            Quiet("What you paste there goes to that company. Your history is not copied.", Modifier.padding(bottom = 16.dp))
        }
    }
}

/** The list of routines in an answer that has more than one. */
@Composable
private fun ColumnScope.Several(m: CoachModel, c: Check) {
    Back("Back to the answer") { m.back() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Title("Check your routines"); Quiet("Nothing is saved yet. Tap a routine to see its changes.", Modifier.padding(top = 10.dp, bottom = 12.dp))
        c.previews.forEach { p ->
            val look = if (p.problems > 0) Look.PROBLEM else if (p.fresh) Look.NEW else Look.CHANGED
            Row(Modifier.padding(bottom = 10.dp).lit(look, 28).clickable { m.view(p) }.padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Body(m.muscles(p.after), 25.dp)
                Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                    Tag(look); Text(p.name, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold); Quiet(about(m, p))
                }
                Draw(Icon.NEXT, 16.dp, Palette.quiet)
            }
        }
        if (c.same.isNotEmpty()) {
            Heading("Staying the same", Modifier.padding(start = 4.dp, top = 12.dp, bottom = 10.dp))
            Column(Modifier.card().padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(6.dp)) { c.same.forEach { Quiet(it) } }
        }
        c.notes.forEach { Quiet(it, Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) }
        m.answerError?.let { Wrong(it, Modifier.padding(vertical = 8.dp)) }
        Spacer(Modifier.height(12.dp))
    }
    Spacer(Modifier.height(12.dp)); val ready = c.previews.filter { it.ready }; val wrong = c.previews.sumOf { it.problems }
    if (wrong > 0) Big("Fix ${many(wrong, "problem")}") { m.view(c.previews.first { it.problems > 0 }) }
    else Big(if (ready.isEmpty()) "Nothing to save" else if (ready.size == 1) "Save ${ready[0].name}" else "Save all ${ready.size} routines", enabled = ready.isNotEmpty()) { m.keepAnswer(ready) }
    if (wrong > 0 && ready.isNotEmpty()) Pill("Save only the ${if (ready.size == 1) "one" else "${ready.size}"} that ${if (ready.size == 1) "is" else "are"} ready", Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 58.dp)) { m.keepAnswer(ready) }
    Link("Discard changes") { m.discard() }
}

private fun about(m: CoachModel, p: Preview): String {
    val copy = if (p.copyOf.isEmpty()) "" else ". Saved as your own copy, the original stays."
    if (p.problems > 0) return "${many(p.problems, "problem")} to fix" + copy
    if (p.fresh) return many(p.after.size, "exercise")
    if (p.replaces) return "Every exercise is new. " + if (m.replaces(p)) "It replaces your ${many(p.before.size, "exercise")}." else "Saved as ${p.free}, yours stays."
    val kinds = listOf(RowKind.CHANGED to "changed", RowKind.SWAPPED to "swapped", RowKind.NEW to "new", RowKind.REMOVED to "removed")
    return (kinds.mapNotNull { (k, word) -> p.rows.count { it.kind == k }.takeIf { it > 0 }?.let { "$it $word" } } + if (p.reordered) listOf("new order") else emptyList()).joinToString(", ") + copy
}

private fun CoachModel.muscles(items: List<Item>) = Muscles.of(items.map { exercises.getValue(it.exercise).muscles to it.sets })
private fun CoachModel.name(i: Item) = exercises.getValue(i.exercise).name
private fun Item.amount() = "${if (sets == 1) "1 set" else "$sets sets"} of $reps"
private fun Item.about() = amount() + (kg?.let { " · ${Weight.label(it)}" } ?: "")

/** Two ways to see the same thing, or two things to choose from. */
@Composable
internal fun <T> Sides(all: List<Pair<T, String>>, now: T, modifier: Modifier = Modifier, choose: (T) -> Unit) = Row(modifier.fillMaxWidth().clip(CircleShape).background(Palette.tint).padding(4.dp)) {
    for ((id, word) in all) Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(if (now == id) Palette.accent else Color.Transparent).selectable(now == id, role = Role.Tab) { choose(id) }, Alignment.Center) {
        Text(word, color = if (now == id) Color(0xFF00183D) else Palette.onTint, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** One routine as it would be, in the same layout as the routine itself. */
@Composable
private fun ColumnScope.Changes(m: CoachModel, p: Preview) {
    val reach = reach()
    var asked by remember { mutableStateOf("") }
    var before by remember { mutableStateOf(false) }
    // A new routine has nothing before it, and neither has a list that still has to be put right.
    val special = p.matches || p.over > 0; val two = !p.fresh && !special; val one = two && m.oneAtATime
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Back(if (m.several) "All changes" else "Back to the answer", Modifier.weight(1f, false).padding(end = 10.dp)) { m.back() }
        if (two) Row(Modifier.clip(CircleShape).background(Palette.tint)) {
            for ((on, icon, says) in listOf(Triple(false, Icon.TOGETHER, "Before and after together"), Triple(true, Icon.ONE_AT_A_TIME, "Before and after one at a time")))
                Box(Modifier.size(48.dp).clip(CircleShape).background(if (one == on) Palette.accent else Color.Transparent).selectable(one == on, role = Role.Tab) { m.viewOne(on) }.semantics { contentDescription = says }, Alignment.Center) { Draw(icon, 24.dp, if (one == on) Color(0xFF00183D) else Palette.onTint) }
        }
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Hero(if (p.fresh) "New routine, not saved yet" else "Preview, not saved yet", p.name, m.muscles(if (one && before) p.before else p.after))
        Spacer(Modifier.height(12.dp))
        val unknown = p.rows.mapNotNull { it.problem }.size
        when {
            p.over > 0 -> Notice(Look.PROBLEM, "Problem", "${Answer.MOST + p.over} exercises is too many", "A routine can have up to ${Answer.MOST}. Leave out ${p.over} to save.")
            p.matches -> Notice(Look.PROBLEM, many(unknown, "problem"), "OneMore doesn't have $unknown of these ${p.rows.count { it.now != null || it.problem != null }} exercises", "Here is the closest match for each. Check them, then use them all at once.")
            p.replaces && !one -> { Column(Modifier.lit(Look.CHANGED, 28).padding(horizontal = 18.dp, vertical = 14.dp)) { Text("Every exercise here is new", fontWeight = FontWeight.SemiBold); Text("This would replace your ${many(p.before.size, "exercise")} with ${if (p.after.size == 1) "1 other" else "${p.after.size} others"}.", Modifier.padding(top = 2.dp), lineHeight = 22.sp) }
                Heading("After: ${many(p.after.size, "exercise")}", Modifier.padding(start = 4.dp, top = 14.dp, bottom = 10.dp)) }
        }
        if (one) Sides(listOf(true to "Before", false to "After"), before, Modifier.padding(bottom = 12.dp)) { before = it }
        Column(Modifier.card().padding(8.dp), Arrangement.spacedBy(4.dp)) {
            when {
                special -> p.rows.filter { it.kind != RowKind.REMOVED }.forEachIndexed { i, r -> Spare(m, r, i + 1, p.over > 0) }
                p.fresh || p.replaces && !one -> p.rows.filter { it.kind != RowKind.REMOVED }.forEachIndexed { i, r -> if (r.problem != null) Trouble(m, r, i + 1) else { if (i > 0) Line(Modifier.padding(horizontal = 6.dp)); Plain(m, r.now!!, i + 1) } }
                one && before -> p.before.forEachIndexed { i, x ->
                    val r = p.rows.firstOrNull { it.was?.exercise == x.exercise }
                    Side(m, x, i + 1, if (r?.kind == RowKind.CHANGED) Look.CHANGED else if (r?.kind == RowKind.REMOVED || r?.kind == RowKind.SWAPPED) Look.REMOVED else null)
                }
                one -> p.rows.filter { it.kind != RowKind.REMOVED }.forEachIndexed { i, r ->
                    if (r.problem != null) Trouble(m, r, i + 1) else Side(m, r.now!!, i + 1, when (r.kind) { RowKind.CHANGED -> Look.CHANGED; RowKind.NEW, RowKind.SWAPPED -> Look.NEW; else -> null })
                }
                else -> { var n = 0; p.rows.forEach { r -> if (r.kind != RowKind.REMOVED) n++; Together(m, r, n) } }
            }
        }
        if (p.reordered) Quiet("The order of the exercises is different.", Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
        (p.notes + if (m.several) emptyList() else m.check?.notes.orEmpty()).forEach { Quiet(it, Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) }
        m.answerError?.let { Wrong(it, Modifier.padding(vertical = 8.dp)) }
        if (asked.isNotEmpty()) Text(asked, Modifier.padding(horizontal = 4.dp, vertical = 8.dp).spoken(), color = Palette.accent)
        Spacer(Modifier.height(12.dp))
    }
    Spacer(Modifier.height(12.dp)); val problems = p.rows.count { it.problem != null }
    when {
        p.over > 0 -> Big("Leave out ${p.over} to save", enabled = false) {}
        p.matches -> {
            Big(if (problems == 1) "Use this match" else "Use these $problems matches") { m.useMatches(p) }
            val a = m.assistant
            Pill("Ask ${a.label} to try again", Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 58.dp)) { asked = if (reach.copy(m.again(p)) && reach.open(a)) "The question is copied. Paste it into ${a.label}, then bring the new answer back here." else "${a.label} could not be opened. Open it yourself and ask again." }
        }
        problems > 0 -> Big("Fix ${many(problems, "problem")} to save", enabled = false) {}
        p.changes == 0 -> Big("Nothing to save", enabled = false) {}
        p.replaces -> {
            Big("Save as a new routine") { if (m.several) m.decide(p, false) else m.keepAnswer(listOf(p), false) }
            Pill("Replace ${p.name}", Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 58.dp)) { if (m.several) m.decide(p, true) else m.keepAnswer(listOf(p), true) }
        }
        m.several -> Big("Done") { m.view(null) }
        else -> Big(if (p.fresh) "Save new routine" else "Save ${many(p.changes, "change")}") { m.keepAnswer(listOf(p)) }
    }
    if (m.several) Link("Leave this routine out") { m.drop(p) } else Link("Discard changes") { m.discard() }
}

@Composable
private fun Notice(look: Look, tag: String, title: String, text: String) = Column(Modifier.padding(bottom = 12.dp).lit(look, 28).padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(6.dp)) {
    Tag(look, tag); Heading(title); Text(text, lineHeight = 23.sp)
}

/** A line that stays the same has no fill and no word. */
@Composable private fun Plain(m: CoachModel, x: Item, n: Int) = Numbered("$n", m.exercises.getValue(x.exercise), x.about(), Modifier.padding(horizontal = 6.dp, vertical = 12.dp))

@Composable
private fun Undo(m: CoachModel, r: Row, name: String) = Button(
    { m.putBack(r) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Undo the change to $name" }, shape = CircleShape, contentPadding = PaddingValues(horizontal = 14.dp),
    colors = ButtonDefaults.buttonColors(containerColor = Color(0x24FFFFFF), contentColor = Color.White),
) { Text("Undo", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }

/** The number, picture and name of a changed line, with its word above the name. */
@Composable
private fun Marked(m: CoachModel, look: Look, x: Item, n: String, detail: String, gone: Boolean = false, end: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(n, Modifier.widthIn(min = 18.dp), color = Palette.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Thumb(m.exercises.getValue(x.exercise), 48.dp, 14.dp, Modifier.padding(horizontal = 11.dp).alpha(if (gone) .5f else 1f))
    Column(Modifier.weight(1f).padding(end = 8.dp), Arrangement.spacedBy(3.dp)) {
        Tag(look); Text(m.name(x), color = if (gone) Palette.quiet else Palette.text, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, textDecoration = if (gone) TextDecoration.LineThrough else null)
        if (detail.isNotEmpty()) Quiet(detail)
    }
    end()
}

/** One line with before and after together. */
@Composable
private fun Together(m: CoachModel, r: Row, n: Int) {
    val now = r.now; val was = r.was
    when (r.kind) {
        RowKind.SAME -> Plain(m, now!!, n)
        RowKind.PROBLEM -> Trouble(m, r, n)
        RowKind.NEW -> Box(Modifier.lit(Look.NEW, 20).padding(10.dp)) { Marked(m, Look.NEW, now!!, "$n", now.about()) { Undo(m, r, m.name(now)) } }
        RowKind.REMOVED -> Box(Modifier.lit(Look.REMOVED, 20).padding(10.dp)) { Marked(m, Look.REMOVED, was!!, "", was.about(), true) { Undo(m, r, m.name(was)) } }
        RowKind.CHANGED -> Column(Modifier.lit(Look.CHANGED, 20).padding(10.dp), Arrangement.spacedBy(10.dp)) {
            Marked(m, Look.CHANGED, now!!, "$n", "") { Undo(m, r, m.name(now)) }
            // The weight is only named when it is different, or it would look like a change.
            fun said(x: Item) = x.amount() + if (was!!.kg == now.kg) "" else ", " + (x.kg?.let(Weight::label) ?: "no weight")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Palette.well).padding(horizontal = 14.dp, vertical = 9.dp), Arrangement.spacedBy(5.dp)) {
                Row { Text("Before", Modifier.widthIn(min = 62.dp).padding(end = 10.dp), color = Palette.quiet); Text(said(was!!), color = Palette.quiet, textDecoration = TextDecoration.LineThrough) }
                Row { Text("After", Modifier.widthIn(min = 62.dp).padding(end = 10.dp), color = Look.CHANGED.tag, fontWeight = FontWeight.Medium); Text(said(now), fontWeight = FontWeight.SemiBold) }
            }
        }
        RowKind.SWAPPED -> Column(Modifier.lit(Look.CHANGED, 20).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("$n", Modifier.widthIn(min = 18.dp), color = Palette.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center); Box(Modifier.weight(1f).padding(start = 11.dp)) { Tag(Look.CHANGED, "Swapped") }; Undo(m, r, m.name(now!!)) }
            Half(m, "Before", was!!, true); Line(Modifier.padding(start = 29.dp, top = 9.dp, bottom = 9.dp)); Half(m, "After", now!!, false)
        }
    }
}
@Composable
private fun Half(m: CoachModel, word: String, x: Item, gone: Boolean) = Row(Modifier.padding(start = 29.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
    Thumb(m.exercises.getValue(x.exercise), 48.dp, 14.dp, Modifier.alpha(if (gone) .5f else 1f))
    Column {
        Text(word, color = if (gone) Palette.quiet else Look.CHANGED.tag, fontSize = 15.sp, lineHeight = 20.sp)
        Text(m.name(x), color = if (gone) Palette.quiet else Palette.text, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, textDecoration = if (gone) TextDecoration.LineThrough else null); Quiet(x.about())
    }
}

/** One line of only the before or only the after. */
@Composable
private fun Side(m: CoachModel, x: Item, n: Int, look: Look?) = if (look == null) Plain(m, x, n) else Box(Modifier.lit(look, 20).padding(10.dp)) { Marked(m, look, x, "$n", x.about(), look == Look.REMOVED) }

/** A line in a list where many need the same answer: one tap each, not a card each. */
@Composable
private fun Spare(m: CoachModel, r: Row, n: Int, tooMany: Boolean) {
    val x = r.now; val p = r.problem
    if (tooMany && p != null) { Trouble(m, r, n); return }
    val ex = m.exercises.getValue(x?.exercise ?: p!!.options.first())
    if (n > 1) Line(Modifier.padding(horizontal = 6.dp))
    Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$n", Modifier.widthIn(min = 18.dp), color = Palette.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Thumb(ex, 48.dp, 14.dp, Modifier.padding(horizontal = 12.dp))
        val asked = p?.text ?: r.written
        Column(Modifier.weight(1f).padding(end = 8.dp), Arrangement.spacedBy(2.dp)) {
            if (asked.isNotEmpty()) Text(asked, color = Palette.quiet, fontSize = 15.sp, lineHeight = 20.sp, textDecoration = TextDecoration.LineThrough)
            Text(ex.name, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold); if (asked.isEmpty()) Quiet(x!!.about())
        }
        if (tooMany) Button({ m.leaveOut(r) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Leave out ${ex.name}" }, shape = CircleShape, contentPadding = PaddingValues(horizontal = 14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0x14FFFFFF), contentColor = Palette.onTint)) { Text("Leave out", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        else if (p != null) TextButton({ m.pick(p.key) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Change the match for ${p.text}" }) { Text("Change", fontSize = 16.sp) }
    }
}

/** A line that can't be used as it is, with the ways to put it right below it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Trouble(m: CoachModel, r: Row, n: Int) = Column(Modifier.lit(Look.PROBLEM, 20).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
    val p = r.problem!!
    var sets by remember(p.key) { mutableIntStateOf(p.sets) }; var reps by remember(p.key) { mutableIntStateOf(p.reps) }
    Row(verticalAlignment = Alignment.CenterVertically) { Text("$n", Modifier.padding(end = 16.dp), color = Palette.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold); Tag(Look.PROBLEM) }
    Text(p.text, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    Text(p.why + if (p.options.isEmpty()) "" else if (p.options.size == 1) " Use this one?" else " Use one of these?", lineHeight = 22.sp)
    if (p.trouble == com.posturecoach.core.Trouble.AMOUNT) {
        Step("Sets", p.text, sets, Routines.SETS) { sets = it }; Step("Reps", p.text, reps, Routines.REPS) { reps = it }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (p.trouble == com.posturecoach.core.Trouble.AMOUNT) Pill("Use ${if (sets == 1) "1 set" else "$sets sets"} of $reps") { m.settle(p, Answer.amount(sets, reps)) }
        else {
            p.options.forEach { id -> val name = m.exercises.getValue(id).name; Pill(name, Modifier.semantics { contentDescription = "Use $name for ${p.text}" }) { m.settle(p, id) } }
            Pill("Choose another", Modifier.semantics { contentDescription = "Choose another exercise for ${p.text}" }) { m.pick(p.key) }
        }
        OutlinedButton({ m.settle(p, Answer.SKIP) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Leave out ${p.text}" }, shape = CircleShape, border = BorderStroke(1.5.dp, Color(0xFF56617A)), contentPadding = PaddingValues(horizontal = 18.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.onTint)) { Text("Leave it out", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

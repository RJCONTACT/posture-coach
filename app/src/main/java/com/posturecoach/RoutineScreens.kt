package com.posturecoach

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.posturecoach.core.Exercise
import com.posturecoach.core.Muscles
import com.posturecoach.core.Plan
import com.posturecoach.core.Weight

private fun count(n: Int) = if (n == 1) "1 exercise" else "$n exercises"
private fun Exercise.about() = group.replaceFirstChar(Char::uppercase) + " · " + if (equipment == "none") "no equipment" else equipment

/** The picture of an exercise. In a card with a 12 dp gap its corner is 16 dp, and with 16 dp it is 12 dp. */
@Composable internal fun Thumb(ex: Exercise, size: Dp = 64.dp, corner: Dp = 16.dp, modifier: Modifier = Modifier) =
    Still(ex, modifier.size(size).clip(RoundedCornerShape(corner)).background(Palette.tint).padding(if (size < 60.dp) 3.dp else 6.dp))

/** What the routine trains, from its planned exercises or the ones it was swapped for. */
internal fun CoachModel.muscles(plan: Plan, ids: List<String> = plan.items.map { it.options.first() }) = Muscles.of(plan.items.zip(ids) { item, id -> exercises.getValue(id).muscles to item.sets })

/** The logo and name, at the top of the three pages with the bar. */
@Composable
internal fun Brand() {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Palette.glow), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ic_launcher), null, Modifier.requiredSize(51.dp)) }
        Text("OneMore", Modifier.weight(1f).padding(start = 10.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun ColumnScope.Home(m: CoachModel) {
    m.going?.let { Current(m, it) }
    Title("Your routines"); Spacer(Modifier.height(12.dp))
    BoxWithConstraints {
        // Side by side when both names fit, with less room at the sides on a narrow phone. Larger text puts one above the other.
        val names = 216.dp * LocalDensity.current.fontScale + 58.dp; val side = if (maxWidth >= names + 56.dp) 14.dp else 9.dp
        val ai = @Composable { mod: Modifier -> Labelled("Change with AI", Icon.SPARK, true, mod, side) { m.assist() } }
        val new = @Composable { mod: Modifier -> Labelled("New routine", Icon.PLUS, false, mod, side) { m.edit(Routine()) } }
        if (maxWidth >= names + 36.dp) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { ai(Modifier.weight(187f)); new(Modifier.weight(161f)) }
        else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { ai(Modifier.fillMaxWidth()); new(Modifier.fillMaxWidth()) }
    }
    SavedNote(m)
    Spacer(Modifier.height(12.dp))
    // Their own routines come first, then the ones that come with the app.
    val all = m.routines.map { r -> Triple(r.id, m.planOf(r)) { m.show(r) } } + m.builtIns.map { (id, p) -> Triple(id, p) { m.show(id, p) } }
    all.chunked(2).forEach { two ->
        Row(Modifier.padding(bottom = 12.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            two.forEach { (id, p, open) -> Tile(m, p, id, Modifier.weight(1f).fillMaxHeight(), open) }
            if (two.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Text("Exercises", Modifier.padding(top = 16.dp, bottom = 10.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    Pill("Browse all ${m.exercises.size} exercises", Modifier.fillMaxWidth().height(52.dp)) { m.browse() }
    Text(
        "This is a trial version, not medical advice. Your camera picture stays on this phone and is never saved.\nVersion ${BuildConfig.VERSION_NAME}",
        Modifier.fillMaxWidth().padding(top = 20.dp), color = Palette.quiet, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center,
    )
}

/** Says that an assistant's changes were saved, and takes them back. */
@Composable
private fun SavedNote(m: CoachModel, modifier: Modifier = Modifier.padding(top = 12.dp)) = m.savedNote?.let { note ->
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.tint).padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(note, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.SemiBold)
        TextButton({ m.undoAnswer() }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Undo these changes" }) { Text("Undo", fontSize = 16.sp) }
    }
}

/** The workout in progress, at the top of the home screen. */
@Composable
private fun Current(m: CoachModel, w: Workout) = Column(Modifier.padding(bottom = 20.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.glow).padding(20.dp)) {
    Text("Workout in progress", color = Color.White, fontSize = 15.sp)
    Text(w.plan.name, color = Color.White, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
    val next = (if (w.spots.size > 1) "${w.doneCount} of ${w.spots.size} exercises done. Next: ${m.exercise.name}, ${m.setName.lowercase()}" else m.setName) +
        (m.side?.let { ", ${it.label} side" } ?: "") + if (w.part.isEmpty()) "" else ", ${reps(w.part.size)} so far"
    Text(next, Modifier.padding(top = 4.dp, bottom = 14.dp), color = Color.White, fontSize = 15.sp, lineHeight = 21.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button({ m.resume() }, Modifier.weight(1f).heightIn(min = 48.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF12307A))) { Text("Continue", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        Pill("End workout", Modifier.weight(1f)) { m.end() }
    }
}

/** A routine: a body map of what it trains, never a picture of one exercise. */
@Composable
private fun Tile(m: CoachModel, plan: Plan, id: String, modifier: Modifier, open: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(28.dp)).background(Palette.card).clickable(onClick = open).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 12.dp)) {
        Body(m.muscles(plan), 43.dp, Modifier.align(Alignment.CenterHorizontally))
        Text(plan.name, Modifier.padding(top = 8.dp), fontSize = 18.sp, lineHeight = 21.6.sp, fontWeight = FontWeight.Bold)
        Quiet(if (plan.items.isEmpty()) "No exercises left" else count(plan.items.size), Modifier.padding(top = 2.dp))
        Spacer(Modifier.weight(1f))
        val word = if (m.going?.routine == id) "Continue" else "Start"
        if (plan.items.isNotEmpty()) Pill(word, Modifier.padding(top = 8.dp).fillMaxWidth().semantics { contentDescription = "$word ${plan.name}" }) { open(); m.startWorkout() }
    }

/** The blue card at the top of a routine, and of a preview of one. */
@Composable
internal fun Hero(over: String, name: String, muscles: Muscles) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.glow).padding(start = 24.dp, end = 18.dp, top = 18.dp, bottom = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(over, color = Color.White, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
            Text(name, color = Color.White, fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold)
            if (muscles.label.isNotEmpty()) Text(muscles.label, color = Color.White, fontSize = 16.sp, lineHeight = 21.sp)
        }
        Body(muscles, 54.dp, colors = MapColors.GLOW)
    }

@Composable internal fun Line(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Palette.divider))

/** One exercise in a list: its number, picture, name and one more line. */
@Composable
internal fun Numbered(n: String, ex: Exercise, detail: String, modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit = {}) =
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(n, Modifier.widthIn(min = 18.dp), color = Palette.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Thumb(ex, 48.dp, 14.dp, Modifier.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(ex.name, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold); Quiet(detail)
        }
        end()
    }

/** One routine: what is in it, and the button that starts it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanScreen(m: CoachModel) = Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp)) {
            Back("All routines", Modifier) { m.back() }
            if (m.plan.items.isNotEmpty()) Labelled("Change with AI", Icon.SPARK, true) { m.assist() }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Hero(m.here?.takeIf { it.begun }?.let { "${it.doneCount} of ${it.spots.size} exercises done" } ?: count(m.plan.items.size), m.plan.name, m.muscles(m.plan, m.chosen))
            SavedNote(m)
            if (m.plan.items.isEmpty()) Quiet("The exercises in this routine are no longer in the app. Edit it to add others.", Modifier.padding(top = 16.dp))
            else Column(Modifier.padding(top = 12.dp).card().padding(8.dp)) {
                val w = m.here?.takeIf { it.begun }
                m.plan.items.forEachIndexed { i, item ->
                    val ex = m.exercises.getValue(m.chosen[i])
                    val done = w?.let { it.spots[i].set - 1 } ?: 0; val all = w?.finished(i) == true; val out = w?.skipped(i) == true; val now = w?.index == i && !all && !out
                    if (i > 0) Line(Modifier.padding(horizontal = 6.dp).alpha(if (now || w?.index == i - 1 && !w.finished(i - 1)) 0f else 1f))
                    // Their own weight, or else the planned one. That belongs to the planned exercise, not to a swap.
                    val detail = if (all) "✓ Done" else if (out) w!!.left(i) else if (done > 0) "$done of ${item.sets} sets done" else "${item.sets} sets of ${item.reps}" + (m.weightOf(ex)?.let { " · ${Weight.label(it)}" } ?: if (m.chosen[i] == item.options.first() && item.weight.isNotEmpty()) " · ${item.weight}" else "")
                    // The one to carry on with stands out.
                    Numbered("${i + 1}", ex, if (now) "Up next · $detail" else detail, Modifier.clip(RoundedCornerShape(20.dp)).background(if (now) Palette.tint else Color.Transparent).clickable { m.open(i) }.padding(horizontal = 6.dp, vertical = 12.dp))
                }
            }
            m.active?.let { r -> Pill("Edit this routine", Modifier.padding(top = 12.dp).fillMaxWidth().height(52.dp)) { m.edit(r) } }
            Spacer(Modifier.height(if (m.here?.begun == true) 160.dp else 112.dp))
        }
    }
    // The list scrolls out of sight behind the button.
    if (m.plan.items.isNotEmpty()) Column(Modifier.align(Alignment.BottomCenter).background(Brush.verticalGradient(0f to Color.Transparent, .3f to Palette.bg)).padding(top = 28.dp, bottom = if (m.here?.begun == true) 0.dp else 16.dp)) {
        if (m.here?.begun == true) { Big("Continue workout", height = 66.dp) { m.resume() }; Link("End workout") { m.end() } }
        else Big("Start workout", height = 66.dp) { m.startWorkout() }
    }
}

/** Similar exercises to pick from instead of the planned one. Going back changes nothing. */
@Composable
internal fun Swap(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    val now = m.chosen[m.swapping]; val planned = m.plan.items[m.swapping].options.first()
    val (similar, others) = remember(m.swapping, now) { m.swaps }
    Back(if (m.swapFrom == Screen.READY) "Back to exercise" else "Back to routine") { m.back() }
    LazyColumn(Modifier.weight(1f)) {
        item { Title("Swap ${m.exercises.getValue(now).name}"); Quiet("This changes today's workout. Your routine stays the same.", Modifier.padding(top = 4.dp, bottom = 16.dp)) }
        fun part(title: String, rows: List<Exercise>) { if (rows.isNotEmpty()) {
            item { Text(title, Modifier.padding(top = 6.dp, bottom = 10.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
            items(rows, { it.id }) { ex ->
                val on = ex.id == now
                Row(Modifier.padding(bottom = 12.dp).card().background(if (on) Palette.tint else Color.Transparent).selectable(on, role = Role.Button) { m.swap(ex.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(ex)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(ex.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); Quiet(ex.about())
                        if (on || ex.id == planned) Text(if (on) "✓ Chosen now" else "In your routine", color = Palette.accent, fontSize = 15.sp)
                    }
                }
            }
        } }
        part("Similar exercises", similar); part("Others for ${m.exercises.getValue(planned).group}", others)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditRoutine(m: CoachModel) {
    val r = m.draft
    var deleting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Back(if (r.id.isEmpty()) "All routines" else "Back to routine") { m.back() }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Title(if (r.id.isEmpty()) "New routine" else "Edit routine"); Spacer(Modifier.height(14.dp))
            Field(r.name, "Name", KeyboardCapitalization.Sentences) { m.change(r.copy(name = it.replace('\n', ' ').take(30))) }
            if (r.name.isEmpty()) FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Routines.NAMES.forEach { n -> Chip(n, false) { m.change(r.copy(name = n)) } } }
            Spacer(Modifier.height(16.dp))
            r.items.forEachIndexed { i, pick ->
                val ex = m.exercises.getValue(pick.exercise)
                fun put(new: Pick) = m.change(r.copy(items = r.items.toMutableList().also { it[i] = new }))
                Column(Modifier.padding(bottom = 12.dp).card().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Thumb(ex, corner = 12.dp); Text(ex.name, Modifier.weight(1f).padding(start = 14.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                    Step("Sets", ex.name, pick.sets, Routines.SETS) { put(pick.copy(sets = it)) }
                    Step("Reps", ex.name, pick.reps, Routines.REPS) { put(pick.copy(reps = it)) }
                    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
                        Pill("Up", Modifier.weight(1f).semantics { contentDescription = "Move ${ex.name} up" }, i > 0) { m.change(r.copy(items = Routines.move(r.items, i, -1))) }
                        Pill("Down", Modifier.weight(1f).semantics { contentDescription = "Move ${ex.name} down" }, i < r.items.lastIndex) { m.change(r.copy(items = Routines.move(r.items, i, 1))) }
                        Pill("Remove", Modifier.weight(1.3f).semantics { contentDescription = "Remove ${ex.name}" }) { m.change(r.copy(items = r.items.filterIndexed { n, _ -> n != i })) }
                    }
                }
            }
            Pill(if (r.items.isEmpty()) "Choose exercises" else "Add or remove exercises", Modifier.fillMaxWidth().height(52.dp)) { m.choose() }
            if (r.id.isNotEmpty()) TextButton({ deleting = true }, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Delete routine", color = Palette.wrong) }
        }
        m.draftError?.let { Text(it, Modifier.fillMaxWidth().padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Palette.wrong, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(12.dp)); Big("Save routine") { m.keepRoutine() }; Spacer(Modifier.height(16.dp))
    }
    if (deleting) Ask("Delete ${r.name.ifBlank { "this routine" }}?", "Your history stays. This can't be undone.", "Delete", "Keep", { deleting = false }) { m.deleteRoutine() }
    if (m.leaving) Ask("Leave without saving?", "Your changes to this routine will be lost.", "Leave", "Keep editing", { m.stay() }) { m.leave() }
}

@Composable
internal fun Ask(title: String, text: String, yes: String, no: String, close: () -> Unit, act: () -> Unit) = AlertDialog(
    onDismissRequest = close, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton({ close(); act() }) { Text(yes, color = Palette.wrong) } }, dismissButton = { TextButton(close) { Text(no) } },
)

/** A number with a button on each side, so no keyboard is needed. */
@Composable
internal fun Step(label: String, of: String, value: Int, range: IntRange, change: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 17.sp)
        Pill("−", Modifier.semantics { contentDescription = "Fewer ${label.lowercase()} of $of" }, value > range.first) { change(value - 1) }
        Text("$value", Modifier.width(56.dp).semantics { contentDescription = "$value ${label.lowercase()}"; liveRegion = LiveRegionMode.Polite }, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Pill("+", Modifier.semantics { contentDescription = "More ${label.lowercase()} of $of" }, value < range.last) { change(value + 1) }
    }

@Composable
private fun Field(value: String, label: String, capitals: KeyboardCapitalization = KeyboardCapitalization.None, change: (String) -> Unit) = OutlinedTextField(
    value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(capitalization = capitals),
)

@Composable
private fun Chip(text: String, on: Boolean, click: () -> Unit) = Box(
    Modifier.padding(bottom = 8.dp).heightIn(min = 48.dp).clip(CircleShape).background(if (on) Palette.accent else Palette.tint).selectable(on, role = Role.Button, onClick = click).padding(horizontal = 16.dp),
    contentAlignment = Alignment.Center,
) { Text(text, color = if (on) Color(0xFF00183D) else Color(0xFFCFE0FF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }

/** Every exercise, with search. When [choosing], tapping one adds it to the routine or takes it out. When [picking], it takes the place of one the app does not have. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Library(m: CoachModel, choosing: Boolean, picking: Boolean = false) = Column(Modifier.fillMaxSize()) {
    val found = remember(m.words, m.group) { Routines.find(m.exercises.values, m.words, m.group) }
    val picked = if (choosing) m.draft.items.map { it.exercise } else emptyList()
    Back(if (picking) "Back to changes" else if (choosing) "Back to routine" else "Back to home") { m.back() }
    LazyColumn(Modifier.weight(1f)) {
        item {
            Title(if (picking) "Choose an exercise" else if (choosing) "Choose exercises" else "Exercises"); Spacer(Modifier.height(10.dp))
            Field(m.words, "Search, such as squat or dumbbell") { m.words = it }
            FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { (listOf("") + Routines.GROUPS).forEach { g -> Chip(g.replaceFirstChar(Char::uppercase).ifEmpty { "All" }, g == m.group) { m.group = g } } }
            Quiet(if (found.isEmpty()) "Nothing matches. Try another word." else count(found.size), Modifier.padding(top = 4.dp, bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
        items(found, { it.id }) { ex ->
            val on = ex.id in picked
            Row(
                Modifier.padding(bottom = 12.dp).card().background(if (on) Palette.tint else Color.Transparent)
                    .then(if (choosing) Modifier.toggleable(on, role = Role.Checkbox) { m.toggle(ex.id) } else Modifier.clickable { if (picking) m.picked(ex.id) else m.single(ex.id) }).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumb(ex)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(ex.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); Quiet(ex.about()) }
                if (choosing) Checkbox(on, null, Modifier.padding(end = 8.dp))
            }
        }
    }
    if (choosing) {
        m.draftError?.let { Text(it, Modifier.fillMaxWidth().padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Palette.wrong, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(12.dp)); Big(if (picked.isEmpty()) "Done" else "Done, ${count(picked.size)}") { m.back() }; Spacer(Modifier.height(16.dp))
    }
}

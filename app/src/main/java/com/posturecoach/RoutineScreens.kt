package com.posturecoach

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.posturecoach.core.Exercise
import com.posturecoach.core.Plan
import com.posturecoach.core.Weight

private fun count(n: Int) = if (n == 1) "1 exercise" else "$n exercises"
private fun Exercise.about() = group.replaceFirstChar(Char::uppercase) + " · " + if (equipment == "none") "no equipment" else equipment

@Composable private fun Thumb(ex: Exercise) =
    Still(ex, Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Palette.tint).padding(6.dp))

@Composable
internal fun Home(m: CoachModel) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Palette.glow), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ic_launcher), null, Modifier.requiredSize(51.dp)) }
        Text("OneMore", Modifier.weight(1f).padding(start = 10.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Pill("History") { m.showHistory() }
    }
    m.going?.let { Current(m, it) }
    Title("Your routines"); Spacer(Modifier.height(14.dp))
    m.builtIns.forEach { (id, p) -> RoutineRow(m, p, id) { m.show(id, p) } }
    m.routines.forEach { r -> key(r.id) { RoutineRow(m, m.planOf(r), r.id) { m.show(r) } } }
    Pill("+ New routine", Modifier.fillMaxWidth().height(52.dp)) { m.edit(Routine()) }
    Pill("Change with AI", Modifier.padding(top = 10.dp).fillMaxWidth().height(52.dp)) { m.assist() }
    Text("Exercises", Modifier.padding(top = 28.dp, bottom = 10.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    Pill("Browse all ${m.exercises.size} exercises", Modifier.fillMaxWidth().height(52.dp)) { m.browse() }
    Text(
        "This is a trial version, not medical advice. Your camera picture stays on this phone and is never saved.\nVersion ${BuildConfig.VERSION_NAME}",
        Modifier.fillMaxWidth().padding(vertical = 20.dp), color = Palette.quiet, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
    )
}

/** The workout in progress, at the top of the home screen. */
@Composable
private fun Current(m: CoachModel, w: Workout) = Column(Modifier.padding(bottom = 20.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Palette.glow).padding(20.dp)) {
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

@Composable
private fun RoutineRow(m: CoachModel, plan: Plan, id: String, open: () -> Unit) =
    Row(Modifier.padding(bottom = 10.dp).card().clickable(onClick = open).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        plan.items.firstOrNull()?.let { Thumb(m.exercises.getValue(it.options.first())) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(plan.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Quiet(if (plan.items.isEmpty()) "No exercises left" else count(plan.items.size))
        }
        val word = if (m.going?.routine == id) "Continue" else "Start"
        if (plan.items.isNotEmpty()) Pill(word, Modifier.semantics { contentDescription = "$word ${plan.name}" }) { open(); m.startWorkout() }
    }

/** One routine: what is in it, and the button that starts it. */
@Composable
internal fun PlanScreen(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    Back("All routines") { m.back() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Palette.glow).padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 24.dp)) {
                Text(m.here?.takeIf { it.begun }?.let { "${it.doneCount} of ${it.spots.size} exercises done" } ?: "Your routine", Modifier.padding(bottom = 4.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium); Title(m.plan.name)
            }
            m.chosen.firstOrNull()?.let { Still(m.exercises.getValue(it), Modifier.size(120.dp, 168.dp).padding(vertical = 12.dp), Color.White) }
        }
        Spacer(Modifier.height(16.dp))
        if (m.plan.items.isEmpty()) Quiet("The exercises in this routine are no longer in the app. Edit it to add others.", Modifier.padding(bottom = 16.dp))
        m.plan.items.forEachIndexed { i, item ->
            val ex = m.exercises.getValue(m.chosen[i])
            val w = m.here?.takeIf { it.begun }; val done = w?.let { it.spots[i].set - 1 } ?: 0; val all = w?.finished(i) == true; val now = w?.index == i && !all
            Row(Modifier.padding(bottom = 10.dp).card().then(if (now) Modifier.border(2.dp, Palette.accent, RoundedCornerShape(28.dp)) else Modifier).clickable { m.open(i) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(ex)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(ex.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    // Their own weight, or else the planned one. That belongs to the planned exercise, not to a swap.
                    Quiet(if (all) "✓ Done" else if (done > 0) "$done of ${item.sets} sets done" else "${item.sets} sets of ${item.reps}" + (m.weightOf(ex)?.let { " · ${Weight.label(it)}" } ?: if (m.chosen[i] == item.options.first() && item.weight.isNotEmpty()) " · ${item.weight}" else ""))
                }
                if (m.canSwap(i)) Pill("Swap", Modifier.semantics { contentDescription = "Swap ${ex.name}" }) { m.openSwap(i) }
            }
        }
        m.active?.let { r -> Pill("Edit this routine", Modifier.fillMaxWidth().height(52.dp)) { m.edit(r) } }
        if (m.plan.items.isNotEmpty()) Pill("Change with AI", Modifier.padding(top = if (m.active == null) 0.dp else 10.dp).fillMaxWidth().height(52.dp)) { m.assist() }
    }
    if (m.plan.items.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        if (m.here?.begun == true) { Big("Continue workout") { m.resume() }; Link("End workout") { m.end() } }
        else { Big("Start workout") { m.startWorkout() }; Spacer(Modifier.height(16.dp)) }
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
                Row(Modifier.padding(bottom = 10.dp).card().background(if (on) Palette.tint else Color.Transparent).selectable(on, role = Role.Button) { m.swap(ex.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
                Column(Modifier.padding(bottom = 10.dp).card().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Thumb(ex); Text(ex.name, Modifier.weight(1f).padding(start = 14.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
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
private fun Step(label: String, of: String, value: Int, range: IntRange, change: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 17.sp)
        Pill("−", Modifier.semantics { contentDescription = "Fewer ${label.lowercase()} of $of" }, value > range.first) { change(value - 1) }
        Text("$value", Modifier.width(56.dp).semantics { contentDescription = "$value ${label.lowercase()}"; liveRegion = LiveRegionMode.Polite }, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Pill("+", Modifier.semantics { contentDescription = "More ${label.lowercase()} of $of" }, value < range.last) { change(value + 1) }
    }

@Composable
private fun Field(value: String, label: String, capitals: KeyboardCapitalization = KeyboardCapitalization.None, change: (String) -> Unit) = OutlinedTextField(
    value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(20.dp), keyboardOptions = KeyboardOptions(capitalization = capitals),
)

@Composable
private fun Chip(text: String, on: Boolean, click: () -> Unit) = Box(
    Modifier.padding(bottom = 8.dp).heightIn(min = 48.dp).clip(CircleShape).background(if (on) Palette.accent else Palette.tint).selectable(on, role = Role.Button, onClick = click).padding(horizontal = 16.dp),
    contentAlignment = Alignment.Center,
) { Text(text, color = if (on) Color(0xFF00183D) else Color(0xFFCFE0FF), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }

/** Every exercise, with search. When [choosing], tapping one adds it to the routine or takes it out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Library(m: CoachModel, choosing: Boolean) = Column(Modifier.fillMaxSize()) {
    val found = remember(m.words, m.group) { Routines.find(m.exercises.values, m.words, m.group) }
    val picked = if (choosing) m.draft.items.map { it.exercise } else emptyList()
    Back(if (choosing) "Back to routine" else "Back to home") { m.back() }
    LazyColumn(Modifier.weight(1f)) {
        item {
            Title(if (choosing) "Choose exercises" else "Exercises"); Spacer(Modifier.height(10.dp))
            Field(m.words, "Search, such as squat or dumbbell") { m.words = it }
            FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { (listOf("") + Routines.GROUPS).forEach { g -> Chip(g.replaceFirstChar(Char::uppercase).ifEmpty { "All" }, g == m.group) { m.group = g } } }
            Quiet(if (found.isEmpty()) "Nothing matches. Try another word." else count(found.size), Modifier.padding(top = 4.dp, bottom = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
        items(found, { it.id }) { ex ->
            val on = ex.id in picked
            Row(
                Modifier.padding(bottom = 10.dp).card().background(if (on) Palette.tint else Color.Transparent)
                    .then(if (choosing) Modifier.toggleable(on, role = Role.Checkbox) { m.toggle(ex.id) } else Modifier.clickable { m.single(ex.id) }).padding(12.dp),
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

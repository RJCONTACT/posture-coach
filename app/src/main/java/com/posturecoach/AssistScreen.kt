package com.posturecoach

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.posturecoach.core.Answer
import com.posturecoach.core.Check

private fun Modifier.spoken() = semantics { liveRegion = LiveRegionMode.Polite }
@Composable private fun Heading(text: String) = Text(text, Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
@Composable private fun Wrong(text: String) = Text(text, Modifier.padding(vertical = 10.dp).spoken(), color = Palette.wrong)

/** Copies routines out for an assistant such as Gemini or Claude, and takes its answer back. */
@Composable
internal fun Assist(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    val c = m.check
    when { m.answered -> Saved(m, c!!); c != null -> Changes(m, c); else -> Ask(m) }
}

@Composable
private fun ColumnScope.Ask(m: CoachModel) {
    val clipboard = LocalContext.current.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    var said by remember { mutableStateOf("") }
    var nothing by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    // The message is under the text, where it could be out of sight.
    LaunchedEffect(m.answerError) { if (m.answerError != null) { withFrameNanos { }; scroll.animateScrollTo(scroll.maxValue) } }
    val only = m.asking?.name
    Back(if (only == null) "All routines" else "Back to routine") { m.back() }
    Column(Modifier.weight(1f).verticalScroll(scroll)) {
        Title("Change with AI")
        Quiet("Ask an assistant such as Gemini or Claude to change ${only ?: "your routines"} or make a new one.", Modifier.padding(top = 6.dp, bottom = 14.dp))
        Column(Modifier.card().padding(20.dp)) {
            Heading("1. Copy")
            Quiet("Paste this into the assistant and add what you want, such as \"4 sets of everything\". It holds ${if (only == null) "your routines" else "this routine"} and weights, not your history. What you paste there goes to that company.")
            Pill(if (only == null) "Copy my routines" else "Copy $only", Modifier.padding(top = 12.dp).fillMaxWidth()) {
                said = if (runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("OneMore routines", m.question())) }.isSuccess) "Copied. Now paste it into Gemini or Claude." else "This could not be copied. Try again."
            }
            if (said.isNotEmpty()) Text(said, Modifier.padding(top = 10.dp).spoken(), color = Palette.accent)
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.card().padding(20.dp)) {
            Heading("2. Paste the answer")
            Quiet("The whole reply is fine. You see every change before it is saved.")
            OutlinedTextField(
                m.answer, { nothing = false; m.answerWith(it) }, Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 160.dp, max = 320.dp).semantics { contentDescription = "The assistant's answer" },
                placeholder = { Text("# Leg day\n1. Barbell Back Squat: 4 x 10, 40 kg\n2. Forward Lunge: 3 x 12", color = Palette.quiet) }, shape = RoundedCornerShape(20.dp),
            )
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
                Pill("Paste", Modifier.weight(1f)) {
                    val text = runCatching { clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString() }.getOrNull()
                    nothing = text.isNullOrBlank(); if (!nothing) { said = ""; m.answerWith(text!!) }
                }
                Pill("Clear", Modifier.weight(1f), m.answer.isNotEmpty()) { m.answerWith("") }
            }
            (if (nothing) "There is no text to paste yet." else m.answerError)?.let { Wrong(it) }
        }
        Spacer(Modifier.height(12.dp))
    }
    if (m.answer.isNotBlank()) { Spacer(Modifier.height(12.dp)); Big("Check changes") { m.checkAnswer() } }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.Changes(m: CoachModel, c: Check) {
    Back("Back to the text") { m.back() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Title("Check changes"); Quiet("Nothing is saved yet.", Modifier.padding(top = 6.dp, bottom = 14.dp))
        c.problems.forEach { p -> key(p.key) {
            Column(Modifier.padding(bottom = 10.dp).card().padding(20.dp)) {
                Heading(p.text); Text(p.why, color = Palette.wrong)
                if (p.options.isNotEmpty()) Quiet("Use one of these instead?", Modifier.padding(top = 10.dp))
                p.options.forEach { id -> val name = m.exercises.getValue(id).name; Pill(name, Modifier.padding(top = 8.dp).fillMaxWidth().semantics { contentDescription = "Use $name for ${p.text}" }) { m.settle(p, id) } }
                if (p.canSkip) Pill("Leave it out", Modifier.padding(top = 8.dp).fillMaxWidth().semantics { contentDescription = "Leave out ${p.text}" }) { m.settle(p, Answer.SKIP) }
                else Quiet("Go back to the text to change it.", Modifier.padding(top = 10.dp))
            }
        } }
        ChangeList(c)
        c.notes.forEach { Quiet(it, Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) }
        m.answerError?.let { Wrong(it) }
    }
    val left = c.problems.size
    if (c.ready) { Spacer(Modifier.height(12.dp)); Big("Save changes") { m.keepAnswer() } }
    else Quiet(if (left == 0) "There is nothing left to save." else "Sort out $left ${if (left == 1) "line" else "lines"} above to save.", Modifier.padding(top = 12.dp).spoken())
    Link("Cancel") { m.home() }
}

@Composable
private fun ChangeList(c: Check) = c.changes.forEach { x ->
    Column(Modifier.padding(bottom = 10.dp).card().padding(20.dp)) { Heading(x.title); x.lines.forEach { Text(it, Modifier.padding(top = 4.dp), fontSize = 16.sp, lineHeight = 22.sp) } }
}

@Composable
private fun ColumnScope.Saved(m: CoachModel, c: Check) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(24.dp)); Title("Changes saved"); Spacer(Modifier.height(14.dp)); ChangeList(c)
        m.answerError?.let { Wrong(it) }
        Pill("Undo", Modifier.fillMaxWidth().semantics { contentDescription = "Undo these changes" }) { m.undoAnswer() }
    }
    Spacer(Modifier.height(12.dp)); Big("Done") { m.home() }; Spacer(Modifier.height(16.dp))
}

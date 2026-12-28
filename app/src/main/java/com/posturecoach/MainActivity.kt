package com.posturecoach

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.posturecoach.core.Side
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object Palette {
    val bg = Color.Black                 // black pixels are off on a Pixel's OLED screen
    val card = Color(0xFF14191E)
    val text = Color(0xFFF1F4F7)
    val quiet = Color(0xFFA3AEB9)
    val accent = Color(0xFF2FC4A0)
    val wrong = Color(0xFFFF5A4F)
    val body = Color(0xFF8C97A4)
    val gear = Color(0xFF59636E)
    val cable = Color(0xFF6B7580)
}

class MainActivity : ComponentActivity() {
    private val model: CoachModel by viewModels()
    private lateinit var camera: PoseCamera

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        camera = PoseCamera(applicationContext, model::onBody, model::onPicture, model::onError)
        setContent {
            MaterialTheme(darkColorScheme(primary = Palette.accent, onPrimary = Color(0xFF00251C), background = Palette.bg, surface = Palette.bg, onSurface = Palette.text)) {
                val working = model.screen == Screen.WORKING
                DisposableEffect(working) {
                    if (working) camera.start(this@MainActivity)
                    onDispose { if (working) camera.stop() }
                }
                SideEffect { camera.showPicture = working && model.cameraShown }
                LaunchedEffect(working) { if (!working) model.dropPicture() }
                val awake = working || model.screen == Screen.REST
                LaunchedEffect(awake) {
                    if (awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                Surface(Modifier.fillMaxSize(), color = Palette.bg, contentColor = Palette.text) {
                    BackHandler(model.screen != Screen.HOME) { model.home() }
                    Box(Modifier.safeDrawingPadding().padding(horizontal = 20.dp)) {
                        when (model.screen) {
                            Screen.HOME -> Home(model)
                            Screen.READY -> Ready(model)
                            Screen.WORKING -> Working(model)
                            Screen.REST -> Rest(model)
                            Screen.DONE -> Done(model)
                            Screen.HISTORY -> HistoryList(model)
                        }
                    }
                }
            }
        }
    }

    // So the camera picture is not left behind in the recent apps view.
    override fun onPause() { model.dropPicture(); super.onPause() }
    override fun onDestroy() { camera.close(); super.onDestroy() }
}

@Composable private fun Big(text: String, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp)) { Text(text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }

@Composable private fun Quiet(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = Palette.quiet, fontSize = 15.sp, lineHeight = 21.sp)
@Composable private fun Title(text: String) = Text(text, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Home(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(24.dp)); Title(m.plan.name)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ m.showHistory() }, contentPadding = PaddingValues(0.dp)) { Text("History") }
            Spacer(Modifier.weight(1f)); Quiet("Version ${BuildConfig.VERSION_NAME}")
        }
        Spacer(Modifier.height(4.dp))
        m.plan.items.forEachIndexed { i, item ->
            Row(
                Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.card)
                    .clickable { m.results.clear(); m.open(i) }.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(m.exercises.getValue(m.chosen[i]).name, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    // The planned weight belongs to the planned exercise, not to a swap.
                    Quiet("${item.sets} sets of ${item.reps}" + if (m.chosen[i] == item.options.first() && item.weight.isNotEmpty()) " · ${item.weight}" else "")
                }
                if (item.options.size > 1) TextButton({ m.swap(i) }) { Text("Swap") }
            }
        }
    }
    Spacer(Modifier.height(12.dp)); Big("Start workout") { m.startWorkout() }; Spacer(Modifier.height(16.dp))
}

@Composable
private fun Ready(m: CoachModel) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> denied = !ok; if (ok) m.startSet() }
    val ex = m.exercise
    Column(Modifier.fillMaxSize()) {
        TextButton({ m.home() }, contentPadding = PaddingValues(0.dp)) { Text("Back to plan") }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Title(ex.name)
            Quiet("Set ${m.set} of ${m.item.sets} · target ${m.item.reps} reps" + if (m.side != null) " each side" else "")
            m.side?.let { Text("${it.label.replaceFirstChar(Char::uppercase)} side first", Modifier.padding(vertical = 4.dp), color = Palette.accent, fontSize = 18.sp) }
            val last = m.lastTime
            Quiet(if (last.isEmpty()) "First time doing this one" else "Last time: " + last.groupBy { it.side }.entries.joinToString("; ") { (s, sets) -> "$s ".trimStart() + sets.joinToString(", ") { "${it.reps}" } } + " reps")
            Figure(ex, null, true, Modifier.fillMaxWidth().height(260.dp).padding(vertical = 12.dp), m.side)
            Text("Phone position", fontWeight = FontWeight.Medium)
            val detail = ex.camera.substringAfter(',', "").trim()
            Quiet("Stand it upright 2 to 3 metres away. " + (if (ex.sideView) "Turn your side to it" else "Face it") + (if (detail.isEmpty()) "." else ", $detail."))
            Spacer(Modifier.height(12.dp))
            ex.steps.forEachIndexed { i, s -> Quiet("${i + 1}. $s", Modifier.padding(bottom = 6.dp)) }
        }
        if (denied) Text("Posture Coach needs the camera to check your posture. It never records.", Modifier.padding(vertical = 8.dp), color = Palette.wrong)
        Big(if (denied) "Open settings" else "Start set") {
            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            when {
                ok -> m.startSet()
                denied -> { denied = false; context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
                else -> ask.launch(Manifest.permission.CAMERA)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Working(m: CoachModel) {
    val live = m.live; val fault = live.fault; val ex = m.exercise
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ex.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                m.side?.let { Text("${it.label.replaceFirstChar(Char::uppercase)} side", color = Palette.accent, fontSize = 17.sp) }
            }
            Box(Modifier.size(10.dp).background(if (live.seen) Palette.accent else Palette.quiet, CircleShape))
            Quiet(if (live.seen) "  Watching" else "  Looking for you")
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp)) {
            Figure(ex, fault?.part, true, Modifier.fillMaxSize(), m.side)
            // Mirrored, the way a selfie view looks, and see-through so the figure stays readable.
            m.picture?.let { Image(it.asImageBitmap(), "You, live", Modifier.fillMaxSize().graphicsLayer { scaleX = -1f; alpha = 0.5f }, contentScale = ContentScale.Fit) }
        }
        val (cue, colour) = when {
            m.error != null -> m.error!! to Palette.wrong
            fault != null -> fault.cue to Palette.wrong
            !live.seen -> (live.missing?.let { "Can't see your $it" } ?: "Step into view") to Palette.quiet
            live.reps.isEmpty() -> "Ready when you are" to Palette.text
            else -> "Looking good" to Palette.accent
        }
        Text(
            cue, Modifier.fillMaxWidth().heightIn(min = 76.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = colour, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        )
        Progress(m, live.reps.size)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.card)) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp)) {
                Text("Set details", Modifier.weight(1f)); Text(if (open) "Hide" else "Show", color = Palette.accent)
            }
            if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                Text("${live.reps.size} reps, ${live.reps.count { it.good }} good", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Quiet("Set ${m.set} of ${m.item.sets}")
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Spoken cues", Modifier.weight(1f)); Switch(m.sound, { m.sound = it }) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            TextButton({ m.toggleCamera() }, Modifier.weight(1f).height(48.dp)) { Text(if (m.cameraShown) "Hide camera" else "Show camera", fontSize = 17.sp) }
            TextButton({ if (live.reps.isEmpty()) m.home() else m.finishSet() }, Modifier.weight(1f).height(48.dp)) {
                Text(if (live.reps.isEmpty()) "Stop" else "Finish set", fontSize = 17.sp)
            }
        }
    }
}

/** For information only: nothing here can be tapped or needs setting. The target comes from the plan. */
@Composable
private fun Progress(m: CoachModel, done: Int?) = Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
    listOf("Target" to m.item.reps, "Done" to done?.toString(), "Last time" to (m.lastReps?.toString() ?: "–")).forEach { (label, value) ->
        if (value != null) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.SemiBold); Quiet(label)
        }
    }
}

@Composable
private fun Result(r: SetResult) = Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
    Text("${r.exercise}: ${r.good} of ${r.reps} good", fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Quiet(r.worst?.let { "Work on: ${it.cue}" } ?: "No problems spotted")
}

@Composable
private fun Rest(m: CoachModel) = Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (m.side == Side.RIGHT) "Switch to your right side" else "Rest", fontSize = 22.sp, color = if (m.side == Side.RIGHT) Palette.accent else Palette.quiet)
        Text("${m.restLeft}", fontSize = 96.sp, fontWeight = FontWeight.SemiBold)
        Quiet("Camera is off. Set ${m.set} of ${m.item.sets}${m.side?.let { ", ${it.label} side," } ?: ""} starts by itself.")
        if (m.side != null && m.exercise.sideView) Quiet("Turn so your ${m.side!!.label} side is nearest the phone.")
        Progress(m, null)
        Spacer(Modifier.height(24.dp)); m.results.lastOrNull()?.let { Result(it) }
    }
    Big("Start next set") { m.startSet() }
    TextButton({ m.home() }, Modifier.padding(vertical = 8.dp)) { Text("End workout") }
}

@Composable
private fun Done(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(24.dp)); Title("Workout done"); Spacer(Modifier.height(8.dp)); m.results.forEach { Result(it) }
    }
    Big("Back to plan") { m.home() }; Spacer(Modifier.height(16.dp))
}

@Composable
private fun HistoryList(m: CoachModel) {
    var asking by remember { mutableStateOf(false) }
    val day = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    Column(Modifier.fillMaxSize()) {
        TextButton({ m.home() }, contentPadding = PaddingValues(0.dp)) { Text("Back to plan") }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Title("History")
            if (m.saved.isEmpty()) Quiet("Finish a set and it will show up here.", Modifier.padding(top = 8.dp))
            m.saved.groupBy { it.time.toLocalDate() }.toSortedMap(reverseOrder()).forEach { (date, sets) ->
                Text(date.format(day), Modifier.padding(top = 20.dp, bottom = 8.dp), color = Palette.quiet)
                sets.groupBy { it.exercise }.forEach { (name, rows) ->
                    Column(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.card).padding(16.dp)) {
                        Text(name, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                        rows.forEach { r ->
                            Text("Set ${r.set}${if (r.side.isEmpty()) "" else ", ${r.side}"}: ${r.reps} reps, ${r.good} good", Modifier.padding(top = 6.dp))
                            if (r.fix.isNotEmpty()) Quiet("Work on: ${r.fix}")
                        }
                    }
                }
            }
        }
        if (m.saved.isNotEmpty()) TextButton({ asking = true }, Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text("Delete history", color = Palette.wrong) }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false }, title = { Text("Delete all history?") },
        text = { Text("Every saved set on this phone will be removed. This can't be undone.") },
        confirmButton = { TextButton({ asking = false; m.clearHistory() }) { Text("Delete", color = Palette.wrong) } },
        dismissButton = { TextButton({ asking = false }) { Text("Keep") } },
    )
}

package com.posturecoach

import kotlinx.coroutines.delay
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.posturecoach.core.Side
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object Palette {
    val bg = Color.Black                 // black pixels are off on a Pixel's OLED screen
    val card = Color(0xFF12161F)
    val tint = Color(0xFF16294D)
    val text = Color(0xFFF3F6FC)
    val quiet = Color(0xFFA6B0C3)
    val accent = Color(0xFF5B9DFF)
    val glow = Brush.linearGradient(listOf(Color(0xFF1B6EF3), Color(0xFF2B45D4)))
    val wrong = Color(0xFFFF5A4F)
    val body = Color(0xFF8C97A4)
    val gear = Color(0xFF59636E)
    val cable = Color(0xFF6B7580)
}

class MainActivity : ComponentActivity() {
    private val model: CoachModel by viewModels()
    internal lateinit var camera: PoseCamera

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        camera = PoseCamera(applicationContext, model::onBody, model::onPicture, model::onError)
        setContent {
            MaterialTheme(darkColorScheme(
                primary = Palette.accent, onPrimary = Color(0xFF00183D), background = Palette.bg, surface = Palette.bg, onSurface = Palette.text,
                onSurfaceVariant = Palette.quiet, surfaceContainerHigh = Palette.card, surfaceContainerHighest = Palette.tint, outline = Palette.quiet,
            )) {
                var splash by rememberSaveable { mutableStateOf(true) }
                LaunchedEffect(Unit) { delay(1200); splash = false }
                val working = model.screen == Screen.WORKING
                DisposableEffect(working) {
                    if (working) camera.start(this@MainActivity)
                    onDispose { if (working) camera.stop() }
                }
                // Read here, not inside SideEffect, or the button would not reach the camera.
                val showPicture = working && model.cameraShown
                SideEffect { camera.showPicture = showPicture }
                LaunchedEffect(working) { if (!working) model.dropPicture() }
                val awake = working || model.screen == Screen.REST
                LaunchedEffect(awake) {
                    if (awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                Surface(Modifier.fillMaxSize(), color = Palette.bg, contentColor = Palette.text) {
                    BackHandler(model.screen != Screen.HOME && model.screen != Screen.WELCOME) { model.home() }
                    if (splash) Splash() else Box(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                        when (model.screen) {
                            Screen.WELCOME -> Welcome(model)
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
    Button(
        onClick, Modifier.fillMaxWidth().height(60.dp).background(Palette.glow, CircleShape), shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White),
    ) { Text(text, fontSize = 19.sp, fontWeight = FontWeight.Bold) }

@Composable private fun Pill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Button(
        onClick, modifier.heightIn(min = 48.dp), shape = CircleShape, contentPadding = PaddingValues(horizontal = 18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.tint, contentColor = Color(0xFFCFE0FF)),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }

@Composable private fun Back(text: String, onClick: () -> Unit) =
    Button(
        onClick, Modifier.padding(top = 8.dp, bottom = 12.dp).heightIn(min = 48.dp), shape = CircleShape, contentPadding = PaddingValues(start = 12.dp, end = 20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.tint, contentColor = Color(0xFFCFE0FF)),
    ) {
        Box(Modifier.padding(end = 6.dp).size(24.dp).drawBehind {
            val u = size.width / 24
            drawPath(Path().apply { moveTo(15 * u, 5 * u); lineTo(8 * u, 12 * u); lineTo(15 * u, 19 * u) }, Color(0xFFCFE0FF), style = Stroke(2.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        })
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }

private fun halo(color: Color) = Brush.radialGradient(listOf(color.copy(alpha = .26f), Color.Transparent))
private fun Modifier.card() = fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.card)

/** A thick round progress ring with something in the middle. */
@Composable private fun Ring(part: Float, size: Dp, thick: Dp, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.size(size).drawBehind {
        val w = thick.toPx(); val at = Offset(w / 2, w / 2); val area = Size(this.size.width - w, this.size.height - w)
        drawArc(Palette.tint, 0f, 360f, false, at, area, style = Stroke(w))
        if (part > 0f) drawArc(Brush.linearGradient(listOf(Color(0xFF7CC4FF), Color(0xFF2F6BFF))), -90f, 360f * part.coerceAtMost(1f), false, at, area, style = Stroke(w, cap = StrokeCap.Round))
    }, contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally, content = content) }

@Composable private fun Quiet(text: String, modifier: Modifier = Modifier) = Text(text, modifier, color = Palette.quiet, fontSize = 15.sp, lineHeight = 21.sp)
@Composable private fun Title(text: String) = Text(text, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)

/** The opening screen: the logo and name for just over a second. */
@Composable
private fun Splash() = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Box(Modifier.size(132.dp).clip(RoundedCornerShape(32.dp)).background(Brush.linearGradient(listOf(Color(0xFF2B45D4), Color(0xFF2F8BFF)), Offset(0f, Float.POSITIVE_INFINITY), Offset(Float.POSITIVE_INFINITY, 0f))), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_launcher), null, Modifier.requiredSize(198.dp))
    }
    Text(buildAnnotatedString { append("One"); withStyle(SpanStyle(color = Palette.accent)) { append("More") } }, fontSize = 36.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Welcome(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Box(Modifier.padding(top = 16.dp, bottom = 20.dp).card().background(halo(Palette.accent))) { Figure(m.exercises.getValue(m.chosen[0]), null, true, Modifier.fillMaxWidth().height(280.dp).padding(16.dp), null) }
        Title("Welcome to OneMore"); Spacer(Modifier.height(16.dp))
        listOf(
            "This is a trial version" to "It can miscount reps or miss a mistake. Use it as a guide, not as medical advice.",
            "Upper body only, for now" to "There is one workout so far. More will be added based on your feedback.",
        ).forEach { (title, text) ->
            Column(Modifier.padding(bottom = 10.dp).card().padding(20.dp)) { Text(title, Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold); Quiet(text) }
        }
    }
    Big("Get started") { m.welcomed() }; Spacer(Modifier.height(16.dp))
}

@Composable
private fun Home(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("OneMore", Modifier.weight(1f).padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Pill("History") { m.showHistory() }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Palette.glow).padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 24.dp)) {
                Text("Your workout", Modifier.padding(bottom = 4.dp), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium); Title(m.plan.name)
            }
            Still(m.exercises.getValue(m.chosen[0]), Modifier.size(120.dp, 168.dp).padding(vertical = 12.dp), Color.White)
        }
        Spacer(Modifier.height(16.dp))
        m.plan.items.forEachIndexed { i, item ->
            Row(
                Modifier.padding(bottom = 10.dp).card()
                    .clickable { m.results.clear(); m.open(i) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Still(m.exercises.getValue(m.chosen[i]), Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Palette.tint).padding(6.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(m.exercises.getValue(m.chosen[i]).name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    // The planned weight belongs to the planned exercise, not to a swap.
                    Quiet("${item.sets} sets of ${item.reps}" + if (m.chosen[i] == item.options.first() && item.weight.isNotEmpty()) " · ${item.weight}" else "")
                }
                if (item.options.size > 1) Pill("Swap") { m.swap(i) }
            }
        }
        Quiet("Version ${BuildConfig.VERSION_NAME}", Modifier.align(Alignment.CenterHorizontally).padding(8.dp))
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
        Back("Back to plan") { m.home() }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Title(ex.name)
            Quiet("Set ${m.set} of ${m.item.sets} · target ${m.item.reps} reps" + if (m.side != null) " each side" else "")
            m.side?.let { Text("${it.label.replaceFirstChar(Char::uppercase)} side first", Modifier.padding(vertical = 4.dp), color = Palette.accent, fontSize = 18.sp) }
            val last = m.lastTime
            Quiet(if (last.isEmpty()) "First time doing this one" else "Last time: " + last.groupBy { it.side }.entries.joinToString("; ") { (s, sets) -> "$s ".trimStart() + sets.joinToString(", ") { "${it.reps}" } } + " reps")
            Box(Modifier.padding(vertical = 14.dp).card().background(halo(Palette.accent))) { Figure(ex, null, true, Modifier.fillMaxWidth().height(280.dp).padding(16.dp), m.side) }
            Column(Modifier.card().padding(20.dp)) {
            Text("Phone position", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            val detail = ex.camera.substringAfter(',', "").trim()
            Quiet("Stand it upright 2 to 3 metres away. " + (if (ex.sideView) "Turn your side to it" else "Face it") + (if (detail.isEmpty()) "." else ", $detail."))
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.card().padding(20.dp)) {
                Text("Hand signs", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Quiet("Hold a thumbs up to start counting. Hold up an open palm, fingers pointing up, to finish the set.")
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.card().padding(20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Rest between sets", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Quiet("%d:%02d".format(m.restSeconds / 60, m.restSeconds % 60), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                Pill("−15", Modifier.semantics { contentDescription = "15 seconds less rest" }) { m.changeRest(-15) }
                Pill("+15", Modifier.semantics { contentDescription = "15 seconds more rest" }) { m.changeRest(15) }
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.card().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp)) { ex.steps.forEachIndexed { i, s -> Quiet("${i + 1}. $s", Modifier.padding(bottom = 6.dp)) } }
            Spacer(Modifier.height(12.dp))
        }
        if (denied) Text("OneMore needs the camera to check your posture. It never records.", Modifier.padding(vertical = 8.dp), color = Palette.wrong)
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
                Text(ex.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                m.side?.let { Text("${it.label.replaceFirstChar(Char::uppercase)} side", color = Palette.accent, fontSize = 17.sp) }
            }
            Row(Modifier.clip(CircleShape).background(if (live.seen) Palette.tint else Palette.card).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(if (live.seen) Palette.accent else Palette.quiet, CircleShape))
                Text(if (live.seen) "  Watching" else "  Looking for you", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(32.dp)).background(halo(if (fault != null) Palette.wrong else Palette.accent))) {
            Figure(ex, fault?.part, true, Modifier.fillMaxSize().padding(8.dp), m.side)
            // Mirrored, the way a selfie view looks, and see-through so the figure stays readable.
            m.picture?.let { Image(it.asImageBitmap(), "You, live", Modifier.fillMaxSize().graphicsLayer { scaleX = -1f; alpha = 0.5f }, contentScale = ContentScale.Fit) }
        }
        val (cue, colour) = when {
            m.error != null -> m.error!! to Palette.wrong
            m.holding -> "Keep holding" to Palette.accent
            m.phase == Phase.GET_READY -> "Get ready: ${m.startsIn}" to Palette.accent
            fault != null -> fault.cue to Palette.wrong
            !live.seen -> (live.missing?.let { "Can't see your $it" } ?: "Step into view") to Palette.quiet
            m.phase == Phase.WAITING -> "Thumbs up to start" to Palette.text
            live.reps.isEmpty() -> "Go" to Palette.text
            else -> "Looking good" to Palette.accent
        }
        Text(
            cue, Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = colour, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Text(when (m.phase) { Phase.WAITING -> "Hold it until the countdown starts"; Phase.GET_READY -> "Get into position"; Phase.COUNTING -> "Hold up your open palm to finish" }, Modifier.fillMaxWidth().padding(top = 4.dp), color = Palette.quiet, fontSize = 15.sp, textAlign = TextAlign.Center)
        Progress(m, live.reps.size)
        if (m.phase == Phase.WAITING) Big("Start now") { m.begin() }
        else Column(Modifier.card()) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text("Set details", Modifier.weight(1f)); Text(if (open) "Hide" else "Show", color = Palette.accent)
            }
            if (open) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                Text("${live.reps.size} reps, ${live.reps.count { it.good }} good", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Quiet("Set ${m.set} of ${m.item.sets}")
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Spoken cues", Modifier.weight(1f)); Switch(m.sound, { m.sound = it }) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill(if (m.cameraShown) "Hide camera" else "Show camera", Modifier.weight(1f).height(52.dp)) { m.toggleCamera() }
            Pill(if (live.reps.isEmpty()) "Stop" else "Finish set", Modifier.weight(1f).height(52.dp)) { if (live.reps.isEmpty()) m.home() else m.finishSet() }
        }
    }
}

/** For information only: nothing here can be tapped or needs setting. The target comes from the plan. */
@Composable
private fun Progress(m: CoachModel, done: Int?) = Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    // The ring is full at the lower end of the target, so 10 of "10-12".
    val goal = Regex("\\d+").find(m.item.reps)?.value?.toInt() ?: 0
    if (done != null) Ring(if (goal > 0) done.toFloat() / goal else 0f, 104.dp, 11.dp) {
        Text("$done", fontSize = 32.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold); Text("Done", color = Palette.quiet, fontSize = 13.sp, lineHeight = 16.sp)
    }
    listOf("Target" to m.item.reps, "Last time" to (m.lastReps?.toString() ?: "–")).forEach { (label, value) ->
        Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(Palette.tint).padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold); Text(label, color = Color(0xFFB9CCF0), fontSize = 15.sp)
        }
    }
}

@Composable
private fun Result(r: SetResult) = Column(Modifier.padding(bottom = 10.dp).card().padding(20.dp)) {
    Text("${r.exercise}: ${r.good} of ${r.reps} good", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Quiet(r.worst?.let { "Work on: ${it.cue}" } ?: "No problems spotted")
}

@Composable
private fun Rest(m: CoachModel) = Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (m.side == Side.RIGHT) "Switch to your right side" else "Rest", Modifier.padding(bottom = 20.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = if (m.side == Side.RIGHT) Palette.accent else Palette.text)
        Ring(m.restLeft / m.restTotal.toFloat(), 232.dp, 20.dp) {
            Text("${m.restLeft}", fontSize = 88.sp, lineHeight = 92.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("−15 s", Modifier.semantics { contentDescription = "15 seconds less" }) { m.addRest(-15) }
            Pill("+15 s", Modifier.semantics { contentDescription = "15 seconds more" }) { m.addRest(15) }
        }
        Quiet("Camera is off. Set ${m.set} of ${m.item.sets}${m.side?.let { ", ${it.label} side," } ?: ""} comes next.")
        if (m.side != null && m.exercise.sideView) Quiet("Turn so your ${m.side!!.label} side is nearest the phone.")
        Progress(m, null)
        m.results.lastOrNull()?.let { Result(it) }
    }
    Big("Start next set") { m.startSet() }
    TextButton({ m.home() }, Modifier.padding(vertical = 8.dp).heightIn(min = 48.dp)) { Text("End workout", fontSize = 16.sp) }
}

@Composable
private fun Done(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(24.dp)); Title("Workout done"); Spacer(Modifier.height(16.dp)); m.results.forEach { Result(it) }
    }
    Big("Back to plan") { m.home() }; Spacer(Modifier.height(16.dp))
}

@Composable
private fun HistoryList(m: CoachModel) {
    var asking by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    val day = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    Column(Modifier.fillMaxSize()) {
        Back("Back to plan") { m.home() }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Title("History")
            Column(Modifier.padding(top = 14.dp).card()) {
                Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text("About your data and this trial", Modifier.weight(1f)); Text(if (open) "Hide" else "Show", color = Palette.accent)
                }
                if (open) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                    Text("Saved only on this phone", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Quiet("Your sets and reps are kept here, never pictures or video. Nothing is sent anywhere or backed up, so removing the app deletes your history.")
                    Text("This is a trial version", Modifier.padding(top = 14.dp, bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Quiet("Counts can be wrong. It covers upper body only for now, and more will be added based on your feedback.")
                }
            }
            if (m.saved.isEmpty()) Quiet("Finish a set and it will show up here.", Modifier.padding(top = 16.dp))
            m.saved.groupBy { it.time.toLocalDate() }.toSortedMap(reverseOrder()).forEach { (date, sets) ->
                Text(date.format(day), Modifier.padding(top = 20.dp, bottom = 8.dp), color = Palette.quiet)
                sets.groupBy { it.exercise }.forEach { (name, rows) ->
                    Column(Modifier.padding(bottom = 10.dp).card().padding(20.dp)) {
                        Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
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

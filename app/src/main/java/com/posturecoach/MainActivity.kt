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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.posturecoach.core.Side
import com.posturecoach.core.Weight
import com.posturecoach.core.noWeightYet
import com.posturecoach.core.weightHint
import com.posturecoach.core.weightStep
import com.posturecoach.core.weightTitle
import java.time.LocalDate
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
    val onTint = Color(0xFFCFE0FF)
    val well = Color(0xFF0B0E14)
    val divider = Color(0xFF262E3C)
    val disabled = Color(0xFF232A37)
}

/** How long the screen stays on before a set or while one is paused, without a touch. */
const val BETWEEN_MS = 10 * 60_000L

class MainActivity : ComponentActivity() {
    private val model: CoachModel by viewModels()
    internal lateinit var camera: PoseCamera
    /** Counts touches, so the time until the screen may go off starts again with each one. */
    private var touches by mutableIntStateOf(0)
    override fun onUserInteraction() { super.onUserInteraction(); touches++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        camera = PoseCamera(applicationContext, model::onBody, model::onPicture, model::onError, model::onMoved)
        setContent {
            MaterialTheme(darkColorScheme(
                primary = Palette.accent, onPrimary = Color(0xFF00183D), background = Palette.bg, surface = Palette.bg, onSurface = Palette.text,
                onSurfaceVariant = Palette.quiet, surfaceContainerHigh = Palette.card, surfaceContainerHighest = Palette.tint, outline = Palette.quiet,
            ), typography = Type) {
                var splash by rememberSaveable { mutableStateOf(true) }
                LaunchedEffect(Unit) { delay(1200); splash = false }
                val working = model.screen == Screen.WORKING
                val lens = model.lens ?: Lens.FRONT
                DisposableEffect(working, lens) {
                    if (working) camera.start(this@MainActivity, lens)
                    onDispose { if (working) camera.stop() }
                }
                // Read here, not inside SideEffect, or the button would not reach the camera.
                val showPicture = working && model.cameraShown
                SideEffect { camera.showPicture = showPicture }
                LaunchedEffect(working) { if (!working) model.dropPicture() }
                val awake = working || model.screen == Screen.REST
                // Getting the weight ready takes a while too, but a workout that was left behind shouldn't empty the battery.
                val between = model.screen == Screen.READY || model.screen == Screen.PAUSED || model.screen == Screen.LENS
                LaunchedEffect(awake, between, touches) {
                    if (awake || between) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    if (between) delay(BETWEEN_MS)
                    if (!awake) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                Surface(Modifier.fillMaxSize(), color = Palette.bg, contentColor = Palette.text) {
                    BackHandler(model.screen != Screen.HOME) { model.back() }
                    val tab = Tab.entries.firstOrNull { it.screen == model.screen }
                    if (splash) Splash() else if (tab != null) Tabbed(model, tab) { when (it) { Tab.HOME -> Home(model); Tab.HISTORY -> HistoryList(model); Tab.INSIGHTS -> Insights(model) } }
                    else Box(Modifier.safeDrawingPadding().padding(horizontal = 16.dp)) {
                        when (model.screen) {
                            Screen.PLAN -> PlanScreen(model)
                            Screen.SWAP -> Swap(model)
                            Screen.LIBRARY -> Library(model, choosing = false)
                            Screen.CHOOSE -> Library(model, choosing = true)
                            Screen.EDIT -> EditRoutine(model)
                            Screen.READY -> Ready(model)
                            Screen.LENS -> ChooseLens(model)
                            Screen.WORKING -> Working(model)
                            Screen.PAUSED -> Paused(model)
                            Screen.REST -> Rest(model)
                            Screen.DONE -> Done(model)
                            Screen.ASSIST -> Assist(model)
                            Screen.PICK -> Library(model, choosing = false, picking = true)
                            Screen.HOME, Screen.HISTORY, Screen.INSIGHTS -> Unit
                        }
                    }
                    if (model.replacing != null) Ask("End your current workout?", "${model.workout?.plan?.name} isn't finished. The sets you did stay in History.", "End it and start", "Keep it", { model.replace(false) }) { model.replace(true) }
                }
            }
        }
    }

    // So the camera picture is not left behind in the recent apps view.
    override fun onPause() { model.dropPicture(); super.onPause() }
    // The camera stops when the app is out of sight, so a running set is paused with its reps kept.
    override fun onStop() { if (!isChangingConfigurations) model.hidden(); super.onStop() }
    override fun onDestroy() { camera.close(); super.onDestroy() }
}

/** The one main action of a screen. When it is not [enabled], its text says what is missing. */
@Composable internal fun Big(text: String, modifier: Modifier = Modifier, height: Dp = 58.dp, enabled: Boolean = true, onClick: () -> Unit) =
    Button(
        onClick, modifier.fillMaxWidth().heightIn(min = height).then(if (enabled) Modifier.background(Palette.glow, CircleShape) else Modifier), enabled, shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White, disabledContainerColor = Palette.disabled, disabledContentColor = Palette.quiet),
    ) { Text(text, fontSize = if (enabled) 19.sp else 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }

@Composable internal fun Pill(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: Icon? = null, onClick: () -> Unit) =
    Button(
        onClick, modifier.heightIn(min = 48.dp), enabled, shape = CircleShape, contentPadding = PaddingValues(horizontal = 18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.tint, contentColor = Palette.onTint),
    ) { icon?.let { Draw(it, 20.dp, Palette.onTint, Modifier.padding(end = 10.dp)) }; Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }

/** A 17 sp button with an icon as tall as its text. [ai] is white, which is kept for AI. */
@Composable internal fun Labelled(text: String, icon: Icon, ai: Boolean, modifier: Modifier = Modifier, side: Dp = 14.dp, onClick: () -> Unit) =
    Button(
        onClick, modifier.heightIn(min = 48.dp), shape = CircleShape, contentPadding = PaddingValues(horizontal = side),
        colors = ButtonDefaults.buttonColors(containerColor = if (ai) Color.White else Palette.tint, contentColor = if (ai) Color(0xFF12307A) else Palette.onTint),
    ) { Draw(icon, 15.dp, if (ai) Color(0xFF1B6EF3) else Palette.onTint, Modifier.padding(end = 9.dp).wrapContentWidth(unbounded = true)); Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }

@Composable internal fun Back(text: String, modifier: Modifier = Modifier.padding(top = 8.dp, bottom = 12.dp), onClick: () -> Unit) =
    Button(
        onClick, modifier.heightIn(min = 48.dp), shape = CircleShape, contentPadding = PaddingValues(horizontal = 18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.tint, contentColor = Palette.onTint),
    ) { Draw(Icon.BACK, 16.dp, Color.White, Modifier.padding(end = 12.dp).wrapContentWidth(unbounded = true)); Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }

private fun halo(color: Color) = Brush.radialGradient(listOf(color.copy(alpha = .26f), Color.Transparent))
internal fun Modifier.card() = fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.card)
/** The heading inside a card. */
@Composable internal fun Heading(text: String, modifier: Modifier = Modifier) = Text(text, modifier, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)

/** A thick round progress ring with something in the middle. */
@Composable private fun Ring(part: Float, size: Dp, thick: Dp, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.size(size).drawBehind {
        val w = thick.toPx(); val at = Offset(w / 2, w / 2); val area = Size(this.size.width - w, this.size.height - w)
        drawArc(Palette.tint, 0f, 360f, false, at, area, style = Stroke(w))
        if (part > 0f) drawArc(Color(0xFF4A86F7), -90f, 360f * part.coerceAtMost(1f), false, at, area, style = Stroke(w, cap = StrokeCap.Round))
    }, contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally, content = content) }

@Composable internal fun Quiet(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = Text(text, modifier, color = Palette.quiet, fontSize = 15.sp, lineHeight = 21.sp, textAlign = align)
@Composable internal fun Title(text: String) = Text(text, fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold)

/** The opening screen: the logo and name for just over a second. */
@Composable
private fun Splash() = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Box(Modifier.size(132.dp).clip(RoundedCornerShape(32.dp)).background(Brush.linearGradient(listOf(Color(0xFF2B45D4), Color(0xFF2F8BFF)), Offset(0f, Float.POSITIVE_INFINITY), Offset(Float.POSITIVE_INFINITY, 0f))), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.ic_launcher), null, Modifier.requiredSize(198.dp))
    }
    Text(buildAnnotatedString { append("One"); withStyle(SpanStyle(color = Palette.accent)) { append("More") } }, fontSize = 36.sp, fontWeight = FontWeight.Bold)
}

/** Offers to carry on with the set that just ended, in case it ended by mistake. */
@Composable private fun Again(m: CoachModel) = m.last?.let {
    m.ended?.let { why -> Quiet(why) }
    Pill("Not finished? Continue ${if (it.index == m.index) "that set" else m.nameOf(it)}", Modifier.padding(vertical = 10.dp).fillMaxWidth()) { m.withLens { m.reopen() } }
}

/** The way out of a workout screen. The workout stays where it is. */
@Composable private fun WayOut(m: CoachModel) = Back(if (m.alone) "Back to exercises" else "Back to routine") { m.back() }

@Composable
private fun Ready(m: CoachModel) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> denied = !ok; if (ok) m.startSet() }
    val ex = m.exercise
    Column(Modifier.fillMaxSize()) {
        WayOut(m)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            m.last?.takeIf { it.index != m.index }?.let { Text("✓ ${m.nameOf(it)}. Next up:", color = Palette.accent, fontSize = 17.sp) }
            Title(ex.name)
            Quiet("${m.place} · target ${m.item.reps} reps" + if (m.side != null) " each side" else "")
            m.side?.let { Text("${it.label.replaceFirstChar(Char::uppercase)} side ${if (it == Side.LEFT) "first" else "next"}", Modifier.padding(vertical = 4.dp), color = Palette.accent, fontSize = 18.sp) }
            val last = m.lastTime
            Quiet(if (last.isEmpty()) "First time doing this one" else "Last time: " + Weight.summary(last.map { it.reps }, last.map { it.side }, last.map { it.weight }))
            m.error?.let { Text(it, Modifier.padding(top = 6.dp), color = Palette.wrong) }
            Text(if (ex.sideView) "Turn your side to the phone" else "Face the phone", Modifier.padding(top = 8.dp), color = Palette.accent, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Again(m)
            WeightCard(m, ex.weightTitle)
            Box(Modifier.padding(vertical = 14.dp).card().background(halo(Palette.accent))) { Figure(ex, null, true, Modifier.fillMaxWidth().height(280.dp).padding(16.dp), m.side) }
            Column(Modifier.card().padding(20.dp)) {
            Text("Phone position", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            val detail = ex.camera.substringAfter(',', "").trim()
            Quiet("Stand it upright 2 to 3 metres away, " + (if (m.lens == Lens.BACK) "back facing you. You won't see the screen, so turn the sound up. " else "screen facing you. ") + (if (ex.sideView) "Turn your side to the camera" else "Face the camera") + (if (detail.isEmpty()) "." else ", $detail."))
            }
            Spacer(Modifier.height(12.dp))
            m.lens?.let { LensCard(it, m::useLens); Spacer(Modifier.height(12.dp)) }
            Column(Modifier.card().padding(20.dp)) {
                Text("Hand signs", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Quiet("Hold a thumbs up to start counting. Hold up an open palm, fingers pointing up, to finish the set.")
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.card().padding(20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Rest between sets", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Quiet("%d:%02d".format(m.restSeconds / 60, m.restSeconds % 60), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                Pill("−15", Modifier.semantics { contentDescription = "15 seconds less rest" }) { m.changeRest(-15) }
                Pill("+15", Modifier.semantics { contentDescription = "15 seconds more rest" }) { m.changeRest(15) }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.card().padding(20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Time to get ready", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Quiet("${m.readySeconds} seconds to pick up your weight", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                Pill("−1", Modifier.semantics { contentDescription = "1 second less to get ready" }) { m.changeReady(-1) }
                Pill("+1", Modifier.semantics { contentDescription = "1 second more to get ready" }) { m.changeReady(1) }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.card().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 14.dp)) { ex.steps.forEachIndexed { i, s -> Quiet("${i + 1}. $s", Modifier.padding(bottom = 6.dp)) } }
            if (m.builtIn.items.none { ex.id in it.options }) Quiet("This one is new and not yet tested with real people. If the count looks wrong, trust your own.", Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(12.dp)); if (denied) Text("OneMore needs the camera to check your posture. It never records.", Modifier.padding(vertical = 8.dp), color = Palette.wrong)
        Big(if (denied) "Open settings" else if (m.workout?.finished(m.index) == true) "Do an extra set" else "Start set") {
            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            when {
                m.lens == null -> m.withLens { m.startSet() }
                ok -> m.startSet()
                denied -> { denied = false; context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
                else -> ask.launch(Manifest.permission.CAMERA)
            }
        }
        val swap = m.here != null && m.canSwap(m.index); val skip = m.workout?.canSkip == true
        if (swap || skip) Row {
            if (swap) Box(Modifier.weight(1f)) { Link("Swap exercise") { m.openSwap(m.index) } }
            if (skip) Box(Modifier.weight(1f)) { Link("Skip exercise") { m.skip() } }
        } else Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Working(m: CoachModel) {
    val live = m.live; val fault = live.fault; val ex = m.exercise
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(ex.name, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.padding(end = 8.dp).size(9.dp).background(if (live.seen) Palette.accent else Palette.quiet, CircleShape))
                    Quiet((listOf(if (live.seen) "Watching" else "Looking for you") + listOfNotNull(m.side?.let { "${it.label} side" }, m.weight?.let(Weight::label))).joinToString(" · "))
                }
            }
            Pill(if (m.cameraShown) "Hide camera" else "Show camera", icon = Icon.CAMERA) { m.toggleCamera() }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(28.dp)).background(halo(if (fault != null) Palette.wrong else Palette.accent))) {
            // The front camera is mirrored, the way a selfie view looks. The person is in full view, and the figure moves to the corner.
            if (m.cameraShown) {
                // Until the first picture comes, the space for it has the shape that cameras usually give.
                var shape by remember { mutableFloatStateOf(.75f) }
                m.picture?.let { SideEffect { shape = it.width.toFloat() / it.height } }
                Box(Modifier.align(Alignment.Center).aspectRatio(shape)) {
                    m.picture?.let { Image(it.asImageBitmap(), "You, live", Modifier.fillMaxSize().graphicsLayer { scaleX = if (m.mirrored) -1f else 1f }, contentScale = ContentScale.Fit) }
                    FlipButton(m.lens ?: Lens.FRONT, Modifier.align(Alignment.BottomEnd).padding(12.dp)) { m.flip() }
                }
            }
            Figure(ex, fault?.part, true, if (m.cameraShown) Modifier.padding(12.dp).size(112.dp, 150.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xB8000000)).padding(6.dp) else Modifier.fillMaxSize().padding(8.dp), m.side)
        }
        val (cue, colour) = when {
            m.error != null -> m.error!! to Palette.wrong
            m.holding -> (if (m.phase == Phase.WAITING) "Thumbs up seen" else "Palm seen") to Palette.accent
            m.phase == Phase.GET_READY -> "Get ready: ${m.startsIn}" to Palette.accent
            fault != null -> fault.cue to Palette.wrong
            !live.seen -> (live.missing?.let { "Can't see your $it" } ?: "Step into view") to Palette.quiet
            m.phase == Phase.WAITING -> "Thumbs up to ${if (live.reps.isEmpty()) "start" else "continue"}" to Palette.text
            live.reps.isEmpty() -> "Go" to Palette.text
            live.reps.size == m.goal -> "Target reached" to Palette.accent
            else -> "Looking good" to Palette.accent
        }
        Text(
            cue, Modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = colour, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Text(if (!live.seen && m.phase != Phase.GET_READY) (if (live.missing != null) "Move back, or tilt the phone" else "The phone needs to see your whole body") else when {
            m.phase == Phase.GET_READY -> if (live.facing) "Turn your side to the phone" else "Get into position"
            m.phase == Phase.WAITING -> if (m.holding || !live.facing) "Keep your thumb up until the countdown starts" else "Turn your side to the phone first"
            m.holding -> "Keep your palm up to finish the set"
            live.facing -> "Reps count. Turn your side to the phone for form checks"
            else -> "Hold up your open palm to finish"
        }, Modifier.fillMaxWidth().padding(top = 4.dp), color = Palette.quiet, fontSize = 15.sp, textAlign = TextAlign.Center)
        Progress(m, live.reps.size)
        if (m.phase == Phase.WAITING) Big("Start countdown") { m.begin() }
        else Column(Modifier.card()) {
            Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text("Set details", Modifier.weight(1f)); Text(if (open) "Hide" else "Show", color = Palette.accent)
            }
            if (open) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                Text("${live.reps.size} reps, ${live.reps.count { it.good }} with good form", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Quiet(m.place)
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Spoken cues", Modifier.weight(1f)); Switch(m.sound, { m.sound = it }) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Pause", Modifier.weight(1f).height(52.dp)) { m.pause() }
            if (live.reps.isNotEmpty()) Pill("Finish set", Modifier.weight(1f).height(52.dp)) { m.finishSet() }
        }
    }
}

/** For information only: nothing here can be tapped or needs setting. The target comes from the plan. */
@Composable
private fun Progress(m: CoachModel, done: Int?) = Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    // The ring is full at the lower end of the target. The number is large enough to read from a few metres away.
    if (done != null) Ring(if (m.goal > 0) done.toFloat() / m.goal else 0f, 118.dp, 13.dp) {
        Text("$done", fontSize = 44.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold); Text("Reps", color = Palette.quiet, fontSize = 14.sp, lineHeight = 18.sp)
    }
    listOf("Target" to m.item.reps, "Last time" to (m.lastReps?.toString() ?: "–")).forEach { (label, value) ->
        Column(Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).background(Palette.tint).padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(value, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold); Text(label, color = Color(0xFFB9CDF5), fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
}

@Composable
private fun Result(r: SetResult) = Column(Modifier.padding(bottom = 10.dp).card().padding(20.dp)) {
    Text("${r.exercise}: ${reps(r.reps)}${at(r.weight)}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Quiet(if (r.fix.isEmpty()) "Good form all the way" else "${r.good} of ${r.reps} with good form. Work on: ${r.fix}")
}

@Composable internal fun Link(text: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp)) { Text(text, fontSize = 16.sp) }

internal fun reps(n: Int) = if (n == 1) "1 rep" else "$n reps"
internal fun at(kg: Double?) = if (kg == null) "" else " at ${Weight.label(kg)}"

/** A weight in kilograms to type in. Only what can become a weight is accepted. */
@Composable
private fun WeightField(text: String, name: String, modifier: Modifier, change: (String) -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        text, { if (it.isEmpty() || it == "0" || it.matches(Regex("0?[.,]0?")) || Weight.parse(it) != null && it.length <= 6) change(it) }, modifier.semantics { contentDescription = name }, singleLine = true, shape = RoundedCornerShape(12.dp),
        placeholder = { Text("–", Modifier.fillMaxWidth(), fontSize = 22.sp, textAlign = TextAlign.Center) }, suffix = { Text("kg") }, textStyle = LocalTextStyle.current.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() },
    )
}

/** What the person lifts in the next set. It can be left empty. */
@Composable
private fun WeightCard(m: CoachModel, title: String, brief: Boolean = false) = Column(Modifier.padding(top = 14.dp).card().padding(16.dp)) {
    val ex = m.exercise
    var text by remember(ex.id) { mutableStateOf(Weight.number(m.weight)) }
    fun step(by: Double) { m.weight = Weight.step(m.weight, by); text = Weight.number(m.weight) }
    Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    // The planned weight belongs to the planned exercise, not to a swap.
    val planned = m.item.weight.takeIf { it.isNotEmpty() && ex.id == m.item.options.first() }?.let { "Planned: $it" }
    if (!brief) listOfNotNull(planned, ex.weightHint.ifEmpty { null }).forEach { Quiet(it) }
    // Before the first set, the top of the page already gives the weights of last time.
    val before = m.lastTime
    if (brief || before.none { it.weight != null }) m.lastWeight?.let { Text(it, fontSize = 15.sp, lineHeight = 21.sp) }
        ?: ex.noWeightYet.takeIf { !brief && it.isNotEmpty() && before.isNotEmpty() && m.weight == null }?.let { Quiet(it) }
    Row(Modifier.padding(top = 10.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val by = Weight.number(ex.weightStep)
        Pill("−", Modifier.semantics { contentDescription = "$by kg less" }, m.weight != null) { step(-ex.weightStep) }
        WeightField(text, "$title in kilograms", Modifier.weight(1f)) { text = it; m.weight = Weight.parse(it) }
        Pill("+", Modifier.semantics { contentDescription = "$by kg more" }) { step(ex.weightStep) }
    }
}

/** A set that is on hold. Everything the person can do next is here. */
@Composable
private fun Paused(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    val done = m.workout?.part?.size ?: 0
    WayOut(m)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Title("Paused")
        Quiet("${m.exercise.name} · ${m.place}${m.side?.let { ", ${it.label} side" } ?: ""}")
        Column(Modifier.padding(top = 14.dp).card().padding(20.dp)) {
            Text(if (done == 0) "No reps yet" else "${reps(done)} so far", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Quiet("The camera is off. Your reps and your place are saved, so you can close the app and continue later.")
        }
        Box(Modifier.padding(vertical = 10.dp).card().background(halo(Palette.accent))) { Still(m.exercise, Modifier.fillMaxWidth().height(260.dp).padding(16.dp)) }
    }
    Spacer(Modifier.height(12.dp)); Big("Continue set") { m.withLens { m.startSet() } }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
        if (done > 0) Pill("Finish set", Modifier.weight(1f).height(52.dp)) { m.finishSet() }
        if (m.workout?.canSkip == true) Pill(if (m.workout?.finished(m.index) == true) "Next exercise" else "Skip exercise", Modifier.weight(1f).height(52.dp)) { m.skip() }
    }
    Link("End workout") { m.end() }
}

@Composable
private fun Rest(m: CoachModel) = Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    Row(Modifier.fillMaxWidth()) { WayOut(m) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (m.side == Side.RIGHT) "Switch to your right side" else "Rest", Modifier.padding(bottom = 20.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = if (m.side == Side.RIGHT) Palette.accent else Palette.text)
        Ring(m.restLeft / m.restTotal.toFloat(), 232.dp, 20.dp) {
            Text("${m.restLeft}", fontSize = 88.sp, lineHeight = 92.sp, fontWeight = FontWeight.Bold, color = if (m.restPaused) Palette.quiet else Palette.text)
        }
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("−15 s", Modifier.semantics { contentDescription = "15 seconds less" }) { m.addRest(-15) }
            Pill(if (m.restPaused) "Continue" else "Pause") { m.toggleRest() }
            Pill("+15 s", Modifier.semantics { contentDescription = "15 seconds more" }) { m.addRest(15) }
        }
        m.error?.let { Text(it, color = Palette.wrong, textAlign = TextAlign.Center) }
        Quiet("Next: ${m.exercise.name}, ${m.setName.lowercase()}${m.side?.let { ", ${it.label} side" } ?: ""}. The camera is off.", Modifier.fillMaxWidth(), TextAlign.Center)
        if (m.side != null && m.exercise.sideView) Quiet("Turn so your ${m.side!!.label} side is nearest the phone.")
        Again(m)
        WeightCard(m, if (m.side == Side.RIGHT) m.exercise.weightTitle else "${m.exercise.weightTitle} for the next set", brief = true)
        Progress(m, null)
        m.results.lastOrNull()?.let { Result(it) }
    }
    Spacer(Modifier.height(12.dp)); Big("Start next set") { m.startSet() }
    Row(Modifier.fillMaxWidth()) {
        if (m.workout?.canSkip == true) Box(Modifier.weight(1f)) { Link("Skip exercise") { m.skip() } }
        Box(Modifier.weight(1f)) { Link("End workout") { m.end() } }
    }
}

@Composable
private fun Done(m: CoachModel) = Column(Modifier.fillMaxSize()) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(24.dp)); Title(if (m.workout?.let { it.doneCount < it.spots.size } == true) "Workout ended" else "Workout done")
        m.workout?.let { if (it.spots.size > 1) Quiet("${it.doneCount} of ${it.spots.size} exercises done") }
        Spacer(Modifier.height(16.dp)); m.results.forEach { Result(it) }; Again(m)
        m.workout?.takeIf { it.spots.size > 1 && it.pending.isNotEmpty() }?.let { w ->
            Text("Still to do", Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Column(Modifier.card().padding(8.dp)) {
                w.pending.forEachIndexed { n, i ->
                    if (n > 0) Line(Modifier.padding(horizontal = 6.dp))
                    Numbered("${i + 1}", m.exercises.getValue(w.chosen[i]), w.left(i), Modifier.clip(RoundedCornerShape(20.dp)).clickable { m.open(i) }.padding(horizontal = 6.dp, vertical = 12.dp))
                }
            }
        }
    }
    if (m.workout?.let { it.doneCount < it.spots.size } == true) { Pill("Keep going", Modifier.fillMaxWidth().height(52.dp)) { m.resume() }; Spacer(Modifier.height(10.dp)) }
    Big("Back to home") { m.home() }; Spacer(Modifier.height(16.dp))
}

@Composable
internal fun ColumnScope.HistoryList(m: CoachModel) {
    var asking by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var weighing by remember { mutableStateOf<List<SavedSet>?>(null) }
    var said by remember { mutableStateOf<Pair<LocalDate, Boolean>?>(null) }
    val reach = reach()
    val day = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
            Title("History")
            Column(Modifier.padding(top = 12.dp).card()) {
                Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Text("About your data and this trial", Modifier.weight(1f)); Text(if (open) "Hide" else "Show", color = Palette.accent)
                }
                if (open) Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                    Text("Saved only on this phone", Modifier.padding(bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Quiet("Your sets, reps and weights are kept here, never pictures or video. Nothing is sent anywhere or backed up, so removing the app deletes your history.")
                    Text("This is a trial version", Modifier.padding(top = 14.dp, bottom = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Quiet("Counts can be wrong. Exercises outside Upper Body Pull are new and less tested. More will be added based on your feedback.")
                }
            }
            if (m.saved.isEmpty()) Quiet("Finish a set and it will show up here.", Modifier.padding(top = 16.dp))
            m.saved.groupBy { it.time.toLocalDate() }.toSortedMap(reverseOrder()).forEach { (date, sets) ->
                val name = date.format(day)
                Column(Modifier.padding(top = 12.dp).card().padding(start = 20.dp, top = 12.dp, end = 12.dp, bottom = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { said = date to reach.copy(dayText(name, sets), "OneMore workout") }.semantics { contentDescription = "Copy $name" }, Alignment.Center) { Draw(Icon.COPY, 22.dp, Palette.onTint) }
                    }
                    said?.takeIf { it.first == date }?.let { (_, ok) -> Text(if (ok) "Copied. You can paste it anywhere." else "This could not be copied. Try again.", Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = if (ok) Palette.accent else Palette.wrong, fontSize = 15.sp) }
                    sets.groupBy { it.exercise }.entries.forEachIndexed { n, (exercise, rows) ->
                        if (n > 0) Line(Modifier.padding(top = 12.dp, end = 8.dp))
                        val word = if (rows.all { it.weight == null }) "Add weight" else "Change weight"
                        Row(Modifier.padding(top = if (n > 0) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(exercise, Modifier.weight(1f), fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
                            TextButton({ weighing = rows }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "$word, $exercise, $name" }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(word, fontSize = 16.sp) }
                        }
                        rows.forEach { r ->
                            Text("${r.label}: ${reps(r.reps)}${at(r.weight)}, ${r.good} good", Modifier.padding(top = 4.dp, end = 8.dp))
                            if (r.fix.isNotEmpty()) Quiet("Work on: ${r.fix}", Modifier.padding(end = 8.dp))
                        }
                    }
                }
            }
        m.historyError?.let { Text(it, color = Palette.wrong) }
        if (m.saved.isNotEmpty()) TextButton({ asking = true }, Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Text("Delete history", color = Palette.wrong) }
    weighing?.let { rows -> Weigh(rows, { weighing = null }) { m.reweigh(it) } }
    if (asking) Ask("Delete all history?", "Every saved set on this phone will be removed. This can't be undone.", "Delete", "Keep", { asking = false }) { m.clearHistory() }
}

/** Adds or corrects the weight of sets already done. */
@Composable
private fun Weigh(rows: List<SavedSet>, close: () -> Unit, keep: (Map<SavedSet, Double?>) -> Unit) {
    val texts = remember { mutableStateListOf<String>().apply { addAll(rows.map { Weight.number(it.weight) }) } }
    AlertDialog(
        onDismissRequest = close, title = { Text(rows.first().exercise) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                rows.forEachIndexed { i, r ->
                    val name = r.label
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(name, fontSize = 17.sp); Quiet(reps(r.reps)) }
                        WeightField(texts[i], "$name, weight in kilograms", Modifier.width(150.dp)) { texts[i] = it }
                    }
                }
            }
        },
        confirmButton = { TextButton({ close(); keep(rows.zip(texts.map(Weight::parse)).toMap()) }) { Text("Save") } }, dismissButton = { TextButton(close) { Text("Cancel") } },
    )
}

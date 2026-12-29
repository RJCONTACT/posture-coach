package com.posturecoach

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

/** The three pages that the floating bar goes to. No other screen has the bar. */
enum class Tab(val label: String, val icon: Icon, val screen: Screen) {
    HOME("Home", Icon.HOME, Screen.HOME), HISTORY("History", Icon.HISTORY, Screen.HISTORY), INSIGHTS("Insights", Icon.INSIGHTS, Screen.INSIGHTS)
}

private val NAV = 66.dp
private val INK = Color(0xFF14203A)
private val IDLE = Color(0xFFC3CDDF)

/** The three pages, which scroll under the floating bar. The logo and the bar stay where they are while one page fades into the next. */
@Composable
internal fun Tabbed(m: CoachModel, tab: Tab, content: @Composable ColumnScope.(Tab) -> Unit) {
    val scroll = rememberScrollState(); val go = rememberCoroutineScope()
    // The next page starts at its top. The one that fades out stays where it was scrolled to.
    var left by remember { mutableIntStateOf(0) }
    DisposableEffect(tab) { onDispose { left = scroll.value; scroll.dispatchRawDelta(-scroll.value.toFloat()) } }
    var small by remember { mutableStateOf(false) }
    val watch = remember { object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.y < -4) small = true else if (consumed.y > 4) small = false
            return Offset.Zero
        }
    } }
    val page = rememberGraphicsLayer(); val bars = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val below = maxOf(16.dp, bars + 8.dp)
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().drawWithContent { if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) drawContent() else { page.record { drawRect(Palette.bg); this@drawWithContent.drawContent() }; drawLayer(page) } }
                .nestedScroll(watch).verticalScroll(scroll).statusBarsPadding().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = below + NAV + 24.dp),
        ) {
            Brand()
            AnimatedContent(tab, transitionSpec = { (fadeIn(tween(240, 60)) togetherWith fadeOut(tween(120))) using null }, label = "page") { page ->
                Column(Modifier.fillMaxWidth().graphicsLayer { if (page != tab) translationY = -left.toFloat() }) { content(page) }
            }
        }
        Bar(tab, small, page, scroll, Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = below)) { to ->
            small = false
            if (to == tab) go.launch { scroll.animateScrollTo(0) } else m.go(to)
        }
    }
}

@Composable
private fun Bar(now: Tab, small: Boolean, page: GraphicsLayer, scroll: ScrollState, modifier: Modifier, go: (Tab) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val part by animateFloatAsState(if (small) 1f else 0f, label = "nav")
    val at = animateFloatAsState(now.ordinal.toFloat(), tween(320, easing = CubicBezierEasing(.3f, 0f, .1f, 1f)), label = "tab")
    val width = lerp(maxWidth, NAV, part); val shape = RoundedCornerShape(33.dp)
    Box(Modifier.size(width, NAV)) {
        Box(Modifier.matchParentSize().shadow(14.dp, shape, clip = false).clip(shape).glass(page, scroll).border(1.dp, Brush.verticalGradient(listOf(Color(0x73FFFFFF), Color(0x47FFFFFF))), shape))
        // The names go first and the house comes last, so the two are never on top of each other.
        if (part < .6f) Box(Modifier.requiredWidth(maxOf(width, 200.dp)).height(NAV).padding(7.dp).alpha(1 - part / .6f)) {
            // The frost behind the selected tab glides to the next one.
            val each = (maxOf(width, 200.dp) - 18.dp) / 3
            Box(Modifier.offset { IntOffset(((each + 2.dp) * at.value).roundToPx(), 0) }.size(each, 52.dp).clip(RoundedCornerShape(26.dp)).frost())
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { Tab.entries.forEach { t -> Item(t, t == now, Modifier.weight(1f)) { go(t) } } }
        }
        else Box(Modifier.matchParentSize().clip(CircleShape).selectable(now == Tab.HOME, role = Role.Tab) { go(Tab.HOME) }.semantics { contentDescription = "Home" }, Alignment.Center) { Draw(Icon.HOME, 26.dp, Color.White, Modifier.alpha((part - .6f) / .4f)) }
    }
}

@Composable
private fun Item(tab: Tab, on: Boolean, modifier: Modifier, click: () -> Unit) = Box(modifier.height(52.dp)) {
    val color by animateColorAsState(if (on) INK else IDLE, tween(250), label = "ink")
    // A fixed text size keeps the three names in their places. The page itself follows the phone's text size.
    val fixed = with(LocalDensity.current) { 13.dp.toSp() }; val line = with(LocalDensity.current) { 16.dp.toSp() }
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).selectable(on, role = Role.Tab, onClick = click)
            .semantics { if (tab == Tab.INSIGHTS) contentDescription = "Insights, coming soon" },
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Draw(tab.icon, 24.dp, color)
        Text(tab.label, color = color, fontSize = fixed, lineHeight = line, letterSpacing = .1.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
    if (tab == Tab.INSIGHTS) SoonTag("Soon", 11, 8.dp, Modifier.align(Alignment.TopCenter).offset(y = (-16).dp))
}

@Composable
internal fun SoonTag(text: String, size: Int, side: Dp, modifier: Modifier = Modifier) = with(LocalDensity.current) {
    Box(modifier.clip(CircleShape).background(Color(0xFF33415F)).border(1.dp, Color(0x42FFFFFF), CircleShape).padding(horizontal = side, vertical = if (size > 11) 3.dp else 0.dp)) {
        Text(text, color = Color(0xFFEAF0FB), fontSize = size.dp.toSp(), lineHeight = 18.dp.toSp(), letterSpacing = .2.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Fine grain, so the selected tab looks like frosted glass. */
private val grain by lazy {
    val side = 96; val random = Random(7); val dots = IntArray(side * side) { val v = random.nextInt(256); (random.nextInt(26) shl 24) or (v shl 16) or (v shl 8) or v }
    ShaderBrush(ImageShader(android.graphics.Bitmap.createBitmap(dots, side, side, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}
private fun Modifier.frost() = background(Brush.verticalGradient(listOf(Color(0xDBDEE8FA), Color(0xC2C4D2EC)))).background(grain)
    .border(1.dp, Brush.verticalGradient(0f to Color(0xB3FFFFFF), .12f to Color(0x59FFFFFF)), RoundedCornerShape(26.dp))

/** Blurs the page behind the bar. Before Android 12 that isn't possible, so the bar is nearly solid there. */
@Composable
private fun Modifier.glass(page: GraphicsLayer, scroll: ScrollState): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return background(Color(0xF51C2436))
    val behind = rememberGraphicsLayer(); val blur = with(LocalDensity.current) { 9.dp.toPx() }
    var at by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(behind, blur) { behind.renderEffect = frosted(blur) }
    return onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        scroll.value // Draws again whenever the page moves.
        if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) { drawRect(Color(0xF51C2436)); return@drawBehind }
        // A little more than the bar, so the blur has something to take in at the edges.
        val more = (blur * 3).roundToInt()
        behind.record(size = IntSize(size.width.roundToInt() + more * 2, size.height.roundToInt() + more * 2)) { translate(more - at.x, more - at.y) { drawLayer(page) } }
        translate(-more.toFloat(), -more.toFloat()) { drawLayer(behind) }
        drawRect(Color(0x2996B4EB))
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private fun frosted(blur: Float) = RenderEffect.createColorFilterEffect(
    android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(1.7f) }), RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP),
).asComposeRenderEffect()

package com.posturecoach

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.posturecoach.core.BodyMap
import com.posturecoach.core.Muscles
import com.posturecoach.core.Shape

/** One file holds every weight of the font. Its licence is in assets/figtree-OFL.txt. */
@OptIn(ExperimentalTextApi::class)
val Figtree = FontFamily(listOf(400, 500, 600, 700).map { Font(R.font.figtree, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

/** Figtree everywhere, with digits of the same width, so numbers don't jump as they change. */
val Type = Typography().run {
    fun TextStyle.ours() = copy(fontFamily = Figtree, fontFeatureSettings = "tnum", letterSpacing = 0.sp)
    Typography(
        displayLarge.ours(), displayMedium.ours(), displaySmall.ours(), headlineLarge.ours(), headlineMedium.ours(), headlineSmall.ours(), titleLarge.ours(), titleMedium.ours(), titleSmall.ours(),
        bodyLarge.ours(), bodyMedium.ours(), bodySmall.ours(), labelLarge.ours(), labelMedium.ours(), labelSmall.ours(),
    )
}

/** A drawing from the design, [width] by [height]. Lines have round ends. A filled one has no [line]. */
class Icon(vararg paths: String, val width: Float = 24f, val height: Float = 24f, val line: Float = 2f, val brush: Brush? = null, private val x: Float = 0f, private val y: Float = 0f) {
    val paths: List<Path> by lazy { paths.map { p -> PathParser().parsePathString(p).toPath().apply { translate(Offset(-x, -y)) } } }

    companion object {
        val HOME = Icon("M4 11.3c0-.95.43-1.84 1.17-2.43l4.9-3.93a3.1 3.1 0 0 1 3.86 0l4.9 3.93A3.1 3.1 0 0 1 20 11.3v5.2a4.2 4.2 0 0 1-4.2 4.2H8.2A4.2 4.2 0 0 1 4 16.5Z", "M9.2 15.7c1.7 1.3 3.9 1.3 5.6 0")
        val HISTORY = Icon("M4.3 9.3a8.3 8.3 0 1 1-.55 3.3", "M3.9 4.9v2.9c0 .9.7 1.6 1.6 1.6h2.9", "M12 8v3.3c0 .5.24.97.64 1.27l2 1.5")
        val INSIGHTS = Icon("M5.2 18.8v-3.6M12 18.8v-8.3M18.8 18.8V5.2", line = 3.2f)
        val SPARK = Icon("M8 2.5 9.6 7 14 8.6 9.6 10.2 8 14.7 6.4 10.2 2 8.6 6.4 7z", "M14.5 1.8v3.6M12.7 3.6h3.6", width = 17.2f, height = 15f, line = 1.8f, x = 1f, y = .85f)
        val PLUS = Icon("M7.5 1.1v12.8M1.1 7.5h12.8", width = 15f, height = 15f, line = 2.2f)
        val BACK = Icon("M8 2 2 8l6 6", width = 10f, height = 16f, line = 2.4f)
        val NEXT = Icon("M2 2l6 6-6 6", width = 10f, height = 16f, line = 2.4f)
        val CAMERA = Icon("M5.5 6h7a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3h-7a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3Z", "M15.5 10.8 21.5 7.5v9l-6-3.3")
        val FLIP = Icon("M4 10a8.3 8.3 0 0 1 14.8-3M20 14a8.3 8.3 0 0 1-14.8 3M19 3v4h-4M5 21v-4h4")
        val COPY = Icon("M12 9h6a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3h-6a3 3 0 0 1-3-3v-6a3 3 0 0 1 3-3Z", "M5 15H4a1 1 0 0 1-1-1V5a2 2 0 0 1 2-2h9a1 1 0 0 1 1 1v1")
        val PASTE = Icon("M16 4h1a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h1", "M9.5 2h5A1.5 1.5 0 0 1 16 3.5v1A1.5 1.5 0 0 1 14.5 6h-5A1.5 1.5 0 0 1 8 4.5v-1A1.5 1.5 0 0 1 9.5 2Z", "M12 10v7M9 14l3 3 3-3")
        /** The two ways to see a preview. */
        val TOGETHER = Icon("M8 3h8a4 4 0 0 1 4 4v10a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V7a4 4 0 0 1 4-4Z", "M4 12h16M8 7.5h8M8 16.5h8")
        val ONE_AT_A_TIME = Icon("M4 8h15M15 4l4 4-4 4M20 16H5M9 12l-4 4 4 4")
        val GEMINI = Icon(
            "M11.04 19.32Q12 21.51 12 24q0-2.49.93-4.68.96-2.19 2.58-3.81t3.81-2.55Q21.51 12 24 12q-2.49 0-4.68-.93a12.3 12.3 0 0 1-3.81-2.58 12.3 12.3 0 0 1-2.58-3.81Q12 2.49 12 0q0 2.49-.96 4.68-.93 2.19-2.55 3.81a12.3 12.3 0 0 1-3.81 2.58Q2.49 12 0 12q2.49 0 4.68.96 2.19.93 3.81 2.55t2.55 3.81",
            line = 0f, brush = Brush.linearGradient(listOf(Color(0xFF4893FC), Color(0xFFBD99FE)), Offset(0f, 24f), Offset(24f, 0f)),
        )
        val CLAUDE = Icon(
            "m4.7144 15.9555 4.7174-2.6471.079-.2307-.079-.1275h-.2307l-.7893-.0486-2.6956-.0729-2.3375-.0971-2.2646-.1214-.5707-.1215-.5343-.7042.0546-.3522.4797-.3218.686.0608 1.5179.1032 2.2767.1578 1.6514.0972 2.4468.255h.3886l.0546-.1579-.1336-.0971-.1032-.0972L6.973 9.8356l-2.55-1.6879-1.3356-.9714-.7225-.4918-.3643-.4614-.1578-1.0078.6557-.7225.8803.0607.2246.0607.8925.686 1.9064 1.4754 2.4893 1.8336.3643.3035.1457-.1032.0182-.0728-.164-.2733-1.3539-2.4467-1.445-2.4893-.6435-1.032-.17-.6194c-.0607-.255-.1032-.4674-.1032-.7285L6.287.1335 6.6997 0l.9957.1336.419.3642.6192 1.4147 1.0018 2.2282 1.5543 3.0296.4553.8985.2429.8318.091.255h.1579v-.1457l.1275-1.706.2368-2.0947.2307-2.6957.0789-.7589.3764-.9107.7468-.4918.5828.2793.4797.686-.0668.4433-.2853 1.8517-.5586 2.9021-.3643 1.9429h.2125l.2429-.2429.9835-1.3053 1.6514-2.0643.7286-.8196.85-.9046.5464-.4311h1.0321l.759 1.1293-.34 1.1657-1.0625 1.3478-.8804 1.1414-1.2628 1.7-.7893 1.36.0729.1093.1882-.0183 2.8535-.607 1.5421-.2794 1.8396-.3157.8318.3886.091.3946-.3278.8075-1.967.4857-2.3072.4614-3.4364.8136-.0425.0304.0486.0607 1.5482.1457.6618.0364h1.621l3.0175.2247.7892.522.4736.6376-.079.4857-1.2142.6193-1.6393-.3886-3.825-.9107-1.3113-.3279h-.1822v.1093l1.0929 1.0686 2.0035 1.8092 2.5075 2.3314.1275.5768-.3218.4554-.34-.0486-2.2039-1.6575-.85-.7468-1.9246-1.621h-.1275v.17l.4432.6496 2.3436 3.5214.1214 1.0807-.17.3521-.6071.2125-.6679-.1214-1.3721-1.9246L14.38 17.959l-1.1414-1.9428-.1397.079-.674 7.2552-.3156.3703-.7286.2793-.6071-.4614-.3218-.7468.3218-1.4753.3886-1.9246.3157-1.53.2853-1.9004.17-.6314-.0121-.0425-.1397.0182-1.4328 1.9672-2.1796 2.9446-1.7243 1.8456-.4128.164-.7164-.3704.0667-.6618.4008-.5889 2.386-3.0357 1.4389-1.882.929-1.0868-.0062-.1579h-.0546l-6.3385 4.1164-1.1293.1457-.4857-.4554.0608-.7467.2307-.2429 1.9064-1.3114Z",
            line = 0f, brush = Brush.linearGradient(listOf(Color(0xFFD97757), Color(0xFFD97757))),
        )
    }
}

/** Icons only repeat what the words beside them say, so screen readers skip them. */
@Composable
internal fun Draw(icon: Icon, size: Dp, color: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(size * (icon.width / icon.height), size)) {
    scale(this.size.height / icon.height, Offset.Zero) {
        for (p in icon.paths) if (icon.line == 0f) drawPath(p, icon.brush!!) else drawPath(p, color, style = Stroke(icon.line, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The colours of a body map: strongly trained, trained a little, and the rest. */
class MapColors(val strong: Color, val some: Color, val off: Color) {
    companion object {
        val CARD = MapColors(Color(0xFF5B9DFF), Color(0xFF33588F), Color(0xFF2B3342))
        val GLOW = MapColors(Color.White, Color(0xFFA9C4FF), Color(0x8C091954))
    }
}

private class Piece(val shape: Shape, val path: Path)
private val FRONT by lazy { BodyMap.front.map { Piece(it, PathParser().parsePathString(it.path).toPath()) } }
private val BACK by lazy { BodyMap.back.map { Piece(it, PathParser().parsePathString(it.path).toPath()) } }
private val HEAD by lazy { PathParser().parsePathString(BodyMap.HEAD).toPath() }

/** The front and back of the body, coloured by how much each muscle is trained. */
@Composable
internal fun Body(m: Muscles, width: Dp, modifier: Modifier = Modifier, colors: MapColors = MapColors.CARD, gap: Dp = 6.dp) =
    Row(modifier.semantics { contentDescription = "Muscles trained: " + m.label.replaceFirstChar(Char::lowercase).ifEmpty { "none" } }, Arrangement.spacedBy(gap)) {
        for (side in remember { listOf(FRONT, BACK) }) Canvas(Modifier.size(width, width * (BodyMap.HEIGHT / BodyMap.WIDTH.toFloat()))) {
            val k = size.width / BodyMap.WIDTH
            scale(k, Offset.Zero) { drawPath(HEAD, colors.off) }
            for (left in listOf(false, true)) withTransform({ if (left) scale(-1f, 1f); scale(k, k, Offset.Zero) }) {
                for (p in side) drawPath(p.path, when (m.levels[p.shape.muscle]) { Muscles.STRONG -> colors.strong; Muscles.SOME -> colors.some; else -> colors.off })
            }
        }
    }

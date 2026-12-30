package com.posturecoach

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/** Asked once, before the camera turns on for the first time. */
@Composable
internal fun ChooseLens(m: CoachModel) {
    val context = LocalContext.current
    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var denied by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> denied = !ok; if (ok) m.lensReady() }
    Column(Modifier.fillMaxSize()) {
        Back("Back") { m.back() }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Title("Which camera should OneMore use?")
            Quiet("The camera is off until you choose. After that it is only on while you do a set.", Modifier.padding(top = 6.dp, bottom = 16.dp))
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                for ((lens, about) in listOf(Lens.FRONT to "You see the screen while you train.", Lens.BACK to "You can't see the screen, so follow the voice."))
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(Palette.card)
                            .clickable(role = Role.Button) { m.useLens(lens); if (allowed()) m.lensReady() else ask.launch(Manifest.permission.CAMERA) }.padding(horizontal = 14.dp, vertical = 20.dp),
                        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
                    ) {
                        Phone(lens)
                        Text("${lens.label} camera", Modifier.padding(top = 12.dp), fontSize = 18.sp, lineHeight = 22.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Quiet(about, align = TextAlign.Center)
                    }
            }
            Column(Modifier.padding(top = 12.dp).card().padding(20.dp)) {
                Heading("Your picture is never saved or sent", Modifier.padding(bottom = 4.dp))
                Quiet("It stays hidden unless you tap Show camera. OneMore only follows how your body moves, and that happens on this phone. The app has no internet permission, so it can't send anything.")
            }
            Quiet((if (allowed()) "" else "Android asks for permission next. ") + "You can change the camera later, on the page of any exercise.", Modifier.padding(horizontal = 4.dp, vertical = 14.dp))
        }
        if (denied) {
            Text("OneMore needs the camera to count your reps. Allow it in your phone's settings, then choose again.", Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Palette.wrong)
            Big("Open settings") { denied = false; context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Changes the camera, once one was chosen. */
@Composable
internal fun LensCard(now: Lens, choose: (Lens) -> Unit) = Column(Modifier.card().padding(20.dp)) {
    Heading("Camera", Modifier.padding(bottom = 4.dp))
    Quiet("It is only on during a set, and the picture is never saved.")
    Sides(Lens.entries.map { it to it.label }, now, Modifier.padding(top = 14.dp), choose)
}

/** Switches between front and back while the picture is on screen. */
@Composable
internal fun FlipButton(now: Lens, modifier: Modifier, flip: () -> Unit) =
    Box(
        modifier.size(48.dp).clip(CircleShape).background(Color(0xB8000000)).clickable(role = Role.Button, onClick = flip)
            .semantics { contentDescription = "Switch to the ${now.other.label.lowercase()} camera" }, Alignment.Center,
    ) { Draw(Icon.FLIP, 22.dp, Color.White) }

private val limbs by lazy { PathParser().parsePathString("M42 66v24M27 58l15 10 15-10M42 90l-9 24M42 90l9 24").toPath() }

/** A phone as you see it from where you train: its screen, with you on it, for the front camera, or its back. The camera in use is lit. */
@Composable
private fun Phone(lens: Lens) = Canvas(Modifier.size(84.dp, 140.dp)) {
    scale(size.width / 84, Offset.Zero) {
        fun box(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r))
        fun lit(x: Float, y: Float, r: Float, halo: Float) { drawCircle(Palette.accent, halo, Offset(x, y), .3f); drawCircle(Palette.accent, r, Offset(x, y)) }
        box(Palette.tint, 3f, 3f, 78f, 134f, 18f)
        drawRoundRect(Color(0xFF4A7FD6), Offset(3f, 3f), Size(78f, 134f), CornerRadius(18f), Stroke(2f))
        if (lens == Lens.BACK) { box(Palette.well, 12f, 12f, 36f, 44f, 12f); lit(30f, 27f, 7f, 13f); drawCircle(Color(0xFF56617A), 4f, Offset(30f, 46f)) }
        else {
            box(Palette.well, 9f, 9f, 66f, 122f, 12f); lit(42f, 21f, 4.5f, 9f); drawCircle(Palette.accent, 7f, Offset(42f, 54f))
            drawPath(limbs, Palette.accent, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

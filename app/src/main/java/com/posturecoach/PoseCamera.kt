package com.posturecoach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer
import com.google.mediapipe.tasks.vision.imageclassifier.ImageClassifier
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.posturecoach.core.Area
import com.posturecoach.core.Body
import com.posturecoach.core.Guess
import com.posturecoach.core.Side
import com.posturecoach.core.Sign
import com.posturecoach.core.SignReader
import com.posturecoach.core.V
import com.posturecoach.core.handAreas
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** The two cameras of a phone. */
enum class Lens(val label: String) {
    FRONT("Front"), BACK("Back");
    val other get() = if (this == FRONT) BACK else FRONT
}

/**
 * Reads the front or back camera without ever saving a picture. Each frame is turned into 33 body points
 * in memory and then thrown away. It reaches the screen only while the user has asked to see it.
 */
class PoseCamera(
    private val context: Context, private val onBody: (Long, Body?, Sign?) -> Unit,
    private val onPicture: (Bitmap, Boolean) -> Unit, private val onError: (String) -> Unit, onMoved: () -> Unit = {},
) {
    private val tilt = Tilt(context, onMoved)
    /** Set while the user has the camera view open. The picture goes to the screen and nowhere else. */
    @Volatile var showPicture = false

    // Work that arrives after the app closes is dropped instead of crashing it.
    private val worker = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue(), ThreadPoolExecutor.DiscardPolicy())
    private val main = Handler(Looper.getMainLooper())
    private var provider: ProcessCameraProvider? = null
    private var landmarker: PoseLandmarker? = null   // used on [worker] only
    private var fingers: GestureRecognizer? = null   // finds finger joints, used on [worker] only
    private var gloves: ImageClassifier? = null      // knows signs in gloves too, used on [worker] only
    private var fingersBroken = false
    private var glovesBroken = false
    private var reader = SignReader()
    private var turnOf = 0
    private var lastRun = 0L
    @Volatile private var session = 0

    /** A phone that has only one camera uses that. */
    fun start(owner: LifecycleOwner, lens: Lens) {
        val mine = ++session
        tilt.start()
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (mine != session) return@addListener
            try { bind(future.get(), owner, lens, mine) } catch (e: Exception) { onError("The ${lens.label.lowercase()} camera couldn't start. Close other camera apps and try again.") }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stop() {
        session++
        tilt.stop()
        provider?.unbindAll()
        worker.execute { landmarker?.close(); landmarker = null; fingers?.close(); fingers = null; gloves?.close(); gloves = null; reader = SignReader() }
    }

    fun close() { stop(); worker.shutdown() }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun bind(p: ProcessCameraProvider, owner: LifecycleOwner, wanted: Lens, mine: Int) {
        provider = p
        val lens = if (p.hasCamera(selector(wanted)) || !p.hasCamera(selector(wanted.other))) wanted else wanted.other
        val rear = lens == Lens.BACK; tilt.rear = rear
        val builder = ImageAnalysis.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(
                ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        // A slower sensor saves battery, where the phone offers one.
        val ranges = selector(lens).filter(p.availableCameraInfos).firstOrNull()
            ?.let { Camera2CameraInfo.from(it).getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) }
        ranges?.filter { it.upper in 12..20 }?.minByOrNull { it.upper }?.let { r: Range<Int> ->
            Camera2Interop.Extender(builder).setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, r)
        }
        val analysis = builder.build()
        analysis.setAnalyzer(worker) { image -> analyse(image, rear, mine) }
        p.unbindAll()
        p.bindToLifecycle(owner, selector(lens), analysis)
    }

    private fun selector(lens: Lens) = if (lens == Lens.BACK) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA

    private fun analyse(image: ImageProxy, rear: Boolean, mine: Int) {
        val now = SystemClock.uptimeMillis()
        if (mine != session || now - lastRun < FRAME_MS) { image.close(); return }
        lastRun = now
        try {
            val turn = image.imageInfo.rotationDegrees
            val raw = image.use { it.toBitmap() }
            val upright = if (turn == 0) raw else
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn.toFloat()) }, false)
            val finder = landmarker ?: create().also { landmarker = it }
            val result = finder.detectForVideo(BitmapImageBuilder(upright).build(), now)
            val aspect = upright.width.toDouble() / upright.height
            val points = result.landmarks().firstOrNull()
            val body = points?.let { pts ->
                Body(
                    pts.map { V(it.x() * aspect, it.y().toDouble(), 0.0) },
                    result.worldLandmarks().first().map { V(it.x().toDouble(), it.y().toDouble(), it.z().toDouble()) },
                    pts.map { it.visibility().orElse(0f).toDouble() },
                )
            }
            val sign = body?.let { findSign(upright, it, now) }
            // Signs are looked for in the picture as it is. Counting needs to know which way is up.
            val level = body?.upright(tilt.roll)
            if (upright !== raw) raw.recycle()
            // A picture on screen is still being drawn, so the system clears it up instead.
            val shown = showPicture
            if (!shown) upright.recycle()
            main.post { if (mine == session) { onBody(now, level, sign); if (shown) onPicture(upright, !rear) } }
        } catch (e: Exception) {
            main.post { if (mine == session) onError("Posture tracking stopped working. Go back and start the set again.") }
        }
    }

    /** Looks at the raised hands, cut out of the picture. The cut-outs are thrown away at once. */
    private fun findSign(picture: Bitmap, body: Body, now: Long): Sign? {
        val areas = handAreas(body); val turn = turnOf++
        val shapes = mutableMapOf<Side, Guess>(); var joints: Pair<Side, Guess>? = null
        areas.forEachIndexed { i, a ->
            val hand = cut(picture, a) ?: return@forEachIndexed
            if (!glovesBroken) shape(hand)?.let { shapes[a.hand] = it }
            if (!fingersBroken && i == turn % areas.size) joints = a.hand to joints(hand)
            if (hand !== picture) hand.recycle()
        }
        return reader.read(now, body, shapes, joints)
    }

    private fun cut(picture: Bitmap, a: Area): Bitmap? {
        val size = (a.size * picture.height).toInt().coerceAtMost(minOf(picture.width, picture.height))
        if (size < 24) return null
        val x = (a.x * picture.height).toInt().coerceIn(0, picture.width - size)
        val y = (a.y * picture.height).toInt().coerceIn(0, picture.height - size)
        return Bitmap.createBitmap(picture, x, y, size, size, Matrix().apply { postScale(256f / size, 256f / size) }, true)
    }

    // Posture checks and the buttons still work without either model.
    private fun shape(hand: Bitmap): Guess? = try {
        val finder = gloves ?: createGloves().also { gloves = it }
        val sure = finder.classify(BitmapImageBuilder(hand).build()).classificationResult().classifications().first().categories().associate { it.categoryName() to it.score().toDouble() }
        Guess(sure["Thumb_Up"] ?: 0.0, sure["Open_Palm"] ?: 0.0)
    } catch (e: Exception) { glovesBroken = true; null }

    private fun joints(hand: Bitmap): Guess = try {
        val finder = fingers ?: createFingers().also { fingers = it }
        val best = finder.recognize(BitmapImageBuilder(hand).build()).gestures().firstOrNull()?.firstOrNull()
        val sure = best?.score()?.toDouble() ?: 0.0
        when (best?.categoryName()) { "Thumb_Up" -> Guess(thumb = sure); "Open_Palm" -> Guess(palm = sure); else -> Guess() }
    } catch (e: Exception) { fingersBroken = true; Guess() }

    private fun createGloves() = ImageClassifier.createFromOptions(context, ImageClassifier.ImageClassifierOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_signs.tflite").build())
        .setRunningMode(RunningMode.IMAGE).build())

    private fun createFingers() = GestureRecognizer.createFromOptions(context, GestureRecognizer.GestureRecognizerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("gesture_recognizer.task").build())
        .setRunningMode(RunningMode.IMAGE).setNumHands(1).build())

    private fun create() = PoseLandmarker.createFromOptions(context, PoseLandmarker.PoseLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build())
        .setRunningMode(RunningMode.VIDEO).setNumPoses(1).build())

    private companion object { const val FRAME_MS = 85L }
}

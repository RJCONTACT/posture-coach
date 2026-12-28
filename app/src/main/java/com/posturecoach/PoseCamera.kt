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
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.posturecoach.core.Body
import com.posturecoach.core.Sign
import com.posturecoach.core.V
import com.posturecoach.core.handAreas
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Reads the front camera without ever saving a picture. Each frame is turned into 33 body points
 * in memory and then thrown away. It reaches the screen only while the user has asked to see it.
 */
class PoseCamera(
    private val context: Context, private val onBody: (Long, Body?, Sign?) -> Unit,
    private val onPicture: (Bitmap) -> Unit, private val onError: (String) -> Unit,
) {
    /** Set while the user has the camera view open. The picture goes to the screen and nowhere else. */
    @Volatile var showPicture = false

    // Work that arrives after the app closes is dropped instead of crashing it.
    private val worker = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue(), ThreadPoolExecutor.DiscardPolicy())
    private val main = Handler(Looper.getMainLooper())
    private var provider: ProcessCameraProvider? = null
    private var landmarker: PoseLandmarker? = null   // used on [worker] only
    private var signs: GestureRecognizer? = null     // used on [worker] only
    private var signsBroken = false
    private var turnOf = 0
    private var lastRun = 0L
    @Volatile private var session = 0

    fun start(owner: LifecycleOwner) {
        val mine = ++session
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (mine != session) return@addListener
            try { bind(future.get(), owner, mine) } catch (e: Exception) { onError("The front camera couldn't start. Close other camera apps and try again.") }
        }, ContextCompat.getMainExecutor(context))
    }

    fun stop() {
        session++
        provider?.unbindAll()
        worker.execute { landmarker?.close(); landmarker = null; signs?.close(); signs = null }
    }

    fun close() { stop(); worker.shutdown() }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun bind(p: ProcessCameraProvider, owner: LifecycleOwner, mine: Int) {
        provider = p
        val builder = ImageAnalysis.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(
                ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        // A slower sensor saves battery, where the phone offers one.
        val ranges = CameraSelector.DEFAULT_FRONT_CAMERA.filter(p.availableCameraInfos).firstOrNull()
            ?.let { Camera2CameraInfo.from(it).getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) }
        ranges?.filter { it.upper in 12..20 }?.minByOrNull { it.upper }?.let { r: Range<Int> ->
            Camera2Interop.Extender(builder).setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, r)
        }
        val analysis = builder.build()
        analysis.setAnalyzer(worker) { image -> analyse(image, mine) }
        p.unbindAll()
        p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
    }

    private fun analyse(image: ImageProxy, mine: Int) {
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
            val sign = body?.let { findSign(upright, it) }
            if (upright !== raw) raw.recycle()
            // A picture on screen is still being drawn, so the system clears it up instead.
            val shown = showPicture
            if (!shown) upright.recycle()
            main.post { if (mine == session) { onBody(now, body, sign); if (shown) onPicture(upright) } }
        } catch (e: Exception) {
            main.post { if (mine == session) onError("Posture tracking stopped working. Go back and start the set again.") }
        }
    }

    /** Looks at one raised hand per frame, cut out of the picture and enlarged. The cut-out is thrown away at once. */
    private fun findSign(picture: Bitmap, body: Body): Sign? {
        val areas = handAreas(body)
        if (areas.isEmpty() || signsBroken) return null
        val a = areas[turnOf++ % areas.size]
        val size = (a.size * picture.height).toInt().coerceAtMost(minOf(picture.width, picture.height))
        if (size < 24) return null
        val x = (a.x * picture.height).toInt().coerceIn(0, picture.width - size)
        val y = (a.y * picture.height).toInt().coerceIn(0, picture.height - size)
        return try {
            val zoom = Matrix().apply { postScale(256f / size, 256f / size) }
            val hand = Bitmap.createBitmap(picture, x, y, size, size, zoom, true)
            val finder = signs ?: createSigns().also { signs = it }
            val best = finder.recognize(BitmapImageBuilder(hand).build()).gestures().firstOrNull()?.firstOrNull()
            if (hand !== picture) hand.recycle()
            when { best == null || best.score() < 0.5f -> null; best.categoryName() == "Thumb_Up" -> Sign.THUMB_UP; best.categoryName() == "Open_Palm" -> Sign.OPEN_PALM; else -> null }
        } catch (e: Exception) { signsBroken = true; null }   // posture checks and the buttons still work without it
    }

    private fun createSigns() = GestureRecognizer.createFromOptions(context, GestureRecognizer.GestureRecognizerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("gesture_recognizer.task").build())
        .setRunningMode(RunningMode.IMAGE).setNumHands(1).build())

    private fun create() = PoseLandmarker.createFromOptions(context, PoseLandmarker.PoseLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build())
        .setRunningMode(RunningMode.VIDEO).setNumPoses(1).build())

    private companion object { const val FRAME_MS = 85L }
}

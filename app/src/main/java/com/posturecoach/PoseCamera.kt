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
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.posturecoach.core.Body
import com.posturecoach.core.V
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Reads the front camera without ever saving a picture. Each frame is turned into 33 body points
 * in memory and then thrown away. It reaches the screen only while the user has asked to see it.
 */
class PoseCamera(
    private val context: Context, private val onBody: (Long, Body?) -> Unit,
    private val onPicture: (Bitmap) -> Unit, private val onError: (String) -> Unit,
) {
    /** Set while the user has the camera view open. The picture goes to the screen and nowhere else. */
    @Volatile var showPicture = false

    // Work that arrives after the app closes is dropped instead of crashing it.
    private val worker = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue(), ThreadPoolExecutor.DiscardPolicy())
    private val main = Handler(Looper.getMainLooper())
    private var provider: ProcessCameraProvider? = null
    private var landmarker: PoseLandmarker? = null   // used on [worker] only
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
        worker.execute { landmarker?.close(); landmarker = null }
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
            if (upright !== raw) raw.recycle()
            // A picture on screen is still being drawn, so the system clears it up instead.
            val shown = showPicture
            if (!shown) upright.recycle()
            main.post { if (mine == session) { onBody(now, body); if (shown) onPicture(upright) } }
        } catch (e: Exception) {
            main.post { if (mine == session) onError("Posture tracking stopped working. Go back and start the set again.") }
        }
    }

    private fun create() = PoseLandmarker.createFromOptions(context, PoseLandmarker.PoseLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build())
        .setRunningMode(RunningMode.VIDEO).setNumPoses(1).build())

    private companion object { const val FRAME_MS = 85L }
}

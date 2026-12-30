package com.posturecoach

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Feels which way is up, so a phone that leans or lies on its side still sees people standing upright.
 * It also notices when the phone is picked up or falls over in the middle of a set.
 */
class Tilt(context: Context, private val moved: () -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var up: DoubleArray? = null      // now
    private var usual: DoubleArray? = null   // how the phone has been standing
    /** How far the picture has to turn clockwise to be upright, in degrees. */
    @Volatile var roll = 0.0; private set
    /** True while the back camera is in use. */
    @Volatile var rear = false

    fun start() {
        up = null; usual = null; roll = 0.0
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }
    fun stop() = sensors.unregisterListener(this)

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onSensorChanged(e: SensorEvent) = feel(e.values[0].toDouble(), e.values[1].toDouble(), e.values[2].toDouble())

    internal fun feel(x: Double, y: Double, z: Double) {
        val new = doubleArrayOf(x, y, z)
        val now = up?.let { mix(it, new, .3) } ?: new; up = now
        val was = usual ?: now
        if (apart(now, was) > MOVED) moved()
        usual = mix(was, now, .05)
        roll = turn(now[0], now[1], rear)
    }

    companion object {
        /** More than the shake of a dropped weight. */
        private const val MOVED = 12.0
        private fun mix(a: DoubleArray, b: DoubleArray, k: Double) = DoubleArray(3) { a[it] + k * (b[it] - a[it]) }
        private fun size(a: DoubleArray) = sqrt(a.sumOf { it * it })
        private fun apart(a: DoubleArray, b: DoubleArray) = acos(((0..2).sumOf { a[it] * b[it] } / (size(a) * size(b)).coerceAtLeast(1e-6)).coerceIn(-1.0, 1.0)) * 180 / PI

        /**
         * [x] and [y] say how much the right edge and the top edge of the phone point up.
         * The front camera looks back at the person, so its picture has left and right the other way round.
         * The back camera looks the same way as someone reading the screen, so there it is the opposite turn.
         * A phone lying almost flat has no upright side, and its picture is left alone.
         */
        fun turn(x: Double, y: Double, rear: Boolean = false): Double {
            if (sqrt(x * x + y * y) < 3) return 0.0
            val d = -90 - atan2(-y, if (rear) x else -x) * 180 / PI
            return if (d <= -180) d + 360 else if (d > 180) d - 360 else d
        }
    }
}

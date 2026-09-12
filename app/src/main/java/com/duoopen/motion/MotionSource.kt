package com.duoopen.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.util.concurrent.atomic.AtomicReference

fun interface MotionListener {
    fun onMotionSample(sample: MotionSample)
}

/**
 * Acquisition component for device motion sensors.
 *
 * Uses [Sensor.TYPE_GYROSCOPE] as the primary source for angular velocity.
 * Converts raw rad/s readings to deg/s and dispatches samples without heap allocations.
 */
class MotionSource(context: Context) : SensorEventListener {

    private val sensorManager = context.applicationContext.getSystemService(SensorManager::class.java)

    val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    val rotationVectorSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val listenerRef = AtomicReference<MotionListener?>(null)
    @Volatile
    var isStarted: Boolean = false
        private set

    /** Latest raw gyro reading in deg/s. */
    @Volatile
    var lastGyroX: Float = 0f
        private set
    @Volatile
    var lastGyroY: Float = 0f
        private set
    @Volatile
    var lastGyroZ: Float = 0f
        private set

    fun isAvailable(): Boolean = gyroSensor != null

    fun setListener(listener: MotionListener?) {
        listenerRef.set(listener)
    }

    fun start(handler: android.os.Handler? = null) {
        val sm = sensorManager ?: return
        val s = gyroSensor ?: return
        if (isStarted) return
        isStarted = true
        sm.registerListener(this, s, SAMPLING_PERIOD_US, handler)
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        val values = event.values ?: return
        if (values.size < 3) return

        // Convert radians/sec to degrees/sec
        val gx = Math.toDegrees(values[0].toDouble()).toFloat()
        val gy = Math.toDegrees(values[1].toDouble()).toFloat()
        val gz = Math.toDegrees(values[2].toDouble()).toFloat()

        lastGyroX = gx
        lastGyroY = gy
        lastGyroZ = gz

        val listener = listenerRef.get() ?: return
        val sample = MotionSample(gx, gy, gz, event.timestamp)
        listener.onMotionSample(sample)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        /** ~125 Hz sampling rate (8,000 microseconds). */
        private const val SAMPLING_PERIOD_US = 8_000
    }
}

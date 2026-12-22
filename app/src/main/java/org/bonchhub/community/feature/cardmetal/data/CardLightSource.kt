package org.bonchhub.community.feature.cardmetal.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Choreographer
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import org.bonchhub.community.feature.cardmetal.domain.CardTilt
import org.bonchhub.community.feature.cardmetal.domain.Quat
import org.bonchhub.community.feature.cardmetal.domain.Vec3
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

@Singleton
class CardLightSource @Inject constructor(@ApplicationContext context: Context) {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val attitudeSensor: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val gyroscope: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val main = Handler(Looper.getMainLooper())

    private val _rotation = mutableStateOf(Vec3.Zero)

    val rotation: State<Vec3> get() = _rotation

    private var listeners = 0
    private val follower = CardTilt.LightFollower()
    private var target = Vec3.Zero
    private var ticking = false
    private var lastFrame = 0L
    private var subscription: Subscription? = null
    private val thread by lazy { HandlerThread("CardLight").apply { start() } }

    fun addListener() {
        listeners += 1
        if (listeners == 1) start()
    }

    fun removeListener() {
        if (listeners == 0) return
        listeners -= 1
        if (listeners == 0) {
            subscription?.close()
            subscription = null
            receive(Vec3.Zero)
        }
    }

    private fun start() {
        if (subscription != null || sensors == null) return
        val sensor = attitudeSensor ?: gyroscope ?: return
        val listener = Subscription(sensor.type == Sensor.TYPE_GYROSCOPE)
        sensors.registerListener(listener, sensor, SAMPLING_US, Handler(thread.looper))
        subscription = listener
    }

    private fun receive(turn: Vec3) {
        if (turn == target && follower.rotation == turn) return
        target = turn
        startTicking()
    }

    private val frame = Choreographer.FrameCallback { now ->
        val delta = if (lastFrame == 0L) 1.0 / 60 else (now - lastFrame) / 1e9
        lastFrame = now
        val before = follower.rotation
        val moving = follower.step(target, delta)
        if (follower.rotation != before) _rotation.value = follower.rotation
        if (moving) {
            postFrame()
        } else {
            ticking = false
        }
    }

    private fun startTicking() {
        if (ticking) return
        ticking = true
        lastFrame = 0L
        postFrame()
    }

    private fun postFrame() {
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private inner class Subscription(private val integratesRates: Boolean) : SensorEventListener {
        private val orientation = CardTilt.Orientation()
        private var sent = Vec3.Zero
        private var lastTimestamp = 0L
        private var attitude = Quat.Identity
        private val quaternion = FloatArray(4)
        @Volatile private var closed = false

        override fun onSensorChanged(event: SensorEvent) {
            if (closed) return
            val delta = if (lastTimestamp == 0L) 0.0 else (event.timestamp - lastTimestamp) / 1e9
            lastTimestamp = event.timestamp
            if (integratesRates) {
                val wx = event.values[0].toDouble()
                val wy = event.values[1].toDouble()
                val wz = event.values[2].toDouble()
                val rate = sqrt(wx * wx + wy * wy + wz * wz)
                if (rate > 1e-9 && delta > 0) {
                    attitude = (attitude * Quat.of(rate * delta, Vec3(wx / rate, wy / rate, wz / rate))).normalized()
                }
            } else {
                SensorManager.getQuaternionFromVector(quaternion, event.values)
                attitude = Quat(
                    quaternion[0].toDouble(),
                    quaternion[1].toDouble(),
                    quaternion[2].toDouble(),
                    quaternion[3].toDouble(),
                )
            }
            orientation.ingest(attitude, delta)
            val vector = orientation.vector
            if ((vector - sent).length < CardTilt.LIGHT_DEADBAND) return
            sent = vector
            main.post { if (!closed) receive(vector) }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

        fun close() {
            closed = true
            sensors?.unregisterListener(this)
        }
    }

    private companion object {
        const val SAMPLING_US = 16_667
    }
}
